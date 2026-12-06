package com.rasid.balances

import com.rasid.balances.data.local.CustomerEntity
import com.rasid.balances.util.BalanceDirection
import com.rasid.balances.util.CsvParser
import com.rasid.balances.util.DuplicateReason
import com.rasid.balances.util.ImportFileRouter
import com.rasid.balances.util.ImportParseOutcome
import com.rasid.balances.util.NormalizationUtils
import com.rasid.balances.util.PdfCustomerParser
import com.rasid.balances.util.SupportedImportType
import com.rasid.balances.util.TemplateEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.zip.Deflater

class CsvParserAndNormalizationTest {

    @Test
    fun parseLocalizedNumbersHandlesSpacesTrailingMinusAndCommaDecimals() {
        assertEquals(-2500.0, NormalizationUtils.parseLocalizedNumber("-2\u00A0500")!!, 0.001)
        assertEquals(-2500.0, NormalizationUtils.parseLocalizedNumber("2 500-")!!, 0.001)
        assertEquals(-1500.0, NormalizationUtils.parseLocalizedNumber("(1,500)")!!, 0.001)
        assertEquals(-153694.25, NormalizationUtils.parseLocalizedNumber("-153\u00A0694,25")!!, 0.001)
        assertEquals(-0.07, NormalizationUtils.parseLocalizedNumber("-0,07")!!, 0.001)
        assertEquals(0.5, NormalizationUtils.parseLocalizedNumber("0,5")!!, 0.001)
        assertEquals(23750.0, NormalizationUtils.parseLocalizedNumber("23750.0")!!, 0.001)
        assertEquals(1250.5, NormalizationUtils.parseLocalizedNumber("1,250.50")!!, 0.001)
        assertEquals(3500.0, NormalizationUtils.parseLocalizedNumber("٣٥٠٠")!!, 0.001)
    }

    @Test
    fun phoneNormalizationHandlesYemenExcelFloatsScientificAndMultiNumbers() {
        val expected = "967770123456"
        assertEquals(expected, NormalizationUtils.normalizePhone("+967 770 433 218", "967"))
        assertEquals(expected, NormalizationUtils.normalizePhone("00967770123456", "967"))
        assertEquals(expected, NormalizationUtils.normalizePhone("0770123456", "967"))
        assertEquals(expected, NormalizationUtils.normalizePhone("770123456", "967"))
        assertEquals(expected, NormalizationUtils.normalizePhone("770123456.0", "967"))
        assertEquals(expected, NormalizationUtils.normalizePhone("9.67770123456E11", "967"))
        assertEquals(expected, NormalizationUtils.normalizePhone("770123456 / 733000111", "967"))
        assertEquals("", NormalizationUtils.normalizePhone("", "967"))
    }

    @Test
    fun parseSmartPhoneReportSkipsPageHeadersAndTotalsAndDetectsDuplicates() {
        val csv = """
            |﻿أرصدة العملاء;(شركة النخبة للتجارة);;
            |;
            |من تاريخ:;14-10-2026;
            |إلى تاريخ:;28-11-2026;
            |العملة;ريال يمني;
            |العميل;المتأخرات المالية;الذمة المالية;الرصيد الحالي;
            |ابراهيم احمد (بقالة الأمل);20 300;11 000;31 300;
            |النجاح موبايل(تلفونات شعوب);;-153 694,25;-153 694,25;
            |إبراهيم احمد (بقالة الأمل);1 000;;1 000;
            |القائم بالطباعة;النخبة;صفحة 1 إلى 7;تاريخ الطباعة;28-11-2026;
            |المتأخرات المالية;الذمة المالية;الرصيد الحالي;
            |1 254 450,82;371 824,43;1 626 275,24;
        """.trimMargin()

        val result = CsvParser.parse(
            ByteArrayInputStream(csv.toByteArray(StandardCharsets.UTF_8)),
            defaultCurrency = "ريال يمني",
            defaultCountryCode = "967",
        )

        assertEquals("ريال يمني", result.detectedCurrency)
        assertEquals(3, result.items.size)
        assertEquals(31300.0, result.items[0].balance, 0.001)
        assertEquals(BalanceDirection.DEBIT_ON_CUSTOMER, NormalizationUtils.directionOf(result.items[0].balance))
        assertEquals(-153694.25, result.items[1].balance, 0.001)
        assertEquals(BalanceDirection.CREDIT_TO_CUSTOMER, NormalizationUtils.directionOf(result.items[1].balance))
        assertEquals(DuplicateReason.DUPLICATE_NAME_IN_FILE, result.items[2].duplicateReason)
    }

