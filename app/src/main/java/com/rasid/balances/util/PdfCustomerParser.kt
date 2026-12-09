package com.rasid.balances.util

import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.text.Normalizer
import java.util.zip.Inflater
import kotlin.math.abs

class PdfEncryptedException(message: String) : IllegalArgumentException(message)
class PdfNotReadableException(message: String) : IllegalArgumentException(message)

/**
 * Pure-Kotlin searchable PDF parser and table extractor supporting:
 * - Standard XRef tables, PDF 1.5+ compressed Object Streams (/ObjStm), FlateDecode (+ PNG predictors)
 * - /ToUnicode CMaps (beginbfchar & beginbfrange, 1-byte and 2-byte CIDs) & WinAnsi/Differences fallback
 * - Exact CTM + TextMatrix (Tm/Td/TD/T*) coordinate mapping + /Form XObject recursion
 * - Visual-to-logical Arabic BiDi reconstruction & dynamic column-boundary table parsing
 */
object PdfCustomerParser {

    private data class PdfObj(
        val dictText: String,
        val rawBody: ByteArray,
        val streamBytes: ByteArray?,
    )

    private data class FontDecoder(
        val codeByteLength: Int,
        val toUnicode: Map<Int, String>,
        val singleByteMap: Map<Int, String>,
    ) {
        fun decodeHex(hexRaw: String): String {
            val clean = buildString {
                for (ch in hexRaw) {
                    if (ch in '0'..'9' || ch in 'a'..'f' || ch in 'A'..'F') append(ch)
                }
            }
            if (clean.isEmpty()) return ""
            if (toUnicode.isNotEmpty()) {
                val step = if (codeByteLength == 1) 2 else 4
                val sb = StringBuilder()
                var i = 0
                while (i + step <= clean.length) {
                    val code = clean.substring(i, i + step).toIntOrNull(16)
                    if (code != null) {
                        val mapped = toUnicode[code]
                        if (mapped != null) {
                            sb.append(mapped)
                        } else if (step == 4) {
                            val hi = (code shr 8) and 0xFF
                            val lo = code and 0xFF
                            if (toUnicode.containsKey(hi)) sb.append(toUnicode[hi])
                            if (toUnicode.containsKey(lo)) sb.append(toUnicode[lo])
                        }
                    }
                    i += step
                }
                if (sb.isEmpty() && step == 4 && clean.length == 2) {
                    clean.toIntOrNull(16)?.let { toUnicode[it] }?.let { sb.append(it) }
                }
                return sb.toString()
            }
            val sb = StringBuilder()
            var i = 0
            while (i + 2 <= clean.length) {
                val b = clean.substring(i, i + 2).toIntOrNull(16) ?: 0
                sb.append(decodeByteCode(b))
                i += 2
            }
            return sb.toString()
        }

        fun decodeLiteral(rawBytes: ByteArray): String {
            if (rawBytes.size >= 2 && rawBytes[0] == 0xFE.toByte() && rawBytes[1] == 0xFF.toByte()) {
                return String(rawBytes, 2, rawBytes.size - 2, StandardCharsets.UTF_16BE)
            }
            if (codeByteLength == 2 && toUnicode.isNotEmpty() && rawBytes.size >= 2 && rawBytes.size % 2 == 0) {
                val sb = StringBuilder(rawBytes.size / 2)
                var matched = 0
                var i = 0
                while (i + 1 < rawBytes.size) {
                    val code = ((rawBytes[i].toInt() and 0xFF) shl 8) or (rawBytes[i + 1].toInt() and 0xFF)
                    val mapped = toUnicode[code]
                    if (mapped != null) {
                        sb.append(mapped)
                        matched++
                    }
                    i += 2
                }
                if (matched > 0) return sb.toString()
            }
            val sb = StringBuilder(rawBytes.size)
            for (b in rawBytes) {
                val code = b.toInt() and 0xFF
                sb.append(decodeByteCode(code))
            }
            return sb.toString()
        }

        private fun decodeByteCode(code: Int): String {
            toUnicode[code]?.let { return it }
            singleByteMap[code]?.let { return it }
            return WIN_ANSI_MAP[code] ?: if (code in 32..126) code.toChar().toString() else ""
        }
    }

    private data class TextChunk(
        val y: Float,
        val x: Float,
        val fontSize: Float,
        val text: String,
        val streamIndex: Int = 0,
    )

    private enum class PdfColRole {
        NAME, MOBILE_PHONE, PHONE, ID_OR_CODE, ARREARS, DEBT, DEBIT_AMOUNT, CREDIT_AMOUNT, BALANCE, TYPE, CURRENCY, NOTES, UNKNOWN
    }

    private data class TableColumnDef(
        val index: Int,
        val role: PdfColRole,
        val centerX: Float,
        val minX: Float = centerX,
        val maxX: Float = centerX,
    )

    fun isPdfSignature(bytes: ByteArray): Boolean = findPdfHeaderIndex(bytes) >= 0

    fun extractRawWorkbook(
        bytes: ByteArray,
        fileHash: String,
        defaultCurrency: String,
        defaultCountryCode: String,
    ): RawTabularWorkbook {
        val result = parseBytes(bytes, defaultCurrency, defaultCountryCode)
        val hasPhones = result.items.any { it.phone.isNotEmpty() }
        val hasArrears = result.items.any { abs(it.arrearsAmount) > 0.004 || abs(it.currentDebtAmount) > 0.004 }
        val hasDualSides = result.items.any { it.debitBalance > 0.004 && it.creditBalance > 0.004 }
        val hasNotes = result.items.any { it.notes.isNotEmpty() }

        val headers = mutableListOf("اسم العميل")
        val roles = LinkedHashMap<Int, ColumnRole>()
        roles[0] = ColumnRole.NAME

        if (hasPhones) {
            roles[headers.size] = ColumnRole.PHONE
            headers.add("رقم الهاتف")
        }
        if (hasArrears) {
            roles[headers.size] = ColumnRole.ARREARS
            headers.add("المتأخرات المالية")
            roles[headers.size] = ColumnRole.DEBT
            headers.add("الذمة المالية")
        }
        if (hasDualSides) {
            roles[headers.size] = ColumnRole.DEBIT
            headers.add("عليه")
            roles[headers.size] = ColumnRole.CREDIT
            headers.add("له")
        }
        roles[headers.size] = ColumnRole.BALANCE
        headers.add("الرصيد الحالي")
        if (hasNotes) {
            roles[headers.size] = ColumnRole.NOTES
            headers.add("ملاحظات")
        }

        val rows = mutableListOf(RawTableRow(rowNumber = 1, cells = headers))
        result.items.forEachIndexed { idx, item ->
            val cells = mutableListOf(item.name)
            if (hasPhones) cells.add(item.phone)
            if (hasArrears) {
                cells.add(if (abs(item.arrearsAmount) > 0.004) NormalizationUtils.formatAbsAmount(item.arrearsAmount) else "0")
                cells.add(if (abs(item.currentDebtAmount) > 0.004) NormalizationUtils.formatAbsAmount(item.currentDebtAmount) else "0")
            }
            if (hasDualSides) {
                cells.add(NormalizationUtils.formatAbsAmount(item.debitBalance))
                cells.add(NormalizationUtils.formatAbsAmount(item.creditBalance))
            }
            cells.add(item.balance.toBigDecimal().stripTrailingZeros().toPlainString())
            if (hasNotes) cells.add(item.notes)
            rows.add(RawTableRow(rowNumber = item.rowNumber.takeIf { it > 0 } ?: (idx + 2), cells = cells))
        }

        val sheet = RawTableSheet(
            sheetName = "جدول PDF",
            headerRowIndex = 0,
            rows = rows,
            columnCount = headers.size,
            detectedCurrency = result.detectedCurrency,
            suggestedMapping = roles,
        )
        return RawTabularWorkbook(
            sourceType = SupportedImportType.PDF,
            sourceLabel = result.detectedSourceLabel,
            fileHashSha256 = fileHash,
            sheets = listOf(sheet),
        )
    }

    fun parseBytes(
        bytes: ByteArray,
        defaultCurrency: String,
        defaultCountryCode: String,
    ): CsvParseResult {
        if (!isPdfSignature(bytes)) {
            throw PdfNotReadableException("الملف ليس بصيغة PDF صالحة")
        }

        val objs = extractPdfObjects(bytes)
        if (objs.isEmpty()) {
            throw PdfNotReadableException("تعذر قراءة بنية ملف PDF")
        }

        if (isEncryptedPdf(bytes, objs)) {
            throw PdfEncryptedException("ملف PDF محمي بكلمة مرور ولا يمكن استيراده")
        }

        val pages = collectOrderedPages(objs)
        if (pages.isEmpty()) {
            throw PdfNotReadableException("لم يتم العثور على صفحات قابلة للقراءة داخل ملف PDF")
        }

        val parsedCustomers = mutableListOf<ParsedCsvCustomer>()
        var detectedCurrency: String? = null
        var totalExtractedTextChunks = 0
        var skippedMeta = 0
        var rowCounter = 1
        var inheritedColumns: List<TableColumnDef>? = null
        var endedByGrandTotal = false
        val fallbackCandidateRows = mutableListOf<Pair<Int, List<TextChunk>>>()

        for (page in pages) {
            val fontDecoders = buildFontDecoders(page.resourcesDictText, objs)
            val chunks = extractPageTextChunks(
                contentStreams = page.contentStreams,
                resourcesDictText = page.resourcesDictText,
                fontDecoders = fontDecoders,
                objs = objs,
            )
            totalExtractedTextChunks += chunks.size
            if (chunks.isEmpty()) continue

            val rawRows = groupChunksIntoRows(chunks)

            // Pass 1: find an explicit table header on this page (if present) so wrapped fragment merging can use it immediately.
            // If this page defines its own table header, postpone entering the table until that header row so top-of-page titles/banners are skipped.
            val firstPageHeader = rawRows.firstNotNullOfOrNull { r ->
                val cols = detectPdfHeaderColumns(splitRowIntoXClusters(r))
                if (cols != null && cols.any { it.role == PdfColRole.NAME }) cols else null
            }
            var insideTable = inheritedColumns != null && !endedByGrandTotal && firstPageHeader == null
            var pageColumns: List<TableColumnDef>? = null
            val mergeReferenceCols = firstPageHeader ?: if (!endedByGrandTotal) inheritedColumns else null
            val rows = if (mergeReferenceCols != null) {
                coalesceWrappedTableRows(rawRows, mergeReferenceCols)
            } else {
                rawRows
            }

            for (rowChunks in rows) {
                val clusters = splitRowIntoXClusters(rowChunks)
                if (clusters.isEmpty()) continue

                // Inspect visually decoded text across clusters for metadata & headers
                val clusterBidiTexts = clusters.map { cluster ->
                    reconstructCellText(cluster, forceNumericOrder = false)
                }
                val combinedVisual = NormalizationUtils.cleanDisplayName(clusterBidiTexts.joinToString(" "))

                // Currency metadata detection (handles both logical & visual RTL forms)
                if (combinedVisual.contains("العملة") || combinedVisual.contains("عملة")) {
                    findCurrencyInClusters(clusterBidiTexts)?.let { detectedCurrency = it }
                    skippedMeta++
                    continue
                }

                // Skip top/bottom report chrome & pagination lines (preserving multi-page inherited table state)
                if (isChromeOrPaginationLine(combinedVisual, clusterBidiTexts)) {
                    skippedMeta++
                    continue
                }

                // Check if this row is a table header
                val headerCols = detectPdfHeaderColumns(clusters)
                if (headerCols != null) {
                    val hasNameCol = headerCols.any { it.role == PdfColRole.NAME }
                    if (hasNameCol) {
                        insideTable = true
                        endedByGrandTotal = false
                        pageColumns = headerCols
                        inheritedColumns = headerCols
                        skippedMeta++
                        continue
                    } else {
                        // Summary / grand totals header lacking Customer Name column
                        insideTable = false
                        endedByGrandTotal = true
                        skippedMeta++
                        continue
                    }
                }

                val activeCols = pageColumns ?: if (insideTable) inheritedColumns else null
                if (insideTable && activeCols != null) {
                    val customer = parseStructuredTableRow(
                        rowNumber = rowCounter++,
                        rowChunks = rowChunks,
                        columns = activeCols,
                        defaultCurrency = detectedCurrency ?: defaultCurrency,
                        defaultCountryCode = defaultCountryCode,
                    )
                    if (customer != null) {
                        parsedCustomers.add(customer)
                    } else {
                        skippedMeta++
                    }
                } else {
                    // Save in case this PDF has no header row at all (headerless fallback)
                    fallbackCandidateRows.add(rowCounter++ to rowChunks)
                }
            }
        }

        if (totalExtractedTextChunks == 0) {
            throw PdfNotReadableException("ملف PDF ممسوح ضوئياً (صور فقط) ولا يحتوي على نصوص قابلة للقراءة")
        }

        // Headerless fallback only if zero structured header tables matched in the entire document
        if (parsedCustomers.isEmpty() && fallbackCandidateRows.isNotEmpty()) {
            parsedCustomers.addAll(
                parseHeaderlessPdfCollection(
                    rows = fallbackCandidateRows,
                    defaultCurrency = detectedCurrency ?: defaultCurrency,
                    defaultCountryCode = defaultCountryCode,
                ),
            )
        }

        if (parsedCustomers.isEmpty()) {
            throw PdfNotReadableException("تمت قراءة النص لكن لم يتم العثور على جدول عملاء صالح داخل ملف PDF")
        }

        val deduped = CsvParser.markInternalDuplicates(parsedCustomers)
        return CsvParseResult(
            items = deduped,
            detectedCurrency = detectedCurrency,
            detectedSourceLabel = "ملف PDF قابل للقراءة",
            skippedMetadataRows = skippedMeta,
            invalidRows = 0,
        )
    }

