package com.rasid.balances.automation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WhatsAppErrorDetectorTest {

    @Test
    fun detectDialogError_distinguishesNotOnWhatsAppInvalidPhoneAndNoInternet() {
        assertEquals(
            WhatsAppDialogError.NOT_ON_WHATSAPP,
            WhatsAppErrorDetector.detectDialogError("The phone number +967770000000 isn't on WhatsApp."),
        )
        assertEquals(
            WhatsAppDialogError.NOT_ON_WHATSAPP,
            WhatsAppErrorDetector.detectDialogError("رقم الهاتف هذا ليس في واتساب"),
        )
        assertEquals(
            WhatsAppDialogError.NOT_ON_WHATSAPP,
            WhatsAppErrorDetector.detectDialogError("هذا الرَقْم غَيْرُ مُسَجَّلٍ على واتسآب"),
        )

        assertEquals(
            WhatsAppDialogError.INVALID_PHONE,
            WhatsAppErrorDetector.detectDialogError("+96777345188 ليس رقم هاتف صالح."),
        )
        assertEquals(
            WhatsAppDialogError.INVALID_PHONE,
            WhatsAppErrorDetector.detectDialogError("رقم الهاتف المدخل غير صحيح"),
        )
        assertEquals(
            WhatsAppDialogError.INVALID_PHONE,
            WhatsAppErrorDetector.detectDialogError("The phone number +96777345188 is not valid."),
        )

        assertEquals(
            WhatsAppDialogError.NO_INTERNET,
            WhatsAppErrorDetector.detectDialogError("لا يوجد اتصال بالإنترنت."),
        )
        assertEquals(
            WhatsAppDialogError.NO_INTERNET,
            WhatsAppErrorDetector.detectDialogError("No internet connection. Check your connection."),
        )
    }

    @Test
    fun isNotOnWhatsAppMessage_ignoresNormalMessagesBlankInvalidAndOffline() {
        assertTrue(WhatsAppErrorDetector.isNotOnWhatsAppMessage("رقم الهاتف ليس في واتساب"))
        assertFalse(WhatsAppErrorDetector.isNotOnWhatsAppMessage("+96777345188 ليس رقم هاتف صالح."))
        assertFalse(WhatsAppErrorDetector.isNotOnWhatsAppMessage("لا يوجد اتصال بالإنترنت."))
        assertFalse(WhatsAppErrorDetector.isNotOnWhatsAppMessage(""))
        assertFalse(WhatsAppErrorDetector.isNotOnWhatsAppMessage("   "))
        assertFalse(WhatsAppErrorDetector.isNotOnWhatsAppMessage("مرحباً أحمد، عليكم مبلغ 5000 ريال يمني"))
    }

    @Test
    fun normalizeAlertText_stripsDiacriticsAndUnifiesAlefAndTaMarbuta() {
        assertEquals(
            "ليس علي واتساب",
            WhatsAppErrorDetector.normalizeAlertText("  لَيْسَ عَلَى وَاتسَاب "),
        )
    }
}
