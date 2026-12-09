package com.rasid.balances.data.repository

import androidx.room.withTransaction
import com.rasid.balances.data.local.AppDatabase
import com.rasid.balances.data.local.BalanceTransactionEntity
import com.rasid.balances.data.local.CustomerEntity
import com.rasid.balances.data.local.CustomerPhoneHistoryEntity
import com.rasid.balances.data.local.ImportBatchChangeEntity
import com.rasid.balances.data.local.ImportBatchEntity
import com.rasid.balances.data.local.MessageTemplateEntity
import com.rasid.balances.data.local.SendLogEntity
import com.rasid.balances.data.prefs.AppSettings
import com.rasid.balances.util.BackupPayload
import com.rasid.balances.util.ContactPhoneMatch
import com.rasid.balances.util.DuplicateReason
import com.rasid.balances.util.NormalizationUtils
import com.rasid.balances.util.ParsedCsvCustomer
import kotlinx.coroutines.flow.Flow
import kotlin.math.abs

sealed interface SaveCustomerResult {
    data class Success(val customerId: Long) : SaveCustomerResult
    data class DuplicateFound(
        val existingCustomer: CustomerEntity,
        val isPhoneDuplicate: Boolean,
    ) : SaveCustomerResult
    data class ValidationError(val message: String) : SaveCustomerResult
}

data class ImportExecutionSummary(
    val inserted: Int,
    val updated: Int,
    val phonesAdded: Int,
    val phonesChanged: Int,
    val skipped: Int,
    val increasedCount: Int = 0,
    val decreasedCount: Int = 0,
)

sealed interface RollbackBatchResult {
    data class Success(val restoredCount: Int, val removedCount: Int) : RollbackBatchResult
    data class Error(val message: String) : RollbackBatchResult
}

sealed interface DeleteCustomerOutcome {
    data object Deleted : DeleteCustomerOutcome
    data class BlockedNeedsArchive(val message: String) : DeleteCustomerOutcome
}

data class BatchDeleteOutcome(
    val deletedCount: Int,
    val blockedCount: Int,
)

enum class FinancialAdjustmentMode {
    PAYMENT_RECEIVED, // استلام دفعة (يخصم من عليه أولاً ثم يزيد له)
    ADD_DEBIT,        // إضافة دين جديد عليه
    ADD_CREDIT,       // إضافة مبلغ له
}

/**
 * Coordinates customer persistence, two-sided balances ("عليه" / "له"),
 * phone change audit trail, safe archiving, templates, atomic import + rollback, and backups.
 */
class CustomerRepository(private val database: AppDatabase) {

    private val customerDao = database.customerDao()
    private val phoneHistoryDao = database.phoneHistoryDao()
    private val templateDao = database.templateDao()
    private val sendLogDao = database.sendLogDao()
    private val transactionDao = database.transactionDao()
    private val importBatchDao = database.importBatchDao()

    fun observeCustomers(): Flow<List<CustomerEntity>> = customerDao.observeAll()

    fun observeTemplates(): Flow<List<MessageTemplateEntity>> = templateDao.observeAll()

    fun observeSendLogs(): Flow<List<SendLogEntity>> = sendLogDao.observeRecent()

    fun observeCustomerSendLogs(customerId: Long): Flow<List<SendLogEntity>> =
        sendLogDao.observeForCustomer(customerId)

    fun observeCustomerTransactions(customerId: Long): Flow<List<BalanceTransactionEntity>> =
        transactionDao.observeForCustomer(customerId)

    fun observeCustomerPhoneHistory(customerId: Long): Flow<List<CustomerPhoneHistoryEntity>> =
        phoneHistoryDao.observeForCustomer(customerId)

    fun observeImportBatches(): Flow<List<ImportBatchEntity>> = importBatchDao.observeRecentBatches()

    fun observeImportBatchChanges(batchId: Long): Flow<List<ImportBatchChangeEntity>> =
        importBatchDao.observeChangesForBatch(batchId)

    suspend fun getCustomersSnapshot(): List<CustomerEntity> = customerDao.getAllSnapshot()

    suspend fun findExistingBatchByHash(hash: String): ImportBatchEntity? {
        if (hash.isBlank()) return null
        return importBatchDao.findLatestByFileHash(hash)
    }

    suspend fun getLatestActiveBatch(): ImportBatchEntity? = importBatchDao.getLatestActiveBatch()

    suspend fun ensureDefaultTemplates() {
        if (templateDao.count() > 0) return
        val defaults = listOf(
            MessageTemplateEntity(
                title = "إشعار رصيد ذكي (عليكم / لكم)",
                body = "مرحباً [اسم العميل]، معكم [اسم النشاط].\n[عليكم أو لكم] مبلغ [المبلغ] [العملة].",
                isDefault = true,
                targetDirection = "BOTH",
            ),
            MessageTemplateEntity(
                title = "مطالبة مهذبة للديون (عليه)",
                body = "الأخ/ [اسم العميل] المحترم، تحية طيبة من [اسم النشاط].\nنود تذكيركم بأن الرصيد المستحق عليكم هو [المبلغ] [العملة] حتى تاريخ [التاريخ]، يرجى ترتيب السداد.",
                isDefault = false,
                targetDirection = "DEBIT",
            ),
            MessageTemplateEntity(
                title = "إشعار رصيد دائن للعميل (له)",
                body = "مرحباً [اسم العميل]، معكم [اسم النشاط].\nنحيطكم علماً بأن رصيدكم الدائن لدينا هو [المبلغ] [العملة] بتاريخ [التاريخ].",
                isDefault = false,
                targetDirection = "CREDIT",
            ),
            MessageTemplateEntity(
                title = "كشف تفصيلي (عليه / له / الصافي)",
                body = "مرحباً [اسم العميل]، معكم [اسم النشاط].\nتفاصيل حسابكم:\n• عليكم: [عليه]\n• لكم: [له]\n• الصافي: [الصافي] [العملة]",
                isDefault = false,
                targetDirection = "BOTH",
            ),
        )
        defaults.forEach { templateDao.insert(it) }
    }