    private fun isChromeOrPaginationLine(
        combinedVisual: String,
        clusters: List<String> = emptyList(),
    ): Boolean {
        val norm = NormalizationUtils.normalizeName(combinedVisual).replace("ة", "ه")
        if (norm.contains("ارصده العملاء") ||
            norm.contains("من تاريخ") ||
            norm.contains("الي تاريخ") ||
            norm.startsWith("الحساب") ||
            norm.endsWith("الحساب :") ||
            norm.contains("الرصيد الاجمالي") ||
            norm.contains("اجمالي المبالغ") ||
            norm.startsWith("عليكم :") ||
            norm.startsWith("عليكم:") ||
            norm.startsWith("لكم :") ||
            norm.startsWith("لكم:") ||
            norm.contains("القائم بالطباعه")
        ) {
            return true
        }
        val lower = combinedVisual.lowercase().trim()
        if (Regex("^صفح[ةه]\\s*\\d+.*$").matches(lower) ||
            Regex("^page\\s*\\d+(?:\\s*(?:of|/)\\s*\\d+)?$").matches(lower) ||
            Regex("^\\d+\\s*/\\s*\\d+$").matches(lower)
        ) {
            return true
        }
        val trimmedClusters = clusters.map { it.trim() }.filter { it.isNotEmpty() }
        val hasPageSlashCluster = trimmedClusters.any { Regex("^\\d{1,4}\\s*/\\s*\\d{0,4}$").matches(it) }
        val hasDateOrFooterLabel = norm.contains("تطبيق") ||
            trimmedClusters.any { Regex("^\\d{1,4}[-/]\\d{1,2}[-/]\\d{1,4}$").matches(it) }
        if (hasPageSlashCluster && hasDateOrFooterLabel) {
            return true
        }
        return false
    }

    /**
     * Merges wrapped sub-line fragments (e.g., long phone numbers wrapped onto 2 lines above/below
     * the main row baseline without a Name or Balance) into their nearest adjacent data row.
     */
    private fun coalesceWrappedTableRows(
        rows: List<List<TextChunk>>,
        columns: List<TableColumnDef>,
    ): List<List<TextChunk>> {
        if (rows.size < 2 || columns.isEmpty()) return rows
        val nameColIndices = columns.filter { it.role == PdfColRole.NAME }.map { it.index }.toSet()
        val amountColIndices = columns.filter {
            it.role == PdfColRole.BALANCE || it.role == PdfColRole.ARREARS ||
                it.role == PdfColRole.DEBT || it.role == PdfColRole.DEBIT_AMOUNT || it.role == PdfColRole.CREDIT_AMOUNT
        }.map { it.index }.toSet()

        fun avgY(row: List<TextChunk>): Float = row.sumOf { it.y.toDouble() }.toFloat() / row.size

        fun hasNameAndIsData(row: List<TextChunk>): Boolean {
            val binned = assignChunksToColumns(row, columns)
            val nameTxt = nameColIndices.joinToString("") { idx ->
                binned[idx]?.let { reconstructCellText(it, forceNumericOrder = false) }.orEmpty()
            }.trim()
            return nameTxt.any { it.isLetter() }
        }

        fun hasNumericAmount(row: List<TextChunk>): Boolean {
            val binned = assignChunksToColumns(row, columns)
            return amountColIndices.any { idx ->
                val txt = binned[idx]?.let { reconstructCellText(it, forceNumericOrder = true) }.orEmpty()
                NormalizationUtils.parseLocalizedNumber(txt) != null
            }
        }

        val isHeaderRow = BooleanArray(rows.size) { idx ->
            detectPdfHeaderColumns(splitRowIntoXClusters(rows[idx])) != null
        }

        val merged = rows.map { it.toMutableList() }.toMutableList()
        val consumed = BooleanArray(rows.size)

        for (i in rows.indices) {
            if (consumed[i] || isHeaderRow[i]) continue
            val row = rows[i]
            val isData = hasNameAndIsData(row)
            if (isData || hasNumericAmount(row)) continue

            // Orphan fragment lacking both a customer name and balance amount
            val y = avgY(row)
            val prevIdx = (i - 1 downTo 0).firstOrNull { !consumed[it] && !isHeaderRow[it] && hasNameAndIsData(rows[it]) }
            val nextIdx = (i + 1 until rows.size).firstOrNull { !consumed[it] && !isHeaderRow[it] && hasNameAndIsData(rows[it]) }
            val dPrev = prevIdx?.let { abs(avgY(rows[it]) - y) } ?: Float.MAX_VALUE
            val dNext = nextIdx?.let { abs(y - avgY(rows[it])) } ?: Float.MAX_VALUE

            val targetIdx = when {
                dPrev <= 8.5f && dPrev <= dNext -> prevIdx
                dNext <= 8.5f && dNext < dPrev -> nextIdx
                else -> null
            }
            if (targetIdx != null) {
                merged[targetIdx].addAll(row)
                consumed[i] = true
            }
        }

        return merged.filterIndexed { idx, _ -> !consumed[idx] }
    }

    private fun assignChunksToColumns(
        rowChunks: List<TextChunk>,
        columns: List<TableColumnDef>,
    ): Map<Int, List<TextChunk>> {
        val binned = columns.indices.associateWith { mutableListOf<TextChunk>() }
        if (columns.isEmpty() || rowChunks.isEmpty()) return binned

        // Group chunks horizontally by sub-word tight gaps so wide RTL names stay together
        val subClusters = mutableListOf<MutableList<TextChunk>>()
        val sortedByX = rowChunks.sortedBy { it.x }
        var cur = mutableListOf(sortedByX.first())
        for (i in 1 until sortedByX.size) {
            val prev = sortedByX[i - 1]
            val item = sortedByX[i]
            val estWidth = maxOf(prev.fontSize * 0.45f, prev.text.length * prev.fontSize * 0.42f)
            val gap = item.x - (prev.x + estWidth)
            // Tight cluster within a column cell (<= 1.15f fontSize allows words/glyphs in same cell while splitting columns)
            if (gap > maxOf(10f, item.fontSize * 1.15f)) {
                subClusters.add(cur)
                cur = mutableListOf(item)
            } else {
                cur.add(item)
            }
        }
        subClusters.add(cur)

        fun distanceToColumn(xLo: Float, xHi: Float, xMid: Float, col: TableColumnDef): Float {
            // 0 distance if cluster overlaps the column's header X interval, else distance to nearest interval edge / centerX
            val intervalDist = when {
                xHi < col.minX -> col.minX - xHi
                xLo > col.maxX -> xLo - col.maxX
                else -> 0f
            }
            return intervalDist * 10f + abs(xMid - col.centerX)
        }

        for (cluster in subClusters) {
            val cMinX = cluster.minOf { it.x }
            val cMaxX = cluster.maxOf { it.x }
            val cMid = (cMinX + cMaxX) * 0.5f
            val bestCol = columns.indices.minByOrNull { idx ->
                distanceToColumn(cMinX, cMaxX, cMid, columns[idx])
            } ?: continue
            binned[bestCol]?.addAll(cluster)
        }
        return binned
    }

