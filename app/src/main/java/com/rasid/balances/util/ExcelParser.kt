package com.rasid.balances.util

import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.StringReader
import java.math.BigDecimal
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.util.zip.ZipInputStream
import javax.xml.parsers.SAXParserFactory
import kotlin.math.abs

class ExcelParseException(message: String) : IllegalArgumentException(message)

/**
 * Pure-Kotlin Excel parser supporting:
 * - Modern OpenXML `.xlsx` workbooks (`PK` ZIP containing `xl/workbook.xml` & `xl/worksheets/sheet*.xml`)
 * - Legacy binary `.xls` (OLE2 Compound File / BIFF8 Workbook stream)
 * - XML SpreadsheetML `.xls` & HTML `<table>` `.xls` exports produced by accounting tools
 */
object ExcelParser {

    fun isZipSignature(bytes: ByteArray): Boolean {
        return bytes.size >= 4 &&
            bytes[0] == 0x50.toByte() &&
            bytes[1] == 0x4B.toByte() &&
            (bytes[2] == 0x03.toByte() || bytes[2] == 0x05.toByte() || bytes[2] == 0x07.toByte())
    }

    fun isOle2Signature(bytes: ByteArray): Boolean {
        return bytes.size >= 8 &&
            bytes[0] == 0xD0.toByte() &&
            bytes[1] == 0xCF.toByte() &&
            bytes[2] == 0x11.toByte() &&
            bytes[3] == 0xE0.toByte() &&
            bytes[4] == 0xA1.toByte() &&
            bytes[5] == 0xB1.toByte() &&
            bytes[6] == 0x1A.toByte() &&
            bytes[7] == 0xE1.toByte()
    }

    fun extractRawSheets(bytes: ByteArray, fileHash: String): RawTabularWorkbook {
        val sheets = when {
            isZipSignature(bytes) -> parseXlsxSheets(bytes)
            isOle2Signature(bytes) -> parseBiff8Ole2Sheets(bytes)
            else -> {
                val sample = String(bytes, 0, minOf(bytes.size, 4096), StandardCharsets.UTF_8)
                val lower = sample.lowercase()
                when {
                    lower.contains("<workbook") || lower.contains("urn:schemas-microsoft-com:office:spreadsheet") ->
                        parseSpreadsheetMlSheets(bytes)
                    lower.contains("<table") && lower.contains("<tr") ->
                        parseHtmlTableSheets(bytes)
                    else -> throw ExcelParseException("صيغة ملف الإكسل غير صالحة أو غير مدعومة")
                }
            }
        }

        if (sheets.isEmpty() || sheets.all { it.rows.isEmpty() }) {
            throw ExcelParseException("ملف الإكسل فارغ أو لا يحتوي على صفوف بيانات")
        }

        val mappedSheets = sheets.map { sheet ->
            CsvParser.buildRawSheetWithAutoMapping(sheet.sheetName, sheet.rows)
        }

        return RawTabularWorkbook(
            sourceType = SupportedImportType.EXCEL,
            sourceLabel = if (isZipSignature(bytes)) "ملف Excel (.xlsx)" else "ملف Excel (.xls)",
            fileHashSha256 = fileHash,
            sheets = mappedSheets,
        )
    }

    // ---- 1. OpenXML .xlsx ----

    private data class NamedGrid(
        val sheetName: String,
        val rows: List<RawTableRow>,
    )