    suspend fun saveManualCustomer(
        editingId: Long?,
        rawName: String,
        rawPhone: String,
        debitBalance: Double,
        creditBalance: Double,
        arrearsAmount: Double,
        currentDebtAmount: Double,
        currency: String,
        notes: String,
        excludedFromBroadcast: Boolean,
        defaultCountryCode: String,
    ): SaveCustomerResult {
        val cleanName = NormalizationUtils.cleanDisplayName(rawName)
        if (cleanName.isEmpty()) {
            return SaveCustomerResult.ValidationError("يرجى إدخال اسم العميل")
        }
        val cleanDebit = abs(debitBalance).let { if (it < 0.005) 0.0 else it }
        val cleanCredit = abs(creditBalance).let { if (it < 0.005) 0.0 else it }
        val netBalance = cleanDebit - cleanCredit

        val normName = NormalizationUtils.normalizeName(cleanName)
        val normPhone = NormalizationUtils.normalizePhone(rawPhone, defaultCountryCode)
        val displayPhone = NormalizationUtils.formatPhoneForDisplay(rawPhone, defaultCountryCode)

        if (normPhone.isNotEmpty()) {
            val existingByPhone = customerDao.findByNormalizedPhone(normPhone)
            if (existingByPhone != null && existingByPhone.id != editingId) {
                return SaveCustomerResult.DuplicateFound(existingByPhone, isPhoneDuplicate = true)
            }
        }
        val sameNameCustomers = customerDao.findAllByNormalizedName(normName).filter { it.id != editingId }
        val blockingNameMatch = sameNameCustomers.firstOrNull { existing ->
            normPhone.isEmpty() || existing.normalizedPhone.isEmpty() || existing.normalizedPhone == normPhone
        }
        if (blockingNameMatch != null) {
            return SaveCustomerResult.DuplicateFound(blockingNameMatch, isPhoneDuplicate = false)
        }

        val now = System.currentTimeMillis()
        return if (editingId == null) {
            database.withTransaction {
                val insertedId = customerDao.insert(
                    CustomerEntity(
                        name = cleanName,
                        normalizedName = normName,
                        phone = displayPhone,
                        normalizedPhone = normPhone,
                        arrearsAmount = arrearsAmount,
                        currentDebtAmount = currentDebtAmount,
                        balance = netBalance,
                        debitBalance = cleanDebit,
                        creditBalance = cleanCredit,
                        currency = currency.trim().ifEmpty { "ريال يمني" },
                        notes = notes.trim(),
                        excludedFromBroadcast = excludedFromBroadcast,
                        createdAt = now,
                        updatedAt = now,
                    ),
                )
                if (displayPhone.isNotEmpty()) {
                    phoneHistoryDao.insert(
                        CustomerPhoneHistoryEntity(
                            customerId = insertedId,
                            oldPhone = "",
                            newPhone = displayPhone,
                            sourceLabel = "تسجيل جديد",
                            confirmed = true,
                            timestamp = now,
                        ),
                    )
                }
                if (abs(netBalance) > 0.004 || cleanDebit > 0.004 || cleanCredit > 0.004) {
                    transactionDao.insert(
                        BalanceTransactionEntity(
                            customerId = insertedId,
                            deltaAmount = netBalance,
                            previousBalance = 0.0,
                            newBalance = netBalance,
                            type = "رصيد افتتاحي",
                            note = notes.trim(),
                            timestamp = now,
                        ),
                    )
                }
                SaveCustomerResult.Success(insertedId)
            }
        } else {
            database.withTransaction {
                val existing = customerDao.getById(editingId)
                    ?: return@withTransaction SaveCustomerResult.ValidationError("العميل غير موجود")

                val phoneChanged = existing.normalizedPhone.isNotEmpty() &&
                    normPhone.isNotEmpty() &&
                    existing.normalizedPhone != normPhone
                val phoneAdded = existing.normalizedPhone.isEmpty() && normPhone.isNotEmpty()

                if (phoneChanged || phoneAdded) {
                    phoneHistoryDao.insert(
                        CustomerPhoneHistoryEntity(
                            customerId = editingId,
                            oldPhone = existing.phone,
                            newPhone = displayPhone,
                            sourceLabel = "تعديل يدوي",
                            confirmed = !phoneChanged,
                            timestamp = now,
                        ),
                    )
                }

                customerDao.update(
                    existing.copy(
                        name = cleanName,
                        normalizedName = normName,
                        phone = displayPhone,
                        normalizedPhone = normPhone,
                        arrearsAmount = arrearsAmount,
                        currentDebtAmount = currentDebtAmount,
                        balance = netBalance,
                        debitBalance = cleanDebit,
                        creditBalance = cleanCredit,
                        currency = currency.trim().ifEmpty { existing.currency },
                        notes = notes.trim(),
                        excludedFromBroadcast = excludedFromBroadcast,
                        previousPhone = if (phoneChanged) existing.phone else existing.previousPhone,
                        phoneChangedAt = if (phoneChanged) now else existing.phoneChangedAt,
                        pendingPhoneConfirmation = if (phoneChanged) true else if (normPhone.isEmpty()) false else existing.pendingPhoneConfirmation,
                        updatedAt = now,
                    ),
                )
                val balanceDelta = netBalance - existing.balance
                val sidesChanged = abs(cleanDebit - existing.debitBalance) > 0.004 || abs(cleanCredit - existing.creditBalance) > 0.004
                if (abs(balanceDelta) > 0.004 || sidesChanged) {
                    transactionDao.insert(
                        BalanceTransactionEntity(
                            customerId = editingId,
                            deltaAmount = balanceDelta,
                            previousBalance = existing.balance,
                            newBalance = netBalance,
                            type = "تعديل يدوي",
                            note = notes.trim(),
                            timestamp = now,
                        ),
                    )
                }
                SaveCustomerResult.Success(editingId)
            }
        }
    }

