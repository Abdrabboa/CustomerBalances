package com.rasid.balances.util

import com.rasid.balances.data.local.BalanceTransactionEntity
import com.rasid.balances.data.local.CustomerEntity
import com.rasid.balances.data.local.MessageTemplateEntity
import com.rasid.balances.data.prefs.AppSettings
import com.rasid.balances.data.prefs.AppThemeMode
import com.rasid.balances.data.prefs.WhatsAppAppMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.GZIPOutputStream

class BackupManagerTest {

    private fun samplePayload(): BackupPayload {
        val c1 = CustomerEntity(
            id = 1L,
            name = "مؤسسة الفجر\nفرع عدن",
            normalizedName = "مؤسسه الفجر فرع عدن",
            phone = "770123456",
            normalizedPhone = "967770123456",
            balance = 4500.5,
            debitBalance = 4500.5,
            creditBalance = 0.0,
            currency = "ريال يمني",
            notes = "عميل مهم",
        )
        return BackupPayload(
            formatVersion = 1,
            createdAt = 1_700_000_000_000L,
            settings = AppSettings(
                companyName = "متجر النور",
                hasPromptedCompany = true,
                defaultCurrency = "ريال يمني",
                defaultCountryCode = "967",
                whatsAppAppMode = WhatsAppAppMode.AUTO,
                themeMode = AppThemeMode.DARK,
                overdueAlertThreshold = 12345.67,
                smsFallbackWhenNotOnWhatsApp = true,
            ),
            customers = listOf(c1),
            phoneHistory = emptyList(),
            transactions = listOf(
                BalanceTransactionEntity(
                    id = 10L,
                    customerId = 1L,
                    deltaAmount = 4500.5,
                    previousBalance = 0.0,
                    newBalance = 4500.5,
                    type = "رصيد افتتاحي",
                    note = "عميل جديد",
                ),
            ),
            templates = listOf(
                MessageTemplateEntity(
                    id = 5L,
                    title = "افتراضي",
                    body = "مرحباً [اسم العميل]",
                    isDefault = true,
                ),
            ),
            sendLogs = emptyList(),
            importBatches = emptyList(),
            importBatchChanges = emptyList(),
        )
    }

    @Test
    fun exportAndInspectPlainBackup_roundTripsExactDataAndChecksum() {
        val payload = samplePayload()
        val bytes = BackupManager.exportBackup(payload, password = null)

        val outcome = BackupManager.inspectAndVerifyBackup(bytes, password = null)
        assertTrue(outcome is BackupInspectOutcome.Verified)
        val verified = outcome as BackupInspectOutcome.Verified

        assertEquals(false, verified.summary.isEncrypted)
        assertEquals(1, verified.summary.customersCount)
        assertEquals("متجر النور", verified.payload.settings.companyName)
        assertEquals(12345.67, verified.payload.settings.overdueAlertThreshold, 0.001)
        assertEquals("مؤسسة الفجر\nفرع عدن", verified.payload.customers.first().name)
        assertEquals("ريال يمني", verified.payload.customers.first().currency)
    }

    @Test
    fun encryptedBackup_enforcesPasswordAndVerifiesWhenCorrect() {
        val bytes = BackupManager.exportBackup(samplePayload(), password = "Str0ng!Pass")
        assertTrue(BackupManager.isEncryptedBackup(bytes))

        assertTrue(BackupManager.inspectAndVerifyBackup(bytes, null) is BackupInspectOutcome.NeedsPassword)
        assertTrue(BackupManager.inspectAndVerifyBackup(bytes, "wrong") is BackupInspectOutcome.WrongPassword)

        val ok = BackupManager.inspectAndVerifyBackup(bytes, "Str0ng!Pass")
        assertTrue(ok is BackupInspectOutcome.Verified)
        assertTrue((ok as BackupInspectOutcome.Verified).summary.isEncrypted)
    }

    @Test
    fun malformedUnicodeEscape_returnsCorruptedOrInvalidSafelyWithoutCrashing() {
        val brokenJson = """{"formatVersion":1,"createdAt":1,"checksumSha256":"abc","data":{"companyName":"bad\u12"}}"""
        val bos = ByteArrayOutputStream()
        bos.write(byteArrayOf('R'.code.toByte(), 'B'.code.toByte(), 'K'.code.toByte(), '1'.code.toByte()))
        GZIPOutputStream(bos).use { gz ->
            gz.write(brokenJson.toByteArray(StandardCharsets.UTF_8))
        }
        val outcome = BackupManager.inspectAndVerifyBackup(bos.toByteArray(), password = null)
        assertTrue(outcome is BackupInspectOutcome.CorruptedOrInvalid)
    }
}
