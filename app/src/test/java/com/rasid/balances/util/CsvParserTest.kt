package com.rasid.balances.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets

class CsvParserTest {

    @Test
    fun parseBytes_utf8ArabicDebitAndCreditColumns_computesDualSideNetCorrectly() {
        val csv = """
            العميل,الهاتف,عليه,له
            شركة النور,770123456,15000,0
            مؤسسة الأمل,733111222,0,8500
            متجر مزدوج,711222333,12000,2000
        """.trimIndent()

        val result = CsvParser.parseBytes(
            bytes = csv.toByteArray(StandardCharsets.UTF_8),
            defaultCurrency = "ريال يمني",
            defaultCountryCode = "967",
        )

        assertEquals(3, result.items.size)
        val noor = result.items[0]
        assertEquals("شركة النور", noor.name)
        assertEquals("967770123456", noor.normalizedPhone)
        assertEquals(15000.0, noor.balance, 0.001)

        val amal = result.items[1]
        assertEquals(-8500.0, amal.balance, 0.001)

        val dual = result.items[2]
        assertEquals(12000.0, dual.debitBalance, 0.001)
        assertEquals(2000.0, dual.creditBalance, 0.001)
        assertEquals(10000.0, dual.balance, 0.001)
    }

    @Test
    fun parseBytes_semicolonDelimiterWithExcelSep_parsesTrailingMinusAmounts() {
        val csv = """
            sep=;
            الاسم;رقم الجوال;الرصيد
            أحمد صالح;771234567;5000-
            خالد حسن;772345678;3500
        """.trimIndent()

        val result = CsvParser.parseBytes(
            bytes = csv.toByteArray(StandardCharsets.UTF_8),
            defaultCurrency = "ريال سعودي",
            defaultCountryCode = "967",
        )

        assertEquals(2, result.items.size)
        assertEquals(-5000.0, result.items[0].balance, 0.001)
        assertEquals(3500.0, result.items[1].balance, 0.001)
    }

    @Test
    fun evaluateRawSheetWithMapping_respectsManualColumnRoles() {
        val csv = """
            C1,C2,C3
            1001,عميل تجربة,4250
            1002,عميل آخر,-750
        """.trimIndent()

        val workbook = CsvParser.extractRawWorkbook(
            bytes = csv.toByteArray(StandardCharsets.UTF_8),
            fileHash = "hash-123",
        )
        assertTrue(workbook.sheets.isNotEmpty())
        val sheet = workbook.sheets.first()
        val evaluated = CsvParser.evaluateRawSheetWithMapping(
            sheet = sheet,
            headerRowIndex = 0,
            roleMap = mapOf(
                0 to ColumnRole.IGNORE,
                1 to ColumnRole.NAME,
                2 to ColumnRole.BALANCE,
            ),
            sourceLabel = "اختبار يدوي",
            defaultCurrency = "دولار",
            defaultCountryCode = "967",
        )

        assertEquals(2, evaluated.items.size)
        assertEquals("عميل تجربة", evaluated.items[0].name)
        assertEquals(4250.0, evaluated.items[0].balance, 0.001)
        assertEquals(-750.0, evaluated.items[1].balance, 0.001)
    }

    @Test
    fun markInternalDuplicates_flagsDuplicateNormalizedNames() {
        val csv = """
            العميل,الرصيد
            محمد علي,1000
            محمد  عَلِي,2000
        """.trimIndent()
        val res = CsvParser.parseBytes(csv.toByteArray(StandardCharsets.UTF_8), "ريال يمني", "967")
        val marked = CsvParser.markInternalDuplicates(res.items)
        assertTrue(marked[1].isDuplicate)
        assertEquals(DuplicateReason.DUPLICATE_NAME_IN_FILE, marked[1].duplicateReason)
    }

    @Test
    fun detectColumnMapping_mapsAccountTypeAndSkipsGrandTotalSummaryRow() {
        val csv = """
            التاريخ,نوع الحساب,المبلغ,اسم الحساب
            2024-03-05,عليه,"54,000",الاخ/ ربيع الحداد
            2026-06-29,له,"5,000",محمد الشامي
            2026-10-12,له,"72,000",خالي يحيى
            ,,100 محلي,الرصيد الإجمالي - عليه
        """.trimIndent()

        val result = CsvParser.parseBytes(csv.toByteArray(StandardCharsets.UTF_8), "ريال يمني", "967")
        assertEquals(3, result.items.size)
        assertEquals(54000.0, result.items[0].balance, 0.001)
        assertEquals(-5000.0, result.items[1].balance, 0.001)
        assertEquals(-72000.0, result.items[2].balance, 0.001)
    }

    @Test
    fun parseBytes_unsignedBalanceWithCreditColumn_resolvesNegativeNet() {
        val csv = """
            العميل,عليه,له,الرصيد
            ناصر الشامي,,18000,18000
            عبدالسلام الجلال,20000,,20000
        """.trimIndent()

        val result = CsvParser.parseBytes(csv.toByteArray(StandardCharsets.UTF_8), "ريال يمني", "967")
        assertEquals(2, result.items.size)
        assertEquals(-18000.0, result.items[0].balance, 0.001)
        assertEquals(18000.0, result.items[0].creditBalance, 0.001)
        assertEquals(20000.0, result.items[1].balance, 0.001)
    }

    @Test
    fun parseBytes_smartAccountingOmittedDecimals_restoresExactFractions() {
        val csv = """
            العميل;المتأخرات المالية;الذمة المالية;الرصيد الحالي;هاتف;
            التوكل على الله;;-007;-007;777717426;
            النجاح موبايل;;-207${'\u00A0'}72925;-207${'\u00A0'}72925;772000093;
            حساب الزيادة والعجز;266${'\u00A0'}60682;127${'\u00A0'}650;394${'\u00A0'}25682;;
            شوقي العاصمي;;05;05;;
            وكالة الجوبي;;-16${'\u00A0'}44075;-16${'\u00A0'}44075;772636665;
            المتأخرات المالية;الذمة المالية;الرصيد الحالي;
            266${'\u00A0'}60682;-96${'\u00A0'}51957;170${'\u00A0'}08725;
        """.trimIndent()

        val result = CsvParser.parseBytes(csv.toByteArray(StandardCharsets.UTF_8), "ريال يمني", "967")
        assertEquals(5, result.items.size)
        assertEquals(-0.07, result.items[0].balance, 0.0001)
        assertEquals(-207729.25, result.items[1].balance, 0.0001)
        assertEquals(266606.82, result.items[2].arrearsAmount, 0.0001)
        assertEquals(127650.0, result.items[2].currentDebtAmount, 0.0001)
        assertEquals(394256.82, result.items[2].balance, 0.0001)
        assertEquals(0.5, result.items[3].balance, 0.0001)
        assertEquals(-16440.75, result.items[4].balance, 0.0001)
    }
}