    suspend fun adjustCustomerBalance(
        customerId: Long,
        amount: Double,
        mode: FinancialAdjustmentMode,
        note: String,
    ) {
        val cleanAmt = abs(amount)
        if (cleanAmt <= 0.004) return
        database.withTransaction {
            val existing = customerDao.getById(customerId) ?: return@withTransaction
            val prevNet = existing.balance
            var nextDebit = existing.debitBalance
            var nextCredit = existing.creditBalance

            val typeLabel: String
            when (mode) {
                FinancialAdjustmentMode.PAYMENT_RECEIVED -> {
                    typeLabel = "دفعة / قبض من العميل"
                    if (nextDebit >= cleanAmt) {
                        nextDebit -= cleanAmt
                    } else {
                        val overflow = cleanAmt - nextDebit
                        nextDebit = 0.0
                        nextCredit += overflow
                    }
                }
                FinancialAdjustmentMode.ADD_DEBIT -> {
                    typeLabel = "قيد عليه (مدين +)"
                    nextDebit += cleanAmt
                }
                FinancialAdjustmentMode.ADD_CREDIT -> {
                    typeLabel = "قيد له (دائن +)"
                    nextCredit += cleanAmt
                }
            }

            if (nextDebit < 0.005) nextDebit = 0.0
            if (nextCredit < 0.005) nextCredit = 0.0
            val nextNet = nextDebit - nextCredit
            val now = System.currentTimeMillis()

            customerDao.update(
                existing.copy(
                    debitBalance = nextDebit,
                    creditBalance = nextCredit,
                    balance = nextNet,
                    updatedAt = now,
                ),
            )
            transactionDao.insert(
                BalanceTransactionEntity(
                    customerId = customerId,
                    deltaAmount = nextNet - prevNet,
                    previousBalance = prevNet,
                    newBalance = nextNet,
                    type = typeLabel,
                    note = note.trim(),
                    timestamp = now,
                ),
            )
        }
    }

    /**
     * Explicit clearing / offset ("مقاصة") when a customer carries both "عليه" and "له" sides.
     */
    suspend fun settleDualSidesOffset(customerId: Long) {
        database.withTransaction {
            val existing = customerDao.getById(customerId) ?: return@withTransaction
            if (!existing.hasDualSides) return@withTransaction
            val offset = minOf(existing.debitBalance, existing.creditBalance)
            val nextDebit = (existing.debitBalance - offset).let { if (it < 0.005) 0.0 else it }
            val nextCredit = (existing.creditBalance - offset).let { if (it < 0.005) 0.0 else it }
            val nextNet = nextDebit - nextCredit
            val now = System.currentTimeMillis()

            customerDao.update(
                existing.copy(
                    debitBalance = nextDebit,
                    creditBalance = nextCredit,
                    balance = nextNet,
                    updatedAt = now,
                ),
            )
            transactionDao.insert(
                BalanceTransactionEntity(
                    customerId = customerId,
                    deltaAmount = 0.0,
                    previousBalance = existing.balance,
                    newBalance = nextNet,
                    type = "تسوية ومقاصة",
                    note = "مقاصة مبلغ ${NormalizationUtils.formatAbsAmount(offset)} بين عليه (${NormalizationUtils.formatAbsAmount(existing.debitBalance)}) وله (${NormalizationUtils.formatAbsAmount(existing.creditBalance)})",
                    timestamp = now,
                ),
            )
        }
    }

    suspend fun confirmCustomerPhone(customerId: Long) {
        database.withTransaction {
            customerDao.confirmPhone(customerId)
            phoneHistoryDao.markConfirmedForCustomer(customerId)
        }
    }

    suspend fun revertCustomerPhone(customerId: Long, defaultCountryCode: String) {
        database.withTransaction {
            val existing = customerDao.getById(customerId) ?: return@withTransaction
            val prev = existing.previousPhone.trim()
            if (prev.isEmpty()) {
                customerDao.confirmPhone(customerId)
                return@withTransaction
            }
            val normPrev = NormalizationUtils.normalizePhone(prev, defaultCountryCode)
            val now = System.currentTimeMillis()
            customerDao.update(
                existing.copy(
                    phone = prev,
                    normalizedPhone = normPrev,
                    previousPhone = existing.phone,
                    phoneChangedAt = now,
                    pendingPhoneConfirmation = false,
                    updatedAt = now,
                ),
            )
            phoneHistoryDao.insert(
                CustomerPhoneHistoryEntity(
                    customerId = customerId,
                    oldPhone = existing.phone,
                    newPhone = prev,
                    sourceLabel = "استرجاع الرقم السابق",
                    confirmed = true,
                    timestamp = now,
                ),
            )
        }
    }