    private fun parseXlsxSheets(bytes: ByteArray): List<NamedGrid> {
        val entries = LinkedHashMap<String, ByteArray>()
        var totalUncompressed = 0L
        val maxTotalBytes = 32L * 1024L * 1024L
        val buf = ByteArray(8192)
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val normName = entry.name.replace('\\', '/')
                    val lowerName = normName.lowercase()
                    val isNeededXml = lowerName == "xl/workbook.xml" ||
                        lowerName == "xl/_rels/workbook.xml.rels" ||
                        lowerName == "xl/sharedstrings.xml" ||
                        (lowerName.startsWith("xl/worksheets/") && lowerName.endsWith(".xml"))
                    if (isNeededXml) {
                        val bos = ByteArrayOutputStream()
                        while (true) {
                            val r = zis.read(buf)
                            if (r <= 0) break
                            totalUncompressed += r
                            if (totalUncompressed > maxTotalBytes) {
                                throw ExcelParseException("حجم أوراق Excel المضغوطة كبير جداً")
                            }
                            bos.write(buf, 0, r)
                        }
                        entries[normName] = bos.toByteArray()
                    }
                }
                entry = zis.nextEntry
            }
        }

        if (entries.keys.none { it.startsWith("xl/worksheets/") || it == "xl/workbook.xml" }) {
            throw ExcelParseException("هذا الملف المضغوط ليس جدول Excel (.xlsx) صالحاً")
        }

        val sharedStrings = entries["xl/sharedStrings.xml"]?.let(::parseXlsxSharedStrings).orEmpty()
        val relTargets = entries["xl/_rels/workbook.xml.rels"]?.let(::parseXlsxRels).orEmpty()
        val sheetRefs = entries["xl/workbook.xml"]?.let { wb -> parseXlsxWorkbookSheets(wb, relTargets) }
            .orEmpty()
            .ifEmpty {
                entries.keys
                    .filter { it.startsWith("xl/worksheets/sheet") && it.endsWith(".xml") }
                    .sorted()
                    .mapIndexed { idx, path -> "ورقة ${idx + 1}" to path }
            }

        val grids = mutableListOf<NamedGrid>()
        for ((name, path) in sheetRefs) {
            val xmlBytes = entries[path] ?: entries[path.trimStart('/')] ?: continue
            val rows = parseXlsxWorksheetXml(xmlBytes, sharedStrings)
            if (rows.isNotEmpty()) {
                grids.add(NamedGrid(name, rows))
            }
        }
        return grids
    }

    private fun parseXlsxSharedStrings(xmlBytes: ByteArray): List<String> {
        val list = mutableListOf<String>()
        var inSi = false
        var inT = false
        var inRPh = false
        val currentSi = StringBuilder()

        parseXmlText(
            String(xmlBytes, StandardCharsets.UTF_8),
            object : DefaultHandler() {
                override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes?) {
                    when (tagName(localName, qName)) {
                        "si" -> {
                            inSi = true
                            currentSi.clear()
                        }
                        "rph" -> inRPh = true
                        "t" -> if (inSi && !inRPh) inT = true
                    }
                }

                override fun characters(ch: CharArray, start: Int, length: Int) {
                    if (inSi && inT) currentSi.append(ch, start, length)
                }

                override fun endElement(uri: String?, localName: String?, qName: String?) {
                    when (tagName(localName, qName)) {
                        "t" -> inT = false
                        "rph" -> inRPh = false
                        "si" -> {
                            inSi = false
                            list.add(currentSi.toString())
                        }
                    }
                }
            },
        )
        return list
    }

    private fun parseXlsxRels(xmlBytes: ByteArray): Map<String, String> {
        val rels = HashMap<String, String>()
        parseXmlText(
            String(xmlBytes, StandardCharsets.UTF_8),
            object : DefaultHandler() {
                override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes?) {
                    if (tagName(localName, qName) == "relationship") {
                        val id = attributes.attr("Id").orEmpty()
                        val target = attributes.attr("Target").orEmpty().trimStart('/').removePrefix("../")
                        if (id.isNotEmpty() && target.isNotEmpty()) {
                            val full = if (target.startsWith("xl/")) target else "xl/$target"
                            rels[id] = full
                        }
                    }
                }
            },
        )
        return rels
    }

    private fun parseXlsxWorkbookSheets(xmlBytes: ByteArray, rels: Map<String, String>): List<Pair<String, String>> {
        val list = mutableListOf<Pair<String, String>>()
        var idx = 1
        parseXmlText(
            String(xmlBytes, StandardCharsets.UTF_8),
            object : DefaultHandler() {
                override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes?) {
                    if (tagName(localName, qName) == "sheet") {
                        val name = attributes.attr("name").orEmpty().ifEmpty { "ورقة $idx" }
                        val rid = attributes.attr("id").orEmpty()
                        val target = rels[rid] ?: "xl/worksheets/sheet$idx.xml"
                        list.add(name to target)
                        idx++
                    }
                }
            },
        )
        return list
    }

    private fun parseXlsxWorksheetXml(xmlBytes: ByteArray, sharedStrings: List<String>): List<RawTableRow> {
        val rows = mutableListOf<RawTableRow>()

        var curRowNum = 0
        var curRowCells: MutableMap<Int, String>? = null
        var nextAutoCol = 0
        var curCellCol = 0
        var curCellType = ""
        var inV = false
        var inIs = false
        var inT = false
        val valueBuf = StringBuilder()

        parseXmlText(
            String(xmlBytes, StandardCharsets.UTF_8),
            object : DefaultHandler() {
                override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes?) {
                    when (tagName(localName, qName)) {
                        "row" -> {
                            val rAttr = attributes.attr("r")?.toIntOrNull()
                            curRowNum = rAttr ?: (curRowNum + 1)
                            curRowCells = HashMap()
                            nextAutoCol = 0
                        }
                        "c" -> {
                            val ref = attributes.attr("r").orEmpty()
                            curCellCol = if (ref.isNotEmpty()) decodeExcelColIndex(ref) else nextAutoCol
                            nextAutoCol = curCellCol + 1
                            curCellType = attributes.attr("t").orEmpty()
                            valueBuf.clear()
                        }
                        "v" -> {
                            inV = true
                            valueBuf.clear()
                        }
                        "is" -> {
                            inIs = true
                            valueBuf.clear()
                        }
                        "t" -> if (inIs) inT = true
                    }
                }

                override fun characters(ch: CharArray, start: Int, length: Int) {
                    if (inV || (inIs && inT)) {
                        valueBuf.append(ch, start, length)
                    }
                }

                override fun endElement(uri: String?, localName: String?, qName: String?) {
                    when (tagName(localName, qName)) {
                        "t" -> inT = false
                        "v" -> inV = false
                        "is" -> inIs = false
                        "c" -> {
                            val rawVal = valueBuf.toString().trim()
                            val resolved = when (curCellType) {
                                "s" -> {
                                    val ssIdx = rawVal.toIntOrNull()
                                    if (ssIdx != null && ssIdx in sharedStrings.indices) sharedStrings[ssIdx] else ""
                                }
                                "inlineStr", "str", "e" -> rawVal
                                "b" -> if (rawVal == "1") "نعم" else "لا"
                                else -> formatExcelNumericRaw(rawVal)
                            }
                            if (resolved.isNotEmpty()) {
                                curRowCells?.set(curCellCol, resolved.trim())
                            }
                        }
                        "row" -> {
                            val cellsMap = curRowCells
                            if (cellsMap != null && cellsMap.isNotEmpty()) {
                                val maxCol = cellsMap.keys.maxOrNull() ?: 0
                                val list = List(maxCol + 1) { colIdx -> cellsMap[colIdx].orEmpty() }
                                if (list.any { it.isNotBlank() }) {
                                    rows.add(RawTableRow(rowNumber = curRowNum, cells = list))
                                }
                            }
                            curRowCells = null
                        }
                    }
                }
            },
        )
        return rows
    }

    // ---- 2. XML SpreadsheetML .xls & HTML table .xls ----

    private fun parseSpreadsheetMlSheets(bytes: ByteArray): List<NamedGrid> {
        val xml = decodeTextFallback(bytes)
        val grids = mutableListOf<NamedGrid>()
        var currentSheetName = "ورقة 1"
        var currentRows = mutableListOf<RawTableRow>()
        var rowCounter = 1
        var curRowCells: MutableMap<Int, String>? = null
        var nextCol = 0
        var inData = false
        val buf = StringBuilder()

        parseXmlText(
            xml,
            object : DefaultHandler() {
                override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes?) {
                    when (tagName(localName, qName)) {
                        "worksheet" -> {
                            val fallback = "ورقة ${grids.size + 1}"
                            currentSheetName = attributes.attr("Name").orEmpty().ifEmpty { fallback }
                            currentRows = mutableListOf()
                            rowCounter = 1
                        }
                        "row" -> {
                            curRowCells = HashMap()
                            nextCol = 0
                        }
                        "cell" -> {
                            val explicitIdx = attributes.attr("Index")?.toIntOrNull()?.minus(1)
                            if (explicitIdx != null && explicitIdx >= 0) nextCol = explicitIdx
                        }
                        "data" -> {
                            inData = true
                            buf.clear()
                        }
                    }
                }

                override fun characters(ch: CharArray, start: Int, length: Int) {
                    if (inData) buf.append(ch, start, length)
                }

                override fun endElement(uri: String?, localName: String?, qName: String?) {
                    when (tagName(localName, qName)) {
                        "data" -> {
                            inData = false
                            val txt = buf.toString().trim()
                            if (txt.isNotEmpty()) {
                                curRowCells?.set(nextCol, txt)
                            }
                        }
                        "cell" -> nextCol++
                        "row" -> {
                            val map = curRowCells
                            if (map != null && map.isNotEmpty()) {
                                val maxCol = map.keys.maxOrNull() ?: 0
                                val list = List(maxCol + 1) { map[it].orEmpty() }
                                if (list.any { it.isNotBlank() }) {
                                    currentRows.add(RawTableRow(rowCounter, list))
                                }
                            }
                            rowCounter++
                            curRowCells = null
                        }
                        "worksheet" -> if (currentRows.isNotEmpty()) {
                            grids.add(NamedGrid(currentSheetName, currentRows))
                        }
                    }
                }
            },
        )
        return grids
    }

    private fun parseHtmlTableSheets(bytes: ByteArray): List<NamedGrid> {
        val html = decodeTextFallback(bytes)
        val trRegex = Regex("(?is)<tr\\b[^>]*>(.*?)</tr>")
        val cellRegex = Regex("(?is)<t[dh]\\b[^>]*>(.*?)</t[dh]>")
        val stripTagRegex = Regex("(?is)<[^>]+>")
        val rows = mutableListOf<RawTableRow>()
        var rowNum = 1
        for (trMatch in trRegex.findAll(html)) {
            val cells = cellRegex.findAll(trMatch.groupValues[1]).map { td ->
                decodeHtmlEntities(td.groupValues[1].replace(stripTagRegex, " "))
                    .replace(Regex("\\s+"), " ")
                    .trim()
            }.toList()
            if (cells.any { it.isNotBlank() }) {
                rows.add(RawTableRow(rowNum, cells))
            }
            rowNum++
        }
        return if (rows.isEmpty()) emptyList() else listOf(NamedGrid("جدول Excel", rows))
    }

    // ---- 3. Binary OLE2 + BIFF8 (.xls) ----

    private data class BiffBoundSheet(val offset: Int, val name: String)

    private fun parseBiff8Ole2Sheets(bytes: ByteArray): List<NamedGrid> {
        val workbookBytes = extractOle2WorkbookStream(bytes)
            ?: throw ExcelParseException("هذا الملف ثنائي (.doc أو غيره) وليس جدول Excel (.xls)")

        val buf = ByteBuffer.wrap(workbookBytes).order(ByteOrder.LITTLE_ENDIAN)
        val sst = mutableListOf<String>()
        val boundSheets = mutableListOf<BiffBoundSheet>()

        // Pass 1: Read globals substream (SST + BOUNDSHEET list)
        var pos = 0
        var inGlobals = false
        while (pos + 4 <= workbookBytes.size) {
            val opcode = buf.getShort(pos).toInt() and 0xFFFF
            val recLen = buf.getShort(pos + 2).toInt() and 0xFFFF
            val dataStart = pos + 4
            if (dataStart + recLen > workbookBytes.size) break

            when (opcode) {
                0x0809 -> { // BOF
                    val substreamType = if (recLen >= 4) buf.getShort(dataStart + 2).toInt() and 0xFFFF else 0
                    inGlobals = (substreamType == 0x0005)
                }
                0x000A -> { // EOF
                    if (inGlobals) break
                }
                0x0085 -> { // BOUNDSHEET
                    if (recLen >= 8) {
                        val bofOffset = buf.getInt(dataStart)
                        val nameLen = workbookBytes[dataStart + 6].toInt() and 0xFF
                        val flags = workbookBytes[dataStart + 7].toInt() and 0xFF
                        val isUnicode = (flags and 0x01) != 0
                        val name = readBiffRawChars(workbookBytes, dataStart + 8, nameLen, isUnicode)
                        boundSheets.add(BiffBoundSheet(bofOffset, name.ifEmpty { "ورقة ${boundSheets.size + 1}" }))
                    }
                }
                0x00FC -> { // SST (+ optional following CONTINUE 0x003C records)
                    val chunks = mutableListOf(workbookBytes.copyOfRange(dataStart, dataStart + recLen))
                    var look = dataStart + recLen
                    while (look + 4 <= workbookBytes.size) {
                        val nextOp = buf.getShort(look).toInt() and 0xFFFF
                        val nextLen = buf.getShort(look + 2).toInt() and 0xFFFF
                        if (nextOp != 0x003C || look + 4 + nextLen > workbookBytes.size) break
                        chunks.add(workbookBytes.copyOfRange(look + 4, look + 4 + nextLen))
                        look += 4 + nextLen
                    }
                    parseBiff8SstChunks(chunks, sst)
                    pos = look
                    continue
                }
            }
            pos = dataStart + recLen
        }

        val grids = mutableListOf<NamedGrid>()
        val targets = if (boundSheets.isNotEmpty()) boundSheets else listOf(BiffBoundSheet(0, "ورقة 1"))

        for (bs in targets) {
            val cellsByRow = LinkedHashMap<Int, MutableMap<Int, String>>()
            var p = bs.offset.coerceAtLeast(0)
            var startedSheet = false
            var pendingFormulaCell: Pair<Int, Int>? = null

            while (p + 4 <= workbookBytes.size) {
                val op = buf.getShort(p).toInt() and 0xFFFF
                val len = buf.getShort(p + 2).toInt() and 0xFFFF
                val ds = p + 4
                if (ds + len > workbookBytes.size) break

                if (op == 0x0809) {
                    val type = if (len >= 4) buf.getShort(ds + 2).toInt() and 0xFFFF else 0
                    if (type == 0x0010) {
                        startedSheet = true
                    } else if (startedSheet) {
                        break
                    }
                } else if (op == 0x000A && startedSheet) {
                    break
                } else if (startedSheet) {
                    when (op) {
                        0x00FD -> if (len >= 10) { // LABELSST
                            val r = buf.getShort(ds).toInt() and 0xFFFF
                            val c = buf.getShort(ds + 2).toInt() and 0xFFFF
                            val sIdx = buf.getInt(ds + 6)
                            if (sIdx in sst.indices) {
                                cellsByRow.getOrPut(r) { HashMap() }[c] = sst[sIdx]
                            }
                        }
                        0x0204 -> if (len >= 8) { // LABEL
                            val r = buf.getShort(ds).toInt() and 0xFFFF
                            val c = buf.getShort(ds + 2).toInt() and 0xFFFF
                            val str = readBiff8UnicodeString(workbookBytes, ds + 6)
                            cellsByRow.getOrPut(r) { HashMap() }[c] = str
                        }
                        0x00D6 -> if (len >= 8) { // RSTRING
                            val r = buf.getShort(ds).toInt() and 0xFFFF
                            val c = buf.getShort(ds + 2).toInt() and 0xFFFF
                            val str = readBiff8UnicodeString(workbookBytes, ds + 6)
                            cellsByRow.getOrPut(r) { HashMap() }[c] = str
                        }
                        0x0203 -> if (len >= 14) { // NUMBER
                            val r = buf.getShort(ds).toInt() and 0xFFFF
                            val c = buf.getShort(ds + 2).toInt() and 0xFFFF
                            val num = buf.getDouble(ds + 6)
                            cellsByRow.getOrPut(r) { HashMap() }[c] = formatDoubleClean(num)
                        }
                        0x027E -> if (len >= 10) { // RK
                            val r = buf.getShort(ds).toInt() and 0xFFFF
                            val c = buf.getShort(ds + 2).toInt() and 0xFFFF
                            val rk = buf.getInt(ds + 6)
                            cellsByRow.getOrPut(r) { HashMap() }[c] = formatDoubleClean(decodeRkNumber(rk))
                        }
                        0x00BD -> if (len >= 6) { // MULRK
                            val r = buf.getShort(ds).toInt() and 0xFFFF
                            val firstCol = buf.getShort(ds + 2).toInt() and 0xFFFF
                            val rkCount = (len - 6) / 6
                            val rowMap = cellsByRow.getOrPut(r) { HashMap() }
                            for (k in 0 until rkCount) {
                                val rk = buf.getInt(ds + 4 + k * 6 + 2)
                                rowMap[firstCol + k] = formatDoubleClean(decodeRkNumber(rk))
                            }
                        }
                        0x0006 -> if (len >= 14) { // FORMULA
                            val r = buf.getShort(ds).toInt() and 0xFFFF
                            val c = buf.getShort(ds + 2).toInt() and 0xFFFF
                            val isSpecial = (buf.getShort(ds + 12).toInt() and 0xFFFF) == 0xFFFF
                            if (isSpecial) {
                                val kind = workbookBytes[ds + 6].toInt() and 0xFF
                                if (kind == 0) {
                                    pendingFormulaCell = r to c // Followed by STRING 0x0207
                                } else if (kind == 1) {
                                    val bVal = if (workbookBytes[ds + 8].toInt() != 0) "نعم" else "لا"
                                    cellsByRow.getOrPut(r) { HashMap() }[c] = bVal
                                }
                            } else {
                                val num = buf.getDouble(ds + 6)
                                cellsByRow.getOrPut(r) { HashMap() }[c] = formatDoubleClean(num)
                                pendingFormulaCell = null
                            }
                        }
                        0x0207 -> { // FORMULA STRING
                            pendingFormulaCell?.let { (r, c) ->
                                val str = readBiff8UnicodeString(workbookBytes, ds)
                                cellsByRow.getOrPut(r) { HashMap() }[c] = str
                                pendingFormulaCell = null
                            }
                        }
                    }
                    if (op != 0x0006 && op != 0x0207) {
                        pendingFormulaCell = null
                    }
                }
                p = ds + len
            }

            if (cellsByRow.isNotEmpty()) {
                val rawRows = cellsByRow.entries.sortedBy { it.key }.map { (rIdx, colsMap) ->
                    val maxCol = colsMap.keys.maxOrNull() ?: 0
                    val list = List(maxCol + 1) { colsMap[it].orEmpty().trim() }
                    RawTableRow(rowNumber = rIdx + 1, cells = list)
                }.filter { r -> r.cells.any { it.isNotBlank() } }
                if (rawRows.isNotEmpty()) {
                    grids.add(NamedGrid(bs.name, rawRows))
                }
            }
        }
        return grids
    }

    private fun extractOle2WorkbookStream(bytes: ByteArray): ByteArray? {
        if (bytes.size < 512) return null
        val hdr = ByteBuffer.wrap(bytes, 0, 512).order(ByteOrder.LITTLE_ENDIAN)
        val sectorShift = hdr.getShort(30).toInt() and 0xFFFF
        val miniSectorShift = hdr.getShort(32).toInt() and 0xFFFF
        val sectorSize = 1 shl sectorShift
        val miniSectorSize = 1 shl miniSectorShift
        if (sectorSize < 512 || sectorSize > 8192) return null

        val firstDirSector = hdr.getInt(48)
        val miniStreamCutoff = hdr.getInt(56)
        val firstMiniFatSector = hdr.getInt(60)
        val numMiniFatSectors = hdr.getInt(64)
        val firstDifatSector = hdr.getInt(68)
        val numDifatSectors = hdr.getInt(72)

        fun sectorOffset(secId: Int): Int = 512 + secId * sectorSize
        val totalSectors = (bytes.size - 512) / sectorSize

        val fatSectorIds = mutableListOf<Int>()
        for (i in 0 until 109) {
            val sId = hdr.getInt(76 + i * 4)
            if (sId >= 0) fatSectorIds.add(sId)
        }
        var difatSec = firstDifatSector
        var difatLoops = 0
        while (difatSec >= 0 && difatSec < totalSectors && difatLoops < numDifatSectors + 4) {
            val base = sectorOffset(difatSec)
            val entriesPerSec = (sectorSize / 4) - 1
            val b = ByteBuffer.wrap(bytes, base, sectorSize).slice().order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until entriesPerSec) {
                val sId = b.getInt(i * 4)
                if (sId >= 0) fatSectorIds.add(sId)
            }
            difatSec = b.getInt(entriesPerSec * 4)
            difatLoops++
        }

        val fat = IntArray(fatSectorIds.size * (sectorSize / 4)) { -1 }
        fatSectorIds.forEachIndexed { fIdx, secId ->
            if (secId in 0 until totalSectors) {
                val base = sectorOffset(secId)
                val b = ByteBuffer.wrap(bytes, base, sectorSize).slice().order(ByteOrder.LITTLE_ENDIAN)
                val count = sectorSize / 4
                for (i in 0 until count) {
                    fat[fIdx * count + i] = b.getInt(i * 4)
                }
            }
        }

        fun readChain(startSec: Int, expectedSize: Int = Int.MAX_VALUE): ByteArray {
            val out = ByteArrayOutputStream()
            var s = startSec
            val seen = HashSet<Int>()
            while (s >= 0 && s < totalSectors && seen.add(s) && out.size() < expectedSize) {
                val off = sectorOffset(s)
                val take = minOf(sectorSize, expectedSize - out.size(), bytes.size - off)
                if (take <= 0) break
                out.write(bytes, off, take)
                s = if (s < fat.size) fat[s] else -2
            }
            return out.toByteArray()
        }

        val dirBytes = readChain(firstDirSector)
        val dirEntriesCount = dirBytes.size / 128
        var rootMiniStreamStart = -2
        var rootMiniStreamSize = 0
        var targetStart = -2
        var targetSize = 0

        for (i in 0 until dirEntriesCount) {
            val base = i * 128
            val nameLenBytes = ((dirBytes[base + 64].toInt() and 0xFF) or ((dirBytes[base + 65].toInt() and 0xFF) shl 8))
            val objType = dirBytes[base + 66].toInt() and 0xFF
            val charCount = ((nameLenBytes - 2) / 2).coerceIn(0, 31)
            val entryName = buildString {
                for (c in 0 until charCount) {
                    val ch = (dirBytes[base + c * 2].toInt() and 0xFF) or
                        ((dirBytes[base + c * 2 + 1].toInt() and 0xFF) shl 8)
                    append(ch.toChar())
                }
            }
            val entryBuf = ByteBuffer.wrap(dirBytes, base + 116, 12).slice().order(ByteOrder.LITTLE_ENDIAN)
            val startSector = entryBuf.getInt(0)
            val streamSize = entryBuf.getInt(4)

            if (i == 0 && objType == 5) {
                rootMiniStreamStart = startSector
                rootMiniStreamSize = streamSize
            } else if (objType == 2 && (entryName.equals("Workbook", true) || entryName.equals("Book", true))) {
                targetStart = startSector
                targetSize = streamSize
                break
            }
        }

        if (targetStart < 0 || targetSize <= 0) return null

        return if (targetSize >= miniStreamCutoff || firstMiniFatSector < 0 || rootMiniStreamStart < 0) {
            readChain(targetStart, targetSize)
        } else {
            val miniContainer = readChain(rootMiniStreamStart, rootMiniStreamSize)
            val miniFatBytes = readChain(firstMiniFatSector, numMiniFatSectors * sectorSize)
            val miniFatCount = miniFatBytes.size / 4
            val mfBuf = ByteBuffer.wrap(miniFatBytes).order(ByteOrder.LITTLE_ENDIAN)
            val miniFat = IntArray(miniFatCount) { mfBuf.getInt(it * 4) }

            val out = ByteArrayOutputStream()
            var ms = targetStart
            val seen = HashSet<Int>()
            while (ms >= 0 && seen.add(ms) && out.size() < targetSize) {
                val off = ms * miniSectorSize
                val take = minOf(miniSectorSize, targetSize - out.size(), miniContainer.size - off)
                if (take <= 0) break
                out.write(miniContainer, off, take)
                ms = if (ms < miniFat.size) miniFat[ms] else -2
            }
            out.toByteArray()
        }
    }

    private fun parseBiff8SstChunks(chunks: List<ByteArray>, outStrings: MutableList<String>) {
        if (chunks.isEmpty() || chunks[0].size < 8) return
        val firstBuf = ByteBuffer.wrap(chunks[0]).order(ByteOrder.LITTLE_ENDIAN)
        val uniqueCount = firstBuf.getInt(4).coerceIn(0, 500_000)

        var chunkIdx = 0
        var off = 8

        fun ensureBytes(need: Int): Boolean {
            while (chunkIdx < chunks.size && off >= chunks[chunkIdx].size) {
                chunkIdx++
                off = 0
            }
            return chunkIdx < chunks.size && off + need <= chunks[chunkIdx].size
        }

        fun readU8(): Int {
            while (chunkIdx < chunks.size && off >= chunks[chunkIdx].size) {
                chunkIdx++
                off = 0
            }
            if (chunkIdx >= chunks.size) return 0
            return chunks[chunkIdx][off++].toInt() and 0xFF
        }

        fun readU16(): Int {
            val lo = readU8()
            val hi = readU8()
            return lo or (hi shl 8)
        }

        fun readI32(): Int {
            val b0 = readU8()
            val b1 = readU8()
            val b2 = readU8()
            val b3 = readU8()
            return b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24)
        }

        fun skipBytes(count: Int) {
            var rem = count
            while (rem > 0 && chunkIdx < chunks.size) {
                val avail = chunks[chunkIdx].size - off
                if (avail <= 0) {
                    chunkIdx++
                    off = 0
                    continue
                }
                val take = minOf(rem, avail)
                off += take
                rem -= take
            }
        }

        repeat(uniqueCount) {
            if (!ensureBytes(3)) return
            val charCount = readU16()
            val flags = readU8()
            var isUnicode = (flags and 0x01) != 0
            val hasPhonetic = (flags and 0x04) != 0
            val hasRichText = (flags and 0x08) != 0
            val richRuns = if (hasRichText) readU16() else 0
            val phoneticBytes = if (hasPhonetic) readI32() else 0

            val sb = StringBuilder(charCount)
            var remChars = charCount
            while (remChars > 0 && chunkIdx < chunks.size) {
                if (off >= chunks[chunkIdx].size) {
                    chunkIdx++
                    off = 0
                    if (chunkIdx >= chunks.size) break
                    // Continuation chunk starts with 1-byte compression flag
                    val contFlag = readU8()
                    isUnicode = (contFlag and 0x01) != 0
                    continue
                }
                val byteStep = if (isUnicode) 2 else 1
                val availChars = (chunks[chunkIdx].size - off) / byteStep
                if (availChars <= 0) {
                    chunkIdx++
                    off = 0
                    continue
                }
                val takeChars = minOf(remChars, availChars)
                for (k in 0 until takeChars) {
                    val ch = if (isUnicode) readU16().toChar() else readU8().toChar()
                    sb.append(ch)
                }
                remChars -= takeChars
            }
            if (richRuns > 0) skipBytes(richRuns * 4)
            if (phoneticBytes > 0) skipBytes(phoneticBytes)
            outStrings.add(sb.toString().trim())
        }
    }

    private fun readBiff8UnicodeString(bytes: ByteArray, start: Int): String {
        if (start + 3 > bytes.size) return ""
        val charCount = (bytes[start].toInt() and 0xFF) or ((bytes[start + 1].toInt() and 0xFF) shl 8)
        val flags = bytes[start + 2].toInt() and 0xFF
        val isUnicode = (flags and 0x01) != 0
        var offset = start + 3
        if ((flags and 0x08) != 0) offset += 2
        if ((flags and 0x04) != 0) offset += 4
        return readBiffRawChars(bytes, offset, charCount, isUnicode)
    }

    private fun readBiffRawChars(bytes: ByteArray, start: Int, charCount: Int, isUnicode: Boolean): String {
        if (charCount <= 0 || start >= bytes.size) return ""
        val sb = StringBuilder(charCount)
        var pos = start
        for (i in 0 until charCount) {
            if (isUnicode) {
                if (pos + 1 >= bytes.size) break
                val ch = (bytes[pos].toInt() and 0xFF) or ((bytes[pos + 1].toInt() and 0xFF) shl 8)
                sb.append(ch.toChar())
                pos += 2
            } else {
                if (pos >= bytes.size) break
                sb.append((bytes[pos].toInt() and 0xFF).toChar())
                pos += 1
            }
        }
        return sb.toString().trim()
    }

    private fun decodeRkNumber(rk: Int): Double {
        val base = if ((rk and 0x02) != 0) {
            (rk shr 2).toDouble()
        } else {
            val highBits = (rk.toLong() and 0xFFFFFFFCL) shl 32
            java.lang.Double.longBitsToDouble(highBits)
        }
        return if ((rk and 0x01) != 0) base / 100.0 else base
    }

    // ---- Shared Utilities ----

    private fun decodeExcelColIndex(cellRef: String): Int {
        var col = 0
        for (ch in cellRef) {
            if (ch in 'A'..'Z') {
                col = col * 26 + (ch - 'A' + 1)
            } else if (ch in 'a'..'z') {
                col = col * 26 + (ch - 'a' + 1)
            } else {
                break
            }
        }
        return (col - 1).coerceAtLeast(0)
    }

    private fun formatExcelNumericRaw(raw: String): String {
        if (raw.isEmpty()) return ""
        if (raw.contains('e', ignoreCase = true)) {
            val bd = runCatching { BigDecimal(raw) }.getOrNull()
            if (bd != null) {
                return bd.stripTrailingZeros().toPlainString()
            }
        }
        return raw
    }

    private fun formatDoubleClean(value: Double): String {
        if (!value.isFinite()) return ""
        val bd = BigDecimal.valueOf(value).stripTrailingZeros()
        return bd.toPlainString()
    }

    private fun decodeTextFallback(bytes: ByteArray): String {
        val utf8 = String(bytes, StandardCharsets.UTF_8)
        return if (utf8.contains('\uFFFD')) {
            runCatching { String(bytes, java.nio.charset.Charset.forName("windows-1256")) }.getOrDefault(utf8)
        } else {
            utf8
        }
    }

    private fun decodeHtmlEntities(input: String): String {
        var s = input
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
        s = Regex("&#(\\d+);").replace(s) { m ->
            val cp = m.groupValues[1].toIntOrNull()
            if (cp != null) cp.toChar().toString() else m.value
        }
        return s
    }

    private fun tagName(localName: String?, qName: String?): String {
        val raw = if (!qName.isNullOrEmpty()) qName else localName.orEmpty()
        return raw.lowercase().substringAfter(':')
    }

    private fun Attributes?.attr(name: String): String? {
        if (this == null) return null
        val direct = getValue(name)
        if (direct != null) return direct
        for (i in 0 until length) {
            val q = getQName(i).orEmpty()
            val l = getLocalName(i).orEmpty()
            val raw = (if (q.isNotEmpty()) q else l).substringAfter(':')
            if (raw.equals(name, ignoreCase = true)) {
                return getValue(i)
            }
        }
        return null
    }

    private fun parseXmlText(content: String, handler: DefaultHandler) {
        val factory = SAXParserFactory.newInstance().apply {
            isNamespaceAware = false
            isValidating = false
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            runCatching { setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        }
        val clean = content.removePrefix("\uFEFF")
        factory.newSAXParser().parse(InputSource(StringReader(clean)), handler)
    }
}
