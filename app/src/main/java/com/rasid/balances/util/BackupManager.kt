package com.rasid.balances.util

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
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class BackupPayload(
    val formatVersion: Int = 1,
    val createdAt: Long = System.currentTimeMillis(),
    val settings: AppSettings,
    val customers: List<CustomerEntity>,
    val phoneHistory: List<CustomerPhoneHistoryEntity>,
    val transactions: List<BalanceTransactionEntity>,
    val templates: List<MessageTemplateEntity>,
    val sendLogs: List<SendLogEntity>,
    val importBatches: List<ImportBatchEntity>,
    val importBatchChanges: List<ImportBatchChangeEntity>,
)

data class BackupVerificationSummary(
    val createdAt: Long,
    val isEncrypted: Boolean,
    val sizeBytes: Int,
    val customersCount: Int,
    val transactionsCount: Int,
    val templatesCount: Int,
    val sendLogsCount: Int,
    val batchesCount: Int,
    val phoneHistoryCount: Int,
    val companyName: String,
    val checksumSha256: String,
)

sealed interface BackupInspectOutcome {
    data class Verified(
        val summary: BackupVerificationSummary,
        val payload: BackupPayload,
    ) : BackupInspectOutcome

    data object NeedsPassword : BackupInspectOutcome
    data object WrongPassword : BackupInspectOutcome
    data class CorruptedOrInvalid(val reason: String) : BackupInspectOutcome
}

/**
 * Full database + settings backup manager supporting:
 * - Complete relational JSON + GZIP archive (`RBK1`)
 * - Optional AES-256-GCM + PBKDF2-HMAC-SHA256 encryption (`RBKE`)
 * - SHA-256 payload integrity checksum verification before restore
 */
object BackupManager {

    private val MAGIC_PLAIN = byteArrayOf('R'.code.toByte(), 'B'.code.toByte(), 'K'.code.toByte(), '1'.code.toByte())
    private val MAGIC_ENCRYPTED = byteArrayOf('R'.code.toByte(), 'B'.code.toByte(), 'K'.code.toByte(), 'E'.code.toByte())
    private const val SALT_LEN = 16
    private const val IV_LEN = 12
    private const val PBKDF2_ITERATIONS = 45_000

    fun isEncryptedBackup(bytes: ByteArray): Boolean {
        return bytes.size >= 4 && bytes[0] == MAGIC_ENCRYPTED[0] && bytes[1] == MAGIC_ENCRYPTED[1] &&
            bytes[2] == MAGIC_ENCRYPTED[2] && bytes[3] == MAGIC_ENCRYPTED[3]
    }

    fun exportBackup(payload: BackupPayload, password: String?): ByteArray {
        val dataJson = encodeDataJson(payload)
        val checksum = sha256Hex(dataJson.toByteArray(StandardCharsets.UTF_8))

        val envelope = buildString {
            append('{')
            append("\"formatVersion\":").append(payload.formatVersion).append(',')
            append("\"createdAt\":").append(payload.createdAt).append(',')
            append("\"checksumSha256\":").append(jsonStr(checksum)).append(',')
            append("\"data\":").append(dataJson)
            append('}')
        }

        val compressed = gzipCompress(envelope.toByteArray(StandardCharsets.UTF_8))
        val cleanPassword = password?.takeIf { it.isNotEmpty() }
        return if (cleanPassword == null) {
            ByteArray(4 + compressed.size).apply {
                System.arraycopy(MAGIC_PLAIN, 0, this, 0, 4)
                System.arraycopy(compressed, 0, this, 4, compressed.size)
            }
        } else {
            val salt = ByteArray(SALT_LEN).also { SecureRandom().nextBytes(it) }
            val iv = ByteArray(IV_LEN).also { SecureRandom().nextBytes(it) }
            val key = deriveAesKey(cleanPassword, salt)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
            val encrypted = cipher.doFinal(compressed)

            ByteArray(4 + SALT_LEN + IV_LEN + encrypted.size).apply {
                System.arraycopy(MAGIC_ENCRYPTED, 0, this, 0, 4)
                System.arraycopy(salt, 0, this, 4, SALT_LEN)
                System.arraycopy(iv, 0, this, 4 + SALT_LEN, IV_LEN)
                System.arraycopy(encrypted, 0, this, 4 + SALT_LEN + IV_LEN, encrypted.size)
            }
        }
    }