    suspend fun annotateAgainstDatabase(parsed: List<ParsedCsvCustomer>): List<ParsedCsvCustomer> {
        val dbCustomers = customerDao.getAllSnapshot()
        val byNameList = dbCustomers.groupBy { it.normalizedName }
        val byPhone = dbCustomers.filter { it.normalizedPhone.isNotEmpty() }.associateBy { it.normalizedPhone }

        return parsed.map { item ->
            if (item.duplicateReason == DuplicateReason.DUPLICATE_NAME_IN_FILE ||
                item.duplicateReason == DuplicateReason.DUPLICATE_PHONE_IN_FILE
            ) {
                return@map item
            }
            val matchPhone = if (item.normalizedPhone.isNotEmpty()) byPhone[item.normalizedPhone] else null
            val sameNameCandidates = byNameList[item.normalizedName].orEmpty()
            val matchName = when {
                sameNameCandidates.isEmpty() -> null
                item.normalizedPhone.isEmpty() -> sameNameCandidates.first()
                else -> sameNameCandidates.firstOrNull {
                    it.normalizedPhone == item.normalizedPhone || it.normalizedPhone.isEmpty()
                }
            }
            when {
                matchPhone != null -> {
                    val sameName = matchPhone.normalizedName == item.normalizedName
                    val detail = if (sameName) {
                        if (matchPhone.isArchived) "تطابق مطابق (عميل مؤرشف)" else "تطابق بالاسم والرقم"
                    } else {
                        "تطابق برقم الهاتف (${matchPhone.name})"
                    }
                    item.copy(
                        duplicateReason = if (sameName) DuplicateReason.DUPLICATE_NAME_IN_DB else DuplicateReason.DUPLICATE_PHONE_IN_DB,
                        existingCustomerId = matchPhone.id,
                        existingHasPhone = true,
                        existingPhone = matchPhone.phone,
                        phoneChangedFromExisting = false,
                        existingIsArchived = matchPhone.isArchived,
                        matchReasonDetail = detail,
                        previousBalance = matchPhone.balance,
                        selectedForImport = false,
                    )
                }
                matchName != null -> {
                    val missingPhoneInDb = matchName.normalizedPhone.isEmpty() && item.normalizedPhone.isNotEmpty()
                    val phoneChanged = matchName.normalizedPhone.isNotEmpty() &&
                        item.normalizedPhone.isNotEmpty() &&
                        matchName.normalizedPhone != item.normalizedPhone
                    val detail = buildString {
                        append("تطابق بالاسم")
                        if (matchName.isArchived) append(" (عميل مؤرشف)")
                        if (phoneChanged) append(" • رقم جديد")
                        else if (missingPhoneInDb) append(" • استكمال رقم")
                    }
                    item.copy(
                        duplicateReason = DuplicateReason.DUPLICATE_NAME_IN_DB,
                        existingCustomerId = matchName.id,
                        existingHasPhone = matchName.normalizedPhone.isNotEmpty(),
                        existingPhone = matchName.phone,
                        phoneChangedFromExisting = phoneChanged,
                        existingIsArchived = matchName.isArchived,
                        matchReasonDetail = detail,
                        previousBalance = matchName.balance,
                        selectedForImport = missingPhoneInDb,
                    )
                }
                else -> item.copy(
                    duplicateReason = DuplicateReason.NONE,
                    existingCustomerId = null,
                    existingHasPhone = false,
                    existingPhone = "",
                    phoneChangedFromExisting = false,
                    existingIsArchived = false,
                    matchReasonDetail = "عميل جديد",
                    previousBalance = null,
                    selectedForImport = true,
                )
            }
        }
    }

