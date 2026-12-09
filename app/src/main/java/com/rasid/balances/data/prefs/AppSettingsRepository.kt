package com.rasid.balances.data.prefs

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class AppThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
    MONET,
}

enum class WhatsAppAppMode(val packageNameOrNull: String?) {
    AUTO(null),
    OFFICIAL("com.whatsapp"),
    BUSINESS("com.whatsapp.w4b"),
    SMS_DIRECT(null),
}

data class AppSettings(
    val companyName: String = "",
    val hasPromptedCompany: Boolean = false,
    val defaultCurrency: String = "ريال يمني",
    val defaultCountryCode: String = "967",
    val whatsAppAppMode: WhatsAppAppMode = WhatsAppAppMode.AUTO,
    val delayBetweenMessagesSec: Int = 5,
    val sendButtonTimeoutSec: Int = 12,
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val selectedTemplateId: Long = -1L,
    val useSeparateTemplatesByDirection: Boolean = false,
    val selectedDebitTemplateId: Long = -1L,
    val selectedCreditTemplateId: Long = -1L,
    val overdueAlertThreshold: Double = 50000.0,
    val testWhatsAppPhone: String = "",
    val smsFallbackWhenNotOnWhatsApp: Boolean = false,
    val preferredSmsSubscriptionId: Int = -1,
    val lastBackupAt: Long = 0L,
    val lastBackupSizeBytes: Long = 0L,
    val backupReminderDays: Int = 7,
    val ignoredUpdateVersion: String = "",
    val lastUpdateCheckAt: Long = 0L,
) {
    fun isBackupReminderDue(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (backupReminderDays <= 0) return false
        if (lastBackupAt <= 0L) return true
        val elapsedDays = (nowMs - lastBackupAt) / (24L * 60L * 60L * 1000L)
        return elapsedDays >= backupReminderDays
    }
}

/**
 * Persistent preferences repository backed by SharedPreferences and reactive StateFlow.
 */