    @Test
    fun parseCsvExtractsPhonesFromTitledDynamicAndUnnamedColumns() {
        val titledCsv = """
            |كشف العملاء المحدث
            |التاريخ: 28-11-2026
            |رقم العميل,اسم العميل,الرقم,الرصيد
            |1,أحمد الحبيشي,770123456.0,23750.0
            |2,محمد القاضي,0770123456,7950.0
            |3,سامي الشامي,9.67733111222E11,1500
        """.trimMargin()

        val result1 = CsvParser.parse(
            ByteArrayInputStream(titledCsv.toByteArray(StandardCharsets.UTF_8)),
            defaultCurrency = "ريال يمني",
            defaultCountryCode = "967",
        )

        assertEquals(3, result1.items.size)
        assertEquals("أحمد الحبيشي", result1.items[0].name)
        assertEquals("967770123456", result1.items[0].normalizedPhone)
        assertEquals(DuplicateReason.DUPLICATE_PHONE_IN_FILE, result1.items[1].duplicateReason)
        assertEquals("967733111222", result1.items[2].normalizedPhone)

        // Accounting format with reordered phone column
        val accountingWithPhone = """
            |أرصدة العملاء;(التجارة الحديثة);;
            |العميل;التلفون;المتأخرات المالية;الذمة المالية;الرصيد الحالي;
            |بقالة النور;0771234567;1 000;2 500;3 500;
        """.trimMargin()

        val result2 = CsvParser.parse(
            ByteArrayInputStream(accountingWithPhone.toByteArray(StandardCharsets.UTF_8)),
            defaultCurrency = "ريال يمني",
            defaultCountryCode = "967",
        )
        assertEquals(1, result2.items.size)
        assertEquals("967771234567", result2.items[0].normalizedPhone)
        assertEquals(3500.0, result2.items[0].balance, 0.001)
    }

    @Test
    fun strictFileValidationSupportsCsvExcelAndReadablePdfOnly() {
        // Reject truncated/corrupt ZIP or non-spreadsheet binaries (e.g. .docx / truncated .xlsx)
        val corruptZipBytes = byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x14, 0x00)
        val resCorruptZip = ImportFileRouter.parseAndValidateBytes(
            bytes = corruptZipBytes,
            fileName = "corrupt.xlsx",
            mimeType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            defaultCurrency = "ريال يمني",
            defaultCountryCode = "967",
        )
        assertTrue(resCorruptZip is ImportParseOutcome.UnsupportedOrInvalid)

        // Reject PNG masquerading as CSV
        val pngBytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        val resFakeCsv = ImportFileRouter.parseAndValidateBytes(
            bytes = pngBytes,
            fileName = "fake.csv",
            mimeType = "text/csv",
            defaultCurrency = "ريال يمني",
            defaultCountryCode = "967",
        )
        assertTrue(resFakeCsv is ImportParseOutcome.UnsupportedOrInvalid)

        // Reject plain .txt extension even with valid CSV text
        val validCsvBytes = "الاسم,الهاتف,المبلغ\nعلي,770123456,500".toByteArray(StandardCharsets.UTF_8)
        val resTxt = ImportFileRouter.parseAndValidateBytes(
            bytes = validCsvBytes,
            fileName = "notes.txt",
            mimeType = "text/plain",
            defaultCurrency = "ريال يمني",
            defaultCountryCode = "967",
        )
        assertTrue(resTxt is ImportParseOutcome.UnsupportedOrInvalid)