    suspend fun importSelectedCustomers(
        items: List<ParsedCsvCustomer>,
        updateExistingDuplicates: Boolean,
        fillMissingPhones: Boolean = true,
        fileName: String = "",
        sourceLabel: String = "",
        currency: String = "",
        defaultCurrency: String = "ريال يمني",
        fileHashSha256: String = "",
    ): ImportExecutionSummary {
        var inserted = 0
        var updated = 0
        var phonesAdded = 0
        var phonesChanged = 0
        var skipped = 0
        var increasedCount = 0
        var decreasedCount = 0
        val batchChanges = mutableListOf<ImportBatchChangeEntity>()
        val fallbackCurrency = currency.trim().ifEmpty { defaultCurrency.trim().ifEmpty { "ريال يمني" } }

        database.withTransaction {
            val dbCustomers = customerDao.getAllSnapshot().toMutableList()
            val activePre = dbCustomers.filter {
                !it.isArchived && it.currency.ifBlank { fallbackCurrency } == fallbackCurrency
            }
            val prevReceivable = activePre.filter { it.balance > 0.004 }.sumOf { it.balance }
            val prevPayable = activePre.filter { it.balance < -0.004 }.sumOf { abs(it.balance) }

            val byId = dbCustomers.associateByTo(HashMap()) { it.id }
            val byName = dbCustomers.groupBy { it.normalizedName }.mapValuesTo(HashMap()) { it.value.toMutableList() }
            val byPhone = dbCustomers.filter { it.normalizedPhone.isNotEmpty() }
                .associateByTo(HashMap()) { it.normalizedPhone }
            val now = System.currentTimeMillis()
            val batchNote = fileName.ifBlank { sourceLabel.ifBlank { "استيراد ملف" } }

            for (item in items) {
                if (!item.selectedForImport) {
                    skipped++
                    continue
                }
                if (item.duplicateReason == DuplicateReason.DUPLICATE_NAME_IN_FILE ||
                    item.duplicateReason == DuplicateReason.DUPLICATE_PHONE_IN_FILE
                ) {
                    skipped++
                    continue
                }

                val existing = item.existingCustomerId?.let { byId[it] }
                    ?: item.normalizedPhone.takeIf { it.isNotEmpty() }?.let { byPhone[it] }
                    ?: byName[item.normalizedName]?.firstOrNull { cand ->
                        item.normalizedPhone.isEmpty() || cand.normalizedPhone.isEmpty() || cand.normalizedPhone == item.normalizedPhone
                    }

                if (existing != null) {
                    val canAddMissingPhone = fillMissingPhones &&
                        existing.normalizedPhone.isEmpty() &&
                        item.normalizedPhone.isNotEmpty()

                    if (updateExistingDuplicates) {
                        val delta = item.balance - existing.balance
                        val phoneChanged = existing.normalizedPhone.isNotEmpty() &&
                            item.normalizedPhone.isNotEmpty() &&
                            existing.normalizedPhone != item.normalizedPhone
                        val phoneAdded = existing.normalizedPhone.isEmpty() && item.normalizedPhone.isNotEmpty()

                        if (phoneChanged || phoneAdded) {
                            phoneHistoryDao.insert(
                                CustomerPhoneHistoryEntity(
                                    customerId = existing.id,
                                    oldPhone = existing.phone,
                                    newPhone = item.phone,
                                    sourceLabel = "استيراد: $batchNote",
                                    confirmed = !phoneChanged,
                                    timestamp = now,
                                ),
                            )
                        }
                        if (phoneAdded) phonesAdded++
                        if (phoneChanged) phonesChanged++

                        val updatedEntity = existing.copy(
                            phone = item.phone.ifEmpty { existing.phone },
                            normalizedPhone = item.normalizedPhone.ifEmpty { existing.normalizedPhone },
                            previousPhone = if (phoneChanged) existing.phone else existing.previousPhone,
                            phoneChangedAt = if (phoneChanged) now else existing.phoneChangedAt,
                            pendingPhoneConfirmation = if (phoneChanged) true else existing.pendingPhoneConfirmation,
                            arrearsAmount = item.arrearsAmount,
                            currentDebtAmount = item.currentDebtAmount,
                            balance = item.balance,
                            debitBalance = item.debitBalance,
                            creditBalance = item.creditBalance,
                            currency = item.currency.ifEmpty { existing.currency },
                            notes = item.notes.ifEmpty { existing.notes },
                            isArchived = false,
                            archivedAt = null,
                            updatedAt = now,
                        )
                        customerDao.update(updatedEntity)
                        byId[updatedEntity.id] = updatedEntity
                        byName.getOrPut(updatedEntity.normalizedName) { mutableListOf() }.let { list ->
                            list.removeAll { it.id == updatedEntity.id }
                            list.add(updatedEntity)
                        }
                        if (updatedEntity.normalizedPhone.isNotEmpty()) {
                            byPhone[updatedEntity.normalizedPhone] = updatedEntity
                        }

                        if (abs(delta) > 0.004) {
                            transactionDao.insert(
                                BalanceTransactionEntity(
                                    customerId = existing.id,
                                    deltaAmount = delta,
                                    previousBalance = existing.balance,
                                    newBalance = item.balance,
                                    type = "تحديث استيراد",
                                    note = batchNote,
                                    timestamp = now,
                                ),
                            )
                        }
                        val chType = when {
                            delta > 0.004 -> {
                                increasedCount++
                                "INCREASED"
                            }
                            delta < -0.004 -> {
                                decreasedCount++
                                "DECREASED"
                            }
                            phoneAdded -> "PHONE_ADDED"
                            else -> "UPDATED"
                        }
                        batchChanges.add(
                            ImportBatchChangeEntity(
                                batchId = 0L,
                                customerName = existing.name,
                                changeType = chType,
                                previousBalance = existing.balance,
                                newBalance = item.balance,
                                deltaAmount = delta,
                                targetCustomerId = existing.id,
                                prevDebitBalance = existing.debitBalance,
                                prevCreditBalance = existing.creditBalance,
                                prevArrearsAmount = existing.arrearsAmount,
                                prevCurrentDebtAmount = existing.currentDebtAmount,
                                prevPhone = existing.phone,
                                prevNormalizedPhone = existing.normalizedPhone,
                                prevPreviousPhone = existing.previousPhone,
                                prevNotes = existing.notes,
                            ),
                        )
                        updated++
                    } else if (canAddMissingPhone) {
                        val enriched = existing.copy(
                            phone = item.phone,
                            normalizedPhone = item.normalizedPhone,
                            notes = existing.notes.ifEmpty { item.notes },
                            updatedAt = now,
                        )
                        customerDao.update(enriched)
                        byId[enriched.id] = enriched
                        byName.getOrPut(enriched.normalizedName) { mutableListOf() }.let { list ->
                            list.removeAll { it.id == enriched.id }
                            list.add(enriched)
                        }
                        byPhone[enriched.normalizedPhone] = enriched
                        phoneHistoryDao.insert(
                            CustomerPhoneHistoryEntity(
                                customerId = existing.id,
                                oldPhone = "",
                                newPhone = item.phone,
                                sourceLabel = "استيراد: $batchNote",
                                confirmed = true,
                                timestamp = now,
                            ),
                        )
                        batchChanges.add(
                            ImportBatchChangeEntity(
                                batchId = 0L,
                                customerName = existing.name,
                                changeType = "PHONE_ADDED",
                                previousBalance = existing.balance,
                                newBalance = existing.balance,
                                deltaAmount = 0.0,
                                targetCustomerId = existing.id,
                                prevDebitBalance = existing.debitBalance,
                                prevCreditBalance = existing.creditBalance,
                                prevArrearsAmount = existing.arrearsAmount,
                                prevCurrentDebtAmount = existing.currentDebtAmount,
                                prevPhone = existing.phone,
                                prevNormalizedPhone = existing.normalizedPhone,
                                prevPreviousPhone = existing.previousPhone,
                                prevNotes = existing.notes,
                            ),
                        )
                        phonesAdded++
                    } else {
                        skipped++
                    }
                    continue
                }

                val newEntity = CustomerEntity(
                    name = item.name,
                    normalizedName = item.normalizedName,
                    phone = item.phone,
                    normalizedPhone = item.normalizedPhone,
                    arrearsAmount = item.arrearsAmount,
                    currentDebtAmount = item.currentDebtAmount,
                    balance = item.balance,
                    debitBalance = item.debitBalance,
                    creditBalance = item.creditBalance,
                    currency = item.currency.ifEmpty { fallbackCurrency },
                    notes = item.notes,
                    createdAt = now,
                    updatedAt = now,
                )
                val newId = customerDao.insert(newEntity)
                val persisted = newEntity.copy(id = newId)
                byId[persisted.id] = persisted
                byName.getOrPut(persisted.normalizedName) { mutableListOf() }.add(persisted)
                if (persisted.normalizedPhone.isNotEmpty()) {
                    byPhone[persisted.normalizedPhone] = persisted
                }
                if (persisted.phone.isNotEmpty()) {
                    phoneHistoryDao.insert(
                        CustomerPhoneHistoryEntity(
                            customerId = newId,
                            oldPhone = "",
                            newPhone = persisted.phone,
                            sourceLabel = "استيراد: $batchNote",
                            confirmed = true,
                            timestamp = now,
                        ),
                    )
                }
                if (abs(persisted.balance) > 0.004 || persisted.debitBalance > 0.004 || persisted.creditBalance > 0.004) {
                    transactionDao.insert(
                        BalanceTransactionEntity(
                            customerId = newId,
                            deltaAmount = persisted.balance,
                            previousBalance = 0.0,
                            newBalance = persisted.balance,
                            type = "رصيد استيراد",
                            note = batchNote,
                            timestamp = now,
                        ),
                    )
                }
                batchChanges.add(
                    ImportBatchChangeEntity(
                        batchId = 0L,
                        customerName = persisted.name,
                        changeType = "NEW",
                        previousBalance = 0.0,
                        newBalance = persisted.balance,
                        deltaAmount = persisted.balance,
                        targetCustomerId = newId,
                    ),
                )
                inserted++
            }

            if (fileName.isNotEmpty() || inserted > 0 || updated > 0 || phonesAdded > 0) {
                val afterCustomers = customerDao.getAllSnapshot().filter {
                    !it.isArchived && it.currency.ifBlank { fallbackCurrency } == fallbackCurrency
                }
                val afterReceivable = afterCustomers.filter { it.balance > 0.004 }.sumOf { it.balance }
                val afterPayable = afterCustomers.filter { it.balance < -0.004 }.sumOf { abs(it.balance) }
                val batchId = importBatchDao.insertBatch(
                    ImportBatchEntity(
                        fileName = batchNote,
                        sourceLabel = sourceLabel.ifBlank { "استيراد" },
                        currency = fallbackCurrency,
                        totalInFile = items.size,
                        insertedCount = inserted,
                        updatedCount = updated,
                        phonesAddedCount = phonesAdded,
                        skippedCount = skipped,
                        totalReceivable = afterReceivable,
                        totalPayable = afterPayable,
                        deltaReceivable = afterReceivable - prevReceivable,
                        deltaPayable = afterPayable - prevPayable,
                        increasedCount = increasedCount,
                        decreasedCount = decreasedCount,
                        fileHashSha256 = fileHashSha256,
                        timestamp = now,
                    ),
                )
                if (batchChanges.isNotEmpty()) {
                    val sortedChanges = batchChanges
                        .sortedByDescending { abs(it.deltaAmount) }
                        .map { it.copy(batchId = batchId) }
                    sortedChanges.chunked(500).forEach { chunk ->
                        importBatchDao.insertChanges(chunk)
                    }
                }
            }
        }

        return ImportExecutionSummary(
            inserted = inserted,
            updated = updated,
            phonesAdded = phonesAdded,
            phonesChanged = phonesChanged,
            skipped = skipped,
            increasedCount = increasedCount,
            decreasedCount = decreasedCount,
        )
    }

