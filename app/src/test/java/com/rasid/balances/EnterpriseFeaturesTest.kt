package com.rasid.balances

import com.rasid.balances.automation.DirectSmsSender
import com.rasid.balances.automation.WhatsAppErrorDetector
import com.rasid.balances.data.local.BalanceTransactionEntity
import com.rasid.balances.data.local.CustomerEntity
import com.rasid.balances.data.local.CustomerPhoneHistoryEntity
import com.rasid.balances.data.local.ImportBatchChangeEntity
import com.rasid.balances.data.local.ImportBatchEntity
import com.rasid.balances.data.local.MessageTemplateEntity
import com.rasid.balances.data.local.SendLogEntity
import com.rasid.balances.data.prefs.AppSettings
import com.rasid.balances.data.prefs.WhatsAppAppMode
import com.rasid.balances.util.BackupInspectOutcome
import com.rasid.balances.util.BackupManager
import com.rasid.balances.util.BackupPayload
import com.rasid.balances.util.ColumnRole
import com.rasid.balances.util.CsvParser
import com.rasid.balances.util.ImportFileRouter
import com.rasid.balances.util.ImportParseOutcome
import com.rasid.balances.util.NormalizationUtils
import com.rasid.balances.util.SupportedImportType
import com.rasid.balances.util.TemplateEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class EnterpriseFeaturesTest {

    @Test
    fun parsesOpenXmlXlsxWithArabicSharedStringsAndDualBalances() {
        val xlsxBytes = buildMinimalXlsx(
            sharedStrings = listOf(
                "اسم العميل",
                "الجوال",
                "عليه",
                "له",
                "محلات السلام",
                "بقالة النخيل",
            ),
            sheetXml = """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
                  <sheetData>
                    <row r="1">
                      <c r="A1" t="s"><v>0</v></c>
                      <c r="B1" t="s"><v>1</v></c>
                      <c r="C1" t="s"><v>2</v></c>
                      <c r="D1" t="s"><v>3</v></c>
                    </row>
                    <row r="2">
                      <c r="A2" t="s"><v>4</v></c>
                      <c r="B2"><v>771234567</v></c>
                      <c r="C2"><v>15000</v></c>
                      <c r="D2"><v>10000</v></c>
                    </row>
                    <row r="3">
                      <c r="A3" t="s"><v>5</v></c>
                      <c r="B3" t="inlineStr"><is><t>0779876543</t></is></c>
                      <c r="C3"><v>0</v></c>
                      <c r="D3"><v>4500</v></c>
                    </row>
                  </sheetData>
                </worksheet>
            """.trimIndent(),
        )

        val outcome = ImportFileRouter.parseAndValidateBytes(
            bytes = xlsxBytes,
            fileName = "balances.xlsx",
            mimeType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            defaultCurrency = "ريال يمني",
            defaultCountryCode = "967",
        )

        assertTrue("Expected Success but got $outcome", outcome is ImportParseOutcome.Success)
        val success = outcome as ImportParseOutcome.Success
        assertEquals(SupportedImportType.EXCEL, success.type)
        assertTrue(success.fileHashSha256.length == 64)
        assertEquals(2, success.parseResult.items.size)

        val salam = success.parseResult.items[0]
        assertEquals("محلات السلام", salam.name)
        assertEquals("967771234567", salam.normalizedPhone)
        assertEquals(15000.0, salam.debitBalance, 0.001)
        assertEquals(10000.0, salam.creditBalance, 0.001)
        assertEquals(5000.0, salam.balance, 0.001) // Net 15,000 - 10,000 = 5,000 عليه

        val nakheel = success.parseResult.items[1]
        assertEquals("967779876543", nakheel.normalizedPhone)
        assertEquals(-4500.0, nakheel.balance, 0.001)
    }

    @Test
    fun parsesHtmlAndSpreadsheetMlXlsFormatsAndCustomMappingWithUnreadableRows() {
        val xmlXls = """
            <?xml version="1.0"?>
            <Workbook xmlns="urn:schemas-microsoft-com:office:spreadsheet"
                      xmlns:ss="urn:schemas-microsoft-com:office:spreadsheet">
              <Worksheet ss:Name="عملاء">
                <Table>
                  <Row>
                    <Cell><Data ss:Type="String">العمود الاول</Data></Cell>
                    <Cell><Data ss:Type="String">العمود الثاني</Data></Cell>
                    <Cell><Data ss:Type="String">العمود الثالث</Data></Cell>
                  </Row>
                  <Row>
                    <Cell><Data ss:Type="String">التاجر خالد</Data></Cell>
                    <Cell><Data ss:Type="String">775551112</Data></Cell>
                    <Cell><Data ss:Type="Number">22000</Data></Cell>
                  </Row>
                  <Row>
                    <Cell><Data ss:Type="String">12345</Data></Cell>
                    <Cell><Data ss:Type="String"></Data></Cell>
                    <Cell><Data ss:Type="Number">999</Data></Cell>
                  </Row>
                </Table>
              </Worksheet>
            </Workbook>
        """.trimIndent().toByteArray(StandardCharsets.UTF_8)

        val outcome = ImportFileRouter.parseAndValidateBytes(
            bytes = xmlXls,
            fileName = "export.xls",
            mimeType = "application/vnd.ms-excel",
            defaultCurrency = "ريال يمني",
            defaultCountryCode = "967",
        )
        assertTrue(outcome is ImportParseOutcome.Success)
        val wb = (outcome as ImportParseOutcome.Success).workbook!!
        val sheet = wb.sheets.first()

        // Explicit custom column mapping overriding non-standard header names
        val customRoles = mapOf(
            0 to ColumnRole.NAME,
            1 to ColumnRole.PHONE,
            2 to ColumnRole.BALANCE,
        )
        val mapped = CsvParser.evaluateRawSheetWithMapping(
            sheet = sheet,
            headerRowIndex = 0,
            roleMap = customRoles,
            sourceLabel = wb.sourceLabel,
            defaultCurrency = "ريال يمني",
            defaultCountryCode = "967",
        )

        assertEquals(1, mapped.items.size)
        assertEquals("التاجر خالد", mapped.items[0].name)
        assertEquals(2, mapped.items[0].rowNumber)
        assertEquals("967775551112", mapped.items[0].normalizedPhone)
        assertEquals(22000.0, mapped.items[0].balance, 0.001)
        // Row #3 had digits-only name "12345" -> tracked transparently in unreadableRows
        assertEquals(1, mapped.unreadableRows.size)
        assertEquals(3, mapped.unreadableRows[0].rowNumber)
    }

    @Test
    fun parsesBinaryOle2Biff8XlsFileCorrectly() {
        val xlsBytes = buildMinimalBiff8Ole2Xls()
        val outcome = ImportFileRouter.parseAndValidateBytes(
            bytes = xlsBytes,
            fileName = "legacy_97.xls",
            mimeType = "application/vnd.ms-excel",
            defaultCurrency = "ريال يمني",
            defaultCountryCode = "967",
        )
        assertTrue("Expected Success on binary BIFF8 .xls but got $outcome", outcome is ImportParseOutcome.Success)
        val parsed = (outcome as ImportParseOutcome.Success).parseResult
        assertEquals(1, parsed.items.size)
        assertEquals("Ali Store", parsed.items[0].name)
        assertEquals("967770123456", parsed.items[0].normalizedPhone)
        assertEquals(12500.0, parsed.items[0].balance, 0.001)
    }

    @Test
    fun templateEngineSupportsDualBalancePlaceholders() {
        val customer = CustomerEntity(
            name = "مؤسسة الأمل",
            normalizedName = "مؤسسه الامل",
            balance = 5000.0,
            debitBalance = 15000.0,
            creditBalance = 10000.0,
            currency = "ريال يمني",
        )
        val rendered = TemplateEngine.render(
            templateBody = "عليه: [عليه] | له: [له] | الصافي: [الصافي]",
            customer = customer,
            companyName = "شركة النخبة",
        )
        assertEquals("عليه: 15,000 | له: 10,000 | الصافي: 5,000 عليه", rendered)
    }

    @Test
    fun backupExportVerifyEncryptAndTamperDetectionWorkEndToEnd() {
        val payload = BackupPayload(
            createdAt = 1_796_000_000_000L,
            settings = AppSettings(
                companyName = "متجر الخير",
                defaultCurrency = "ريال سعودي",
                useSeparateTemplatesByDirection = true,
                testWhatsAppPhone = "770112233",
                smsFallbackWhenNotOnWhatsApp = true,
            ),
            customers = listOf(
                CustomerEntity(
                    id = 1L,
                    name = "عميل اختبار",
                    normalizedName = "عميل اختبار",
                    phone = "+967770112233",
                    normalizedPhone = "967770112233",
                    balance = 5000.0,
                    debitBalance = 15000.0,
                    creditBalance = 10000.0,
                ),
            ),
            phoneHistory = listOf(
                CustomerPhoneHistoryEntity(
                    id = 1L,
                    customerId = 1L,
                    oldPhone = "+967733000000",
                    newPhone = "+967770112233",
                    sourceLabel = "تعديل يدوي",
                    confirmed = true,
                ),
            ),
            transactions = listOf(
                BalanceTransactionEntity(
                    id = 1L,
                    customerId = 1L,
                    deltaAmount = 5000.0,
                    previousBalance = 0.0,
                    newBalance = 5000.0,
                    type = "رصيد افتتاحي",
                ),
            ),
            templates = listOf(
                MessageTemplateEntity(id = 1L, title = "قالب", body = "مرحبا [اسم العميل]", isDefault = true),
            ),
            sendLogs = listOf(
                SendLogEntity(id = 1L, customerId = 1L, customerName = "عميل اختبار", phone = "+967770112233", renderedMessage = "مرحبا", status = "SENT"),
            ),
            importBatches = listOf(
                ImportBatchEntity(
                    id = 1L,
                    fileName = "test.xlsx",
                    sourceLabel = "Excel",
                    currency = "ريال سعودي",
                    totalInFile = 1,
                    insertedCount = 1,
                    updatedCount = 0,
                    phonesAddedCount = 0,
                    skippedCount = 0,
                    totalReceivable = 5000.0,
                    totalPayable = 0.0,
                    deltaReceivable = 5000.0,
                    deltaPayable = 0.0,
                    increasedCount = 0,
                    decreasedCount = 0,
                    fileHashSha256 = "abc123",
                ),
            ),
            importBatchChanges = listOf(
                ImportBatchChangeEntity(
                    id = 1L,
                    batchId = 1L,
                    customerName = "عميل اختبار",
                    changeType = "NEW",
                    previousBalance = 0.0,
                    newBalance = 5000.0,
                    deltaAmount = 5000.0,
                    targetCustomerId = 1L,
                ),
            ),
        )

        // 1. Plain backup round-trip
        val plainBytes = BackupManager.exportBackup(payload, password = null)
        val plainVerified = BackupManager.inspectAndVerifyBackup(plainBytes, password = null)
        assertTrue(plainVerified is BackupInspectOutcome.Verified)
        val pRes = plainVerified as BackupInspectOutcome.Verified
        assertEquals("متجر الخير", pRes.payload.settings.companyName)
        assertEquals(15000.0, pRes.payload.customers[0].debitBalance, 0.001)
        assertEquals(10000.0, pRes.payload.customers[0].creditBalance, 0.001)
        assertEquals(1, pRes.summary.phoneHistoryCount)

        // 2. Tamper check on plain archive fails cleanly
        val tamperedPlain = plainBytes.copyOf()
        tamperedPlain[tamperedPlain.size - 5] = (tamperedPlain[tamperedPlain.size - 5].toInt() xor 0xFF).toByte()
        val tamperedOutcome = BackupManager.inspectAndVerifyBackup(tamperedPlain, password = null)
        assertTrue(tamperedOutcome is BackupInspectOutcome.CorruptedOrInvalid)

        // 3. Encrypted AES-256-GCM backup round-trip
        val encBytes = BackupManager.exportBackup(payload, password = "MySecretPass123")
        assertTrue(BackupManager.isEncryptedBackup(encBytes))
        assertTrue(BackupManager.inspectAndVerifyBackup(encBytes, null) is BackupInspectOutcome.NeedsPassword)
        assertTrue(BackupManager.inspectAndVerifyBackup(encBytes, "WrongPass") is BackupInspectOutcome.WrongPassword)

        val encVerified = BackupManager.inspectAndVerifyBackup(encBytes, "MySecretPass123")
        assertTrue(encVerified is BackupInspectOutcome.Verified)
        val restoredSettings = (encVerified as BackupInspectOutcome.Verified).payload.settings
        assertEquals("770112233", restoredSettings.testWhatsAppPhone)
        assertTrue(restoredSettings.smsFallbackWhenNotOnWhatsApp)
    }

    @Test
    fun detectsNotOnWhatsAppAlertsAcrossArabicAndEnglishDialogs() {
        assertTrue(WhatsAppErrorDetector.isNotOnWhatsAppMessage("The phone number +967770112233 isn't on WhatsApp."))
        assertTrue(WhatsAppErrorDetector.isNotOnWhatsAppMessage("This number is not on WhatsApp"))
        assertTrue(WhatsAppErrorDetector.isNotOnWhatsAppMessage("رقم الهاتف غير مسجل في واتساب"))
        assertTrue(WhatsAppErrorDetector.isNotOnWhatsAppMessage("هذا الرقم ليس على واتساب"))
        assertTrue(WhatsAppErrorDetector.isNotOnWhatsAppMessage("العميل ليس لديه حساب واتساب"))
        assertTrue(WhatsAppErrorDetector.isNotOnWhatsAppMessage("رقم الهاتف الذي تمت مشاركته عبر الرابط غير صالح"))
        assertTrue(!WhatsAppErrorDetector.isNotOnWhatsAppMessage("إرسال"))
        assertTrue(!WhatsAppErrorDetector.isNotOnWhatsAppMessage("مرحباً أحمد، رصيدك الحالي 5000 ريال"))
    }

    @Test
    fun formatsSmsDestinationsAndMapsCarrierResultCodes() {
        assertEquals("+967770112233", DirectSmsSender.formatSmsDestination("967770112233"))
        assertEquals("+967770112233", DirectSmsSender.formatSmsDestination("+967 770-112-233"))
        assertEquals("+967770112233", DirectSmsSender.formatSmsDestination("٩٦٧٧٧٠١١٢٢٣٣"))
        assertEquals("", DirectSmsSender.formatSmsDestination("123"))
        assertEquals("", DirectSmsSender.formatSmsDestination("   "))
        assertEquals(null, DirectSmsSender.mapSmsResultError(-1))
        assertTrue(DirectSmsSender.mapSmsResultError(2)?.contains("الطيران") == true)
        assertTrue(DirectSmsSender.mapSmsResultError(4)?.contains("شبكة") == true)
    }

    @Test
    fun parsesComplexNumbersAndScientificNotationWithoutDroppingDecimals() {
        assertEquals(394256.82, NormalizationUtils.parseLocalizedNumber("394,256.82") ?: 0.0, 0.0001)
        assertEquals(394256.82, NormalizationUtils.parseLocalizedNumber("394.256,82") ?: 0.0, 0.0001)
        assertEquals(394256.82, NormalizationUtils.parseLocalizedNumber("394,256,82") ?: 0.0, 0.0001)
        assertEquals(394256.82, NormalizationUtils.parseLocalizedNumber("394.256.82") ?: 0.0, 0.0001)
        assertEquals(394256.82, NormalizationUtils.parseLocalizedNumber("3.9425682E5") ?: 0.0, 0.0001)
        assertEquals(394256.82, NormalizationUtils.parseLocalizedNumber("٣٩٤٬٢٥٦٫٨٢") ?: 0.0, 0.0001)
        assertEquals(25.5, NormalizationUtils.parseLocalizedNumber("٢٥،٥٠") ?: 0.0, 0.0001)
        assertEquals("394,256.82", NormalizationUtils.formatAbsAmount(394256.82))

        val sheetXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
              <sheetData>
                <row r="1">
                  <c r="A1" t="s"><v>0</v></c>
                  <c r="B1" t="s"><v>1</v></c>
                </row>
                <row r="2">
                  <c r="A2" t="s"><v>2</v></c>
                  <c r="B2"><v>3.9425682E5</v></c>
                </row>
              </sheetData>
            </worksheet>
        """.trimIndent()
        val xlsxBytes = buildMinimalXlsx(
            sharedStrings = listOf("العميل", "الرصيد", "سعيد محمد"),
            sheetXml = sheetXml,
        )
        val xlsxRes = ImportFileRouter.parseAndValidateBytes(
            bytes = xlsxBytes,
            fileName = "scientific.xlsx",
            mimeType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            defaultCurrency = "ريال يمني",
            defaultCountryCode = "967",
        )
        assertTrue(xlsxRes is ImportParseOutcome.Success)
        val parsed = (xlsxRes as ImportParseOutcome.Success).parseResult
        assertEquals(1, parsed.items.size)
        assertEquals(394256.82, parsed.items[0].balance, 0.0001)
        assertEquals("394,256.82", NormalizationUtils.formatAbsAmount(parsed.items[0].balance))

        val csvRes = ImportFileRouter.parseAndValidateBytes(
            bytes = "الاسم,الرصيد\nسعيد,\"394,256.82\"".toByteArray(StandardCharsets.UTF_8),
            fileName = "decimals.csv",
            mimeType = "text/csv",
            defaultCurrency = "ريال يمني",
            defaultCountryCode = "967",
        )
        assertTrue(csvRes is ImportParseOutcome.Success)
        assertEquals(
            394256.82,
            (csvRes as ImportParseOutcome.Success).parseResult.items[0].balance,
            0.0001,
        )
    }

    @Test
    fun tokenizedArabicAndHamzaSearchMatchesGappedQueries() {
        assertTrue(
            NormalizationUtils.matchesCustomerSearch(
                name = "عبدربه منصور الشامي",
                phone = "770123456",
                normalizedPhone = "967770123456",
                query = "عبد من الهم",
            ),
        )
        assertTrue(
            NormalizationUtils.matchesCustomerSearch(
                name = "أحمد إبراهيم الشامي",
                phone = "770123456",
                normalizedPhone = "967770123456",
                query = "احمد ابرا الهم",
            ),
        )
        assertTrue(
            NormalizationUtils.matchesCustomerSearch(
                name = "عبدربه منصور الشامي",
                phone = "770123456",
                normalizedPhone = "967770123456",
                query = "77012",
            ),
        )
        assertFalse(
            NormalizationUtils.matchesCustomerSearch(
                name = "عبدربه منصور الشامي",
                phone = "770123456",
                normalizedPhone = "967770123456",
                query = "عبد خالد",
            ),
        )
    }

    @Test
    fun backupRoundTripPreservesSmsDirectModeAndBusinessTagRendersCleanly() {
        val payload = BackupPayload(
            createdAt = 1_796_500_000_000L,
            settings = AppSettings(
                companyName = "أنوار التجارية",
                defaultCurrency = "دولار",
                whatsAppAppMode = WhatsAppAppMode.SMS_DIRECT,
                preferredSmsSubscriptionId = 2,
            ),
            customers = emptyList(),
            phoneHistory = emptyList(),
            transactions = emptyList(),
            templates = emptyList(),
            sendLogs = emptyList(),
            importBatches = emptyList(),
            importBatchChanges = emptyList(),
        )
        val raw = BackupManager.exportBackup(payload, password = null)
        val verified = BackupManager.inspectAndVerifyBackup(raw, password = null)
        assertTrue(verified is BackupInspectOutcome.Verified)
        val restored = (verified as BackupInspectOutcome.Verified).payload.settings
        assertEquals(WhatsAppAppMode.SMS_DIRECT, restored.whatsAppAppMode)
        assertEquals(2, restored.preferredSmsSubscriptionId)
        assertEquals("دولار", restored.defaultCurrency)

        val customer = CustomerEntity(
            name = "خالد سعيد",
            normalizedName = "خالد سعيد",
            balance = 394256.82,
            currency = "ريال يمني",
        )
        val rendered = TemplateEngine.render(
            templateBody = "مرحباً [اسم العميل]، معكم [اسم النشاط]. [عليكم أو لكم] [المبلغ] [العملة]",
            customer = customer,
            companyName = "أنوار التجارية",
        )
        assertEquals(
            "مرحباً خالد سعيد، معكم أنوار التجارية. عليكم 394,256.82 ريال يمني",
            rendered,
        )
    }

    private fun buildMinimalXlsx(sharedStrings: List<String>, sheetXml: String): ByteArray {
        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { zos ->
            fun addEntry(name: String, content: String) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray(StandardCharsets.UTF_8))
                zos.closeEntry()
            }
            addEntry(
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/></Types>""",
            )
            addEntry(
                "xl/workbook.xml",
                """<?xml version="1.0" encoding="UTF-8"?><workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="العملاء" sheetId="1" r:id="rId1"/></sheets></workbook>""",
            )
            addEntry(
                "xl/_rels/workbook.xml.rels",
                """<?xml version="1.0" encoding="UTF-8"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Target="worksheets/sheet1.xml"/></Relationships>""",
            )
            val ssItems = sharedStrings.joinToString("") { "<si><t>$it</t></si>" }
            addEntry(
                "xl/sharedStrings.xml",
                """<?xml version="1.0" encoding="UTF-8"?><sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">$ssItems</sst>""",
            )
            addEntry("xl/worksheets/sheet1.xml", sheetXml)
        }
        return bos.toByteArray()
    }

    /**
     * Synthesizes a valid OLE2 Compound Binary File containing a BIFF8 Workbook stream
     * (Globals BOF + BOUNDSHEET + Worksheet BOF + LABEL strings + NUMBER amount).
     */
    private fun buildMinimalBiff8Ole2Xls(): ByteArray {
        val wb = ByteArrayOutputStream()
        fun rec(opcode: Int, payload: ByteArray) {
            val h = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN)
            h.putShort(opcode.toShort())
            h.putShort(payload.size.toShort())
            wb.write(h.array())
            wb.write(payload)
        }
        fun biffBof(type: Int): ByteArray = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(0x0600)
            putShort(type.toShort())
        }.array()
        fun labelRec(row: Int, col: Int, text: String): ByteArray {
            val ascii = text.toByteArray(StandardCharsets.ISO_8859_1)
            return ByteBuffer.allocate(9 + ascii.size).order(ByteOrder.LITTLE_ENDIAN).apply {
                putShort(row.toShort())
                putShort(col.toShort())
                putShort(0)
                putShort(ascii.size.toShort())
                put(0.toByte()) // compressed ASCII
                put(ascii)
            }.array()
        }
        fun numberRec(row: Int, col: Int, v: Double): ByteArray =
            ByteBuffer.allocate(14).order(ByteOrder.LITTLE_ENDIAN).apply {
                putShort(row.toShort())
                putShort(col.toShort())
                putShort(0)
                putDouble(v)
            }.array()

        val bsName = "Sheet1".toByteArray(StandardCharsets.ISO_8859_1)
        val bsLen = 8 + bsName.size
        val computedSheetOffset = (4 + 16) + (4 + bsLen) + 4
        rec(0x0809, biffBof(0x0005))
        rec(
            0x0085,
            ByteBuffer.allocate(bsLen).order(ByteOrder.LITTLE_ENDIAN).apply {
                putInt(computedSheetOffset)
                putShort(0)
                put(bsName.size.toByte())
                put(0.toByte())
                put(bsName)
            }.array(),
        )
        rec(0x000A, ByteArray(0)) // EOF globals
        // Worksheet starts here at exact computedSheetOffset!
        rec(0x0809, biffBof(0x0010))
        rec(0x0204, labelRec(0, 0, "Name"))
        rec(0x0204, labelRec(0, 1, "Phone"))
        rec(0x0204, labelRec(0, 2, "Balance"))
        rec(0x0204, labelRec(1, 0, "Ali Store"))
        rec(0x0204, labelRec(1, 1, "0770123456"))
        rec(0x0203, numberRec(1, 2, 12500.0))
        rec(0x000A, ByteArray(0))

        // Pad Workbook stream to >= 4096 bytes so it lives cleanly in regular FAT sectors
        val wbBytes = wb.toByteArray()
        val sectorCountWb = maxOf(8, (wbBytes.size + 511) / 512)
        // Sectors layout (512 bytes each): 0 = FAT, 1 = Directory, 2..2+sectorCountWb-1 = Workbook stream
        val totalSectors = 2 + sectorCountWb
        val out = ByteArray(512 + totalSectors * 512)
        val hdr = ByteBuffer.wrap(out, 0, 512).slice().order(ByteOrder.LITTLE_ENDIAN)
        // OLE2 Magic D0 CF 11 E0 A1 B1 1A E1
        hdr.put(byteArrayOf(0xD0.toByte(), 0xCF.toByte(), 0x11.toByte(), 0xE0.toByte(), 0xA1.toByte(), 0xB1.toByte(), 0x1A.toByte(), 0xE1.toByte()))
        hdr.putShort(24, 0x003E)
        hdr.putShort(26, 0x0003)
        hdr.putShort(28, 0xFFFE.toShort())
        hdr.putShort(30, 9) // 512B sectors
        hdr.putShort(32, 6) // 64B mini sectors
        hdr.putInt(44, 1) // 1 FAT sector
        hdr.putInt(48, 1) // First Dir sector = 1
        hdr.putInt(56, 4096) // mini cutoff
        hdr.putInt(60, -2) // no minifat
        hdr.putInt(68, -2) // no difat
        hdr.putInt(76, 0) // DIFAT[0] = sector 0 (FAT)

        // Sector 0: FAT
        val fat = ByteBuffer.wrap(out, 512, 512).slice().order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until 128) fat.putInt(i * 4, -1)
        fat.putInt(0 * 4, -3) // FATSECT
        fat.putInt(1 * 4, -2) // Dir EOF
        for (s in 0 until sectorCountWb) {
            val sec = 2 + s
            fat.putInt(sec * 4, if (s == sectorCountWb - 1) -2 else sec + 1)
        }

        // Sector 1: Directory entries (Root Entry + Workbook)
        val dirOff = 512 + 512
        // Entry 0: Root Entry
        val rootName = "Root Entry"
        rootName.forEachIndexed { idx, ch ->
            out[dirOff + idx * 2] = (ch.code and 0xFF).toByte()
            out[dirOff + idx * 2 + 1] = ((ch.code shr 8) and 0xFF).toByte()
        }
        ByteBuffer.wrap(out, dirOff, 128).slice().order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(64, ((rootName.length + 1) * 2).toShort())
            put(66, 5.toByte()) // STGTY_ROOT
            putInt(116, -2)
        }
        // Entry 1: Workbook
        val wbOffDir = dirOff + 128
        val wbName = "Workbook"
        wbName.forEachIndexed { idx, ch ->
            out[wbOffDir + idx * 2] = (ch.code and 0xFF).toByte()
            out[wbOffDir + idx * 2 + 1] = ((ch.code shr 8) and 0xFF).toByte()
        }
        ByteBuffer.wrap(out, wbOffDir, 128).slice().order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(64, ((wbName.length + 1) * 2).toShort())
            put(66, 2.toByte()) // STGTY_STREAM
            putInt(116, 2) // startSector = 2
            putInt(120, wbBytes.size) // size
        }

        // Sector 2+: Workbook stream bytes
        System.arraycopy(wbBytes, 0, out, 512 + 2 * 512, wbBytes.size)
        return out
    }
}