    fun inspectAndVerifyBackup(bytes: ByteArray, password: String?): BackupInspectOutcome {
        if (bytes.size < 8) {
            return BackupInspectOutcome.CorruptedOrInvalid("حجم ملف النسخة غير صالح")
        }

        val isPlain = bytes[0] == MAGIC_PLAIN[0] && bytes[1] == MAGIC_PLAIN[1] &&
            bytes[2] == MAGIC_PLAIN[2] && bytes[3] == MAGIC_PLAIN[3]
        val isEncrypted = isEncryptedBackup(bytes)

        if (!isPlain && !isEncrypted) {
            return BackupInspectOutcome.CorruptedOrInvalid("هذا الملف ليس نسخة احتياطية صالحة للتطبيق")
        }

        val compressedBytes: ByteArray = if (isEncrypted) {
            val cleanPass = password?.takeIf { it.isNotEmpty() } ?: return BackupInspectOutcome.NeedsPassword
            val headerLen = 4 + SALT_LEN + IV_LEN
            if (bytes.size <= headerLen + 16) {
                return BackupInspectOutcome.CorruptedOrInvalid("ملف النسخة المشفر تالف أو مبتور")
            }
            val salt = bytes.copyOfRange(4, 4 + SALT_LEN)
            val iv = bytes.copyOfRange(4 + SALT_LEN, headerLen)
            val cipherBytes = bytes.copyOfRange(headerLen, bytes.size)
            try {
                val key = deriveAesKey(cleanPass, salt)
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
                cipher.doFinal(cipherBytes)
            } catch (_: AEADBadTagException) {
                return BackupInspectOutcome.WrongPassword
            } catch (_: Exception) {
                return BackupInspectOutcome.WrongPassword
            }
        } else {
            bytes.copyOfRange(4, bytes.size)
        }

        val jsonText = runCatching {
            String(gzipDecompress(compressedBytes), StandardCharsets.UTF_8)
        }.getOrElse {
            return BackupInspectOutcome.CorruptedOrInvalid("تعذر فك ضغط بيانات النسخة الاحتياطية")
        }

        return parseAndVerifyEnvelope(jsonText, isEncrypted = isEncrypted, totalSizeBytes = bytes.size)
    }

    private fun parseAndVerifyEnvelope(
        envelopeText: String,
        isEncrypted: Boolean,
        totalSizeBytes: Int,
    ): BackupInspectOutcome {
        val dataMarker = "\"data\":"
        val markerIdx = envelopeText.indexOf(dataMarker)
        if (markerIdx < 0) {
            return BackupInspectOutcome.CorruptedOrInvalid("بنية ملف النسخة غير مكتملة")
        }

        val rawRoot = runCatching { MiniJsonParser(envelopeText).parseObject() }.getOrElse {
            return BackupInspectOutcome.CorruptedOrInvalid("بيانات JSON في النسخة غير صالحة")
        }

        val storedChecksum = rawRoot["checksumSha256"] as? String
            ?: return BackupInspectOutcome.CorruptedOrInvalid("بصمة التحقق مفقودة في النسخة")
        val createdAt = (rawRoot["createdAt"] as? Number)?.toLong() ?: 0L
        val formatVersion = (rawRoot["formatVersion"] as? Number)?.toInt() ?: 1

        // Recompute SHA-256 directly over the raw `"data": ...` slice before final `}`
        val dataObjStart = envelopeText.indexOf('{', markerIdx + dataMarker.length)
        val dataObjEnd = envelopeText.lastIndexOf('}')
        if (dataObjStart < 0 || dataObjEnd <= dataObjStart) {
            return BackupInspectOutcome.CorruptedOrInvalid("تعذر التحقق من قسم البيانات")
        }
        val rawDataSlice = envelopeText.substring(dataObjStart, dataObjEnd)
        val computedChecksum = sha256Hex(rawDataSlice.toByteArray(StandardCharsets.UTF_8))
        if (!computedChecksum.equals(storedChecksum, ignoreCase = true)) {
            return BackupInspectOutcome.CorruptedOrInvalid("فشل التحقق من سلامة النسخة — الملف قد يكون معدّلاً أو تالفاً")
        }

        @Suppress("UNCHECKED_CAST")
        val dataMap = rawRoot["data"] as? Map<String, Any?>
            ?: return BackupInspectOutcome.CorruptedOrInvalid("قسم البيانات غير صالح")

        val payload = runCatching { decodePayload(formatVersion, createdAt, dataMap) }.getOrElse {
            return BackupInspectOutcome.CorruptedOrInvalid("تعذر قراءة عناصر النسخة الاحتياطية")
        }

        return BackupInspectOutcome.Verified(
            summary = BackupVerificationSummary(
                createdAt = createdAt,
                isEncrypted = isEncrypted,
                sizeBytes = totalSizeBytes,
                customersCount = payload.customers.size,
                transactionsCount = payload.transactions.size,
                templatesCount = payload.templates.size,
                sendLogsCount = payload.sendLogs.size,
                batchesCount = payload.importBatches.size,
                phoneHistoryCount = payload.phoneHistory.size,
                companyName = payload.settings.companyName,
                checksumSha256 = computedChecksum,
            ),
            payload = payload,
        )
    }