    /**
     * Safely rolls back ONLY the most recent active import batch inside a single atomic Room transaction.
     */
    suspend fun rollbackImportBatch(batchId: Long): RollbackBatchResult {
        return database.withTransaction {
            val latest = importBatchDao.getLatestActiveBatch()
                ?: return@withTransaction RollbackBatchResult.Error("لا توجد عملية استيراد نشطة للتراجع عنها")
            if (latest.id != batchId) {
                return@withTransaction RollbackBatchResult.Error("يمكن التراجع عن أحدث عملية استيراد فقط حفاظاً على تناسق الأرصدة")
            }

            val changes = importBatchDao.getChangesForBatchSnapshot(batchId)
            var restoredCount = 0
            var removedCount = 0
            val now = System.currentTimeMillis()

            for (ch in changes) {
                if (ch.targetCustomerId <= 0L) continue
                when (ch.changeType) {
                    "NEW" -> {
                        val cust = customerDao.getById(ch.targetCustomerId)
                        if (cust != null) {
                            phoneHistoryDao.deleteForCustomer(cust.id)
                            transactionDao.deleteForCustomer(cust.id)
                            sendLogDao.deleteForCustomer(cust.id)
                            customerDao.deleteById(cust.id)
                            removedCount++
                        }
                    }
                    "INCREASED", "DECREASED", "UPDATED", "PHONE_ADDED" -> {
                        val existing = customerDao.getById(ch.targetCustomerId) ?: continue
                        val prevNet = ch.prevDebitBalance - ch.prevCreditBalance
                        customerDao.update(
                            existing.copy(
                                balance = if (abs(prevNet) > 0.004 || abs(ch.previousBalance) < 0.004) prevNet else ch.previousBalance,
                                debitBalance = ch.prevDebitBalance,
                                creditBalance = ch.prevCreditBalance,
                                arrearsAmount = ch.prevArrearsAmount,
                                currentDebtAmount = ch.prevCurrentDebtAmount,
                                phone = ch.prevPhone,
                                normalizedPhone = ch.prevNormalizedPhone,
                                previousPhone = ch.prevPreviousPhone,
                                pendingPhoneConfirmation = false,
                                notes = ch.prevNotes,
                                updatedAt = now,
                            ),
                        )
                        restoredCount++
                    }
                }
            }

            transactionDao.deleteForBatch(latest.timestamp, "تحديث استيراد")
            transactionDao.deleteForBatch(latest.timestamp, "رصيد استيراد")
            importBatchDao.markRolledBack(batchId, now)
            RollbackBatchResult.Success(restoredCount = restoredCount, removedCount = removedCount)
        }
    }

