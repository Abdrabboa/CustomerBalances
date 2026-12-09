package com.rasid.balances.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NormalizationUtilsTest {

    @Test
    fun toAsciiDigits_convertsArabicAndEasternDigits() {
        assertEquals("770123456", NormalizationUtils.toAsciiDigits("٧٧٠١٢٣٤٥٦"))
        assertEquals("1234.50", NormalizationUtils.toAsciiDigits("۱۲۳۴٫۵۰"))
    }

    @Test
    fun normalizeName_and_search_handleArabicVariantsAndDiacritics() {
        val normA = NormalizationUtils.normalizeName("  إبراهيم   عَلِيّ  مصطفى ")
        val normB = NormalizationUtils.normalizeName("ابراهيم علي مصطفي")
        assertEquals(normB, normA)

        assertTrue(
            NormalizationUtils.matchesCustomerSearch(
                name = "عبدربه منصور الشامي",
                phone = "773451882",
                normalizedPhone = "967773451882",
                query = "عبد من الهم",
            ),
        )
        assertTrue(
            NormalizationUtils.matchesCustomerSearch(
                name = "عبدربه الشامي",
                phone = "773451882",
                normalizedPhone = "967773451882",
                query = "77345",
            ),
        )
        assertFalse(
            NormalizationUtils.matchesCustomerSearch(
                name = "مؤسسة الفجر",
                phone = "771112223",
                normalizedPhone = "967771112223",
                query = "الشامي",
            ),
        )
    }

    @Test
    fun normalizePhone_handlesLocalInternationalScientificAndMultiNumber() {
        assertEquals("967770123456", NormalizationUtils.normalizePhone("770123456", "967"))
        assertEquals("967770123456", NormalizationUtils.normalizePhone("00967 770 433 218", "967"))
        assertEquals("967770123456", NormalizationUtils.normalizePhone("+967-770-433-218", "967"))
        assertEquals("967770123456", NormalizationUtils.normalizePhone("7.70433218E8", "967"))
        assertEquals("967770123456", NormalizationUtils.normalizePhone("770123456 / 733111222", "967"))
        assertEquals("", NormalizationUtils.normalizePhone("12345", "967"))
    }

    @Test
    fun looksLikePhoneNumber_rejectsDatesAndAmounts() {
        assertTrue(NormalizationUtils.looksLikePhoneNumber("770123456"))
        assertTrue(NormalizationUtils.looksLikePhoneNumber("+967770123456"))
        assertFalse(NormalizationUtils.looksLikePhoneNumber("14-10-2026"))
        assertFalse(NormalizationUtils.looksLikePhoneNumber("1500.50"))
        assertFalse(NormalizationUtils.looksLikePhoneNumber("794\u00A025682"))
    }

    @Test
    fun parseLocalizedNumber_parsesEuropeanArabicAndAccountingFormats() {
        assertEquals(-153694.25, NormalizationUtils.parseLocalizedNumber("-153\u00A0694,25") ?: 0.0, 0.001)
        assertEquals(-1250.5, NormalizationUtils.parseLocalizedNumber("(1,250.50)") ?: 0.0, 0.001)
        assertEquals(-2500.0, NormalizationUtils.parseLocalizedNumber("2500-") ?: 0.0, 0.001)
        assertEquals(2500.75, NormalizationUtils.parseLocalizedNumber("٢٬٥٠٠٫٧٥") ?: 0.0, 0.001)
        assertEquals(25.5, NormalizationUtils.parseLocalizedNumber("25,50 ر.ي.") ?: 0.0, 0.001)
        assertEquals(266606.82, NormalizationUtils.parseLocalizedNumber("266\u00A060682") ?: 0.0, 0.001)
        assertEquals(394256.82, NormalizationUtils.parseLocalizedNumber("394\u00A025682") ?: 0.0, 0.001)
        assertEquals(-207729.25, NormalizationUtils.parseLocalizedNumber("-207\u00A072925") ?: 0.0, 0.001)
        assertEquals(-16440.75, NormalizationUtils.parseLocalizedNumber("-16\u00A044075") ?: 0.0, 0.001)
        assertEquals(1347780.82, NormalizationUtils.parseLocalizedNumber("1\u00A0347\u00A078082") ?: 0.0, 0.001)
        assertEquals(-367543.9, NormalizationUtils.parseLocalizedNumber("-367\u00A05439") ?: 0.0, 0.001)
        assertEquals(-0.07, NormalizationUtils.parseLocalizedNumber("-007") ?: 0.0, 0.0001)
        assertEquals(0.5, NormalizationUtils.parseLocalizedNumber("05") ?: 0.0, 0.0001)
        assertNull(NormalizationUtils.parseLocalizedNumber("08-12-2026"))
        assertNull(NormalizationUtils.parseLocalizedNumber("غير رقمي"))
    }

    @Test
    fun directionAndAmountFormatting_workAccurately() {
        assertEquals(BalanceDirection.DEBIT_ON_CUSTOMER, NormalizationUtils.directionOf(100.0))
        assertEquals("عليه", NormalizationUtils.directionLabel(100.0))
        assertEquals(BalanceDirection.CREDIT_TO_CUSTOMER, NormalizationUtils.directionOf(-50.0))
        assertEquals("له", NormalizationUtils.directionLabel(-50.0))
        assertEquals(BalanceDirection.SETTLED, NormalizationUtils.directionOf(0.001))
        assertEquals("مسدّد", NormalizationUtils.directionLabel(0.001))
        assertEquals("1,250.5", NormalizationUtils.formatAbsAmount(-1250.5))
    }

    @Test
    fun isLikelyIncompleteMobilePhone_flagsTruncatedYemenMobilesOnly() {
        assertTrue(NormalizationUtils.isLikelyIncompleteMobilePhone("96777345188", "967"))
        assertFalse(NormalizationUtils.isLikelyIncompleteMobilePhone("967773451882", "967"))
        assertFalse(NormalizationUtils.isLikelyIncompleteMobilePhone("9671234567", "967"))
        assertFalse(NormalizationUtils.isLikelyIncompleteMobilePhone("", "967"))
    }
}