    private fun encodeDataJson(payload: BackupPayload): String {
        val sb = StringBuilder(4096)
        sb.append('{')

        // Settings
        val st = payload.settings
        sb.append("\"settings\":{")
            .append("\"companyName\":").append(jsonStr(st.companyName)).append(',')
            .append("\"hasPromptedCompany\":").append(st.hasPromptedCompany).append(',')
            .append("\"defaultCurrency\":").append(jsonStr(st.defaultCurrency)).append(',')
            .append("\"defaultCountryCode\":").append(jsonStr(st.defaultCountryCode)).append(',')
            .append("\"whatsAppAppMode\":").append(jsonStr(st.whatsAppAppMode.name)).append(',')
            .append("\"delayBetweenMessagesSec\":").append(st.delayBetweenMessagesSec).append(',')
            .append("\"sendButtonTimeoutSec\":").append(st.sendButtonTimeoutSec).append(',')
            .append("\"themeMode\":").append(jsonStr(st.themeMode.name)).append(',')
            .append("\"selectedTemplateId\":").append(st.selectedTemplateId).append(',')
            .append("\"useSeparateTemplatesByDirection\":").append(st.useSeparateTemplatesByDirection).append(',')
            .append("\"selectedDebitTemplateId\":").append(st.selectedDebitTemplateId).append(',')
            .append("\"selectedCreditTemplateId\":").append(st.selectedCreditTemplateId).append(',')
            .append("\"overdueAlertThreshold\":").append(st.overdueAlertThreshold).append(',')
            .append("\"testWhatsAppPhone\":").append(jsonStr(st.testWhatsAppPhone)).append(',')
            .append("\"smsFallbackWhenNotOnWhatsApp\":").append(st.smsFallbackWhenNotOnWhatsApp).append(',')
            .append("\"preferredSmsSubscriptionId\":").append(st.preferredSmsSubscriptionId).append(',')
            .append("\"backupReminderDays\":").append(st.backupReminderDays)
            .append("},")

        // Customers
        sb.append("\"customers\":[")
        payload.customers.forEachIndexed { i, c ->
            if (i > 0) sb.append(',')
            sb.append('{')
                .append("\"id\":").append(c.id).append(',')
                .append("\"name\":").append(jsonStr(c.name)).append(',')
                .append("\"normalizedName\":").append(jsonStr(c.normalizedName)).append(',')
                .append("\"phone\":").append(jsonStr(c.phone)).append(',')
                .append("\"normalizedPhone\":").append(jsonStr(c.normalizedPhone)).append(',')
                .append("\"arrearsAmount\":").append(c.arrearsAmount).append(',')
                .append("\"currentDebtAmount\":").append(c.currentDebtAmount).append(',')
                .append("\"balance\":").append(c.balance).append(',')
                .append("\"debitBalance\":").append(c.debitBalance).append(',')
                .append("\"creditBalance\":").append(c.creditBalance).append(',')
                .append("\"currency\":").append(jsonStr(c.currency)).append(',')
                .append("\"notes\":").append(jsonStr(c.notes)).append(',')
                .append("\"excludedFromBroadcast\":").append(c.excludedFromBroadcast).append(',')
                .append("\"lastMessagedAt\":").append(c.lastMessagedAt ?: "null").append(',')
                .append("\"lastMessageStatus\":").append(jsonNullableStr(c.lastMessageStatus)).append(',')
                .append("\"previousPhone\":").append(jsonStr(c.previousPhone)).append(',')
                .append("\"phoneChangedAt\":").append(c.phoneChangedAt ?: "null").append(',')
                .append("\"pendingPhoneConfirmation\":").append(c.pendingPhoneConfirmation).append(',')
                .append("\"isArchived\":").append(c.isArchived).append(',')
                .append("\"archivedAt\":").append(c.archivedAt ?: "null").append(',')
                .append("\"createdAt\":").append(c.createdAt).append(',')
                .append("\"updatedAt\":").append(c.updatedAt)
                .append('}')
        }
        sb.append("],")

        // Phone history
        sb.append("\"phoneHistory\":[")
        payload.phoneHistory.forEachIndexed { i, p ->
            if (i > 0) sb.append(',')
            sb.append('{')
                .append("\"id\":").append(p.id).append(',')
                .append("\"customerId\":").append(p.customerId).append(',')
                .append("\"oldPhone\":").append(jsonStr(p.oldPhone)).append(',')
                .append("\"newPhone\":").append(jsonStr(p.newPhone)).append(',')
                .append("\"sourceLabel\":").append(jsonStr(p.sourceLabel)).append(',')
                .append("\"confirmed\":").append(p.confirmed).append(',')
                .append("\"timestamp\":").append(p.timestamp)
                .append('}')
        }
        sb.append("],")

        // Transactions
        sb.append("\"transactions\":[")
        payload.transactions.forEachIndexed { i, t ->
            if (i > 0) sb.append(',')
            sb.append('{')
                .append("\"id\":").append(t.id).append(',')
                .append("\"customerId\":").append(t.customerId).append(',')
                .append("\"deltaAmount\":").append(t.deltaAmount).append(',')
                .append("\"previousBalance\":").append(t.previousBalance).append(',')
                .append("\"newBalance\":").append(t.newBalance).append(',')
                .append("\"type\":").append(jsonStr(t.type)).append(',')
                .append("\"note\":").append(jsonStr(t.note)).append(',')
                .append("\"timestamp\":").append(t.timestamp)
                .append('}')
        }
        sb.append("],")

        // Templates
        sb.append("\"templates\":[")
        payload.templates.forEachIndexed { i, tpl ->
            if (i > 0) sb.append(',')
            sb.append('{')
                .append("\"id\":").append(tpl.id).append(',')
                .append("\"title\":").append(jsonStr(tpl.title)).append(',')
                .append("\"body\":").append(jsonStr(tpl.body)).append(',')
                .append("\"isDefault\":").append(tpl.isDefault).append(',')
                .append("\"targetDirection\":").append(jsonStr(tpl.targetDirection)).append(',')
                .append("\"createdAt\":").append(tpl.createdAt)
                .append('}')
        }
        sb.append("],")

        // Send logs
        sb.append("\"sendLogs\":[")
        payload.sendLogs.forEachIndexed { i, l ->
            if (i > 0) sb.append(',')
            sb.append('{')
                .append("\"id\":").append(l.id).append(',')
                .append("\"customerId\":").append(l.customerId).append(',')
                .append("\"customerName\":").append(jsonStr(l.customerName)).append(',')
                .append("\"phone\":").append(jsonStr(l.phone)).append(',')
                .append("\"renderedMessage\":").append(jsonStr(l.renderedMessage)).append(',')
                .append("\"status\":").append(jsonStr(l.status)).append(',')
                .append("\"errorReason\":").append(jsonNullableStr(l.errorReason)).append(',')
                .append("\"timestamp\":").append(l.timestamp)
                .append('}')
        }
        sb.append("],")

        // Import batches
        sb.append("\"importBatches\":[")
        payload.importBatches.forEachIndexed { i, b ->
            if (i > 0) sb.append(',')
            sb.append('{')
                .append("\"id\":").append(b.id).append(',')
                .append("\"fileName\":").append(jsonStr(b.fileName)).append(',')
                .append("\"sourceLabel\":").append(jsonStr(b.sourceLabel)).append(',')
                .append("\"currency\":").append(jsonStr(b.currency)).append(',')
                .append("\"totalInFile\":").append(b.totalInFile).append(',')
                .append("\"insertedCount\":").append(b.insertedCount).append(',')
                .append("\"updatedCount\":").append(b.updatedCount).append(',')
                .append("\"phonesAddedCount\":").append(b.phonesAddedCount).append(',')
                .append("\"skippedCount\":").append(b.skippedCount).append(',')
                .append("\"totalReceivable\":").append(b.totalReceivable).append(',')
                .append("\"totalPayable\":").append(b.totalPayable).append(',')
                .append("\"deltaReceivable\":").append(b.deltaReceivable).append(',')
                .append("\"deltaPayable\":").append(b.deltaPayable).append(',')
                .append("\"increasedCount\":").append(b.increasedCount).append(',')
                .append("\"decreasedCount\":").append(b.decreasedCount).append(',')
                .append("\"fileHashSha256\":").append(jsonStr(b.fileHashSha256)).append(',')
                .append("\"isRolledBack\":").append(b.isRolledBack).append(',')
                .append("\"rolledBackAt\":").append(b.rolledBackAt ?: "null").append(',')
                .append("\"timestamp\":").append(b.timestamp)
                .append('}')
        }
        sb.append("],")

        // Import batch changes
        sb.append("\"importBatchChanges\":[")
        payload.importBatchChanges.forEachIndexed { i, ch ->
            if (i > 0) sb.append(',')
            sb.append('{')
                .append("\"id\":").append(ch.id).append(',')
                .append("\"batchId\":").append(ch.batchId).append(',')
                .append("\"customerName\":").append(jsonStr(ch.customerName)).append(',')
                .append("\"changeType\":").append(jsonStr(ch.changeType)).append(',')
                .append("\"previousBalance\":").append(ch.previousBalance).append(',')
                .append("\"newBalance\":").append(ch.newBalance).append(',')
                .append("\"deltaAmount\":").append(ch.deltaAmount).append(',')
                .append("\"targetCustomerId\":").append(ch.targetCustomerId).append(',')
                .append("\"prevDebitBalance\":").append(ch.prevDebitBalance).append(',')
                .append("\"prevCreditBalance\":").append(ch.prevCreditBalance).append(',')
                .append("\"prevArrearsAmount\":").append(ch.prevArrearsAmount).append(',')
                .append("\"prevCurrentDebtAmount\":").append(ch.prevCurrentDebtAmount).append(',')
                .append("\"prevPhone\":").append(jsonStr(ch.prevPhone)).append(',')
                .append("\"prevNormalizedPhone\":").append(jsonStr(ch.prevNormalizedPhone)).append(',')
                .append("\"prevPreviousPhone\":").append(jsonStr(ch.prevPreviousPhone)).append(',')
                .append("\"prevNotes\":").append(jsonStr(ch.prevNotes))
                .append('}')
        }
        sb.append(']')

        sb.append('}')
        return sb.toString()
    }

