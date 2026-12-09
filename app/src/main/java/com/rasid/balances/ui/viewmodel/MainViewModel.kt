package com.rasid.balances.ui.viewmodel

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.rasid.balances.BuildConfig
import com.rasid.balances.RasidApplication
import com.rasid.balances.automation.AutomationMode
import com.rasid.balances.automation.AutomationSnapshot
import com.rasid.balances.automation.DirectSmsSender
import com.rasid.balances.automation.WhatsAppAutomationManager
import com.rasid.balances.update.AppUpdateInfo
import com.rasid.balances.update.AppUpdater
import com.rasid.balances.update.UpdateCheckResult
import java.io.File
import com.rasid.balances.data.local.BalanceTransactionEntity
import com.rasid.balances.data.local.CustomerEntity
import com.rasid.balances.data.local.CustomerPhoneHistoryEntity
import com.rasid.balances.data.local.ImportBatchChangeEntity
import com.rasid.balances.data.local.ImportBatchEntity
import com.rasid.balances.data.local.MessageTemplateEntity
import com.rasid.balances.data.local.SendLogEntity
import com.rasid.balances.data.prefs.AppSettings
import com.rasid.balances.data.prefs.AppThemeMode
import com.rasid.balances.data.prefs.WhatsAppAppMode
import com.rasid.balances.data.repository.DeleteCustomerOutcome
import com.rasid.balances.data.repository.FinancialAdjustmentMode
import com.rasid.balances.data.repository.RollbackBatchResult
import com.rasid.balances.data.repository.SaveCustomerResult
import com.rasid.balances.util.BackupInspectOutcome
import com.rasid.balances.util.BackupManager
import com.rasid.balances.util.BackupPayload
import com.rasid.balances.util.BackupVerificationSummary
import com.rasid.balances.util.BalanceDirection
import com.rasid.balances.util.ColumnRole
import com.rasid.balances.util.ContactMatcher
import com.rasid.balances.util.ContactPhoneMatch
import com.rasid.balances.util.CsvExporter
import com.rasid.balances.util.CsvParseResult
import com.rasid.balances.util.CsvParser
import com.rasid.balances.util.DuplicateReason
import com.rasid.balances.util.ImportFileRouter
import com.rasid.balances.util.ImportParseOutcome
import com.rasid.balances.util.ImportSkippedRow
import com.rasid.balances.util.NormalizationUtils
import com.rasid.balances.util.ParsedCsvCustomer
import com.rasid.balances.util.PermissionHelper
import com.rasid.balances.util.RawTabularWorkbook
import com.rasid.balances.util.SupportedImportType
import com.rasid.balances.util.TemplateEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

enum class CustomerFilterTab(val label: String) {
    ALL("الكل"),
    OVERDUE("متأخرون"),
    OWE("عليهم"),
    OWED_TO("لهم"),
    SETTLED("مسدّد"),
    NO_PHONE("بدون رقم"),
    ARCHIVED("الأرشيف"),
}

enum class CustomerSortOrder(val label: String) {
    NAME_ASC("أبجدي"),
    HIGHEST_OWE("الأعلى عليهم"),
    HIGHEST_ARREARS("الأعلى متأخرات"),
    HIGHEST_OWED_TO("الأعلى لهم"),
}

enum class ImportStep {
    IDLE,
    RAW_TABLE_MAPPING,
    COMPARISON_PREVIEW,
}

enum class ImportPreviewFilter(val label: String) {
    ALL("الكل"),
    CHANGED("المتغيرة"),
    NEW_ONLY("جديد"),
    DUPLICATES("مكرر"),
    WITH_PHONE("بأرقام"),
    UNREADABLE("غير مقروءة"),
}

enum class BroadcastFilter(val label: String) {
    ELIGIBLE("المتاحون"),
    OWE_ONLY("عليهم"),
    OWED_TO_ONLY("لهم"),
    PENDING_PHONE("تأكيد رقم"),
    EXCLUDED("المستثنون"),
}

data class ImportUiState(
    val isLoading: Boolean = false,
    val isImporting: Boolean = false,
    val step: ImportStep = ImportStep.IDLE,
    val sourceFileName: String = "",
    val sourceLabel: String = "",
    val fileHashSha256: String = "",
    val detectedCurrency: String? = null,
    val workbook: RawTabularWorkbook? = null,
    val selectedSheetIndex: Int = 0,
    val headerRowIndex: Int = -1,
    val columnRoles: Map<Int, ColumnRole> = emptyMap(),
    val overrideCurrency: String? = null,
    val previewItems: List<ParsedCsvCustomer> = emptyList(),
    val unreadableRows: List<ImportSkippedRow> = emptyList(),
    val duplicateFileBatch: ImportBatchEntity? = null,
    val allowDuplicateFileReimport: Boolean = false,
    val filter: ImportPreviewFilter = ImportPreviewFilter.ALL,
    val updateExistingDuplicates: Boolean = false,
    val fillMissingPhones: Boolean = true,
) {
    val totalCount: Int get() = previewItems.size
    val newCount: Int get() = previewItems.count { !it.isDuplicate }
    val duplicateCount: Int get() = previewItems.count { it.isDuplicate }
    val unreadableCount: Int get() = unreadableRows.size
    val changedBalanceCount: Int
        get() = previewItems.count { it.previousBalance != null && it.hasBalanceChanged }
    val increasedBalanceCount: Int
        get() = previewItems.count { (it.balanceDelta ?: 0.0) > 0.004 }
    val decreasedBalanceCount: Int
        get() = previewItems.count { (it.balanceDelta ?: 0.0) < -0.004 }
    val netBalanceDelta: Double
        get() = previewItems.sumOf { it.balanceDelta ?: 0.0 }
    val phoneChangeCount: Int
        get() = previewItems.count { it.phoneChangedFromExisting }
    val duplicateWithPhoneFillCount: Int
        get() = previewItems.count {
            it.duplicateReason == DuplicateReason.DUPLICATE_NAME_IN_DB &&
                !it.existingHasPhone &&
                it.normalizedPhone.isNotEmpty()
        }
    val selectedCount: Int get() = previewItems.count { it.selectedForImport }
    val withPhoneCount: Int get() = previewItems.count { it.normalizedPhone.isNotEmpty() }
    val previewOweTotal: Double get() = previewItems.filter { !it.isDuplicate && it.balance > 0.004 }.sumOf { it.balance }
    val previewOwedToTotal: Double get() = previewItems.filter { !it.isDuplicate && it.balance < -0.004 }.sumOf { abs(it.balance) }
    val isDuplicateBlocked: Boolean
        get() = duplicateFileBatch != null && !allowDuplicateFileReimport
}

data class ContactMatchUiState(
    val showSheet: Boolean = false,
    val isScanning: Boolean = false,
    val isApplying: Boolean = false,
    val scannedContactsCount: Int = 0,
    val missingCustomersCount: Int = 0,
    val matches: List<ContactPhoneMatch> = emptyList(),
) {
    val selectedCount: Int get() = matches.count { it.selected }
}

data class BackupUiState(
    val isBusy: Boolean = false,
    val showInspectSheet: Boolean = false,
    val pendingBytes: ByteArray? = null,
    val isRestoreIntent: Boolean = false,
    val needsPasswordPrompt: Boolean = false,
    val wrongPasswordError: Boolean = false,
    val errorMessage: String? = null,
    val verifiedSummary: BackupVerificationSummary? = null,
    val verifiedPayload: BackupPayload? = null,
)

data class UiToastBanner(
    val id: Long,
    val message: String,
    val isError: Boolean = false,
)

enum class AppUpdatePhase {
    IDLE,
    CHECKING,
    UP_TO_DATE,
    AVAILABLE,
    DOWNLOADING,
    READY_TO_INSTALL,
    ERROR,
}

data class AppUpdateUiState(
    val phase: AppUpdatePhase = AppUpdatePhase.IDLE,
    val showDialog: Boolean = false,
    val info: AppUpdateInfo? = null,
    val downloadPercent: Int = 0,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val downloadedApkPath: String = "",
    val signatureMatchesCurrent: Boolean = true,
    val needsUnknownSourcesPermission: Boolean = false,
    val errorMessage: String? = null,
)