        // Accept valid .csv even when OS passes text/plain mime
        val resCsv = ImportFileRouter.parseAndValidateBytes(
            bytes = validCsvBytes,
            fileName = "customers.csv",
            mimeType = "text/plain",
            defaultCurrency = "ريال يمني",
            defaultCountryCode = "967",
        )
        assertTrue(resCsv is ImportParseOutcome.Success)
        assertEquals(SupportedImportType.CSV, (resCsv as ImportParseOutcome.Success).type)

        // Reject image-only unreadable PDF
        val imageOnlyPdf = buildMinimalPdf(
            contentStream = "q 100 0 0 100 10 10 cm /Img1 Do Q",
            toUnicodeCMap = null,
        )
        val resScannedPdf = ImportFileRouter.parseAndValidateBytes(
            bytes = imageOnlyPdf,
            fileName = "scanned.pdf",
            mimeType = "application/pdf",
            defaultCurrency = "ريال يمني",
            defaultCountryCode = "967",
        )
        assertTrue(resScannedPdf is ImportParseOutcome.UnsupportedOrInvalid)
    }

    @Test
    fun parseSearchablePdfExtractsArabicCustomersPhonesAndBalances() {
        val cmap = """
            /CIDInit /ProcSet findresource begin 12 dict begin begincmap
            1 begincodespacerange <0000> <FFFF> endcodespacerange
            6 beginbfchar
            <0001> <0627>
            <0002> <0644>
            <0003> <0639>
            <0004> <0645>
            <0005> <064A>
            <0006> <062D>
            endbfchar
            endcmap
        """.trimIndent()
        // Table header: (العميل) at x=420, Phone at x=250, Balance at x=90; Row1: Ali, 770123456, 12500
        val stream = """
            BT /F1 12 Tf 1 0 0 1 90 700 Tm (Balance) Tj ET
            BT /F1 12 Tf 1 0 0 1 250 700 Tm (Phone) Tj ET
            BT /F1 12 Tf 1 0 0 1 420 700 Tm <000100020003000400050002> Tj ET
            BT /F1 12 Tf 1 0 0 1 90 675 Tm (12,500) Tj ET
            BT /F1 12 Tf 1 0 0 1 250 675 Tm (0770123456) Tj ET
            BT /F1 12 Tf 1 0 0 1 420 675 Tm <000600040001> Tj ET
        """.trimIndent()

        val pdfBytes = buildMinimalPdf(contentStream = stream, toUnicodeCMap = cmap)
        val outcome = ImportFileRouter.parseAndValidateBytes(
            bytes = pdfBytes,
            fileName = "report.pdf",
            mimeType = "application/pdf",
            defaultCurrency = "ريال يمني",
            defaultCountryCode = "967",
        )

        assertTrue(outcome is ImportParseOutcome.Success)
        val parsed = (outcome as ImportParseOutcome.Success).parseResult
        assertEquals(SupportedImportType.PDF, outcome.type)
        assertEquals(1, parsed.items.size)
        assertEquals("967770123456", parsed.items[0].normalizedPhone)
        assertEquals(12500.0, parsed.items[0].balance, 0.001)
    }

    @Test
    fun parseRealDeviceCusPdfWhenPresent() {
        val pdfFile = File("/storage/emulated/0/cus.pdf")
        if (!pdfFile.exists() || !pdfFile.canRead()) return

        val bytes = pdfFile.readBytes()
        val outcome = ImportFileRouter.parseAndValidateBytes(
            bytes = bytes,
            fileName = "cus.pdf",
            mimeType = "application/pdf",
            defaultCurrency = "ريال يمني",
            defaultCountryCode = "967",
        )

        assertTrue("Expected Success but got $outcome", outcome is ImportParseOutcome.Success)
        val result = (outcome as ImportParseOutcome.Success).parseResult
        assertEquals(167, result.items.size)
        assertEquals("ريال يمني", result.detectedCurrency)

        val ibrahim = result.items.first { it.name.contains("بقالة الأمل") }
        assertEquals("ابراهيم احمد (بقالة الأمل)", ibrahim.name)
        assertEquals(20300.0, ibrahim.arrearsAmount, 0.001)
        assertEquals(11000.0, ibrahim.currentDebtAmount, 0.001)
        assertEquals(31300.0, ibrahim.balance, 0.001)

        val falah = result.items.first { it.name.contains("النجاح") }
        assertEquals(-153694.25, falah.balance, 0.001)

        val abdrabbo = result.items.first { it.name == "عبدربه الشامي" }
        assertEquals(79675.0, abdrabbo.balance, 0.001)

        val yasir = result.items.first { it.name == "ياسر الشامي" }
        assertEquals(15400.0, yasir.balance, 0.001)

        assertTrue(result.items.none { it.name.contains("القائم بالطباعة") || it.name.contains("الإجمالي") })
    }

    @Test
    fun parseRealDeviceCsvAndPdfWithPhoneColumns() {
        val csvWithIdAndPhone = """
            |الرقم;العميل;الرصيد الحالي;هاتف;جوال;العنوان;
            |122001002;1-زبون نقد;-2 500;;;;
            |122001402;ابراهيم احمد (بقالة الأمل);20 500;771000001;771000001;;
            |122001063;ابو انس السالمي;11 500;771000002;771000003;;
            |122001020;اصيل الحداد;2 000;77100004;77100004;;
            |122001042;بدر المقطري;4 000;508000005;508000005;;
            |الرصيد الحالي;
            |308 53517;
        """.trimMargin()

        val parsedCsv = CsvParser.parse(
            ByteArrayInputStream(csvWithIdAndPhone.toByteArray(StandardCharsets.UTF_8)),
            defaultCurrency = "ريال يمني",
            defaultCountryCode = "967",
        )
        assertEquals(5, parsedCsv.items.size)
        assertEquals("", parsedCsv.items[0].normalizedPhone)
        assertEquals("967771000001", parsedCsv.items[1].normalizedPhone)
        // Prefers جوال over هاتف
        assertEquals("967771000003", parsedCsv.items[2].normalizedPhone)
        assertEquals("96777100004", parsedCsv.items[3].normalizedPhone)
        assertEquals("508000005", parsedCsv.items[4].normalizedPhone)

        // Live file: /storage/emulated/0/أرصدة العملاء.csv
        val realCsvFile = File("/storage/emulated/0/أرصدة العملاء.csv")
        if (realCsvFile.exists() && realCsvFile.canRead()) {
            val outcome = ImportFileRouter.parseAndValidateBytes(
                bytes = realCsvFile.readBytes(),
                fileName = realCsvFile.name,
                mimeType = "text/comma-separated-values",
                defaultCurrency = "ريال يمني",
                defaultCountryCode = "967",
            )
            assertTrue(outcome is ImportParseOutcome.Success)
            val items = (outcome as ImportParseOutcome.Success).parseResult.items
            assertTrue("Expected >=190 rows, got ${items.size}", items.size >= 190)
            assertEquals(97, items.count { it.normalizedPhone.isNotEmpty() })
            val ibrahim = items.first { it.name.contains("بقالة الأمل") }
            assertEquals("967771000001", ibrahim.normalizedPhone)
            val falah = items.first { it.name.contains("النجاح") }
            assertEquals("967771000006", falah.normalizedPhone)
            assertTrue(items.none { it.name.contains("الرصيد الحالي") })
        }

        // Live file: /storage/emulated/0/العملاء.pdf
        val realPhonePdf = File("/storage/emulated/0/العملاء.pdf")
        if (realPhonePdf.exists() && realPhonePdf.canRead()) {
            val outcome = ImportFileRouter.parseAndValidateBytes(
                bytes = realPhonePdf.readBytes(),
                fileName = realPhonePdf.name,
                mimeType = "application/pdf",
                defaultCurrency = "ريال يمني",
                defaultCountryCode = "967",
            )
            assertTrue("Expected Success on العملاء.pdf but got $outcome", outcome is ImportParseOutcome.Success)
            val items = (outcome as ImportParseOutcome.Success).parseResult.items
            assertEquals(143, items.size)
            assertEquals(108, items.count { it.normalizedPhone.isNotEmpty() })
            val ibrahim = items.first { it.name.contains("بقالة الأمل") }
            assertEquals("967771000001", ibrahim.normalizedPhone)
            assertEquals(17000.0, ibrahim.balance, 0.001)
            val abuAnas = items.first { it.name.contains("السالمي") }
            assertEquals("967771000003", abuAnas.normalizedPhone)
            assertEquals(13400.0, abuAnas.balance, 0.001)
            // Wrapped phone rows on Pages 2 & 4
            val dhayf = items.first { it.name.contains("الشامي") && it.balance == 34600.0 }
            assertEquals("966500000001", dhayf.normalizedPhone)
            val qahtani = items.first { it.name.contains("العتيبي") }
            assertEquals("966500000002", qahtani.normalizedPhone)
            assertTrue(items.none { it.name.contains("القائم بالطباعة") || it.name.contains("الإجمالي") })
        }
    }

    @Test
    fun handlesDiverseCsvAndPdfTableLayouts() {
        // 1. Excel sep=; directive + serial '#' + separate مدين / دائن columns + quoted newline cell
        val debitCreditCsv = """
            |sep=;
            |تقرير مراجعة الأرصدة
            |#;اسم الزبون;الواتساب;مدين;دائن;العنوان
            |1;مؤسسة الصباح;771122334;15,500;0;"صنعاء
            |شارع حدة"
            |2;محلات النور;0501234567;0;4,200;الرياض
            |الإجمالي;;;15,500;4,200;
        """.trimMargin()
        val dcRes = CsvParser.parseBytes(debitCreditCsv.toByteArray(StandardCharsets.UTF_8), "ريال يمني", "967")
        assertEquals(2, dcRes.items.size)
        assertEquals("967771122334", dcRes.items[0].normalizedPhone)
        assertEquals(15500.0, dcRes.items[0].balance, 0.001)
        assertTrue(dcRes.items[0].notes.contains("شارع حدة"))
        assertEquals("967501234567", dcRes.items[1].normalizedPhone)
        assertEquals(-4200.0, dcRes.items[1].balance, 0.001)

        // 2. Completely headerless CSV with [Serial, Phone, Name, Balance] column order
        val headerlessCsv = """
            |1,770111222,علي سالم,12500
            |2,773444555,فاطمة حسن,-3000
            |3,777888999,متجر السعادة,0
        """.trimMargin()
        val hlRes = CsvParser.parseBytes(headerlessCsv.toByteArray(StandardCharsets.UTF_8), "ريال يمني", "967")
        assertEquals(3, hlRes.items.size)
        assertEquals("علي سالم", hlRes.items[0].name)
        assertEquals("967770111222", hlRes.items[0].normalizedPhone)
        assertEquals(12500.0, hlRes.items[0].balance, 0.001)
        assertEquals(-3000.0, hlRes.items[1].balance, 0.001)

        // 3. Multi-page PDF where Page 2 omits header row + wrapped phone across lines without هاتف fallback
        val cmap = """
            /CIDInit /ProcSet findresource begin
            12 dict begin
            begincmap
            1 begincodespacerange <0000> <FFFF> endcodespacerange
            5 beginbfrange
            <0030> <0039> <0030>
            <0041> <005A> <0041>
            <0061> <007A> <0061>
            <002D> <002D> <002D>
            <0020> <0020> <0020>
            endbfrange
            endcmap
        """.trimIndent()
        val page1 = """
            BT /F1 10 Tf
            1 0 0 1 50 760 Tm <004E0061006D0065> Tj
            1 0 0 1 180 760 Tm <004D006F00620069006C0065> Tj
            1 0 0 1 300 760 Tm <00420061006C0061006E00630065> Tj
            1 0 0 1 180 745 Tm <00390036003700370037> Tj
            1 0 0 1 50 740 Tm <0041006C0069> Tj
            1 0 0 1 300 740 Tm <0035003000300030> Tj
            1 0 0 1 180 735 Tm <003100320033003400350036> Tj
            ET
        """.trimIndent()
        val page2 = """
            BT /F1 10 Tf
            1 0 0 1 50 760 Tm <004F006D00610072> Tj
            1 0 0 1 180 760 Tm <003700370039003900380038003700370036> Tj
            1 0 0 1 300 760 Tm <0032003500300030002D> Tj
            1 0 0 1 120 40 Tm <005000610067006500200032> Tj
            ET
        """.trimIndent()
        val multiPdf = buildMultiPagePdf(listOf(page1, page2), cmap)
        val pdfRes = PdfCustomerParser.parseBytes(multiPdf, "ريال يمني", "967")
        assertEquals(2, pdfRes.items.size)
        assertEquals("Ali", pdfRes.items[0].name)
        assertEquals("96777123456", pdfRes.items[0].normalizedPhone)
        assertEquals(5000.0, pdfRes.items[0].balance, 0.001)
        assertEquals("Omar", pdfRes.items[1].name)
        assertEquals("967779988776", pdfRes.items[1].normalizedPhone)
        assertEquals(-2500.0, pdfRes.items[1].balance, 0.001)

        // 4. Headerless PDF table with [Serial, Name, Mobile, Balance]
        val hlPdfStream = """
            BT /F1 10 Tf
            1 0 0 1 30 740 Tm <0031> Tj
            1 0 0 1 90 740 Tm <005A006100690064> Tj
            1 0 0 1 200 740 Tm <003700370030003100320033003400350036> Tj
            1 0 0 1 320 740 Tm <0038003000300030> Tj
            1 0 0 1 30 720 Tm <0032> Tj
            1 0 0 1 90 720 Tm <00530061006D0069> Tj
            1 0 0 1 200 720 Tm <003700370033003900390039003100310031> Tj
            1 0 0 1 320 720 Tm <0031003200300030> Tj
            1 0 0 1 30 700 Tm <0033> Tj
            1 0 0 1 90 700 Tm <004E006100640061> Tj
            1 0 0 1 200 700 Tm <003700370035003200320032003300330033> Tj
            1 0 0 1 320 700 Tm <003500300030> Tj
            ET
        """.trimIndent()
        val hlPdfRes = PdfCustomerParser.parseBytes(buildMultiPagePdf(listOf(hlPdfStream), cmap), "ريال يمني", "967")
        assertEquals(3, hlPdfRes.items.size)
        assertEquals("Zaid", hlPdfRes.items[0].name)
        assertEquals("967770123456", hlPdfRes.items[0].normalizedPhone)
        assertEquals(8000.0, hlPdfRes.items[0].balance, 0.001)
        assertEquals("Nada", hlPdfRes.items[2].name)
        assertEquals(500.0, hlPdfRes.items[2].balance, 0.001)
    }

    private fun buildMultiPagePdf(pageStreams: List<String>, toUnicodeCMap: String): ByteArray {
        val sb = ByteArrayOutputStream()
        fun writeAscii(s: String) = sb.write(s.toByteArray(StandardCharsets.ISO_8859_1))
        fun deflateStr(s: String): ByteArray {
            val d = Deflater()
            d.setInput(s.toByteArray(StandardCharsets.ISO_8859_1))
            d.finish()
            val out = ByteArrayOutputStream()
            val buf = ByteArray(1024)
            while (!d.finished()) out.write(buf, 0, d.deflate(buf))
            d.end()
            return out.toByteArray()
        }
        val basePageId = 10
        val kidsRefs = pageStreams.indices.joinToString(" ") { "${basePageId + it * 2} 0 R" }
        writeAscii("%PDF-1.4\n")
        writeAscii("1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n")
        writeAscii("2 0 obj\n<< /Type /Pages /Kids [ $kidsRefs ] /Count ${pageStreams.size} >>\nendobj\n")
        writeAscii("3 0 obj\n<< /Font << /F1 4 0 R >> >>\nendobj\n")
        writeAscii("4 0 obj\n<< /Subtype /Type0 /ToUnicode 5 0 R >>\nendobj\n")
        val cmapBytes = toUnicodeCMap.toByteArray(StandardCharsets.ISO_8859_1)
        writeAscii("5 0 obj\n<< /Length ${cmapBytes.size} >>\nstream\n")
        sb.write(cmapBytes)
        writeAscii("\nendstream\nendobj\n")
        pageStreams.forEachIndexed { idx, content ->
            val pageId = basePageId + idx * 2
            val contentId = pageId + 1
            val comp = deflateStr(content)
            writeAscii("$pageId 0 obj\n<< /Type /Page /Parent 2 0 R /Resources 3 0 R /Contents [ $contentId 0 R ] >>\nendobj\n")
            writeAscii("$contentId 0 obj\n<< /Filter /FlateDecode /Length ${comp.size} >>\nstream\n")
            sb.write(comp)
            writeAscii("\nendstream\nendobj\n")
        }
        writeAscii("trailer\n<< /Root 1 0 R >>\n%%EOF")
        return sb.toByteArray()
    }

    @Test
    fun templateEngineRendersDebitCreditAndEmptyCompanyFallback() {
        val tpl = "مرحبا [اسم العميل] معكم [اسم الشركة] [عليكم أو لكم] مبلغ [المبلغ] [العملة]"
        val debitCustomer = CustomerEntity(
            name = "أحمد",
            normalizedName = "احمد",
            balance = 31300.0,
            currency = "ريال يمني",
        )
        val creditCustomer = CustomerEntity(
            name = "شركة النجاح",
            normalizedName = "شركه النجاح",
            balance = -153694.25,
            currency = "ريال يمني",
        )

        val debitRendered = TemplateEngine.render(tpl, debitCustomer, "شركة النخبة")
        val creditRendered = TemplateEngine.render(tpl, creditCustomer, "")

        assertEquals("مرحبا أحمد معكم شركة النخبة عليكم مبلغ 31,300 ريال يمني", debitRendered)
        assertEquals("مرحبا شركة النجاح معكم إدارة الحسابات لكم مبلغ 153,694.25 ريال يمني", creditRendered)
    }

    private fun buildMinimalPdf(contentStream: String, toUnicodeCMap: String?): ByteArray {
        val deflater = Deflater()
        val rawContent = contentStream.toByteArray(StandardCharsets.ISO_8859_1)
        deflater.setInput(rawContent)
        deflater.finish()
        val compressedOut = ByteArrayOutputStream()
        val buf = ByteArray(1024)
        while (!deflater.finished()) {
            compressedOut.write(buf, 0, deflater.deflate(buf))
        }
        deflater.end()
        val compressedContent = compressedOut.toByteArray()

        val sb = ByteArrayOutputStream()
        fun writeAscii(s: String) = sb.write(s.toByteArray(StandardCharsets.ISO_8859_1))

        writeAscii("%PDF-1.4\n")
        writeAscii("1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n")
        writeAscii("2 0 obj\n<< /Type /Pages /Kids [ 3 0 R ] /Count 1 >>\nendobj\n")
        writeAscii("3 0 obj\n<< /Type /Page /Parent 2 0 R /Resources 4 0 R /Contents [ 5 0 R ] >>\nendobj\n")
        writeAscii("4 0 obj\n<< /Font << /F1 6 0 R >> >>\nendobj\n")
        writeAscii("5 0 obj\n<< /Filter /FlateDecode /Length ${compressedContent.size} >>\nstream\n")
        sb.write(compressedContent)
        writeAscii("\nendstream\nendobj\n")
        if (toUnicodeCMap != null) {
            val cmapBytes = toUnicodeCMap.toByteArray(StandardCharsets.ISO_8859_1)
            writeAscii("6 0 obj\n<< /Subtype /Type0 /ToUnicode 7 0 R >>\nendobj\n")
            writeAscii("7 0 obj\n<< /Length ${cmapBytes.size} >>\nstream\n")
            sb.write(cmapBytes)
            writeAscii("\nendstream\nendobj\n")
        } else {
            writeAscii("6 0 obj\n<< /Subtype /Type1 /BaseFont /Helvetica >>\nendobj\n")
        }
        writeAscii("trailer\n<< /Root 1 0 R >>\n%%EOF")
        return sb.toByteArray()
    }
}