    private fun parseStructuredTableRow(
        rowNumber: Int,
        rowChunks: List<TextChunk>,
        columns: List<TableColumnDef>,
        defaultCurrency: String,
        defaultCountryCode: String,
    ): ParsedCsvCustomer? {
        val binned = assignChunksToColumns(rowChunks, columns)

        var name = ""
        val mobileCandidates = mutableListOf<String>()
        val phoneCandidates = mutableListOf<String>()
        var arrears = 0.0
        var debt = 0.0
        var debitAmt: Double? = null
        var creditAmt: Double? = null
        var explicitBalance: Double? = null
        var balanceDirectionType = ""
        var rowCurrency = defaultCurrency
        var notes = ""
        val unmappedChunks = mutableListOf<List<TextChunk>>()

        for (col in columns) {
            val colChunks = binned[col.index].orEmpty()
            if (colChunks.isEmpty()) continue

            when (col.role) {
                PdfColRole.NAME -> {
                    name = NormalizationUtils.cleanDisplayName(
                        reconstructCellText(colChunks, forceNumericOrder = false),
                    )
                }
                PdfColRole.MOBILE_PHONE -> {
                    val txt = reconstructPhoneCellChunks(colChunks)
                    if (txt.isNotBlank()) mobileCandidates.add(txt)
                }
                PdfColRole.PHONE -> {
                    val txt = reconstructPhoneCellChunks(colChunks)
                    if (txt.isNotBlank()) phoneCandidates.add(txt)
                }
                PdfColRole.ID_OR_CODE -> {
                    unmappedChunks.add(colChunks)
                }
                PdfColRole.ARREARS -> {
                    val txt = reconstructCellText(colChunks, forceNumericOrder = true)
                    if (!txt.contains('/')) {
                        arrears = NormalizationUtils.parseLocalizedNumber(txt) ?: 0.0
                    }
                }
                PdfColRole.DEBT -> {
                    val txt = reconstructCellText(colChunks, forceNumericOrder = true)
                    if (!txt.contains('/')) {
                        debt = NormalizationUtils.parseLocalizedNumber(txt) ?: 0.0
                    }
                }
                PdfColRole.DEBIT_AMOUNT -> {
                    val txt = reconstructCellText(colChunks, forceNumericOrder = true)
                    val parsed = if (txt.contains('/')) null else NormalizationUtils.parseLocalizedNumber(txt)
                    if (parsed != null) debitAmt = parsed
                    else if (txt.isNotBlank()) balanceDirectionType = txt
                }
                PdfColRole.CREDIT_AMOUNT -> {
                    val txt = reconstructCellText(colChunks, forceNumericOrder = true)
                    val parsed = if (txt.contains('/')) null else NormalizationUtils.parseLocalizedNumber(txt)
                    if (parsed != null) creditAmt = parsed
                    else if (txt.isNotBlank()) balanceDirectionType = txt
                }
                PdfColRole.BALANCE -> {
                    val txt = reconstructCellText(colChunks, forceNumericOrder = true)
                    if (!txt.contains('/')) {
                        explicitBalance = NormalizationUtils.parseLocalizedNumber(txt)
                    }
                }
                PdfColRole.TYPE -> {
                    balanceDirectionType = reconstructCellText(colChunks, forceNumericOrder = false)
                }
                PdfColRole.CURRENCY -> {
                    val curr = NormalizationUtils.cleanDisplayName(
                        reconstructCellText(colChunks, forceNumericOrder = false),
                    )
                    if (curr.isNotEmpty()) rowCurrency = curr
                }
                PdfColRole.NOTES -> {
                    notes = NormalizationUtils.cleanDisplayName(
                        reconstructCellText(colChunks, forceNumericOrder = false),
                    )
                }
                PdfColRole.UNKNOWN -> {
                    unmappedChunks.add(colChunks)
                }
            }
        }

        if (name.isEmpty() || name.all { it.isDigit() || it.isWhitespace() || it == '-' || it == '.' || it == ',' }) {
            return null
        }

        // Guard against footer or header text leaking in
        val normHeaderCheck = NormalizationUtils.normalizeName(name).replace("ة", "ه")
        if (normHeaderCheck == "العميل" || normHeaderCheck == "الاسم" || normHeaderCheck == "اسم العميل" ||
            normHeaderCheck == "الرصيد الحالي" || normHeaderCheck == "الرصيد" ||
            normHeaderCheck == "الاجمالي" || normHeaderCheck == "المجموع" ||
            normHeaderCheck == "الاجمالي العام" || normHeaderCheck == "الاجمالي الكلي" ||
            normHeaderCheck == "الرصيد الاجمالي" || normHeaderCheck.startsWith("الرصيد الاجمالي") ||
            normHeaderCheck.startsWith("اجمالي المبالغ") ||
            normHeaderCheck == "total" || normHeaderCheck == "grand total" ||
            normHeaderCheck.startsWith("اجمالي ال") ||
            normHeaderCheck.startsWith("عليكم :") || normHeaderCheck.startsWith("عليكم:") ||
            normHeaderCheck.startsWith("لكم :") || normHeaderCheck.startsWith("لكم:") ||
            name.startsWith("القائم بالطباعة")
        ) {
            return null
        }

        var normalizedPhone = ""
        for (cand in mobileCandidates + phoneCandidates) {
            val norm = NormalizationUtils.normalizePhone(cand, defaultCountryCode)
            if (norm.isNotEmpty()) {
                normalizedPhone = norm
                break
            }
        }
        if (normalizedPhone.isEmpty()) {
            for (extra in unmappedChunks) {
                val cand = reconstructPhoneCellChunks(extra)
                if (NormalizationUtils.looksLikePhoneNumber(cand)) {
                    val norm = NormalizationUtils.normalizePhone(cand, defaultCountryCode)
                    if (norm.isNotEmpty()) {
                        normalizedPhone = norm
                        break
                    }
                }
            }
        }

        val netFromSides = if (debitAmt != null || creditAmt != null) {
            abs(debitAmt ?: 0.0) - abs(creditAmt ?: 0.0)
        } else null

        var balance = when {
            explicitBalance != null && netFromSides != null && balanceDirectionType.isBlank() &&
                explicitBalance > 0.004 && netFromSides < -0.004 &&
                abs(explicitBalance - abs(netFromSides)) < 0.01 -> netFromSides
            explicitBalance != null -> explicitBalance
            netFromSides != null -> netFromSides
            else -> arrears + debt
        }
        if (balanceDirectionType.contains("له") || balanceDirectionType.contains("دائن") ||
            balanceDirectionType.equals("credit", ignoreCase = true)
        ) {
            balance = -abs(balance)
        } else if (balanceDirectionType.contains("عليه") || balanceDirectionType.contains("مدين") ||
            balanceDirectionType.equals("debit", ignoreCase = true)
        ) {
            balance = abs(balance)
        }

        val debitSide = if (debitAmt != null || creditAmt != null) abs(debitAmt ?: 0.0) else if (balance > 0.004) balance else 0.0
        val creditSide = if (debitAmt != null || creditAmt != null) abs(creditAmt ?: 0.0) else if (balance < -0.004) abs(balance) else 0.0
        val displayPhone = if (normalizedPhone.isNotEmpty()) "+$normalizedPhone" else ""

        return ParsedCsvCustomer(
            rowNumber = rowNumber,
            name = name,
            normalizedName = NormalizationUtils.normalizeName(name),
            phone = displayPhone,
            normalizedPhone = normalizedPhone,
            arrearsAmount = arrears,
            currentDebtAmount = debt,
            balance = balance,
            currency = rowCurrency,
            notes = notes,
            debitBalance = debitSide,
            creditBalance = creditSide,
        )
    }

    private fun reconstructPhoneCellChunks(chunks: List<TextChunk>): String {
        if (chunks.isEmpty()) return ""
        val lines = groupChunksIntoRows(chunks)
        if (lines.size == 1) {
            return reconstructCellText(chunks, forceNumericOrder = true)
        }
        // Concatenate wrapped multi-line phone chunks top-to-bottom cleanly (e.g. "96650682776" + "5")
        val sb = StringBuilder()
        for (line in lines) {
            val txt = reconstructCellText(line, forceNumericOrder = true)
            if (txt.isEmpty()) continue
            if (sb.isNotEmpty()) {
                val prevEnd = sb.last()
                val curStart = txt.first()
                if (!(prevEnd.isDigit() && curStart.isDigit())) {
                    sb.append(' ')
                }
            }
            sb.append(txt)
        }
        return sb.toString()
    }

    /**
     * Infers aligned X-columns statistically across all rows of a headerless PDF table,
     * falling back to per-row heuristics only when rows are ragged.
     */
    private fun parseHeaderlessPdfCollection(
        rows: List<Pair<Int, List<TextChunk>>>,
        defaultCurrency: String,
        defaultCountryCode: String,
    ): List<ParsedCsvCustomer> {
        val sampleRows = rows.take(25)
        // Collect global cluster centers across sample rows and bucket nearby X positions (tolerance 22pt)
        val rawCenters = sampleRows.flatMap { (_, chunks) ->
            splitRowIntoXClusters(chunks).map { cl -> (cl.minOf { it.x } + cl.maxOf { it.x }) * 0.5f }
        }.sorted()

        val colCenters = mutableListOf<MutableList<Float>>()
        for (cx in rawCenters) {
            val last = colCenters.lastOrNull()
            if (last != null && abs(last.average().toFloat() - cx) <= 22f) {
                last.add(cx)
            } else {
                colCenters.add(mutableListOf(cx))
            }
        }

        if (colCenters.size >= 2) {
            val colBuckets = colCenters.mapIndexed { idx, pts ->
                val center = pts.average().toFloat()
                TableColumnDef(idx, PdfColRole.UNKNOWN, center, center - 12f, center + 12f)
            }

            // Score each bucket across sample rows
            val cellTextsPerCol = colBuckets.indices.associateWith { mutableListOf<String>() }
            val bidiTextsPerCol = colBuckets.indices.associateWith { mutableListOf<String>() }
            for ((_, chunks) in sampleRows) {
                val binned = assignChunksToColumns(chunks, colBuckets)
                for (cIdx in colBuckets.indices) {
                    val cChunks = binned[cIdx].orEmpty()
                    if (cChunks.isEmpty()) continue
                    cellTextsPerCol[cIdx]?.add(reconstructCellText(cChunks, forceNumericOrder = true))
                    bidiTextsPerCol[cIdx]?.add(reconstructCellText(cChunks, forceNumericOrder = false))
                }
            }

            val roles = Array(colBuckets.size) { PdfColRole.UNKNOWN }
            var bestNameCol = -1
            var bestNameLetters = 0
            val numericCols = mutableListOf<Int>()

            for (cIdx in colBuckets.indices) {
                val ltrVals = cellTextsPerCol[cIdx].orEmpty()
                val bidiVals = bidiTextsPerCol[cIdx].orEmpty()
                if (ltrVals.isEmpty()) continue
                val phoneHits = ltrVals.count { NormalizationUtils.looksLikePhoneNumber(it) }
                val letterHits = bidiVals.count { s ->
                    val clean = NormalizationUtils.cleanDisplayName(s)
                    clean.any { it.isLetter() } && NormalizationUtils.parseLocalizedNumber(clean) == null
                }
                val numHits = ltrVals.count { s ->
                    NormalizationUtils.parseLocalizedNumber(s) != null && s.none { it.isLetter() }
                }

                when {
                    phoneHits * 2 >= ltrVals.size && phoneHits >= 1 -> roles[cIdx] = PdfColRole.MOBILE_PHONE
                    letterHits > bestNameLetters && letterHits * 2 >= bidiVals.size -> {
                        bestNameLetters = letterHits
                        bestNameCol = cIdx
                    }
                    numHits * 2 >= ltrVals.size && numHits >= 1 -> numericCols.add(cIdx)
                }
            }

            if (bestNameCol >= 0) {
                roles[bestNameCol] = PdfColRole.NAME
                // Filter out sequential serial columns (1, 2, 3...)
                val amountCols = numericCols.filter { cIdx ->
                    val rawTexts = cellTextsPerCol[cIdx].orEmpty()
                    val nums = rawTexts.mapNotNull { NormalizationUtils.parseLocalizedNumber(it) }
                    val intSeq = rawTexts.mapNotNull { t ->
                        t.trim().takeIf { it.isNotEmpty() && it.all(Char::isDigit) }?.toIntOrNull()
                    }
                    val isSerial = (nums.size >= 3 &&
                        nums.zipWithNext().all { (a, b) -> abs((b - a) - 1.0) < 0.001 } &&
                        nums.all { it in 1.0..1000.0 }) ||
                        (intSeq.size >= 3 &&
                            intSeq.zipWithNext().all { (a, b) -> b - a == 1 } &&
                            intSeq.all { it in 1..1000 })
                    if (isSerial) {
                        roles[cIdx] = PdfColRole.ID_OR_CODE
                        false
                    } else {
                        true
                    }
                }
                when (amountCols.size) {
                    1 -> roles[amountCols[0]] = PdfColRole.BALANCE
                    2 -> roles[amountCols.last()] = PdfColRole.BALANCE
                    in 3..Int.MAX_VALUE -> {
                        roles[amountCols[0]] = PdfColRole.ARREARS
                        roles[amountCols[1]] = PdfColRole.DEBT
                        roles[amountCols.last()] = PdfColRole.BALANCE
                    }
                }

                if (roles.any { it == PdfColRole.BALANCE || it == PdfColRole.MOBILE_PHONE }) {
                    val inferredCols = colBuckets.mapIndexed { idx, col -> col.copy(role = roles[idx]) }
                    val coalesced = coalesceWrappedTableRows(rows.map { it.second }, inferredCols)
                    val structuredResults = coalesced.mapIndexedNotNull { idx, rChunks ->
                        parseStructuredTableRow(
                            rowNumber = idx + 1,
                            rowChunks = rChunks,
                            columns = inferredCols,
                            defaultCurrency = defaultCurrency,
                            defaultCountryCode = defaultCountryCode,
                        )
                    }
                    if (structuredResults.isNotEmpty()) return structuredResults
                }
            }
        }

        return rows.mapNotNull { (num, chunks) ->
            parseHeaderlessPdfRow(num, chunks, defaultCurrency, defaultCountryCode)
        }
    }