    suspend fun applyContactPhoneMatches(matches: List<ContactPhoneMatch>): Int {
        if (matches.isEmpty()) return 0
        var applied = 0
        database.withTransaction {
            val all = customerDao.getAllSnapshot()
            val usedPhones = all.mapNotNull { it.normalizedPhone.takeIf(String::isNotEmpty) }.toMutableSet()
            val byId = all.associateBy { it.id }
            val now = System.currentTimeMillis()
            for (match in matches) {
                if (!match.selected || match.normalizedPhone.isEmpty()) continue
                val existing = byId[match.customerId] ?: continue
                if (existing.normalizedPhone.isNotEmpty()) continue
                if (!usedPhones.add(match.normalizedPhone)) continue
                customerDao.update(
                    existing.copy(
                        phone = match.formattedPhone,
                        normalizedPhone = match.normalizedPhone,
                        pendingPhoneConfirmation = true,
                        updatedAt = now,
                    ),
                )
                phoneHistoryDao.insert(
                    CustomerPhoneHistoryEntity(
                        customerId = existing.id,
                        oldPhone = "",
                        newPhone = match.formattedPhone,
                        sourceLabel = "مطابقة جهات الاتصال",
                        confirmed = false,
                        timestamp = now,
                    ),
                )
                applied++
            }
        }
        return applied
    }

    suspend fun setCustomerExcluded(customerId: Long, excluded: Boolean) {
        customerDao.setExcluded(customerId, excluded)
    }

    suspend fun setCustomerArchived(customerId: Long, archived: Boolean) {
        val now = System.currentTimeMillis()
        customerDao.setArchived(
            id = customerId,
            archived = archived,
            archivedAt = if (archived) now else null,
            updatedAt = now,
        )
    }

    suspend fun deleteCustomerSafely(customerId: Long, forceDeleteArchived: Boolean = false): DeleteCustomerOutcome {
        return database.withTransaction {
            val existing = customerDao.getById(customerId) ?: return@withTransaction DeleteCustomerOutcome.Deleted
            val hasBalance = abs(existing.balance) > 0.004 || existing.debitBalance > 0.004 || existing.creditBalance > 0.004
            val txCount = transactionDao.countForCustomer(customerId)
            if ((hasBalance || txCount > 0) && !existing.isArchived && !forceDeleteArchived) {
                return@withTransaction DeleteCustomerOutcome.BlockedNeedsArchive(
                    "العميل لديه رصيد أو حركات مالية مرتبطة — انقله إلى الأرشيف حفاظاً على سلامة السجل المحاسبي",
                )
            }
            phoneHistoryDao.deleteForCustomer(customerId)
            transactionDao.deleteForCustomer(customerId)
            sendLogDao.deleteForCustomer(customerId)
            customerDao.deleteById(customerId)
            DeleteCustomerOutcome.Deleted
        }
    }