class AppSettingsRepository(context: Context) {
    private val prefs = context.getSharedPreferences("rasid_settings", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(readFromPrefs())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private fun readFromPrefs(): AppSettings {
        val themeStr = prefs.getString(KEY_THEME_MODE, AppThemeMode.SYSTEM.name) ?: AppThemeMode.SYSTEM.name
        val waStr = prefs.getString(KEY_WA_MODE, WhatsAppAppMode.AUTO.name) ?: WhatsAppAppMode.AUTO.name
        val company = prefs.getString(KEY_COMPANY_NAME, "") ?: ""
        return AppSettings(
            companyName = company,
            hasPromptedCompany = prefs.getBoolean(KEY_COMPANY_PROMPTED, false) || company.isNotBlank(),
            defaultCurrency = prefs.getString(KEY_CURRENCY, "ريال يمني") ?: "ريال يمني",
            defaultCountryCode = prefs.getString(KEY_COUNTRY_CODE, "967") ?: "967",
            whatsAppAppMode = runCatching { WhatsAppAppMode.valueOf(waStr) }.getOrDefault(WhatsAppAppMode.AUTO),
            delayBetweenMessagesSec = prefs.getInt(KEY_DELAY_SEC, 5).coerceIn(2, 30),
            sendButtonTimeoutSec = prefs.getInt(KEY_TIMEOUT_SEC, 12).coerceIn(6, 30),
            themeMode = runCatching { AppThemeMode.valueOf(themeStr) }.getOrDefault(AppThemeMode.SYSTEM),
            selectedTemplateId = prefs.getLong(KEY_TEMPLATE_ID, -1L),
            useSeparateTemplatesByDirection = prefs.getBoolean(KEY_SEPARATE_TEMPLATES, false),
            selectedDebitTemplateId = prefs.getLong(KEY_DEBIT_TEMPLATE_ID, -1L),
            selectedCreditTemplateId = prefs.getLong(KEY_CREDIT_TEMPLATE_ID, -1L),
            overdueAlertThreshold = prefs.getString(KEY_OVERDUE_THRESHOLD_STR, null)
                ?.toDoubleOrNull()
                ?.coerceAtLeast(0.0)
                ?: prefs.getFloat(KEY_OVERDUE_THRESHOLD, 50000f).toDouble().coerceAtLeast(0.0),
            testWhatsAppPhone = prefs.getString(KEY_TEST_WA_PHONE, "") ?: "",
            smsFallbackWhenNotOnWhatsApp = prefs.getBoolean(KEY_SMS_FALLBACK_NOT_WA, false),
            preferredSmsSubscriptionId = prefs.getInt(KEY_SMS_SUB_ID, -1),
            lastBackupAt = prefs.getLong(KEY_LAST_BACKUP_AT, 0L),
            lastBackupSizeBytes = prefs.getLong(KEY_LAST_BACKUP_SIZE, 0L),
            backupReminderDays = prefs.getInt(KEY_BACKUP_REMINDER_DAYS, 7).coerceIn(0, 90),
            ignoredUpdateVersion = prefs.getString(KEY_IGNORED_UPDATE_VERSION, "") ?: "",
            lastUpdateCheckAt = prefs.getLong(KEY_LAST_UPDATE_CHECK_AT, 0L),
        )
    }

    fun updateCompanyName(name: String) = edit {
        val cleaned = name.trim()
        putString(KEY_COMPANY_NAME, cleaned)
        if (cleaned.isNotEmpty()) {
            putBoolean(KEY_COMPANY_PROMPTED, true)
        }
        _settings.update {
            it.copy(
                companyName = cleaned,
                hasPromptedCompany = it.hasPromptedCompany || cleaned.isNotEmpty(),
            )
        }
    }

    fun markCompanyPromptHandled() = edit {
        putBoolean(KEY_COMPANY_PROMPTED, true)
        _settings.update { it.copy(hasPromptedCompany = true) }
    }

    fun updateDefaultCurrency(currency: String) = edit {
        val cleaned = currency.trim().ifEmpty { "ريال يمني" }
        putString(KEY_CURRENCY, cleaned)
        _settings.update { it.copy(defaultCurrency = cleaned) }
    }

    fun updateDefaultCountryCode(code: String) = edit {
        val cleaned = code.filter { it.isDigit() }
        putString(KEY_COUNTRY_CODE, cleaned)
        _settings.update { it.copy(defaultCountryCode = cleaned) }
    }

    fun updateWhatsAppMode(mode: WhatsAppAppMode) = edit {
        putString(KEY_WA_MODE, mode.name)
        _settings.update { it.copy(whatsAppAppMode = mode) }
    }

    fun updateDelaySeconds(seconds: Int) = edit {
        val clamped = seconds.coerceIn(2, 30)
        putInt(KEY_DELAY_SEC, clamped)
        _settings.update { it.copy(delayBetweenMessagesSec = clamped) }
    }

    fun updateTimeoutSeconds(seconds: Int) = edit {
        val clamped = seconds.coerceIn(6, 30)
        putInt(KEY_TIMEOUT_SEC, clamped)
        _settings.update { it.copy(sendButtonTimeoutSec = clamped) }
    }

    fun updateThemeMode(mode: AppThemeMode) = edit {
        putString(KEY_THEME_MODE, mode.name)
        _settings.update { it.copy(themeMode = mode) }
    }

    fun updateSelectedTemplateId(id: Long) = edit {
        putLong(KEY_TEMPLATE_ID, id)
        _settings.update { it.copy(selectedTemplateId = id) }
    }

    fun updateSeparateTemplatesByDirection(enabled: Boolean) = edit {
        putBoolean(KEY_SEPARATE_TEMPLATES, enabled)
        _settings.update { it.copy(useSeparateTemplatesByDirection = enabled) }
    }

    fun updateSelectedDebitTemplateId(id: Long) = edit {
        putLong(KEY_DEBIT_TEMPLATE_ID, id)
        _settings.update { it.copy(selectedDebitTemplateId = id) }
    }

    fun updateSelectedCreditTemplateId(id: Long) = edit {
        putLong(KEY_CREDIT_TEMPLATE_ID, id)
        _settings.update { it.copy(selectedCreditTemplateId = id) }
    }

    fun updateOverdueAlertThreshold(amount: Double) = edit {
        val safe = amount.coerceAtLeast(0.0)
        putString(KEY_OVERDUE_THRESHOLD_STR, safe.toBigDecimal().stripTrailingZeros().toPlainString())
        putFloat(KEY_OVERDUE_THRESHOLD, safe.toFloat())
        _settings.update { it.copy(overdueAlertThreshold = safe) }
    }

    fun updateTestWhatsAppPhone(phone: String) = edit {
        val cleaned = phone.trim()
        putString(KEY_TEST_WA_PHONE, cleaned)
        _settings.update { it.copy(testWhatsAppPhone = cleaned) }
    }

    fun updateSmsFallbackWhenNotOnWhatsApp(enabled: Boolean) = edit {
        putBoolean(KEY_SMS_FALLBACK_NOT_WA, enabled)
        _settings.update { it.copy(smsFallbackWhenNotOnWhatsApp = enabled) }
    }

    fun updatePreferredSmsSubscriptionId(subId: Int) = edit {
        putInt(KEY_SMS_SUB_ID, subId)
        _settings.update { it.copy(preferredSmsSubscriptionId = subId) }
    }

    fun recordBackupCreated(timestamp: Long, sizeBytes: Long) = edit {
        putLong(KEY_LAST_BACKUP_AT, timestamp)
        putLong(KEY_LAST_BACKUP_SIZE, sizeBytes)
        _settings.update {
            it.copy(
                lastBackupAt = timestamp,
                lastBackupSizeBytes = sizeBytes,
            )
        }
    }

    fun updateBackupReminderDays(days: Int) = edit {
        val safe = days.coerceIn(0, 90)
        putInt(KEY_BACKUP_REMINDER_DAYS, safe)
        _settings.update { it.copy(backupReminderDays = safe) }
    }

    fun updateIgnoredUpdateVersion(versionName: String) = edit {
        val cleaned = versionName.trim()
        putString(KEY_IGNORED_UPDATE_VERSION, cleaned)
        _settings.update { it.copy(ignoredUpdateVersion = cleaned) }
    }

    fun recordUpdateChecked(timestamp: Long) = edit {
        putLong(KEY_LAST_UPDATE_CHECK_AT, timestamp)
        _settings.update { it.copy(lastUpdateCheckAt = timestamp) }
    }

    fun applyRestoredSettings(restored: AppSettings) = edit {
        putString(KEY_COMPANY_NAME, restored.companyName)
        putBoolean(KEY_COMPANY_PROMPTED, restored.hasPromptedCompany || restored.companyName.isNotBlank())
        putString(KEY_CURRENCY, restored.defaultCurrency)
        putString(KEY_COUNTRY_CODE, restored.defaultCountryCode)
        putString(KEY_WA_MODE, restored.whatsAppAppMode.name)
        putInt(KEY_DELAY_SEC, restored.delayBetweenMessagesSec.coerceIn(2, 30))
        putInt(KEY_TIMEOUT_SEC, restored.sendButtonTimeoutSec.coerceIn(6, 30))
        putString(KEY_THEME_MODE, restored.themeMode.name)
        putLong(KEY_TEMPLATE_ID, restored.selectedTemplateId)
        putBoolean(KEY_SEPARATE_TEMPLATES, restored.useSeparateTemplatesByDirection)
        putLong(KEY_DEBIT_TEMPLATE_ID, restored.selectedDebitTemplateId)
        putLong(KEY_CREDIT_TEMPLATE_ID, restored.selectedCreditTemplateId)
        val safeThreshold = restored.overdueAlertThreshold.coerceAtLeast(0.0)
        putString(KEY_OVERDUE_THRESHOLD_STR, safeThreshold.toBigDecimal().stripTrailingZeros().toPlainString())
        putFloat(KEY_OVERDUE_THRESHOLD, safeThreshold.toFloat())
        putString(KEY_TEST_WA_PHONE, restored.testWhatsAppPhone)
        putBoolean(KEY_SMS_FALLBACK_NOT_WA, restored.smsFallbackWhenNotOnWhatsApp)
        putInt(KEY_SMS_SUB_ID, restored.preferredSmsSubscriptionId)
        putInt(KEY_BACKUP_REMINDER_DAYS, restored.backupReminderDays.coerceIn(0, 90))
        _settings.value = readFromPrefs()
    }

    private inline fun edit(block: android.content.SharedPreferences.Editor.() -> Unit) {
        prefs.edit().apply(block).apply()
    }

    private companion object {
        const val KEY_COMPANY_NAME = "company_name"
        const val KEY_COMPANY_PROMPTED = "company_prompted"
        const val KEY_CURRENCY = "default_currency"
        const val KEY_COUNTRY_CODE = "default_country_code"
        const val KEY_WA_MODE = "whatsapp_mode"
        const val KEY_DELAY_SEC = "delay_between_messages_sec"
        const val KEY_TIMEOUT_SEC = "send_button_timeout_sec"
        const val KEY_THEME_MODE = "theme_mode"
        const val KEY_TEMPLATE_ID = "selected_template_id"
        const val KEY_SEPARATE_TEMPLATES = "use_separate_templates_by_direction"
        const val KEY_DEBIT_TEMPLATE_ID = "selected_debit_template_id"
        const val KEY_CREDIT_TEMPLATE_ID = "selected_credit_template_id"
        const val KEY_OVERDUE_THRESHOLD = "overdue_alert_threshold"
        const val KEY_OVERDUE_THRESHOLD_STR = "overdue_alert_threshold_precise"
        const val KEY_TEST_WA_PHONE = "test_whatsapp_phone"
        const val KEY_SMS_FALLBACK_NOT_WA = "sms_fallback_not_on_whatsapp"
        const val KEY_SMS_SUB_ID = "preferred_sms_subscription_id"
        const val KEY_LAST_BACKUP_AT = "last_backup_at"
        const val KEY_LAST_BACKUP_SIZE = "last_backup_size"
        const val KEY_BACKUP_REMINDER_DAYS = "backup_reminder_days"
        const val KEY_IGNORED_UPDATE_VERSION = "ignored_update_version"
        const val KEY_LAST_UPDATE_CHECK_AT = "last_update_check_at"
    }
}