    private fun parseHeaderlessPdfRow(
        rowNumber: Int,
        rowChunks: List<TextChunk>,
        defaultCurrency: String,
        defaultCountryCode: String,
    ): ParsedCsvCustomer? {
        val clusters = splitRowIntoXClusters(rowChunks)
        if (clusters.size < 2) return null

        var bestName = ""
        var bestPhone = ""
        val numericAmounts = mutableListOf<Double>()

        for (cluster in clusters) {
            val ltrText = reconstructCellText(cluster, forceNumericOrder = true)
            val bidiText = reconstructCellText(cluster, forceNumericOrder = false)
            if (bestPhone.isEmpty() && NormalizationUtils.looksLikePhoneNumber(ltrText)) {
                bestPhone = ltrText
                continue
            }
            val parsedNum = NormalizationUtils.parseLocalizedNumber(ltrText)
            if (parsedNum != null && ltrText.none { it in '\u0600'..'\u06FF' || it in 'A'..'Z' || it in 'a'..'z' }) {
                numericAmounts.add(parsedNum)
                continue
            }
            val cleaned = NormalizationUtils.cleanDisplayName(bidiText)
            if (cleaned.length > bestName.length && cleaned.any { it.isLetter() }) {
                bestName = cleaned
            }
        }

        if (bestName.isBlank()) return null
        if (bestPhone.isBlank() && numericAmounts.isEmpty()) return null
        val normCheck = NormalizationUtils.normalizeName(bestName)
        if (normCheck.contains("تاريخ") || normCheck.contains("صفحه") || normCheck.contains("العمله") ||
            normCheck.contains("القائم بالطباعه") || normCheck.contains("ارصده العملاء")
        ) {
            return null
        }

        val normalizedPhone = NormalizationUtils.normalizePhone(bestPhone, defaultCountryCode)
        val displayPhone = if (normalizedPhone.isNotEmpty()) "+$normalizedPhone" else ""
        val balance = numericAmounts.lastOrNull() ?: 0.0

        return ParsedCsvCustomer(
            rowNumber = rowNumber,
            name = bestName,
            normalizedName = normCheck,
            phone = displayPhone,
            normalizedPhone = normalizedPhone,
            arrearsAmount = if (numericAmounts.size >= 3) numericAmounts[0] else 0.0,
            currentDebtAmount = if (numericAmounts.size >= 3) numericAmounts[1] else 0.0,
            balance = balance,
            currency = defaultCurrency,
        )
    }

    private fun detectPdfHeaderColumns(clusters: List<List<TextChunk>>): List<TableColumnDef>? {
        if (clusters.size < 2) return null
        val cols = mutableListOf<TableColumnDef>()
        var score = 0

        clusters.forEachIndexed { idx, cluster ->
            val rawHeader = reconstructCellText(cluster, forceNumericOrder = false)
            val h = NormalizationUtils.normalizeName(rawHeader).replace("ة", "ه").replace(":", "").trim()
            val role = when {
                h == "م" || h == "#" || h == "ت" || h == "no" || h == "no." || h == "sr" ||
                    h == "الرقم" || h == "رقم" || h == "رقم العميل" || h == "كود" || h == "الرمز" ||
                    (h.contains("حساب") && !h.contains("اسم") && !h.contains("نوع") &&
                        !h.contains("حاله") && !h.contains("رصيد") && !h.contains("مبلغ")) ||
                    h.contains("تسلسل") || h.contains("مسلسل") || h.contains("فاتور") -> {
                    PdfColRole.ID_OR_CODE
                }
                h.contains("جوال") || h.contains("موبايل") || h.contains("مبايل") ||
                    h.contains("واتس") || h.contains("mobile") || h == "mob" ||
                    h.contains("whatsapp") || h == "wa" || h.contains("cell") -> {
                    score++
                    PdfColRole.MOBILE_PHONE
                }
                h.contains("هاتف") || h.contains("تلفون") || h.contains("تليفون") ||
                    h.contains("نقال") || h.contains("خلوي") || h.contains("تواصل") ||
                    h == "الاتصال" || h.contains("اتصال") ||
                    h.contains("phone") || h.contains("tel") || h.contains("contact") -> {
                    score++
                    PdfColRole.PHONE
                }
                !h.startsWith("رقم") && (
                    h.contains("عميل") || h.contains("اسم") || h.contains("زبون") ||
                        h == "المورد" || h == "الشركه" || h == "الجهه" ||
                        h == "name" || h.contains("customer") || h.contains("client") || h.contains("party")
                    ) -> {
                    score++
                    PdfColRole.NAME
                }
                h.contains("متاخر") || h.contains("متآخر") || h.contains("arrears") || h.contains("overdue") -> {
                    score++
                    PdfColRole.ARREARS
                }
                h.contains("ذمه") || h.contains("مديوني") || h.contains("debt") -> {
                    score++
                    PdfColRole.DEBT
                }
                !h.contains("نوع") && !h.contains("حاله") && (
                    h == "مدين" || h == "المدين" || h == "عليه" || h == "debit" || h == "dr" || h.contains("رصيد مدين")
                    ) -> {
                    score++
                    PdfColRole.DEBIT_AMOUNT
                }
                !h.contains("نوع") && !h.contains("حاله") && (
                    h == "دائن" || h == "الدائن" || h == "له" || h == "credit" || h == "cr" || h.contains("رصيد دائن")
                    ) -> {
                    score++
                    PdfColRole.CREDIT_AMOUNT
                }
                h.contains("رصيد") || h.contains("مبلغ") || h.contains("اجمالي") ||
                    h.contains("مستحق") || h.contains("متبقي") || h.contains("باقي") ||
                    h.contains("صافي") || h.contains("balance") || h.contains("amount") ||
                    h.contains("total") || h.contains("due") -> {
                    score++
                    PdfColRole.BALANCE
                }
                h.contains("نوع") || h.contains("حاله") || h == "type" || h == "status" -> {
                    score++
                    PdfColRole.TYPE
                }
                h.contains("عمله") || h.contains("currency") -> {
                    score++
                    PdfColRole.CURRENCY
                }
                h.contains("ملاحظ") || h.contains("بيان") || h.contains("عنوان") || h.contains("وصف") ||
                    h.contains("note") || h.contains("address") -> {
                    score++
                    PdfColRole.NOTES
                }
                else -> PdfColRole.UNKNOWN
            }
            val minX = cluster.minOf { it.x }
            val maxX = cluster.maxOf { it.x + maxOf(it.fontSize * 0.45f, it.text.length * it.fontSize * 0.42f) }
            val centerX = (minX + maxX) * 0.5f
            cols.add(TableColumnDef(idx, role, centerX, minX, maxX))
        }

        if (score < 2) return null
        val hasTargetValue = cols.any {
            it.role == PdfColRole.BALANCE || it.role == PdfColRole.MOBILE_PHONE ||
                it.role == PdfColRole.PHONE || it.role == PdfColRole.ARREARS ||
                it.role == PdfColRole.DEBT || it.role == PdfColRole.DEBIT_AMOUNT ||
                it.role == PdfColRole.CREDIT_AMOUNT
        }
        return if (hasTargetValue) cols else null
    }

    private fun findCurrencyInClusters(texts: List<String>): String? {
        for (txt in texts) {
            val cleaned = NormalizationUtils.cleanDisplayName(txt)
            if (cleaned.isEmpty() || cleaned == "العملة" || cleaned == "العملة:" || cleaned.startsWith("العملة")) {
                val remainder = cleaned.removePrefix("العملة").removePrefix(":").trim()
                if (remainder.length >= 2) return remainder
                continue
            }
            return cleaned
        }
        return null
    }

    private fun groupChunksIntoRows(chunks: List<TextChunk>): List<List<TextChunk>> {
        val sortedByY = chunks.sortedByDescending { it.y }
        val rows = mutableListOf<Pair<Float, MutableList<TextChunk>>>()
        for (ch in sortedByY) {
            val match = rows.lastOrNull { abs(it.first - ch.y) <= 3.2f }
            if (match != null) {
                match.second.add(ch)
            } else {
                rows.add(ch.y to mutableListOf(ch))
            }
        }
        return rows.map { it.second }
    }

    private fun splitRowIntoXClusters(rowChunks: List<TextChunk>): List<List<TextChunk>> {
        if (rowChunks.isEmpty()) return emptyList()
        val sorted = rowChunks.sortedBy { it.x }
        val clusters = mutableListOf<MutableList<TextChunk>>()
        var current = mutableListOf(sorted.first())

        for (i in 1 until sorted.size) {
            val prev = sorted[i - 1]
            val cur = sorted[i]
            val estimatedPrevWidth = maxOf(prev.fontSize * 0.45f, prev.text.length * prev.fontSize * 0.42f)
            val gap = cur.x - (prev.x + estimatedPrevWidth)
            val splitThreshold = maxOf(14f, cur.fontSize * 1.15f)
            if (gap > splitThreshold) {
                clusters.add(current)
                current = mutableListOf(cur)
            } else {
                current.add(cur)
            }
        }
        clusters.add(current)
        return clusters.map { cluster -> cluster.sortedBy { it.streamIndex } }
    }

