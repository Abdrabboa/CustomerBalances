package com.rasid.balances.automation

enum class WhatsAppDialogError {
    NONE,
    NOT_ON_WHATSAPP,
    INVALID_PHONE,
    NO_INTERNET,
}

/**
 * Pure Kotlin detector for WhatsApp / WhatsApp Business error dialogs:
 * - Unregistered WhatsApp account (`NOT_ON_WHATSAPP`)
 * - Malformed / truncated phone number such as "ليس رقم هاتف صالح" (`INVALID_PHONE`)
 * - Network disconnected / offline alert (`NO_INTERNET`)
 */
object WhatsAppErrorDetector {

    private val TASHKEEL_REGEX = Regex("[\\u064B-\\u065F\\u0670\\u0640]")

    fun normalizeAlertText(raw: String): String {
        return raw
            .replace(TASHKEEL_REGEX, "")
            .replace('أ', 'ا')
            .replace('إ', 'ا')
            .replace('آ', 'ا')
            .replace('ى', 'ي')
            .replace('ة', 'ه')
            .lowercase()
            .trim()
    }

    fun detectDialogError(raw: String): WhatsAppDialogError {
        if (raw.isBlank()) return WhatsAppDialogError.NONE
        val text = normalizeAlertText(raw)

        // 1. Offline / network error dialogs
        if (
            text.contains("لا يوجد اتصال بالانترنت") ||
            text.contains("تاكد من اتصالك بالانترنت") ||
            text.contains("تحقق من اتصالك بالانترنت") ||
            text.contains("تعذر الاتصال بالانترنت") ||
            text.contains("غير متصل بالانترنت") ||
            text.contains("no internet connection") ||
            text.contains("check your internet") ||
            text.contains("not connected to the internet") ||
            text.contains("unable to connect")
        ) {
            return WhatsAppDialogError.NO_INTERNET
        }

        // 2. Unregistered WhatsApp user dialogs (eligible for optional SMS fallback)
        if (
            text.contains("isn't on whatsapp") ||
            text.contains("is not on whatsapp") ||
            text.contains("not on whatsapp") ||
            text.contains("not registered on whatsapp") ||
            text.contains("does not have whatsapp") ||
            text.contains("phone number shared via url is invalid") ||
            text.contains("رقم الهاتف الذي تمت مشاركته عبر الرابط غير صالح") ||
            text.contains("مشاركته عبر الرابط") ||
            text.contains("ليس علي واتساب") ||
            text.contains("ليس في واتساب") ||
            text.contains("ليس لديه واتساب") ||
            text.contains("ليس لديه حساب واتساب") ||
            text.contains("ليس مسجلا في واتساب") ||
            text.contains("ليس مسجلا علي واتساب") ||
            text.contains("غير مسجل") ||
            text.contains("غير موجود علي واتساب") ||
            text.contains("غير موجود في واتساب") ||
            text.contains("لا يمتلك حساب") ||
            text.contains("لا يملك حساب") ||
            text.contains("لا يوجد حساب واتساب")
        ) {
            return WhatsAppDialogError.NOT_ON_WHATSAPP
        }

        // 3. Invalid / incomplete phone number dialogs (e.g. "+96777345188 ليس رقم هاتف صالح.")
        val mentionsPhone = text.contains("رقم هاتف") || text.contains("رقم الهاتف") || text.contains("الرقم")
        val mentionsInvalidAr = (text.contains("ليس") && text.contains("صالح")) ||
            text.contains("غير صالح") ||
            text.contains("غير صحيح") ||
            text.contains("خاطئ")
        val mentionsInvalidEn = text.contains("not a valid phone") ||
            text.contains("isn't a valid") ||
            text.contains("is not valid") ||
            text.contains("invalid phone number")
        if ((mentionsPhone && mentionsInvalidAr) || mentionsInvalidEn || text.contains("ليس رقم هاتف صالح")) {
            return WhatsAppDialogError.INVALID_PHONE
        }

        return WhatsAppDialogError.NONE
    }

    fun isNotOnWhatsAppMessage(raw: String): Boolean {
        return detectDialogError(raw) == WhatsAppDialogError.NOT_ON_WHATSAPP
    }
}