    @Suppress("UNCHECKED_CAST")
    private fun decodePayload(
        formatVersion: Int,
        createdAt: Long,
        data: Map<String, Any?>,
    ): BackupPayload {
        val stMap = data["settings"] as? Map<String, Any?> ?: emptyMap()
        val settings = AppSettings(
            companyName = stMap.str("companyName"),
            hasPromptedCompany = stMap.bool("hasPromptedCompany", true),
            defaultCurrency = stMap.str("defaultCurrency", "ريال يمني"),
            defaultCountryCode = stMap.str("defaultCountryCode", "967"),
            whatsAppAppMode = runCatching { WhatsAppAppMode.valueOf(stMap.str("whatsAppAppMode")) }.getOrDefault(WhatsAppAppMode.AUTO),
            delayBetweenMessagesSec = stMap.int("delayBetweenMessagesSec", 5),
            sendButtonTimeoutSec = stMap.int("sendButtonTimeoutSec", 12),
            themeMode = runCatching { AppThemeMode.valueOf(stMap.str("themeMode")) }.getOrDefault(AppThemeMode.SYSTEM),
            selectedTemplateId = stMap.long("selectedTemplateId", -1L),
            useSeparateTemplatesByDirection = stMap.bool("useSeparateTemplatesByDirection", false),
            selectedDebitTemplateId = stMap.long("selectedDebitTemplateId", -1L),
            selectedCreditTemplateId = stMap.long("selectedCreditTemplateId", -1L),
            overdueAlertThreshold = stMap.double("overdueAlertThreshold", 50000.0),
            testWhatsAppPhone = stMap.str("testWhatsAppPhone"),
            smsFallbackWhenNotOnWhatsApp = stMap.bool("smsFallbackWhenNotOnWhatsApp", false),
            preferredSmsSubscriptionId = stMap.int("preferredSmsSubscriptionId", -1),
            backupReminderDays = stMap.int("backupReminderDays", 7),
        )

        val customers = (data["customers"] as? List<Map<String, Any?>>).orEmpty().map { m ->
            val bal = m.double("balance")
            CustomerEntity(
                id = m.long("id"),
                name = m.str("name"),
                normalizedName = m.str("normalizedName"),
                phone = m.str("phone"),
                normalizedPhone = m.str("normalizedPhone"),
                arrearsAmount = m.double("arrearsAmount"),
                currentDebtAmount = m.double("currentDebtAmount"),
                balance = bal,
                debitBalance = m.doubleOpt("debitBalance") ?: if (bal > 0) bal else 0.0,
                creditBalance = m.doubleOpt("creditBalance") ?: if (bal < 0) -bal else 0.0,
                currency = m.str("currency", "ريال يمني"),
                notes = m.str("notes"),
                excludedFromBroadcast = m.bool("excludedFromBroadcast"),
                lastMessagedAt = m.longOpt("lastMessagedAt"),
                lastMessageStatus = m.strOpt("lastMessageStatus"),
                previousPhone = m.str("previousPhone"),
                phoneChangedAt = m.longOpt("phoneChangedAt"),
                pendingPhoneConfirmation = m.bool("pendingPhoneConfirmation"),
                isArchived = m.bool("isArchived"),
                archivedAt = m.longOpt("archivedAt"),
                createdAt = m.long("createdAt", System.currentTimeMillis()),
                updatedAt = m.long("updatedAt", System.currentTimeMillis()),
            )
        }

        val phoneHistory = (data["phoneHistory"] as? List<Map<String, Any?>>).orEmpty().map { m ->
            CustomerPhoneHistoryEntity(
                id = m.long("id"),
                customerId = m.long("customerId"),
                oldPhone = m.str("oldPhone"),
                newPhone = m.str("newPhone"),
                sourceLabel = m.str("sourceLabel"),
                confirmed = m.bool("confirmed"),
                timestamp = m.long("timestamp"),
            )
        }

        val transactions = (data["transactions"] as? List<Map<String, Any?>>).orEmpty().map { m ->
            BalanceTransactionEntity(
                id = m.long("id"),
                customerId = m.long("customerId"),
                deltaAmount = m.double("deltaAmount"),
                previousBalance = m.double("previousBalance"),
                newBalance = m.double("newBalance"),
                type = m.str("type"),
                note = m.str("note"),
                timestamp = m.long("timestamp"),
            )
        }

        val templates = (data["templates"] as? List<Map<String, Any?>>).orEmpty().map { m ->
            MessageTemplateEntity(
                id = m.long("id"),
                title = m.str("title"),
                body = m.str("body"),
                isDefault = m.bool("isDefault"),
                targetDirection = m.str("targetDirection", "BOTH"),
                createdAt = m.long("createdAt", System.currentTimeMillis()),
            )
        }

        val sendLogs = (data["sendLogs"] as? List<Map<String, Any?>>).orEmpty().map { m ->
            SendLogEntity(
                id = m.long("id"),
                customerId = m.long("customerId"),
                customerName = m.str("customerName"),
                phone = m.str("phone"),
                renderedMessage = m.str("renderedMessage"),
                status = m.str("status"),
                errorReason = m.strOpt("errorReason"),
                timestamp = m.long("timestamp"),
            )
        }

        val importBatches = (data["importBatches"] as? List<Map<String, Any?>>).orEmpty().map { m ->
            ImportBatchEntity(
                id = m.long("id"),
                fileName = m.str("fileName"),
                sourceLabel = m.str("sourceLabel"),
                currency = m.str("currency"),
                totalInFile = m.int("totalInFile"),
                insertedCount = m.int("insertedCount"),
                updatedCount = m.int("updatedCount"),
                phonesAddedCount = m.int("phonesAddedCount"),
                skippedCount = m.int("skippedCount"),
                totalReceivable = m.double("totalReceivable"),
                totalPayable = m.double("totalPayable"),
                deltaReceivable = m.double("deltaReceivable"),
                deltaPayable = m.double("deltaPayable"),
                increasedCount = m.int("increasedCount"),
                decreasedCount = m.int("decreasedCount"),
                fileHashSha256 = m.str("fileHashSha256"),
                isRolledBack = m.bool("isRolledBack"),
                rolledBackAt = m.longOpt("rolledBackAt"),
                timestamp = m.long("timestamp"),
            )
        }

        val importBatchChanges = (data["importBatchChanges"] as? List<Map<String, Any?>>).orEmpty().map { m ->
            ImportBatchChangeEntity(
                id = m.long("id"),
                batchId = m.long("batchId"),
                customerName = m.str("customerName"),
                changeType = m.str("changeType"),
                previousBalance = m.double("previousBalance"),
                newBalance = m.double("newBalance"),
                deltaAmount = m.double("deltaAmount"),
                targetCustomerId = m.long("targetCustomerId"),
                prevDebitBalance = m.double("prevDebitBalance"),
                prevCreditBalance = m.double("prevCreditBalance"),
                prevArrearsAmount = m.double("prevArrearsAmount"),
                prevCurrentDebtAmount = m.double("prevCurrentDebtAmount"),
                prevPhone = m.str("prevPhone"),
                prevNormalizedPhone = m.str("prevNormalizedPhone"),
                prevPreviousPhone = m.str("prevPreviousPhone"),
                prevNotes = m.str("prevNotes"),
            )
        }

        return BackupPayload(
            formatVersion = formatVersion,
            createdAt = createdAt,
            settings = settings,
            customers = customers,
            phoneHistory = phoneHistory,
            transactions = transactions,
            templates = templates,
            sendLogs = sendLogs,
            importBatches = importBatches,
            importBatchChanges = importBatchChanges,
        )
    }