    /**
     * Reconstructs text from positioned PDF chunks inside one table cell.
     * Supports both logical-order PDFs (Word/Chrome/PdfDocument) and visual-RTL per-glyph PDFs
     * (Microsoft Print To PDF / accounting reports).
     */
    private fun reconstructCellText(chunks: List<TextChunk>, forceNumericOrder: Boolean): String {
        if (chunks.isEmpty()) return ""
        if (forceNumericOrder) {
            val asc = chunks.sortedBy { it.x }
            val joined = joinWithSpacing(asc, descending = false)
                .replace("\u200E", "")
                .replace("\u200F", "")
                .trim()
            return if (joined.endsWith("-") && !joined.startsWith("-")) {
                "-" + joined.dropLast(1).trim()
            } else {
                joined
            }
        }

        // Check whether Arabic fragments inside this cell were positioned visually right-to-left (x descending)
        val nonSpaceSingleOrShort = chunks.filter { it.text.any { ch -> isArabicOrPresentation(ch) } }
        val isVisualRtl = detectVisualRtlOrder(nonSpaceSingleOrShort)
        val logicalChunks = chunks.map { ch ->
            val fixed = reverseVisualPresentationString(ch.text)
            if (fixed === ch.text) ch else ch.copy(text = fixed)
        }

        if (!isVisualRtl) {
            val asc = logicalChunks.sortedBy { it.x }
            val raw = joinWithSpacing(asc, descending = false).replace("\uFDFC", "ريال")
            return Normalizer.normalize(raw, Normalizer.Form.NFKC)
                .replace("\u0640", "")
                .replace(Regex("\\s+"), " ")
                .trim()
        }

        // Visual-RTL reconstruction: sort rightmost X first, mirror isolated brackets,
        // and preserve LTR ordering if multiple single-char ASCII digits/letters form a sequence.
        val desc = logicalChunks.sortedByDescending { it.x }
        val reordered = reorderEmbeddedSingleCharLtrRuns(desc)
        val raw = joinWithSpacing(reordered, descending = true, mirrorBrackets = true)
            .replace("\uFDFC", "ريال")
        return Normalizer.normalize(raw, Normalizer.Form.NFKC)
            .replace("\u0640", "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun detectVisualRtlOrder(arabicChunks: List<TextChunk>): Boolean {
        if (arabicChunks.size < 2) return false
        val orderedByStream = arabicChunks.sortedBy { it.streamIndex }
        val avgLen = orderedByStream.map { it.text.length }.average()
        if (avgLen > 2.5) return false

        // Presentation-form glyph codes (FE70..FEFF) in per-glyph streams indicate visual RTL shaping
        if (orderedByStream.any { chunk -> chunk.text.any { it in '\uFE70'..'\uFEFF' } }) {
            return true
        }

        // In visual-RTL per-glyph PDFs (e.g. Microsoft Print To PDF), stream emits initial characters at higher X
        // and subsequent characters at lower X, with short chunks (typically 1-2 glyphs).
        var descendingSteps = 0
        var totalSteps = 0
        for (i in 1 until orderedByStream.size) {
            val dx = orderedByStream[i].x - orderedByStream[i - 1].x
            if (abs(dx) > 0.5f) {
                totalSteps++
                if (dx < 0f) descendingSteps++
            }
        }
        return totalSteps > 0 && descendingSteps * 2 >= totalSteps
    }

    private fun reorderEmbeddedSingleCharLtrRuns(descChunks: List<TextChunk>): List<TextChunk> {
        val result = ArrayList<TextChunk>(descChunks.size)
        var i = 0
        while (i < descChunks.size) {
            val ch = descChunks[i]
            val isSingleAscii = ch.text.length == 1 && (ch.text[0].isDigit() || ch.text[0] in 'A'..'Z' || ch.text[0] in 'a'..'z')
            if (!isSingleAscii) {
                result.add(ch)
                i++
                continue
            }
            var j = i + 1
            while (j < descChunks.size) {
                val nxt = descChunks[j]
                val ok = nxt.text.length == 1 && (
                    nxt.text[0].isDigit() || nxt.text[0] in 'A'..'Z' || nxt.text[0] in 'a'..'z' ||
                        nxt.text[0] in charArrayOf('-', '+', '.', '/')
                    )
                if (!ok) break
                j++
            }
            val run = descChunks.subList(i, j)
            val digitOrLetterCount = run.count { it.text[0].isLetterOrDigit() }
            if (digitOrLetterCount >= 2) {
                result.addAll(run.sortedBy { it.x })
            } else {
                result.addAll(run)
            }
            i = j
        }
        return result
    }

    private fun joinWithSpacing(
        ordered: List<TextChunk>,
        descending: Boolean,
        mirrorBrackets: Boolean = false,
    ): String {
        val sb = StringBuilder()
        var prev: TextChunk? = null
        for (cur in ordered) {
            val pieceRaw = cur.text
            if (pieceRaw.isEmpty()) continue
            val piece = if (mirrorBrackets && pieceRaw.length == 1) {
                when (pieceRaw[0]) {
                    '(' -> ")"
                    ')' -> "("
                    '[' -> "]"
                    ']' -> "["
                    '{' -> "}"
                    '}' -> "{"
                    else -> pieceRaw
                }
            } else {
                pieceRaw
            }

            if (prev != null && !sb.endsWith(" ") && !piece.startsWith(" ")) {
                val needsScriptBoundarySpace = (
                    (isAsciiWordChar(prev.text.last()) && isArabicOrPresentation(piece.first())) ||
                        (isArabicOrPresentation(prev.text.last()) && isAsciiWordChar(piece.first()))
                    )
                val xGap = if (descending) {
                    prev.x - (cur.x + maxOf(cur.fontSize * 0.42f, cur.text.length * cur.fontSize * 0.42f))
                } else {
                    cur.x - (prev.x + maxOf(prev.fontSize * 0.35f, prev.text.length * prev.fontSize * 0.40f))
                }
                val gapThreshold = if (descending) cur.fontSize * 0.55f else cur.fontSize * 0.25f
                if (xGap > gapThreshold || (needsScriptBoundarySpace && abs(xGap) > cur.fontSize * 0.20f)) {
                    sb.append(' ')
                }
            }
            sb.append(piece)
            prev = cur
        }
        return sb.toString()
    }

    private fun isArabicOrPresentation(c: Char): Boolean {
        return c in '\u0600'..'\u06FF' || c in '\u0750'..'\u077F' ||
            c in '\uFB50'..'\uFDFF' || c in '\uFE70'..'\uFEFF'
    }

    /**
     * Converts visual-RTL Arabic presentation-form strings emitted inside a single LTR literal
     * (e.g. iText / iTextSharp reports) to logical reading order while keeping embedded LTR runs intact.
     */
    private fun reverseVisualPresentationString(raw: String): String {
        if (raw.length <= 1 || raw.none { it in '\uFE70'..'\uFEFF' }) return raw
        val segments = ArrayList<String>(raw.length)
        var i = 0
        val n = raw.length
        while (i < n) {
            val ch = raw[i]
            if (isAsciiWordChar(ch)) {
                var j = i + 1
                while (j < n) {
                    val c = raw[j]
                    val isJoiner = (c == '.' || c == ',' || c == ':' || c == '/' || c == '-' || c == '+') &&
                        j + 1 < n && isAsciiWordChar(raw[j + 1])
                    if (isAsciiWordChar(c) || isJoiner) j++ else break
                }
                segments.add(raw.substring(i, j))
                i = j
            } else {
                val mirrored = when (ch) {
                    '(' -> ")"
                    ')' -> "("
                    '[' -> "]"
                    ']' -> "["
                    '{' -> "}"
                    '}' -> "{"
                    else -> ch.toString()
                }
                segments.add(mirrored)
                i++
            }
        }
        segments.reverse()
        return segments.joinToString("")
    }

    private fun isAsciiWordChar(c: Char): Boolean = c in 'A'..'Z' || c in 'a'..'z' || c in '0'..'9'

    // ---- Low-level PDF Object, ObjStm, CMap, and Content Stream Engine ----

    private fun findPdfHeaderIndex(bytes: ByteArray): Int {
        val limit = minOf(bytes.size - 5, 1024)
        for (i in 0..limit) {
            if (bytes[i] == '%'.code.toByte() &&
                bytes[i + 1] == 'P'.code.toByte() &&
                bytes[i + 2] == 'D'.code.toByte() &&
                bytes[i + 3] == 'F'.code.toByte() &&
                bytes[i + 4] == '-'.code.toByte()
            ) {
                return i
            }
        }
        return -1
    }

    private fun isEncryptedPdf(bytes: ByteArray, objs: Map<Int, PdfObj>): Boolean {
        val tailStart = maxOf(0, bytes.size - 4096)
        val tail = String(bytes, tailStart, bytes.size - tailStart, StandardCharsets.ISO_8859_1)
        if (tail.contains("/Encrypt ")) return true
        return objs.values.any { it.dictText.contains("/Type /XRef") && it.dictText.contains("/Encrypt ") }
    }

    private fun extractPdfObjects(bytes: ByteArray): Map<Int, PdfObj> {
        val latin = String(bytes, StandardCharsets.ISO_8859_1)
        val map = HashMap<Int, PdfObj>()
        val objHeaderRegex = Regex("(?m)(?:^|\\s)(\\d+)\\s+(\\d+)\\s+obj\\b")
        val matches = objHeaderRegex.findAll(latin).toList()

        var minSearchPos = 0
        for ((idx, m) in matches.withIndex()) {
            if (m.range.first < minSearchPos) continue
            val objId = m.groupValues[1].toIntOrNull() ?: continue
            val contentStart = m.range.last + 1
            val nextStart = matches.drop(idx + 1).firstOrNull { it.range.first >= contentStart }?.range?.first ?: latin.length
            val streamMarker = Regex("\\bstream(?:\\r\\n|\\n|\\r)").find(latin.substring(contentStart, minOf(latin.length, nextStart + 64)))

            var absEndObj = latin.indexOf("endobj", contentStart)
            var decompressedStream: ByteArray? = null
            var dictText: String

            if (streamMarker != null && (absEndObj < 0 || contentStart + streamMarker.range.first < absEndObj)) {
                val dictCandidate = latin.substring(contentStart, contentStart + streamMarker.range.first)
                dictText = extractFirstDictionary(dictCandidate)
                val absStreamStart = contentStart + streamMarker.range.last + 1
                val explicitLen = Regex("/Length\\s+(\\d+)(?!\\s+\\d+\\s+R)")
                    .find(dictText)?.groupValues?.get(1)?.toIntOrNull()
                val rawStreamBytes = if (explicitLen != null &&
                    explicitLen >= 0 &&
                    absStreamStart + explicitLen <= bytes.size
                ) {
                    val afterStream = latin.indexOf("endobj", absStreamStart + explicitLen)
                    if (afterStream > 0) absEndObj = afterStream
                    minSearchPos = absStreamStart + explicitLen
                    bytes.copyOfRange(absStreamStart, absStreamStart + explicitLen)
                } else {
                    val endStreamPos = latin.indexOf("endstream", absStreamStart)
                    if (endStreamPos >= absStreamStart) {
                        var absEnd = endStreamPos
                        if (absEnd > absStreamStart && bytes[absEnd - 1] == '\n'.code.toByte()) absEnd--
                        if (absEnd > absStreamStart && bytes[absEnd - 1] == '\r'.code.toByte()) absEnd--
                        val afterStream = latin.indexOf("endobj", endStreamPos)
                        if (afterStream > 0) absEndObj = afterStream
                        minSearchPos = endStreamPos
                        if (absEnd > absStreamStart) bytes.copyOfRange(absStreamStart, absEnd) else ByteArray(0)
                    } else {
                        ByteArray(0)
                    }
                }
                decompressedStream = decodeStreamBytes(dictText, rawStreamBytes)
            } else {
                val endPos = if (absEndObj in contentStart..nextStart) absEndObj else nextStart
                dictText = extractFirstDictionary(latin.substring(contentStart, endPos))
            }

            val safeEnd = if (absEndObj > contentStart) absEndObj else nextStart
            map[objId] = PdfObj(
                dictText = dictText,
                rawBody = bytes.copyOfRange(contentStart, minOf(bytes.size, safeEnd)),
                streamBytes = decompressedStream,
            )
        }

        // Expand PDF 1.5+ Compressed Object Streams (/Type /ObjStm)
        val objStmEntries = map.values.filter {
            it.dictText.contains("/ObjStm") && it.streamBytes != null
        }
        for (stmObj in objStmEntries) {
            val streamBytes = stmObj.streamBytes ?: continue
            val n = Regex("/N\\s+(\\d+)").find(stmObj.dictText)?.groupValues?.get(1)?.toIntOrNull() ?: continue
            val first = Regex("/First\\s+(\\d+)").find(stmObj.dictText)?.groupValues?.get(1)?.toIntOrNull() ?: continue
            if (first <= 0 || first > streamBytes.size || n <= 0) continue

            val headerStr = String(streamBytes, 0, first, StandardCharsets.ISO_8859_1).trim()
            val nums = headerStr.split(Regex("\\s+")).mapNotNull { it.toIntOrNull() }
            val pairs = minOf(n, nums.size / 2)
            for (k in 0 until pairs) {
                val embeddedId = nums[k * 2]
                val relOffset = nums[k * 2 + 1]
                val startOff = first + relOffset
                val endOff = if (k + 1 < pairs) first + nums[(k + 1) * 2 + 1] else streamBytes.size
                if (startOff < 0 || endOff <= startOff || endOff > streamBytes.size) continue
                val slice = streamBytes.copyOfRange(startOff, endOff)
                val sliceText = String(slice, StandardCharsets.ISO_8859_1)
                map.putIfAbsent(
                    embeddedId,
                    PdfObj(
                        dictText = extractFirstDictionary(sliceText),
                        rawBody = slice,
                        streamBytes = null,
                    ),
                )
            }
        }

        return map
    }

    private fun extractFirstDictionary(raw: String): String {
        val start = raw.indexOf("<<")
        if (start < 0) return raw
        var depth = 0
        var i = start
        while (i + 1 < raw.length) {
            if (raw[i] == '<' && raw[i + 1] == '<') {
                depth++
                i += 2
            } else if (raw[i] == '>' && raw[i + 1] == '>') {
                depth--
                i += 2
                if (depth <= 0) return raw.substring(start, i)
            } else {
                i++
            }
        }
        return raw.substring(start)
    }

    private fun decodeStreamBytes(dictText: String, raw: ByteArray): ByteArray {
        if (raw.isEmpty()) return raw
        if (!dictText.contains("/FlateDecode") && !dictText.contains("/Fl")) {
            return if (dictText.contains("/ASCIIHexDecode")) decodeAsciiHex(raw) else raw
        }
        val inflated = inflateFlate(raw) ?: return raw
        val predictor = Regex("/Predictor\\s+(\\d+)").find(dictText)?.groupValues?.get(1)?.toIntOrNull() ?: 1
        if (predictor >= 10) {
            val cols = Regex("/Columns\\s+(\\d+)").find(dictText)?.groupValues?.get(1)?.toIntOrNull() ?: 1
            return applyPngPredictor(inflated, cols) ?: inflated
        }
        return inflated
    }

    private fun inflateFlate(input: ByteArray): ByteArray? {
        for (nowrap in booleanArrayOf(false, true)) {
            val inflater = Inflater(nowrap)
            try {
                inflater.setInput(input)
                val out = ByteArrayOutputStream(input.size * 2)
                val buf = ByteArray(8192)
                while (!inflater.finished()) {
                    val count = inflater.inflate(buf)
                    if (count == 0) {
                        if (inflater.needsInput() || inflater.needsDictionary()) break
                    } else {
                        out.write(buf, 0, count)
                    }
                }
                val res = out.toByteArray()
                if (res.isNotEmpty()) return res
            } catch (_: Exception) {
                // retry nowrap
            } finally {
                inflater.end()
            }
        }
        return null
    }

    private fun applyPngPredictor(data: ByteArray, columns: Int): ByteArray? {
        val rowLen = columns + 1
        if (columns <= 0 || data.size < rowLen || data.size % rowLen != 0) return null
        val rows = data.size / rowLen
        val out = ByteArray(rows * columns)
        val prev = IntArray(columns)
        for (r in 0 until rows) {
            val filterType = data[r * rowLen].toInt() and 0xFF
            val rowOutStart = r * columns
            for (c in 0 until columns) {
                val rawByte = data[r * rowLen + 1 + c].toInt() and 0xFF
                val a = if (c > 0) out[rowOutStart + c - 1].toInt() and 0xFF else 0
                val b = prev[c]
                val cDiag = if (c > 0) prev[c - 1] else 0
                val recon = when (filterType) {
                    0 -> rawByte
                    1 -> (rawByte + a) and 0xFF
                    2 -> (rawByte + b) and 0xFF
                    3 -> (rawByte + ((a + b) / 2)) and 0xFF
                    4 -> {
                        val p = a + b - cDiag
                        val pa = abs(p - a)
                        val pb = abs(p - b)
                        val pc = abs(p - cDiag)
                        val pr = when {
                            pa <= pb && pa <= pc -> a
                            pb <= pc -> b
                            else -> cDiag
                        }
                        (rawByte + pr) and 0xFF
                    }
                    else -> rawByte
                }
                out[rowOutStart + c] = recon.toByte()
            }
            for (c in 0 until columns) prev[c] = out[rowOutStart + c].toInt() and 0xFF
        }
        return out
    }

    private fun decodeAsciiHex(raw: ByteArray): ByteArray {
        val hex = buildString {
            for (b in raw) {
                val c = (b.toInt() and 0xFF).toChar()
                if (c in '0'..'9' || c in 'a'..'f' || c in 'A'..'F') append(c)
                if (c == '>') break
            }
        }
        val out = ByteArrayOutputStream()
        var i = 0
        while (i < hex.length) {
            val sub = if (i + 1 < hex.length) hex.substring(i, i + 2) else "${hex[i]}0"
            out.write(sub.toInt(16))
            i += 2
        }
        return out.toByteArray()
    }

    private data class ResolvedPage(
        val contentStreams: List<ByteArray>,
        val resourcesDictText: String,
    )

    private fun collectOrderedPages(objs: Map<Int, PdfObj>): List<ResolvedPage> {
        val catalogObj = objs.values.firstOrNull { Regex("/Type\\s*/Catalog\\b").containsMatchIn(it.dictText) }
        val pagesRootId = catalogObj?.let {
            Regex("/Pages\\s+(\\d+)\\s+0\\s+R").find(it.dictText)?.groupValues?.get(1)?.toIntOrNull()
        } ?: objs.entries.firstOrNull {
            Regex("/Type\\s*/Pages\\b").containsMatchIn(it.value.dictText) &&
                !it.value.dictText.contains("/Parent ")
        }?.key

        val result = mutableListOf<ResolvedPage>()
        if (pagesRootId != null) {
            val visited = HashSet<Int>()
            fun walk(nodeId: Int, inheritedRes: String) {
                if (!visited.add(nodeId)) return
                val obj = objs[nodeId] ?: return
                val localRes = resolveResourcesText(obj.dictText, objs).ifEmpty { inheritedRes }
                val isPagesBranch = Regex("/Type\\s*/Pages\\b").containsMatchIn(obj.dictText) ||
                    obj.dictText.contains("/Kids")
                if (isPagesBranch) {
                    val kidsMatch = Regex("/Kids\\s*\\[(.*?)]", RegexOption.DOT_MATCHES_ALL).find(obj.dictText)
                    if (kidsMatch != null) {
                        for (m in Regex("(\\d+)\\s+\\d+\\s+R").findAll(kidsMatch.groupValues[1])) {
                            m.groupValues[1].toIntOrNull()?.let { walk(it, localRes) }
                        }
                    }
                } else if (Regex("/Type\\s*/Page(?![a-zA-Z])").containsMatchIn(obj.dictText) ||
                    obj.dictText.contains("/Contents")
                ) {
                    val streams = resolvePageContentStreams(obj.dictText, objs)
                    if (streams.isNotEmpty()) {
                        result.add(ResolvedPage(streams, localRes))
                    }
                }
            }
            walk(pagesRootId, "")
        }

        if (result.isEmpty()) {
            for ((_, obj) in objs.toSortedMap()) {
                if (Regex("/Type\\s*/Page(?![a-zA-Z])").containsMatchIn(obj.dictText)) {
                    val streams = resolvePageContentStreams(obj.dictText, objs)
                    if (streams.isNotEmpty()) {
                        result.add(ResolvedPage(streams, resolveResourcesText(obj.dictText, objs)))
                    }
                }
            }
        }
        return result
    }

    private fun resolveResourcesText(dictText: String, objs: Map<Int, PdfObj>): String {
        val refMatch = Regex("/Resources\\s+(\\d+)\\s+0\\s+R").find(dictText)
        if (refMatch != null) {
            val id = refMatch.groupValues[1].toIntOrNull()
            if (id != null) return objs[id]?.dictText.orEmpty()
        }
        val inlineStart = Regex("/Resources\\s*<<").find(dictText)
        if (inlineStart != null) {
            return extractFirstDictionary(dictText.substring(inlineStart.range.last - 1))
        }
        return ""
    }

    private fun resolvePageContentStreams(pageDict: String, objs: Map<Int, PdfObj>): List<ByteArray> {
        val arrMatch = Regex("/Contents\\s*\\[(.*?)]", RegexOption.DOT_MATCHES_ALL).find(pageDict)
        if (arrMatch != null) {
            val out = mutableListOf<ByteArray>()
            for (m in Regex("(\\d+)\\s+\\d+\\s+R").findAll(arrMatch.groupValues[1])) {
                val id = m.groupValues[1].toIntOrNull() ?: continue
                objs[id]?.streamBytes?.let { out.add(it) }
            }
            return out
        }
        val singleMatch = Regex("/Contents\\s+(\\d+)\\s+0\\s+R").find(pageDict)
        if (singleMatch != null) {
            val id = singleMatch.groupValues[1].toIntOrNull()
            val bytes = id?.let { objs[it]?.streamBytes }
            if (bytes != null) return listOf(bytes)
        }
        return emptyList()
    }

    private fun buildFontDecoders(
        resourcesText: String,
        objs: Map<Int, PdfObj>,
    ): Map<String, FontDecoder> {
        if (resourcesText.isEmpty()) return emptyMap()
        val fontDictBlock = extractFontBlock(resourcesText, objs)
        if (fontDictBlock.isEmpty()) return emptyMap()

        val decoders = HashMap<String, FontDecoder>()
        for (m in Regex("/([A-Za-z0-9_+.-]+)\\s+(\\d+)\\s+\\d+\\s+R").findAll(fontDictBlock)) {
            val alias = m.groupValues[1]
            val fontObjId = m.groupValues[2].toIntOrNull() ?: continue
            decoders[alias] = buildSingleFontDecoder(fontObjId, objs)
        }
        return decoders
    }

    private fun extractFontBlock(resourcesText: String, objs: Map<Int, PdfObj>): String {
        val refMatch = Regex("/Font\\s+(\\d+)\\s+0\\s+R").find(resourcesText)
        if (refMatch != null) {
            val id = refMatch.groupValues[1].toIntOrNull()
            if (id != null) return objs[id]?.dictText.orEmpty()
        }
        val inlineMatch = Regex("/Font\\s*<<").find(resourcesText)
        if (inlineMatch != null) {
            return extractFirstDictionary(resourcesText.substring(inlineMatch.range.last - 1))
        }
        return ""
    }

    private fun buildSingleFontDecoder(fontObjId: Int, objs: Map<Int, PdfObj>): FontDecoder {
        val fontObj = objs[fontObjId] ?: return FontDecoder(1, emptyMap(), emptyMap())
        val dict = fontObj.dictText

        // Search /ToUnicode on this font object or its first /DescendantFonts item
        var toUnicodeRef = Regex("/ToUnicode\\s+(\\d+)\\s+0\\s+R").find(dict)?.groupValues?.get(1)?.toIntOrNull()
        var isType0 = dict.contains("/Type0") || dict.contains("/Identity-H") || dict.contains("/DescendantFonts")
        if (toUnicodeRef == null) {
            val descRef = Regex("/DescendantFonts\\s*\\[\\s*(\\d+)\\s+0\\s+R").find(dict)
                ?.groupValues?.get(1)?.toIntOrNull()
            if (descRef != null) {
                isType0 = true
                val descDict = objs[descRef]?.dictText.orEmpty()
                toUnicodeRef = Regex("/ToUnicode\\s+(\\d+)\\s+0\\s+R").find(descDict)?.groupValues?.get(1)?.toIntOrNull()
            }
        }

        val (cmapCodeLen, cmap) = if (toUnicodeRef != null) {
            objs[toUnicodeRef]?.streamBytes?.let { parseToUnicodeCMap(it) } ?: (2 to emptyMap())
        } else {
            (if (isType0) 2 else 1) to emptyMap()
        }

        val singleByteMap = parseDifferencesEncoding(dict, objs)
        return FontDecoder(
            codeByteLength = cmapCodeLen,
            toUnicode = cmap,
            singleByteMap = singleByteMap,
        )
    }

    private fun parseToUnicodeCMap(cmapBytes: ByteArray): Pair<Int, Map<Int, String>> {
        val text = String(cmapBytes, StandardCharsets.ISO_8859_1)
        var codeByteLen = 2
        val csMatch = Regex("begincodespacerange(.*?)endcodespacerange", RegexOption.DOT_MATCHES_ALL).find(text)
        if (csMatch != null) {
            val firstHex = Regex("<([0-9A-Fa-f]+)>").find(csMatch.groupValues[1])?.groupValues?.get(1)
            if (firstHex != null && firstHex.length <= 2) codeByteLen = 1
        }

        val map = HashMap<Int, String>()
        for (sec in Regex("beginbfchar(.*?)endbfchar", RegexOption.DOT_MATCHES_ALL).findAll(text)) {
            val block = sec.groupValues[1]
            for (pair in Regex("<([0-9A-Fa-f]+)>\\s*<([0-9A-Fa-f]+)>").findAll(block)) {
                val srcHex = pair.groupValues[1]
                val dstHex = pair.groupValues[2]
                if (srcHex.length <= 2) codeByteLen = 1 else if (srcHex.length >= 4) codeByteLen = 2
                val src = srcHex.toIntOrNull(16) ?: continue
                val unicode = decodeUtf16BeHex(dstHex)
                if (unicode.isNotEmpty()) map[src] = unicode
            }
        }

        for (sec in Regex("beginbfrange(.*?)endbfrange", RegexOption.DOT_MATCHES_ALL).findAll(text)) {
            val block = sec.groupValues[1]
            // Form 1: <start> <end> <dstStart>
            for (m in Regex("<([0-9A-Fa-f]+)>\\s*<([0-9A-Fa-f]+)>\\s*<([0-9A-Fa-f]+)>").findAll(block)) {
                val start = m.groupValues[1].toIntOrNull(16) ?: continue
                val end = m.groupValues[2].toIntOrNull(16) ?: continue
                val dstStart = m.groupValues[3]
                if (m.groupValues[1].length <= 2) codeByteLen = 1 else codeByteLen = 2
                val baseVal = dstStart.toLongOrNull(16) ?: continue
                val count = (end - start).coerceIn(0, 4096)
                for (offset in 0..count) {
                    val codeVal = (baseVal + offset).toInt()
                    val ch = if (codeVal in 1..0xFFFF) codeVal.toChar().toString() else ""
                    if (ch.isNotEmpty()) map[start + offset] = ch
                }
            }
            // Form 2: <start> <end> [<d1> <d2> ...]
            for (m in Regex("<([0-9A-Fa-f]+)>\\s*<([0-9A-Fa-f]+)>\\s*\\[(.*?)]", RegexOption.DOT_MATCHES_ALL).findAll(block)) {
                val start = m.groupValues[1].toIntOrNull(16) ?: continue
                val end = m.groupValues[2].toIntOrNull(16) ?: continue
                var cur = start
                for (d in Regex("<([0-9A-Fa-f]+)>").findAll(m.groupValues[3])) {
                    if (cur > end) break
                    val u = decodeUtf16BeHex(d.groupValues[1])
                    if (u.isNotEmpty()) map[cur] = u
                    cur++
                }
            }
        }

        return codeByteLen to map
    }

    private fun decodeUtf16BeHex(hex: String): String {
        val clean = hex.trim()
        if (clean.length < 2) return ""
        if (clean.length <= 2) {
            val v = clean.toIntOrNull(16) ?: return ""
            return if (v > 0) v.toChar().toString() else ""
        }
        val sb = StringBuilder()
        var i = 0
        while (i + 4 <= clean.length) {
            val cp = clean.substring(i, i + 4).toIntOrNull(16) ?: 0
            if (cp > 0) sb.append(cp.toChar())
            i += 4
        }
        return sb.toString()
    }

    private fun parseDifferencesEncoding(fontDict: String, objs: Map<Int, PdfObj>): Map<Int, String> {
        val encRef = Regex("/Encoding\\s+(\\d+)\\s+0\\s+R").find(fontDict)?.groupValues?.get(1)?.toIntOrNull()
        val encDict = if (encRef != null) objs[encRef]?.dictText.orEmpty() else fontDict
        val diffBlock = Regex("/Differences\\s*\\[(.*?)]", RegexOption.DOT_MATCHES_ALL).find(encDict)?.groupValues?.get(1)
            ?: return emptyMap()
        val map = HashMap<Int, String>()
        var currentCode = 0
        for (tok in Regex("\\d+|/[A-Za-z0-9_.]+").findAll(diffBlock)) {
            val s = tok.value
            if (s.startsWith("/")) {
                val glyphName = s.substring(1)
                GLYPH_NAME_TO_UNICODE[glyphName]?.let { map[currentCode] = it }
                currentCode++
            } else {
                s.toIntOrNull()?.let { currentCode = it }
            }
        }
        return map
    }

    private fun extractPageTextChunks(
        contentStreams: List<ByteArray>,
        resourcesDictText: String,
        fontDecoders: Map<String, FontDecoder>,
        objs: Map<Int, PdfObj>,
        initialCtm: FloatArray = floatArrayOf(1f, 0f, 0f, 1f, 0f, 0f),
        depth: Int = 0,
    ): List<TextChunk> {
        if (contentStreams.isEmpty() || depth > 4) return emptyList()
        val combinedBytes = if (contentStreams.size == 1) {
            contentStreams.first()
        } else {
            val merged = ByteArrayOutputStream()
            for (s in contentStreams) {
                merged.write(s)
                merged.write('\n'.code)
            }
            merged.toByteArray()
        }

        val xObjects = resolveFormXObjects(resourcesDictText, objs)
        val tokens = tokenizeContentStream(combinedBytes)
        val result = mutableListOf<TextChunk>()

        val stack = ArrayDeque<Pair<FloatArray, String?>>()
        var ctm = initialCtm.copyOf()
        var tm = floatArrayOf(1f, 0f, 0f, 1f, 0f, 0f)
        var lm = floatArrayOf(1f, 0f, 0f, 1f, 0f, 0f)
        var currentFontAlias: String? = null
        var currentFontSize = 12f
        var textLeading = 14f

        val args = mutableListOf<StreamToken>()

        for (tok in tokens) {
            if (tok.kind != TokKind.OP) {
                args.add(tok)
                continue
            }
            when (tok.text) {
                "q" -> {
                    stack.addLast(ctm.copyOf() to currentFontAlias)
                    args.clear()
                }
                "Q" -> {
                    if (stack.isNotEmpty()) {
                        val (prevCtm, prevFont) = stack.removeLast()
                        ctm = prevCtm
                        currentFontAlias = prevFont
                    }
                    args.clear()
                }
                "cm" -> {
                    if (args.size >= 6) {
                        val m = floatArrayOf(
                            args[args.size - 6].asFloat(),
                            args[args.size - 5].asFloat(),
                            args[args.size - 4].asFloat(),
                            args[args.size - 3].asFloat(),
                            args[args.size - 2].asFloat(),
                            args[args.size - 1].asFloat(),
                        )
                        ctm = mulMatrix(m, ctm)
                    }
                    args.clear()
                }
                "BT" -> {
                    tm = floatArrayOf(1f, 0f, 0f, 1f, 0f, 0f)
                    lm = floatArrayOf(1f, 0f, 0f, 1f, 0f, 0f)
                    args.clear()
                }
                "ET" -> {
                    args.clear()
                }
                "Tm" -> {
                    if (args.size >= 6) {
                        tm = floatArrayOf(
                            args[args.size - 6].asFloat(),
                            args[args.size - 5].asFloat(),
                            args[args.size - 4].asFloat(),
                            args[args.size - 3].asFloat(),
                            args[args.size - 2].asFloat(),
                            args[args.size - 1].asFloat(),
                        )
                        lm = tm.copyOf()
                    }
                    args.clear()
                }
                "Td", "TD" -> {
                    if (args.size >= 2) {
                        val tx = args[args.size - 2].asFloat()
                        val ty = args[args.size - 1].asFloat()
                        if (tok.text == "TD") textLeading = -ty
                        lm = mulMatrix(floatArrayOf(1f, 0f, 0f, 1f, tx, ty), lm)
                        tm = lm.copyOf()
                    }
                    args.clear()
                }
                "T*" -> {
                    lm = mulMatrix(floatArrayOf(1f, 0f, 0f, 1f, 0f, -textLeading), lm)
                    tm = lm.copyOf()
                    args.clear()
                }
                "TL" -> {
                    if (args.isNotEmpty()) textLeading = args.last().asFloat()
                    args.clear()
                }
                "Tf" -> {
                    if (args.size >= 2) {
                        currentFontAlias = args[args.size - 2].text.removePrefix("/")
                        currentFontSize = args.last().asFloat().let { if (it > 0.5f) it else 12f }
                    }
                    args.clear()
                }
                "Tj", "'", "\"" -> {
                    if (tok.text == "'" || tok.text == "\"") {
                        lm = mulMatrix(floatArrayOf(1f, 0f, 0f, 1f, 0f, -textLeading), lm)
                        tm = lm.copyOf()
                    }
                    val strTok = args.lastOrNull()
                    if (strTok != null) {
                        val decoder = fontDecoders[currentFontAlias]
                        val decoded = decodeStreamTextToken(strTok, decoder)
                        if (decoded.isNotEmpty()) {
                            val g = mulMatrix(tm, ctm)
                            val effSize = abs(currentFontSize * ctm[0]).let { if (it in 2f..64f) it else currentFontSize }
                            result.add(
                                TextChunk(
                                    y = g[5],
                                    x = g[4],
                                    fontSize = effSize,
                                    text = decoded,
                                    streamIndex = result.size,
                                ),
                            )
                        }
                    }
                    args.clear()
                }
                "TJ" -> {
                    val arrTok = args.lastOrNull()
                    if (arrTok != null && arrTok.kind == TokKind.ARRAY) {
                        val decoder = fontDecoders[currentFontAlias]
                        val decoded = decodeTjArray(arrTok.children, decoder)
                        if (decoded.isNotEmpty()) {
                            val g = mulMatrix(tm, ctm)
                            val effSize = abs(currentFontSize * ctm[0]).let { if (it in 2f..64f) it else currentFontSize }
                            result.add(
                                TextChunk(
                                    y = g[5],
                                    x = g[4],
                                    fontSize = effSize,
                                    text = decoded,
                                    streamIndex = result.size,
                                ),
                            )
                        }
                    }
                    args.clear()
                }
                "Do" -> {
                    val name = args.lastOrNull()?.text?.removePrefix("/")
                    val xObjId = if (name != null) xObjects[name] else null
                    val xObj = if (xObjId != null) objs[xObjId] else null
                    if (xObj != null && xObj.dictText.contains("/Form") && xObj.streamBytes != null) {
                        val formRes = resolveResourcesText(xObj.dictText, objs).ifEmpty { resourcesDictText }
                        val formFonts = fontDecoders + buildFontDecoders(formRes, objs)
                        val formMatrix = parseFormMatrix(xObj.dictText)
                        val formChunks = extractPageTextChunks(
                            contentStreams = listOf(xObj.streamBytes),
                            resourcesDictText = formRes,
                            fontDecoders = formFonts,
                            objs = objs,
                            initialCtm = mulMatrix(formMatrix, ctm),
                            depth = depth + 1,
                        )
                        val baseIdx = result.size
                        formChunks.forEachIndexed { idx, chunk ->
                            result.add(chunk.copy(streamIndex = baseIdx + idx))
                        }
                    }
                    args.clear()
                }
                else -> args.clear()
            }
        }
        return result
    }

    private fun resolveFormXObjects(resourcesDictText: String, objs: Map<Int, PdfObj>): Map<String, Int> {
        if (resourcesDictText.isEmpty()) return emptyMap()
        val refMatch = Regex("/XObject\\s+(\\d+)\\s+0\\s+R").find(resourcesDictText)
        val xObjBlock = if (refMatch != null) {
            objs[refMatch.groupValues[1].toIntOrNull()]?.dictText.orEmpty()
        } else {
            val inline = Regex("/XObject\\s*<<").find(resourcesDictText)
            if (inline != null) extractFirstDictionary(resourcesDictText.substring(inline.range.last - 1)) else ""
        }
        if (xObjBlock.isEmpty()) return emptyMap()
        val out = HashMap<String, Int>()
        for (m in Regex("/([A-Za-z0-9_+.-]+)\\s+(\\d+)\\s+\\d+\\s+R").findAll(xObjBlock)) {
            m.groupValues[2].toIntOrNull()?.let { out[m.groupValues[1]] = it }
        }
        return out
    }

    private fun parseFormMatrix(dictText: String): FloatArray {
        val m = Regex("/Matrix\\s*\\[(.*?)]").find(dictText)?.groupValues?.get(1) ?: return floatArrayOf(1f, 0f, 0f, 1f, 0f, 0f)
        val nums = m.trim().split(Regex("\\s+")).mapNotNull { it.toFloatOrNull() }
        return if (nums.size >= 6) floatArrayOf(nums[0], nums[1], nums[2], nums[3], nums[4], nums[5])
        else floatArrayOf(1f, 0f, 0f, 1f, 0f, 0f)
    }

    private fun decodeStreamTextToken(tok: StreamToken, decoder: FontDecoder?): String {
        return when (tok.kind) {
            TokKind.HEX -> {
                if (decoder != null) decoder.decodeHex(tok.text)
                else decodeRawHexFallback(tok.text)
            }
            TokKind.LITERAL -> {
                if (decoder != null) decoder.decodeLiteral(tok.rawLiteral)
                else FontDecoder(1, emptyMap(), emptyMap()).decodeLiteral(tok.rawLiteral)
            }
            else -> ""
        }
    }

    private fun decodeTjArray(children: List<StreamToken>, decoder: FontDecoder?): String {
        val sb = StringBuilder()
        for (child in children) {
            when (child.kind) {
                TokKind.HEX, TokKind.LITERAL -> sb.append(decodeStreamTextToken(child, decoder))
                TokKind.NUM -> {
                    val adjust = child.asFloat()
                    // Large negative kerning inside a TJ array indicates an implicit word space
                    if (adjust <= -180f && sb.isNotEmpty() && !sb.endsWith(" ")) {
                        sb.append(' ')
                    }
                }
                else -> {}
            }
        }
        return sb.toString()
    }

    private fun decodeRawHexFallback(hex: String): String {
        val clean = buildString {
            for (c in hex) if (c in '0'..'9' || c in 'a'..'f' || c in 'A'..'F') append(c)
        }
        if (clean.startsWith("FEFF", ignoreCase = true)) {
            return decodeUtf16BeHex(clean.substring(4))
        }
        val sb = StringBuilder()
        var i = 0
        while (i + 2 <= clean.length) {
            val v = clean.substring(i, i + 2).toIntOrNull(16) ?: 0
            val mapped = WIN_ANSI_MAP[v]
            if (mapped != null) {
                sb.append(mapped)
            } else if (v in 32..126) {
                sb.append(v.toChar())
            }
            i += 2
        }
        return sb.toString()
    }

    private enum class TokKind { NUM, NAME, HEX, LITERAL, ARRAY, OP }

    private data class StreamToken(
        val kind: TokKind,
        val text: String = "",
        val rawLiteral: ByteArray = ByteArray(0),
        val children: List<StreamToken> = emptyList(),
    ) {
        fun asFloat(): Float = text.toFloatOrNull() ?: 0f
    }

    private fun tokenizeContentStream(bytes: ByteArray): List<StreamToken> {
        val tokens = mutableListOf<StreamToken>()
        val n = bytes.size
        var i = 0

        fun byteAt(idx: Int): Int = bytes[idx].toInt() and 0xFF
        fun isDelim(c: Int): Boolean =
            c == '('.code || c == ')'.code || c == '<'.code || c == '>'.code ||
                c == '['.code || c == ']'.code || c == '{'.code || c == '}'.code ||
                c == '/'.code || c == '%'.code

        fun readLiteralString(): StreamToken {
            i++ // skip '('
            val out = ByteArrayOutputStream()
            var parenDepth = 1
            while (i < n && parenDepth > 0) {
                val c = byteAt(i)
                when (c) {
                    '('.code -> {
                        parenDepth++
                        out.write(c)
                        i++
                    }
                    ')'.code -> {
                        parenDepth--
                        if (parenDepth > 0) out.write(c)
                        i++
                    }
                    '\\'.code -> {
                        i++
                        if (i >= n) break
                        val esc = byteAt(i)
                        when (esc) {
                            'n'.code -> { out.write('\n'.code); i++ }
                            'r'.code -> { out.write('\r'.code); i++ }
                            't'.code -> { out.write('\t'.code); i++ }
                            'b'.code -> { out.write('\b'.code); i++ }
                            'f'.code -> { out.write(12); i++ }
                            '\n'.code -> i++
                            '\r'.code -> {
                                i++
                                if (i < n && byteAt(i) == '\n'.code) i++
                            }
                            in '0'.code..'7'.code -> {
                                var oct = 0
                                var count = 0
                                while (i < n && count < 3 && byteAt(i) in '0'.code..'7'.code) {
                                    oct = oct * 8 + (byteAt(i) - '0'.code)
                                    i++
                                    count++
                                }
                                out.write(oct and 0xFF)
                            }
                            else -> { out.write(esc); i++ }
                        }
                    }
                    else -> {
                        out.write(c)
                        i++
                    }
                }
            }
            return StreamToken(kind = TokKind.LITERAL, rawLiteral = out.toByteArray())
        }

        fun readToken(): StreamToken? {
            while (i < n) {
                val c = byteAt(i)
                if (c <= 32) {
                    i++
                    continue
                }
                if (c == '%'.code) {
                    while (i < n && byteAt(i) != '\n'.code && byteAt(i) != '\r'.code) i++
                    continue
                }
                break
            }
            if (i >= n) return null
            val c = byteAt(i)
            return when {
                c == '('.code -> readLiteralString()
                c == '<'.code -> {
                    if (i + 1 < n && byteAt(i + 1) == '<'.code) {
                        i += 2
                        var depth = 1
                        while (i + 1 < n && depth > 0) {
                            if (byteAt(i) == '<'.code && byteAt(i + 1) == '<'.code) {
                                depth++; i += 2
                            } else if (byteAt(i) == '>'.code && byteAt(i + 1) == '>'.code) {
                                depth--; i += 2
                            } else {
                                i++
                            }
                        }
                        StreamToken(TokKind.OP, "<<>>")
                    } else {
                        i++
                        val sb = StringBuilder()
                        while (i < n && byteAt(i) != '>'.code) {
                            sb.append(byteAt(i).toChar())
                            i++
                        }
                        if (i < n) i++
                        StreamToken(TokKind.HEX, sb.toString())
                    }
                }
                c == '['.code -> {
                    i++
                    val children = mutableListOf<StreamToken>()
                    while (i < n) {
                        while (i < n && byteAt(i) <= 32) i++
                        if (i >= n) break
                        if (byteAt(i) == ']'.code) {
                            i++
                            break
                        }
                        val sub = readToken() ?: break
                        children.add(sub)
                    }
                    StreamToken(TokKind.ARRAY, children = children)
                }
                c == '/'.code -> {
                    i++
                    val sb = StringBuilder("/")
                    while (i < n && byteAt(i) > 32 && !isDelim(byteAt(i))) {
                        sb.append(byteAt(i).toChar())
                        i++
                    }
                    StreamToken(TokKind.NAME, sb.toString())
                }
                else -> {
                    val sb = StringBuilder()
                    while (i < n && byteAt(i) > 32 && !isDelim(byteAt(i))) {
                        sb.append(byteAt(i).toChar())
                        i++
                    }
                    val word = sb.toString()
                    if (word.isEmpty()) {
                        i++
                        null
                    } else if (word.toFloatOrNull() != null) {
                        StreamToken(TokKind.NUM, word)
                    } else {
                        StreamToken(TokKind.OP, word)
                    }
                }
            }
        }

        while (i < n) {
            val tok = readToken() ?: break
            tokens.add(tok)
        }
        return tokens
    }

    private fun mulMatrix(m1: FloatArray, m2: FloatArray): FloatArray {
        val a1 = m1[0]; val b1 = m1[1]; val c1 = m1[2]; val d1 = m1[3]; val e1 = m1[4]; val f1 = m1[5]
        val a2 = m2[0]; val b2 = m2[1]; val c2 = m2[2]; val d2 = m2[3]; val e2 = m2[4]; val f2 = m2[5]
        return floatArrayOf(
            a1 * a2 + b1 * c2,
            a1 * b2 + b1 * d2,
            c1 * a2 + d1 * c2,
            c1 * b2 + d1 * d2,
            e1 * a2 + f1 * c2 + e2,
            e1 * b2 + f1 * d2 + f2,
        )
    }

    private val WIN_ANSI_MAP: Map<Int, String> = mapOf(
        0x80 to "€", 0x82 to "‚", 0x83 to "ƒ", 0x84 to "„", 0x85 to "…",
        0x86 to "†", 0x87 to "‡", 0x88 to "ˆ", 0x89 to "‰", 0x8A to "Š",
        0x8B to "‹", 0x8C to "Œ", 0x8E to "Ž", 0x91 to "‘", 0x92 to "’",
        0x93 to "“", 0x94 to "”", 0x95 to "•", 0x96 to "–", 0x97 to "—",
        0x98 to "˜", 0x99 to "™", 0x9A to "š", 0x9B to "›", 0x9C to "œ",
        0x9E to "ž", 0x9F to "Ÿ", 0xA0 to " ",
    )

    private val GLYPH_NAME_TO_UNICODE: Map<String, String> = mapOf(
        "space" to " ", "exclam" to "!", "quotedbl" to "\"", "numbersign" to "#",
        "dollar" to "$", "percent" to "%", "ampersand" to "&", "quotesingle" to "'",
        "parenleft" to "(", "parenright" to ")", "asterisk" to "*", "plus" to "+",
        "comma" to ",", "hyphen" to "-", "minus" to "-", "period" to ".", "slash" to "/",
        "zero" to "0", "one" to "1", "two" to "2", "three" to "3", "four" to "4",
        "five" to "5", "six" to "6", "seven" to "7", "eight" to "8", "nine" to "9",
        "colon" to ":", "semicolon" to ";", "less" to "<", "equal" to "=", "greater" to ">",
        "question" to "?", "at" to "@", "bracketleft" to "[", "backslash" to "\\",
        "bracketright" to "]", "underscore" to "_",
    )
}