data class CustomersStats(
    val currency: String = "ريال يمني",
    val currencyCustomerCount: Int = 0,
    val totalCount: Int = 0,
    val totalReceivable: Double = 0.0,
    val totalPayable: Double = 0.0,
    val oweCount: Int = 0,
    val owedToCount: Int = 0,
    val settledCount: Int = 0,
    val missingPhoneCount: Int = 0,
    val overdueCount: Int = 0,
    val overdueTotalAmount: Double = 0.0,
    val arrearsTotalAmount: Double = 0.0,
    val archivedCount: Int = 0,
    val dualSideCount: Int = 0,
    val pendingPhoneConfirmCount: Int = 0,
    val topOverdueCustomers: List<CustomerEntity> = emptyList(),
) {
    val netBalance: Double get() = totalReceivable - totalPayable
    val withPhoneCount: Int get() = (totalCount - missingPhoneCount).coerceAtLeast(0)
    val phoneCoveragePercent: Int
        get() = if (totalCount > 0) (((totalCount - archivedPhoneMissingSafe()).coerceAtLeast(0) * 100) / totalCount) else 0

    private fun archivedPhoneMissingSafe(): Int = missingPhoneCount
}

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as RasidApplication
    private val repo = app.customerRepository
    private val settingsRepo = app.settingsRepository

    val settings: StateFlow<AppSettings> = settingsRepo.settings
    val allCustomers: StateFlow<List<CustomerEntity>> = repo.observeCustomers()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val templates: StateFlow<List<MessageTemplateEntity>> = repo.observeTemplates()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val sendLogs: StateFlow<List<SendLogEntity>> = repo.observeSendLogs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val importBatches: StateFlow<List<ImportBatchEntity>> = repo.observeImportBatches()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val automationSnapshot: StateFlow<AutomationSnapshot> = WhatsAppAutomationManager.snapshot

    private val _selectedBatchIdForDetail = MutableStateFlow<Long?>(null)
    val selectedBatchDetail: StateFlow<ImportBatchEntity?> = combine(
        importBatches,
        _selectedBatchIdForDetail,
    ) { list, id ->
        id?.let { target -> list.firstOrNull { it.id == target } }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val selectedBatchChanges: Flow<List<ImportBatchChangeEntity>> =
        _selectedBatchIdForDetail.flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else repo.observeImportBatchChanges(id)
        }

    private val _customerSearch = MutableStateFlow("")
    val customerSearch: StateFlow<String> = _customerSearch.asStateFlow()

    private val _customerFilter = MutableStateFlow(CustomerFilterTab.ALL)
    val customerFilter: StateFlow<CustomerFilterTab> = _customerFilter.asStateFlow()

    private val _customerSort = MutableStateFlow(CustomerSortOrder.NAME_ASC)
    val customerSort: StateFlow<CustomerSortOrder> = _customerSort.asStateFlow()

    fun isCustomerOverdueAlert(customer: CustomerEntity, threshold: Double = settings.value.overdueAlertThreshold): Boolean {
        if (customer.isArchived || customer.balance <= 0.004) return false
        return customer.arrearsAmount > 0.004 || (threshold > 0.004 && customer.balance >= threshold)
    }

    val filteredCustomers: StateFlow<List<CustomerEntity>> = combine(
        allCustomers,
        _customerSearch,
        _customerFilter,
        _customerSort,
        settings,
    ) { list, query, filter, sort, st ->
        val filtered = list.filter { c ->
            val matchesFilter = when (filter) {
                CustomerFilterTab.ARCHIVED -> c.isArchived
                CustomerFilterTab.ALL -> !c.isArchived
                CustomerFilterTab.OVERDUE -> !c.isArchived && isCustomerOverdueAlert(c, st.overdueAlertThreshold)
                CustomerFilterTab.OWE -> !c.isArchived && NormalizationUtils.directionOf(c.balance) == BalanceDirection.DEBIT_ON_CUSTOMER
                CustomerFilterTab.OWED_TO -> !c.isArchived && NormalizationUtils.directionOf(c.balance) == BalanceDirection.CREDIT_TO_CUSTOMER
                CustomerFilterTab.SETTLED -> !c.isArchived && NormalizationUtils.directionOf(c.balance) == BalanceDirection.SETTLED
                CustomerFilterTab.NO_PHONE -> !c.isArchived && c.normalizedPhone.isEmpty()
            }
            if (!matchesFilter) return@filter false
            NormalizationUtils.matchesCustomerSearch(
                name = c.name,
                phone = c.phone,
                normalizedPhone = c.normalizedPhone,
                query = query,
            )
        }

        when (sort) {
            CustomerSortOrder.NAME_ASC -> filtered
            CustomerSortOrder.HIGHEST_OWE -> filtered.sortedByDescending { it.balance }
            CustomerSortOrder.HIGHEST_ARREARS -> filtered.sortedByDescending {
                if (it.arrearsAmount > 0.004) it.arrearsAmount * 1000.0 + it.balance else it.balance
            }
            CustomerSortOrder.HIGHEST_OWED_TO -> filtered.sortedBy { it.balance }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _selectedStatsCurrency = MutableStateFlow<String?>(null)
    val availableCurrencies: StateFlow<List<String>> = combine(allCustomers, settings) { list, st ->
        val active = list.filter { !it.isArchived }
        val grouped = active.groupingBy { it.currency.ifBlank { st.defaultCurrency } }.eachCount()
        val sorted = grouped.entries
            .sortedWith(
                compareByDescending<Map.Entry<String, Int>> { it.key == st.defaultCurrency }
                    .thenByDescending { it.value },
            )
            .map { it.key }
        sorted.ifEmpty { listOf(st.defaultCurrency) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), listOf("ريال يمني"))

    val activeStatsCurrency: StateFlow<String> = combine(
        availableCurrencies,
        _selectedStatsCurrency,
        settings,
    ) { list, chosen, st ->
        when {
            chosen != null && chosen in list -> chosen
            st.defaultCurrency in list -> st.defaultCurrency
            else -> list.firstOrNull() ?: st.defaultCurrency
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "ريال يمني")

    fun setSelectedStatsCurrency(currency: String) {
        _selectedStatsCurrency.value = currency
    }

    val customerStats: StateFlow<CustomersStats> = combine(
        allCustomers,
        settings,
        activeStatsCurrency,
    ) { list, st, targetCurrency ->
        var oweSum = 0.0
        var owedToSum = 0.0
        var oweCount = 0
        var owedToCount = 0
        var settledCount = 0
        var currencyCustomerCount = 0
        var noPhone = 0
        var overdueCount = 0
        var overdueTotal = 0.0
        var arrearsTotal = 0.0
        var archivedCount = 0
        var dualSideCount = 0
        var pendingPhoneCount = 0
        val overdueList = mutableListOf<CustomerEntity>()

        for (c in list) {
            if (c.isArchived) {
                archivedCount++
                continue
            }
            if (c.normalizedPhone.isEmpty()) noPhone++
            if (c.hasDualSides) dualSideCount++
            if (c.pendingPhoneConfirmation) pendingPhoneCount++

            val custCurr = c.currency.ifBlank { st.defaultCurrency }
            if (custCurr != targetCurrency) continue

            currencyCustomerCount++
            when (NormalizationUtils.directionOf(c.balance)) {
                BalanceDirection.DEBIT_ON_CUSTOMER -> {
                    oweSum += c.balance
                    oweCount++
                }
                BalanceDirection.CREDIT_TO_CUSTOMER -> {
                    owedToSum += abs(c.balance)
                    owedToCount++
                }
                BalanceDirection.SETTLED -> settledCount++
            }
            if (c.arrearsAmount > 0.004) arrearsTotal += c.arrearsAmount
            if (isCustomerOverdueAlert(c, st.overdueAlertThreshold)) {
                overdueCount++
                overdueTotal += c.balance
                overdueList.add(c)
            }
        }
        val activeTotal = list.size - archivedCount
        val topOverdue = overdueList
            .sortedWith(
                compareByDescending<CustomerEntity> { it.arrearsAmount > 0.004 }
                    .thenByDescending { it.arrearsAmount }
                    .thenByDescending { it.balance },
            )
            .take(8)

        CustomersStats(
            currency = targetCurrency,
            currencyCustomerCount = currencyCustomerCount,
            totalCount = activeTotal,
            totalReceivable = oweSum,
            totalPayable = owedToSum,
            oweCount = oweCount,
            owedToCount = owedToCount,
            settledCount = settledCount,
            missingPhoneCount = noPhone,
            overdueCount = overdueCount,
            overdueTotalAmount = overdueTotal,
            arrearsTotalAmount = arrearsTotal,
            archivedCount = archivedCount,
            dualSideCount = dualSideCount,
            pendingPhoneConfirmCount = pendingPhoneCount,
            topOverdueCustomers = topOverdue,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), CustomersStats())

    private val _selectedCustomerIdForDetail = MutableStateFlow<Long?>(null)
    val selectedCustomerDetail: StateFlow<CustomerEntity?> = combine(
        allCustomers,
        _selectedCustomerIdForDetail,
    ) { list, id ->
        id?.let { target -> list.firstOrNull { it.id == target } }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val selectedCustomerTransactions: Flow<List<BalanceTransactionEntity>> =
        _selectedCustomerIdForDetail.flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else repo.observeCustomerTransactions(id)
        }

    val selectedCustomerSendLogs: Flow<List<SendLogEntity>> =
        _selectedCustomerIdForDetail.flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else repo.observeCustomerSendLogs(id)
        }

    val selectedCustomerPhoneHistory: Flow<List<CustomerPhoneHistoryEntity>> =
        _selectedCustomerIdForDetail.flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else repo.observeCustomerPhoneHistory(id)
        }

    private val _importState = MutableStateFlow(ImportUiState())
    val importState: StateFlow<ImportUiState> = _importState.asStateFlow()

    private val _contactMatchState = MutableStateFlow(ContactMatchUiState())
    val contactMatchState: StateFlow<ContactMatchUiState> = _contactMatchState.asStateFlow()

    private val _backupState = MutableStateFlow(BackupUiState())
    val backupState: StateFlow<BackupUiState> = _backupState.asStateFlow()

    private val _broadcastSearch = MutableStateFlow("")
    val broadcastSearch: StateFlow<String> = _broadcastSearch.asStateFlow()

    private val _broadcastFilter = MutableStateFlow(BroadcastFilter.ELIGIBLE)
    val broadcastFilter: StateFlow<BroadcastFilter> = _broadcastFilter.asStateFlow()

    private val _selectedRecipientIds = MutableStateFlow<Set<Long>>(emptySet())
    val selectedRecipientIds: StateFlow<Set<Long>> = _selectedRecipientIds.asStateFlow()

    private var hasInitializedRecipientSelection = false

    private val _floatingToast = MutableStateFlow<UiToastBanner?>(null)
    val floatingToast: StateFlow<UiToastBanner?> = _floatingToast.asStateFlow()
    private var toastDismissJob: Job? = null

    private val _updateState = MutableStateFlow(AppUpdateUiState())
    val updateState: StateFlow<AppUpdateUiState> = _updateState.asStateFlow()
    private var updateDownloadJob: Job? = null
    @Volatile
    private var cancelUpdateDownloadFlag = false
    private var didAutoCheckUpdateOnLaunch = false

    init {
        viewModelScope.launch {
            allCustomers.collect { list ->
                val validIds = list.filter {
                    !it.isArchived && it.normalizedPhone.isNotEmpty() && !it.excludedFromBroadcast
                }.map { it.id }.toSet()
                if (!hasInitializedRecipientSelection && list.isNotEmpty()) {
                    hasInitializedRecipientSelection = true
                    _selectedRecipientIds.value = validIds
                } else {
                    _selectedRecipientIds.update { current -> current.intersect(validIds) }
                }
            }
        }
        viewModelScope.launch {
            combine(templates, settings) { list, st -> list to st }.collect { (list, st) ->
                if (list.isNotEmpty() && list.none { it.id == st.selectedTemplateId }) {
                    val def = list.firstOrNull { it.isDefault } ?: list.first()
                    settingsRepo.updateSelectedTemplateId(def.id)
                }
                if (list.isNotEmpty() && list.none { it.id == st.selectedDebitTemplateId }) {
                    val defDebit = list.firstOrNull { it.targetDirection == "DEBIT" }
                        ?: list.firstOrNull { it.isDefault }
                        ?: list.first()
                    settingsRepo.updateSelectedDebitTemplateId(defDebit.id)
                }
                if (list.isNotEmpty() && list.none { it.id == st.selectedCreditTemplateId }) {
                    val defCredit = list.firstOrNull { it.targetDirection == "CREDIT" }
                        ?: list.firstOrNull { it.isDefault }
                        ?: list.first()
                    settingsRepo.updateSelectedCreditTemplateId(defCredit.id)
                }
            }
        }
    }

    fun setCustomerSearch(query: String) {
        _customerSearch.value = query
    }

    fun setCustomerFilter(tab: CustomerFilterTab) {
        _customerFilter.value = tab
    }

    fun cycleCustomerSort() {
        val entries = CustomerSortOrder.entries
        val nextIdx = (entries.indexOf(_customerSort.value) + 1) % entries.size
        _customerSort.value = entries[nextIdx]
    }

    fun openCustomerDetail(id: Long?) {
        _selectedCustomerIdForDetail.value = id
    }

    fun saveCustomer(
        editingId: Long?,
        name: String,
        phone: String,
        debitAmountStr: String,
        creditAmountStr: String,
        arrearsStr: String,
        debtStr: String,
        currency: String,
        notes: String,
        excluded: Boolean,
        onResult: (SaveCustomerResult) -> Unit,
    ) {
        viewModelScope.launch {
            val debitVal = abs(NormalizationUtils.parseLocalizedNumber(debitAmountStr) ?: 0.0)
            val creditVal = abs(NormalizationUtils.parseLocalizedNumber(creditAmountStr) ?: 0.0)
            val arrearsVal = NormalizationUtils.parseLocalizedNumber(arrearsStr) ?: 0.0
            val debtVal = NormalizationUtils.parseLocalizedNumber(debtStr) ?: 0.0

            val res = repo.saveManualCustomer(
                editingId = editingId,
                rawName = name,
                rawPhone = phone,
                debitBalance = debitVal,
                creditBalance = creditVal,
                arrearsAmount = arrearsVal,
                currentDebtAmount = debtVal,
                currency = currency.ifEmpty { settings.value.defaultCurrency },
                notes = notes,
                excludedFromBroadcast = excluded,
                defaultCountryCode = settings.value.defaultCountryCode,
            )
            if (res is SaveCustomerResult.Success) {
                if (editingId == null && !excluded) {
                    val normPhone = NormalizationUtils.normalizePhone(phone, settings.value.defaultCountryCode)
                    if (normPhone.isNotEmpty()) {
                        _selectedRecipientIds.update { it + res.customerId }
                    }
                }
                showToastMessage(if (editingId == null) "تمت إضافة العميل" else "تم تحديث بيانات العميل")
            }
            onResult(res)
        }
    }

    fun adjustBalance(customerId: Long, amountStr: String, mode: FinancialAdjustmentMode, note: String): Boolean {
        val raw = NormalizationUtils.parseLocalizedNumber(amountStr)
        if (raw == null || raw <= 0.0) {
            showToastMessage("أدخل مبلغاً صحيحاً أكبر من صفر", isError = true)
            return false
        }
        viewModelScope.launch {
            repo.adjustCustomerBalance(customerId, raw, mode, note)
            showToastMessage("تم تسجيل الحركة")
        }
        return true
    }

    fun settleDualSidesOffset(customerId: Long) {
        viewModelScope.launch {
            repo.settleDualSidesOffset(customerId)
            showToastMessage("تمت المقاصة وتسوية الطرفين مع تسجيل قيد التدقيق")
        }
    }

    fun confirmCustomerPhone(customerId: Long) {
        viewModelScope.launch {
            repo.confirmCustomerPhone(customerId)
            showToastMessage("تم تأكيد الرقم الجديد للعميل")
        }
    }

    fun revertCustomerPhone(customerId: Long) {
        viewModelScope.launch {
            repo.revertCustomerPhone(customerId, settings.value.defaultCountryCode)
            showToastMessage("تم استرجاع رقم الهاتف السابق")
        }
    }

    fun toggleCustomerExcluded(customerId: Long, excluded: Boolean) {
        viewModelScope.launch {
            repo.setCustomerExcluded(customerId, excluded)
            if (excluded) {
                _selectedRecipientIds.update { it - customerId }
            }
            showToastMessage(if (excluded) "تم استثناء العميل من المراسلة" else "تم تضمين العميل في المراسلة")
        }
    }

    fun setCustomerArchived(customerId: Long, archived: Boolean) {
        viewModelScope.launch {
            repo.setCustomerArchived(customerId, archived)
            if (archived) {
                _selectedRecipientIds.update { it - customerId }
                if (_selectedCustomerIdForDetail.value == customerId) {
                    _selectedCustomerIdForDetail.value = null
                }
            }
            showToastMessage(if (archived) "تم نقل العميل إلى الأرشيف بأمان" else "تمت استعادة العميل من الأرشيف")
        }
    }

    fun deleteCustomerSafely(
        customerId: Long,
        forceDeleteArchived: Boolean = false,
        onBlockedNeedsArchive: (String) -> Unit = {},
    ) {
        viewModelScope.launch {
            when (val res = repo.deleteCustomerSafely(customerId, forceDeleteArchived)) {
                is DeleteCustomerOutcome.Deleted -> {
                    _selectedRecipientIds.update { it - customerId }
                    if (_selectedCustomerIdForDetail.value == customerId) {
                        _selectedCustomerIdForDetail.value = null
                    }
                    showToastMessage("تم حذف سجل العميل نهائياً")
                }
                is DeleteCustomerOutcome.BlockedNeedsArchive -> {
                    showToastMessage(res.message, isError = true)
                    onBlockedNeedsArchive(res.message)
                }
            }
        }
    }

    fun deleteCustomersBatch(customerIds: Set<Long>) {
        if (customerIds.isEmpty()) return
        viewModelScope.launch {
            val outcome = repo.deleteCustomersBatch(customerIds)
            _selectedRecipientIds.update { it - customerIds }
            if (_selectedCustomerIdForDetail.value in customerIds && outcome.deletedCount > 0) {
                _selectedCustomerIdForDetail.value = null
            }
            when {
                outcome.deletedCount > 0 && outcome.blockedCount > 0 ->
                    showToastMessage("حُذف ${outcome.deletedCount} • احتُفظ بـ ${outcome.blockedCount} بأرصدة نشطة (أرشفهم أولاً)")
                outcome.deletedCount > 0 ->
                    showToastMessage("تم حذف ${outcome.deletedCount} عميل")
                outcome.blockedCount > 0 ->
                    showToastMessage("لا يمكن حذف عملاء بأرصدة نشطة — انقلهم للأرشيف أولاً", isError = true)
            }
        }
    }

    fun archiveCustomersBatch(customerIds: Set<Long>) {
        if (customerIds.isEmpty()) return
        viewModelScope.launch {
            repo.archiveCustomersBatch(customerIds)
            _selectedRecipientIds.update { it - customerIds }
            if (_selectedCustomerIdForDetail.value in customerIds) {
                _selectedCustomerIdForDetail.value = null
            }
            showToastMessage("تم نقل ${customerIds.size} عميل إلى الأرشيف")
        }
    }

    // ---- CSV, Excel (.xlsx/.xls) & Searchable PDF Import + Raw Mapping + Duplicate Detection + Rollback ----

    fun loadCsvFromUri(uri: Uri) {
        viewModelScope.launch {
            _importState.update { it.copy(isLoading = true) }
            val fileName = resolveFileName(uri)
            val mimeType = runCatching { app.contentResolver.getType(uri) }.getOrNull()
            val st = settings.value

            val outcome = runCatching {
                withContext(Dispatchers.IO) {
                    app.contentResolver.openInputStream(uri)?.use { stream ->
                        ImportFileRouter.parseAndValidateStream(
                            inputStream = stream,
                            fileName = fileName,
                            mimeType = mimeType,
                            defaultCurrency = st.defaultCurrency,
                            defaultCountryCode = st.defaultCountryCode,
                        )
                    } ?: ImportParseOutcome.UnsupportedOrInvalid("تعذر فتح الملف المختار")
                }
            }.getOrElse { err ->
                ImportParseOutcome.UnsupportedOrInvalid(
                    "تعذر قراءة الملف: ${err.localizedMessage ?: "صيغة غير مدعومة"}",
                )
            }

            when (outcome) {
                is ImportParseOutcome.UnsupportedOrInvalid -> {
                    _importState.update { it.copy(isLoading = false) }
                    showToastMessage(outcome.errorMessage, isError = true)
                }
                is ImportParseOutcome.Success -> {
                    val annotated = withContext(Dispatchers.IO) {
                        repo.annotateAgainstDatabase(outcome.parseResult.items)
                    }
                    val existingHashBatch = withContext(Dispatchers.IO) {
                        repo.findExistingBatchByHash(outcome.fileHashSha256)
                    }
                    val wb = outcome.workbook
                    val firstSheet = wb?.sheets?.firstOrNull()
                    val finalParse = outcome.parseResult.copy(items = annotated)

                    _importState.value = ImportUiState(
                        isLoading = false,
                        step = if (wb != null && firstSheet != null) ImportStep.RAW_TABLE_MAPPING else ImportStep.COMPARISON_PREVIEW,
                        sourceFileName = fileName ?: "ملف مستورد",
                        sourceLabel = finalParse.detectedSourceLabel,
                        fileHashSha256 = outcome.fileHashSha256,
                        detectedCurrency = finalParse.detectedCurrency ?: firstSheet?.detectedCurrency,
                        workbook = wb,
                        selectedSheetIndex = 0,
                        headerRowIndex = firstSheet?.headerRowIndex ?: -1,
                        columnRoles = firstSheet?.suggestedMapping ?: emptyMap(),
                        previewItems = finalParse.items,
                        unreadableRows = finalParse.unreadableRows,
                        duplicateFileBatch = existingHashBatch,
                        allowDuplicateFileReimport = false,
                        filter = ImportPreviewFilter.ALL,
                    )

                    if (existingHashBatch != null) {
                        showToastMessage("تنبيه: هذا الملف سبق استيراده في دفعة سابقة", isError = true)
                    } else if (finalParse.items.isEmpty()) {
                        showToastMessage("لم يتم العثور على صفوف عملاء صالحة — تحقق من ربط الأعمدة", isError = true)
                    } else {
                        showToastMessage("تمت قراءة ${finalParse.items.size} سجل للمعاينة")
                    }
                }
            }
        }
    }

    fun selectImportSheet(sheetIndex: Int) {
        val wb = _importState.value.workbook ?: return
        if (sheetIndex !in wb.sheets.indices) return
        val sheet = wb.sheets[sheetIndex]
        _importState.update {
            it.copy(
                selectedSheetIndex = sheetIndex,
                headerRowIndex = sheet.headerRowIndex,
                columnRoles = sheet.suggestedMapping,
            )
        }
        reEvaluateMappingAndCompare(moveToCompareStep = false)
    }

    fun updateImportHeaderRow(rowIndex: Int) {
        _importState.update { it.copy(headerRowIndex = rowIndex) }
        reEvaluateMappingAndCompare(moveToCompareStep = false)
    }

    fun updateImportColumnRole(colIndex: Int, role: ColumnRole) {
        _importState.update { st ->
            val updated = LinkedHashMap(st.columnRoles)
            // Keep single-instance roles unique when assigned manually
            val uniqueRoles = setOf(
                ColumnRole.NAME,
                ColumnRole.BALANCE,
                ColumnRole.DEBIT,
                ColumnRole.CREDIT,
                ColumnRole.ARREARS,
                ColumnRole.DEBT,
                ColumnRole.DIRECTION_TYPE,
                ColumnRole.CURRENCY,
                ColumnRole.NOTES,
            )
            if (role in uniqueRoles) {
                updated.entries.filter { it.key != colIndex && it.value == role }.forEach {
                    updated[it.key] = ColumnRole.IGNORE
                }
            }
            updated[colIndex] = role
            st.copy(columnRoles = updated)
        }
    }

    fun reEvaluateMappingAndCompare(moveToCompareStep: Boolean = true) {
        val current = _importState.value
        val wb = current.workbook
        val sheet = wb?.sheets?.getOrNull(current.selectedSheetIndex)
        if (wb == null || sheet == null) {
            if (moveToCompareStep) {
                _importState.update { it.copy(step = ImportStep.COMPARISON_PREVIEW) }
            }
            return
        }

        // For multi-page smart PDFs using default column roles, keep exact multi-page parser output if roles weren't modified
        if (wb.sourceType == SupportedImportType.PDF &&
            current.headerRowIndex == sheet.headerRowIndex &&
            current.columnRoles == sheet.suggestedMapping &&
            moveToCompareStep
        ) {
            _importState.update { it.copy(step = ImportStep.COMPARISON_PREVIEW) }
            return
        }

        viewModelScope.launch {
            val st = settings.value
            val evaluated = withContext(Dispatchers.IO) {
                val res = CsvParser.evaluateRawSheetWithMapping(
                    sheet = sheet,
                    headerRowIndex = current.headerRowIndex,
                    roleMap = current.columnRoles,
                    sourceLabel = wb.sourceLabel,
                    defaultCurrency = st.defaultCurrency,
                    defaultCountryCode = st.defaultCountryCode,
                )
                res.copy(items = repo.annotateAgainstDatabase(res.items))
            }
            _importState.update {
                it.copy(
                    step = if (moveToCompareStep) ImportStep.COMPARISON_PREVIEW else it.step,
                    detectedCurrency = evaluated.detectedCurrency ?: sheet.detectedCurrency,
                    previewItems = evaluated.items,
                    unreadableRows = evaluated.unreadableRows,
                )
            }
        }
    }

    fun setImportStep(step: ImportStep) {
        if (step == ImportStep.COMPARISON_PREVIEW && _importState.value.step == ImportStep.RAW_TABLE_MAPPING) {
            reEvaluateMappingAndCompare(moveToCompareStep = true)
        } else {
            _importState.update { it.copy(step = step) }
        }
    }

    fun setAllowDuplicateFileReimport(allowed: Boolean) {
        _importState.update { it.copy(allowDuplicateFileReimport = allowed) }
    }

    fun setImportFilter(filter: ImportPreviewFilter) {
        _importState.update { it.copy(filter = filter) }
    }

    fun setUpdateExistingDuplicates(update: Boolean) {
        _importState.update { state ->
            val updatedItems = state.previewItems.map { item ->
                val isDbDup = item.duplicateReason == DuplicateReason.DUPLICATE_NAME_IN_DB ||
                    item.duplicateReason == DuplicateReason.DUPLICATE_PHONE_IN_DB
                val canEnrichPhone = state.fillMissingPhones &&
                    item.duplicateReason == DuplicateReason.DUPLICATE_NAME_IN_DB &&
                    !item.existingHasPhone &&
                    item.normalizedPhone.isNotEmpty()
                if (isDbDup) item.copy(selectedForImport = update || canEnrichPhone) else item
            }
            state.copy(updateExistingDuplicates = update, previewItems = updatedItems)
        }
    }

    fun setFillMissingPhones(fill: Boolean) {
        _importState.update { state ->
            val updatedItems = state.previewItems.map { item ->
                val isPhoneEnrichCandidate = item.duplicateReason == DuplicateReason.DUPLICATE_NAME_IN_DB &&
                    !item.existingHasPhone &&
                    item.normalizedPhone.isNotEmpty()
                if (isPhoneEnrichCandidate) {
                    item.copy(selectedForImport = fill || state.updateExistingDuplicates)
                } else {
                    item
                }
            }
            state.copy(fillMissingPhones = fill, previewItems = updatedItems)
        }
    }

    fun togglePreviewItemSelection(rowNumber: Int) {
        _importState.update { state ->
            val updated = state.previewItems.map { item ->
                if (item.rowNumber != rowNumber) return@map item
                val isFileDup = item.duplicateReason == DuplicateReason.DUPLICATE_NAME_IN_FILE ||
                    item.duplicateReason == DuplicateReason.DUPLICATE_PHONE_IN_FILE
                if (isFileDup) return@map item
                val isDbDup = item.duplicateReason == DuplicateReason.DUPLICATE_NAME_IN_DB ||
                    item.duplicateReason == DuplicateReason.DUPLICATE_PHONE_IN_DB
                val canEnrich = state.fillMissingPhones &&
                    item.duplicateReason == DuplicateReason.DUPLICATE_NAME_IN_DB &&
                    !item.existingHasPhone &&
                    item.normalizedPhone.isNotEmpty()
                if (isDbDup && !state.updateExistingDuplicates && !canEnrich) return@map item
                item.copy(selectedForImport = !item.selectedForImport)
            }
            state.copy(previewItems = updated)
        }
    }

    fun selectAllNewInPreview(select: Boolean) {
        _importState.update { state ->
            val updated = state.previewItems.map { item ->
                if (!item.isDuplicate) item.copy(selectedForImport = select) else item
            }
            state.copy(previewItems = updated)
        }
    }

    fun clearImportPreview() {
        _importState.value = ImportUiState()
    }

    fun setImportOverrideCurrency(currency: String) {
        _importState.update { it.copy(overrideCurrency = currency) }
    }

    fun executeImport(onDone: () -> Unit) {
        val current = _importState.value
        if (current.previewItems.isEmpty() || current.isImporting) return
        if (current.isDuplicateBlocked) {
            showToastMessage("هذا الملف سبق استيراده — فعّل خيار الموافقة للمتابعة", isError = true)
            return
        }
        val batchCurrency = current.overrideCurrency?.takeIf { it.isNotBlank() }
            ?: current.detectedCurrency?.takeIf { it.isNotBlank() }
            ?: settings.value.defaultCurrency
        viewModelScope.launch {
            _importState.update { it.copy(isImporting = true) }
            val result = runCatching {
                repo.importSelectedCustomers(
                    items = current.previewItems,
                    updateExistingDuplicates = current.updateExistingDuplicates,
                    fillMissingPhones = current.fillMissingPhones,
                    fileName = current.sourceFileName,
                    sourceLabel = current.sourceLabel,
                    currency = batchCurrency,
                    defaultCurrency = settings.value.defaultCurrency,
                    fileHashSha256 = current.fileHashSha256,
                )
            }
            result.onSuccess { summary ->
                _importState.value = ImportUiState()
                val phoneNote = if (summary.phonesAdded > 0) " • ${summary.phonesAdded} هاتف" else ""
                showToastMessage(
                    "تم الاستيراد: ${summary.inserted} جديد، ${summary.updated} محدث$phoneNote",
                )
                onDone()
            }.onFailure { err ->
                _importState.update { it.copy(isImporting = false) }
                showToastMessage("فشل الاستيراد: ${err.localizedMessage ?: "خطأ"}", isError = true)
            }
        }
    }

    fun openBatchDetail(batchId: Long?) {
        _selectedBatchIdForDetail.value = batchId
    }

    fun rollbackLatestImportBatch(batchId: Long) {
        viewModelScope.launch {
            when (val res = repo.rollbackImportBatch(batchId)) {
                is RollbackBatchResult.Success -> {
                    _selectedBatchIdForDetail.value = null
                    showToastMessage("تم التراجع بأمان: استعادة ${res.restoredCount} سجل وحذف ${res.removedCount} مضاف")
                }
                is RollbackBatchResult.Error -> {
                    showToastMessage(res.message, isError = true)
                }
            }
        }
    }

    // ---- Automatic Contacts Phone Matching ----

    fun scanAndMatchContacts(context: Context) {
        viewModelScope.launch {
            val customers = repo.getCustomersSnapshot().filter { !it.isArchived }
            val missingCount = customers.count { it.normalizedPhone.isEmpty() }
            if (missingCount == 0) {
                showToastMessage("جميع العملاء النشطين لديهم أرقام هواتف بالفعل")
                return@launch
            }
            _contactMatchState.value = ContactMatchUiState(
                showSheet = true,
                isScanning = true,
                missingCustomersCount = missingCount,
            )
            val countryCode = settings.value.defaultCountryCode
            val (contactsCount, matches) = withContext(Dispatchers.IO) {
                val contacts = ContactMatcher.loadDeviceContacts(context)
                val found = ContactMatcher.matchMissingCustomerPhones(customers, contacts, countryCode)
                contacts.size to found
            }
            _contactMatchState.value = ContactMatchUiState(
                showSheet = true,
                isScanning = false,
                scannedContactsCount = contactsCount,
                missingCustomersCount = missingCount,
                matches = matches,
            )
            if (contactsCount == 0) {
                showToastMessage("لا توجد أرقام في جهات الاتصال لقراءتها", isError = true)
            } else if (matches.isEmpty()) {
                showToastMessage("لم يتم العثور على أسماء مطابقة في جهات الاتصال")
            }
        }
    }

    fun toggleContactMatchSelection(customerId: Long) {
        _contactMatchState.update { st ->
            st.copy(
                matches = st.matches.map { m ->
                    if (m.customerId == customerId) m.copy(selected = !m.selected) else m
                },
            )
        }
    }

    fun selectAllContactMatches(select: Boolean) {
        _contactMatchState.update { st ->
            st.copy(matches = st.matches.map { it.copy(selected = select) })
        }
    }

    fun dismissContactMatchSheet() {
        _contactMatchState.value = ContactMatchUiState()
    }

    fun applyMatchedContactPhones() {
        val current = _contactMatchState.value
        if (current.isApplying || current.selectedCount == 0) return
        viewModelScope.launch {
            _contactMatchState.update { it.copy(isApplying = true) }
            val applied = repo.applyContactPhoneMatches(current.matches)
            _contactMatchState.value = ContactMatchUiState()
            if (applied > 0) {
                showToastMessage("تم ربط $applied رقم هاتف مع طلب تأكيدها قبل المراسلة")
            } else {
                showToastMessage("لم يتم حفظ أي رقم جديد", isError = true)
            }
        }
    }

    // ---- Backup & Restore (With SHA-256 Verification & Optional AES-256 Encryption) ----

    fun exportBackupToUri(uri: Uri, password: String?) {
        viewModelScope.launch {
            _backupState.update { it.copy(isBusy = true) }
            runCatching {
                val payload = repo.buildBackupPayload(settings.value)
                val bytes = withContext(Dispatchers.IO) {
                    BackupManager.exportBackup(payload, password)
                }
                withContext(Dispatchers.IO) {
                    app.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(bytes)
                    } ?: error("تعذر فتح مسار الحفظ")
                }
                settingsRepo.recordBackupCreated(payload.createdAt, bytes.size.toLong())
                bytes.size
            }.onSuccess { size ->
                _backupState.update { it.copy(isBusy = false) }
                val kb = maxOf(1, size / 1024)
                val encNote = if (!password.isNullOrEmpty()) " (مشفرة 🔒)" else ""
                showToastMessage("تم تصدير النسخة الاحتياطية الكاملة ($kb ك.ب)$encNote")
            }.onFailure { err ->
                _backupState.update { it.copy(isBusy = false) }
                showToastMessage("تعذر حفظ النسخة الاحتياطية: ${err.localizedMessage ?: "خطأ"}", isError = true)
            }
        }
    }

    fun inspectBackupFromUri(uri: Uri, forRestore: Boolean) {
        viewModelScope.launch {
            _backupState.value = BackupUiState(isBusy = true, showInspectSheet = true, isRestoreIntent = forRestore)
            val bytes = withContext(Dispatchers.IO) {
                runCatching {
                    app.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                }.getOrNull()
            }
            if (bytes == null || bytes.isEmpty()) {
                _backupState.value = BackupUiState(
                    showInspectSheet = true,
                    isRestoreIntent = forRestore,
                    errorMessage = "تعذر قراءة ملف النسخة الاحتياطية أو الملف فارغ",
                )
                return@launch
            }
            evaluateBackupBytes(bytes, password = null, forRestore = forRestore)
        }
    }

    fun submitBackupPassword(password: String) {
        val current = _backupState.value
        val bytes = current.pendingBytes ?: return
        viewModelScope.launch {
            _backupState.update { it.copy(isBusy = true, wrongPasswordError = false) }
            evaluateBackupBytes(bytes, password = password, forRestore = current.isRestoreIntent)
        }
    }

    private suspend fun evaluateBackupBytes(bytes: ByteArray, password: String?, forRestore: Boolean) {
        val outcome = withContext(Dispatchers.IO) {
            BackupManager.inspectAndVerifyBackup(bytes, password)
        }
        when (outcome) {
            is BackupInspectOutcome.NeedsPassword -> {
                _backupState.value = BackupUiState(
                    showInspectSheet = true,
                    pendingBytes = bytes,
                    isRestoreIntent = forRestore,
                    needsPasswordPrompt = true,
                )
            }
            is BackupInspectOutcome.WrongPassword -> {
                _backupState.value = BackupUiState(
                    showInspectSheet = true,
                    pendingBytes = bytes,
                    isRestoreIntent = forRestore,
                    needsPasswordPrompt = true,
                    wrongPasswordError = true,
                )
            }
            is BackupInspectOutcome.CorruptedOrInvalid -> {
                _backupState.value = BackupUiState(
                    showInspectSheet = true,
                    isRestoreIntent = forRestore,
                    errorMessage = outcome.reason,
                )
            }
            is BackupInspectOutcome.Verified -> {
                _backupState.value = BackupUiState(
                    showInspectSheet = true,
                    isRestoreIntent = forRestore,
                    verifiedSummary = outcome.summary,
                    verifiedPayload = outcome.payload,
                )
            }
        }
    }

    fun confirmRestoreVerifiedBackup() {
        val payload = _backupState.value.verifiedPayload ?: return
        viewModelScope.launch {
            _backupState.update { it.copy(isBusy = true) }
            runCatching {
                repo.restoreBackupPayload(payload)
                settingsRepo.applyRestoredSettings(payload.settings)
            }.onSuccess {
                _backupState.value = BackupUiState()
                showToastMessage("تمت استعادة ${payload.customers.size} عميل وكافة السجلات بنجاح")
            }.onFailure { err ->
                _backupState.update { it.copy(isBusy = false, errorMessage = "فشلت الاستعادة: ${err.localizedMessage ?: "خطأ"}") }
            }
        }
    }

    fun dismissBackupInspectSheet() {
        _backupState.value = BackupUiState()
    }

    // ---- Broadcast & Messaging ----

    fun setBroadcastSearch(q: String) {
        _broadcastSearch.value = q
    }

    fun setBroadcastFilter(filter: BroadcastFilter) {
        _broadcastFilter.value = filter
    }

    fun toggleRecipientSelected(customerId: Long) {
        _selectedRecipientIds.update { set ->
            if (customerId in set) set - customerId else set + customerId
        }
    }

    fun selectAllEligible(list: List<CustomerEntity>) {
        val ids = list.filter { !it.isArchived && it.normalizedPhone.isNotEmpty() && !it.excludedFromBroadcast }
            .map { it.id }
            .toSet()
        _selectedRecipientIds.update { it + ids }
    }

    fun clearRecipientSelection() {
        _selectedRecipientIds.value = emptySet()
    }

    fun deselectRecipients(ids: Set<Long>) {
        if (ids.isEmpty()) return
        _selectedRecipientIds.update { it - ids }
    }

    fun getSelectedRecipientsInOrder(): List<CustomerEntity> {
        val selected = _selectedRecipientIds.value
        val activeFilter = _broadcastFilter.value
        val query = _broadcastSearch.value

        return allCustomers.value.filter { c ->
            if (c.isArchived || c.id !in selected || c.normalizedPhone.isEmpty() || c.excludedFromBroadcast) {
                return@filter false
            }
            val matchesFilter = when (activeFilter) {
                BroadcastFilter.ELIGIBLE -> true
                BroadcastFilter.OWE_ONLY -> NormalizationUtils.directionOf(c.balance) == BalanceDirection.DEBIT_ON_CUSTOMER
                BroadcastFilter.OWED_TO_ONLY -> NormalizationUtils.directionOf(c.balance) == BalanceDirection.CREDIT_TO_CUSTOMER
                BroadcastFilter.PENDING_PHONE -> c.pendingPhoneConfirmation
                BroadcastFilter.EXCLUDED -> false
            }
            if (!matchesFilter) return@filter false
            NormalizationUtils.matchesCustomerSearch(c.name, c.phone, c.normalizedPhone, query)
        }
    }

    fun activeTemplate(): MessageTemplateEntity? {
        val list = templates.value
        val id = settings.value.selectedTemplateId
        return list.firstOrNull { it.id == id } ?: list.firstOrNull { it.isDefault } ?: list.firstOrNull()
    }

    fun activeDebitTemplate(): MessageTemplateEntity? {
        val list = templates.value
        val id = settings.value.selectedDebitTemplateId
        return list.firstOrNull { it.id == id }
            ?: list.firstOrNull { it.targetDirection == "DEBIT" }
            ?: activeTemplate()
    }

    fun activeCreditTemplate(): MessageTemplateEntity? {
        val list = templates.value
        val id = settings.value.selectedCreditTemplateId
        return list.firstOrNull { it.id == id }
            ?: list.firstOrNull { it.targetDirection == "CREDIT" }
            ?: activeTemplate()
    }

    fun resolveTemplateBodyForCustomer(customer: CustomerEntity): String {
        val st = settings.value
        if (st.useSeparateTemplatesByDirection) {
            when (NormalizationUtils.directionOf(customer.balance)) {
                BalanceDirection.DEBIT_ON_CUSTOMER -> activeDebitTemplate()?.body?.let { return it }
                BalanceDirection.CREDIT_TO_CUSTOMER -> activeCreditTemplate()?.body?.let { return it }
                BalanceDirection.SETTLED -> Unit
            }
        }
        return activeTemplate()?.body
            ?: "مرحباً [اسم العميل]، معكم [اسم النشاط].\n[عليكم أو لكم] مبلغ [المبلغ] [العملة]."
    }

    fun previewMessageFor(customer: CustomerEntity?, sampleDirection: BalanceDirection = BalanceDirection.DEBIT_ON_CUSTOMER): String {
        val realMatch = if (customer == null) {
            allCustomers.value.firstOrNull {
                !it.isArchived && NormalizationUtils.directionOf(it.balance) == sampleDirection
            } ?: allCustomers.value.firstOrNull { !it.isArchived }
        } else {
            customer
        }
        val sample = realMatch ?: CustomerEntity(
            name = "اسم العميل",
            normalizedName = "اسم العميل",
            phone = "رقم الهاتف",
            normalizedPhone = "",
            arrearsAmount = 0.0,
            currentDebtAmount = 0.0,
            balance = if (sampleDirection == BalanceDirection.CREDIT_TO_CUSTOMER) -1000.0 else 1000.0,
            debitBalance = if (sampleDirection == BalanceDirection.DEBIT_ON_CUSTOMER) 1000.0 else 0.0,
            creditBalance = if (sampleDirection == BalanceDirection.CREDIT_TO_CUSTOMER) 1000.0 else 0.0,
            currency = settings.value.defaultCurrency,
        )
        val tpl = resolveTemplateBodyForCustomer(sample)
        return TemplateEngine.render(tpl, sample, settings.value.companyName)
    }

    private val _selectedMessagingMode = MutableStateFlow<AutomationMode?>(null)
    val selectedMessagingMode: StateFlow<AutomationMode?> = _selectedMessagingMode.asStateFlow()

    fun setSelectedMessagingMode(mode: AutomationMode?) {
        _selectedMessagingMode.value = mode
    }

    fun resolveEffectiveMode(hasAccessibility: Boolean): AutomationMode {
        val manual = _selectedMessagingMode.value
        if (manual != null) return manual
        return when {
            settings.value.whatsAppAppMode == WhatsAppAppMode.SMS_DIRECT -> AutomationMode.SMS_DIRECT
            hasAccessibility -> AutomationMode.FULL_AUTO
            else -> AutomationMode.FLOATING_ASSIST
        }
    }

    fun openSingleWhatsAppChat(customer: CustomerEntity, modeOverride: AutomationMode? = null) {
        val effectiveMode = modeOverride ?: _selectedMessagingMode.value
        val digits = NormalizationUtils.normalizePhone(
            customer.normalizedPhone.ifEmpty { customer.phone },
            settings.value.defaultCountryCode,
        )
        if (digits.isEmpty()) {
            showToastMessage("لا يوجد رقم هاتف مسجل", isError = true)
            return
        }
        val body = resolveTemplateBodyForCustomer(customer)
        val message = TemplateEngine.render(body, customer, settings.value.companyName)
        val useSms = effectiveMode == AutomationMode.SMS_DIRECT ||
            (effectiveMode == null && settings.value.whatsAppAppMode == WhatsAppAppMode.SMS_DIRECT)
        if (useSms) {
            if (!PermissionHelper.hasSendSmsPermission(app)) {
                showToastMessage("فعّل إذن إرسال SMS أولاً", isError = true)
                return
            }
            viewModelScope.launch {
                val res = DirectSmsSender.sendDirectSms(
                    context = app,
                    phone = "+$digits",
                    message = message,
                    preferredSubscriptionId = settings.value.preferredSmsSubscriptionId,
                )
                repo.recordSendAttempt(
                    customerId = customer.id,
                    customerName = customer.name,
                    phone = customer.phone,
                    renderedMessage = message,
                    status = if (res.success) "SMS_SENT" else "FAILED",
                    errorReason = if (res.success) "SMS مباشر" else res.errorMessage,
                )
                if (res.success) {
                    showToastMessage("تم إرسال SMS إلى ${customer.name}")
                } else {
                    showToastMessage(res.errorMessage ?: "تعذر إرسال SMS", isError = true)
                }
            }
            return
        }
        val waPackage = PermissionHelper.resolveWhatsAppPackage(app, settings.value.whatsAppAppMode)
        if (waPackage == null) {
            showToastMessage("واتساب غير مثبت", isError = true)
            return
        }
        launchWhatsAppIntent(waPackage, digits, message)
    }

    fun sendTestWhatsAppMessage(
        rawPhoneOverride: String?,
        direction: BalanceDirection,
        modeOverride: AutomationMode? = null,
    ) {
        val st = settings.value
        val raw = (rawPhoneOverride ?: st.testWhatsAppPhone).trim()
        val digits = NormalizationUtils.normalizePhone(raw, st.defaultCountryCode)
        if (digits.isEmpty()) {
            showToastMessage("أدخل رقم هاتف صالحاً", isError = true)
            return
        }
        val rendered = previewMessageFor(null, direction)
        val effectiveMode = modeOverride ?: _selectedMessagingMode.value
        val useSms = effectiveMode == AutomationMode.SMS_DIRECT ||
            (effectiveMode == null && st.whatsAppAppMode == WhatsAppAppMode.SMS_DIRECT)
        if (useSms) {
            viewModelScope.launch {
                val res = DirectSmsSender.sendDirectSms(
                    context = app,
                    phone = "+$digits",
                    message = rendered,
                    preferredSubscriptionId = st.preferredSmsSubscriptionId,
                )
                if (res.success) {
                    showToastMessage("تم إرسال SMS تجريبية إلى +$digits")
                } else {
                    showToastMessage(res.errorMessage ?: "تعذر إرسال SMS التجريبي", isError = true)
                }
            }
            return
        }

        val waPackage = PermissionHelper.resolveWhatsAppPackage(app, st.whatsAppAppMode)
        if (waPackage == null) {
            showToastMessage("واتساب غير مثبت", isError = true)
            return
        }
        launchWhatsAppIntent(waPackage, digits, rendered)
        showToastMessage("تم فتح واتساب للتجربة")
    }

    private fun launchWhatsAppIntent(waPackage: String, digits: String, message: String) {
        val uri = Uri.parse("whatsapp://send?phone=$digits&text=${Uri.encode(message)}")
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            setPackage(waPackage)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { app.startActivity(intent) }.onFailure {
            showToastMessage("تعذر فتح واتساب", isError = true)
        }
    }

    fun startWhatsAppCampaign(mode: AutomationMode): Boolean {
        val recipients = getSelectedRecipientsInOrder()
        if (recipients.isEmpty()) {
            showToastMessage("يرجى تحديد عميل واحد على الأقل ضمن الفلترة الحالية", isError = true)
            return false
        }
        val unconfirmed = recipients.count { it.pendingPhoneConfirmation }
        if (unconfirmed > 0) {
            showToastMessage("يوجد $unconfirmed عميل بأرقام متغيرة لم تُؤكد بعد — يمكن تأكيدها من القائمة", isError = false)
        }
        val defaultBody = activeTemplate()?.body
            ?: "مرحباً [اسم العميل]، معكم [اسم النشاط].\n[عليكم أو لكم] مبلغ [المبلغ] [العملة]."
        val debitBody = activeDebitTemplate()?.body
        val creditBody = activeCreditTemplate()?.body
        val started = WhatsAppAutomationManager.startCampaign(
            context = app,
            recipients = recipients,
            templateBody = defaultBody,
            debitTemplateBody = debitBody,
            creditTemplateBody = creditBody,
            settings = settings.value,
            mode = mode,
        )
        if (!started) {
            val msg = if (mode == AutomationMode.SMS_DIRECT) {
                "تأكد من منح إذن إرسال SMS ووجود أرقام صالحة"
            } else {
                "تأكد من تثبيت واتساب ووجود أرقام صالحة"
            }
            showToastMessage(msg, isError = true)
        }
        return started
    }

    fun retryFailedCampaign(): Boolean {
        val ok = WhatsAppAutomationManager.retryFailedFromLastCampaign(app, settings.value)
        if (!ok) {
            showToastMessage("تعذر إعادة إرسال السجلات الفاشلة", isError = true)
        }
        return ok
    }

    // ---- Templates ----

    fun selectTemplate(id: Long) {
        settingsRepo.updateSelectedTemplateId(id)
        showToastMessage("تم اختيار القالب الافتراضي")
    }

    fun selectDebitTemplate(id: Long) {
        settingsRepo.updateSelectedDebitTemplateId(id)
        showToastMessage("تم تعيين قالب العملاء المدينين (عليهم)")
    }

    fun selectCreditTemplate(id: Long) {
        settingsRepo.updateSelectedCreditTemplateId(id)
        showToastMessage("تم تعيين قالب العملاء الدائنين (لهم)")
    }

    fun updateSeparateTemplatesByDirection(enabled: Boolean) {
        settingsRepo.updateSeparateTemplatesByDirection(enabled)
        showToastMessage(
            if (enabled) "تم تفعيل رسائل منفصلة لـ (عليه) و(له)" else "تم استخدام قالب موحد لجميع العملاء",
        )
    }

    fun saveTemplate(
        editingId: Long?,
        title: String,
        body: String,
        makeDefault: Boolean,
        targetDirection: String = "BOTH",
    ) {
        if (body.isBlank()) {
            showToastMessage("نص القالب لا يمكن أن يكون فارغاً", isError = true)
            return
        }
        viewModelScope.launch {
            val savedId = repo.saveTemplate(editingId, title, body, makeDefault, targetDirection)
            if (makeDefault) settingsRepo.updateSelectedTemplateId(savedId)
            if (targetDirection == "DEBIT") settingsRepo.updateSelectedDebitTemplateId(savedId)
            if (targetDirection == "CREDIT") settingsRepo.updateSelectedCreditTemplateId(savedId)
            showToastMessage("تم حفظ القالب")
        }
    }

    fun deleteTemplate(id: Long) {
        viewModelScope.launch {
            if (templates.value.size <= 1) {
                showToastMessage("يجب الإبقاء على قالب واحد على الأقل", isError = true)
                return@launch
            }
            repo.deleteTemplate(id)
            showToastMessage("تم حذف القالب")
        }
    }

    // ---- Settings & Data ----

    fun updateCompanyName(name: String) {
        settingsRepo.updateCompanyName(name)
        if (name.trim().isNotEmpty()) {
            showToastMessage("تم حفظ اسم النشاط")
        }
    }

    fun markCompanyPromptHandled() = settingsRepo.markCompanyPromptHandled()

    fun updateDefaultCurrency(curr: String) = settingsRepo.updateDefaultCurrency(curr)
    fun updateDefaultCountryCode(code: String) = settingsRepo.updateDefaultCountryCode(code)
    fun updateWhatsAppMode(mode: WhatsAppAppMode) = settingsRepo.updateWhatsAppMode(mode)
    fun updatePreferredSmsSubscriptionId(subId: Int) = settingsRepo.updatePreferredSmsSubscriptionId(subId)
    fun updateDelaySeconds(sec: Int) = settingsRepo.updateDelaySeconds(sec)
    fun updateTimeoutSeconds(sec: Int) = settingsRepo.updateTimeoutSeconds(sec)
    fun updateThemeMode(mode: AppThemeMode) = settingsRepo.updateThemeMode(mode)
    fun updateTestWhatsAppPhone(phone: String) {
        settingsRepo.updateTestWhatsAppPhone(phone)
        showToastMessage("تم حفظ رقم الإرسال الاختباري")
    }

    fun updateSmsFallbackWhenNotOnWhatsApp(enabled: Boolean) {
        settingsRepo.updateSmsFallbackWhenNotOnWhatsApp(enabled)
        showToastMessage(
            if (enabled) "تم تفعيل الإرسال التلقائي عبر SMS عند عدم وجود واتساب" else "تم إيقاف الإرسال البديل عبر SMS",
        )
    }

    fun updateBackupReminderDays(days: Int) {
        settingsRepo.updateBackupReminderDays(days)
        showToastMessage(
            if (days > 0) "تم تفعيل التذكير بالنسخ كل $days يوم" else "تم إيقاف تذكير النسخ الاحتياطي",
        )
    }

    fun updateOverdueAlertThreshold(amountStr: String): Boolean {
        val trimmed = amountStr.trim()
        if (trimmed.isEmpty()) {
            settingsRepo.updateOverdueAlertThreshold(0.0)
            showToastMessage("سيعتمد التنبيه على المتأخرات فقط")
            return true
        }
        val parsed = NormalizationUtils.parseLocalizedNumber(trimmed)
        if (parsed != null && parsed >= 0.0) {
            settingsRepo.updateOverdueAlertThreshold(parsed)
            showToastMessage("تم تحديث حد التنبيه")
            return true
        }
        showToastMessage("أدخل رقماً صحيحاً لحد التنبيه", isError = true)
        return false
    }

    fun exportAllCustomersCsv() {
        viewModelScope.launch {
            val list = repo.getCustomersSnapshot().filter { !it.isArchived }
            if (list.isEmpty()) {
                showToastMessage("لا توجد بيانات عملاء نشطين للتصدير", isError = true)
                return@launch
            }
            val file = withContext(Dispatchers.IO) {
                CsvExporter.exportToCacheFile(app, list)
            }
            val uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", file)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching {
                app.startActivity(Intent.createChooser(shareIntent, "تصدير ملف الأرصدة").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
            }.onFailure {
                showToastMessage("تم حفظ التصدير في: ${file.name}")
            }
        }
    }

    fun clearAllCustomers() {
        viewModelScope.launch {
            repo.deleteAllCustomers()
            _selectedRecipientIds.value = emptySet()
            showToastMessage("تم مسح جميع العملاء والسجلات")
        }
    }

    fun clearSendLogs() {
        viewModelScope.launch {
            repo.clearSendLogs()
            showToastMessage("تم مسح سجل الإرسال")
        }
    }

    fun showToastMessage(msg: String, isError: Boolean = false) {
        val banner = UiToastBanner(id = System.nanoTime(), message = msg, isError = isError)
        _floatingToast.value = banner
        toastDismissJob?.cancel()
        toastDismissJob = viewModelScope.launch {
            delay(2800)
            if (_floatingToast.value?.id == banner.id) {
                _floatingToast.value = null
            }
        }
    }

    fun dismissToast() {
        toastDismissJob?.cancel()
        _floatingToast.value = null
    }

    // ---- Self-Hosted In-App Updates (GitHub Releases / update.json) ----

    fun checkForAppUpdates(manual: Boolean) {
        val currentPhase = _updateState.value.phase
        if (currentPhase == AppUpdatePhase.CHECKING || currentPhase == AppUpdatePhase.DOWNLOADING) {
            return
        }
        if (!manual) {
            if (didAutoCheckUpdateOnLaunch) return
            didAutoCheckUpdateOnLaunch = true
            // Avoid hitting GitHub API redundantly on frequent quick relaunches (6h cooldown)
            val elapsedMs = System.currentTimeMillis() - settings.value.lastUpdateCheckAt
            if (elapsedMs in 0L until (6L * 60L * 60L * 1000L)) return
        }

        if (!PermissionHelper.hasInternetConnection(app)) {
            if (manual) {
                val msg = "لا يوجد اتصال بالإنترنت للبحث عن تحديثات"
                _updateState.update {
                    it.copy(phase = AppUpdatePhase.ERROR, errorMessage = msg)
                }
                showToastMessage(msg, isError = true)
            }
            return
        }

        viewModelScope.launch {
            _updateState.update {
                it.copy(phase = AppUpdatePhase.CHECKING, errorMessage = null)
            }
            val res = AppUpdater.checkForUpdates()
            settingsRepo.recordUpdateChecked(System.currentTimeMillis())

            when (res) {
                is UpdateCheckResult.UpdateAvailable -> {
                    val info = res.info
                    val alreadyDownloaded = _updateState.value.downloadedApkPath.let { p ->
                        p.isNotEmpty() && File(p).exists() && _updateState.value.info?.versionName == info.versionName
                    }
                    val isIgnoredAuto = !manual &&
                        !info.mandatory &&
                        info.versionName.equals(settings.value.ignoredUpdateVersion, ignoreCase = true)

                    _updateState.update {
                        it.copy(
                            phase = if (alreadyDownloaded) AppUpdatePhase.READY_TO_INSTALL else AppUpdatePhase.AVAILABLE,
                            info = info,
                            showDialog = !isIgnoredAuto,
                            errorMessage = null,
                        )
                    }
                }
                is UpdateCheckResult.UpToDate -> {
                    _updateState.update {
                        it.copy(
                            phase = AppUpdatePhase.UP_TO_DATE,
                            info = null,
                            showDialog = false,
                            errorMessage = null,
                        )
                    }
                    if (manual) {
                        showToastMessage("أنت تستخدم أحدث إصدار (${BuildConfig.VERSION_NAME})")
                    }
                }
                is UpdateCheckResult.Error -> {
                    _updateState.update {
                        it.copy(
                            phase = if (manual) AppUpdatePhase.ERROR else AppUpdatePhase.IDLE,
                            errorMessage = if (manual) res.message else null,
                        )
                    }
                    if (manual) {
                        showToastMessage(res.message, isError = true)
                    }
                }
            }
        }
    }

    fun openAvailableUpdateDialog() {
        if (_updateState.value.info != null) {
            _updateState.update { it.copy(showDialog = true) }
        } else {
            checkForAppUpdates(manual = true)
        }
    }

    fun startUpdateDownload() {
        val info = _updateState.value.info ?: return
        if (!PermissionHelper.hasInternetConnection(app)) {
            val msg = "لا يوجد اتصال بالإنترنت لتنزيل التحديث"
            _updateState.update { it.copy(phase = AppUpdatePhase.ERROR, errorMessage = msg, showDialog = true) }
            showToastMessage(msg, isError = true)
            return
        }

        cancelUpdateDownloadFlag = false
        updateDownloadJob?.cancel()
        updateDownloadJob = viewModelScope.launch {
            _updateState.update {
                it.copy(
                    phase = AppUpdatePhase.DOWNLOADING,
                    showDialog = true,
                    downloadPercent = 0,
                    downloadedBytes = 0L,
                    totalBytes = info.sizeBytes,
                    needsUnknownSourcesPermission = false,
                    errorMessage = null,
                )
            }
            val result = AppUpdater.downloadAndVerifyApk(
                context = app,
                info = info,
                onProgress = { downloaded, total, pct ->
                    _updateState.update {
                        it.copy(
                            downloadedBytes = downloaded,
                            totalBytes = if (total > 0L) total else it.totalBytes,
                            downloadPercent = pct.coerceAtLeast(0),
                        )
                    }
                },
                isCancelled = { cancelUpdateDownloadFlag },
            )
            result.onSuccess { (file, verification) ->
                val canInstall = PermissionHelper.canRequestPackageInstalls(app)
                _updateState.update {
                    it.copy(
                        phase = AppUpdatePhase.READY_TO_INSTALL,
                        downloadedApkPath = file.absolutePath,
                        signatureMatchesCurrent = verification.signatureMatchesCurrent,
                        needsUnknownSourcesPermission = !canInstall,
                        errorMessage = null,
                    )
                }
                if (canInstall) {
                    installDownloadedUpdate()
                }
            }.onFailure { err ->
                if (cancelUpdateDownloadFlag || err is java.util.concurrent.CancellationException) {
                    _updateState.update {
                        it.copy(
                            phase = AppUpdatePhase.AVAILABLE,
                            downloadPercent = 0,
                            downloadedBytes = 0L,
                        )
                    }
                    return@onFailure
                }
                val msg = err.localizedMessage ?: "تعذر تنزيل التحديث"
                _updateState.update {
                    it.copy(
                        phase = AppUpdatePhase.ERROR,
                        errorMessage = msg,
                        showDialog = true,
                    )
                }
                showToastMessage(msg, isError = true)
            }
        }
    }

    fun cancelUpdateDownload() {
        cancelUpdateDownloadFlag = true
        updateDownloadJob?.cancel()
        _updateState.update {
            it.copy(
                phase = if (it.info != null) AppUpdatePhase.AVAILABLE else AppUpdatePhase.IDLE,
                downloadPercent = 0,
                downloadedBytes = 0L,
            )
        }
    }

    fun installDownloadedUpdate() {
        val path = _updateState.value.downloadedApkPath
        val file = if (path.isNotEmpty()) File(path) else null
        if (file == null || !file.exists()) {
            _updateState.update {
                it.copy(
                    phase = if (it.info != null) AppUpdatePhase.AVAILABLE else AppUpdatePhase.IDLE,
                    downloadedApkPath = "",
                )
            }
            if (_updateState.value.info != null) {
                startUpdateDownload()
            }
            return
        }
        if (!PermissionHelper.canRequestPackageInstalls(app)) {
            _updateState.update {
                it.copy(needsUnknownSourcesPermission = true, showDialog = true)
            }
            return
        }
        _updateState.update { it.copy(needsUnknownSourcesPermission = false) }
        val launched = AppUpdater.launchApkInstaller(app, file)
        if (!launched) {
            showToastMessage("تعذر فتح مثبّت الحزم على هذا الجهاز", isError = true)
        }
    }

    fun openUnknownSourcesPermission() {
        PermissionHelper.openUnknownAppSourcesSettings(app)
    }

    fun recheckInstallPermissionAndLaunch() {
        val st = _updateState.value
        if (st.phase == AppUpdatePhase.READY_TO_INSTALL &&
            st.needsUnknownSourcesPermission &&
            PermissionHelper.canRequestPackageInstalls(app)
        ) {
            installDownloadedUpdate()
        }
    }

    fun ignoreCurrentUpdate() {
        val ver = _updateState.value.info?.versionName.orEmpty()
        if (ver.isNotEmpty()) {
            settingsRepo.updateIgnoredUpdateVersion(ver)
            showToastMessage("تم تجاهل التحديث v$ver — يمكنك العودة له من الإعدادات")
        }
        _updateState.update { it.copy(showDialog = false) }
    }

    fun dismissUpdateDialog() {
        _updateState.update { it.copy(showDialog = false) }
    }

    private fun resolveFileName(uri: Uri): String? {
        return runCatching {
            app.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
            }
        }.getOrNull() ?: uri.lastPathSegment
    }
}