    suspend fun deleteCustomersBatch(customerIds: Set<Long>): BatchDeleteOutcome {
        if (customerIds.isEmpty()) return BatchDeleteOutcome(0, 0)
        var deletedCount = 0
        var blockedCount = 0
        database.withTransaction {
            for (customerId in customerIds) {
                val existing = customerDao.getById(customerId) ?: continue
                val hasBalance = abs(existing.balance) > 0.004 || existing.debitBalance > 0.004 || existing.creditBalance > 0.004
                val txCount = transactionDao.countForCustomer(customerId)
                if ((hasBalance || txCount > 0) && !existing.isArchived) {
                    blockedCount++
                    continue
                }
                phoneHistoryDao.deleteForCustomer(customerId)
                transactionDao.deleteForCustomer(customerId)
                sendLogDao.deleteForCustomer(customerId)
                customerDao.deleteById(customerId)
                deletedCount++
            }
        }
        return BatchDeleteOutcome(deletedCount = deletedCount, blockedCount = blockedCount)
    }

    suspend fun archiveCustomersBatch(customerIds: Set<Long>) {
        if (customerIds.isEmpty()) return
        val now = System.currentTimeMillis()
        database.withTransaction {
            for (customerId in customerIds) {
                customerDao.setArchived(
                    id = customerId,
                    archived = true,
                    archivedAt = now,
                    updatedAt = now,
                )
            }
        }
    }

    suspend fun deleteAllCustomers() {
        database.withTransaction {
            phoneHistoryDao.clearAll()
            transactionDao.clearAll()
            sendLogDao.clearAll()
            importBatchDao.clearAllChanges()
            importBatchDao.clearAllBatches()
            customerDao.deleteAll()
        }
    }

    suspend fun saveTemplate(
        editingId: Long?,
        title: String,
        body: String,
        makeDefault: Boolean,
        targetDirection: String = "BOTH",
    ): Long {
        val cleanTitle = title.trim().ifEmpty { "قالب رسالة" }
        val cleanBody = body.trim()
        return if (editingId == null) {
            val id = templateDao.insert(
                MessageTemplateEntity(
                    title = cleanTitle,
                    body = cleanBody,
                    isDefault = makeDefault,
                    targetDirection = targetDirection,
                ),
            )
            if (makeDefault) templateDao.setDefault(id)
            id
        } else {
            templateDao.update(
                MessageTemplateEntity(
                    id = editingId,
                    title = cleanTitle,
                    body = cleanBody,
                    isDefault = makeDefault,
                    targetDirection = targetDirection,
                ),
            )
            if (makeDefault) templateDao.setDefault(editingId)
            editingId
        }
    }

    suspend fun setDefaultTemplate(id: Long) {
        templateDao.setDefault(id)
    }

    suspend fun deleteTemplate(id: Long) {
        templateDao.deleteById(id)
    }

    suspend fun recordSendAttempt(
        customerId: Long,
        customerName: String,
        phone: String,
        renderedMessage: String,
        status: String,
        errorReason: String? = null,
    ) {
        val now = System.currentTimeMillis()
        sendLogDao.insert(
            SendLogEntity(
                customerId = customerId,
                customerName = customerName,
                phone = phone,
                renderedMessage = renderedMessage,
                status = status,
                errorReason = errorReason,
                timestamp = now,
            ),
        )
        customerDao.updateMessageStatus(customerId, now, status)
    }

    suspend fun clearSendLogs() {
        sendLogDao.clearAll()
    }

    suspend fun buildBackupPayload(settings: AppSettings): BackupPayload {
        return database.withTransaction {
            BackupPayload(
                formatVersion = 1,
                createdAt = System.currentTimeMillis(),
                settings = settings,
                customers = customerDao.getAllSnapshot(),
                phoneHistory = phoneHistoryDao.getAllSnapshot(),
                transactions = transactionDao.getAllSnapshot(),
                templates = templateDao.getAllSnapshot(),
                sendLogs = sendLogDao.getAllSnapshot(),
                importBatches = importBatchDao.getAllBatchesSnapshot(),
                importBatchChanges = importBatchDao.getAllChangesSnapshot(),
            )
        }
    }

    suspend fun restoreBackupPayload(payload: BackupPayload) {
        database.withTransaction {
            phoneHistoryDao.clearAll()
            transactionDao.clearAll()
            sendLogDao.clearAll()
            importBatchDao.clearAllChanges()
            importBatchDao.clearAllBatches()
            templateDao.clearAll()
            customerDao.deleteAll()

            if (payload.customers.isNotEmpty()) customerDao.insertAll(payload.customers)
            if (payload.phoneHistory.isNotEmpty()) phoneHistoryDao.insertAll(payload.phoneHistory)
            if (payload.transactions.isNotEmpty()) transactionDao.insertAll(payload.transactions)
            if (payload.templates.isNotEmpty()) templateDao.insertAll(payload.templates)
            if (payload.sendLogs.isNotEmpty()) sendLogDao.insertAll(payload.sendLogs)
            if (payload.importBatches.isNotEmpty()) importBatchDao.insertAllBatches(payload.importBatches)
            if (payload.importBatchChanges.isNotEmpty()) importBatchDao.insertChanges(payload.importBatchChanges)
        }
    }
}