    private fun deriveAesKey(password: String, salt: ByteArray): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(password.toCharArray(), salt, PBKDF2_ITERATIONS, 256)
        val secret = factory.generateSecret(spec)
        return SecretKeySpec(secret.encoded, "AES")
    }

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun gzipCompress(bytes: ByteArray): ByteArray {
        val bos = ByteArrayOutputStream()
        GZIPOutputStream(bos).use { it.write(bytes) }
        return bos.toByteArray()
    }

    private fun gzipDecompress(bytes: ByteArray): ByteArray {
        val maxDecompressedBytes = 40L * 1024L * 1024L
        val bos = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0L
        GZIPInputStream(ByteArrayInputStream(bytes)).use { gis ->
            while (true) {
                val r = gis.read(buf)
                if (r <= 0) break
                total += r
                if (total > maxDecompressedBytes) {
                    throw IllegalArgumentException("حجم النسخة الاحتياطية يتجاوز الحد الآمن")
                }
                bos.write(buf, 0, r)
            }
        }
        return bos.toByteArray()
    }

    private fun jsonNullableStr(value: String?): String = if (value == null) "null" else jsonStr(value)

    private fun jsonStr(value: String): String {
        val sb = StringBuilder(value.length + 4)
        sb.append('"')
        for (ch in value) {
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (ch.code < 0x20) {
                    sb.append("\\u%04x".format(ch.code))
                } else {
                    sb.append(ch)
                }
            }
        }
        sb.append('"')
        return sb.toString()
    }

    private fun Map<String, Any?>.str(key: String, default: String = ""): String = (this[key] as? String) ?: default
    private fun Map<String, Any?>.strOpt(key: String): String? = this[key] as? String
    private fun Map<String, Any?>.bool(key: String, default: Boolean = false): Boolean = (this[key] as? Boolean) ?: default
    private fun Map<String, Any?>.int(key: String, default: Int = 0): Int = (this[key] as? Number)?.toInt() ?: default
    private fun Map<String, Any?>.long(key: String, default: Long = 0L): Long = (this[key] as? Number)?.toLong() ?: default
    private fun Map<String, Any?>.longOpt(key: String): Long? = (this[key] as? Number)?.toLong()
    private fun Map<String, Any?>.double(key: String, default: Double = 0.0): Double = (this[key] as? Number)?.toDouble() ?: default
    private fun Map<String, Any?>.doubleOpt(key: String): Double? = (this[key] as? Number)?.toDouble()

    fun parseJsonObject(json: String): Map<String, Any?> = MiniJsonParser(json).parseObject()

    /**
     * Minimal zero-dependency RFC-8259 JSON parser (runs identically on Android and JVM tests).
     */
    private class MiniJsonParser(private val src: String) {
        private var pos = 0

        fun parseObject(): Map<String, Any?> {
            skipWs()
            expect('{')
            val map = LinkedHashMap<String, Any?>()
            skipWs()
            if (peek() == '}') {
                pos++
                return map
            }
            while (true) {
                skipWs()
                val key = parseString()
                skipWs()
                expect(':')
                skipWs()
                map[key] = parseValue()
                skipWs()
                when (peek()) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return map
                    }
                    else -> throw IllegalArgumentException("Expected , or } at $pos")
                }
            }
        }

        private fun parseArray(): List<Any?> {
            expect('[')
            val list = ArrayList<Any?>()
            skipWs()
            if (peek() == ']') {
                pos++
                return list
            }
            while (true) {
                skipWs()
                list.add(parseValue())
                skipWs()
                when (peek()) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return list
                    }
                    else -> throw IllegalArgumentException("Expected , or ] at $pos")
                }
            }
        }

        private fun parseValue(): Any? {
            skipWs()
            return when (peek()) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't' -> {
                    expectLiteral("true")
                    true
                }
                'f' -> {
                    expectLiteral("false")
                    false
                }
                'n' -> {
                    expectLiteral("null")
                    null
                }
                else -> parseNumber()
            }
        }

        private fun parseString(): String {
            expect('"')
            val sb = StringBuilder()
            while (pos < src.length) {
                val ch = src[pos++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= src.length) throw IllegalArgumentException("Unterminated escape")
                        when (val esc = src[pos++]) {
                            '"', '\\', '/' -> sb.append(esc)
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > src.length) throw IllegalArgumentException("Invalid unicode escape")
                                val hex = src.substring(pos, pos + 4)
                                sb.append(hex.toInt(16).toChar())
                                pos += 4
                            }
                            else -> throw IllegalArgumentException("Invalid escape \\$esc")
                        }
                    }
                    else -> sb.append(ch)
                }
            }
            throw IllegalArgumentException("Unterminated string")
        }

        private fun parseNumber(): Number {
            val start = pos
            if (pos < src.length && src[pos] == '-') pos++
            while (pos < src.length && src[pos].isDigit()) pos++
            var isFloat = false
            if (pos < src.length && src[pos] == '.') {
                isFloat = true
                pos++
                while (pos < src.length && src[pos].isDigit()) pos++
            }
            if (pos < src.length && (src[pos] == 'e' || src[pos] == 'E')) {
                isFloat = true
                pos++
                if (pos < src.length && (src[pos] == '+' || src[pos] == '-')) pos++
                while (pos < src.length && src[pos].isDigit()) pos++
            }
            val raw = src.substring(start, pos)
            return if (isFloat) {
                raw.toDouble()
            } else {
                raw.toLongOrNull() ?: raw.toDouble()
            }
        }

        private fun skipWs() {
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }

        private fun peek(): Char = if (pos < src.length) src[pos] else '\u0000'

        private fun expect(c: Char) {
            if (pos >= src.length || src[pos] != c) {
                throw IllegalArgumentException("Expected '$c' at $pos")
            }
            pos++
        }

        private fun expectLiteral(lit: String) {
            if (!src.regionMatches(pos, lit, 0, lit.length)) {
                throw IllegalArgumentException("Expected '$lit' at $pos")
            }
            pos += lit.length
        }
    }
}
