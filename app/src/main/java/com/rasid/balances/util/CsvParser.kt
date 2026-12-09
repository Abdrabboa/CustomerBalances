package com.rasid.balances.util

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import kotlin.math.abs

enum class DuplicateReason {
    NONE,
    DUPLICATE_NAME_IN_DB,
    DUPLICATE_PHONE_IN_DB,
    DUPLICATE_NAME_IN_FILE,
    DUPLICATE_PHONE_IN_FILE,
}

data class ParsedCsvCustomer(
    val rowNumber: Int,
    val name: String,
    val normalizedName: String,
    val phone: String,
    val normalizedPhone: String,
    val arrearsAmount: Double,
    val currentDebtAmount: Double,
    val balance: Double,
    val currency: String,
    val notes: String = "",
    val debitBalance: Double = if (balance > 0.004) balance else 0.0,
    val creditBalance: Double = if (balance < -0.004) -balance else 0.0,
    val duplicateReason: DuplicateReason = DuplicateReason.NONE,
    val existingCustomerId: Long? = null,
    val existingHasPhone: Boolean = true,
    val existingPhone: String = "",
    val phoneChangedFromExisting: Boolean = false,
    val existingIsArchived: Boolean = false,
    val matchReasonDetail: String = "",
    val previousBalance: Double? = null,
    val selectedForImport: Boolean = true,
) {
    val isDuplicate: Boolean get() = duplicateReason != DuplicateReason.NONE
    val balanceDelta: Double?
        get() = previousBalance?.let { prev ->
            val diff = balance - prev
            if (abs(diff) > 0.004) diff else 0.0
        }
    val hasBalanceChanged: Boolean
        get() = previousBalance != null && abs(balance - previousBalance) > 0.004
}

data class CsvParseResult(
    val items: List<ParsedCsvCustomer>,
    val detectedCurrency: String?,
    val detectedSourceLabel: String,
    val skippedMetadataRows: Int,
    val invalidRows: Int,
    val unreadableRows: List<ImportSkippedRow> = emptyList(),
)

/**
 * Unified CSV parser & shared tabular mapping engine used across CSV, Excel, and PDF previews.
 */
object CsvParser {

    private val numericOnlyNameRegex = Regex("^[\\d\\s\\u00A0,.'+\\-]+$")

    fun parse(
        inputStream: InputStream,
        defaultCurrency: String,
        defaultCountryCode: String,
    ): CsvParseResult {
        val bytes = readAllBytes(inputStream)
        return parseBytes(bytes, defaultCurrency, defaultCountryCode)
    }

    fun parseBytes(
        bytes: ByteArray,
        defaultCurrency: String,
        defaultCountryCode: String,
    ): CsvParseResult {
        val text = decodeTextSmart(bytes)
        val rawLines = stripExcelSepDirective(splitCsvRecordsPreservingQuotedNewlines(text))

        val nonEmptyLines = rawLines.filter { it.trim().isNotEmpty() && it.trim() != ";" }
        if (nonEmptyLines.isEmpty()) {
            return CsvParseResult(emptyList(), null, "ملف فارغ", 0, 0)
        }

        val isAccountingReport = nonEmptyLines.take(25).any { line ->
            (line.contains(";") && (line.contains("أرصدة العملاء") || (line.contains("المتأخرات المالية") && line.contains("الرصيد"))))
        }

        return if (isAccountingReport) {
            parseSmartAccountingReport(rawLines, defaultCurrency, defaultCountryCode)
        } else {
            parseGenericTabularCsv(rawLines, defaultCurrency, defaultCountryCode)
        }
    }

    fun extractRawWorkbook(
        bytes: ByteArray,
        fileHash: String,
    ): RawTabularWorkbook {
        val text = decodeTextSmart(bytes)
        val rawLines = stripExcelSepDirective(splitCsvRecordsPreservingQuotedNewlines(text))
        val nonEmpty = rawLines.mapIndexed { idx, line -> idx + 1 to line }
            .filter { (_, line) -> line.trim().isNotEmpty() && line.trim() != ";" }

        if (nonEmpty.isEmpty()) {
            return RawTabularWorkbook(
                sourceType = SupportedImportType.CSV,
                sourceLabel = "ملف CSV فارغ",
                fileHashSha256 = fileHash,
                sheets = emptyList(),
            )
        }

        val isAccountingReport = nonEmpty.take(25).any { (_, line) ->
            line.contains(";") && (line.contains("أرصدة العملاء") || (line.contains("المتأخرات المالية") && line.contains("الرصيد")))
        }
        val delimiter = if (isAccountingReport) ';' else detectDelimiterAcrossSample(nonEmpty.take(15).map { it.second })

        val rawRows = nonEmpty.map { (rowNum, line) ->
            RawTableRow(
                rowNumber = rowNum,
                cells = splitCsvLine(line, delimiter).map { it.trim() },
            )
        }
        val sheet = buildRawSheetWithAutoMapping(
            sheetName = if (isAccountingReport) "تقرير أرصدة مفصّل" else "ملف CSV",
            rows = rawRows,
        )
        return RawTabularWorkbook(
            sourceType = SupportedImportType.CSV,
            sourceLabel = if (isAccountingReport) "تقرير أرصدة مفصّل (CSV)" else "ملف CSV جدولي",
            fileHashSha256 = fileHash,
            sheets = listOf(sheet),
        )
    }

    fun buildRawSheetWithAutoMapping(
        sheetName: String,
        rows: List<RawTableRow>,
    ): RawTableSheet {
        val maxCols = rows.maxOfOrNull { it.cells.size } ?: 0
        var headerPos = -1
        var bestScore = 0
        var bestMapping: ColumnMapping? = null
        var detectedCurrency: String? = null

        val scanLimit = minOf(35, rows.size)
        for (i in 0 until scanLimit) {
            val cols = rows[i].cells
            val firstNonEmpty = cols.firstOrNull { it.isNotBlank() }.orEmpty()
            if (firstNonEmpty.startsWith("العملة")) {
                val curr = cols.dropWhile { it.isBlank() || it.startsWith("العملة") }
                    .firstOrNull { it.isNotBlank() }.orEmpty()
                if (curr.isNotEmpty()) detectedCurrency = NormalizationUtils.cleanDisplayName(curr)
            }
            val sampleFollowing = rows.drop(i + 1).take(15).map { it.cells }
            val candidate = detectColumnMapping(cols, sampleFollowing)
            if (candidate.hasHeader && candidate.score > bestScore) {
                bestScore = candidate.score
                headerPos = i
                bestMapping = candidate
            }
        }

        val finalMapping = if (headerPos >= 0 && bestMapping != null) {
            bestMapping
        } else {
            inferHeaderlessColumnMapping(rows.take(25).map { it.cells })
        }

        return RawTableSheet(
            sheetName = sheetName,
            headerRowIndex = headerPos,
            rows = rows,
            columnCount = maxCols,
            detectedCurrency = detectedCurrency,
            suggestedMapping = mappingToRoleMap(finalMapping, maxCols),
        )
    }

    fun evaluateRawSheetWithMapping(
        sheet: RawTableSheet,
        headerRowIndex: Int,
        roleMap: Map<Int, ColumnRole>,
        sourceLabel: String,
        defaultCurrency: String,
        defaultCountryCode: String,
    ): CsvParseResult {
        val rows = sheet.rows
        if (rows.isEmpty()) {
            return CsvParseResult(emptyList(), sheet.detectedCurrency, sourceLabel, 0, 0)
        }

        val nameIdx = roleMap.entries.firstOrNull { it.value == ColumnRole.NAME }?.key ?: -1
        val phoneIndices = roleMap.entries.filter { it.value == ColumnRole.PHONE }.map { it.key }
        val amountIdx = roleMap.entries.firstOrNull { it.value == ColumnRole.BALANCE }?.key ?: -1
        val debitIdx = roleMap.entries.firstOrNull { it.value == ColumnRole.DEBIT }?.key ?: -1
        val creditIdx = roleMap.entries.firstOrNull { it.value == ColumnRole.CREDIT }?.key ?: -1
        val arrearsIdx = roleMap.entries.firstOrNull { it.value == ColumnRole.ARREARS }?.key ?: -1
        val debtIdx = roleMap.entries.firstOrNull { it.value == ColumnRole.DEBT }?.key ?: -1
        val typeIdx = roleMap.entries.firstOrNull { it.value == ColumnRole.DIRECTION_TYPE }?.key ?: -1
        val currencyIdx = roleMap.entries.firstOrNull { it.value == ColumnRole.CURRENCY }?.key ?: -1
        val notesIdx = roleMap.entries.firstOrNull { it.value == ColumnRole.NOTES }?.key ?: -1

        val reservedCols = roleMap.entries.filter { it.value == ColumnRole.IGNORE }.map { it.key }.toSet()
        val effectiveMap = ColumnMapping(
            hasHeader = headerRowIndex >= 0,
            score = roleMap.size,
            nameIndex = if (nameIdx >= 0) nameIdx else 0,
            phoneIndices = phoneIndices,
            reservedIndices = reservedCols,
            amountIndex = amountIdx,
            arrearsIndex = arrearsIdx,
            debtIndex = debtIdx,
            debitAmountIndex = debitIdx,
            creditAmountIndex = creditIdx,
            typeIndex = typeIdx,
            currencyIndex = currencyIdx,
            notesIndex = notesIdx,
        )

        val startPos = if (headerRowIndex >= 0 && headerRowIndex < rows.size) headerRowIndex + 1 else 0
        var detectedCurrency = sheet.detectedCurrency
        var skippedMeta = if (headerRowIndex >= 0) startPos else 0
        var invalidRows = 0
        val unreadable = mutableListOf<ImportSkippedRow>()
        val parsed = mutableListOf<ParsedCsvCustomer>()

        for (i in 0 until startPos.coerceAtMost(rows.size)) {
            val cols = rows[i].cells
            val nonEmptyFirst = cols.firstOrNull { it.isNotBlank() }.orEmpty()
            if (nonEmptyFirst.startsWith("العملة")) {
                val c = cols.dropWhile { it.isBlank() || it.startsWith("العملة") }
                    .firstOrNull { it.isNotBlank() }.orEmpty()
                if (c.isNotEmpty()) detectedCurrency = NormalizationUtils.cleanDisplayName(c)
            }
        }

        // Track grand total footer tables cleanly on multi-page SmartPhone accounting exports
        val headerNames = if (headerRowIndex in rows.indices) {
            rows[headerRowIndex].cells.map { normalizeHeaderToken(it) }
        } else emptyList()
        var stopAtGrandTotalSection = false

        for (i in startPos until rows.size) {
            val row = rows[i]
            val cols = row.cells
            if (cols.all { it.isBlank() }) continue

            val nonEmptyFirst = cols.firstOrNull { it.isNotBlank() }.orEmpty()
            if (nonEmptyFirst.startsWith("العملة")) {
                val c = cols.dropWhile { it.isBlank() || it.startsWith("العملة") }
                    .firstOrNull { it.isNotBlank() }.orEmpty()
                if (c.isNotEmpty()) detectedCurrency = NormalizationUtils.cleanDisplayName(c)
                skippedMeta++
                continue
            }
            if (isChromeBannerRow(nonEmptyFirst)) {
                skippedMeta++
                continue
            }

            // Skip repeated identical header lines across multi-page exports, or stop on summary-only footer tables
            val normalizedCells = cols.map { normalizeHeaderToken(it) }
            if (headerNames.isNotEmpty() && normalizedCells == headerNames) {
                skippedMeta++
                continue
            }
            if (!normalizedCells.any { it.contains("عميل") || it.contains("اسم") || it.contains("name") } &&
                normalizedCells.any { it == "الرصيد الحالي" || it == "الاجمالي" } &&
                cols.count { it.isNotBlank() } in 1..4
            ) {
                stopAtGrandTotalSection = true
                skippedMeta++
                continue
            }
            if (stopAtGrandTotalSection) {
                skippedMeta++
                continue
            }

            val rawName = cols.getOrNull(effectiveMap.nameIndex).orEmpty()
            val name = NormalizationUtils.cleanDisplayName(rawName)
            val rawSummary = cols.filter { it.isNotBlank() }.take(4).joinToString(" | ")

            if (name.isEmpty() || numericOnlyNameRegex.matches(rawName)) {
                invalidRows++
                unreadable.add(
                    ImportSkippedRow(
                        rowNumber = row.rowNumber,
                        rawSummary = rawSummary.ifEmpty { "صف فارغ" },
                        reason = if (name.isEmpty()) "اسم العميل فارغ في هذا الصف" else "الاسم يحتوي أرقاماً فقط ($rawName)",
                    ),
                )
                continue
            }

            if (isSummaryOrHeaderRow(name)) {
                skippedMeta++
                unreadable.add(
                    ImportSkippedRow(
                        rowNumber = row.rowNumber,
                        rawSummary = rawSummary,
                        reason = "صف ترويسة أو إجمالي مكرر",
                    ),
                )
                continue
            }

            val resolvedBalance = computeRowBalance(
                cols = cols,
                arrearsIndex = effectiveMap.arrearsIndex,
                debtIndex = effectiveMap.debtIndex,
                amountIndex = effectiveMap.amountIndex,
                debitAmountIndex = effectiveMap.debitAmountIndex,
                creditAmountIndex = effectiveMap.creditAmountIndex,
                typeIndex = effectiveMap.typeIndex,
            )

            // Warn/skip text-only non-customer prose rows when NO numbers and NO phone exist
            val normalizedPhone = resolveNormalizedPhone(cols, effectiveMap, defaultCountryCode)
            if (resolvedBalance.balance == 0.0 && resolvedBalance.arrears == 0.0 && resolvedBalance.debt == 0.0 &&
                !resolvedBalance.hadAnyNumericCell && normalizedPhone.isEmpty()
            ) {
                invalidRows++
                unreadable.add(
                    ImportSkippedRow(
                        rowNumber = row.rowNumber,
                        rawSummary = rawSummary,
                        reason = "لا يحتوي الصف على مبلغ أو رقم هاتف",
                    ),
                )
                continue
            }

            val displayPhone = if (normalizedPhone.isNotEmpty()) "+$normalizedPhone" else ""
            val rowCurrency = if (effectiveMap.currencyIndex >= 0) {
                cols.getOrNull(effectiveMap.currencyIndex)?.takeIf { it.isNotBlank() }
                    ?: (detectedCurrency ?: defaultCurrency)
            } else {
                detectedCurrency ?: defaultCurrency
            }
            val notes = if (effectiveMap.notesIndex >= 0) {
                NormalizationUtils.cleanDisplayName(cols.getOrNull(effectiveMap.notesIndex).orEmpty())
            } else ""

            parsed.add(
                ParsedCsvCustomer(
                    rowNumber = row.rowNumber,
                    name = name,
                    normalizedName = NormalizationUtils.normalizeName(name),
                    phone = displayPhone,
                    normalizedPhone = normalizedPhone,
                    arrearsAmount = resolvedBalance.arrears,
                    currentDebtAmount = resolvedBalance.debt,
                    balance = resolvedBalance.balance,
                    currency = rowCurrency,
                    notes = notes,
                    debitBalance = resolvedBalance.debitBalance,
                    creditBalance = resolvedBalance.creditBalance,
                ),
            )
        }

        val deduped = markInternalDuplicates(parsed)
        return CsvParseResult(
            items = deduped,
            detectedCurrency = detectedCurrency,
            detectedSourceLabel = sourceLabel,
            skippedMetadataRows = skippedMeta,
            invalidRows = invalidRows,
            unreadableRows = unreadable,
        )
    }

    private fun mappingToRoleMap(m: ColumnMapping, maxCols: Int): Map<Int, ColumnRole> {
        val map = LinkedHashMap<Int, ColumnRole>()
        for (i in 0 until maxCols) {
            map[i] = when {
                i == m.nameIndex -> ColumnRole.NAME
                i in m.phoneIndices -> ColumnRole.PHONE
                i == m.debitAmountIndex -> ColumnRole.DEBIT
                i == m.creditAmountIndex -> ColumnRole.CREDIT
                i == m.amountIndex -> ColumnRole.BALANCE
                i == m.arrearsIndex -> ColumnRole.ARREARS
                i == m.debtIndex -> ColumnRole.DEBT
                i == m.typeIndex -> ColumnRole.DIRECTION_TYPE
                i == m.currencyIndex -> ColumnRole.CURRENCY
                i == m.notesIndex -> ColumnRole.NOTES
                else -> ColumnRole.IGNORE
            }
        }
        return map
    }

    private fun isChromeBannerRow(firstNonEmptyCell: String): Boolean {
        return firstNonEmptyCell.startsWith("أرصدة العملاء") ||
            firstNonEmptyCell.startsWith("من تاريخ") ||
            firstNonEmptyCell.startsWith("إلى تاريخ") ||
            firstNonEmptyCell.startsWith("الحس") ||
            firstNonEmptyCell.startsWith("القائم بالطباعة")
    }

    private fun stripExcelSepDirective(lines: List<String>): List<String> {
        if (lines.isEmpty()) return lines
        val first = lines.first().trim()
        return if (first.startsWith("sep=", ignoreCase = true) && first.length <= 8) {
            lines.drop(1)
        } else {
            lines
        }
    }

    private fun splitCsvRecordsPreservingQuotedNewlines(text: String): List<String> {
        val normalized = text.replace("\r\n", "\n").replace('\r', '\n')
        val records = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < normalized.length) {
            val ch = normalized[i]
            when {
                ch == '"' -> {
                    current.append(ch)
                    if (inQuotes && i + 1 < normalized.length && normalized[i + 1] == '"') {
                        current.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == '\n' && !inQuotes -> {
                    records.add(current.toString())
                    current.clear()
                }
                else -> current.append(ch)
            }
            i++
        }
        if (current.isNotEmpty()) {
            records.add(current.toString())
        }
        return records
    }

    private fun parseSmartAccountingReport(
        lines: List<String>,
        defaultCurrency: String,
        defaultCountryCode: String,
    ): CsvParseResult {
        var detectedCurrency: String? = null
        var insideCustomerTable = false
        var activeMapping: ColumnMapping? = null
        var skippedMeta = 0
        var invalidRows = 0
        val unreadable = mutableListOf<ImportSkippedRow>()
        val parsed = mutableListOf<ParsedCsvCustomer>()

        for ((index, rawLine) in lines.withIndex()) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.all { it == ';' }) continue

            val cols = line.split(';').map { it.trim() }
            val nonEmptyFirst = cols.firstOrNull { it.isNotEmpty() }.orEmpty()

            if (nonEmptyFirst.startsWith("العملة")) {
                val c = cols.dropWhile { it.isEmpty() || it.startsWith("العملة") }
                    .firstOrNull { it.isNotEmpty() }.orEmpty()
                if (c.isNotEmpty()) detectedCurrency = NormalizationUtils.cleanDisplayName(c)
                skippedMeta++
                continue
            }

            if (isChromeBannerRow(nonEmptyFirst)) {
                insideCustomerTable = false
                skippedMeta++
                continue
            }

            val candidateMapping = detectColumnMapping(
                cols,
                lines.drop(index + 1).take(12).map { it.split(';').map(String::trim) },
            )
            if (candidateMapping.hasHeader && candidateMapping.score >= 2) {
                val hasNameHeader = cols.any { h ->
                    val norm = normalizeHeaderToken(h)
                    norm.contains("عميل") || norm.contains("اسم")
                }
                if (hasNameHeader) {
                    insideCustomerTable = true
                    activeMapping = candidateMapping
                    skippedMeta++
                    continue
                } else if (cols.any { it.contains("الرصيد") || it.contains("المتأخرات") }) {
                    insideCustomerTable = false
                    skippedMeta++
                    continue
                }
            }

            if (!insideCustomerTable) {
                skippedMeta++
                continue
            }

            val map = activeMapping ?: ColumnMapping(
                hasHeader = true,
                score = 4,
                nameIndex = 0,
                phoneIndices = if (cols.size > 4) listOf(4) else emptyList(),
                reservedIndices = emptySet(),
                amountIndex = 3,
                arrearsIndex = 1,
                debtIndex = 2,
                debitAmountIndex = -1,
                creditAmountIndex = -1,
                typeIndex = -1,
                currencyIndex = -1,
                notesIndex = -1,
            )

            val rawName = cols.getOrNull(map.nameIndex).orEmpty()
            val summary = cols.filter { it.isNotEmpty() }.take(4).joinToString(" | ")
            if (rawName.isEmpty() || numericOnlyNameRegex.matches(rawName)) {
                skippedMeta++
                if (summary.isNotEmpty()) {
                    unreadable.add(ImportSkippedRow(index + 1, summary, "صف ترويسة أو اسم غير صالح"))
                }
                continue
            }

            val name = NormalizationUtils.cleanDisplayName(rawName)
            if (name.isEmpty() || isSummaryOrHeaderRow(name)) {
                if (name.isEmpty()) invalidRows++ else skippedMeta++
                unreadable.add(ImportSkippedRow(index + 1, summary, "صف ترويسة أو إجمالي"))
                continue
            }

            val resolvedBalance = computeRowBalance(
                cols = cols,
                arrearsIndex = map.arrearsIndex,
                debtIndex = map.debtIndex,
                amountIndex = map.amountIndex,
                debitAmountIndex = map.debitAmountIndex,
                creditAmountIndex = map.creditAmountIndex,
                typeIndex = map.typeIndex,
            )

            val normalizedPhone = resolveNormalizedPhone(cols, map, defaultCountryCode)
            val displayPhone = if (normalizedPhone.isNotEmpty()) "+$normalizedPhone" else ""

            val rowCurrency = if (map.currencyIndex >= 0) {
                cols.getOrNull(map.currencyIndex)?.takeIf { it.isNotEmpty() } ?: (detectedCurrency ?: defaultCurrency)
            } else {
                detectedCurrency ?: defaultCurrency
            }
            val notes = if (map.notesIndex >= 0) NormalizationUtils.cleanDisplayName(cols.getOrNull(map.notesIndex).orEmpty()) else ""

            parsed.add(
                ParsedCsvCustomer(
                    rowNumber = index + 1,
                    name = name,
                    normalizedName = NormalizationUtils.normalizeName(name),
                    phone = displayPhone,
                    normalizedPhone = normalizedPhone,
                    arrearsAmount = resolvedBalance.arrears,
                    currentDebtAmount = resolvedBalance.debt,
                    balance = resolvedBalance.balance,
                    currency = rowCurrency,
                    notes = notes,
                    debitBalance = resolvedBalance.debitBalance,
                    creditBalance = resolvedBalance.creditBalance,
                ),
            )
        }

        val deduped = markInternalDuplicates(parsed)
        return CsvParseResult(
            items = deduped,
            detectedCurrency = detectedCurrency,
            detectedSourceLabel = "تقرير أرصدة مفصّل",
            skippedMetadataRows = skippedMeta,
            invalidRows = invalidRows,
            unreadableRows = unreadable,
        )
    }

    private fun parseGenericTabularCsv(
        lines: List<String>,
        defaultCurrency: String,
        defaultCountryCode: String,
    ): CsvParseResult {
        val nonBlank = lines.mapIndexed { idx, s -> idx + 1 to s }
            .filter { (_, s) -> s.trim().isNotEmpty() }
        if (nonBlank.isEmpty()) {
            return CsvParseResult(emptyList(), null, "CSV", 0, 0)
        }

        val delimiter = detectDelimiterAcrossSample(nonBlank.take(15).map { it.second })

        var headerRowPos = -1
        var bestScore = 0
        var bestMapping: ColumnMapping? = null
        var detectedCurrency: String? = null

        val scanLimit = minOf(30, nonBlank.size)
        for (i in 0 until scanLimit) {
            val cols = splitCsvLine(nonBlank[i].second, delimiter).map { it.trim() }
            if (cols.firstOrNull()?.startsWith("العملة") == true && cols.size >= 2) {
                cols[1].takeIf { it.isNotEmpty() }?.let {
                    detectedCurrency = NormalizationUtils.cleanDisplayName(it)
                }
            }
            val sampleFollowing = nonBlank.drop(i + 1).take(15).map {
                splitCsvLine(it.second, delimiter).map(String::trim)
            }
            val candidate = detectColumnMapping(cols, sampleFollowing)
            if (candidate.hasHeader && candidate.score > bestScore) {
                bestScore = candidate.score
                headerRowPos = i
                bestMapping = candidate
            }
        }

        val mapping: ColumnMapping
        val startIndex: Int
        var skippedMeta = 0
        if (headerRowPos >= 0 && bestMapping != null) {
            mapping = bestMapping
            startIndex = headerRowPos + 1
            skippedMeta = headerRowPos + 1
        } else {
            val sampleAll = nonBlank.take(25).map {
                splitCsvLine(it.second, delimiter).map(String::trim)
            }
            mapping = inferHeaderlessColumnMapping(sampleAll)
            startIndex = 0
            skippedMeta = 0
        }

        val parsed = mutableListOf<ParsedCsvCustomer>()
        val unreadable = mutableListOf<ImportSkippedRow>()
        var invalidRows = 0

        for (i in startIndex until nonBlank.size) {
            val (lineNum, rawLine) = nonBlank[i]
            val cols = splitCsvLine(rawLine, delimiter).map { it.trim() }
            if (cols.all { it.isEmpty() }) continue

            val rawName = cols.getOrNull(mapping.nameIndex).orEmpty()
            val name = NormalizationUtils.cleanDisplayName(rawName)
            val rawSummary = cols.filter { it.isNotEmpty() }.take(4).joinToString(" | ")
            if (name.isEmpty() || numericOnlyNameRegex.matches(name)) {
                invalidRows++
                unreadable.add(ImportSkippedRow(lineNum, rawSummary, "اسم العميل مفقود أو أرقام فقط"))
                continue
            }

            if (isSummaryOrHeaderRow(name)) {
                skippedMeta++
                unreadable.add(ImportSkippedRow(lineNum, rawSummary, "صف ترويسة أو إجمالي"))
                continue
            }

            val normalizedPhone = resolveNormalizedPhone(cols, mapping, defaultCountryCode)
            val displayPhone = if (normalizedPhone.isNotEmpty()) "+$normalizedPhone" else ""

            val resolvedBalance = computeRowBalance(
                cols = cols,
                arrearsIndex = mapping.arrearsIndex,
                debtIndex = mapping.debtIndex,
                amountIndex = mapping.amountIndex,
                debitAmountIndex = mapping.debitAmountIndex,
                creditAmountIndex = mapping.creditAmountIndex,
                typeIndex = mapping.typeIndex,
            )

            val rowCurrency = if (mapping.currencyIndex >= 0) {
                cols.getOrNull(mapping.currencyIndex)?.takeIf { it.isNotEmpty() } ?: (detectedCurrency ?: defaultCurrency)
            } else {
                detectedCurrency ?: defaultCurrency
            }
            val notes = if (mapping.notesIndex >= 0) NormalizationUtils.cleanDisplayName(cols.getOrNull(mapping.notesIndex).orEmpty()) else ""

            parsed.add(
                ParsedCsvCustomer(
                    rowNumber = lineNum,
                    name = name,
                    normalizedName = NormalizationUtils.normalizeName(name),
                    phone = displayPhone,
                    normalizedPhone = normalizedPhone,
                    arrearsAmount = resolvedBalance.arrears,
                    currentDebtAmount = resolvedBalance.debt,
                    balance = resolvedBalance.balance,
                    currency = rowCurrency,
                    notes = notes,
                    debitBalance = resolvedBalance.debitBalance,
                    creditBalance = resolvedBalance.creditBalance,
                ),
            )
        }

        val deduped = markInternalDuplicates(parsed)
        return CsvParseResult(
            items = deduped,
            detectedCurrency = detectedCurrency,
            detectedSourceLabel = "ملف CSV جدولي",
            skippedMetadataRows = skippedMeta,
            invalidRows = invalidRows,
            unreadableRows = unreadable,
        )
    }

    private fun resolveNormalizedPhone(
        cols: List<String>,
        map: ColumnMapping,
        defaultCountryCode: String,
    ): String {
        for (pIdx in map.phoneIndices) {
            val cell = cols.getOrNull(pIdx)?.trim().orEmpty()
            if (cell.isEmpty()) continue
            val normalized = NormalizationUtils.normalizePhone(cell, defaultCountryCode)
            if (normalized.isNotEmpty()) return normalized
        }
        val reserved = map.reservedIndices + setOf(
            map.nameIndex,
            map.amountIndex,
            map.arrearsIndex,
            map.debtIndex,
            map.debitAmountIndex,
            map.creditAmountIndex,
            map.typeIndex,
            map.currencyIndex,
            map.notesIndex,
        )
        for (idx in cols.indices) {
            if (idx in reserved || idx in map.phoneIndices) continue
            val cell = cols[idx].trim()
            if (cell.isNotEmpty() && NormalizationUtils.looksLikePhoneNumber(cell)) {
                val normalized = NormalizationUtils.normalizePhone(cell, defaultCountryCode)
                if (normalized.isNotEmpty()) return normalized
            }
        }
        return ""
    }

    private data class ResolvedBalance(
        val arrears: Double,
        val debt: Double,
        val balance: Double,
        val debitBalance: Double,
        val creditBalance: Double,
        val hadAnyNumericCell: Boolean,
    )

    private fun computeRowBalance(
        cols: List<String>,
        arrearsIndex: Int,
        debtIndex: Int,
        amountIndex: Int,
        debitAmountIndex: Int,
        creditAmountIndex: Int,
        typeIndex: Int,
    ): ResolvedBalance {
        val arrearsParsed = if (arrearsIndex >= 0) NormalizationUtils.parseLocalizedNumber(cols.getOrNull(arrearsIndex).orEmpty()) else null
        val debtParsed = if (debtIndex >= 0) NormalizationUtils.parseLocalizedNumber(cols.getOrNull(debtIndex).orEmpty()) else null
        val explicitBalance = if (amountIndex >= 0) NormalizationUtils.parseLocalizedNumber(cols.getOrNull(amountIndex).orEmpty()) else null
        val debitVal = if (debitAmountIndex >= 0) NormalizationUtils.parseLocalizedNumber(cols.getOrNull(debitAmountIndex).orEmpty()) else null
        val creditVal = if (creditAmountIndex >= 0) NormalizationUtils.parseLocalizedNumber(cols.getOrNull(creditAmountIndex).orEmpty()) else null

        val hadNum = arrearsParsed != null || debtParsed != null || explicitBalance != null || debitVal != null || creditVal != null
        val arrears = arrearsParsed ?: 0.0
        val debt = debtParsed ?: 0.0

        val hasDualSides = (debitAmountIndex >= 0 && creditAmountIndex >= 0) &&
            (abs(debitVal ?: 0.0) > 0.004 && abs(creditVal ?: 0.0) > 0.004)

        val netFromSides = if (debitVal != null || creditVal != null) {
            abs(debitVal ?: 0.0) - abs(creditVal ?: 0.0)
        } else null

        var balance = when {
            explicitBalance != null && !hasDualSides && typeIndex < 0 &&
                netFromSides != null && explicitBalance > 0.004 && netFromSides < -0.004 &&
                abs(explicitBalance - abs(netFromSides)) < 0.01 -> netFromSides
            explicitBalance != null && !hasDualSides -> explicitBalance
            netFromSides != null -> netFromSides
            else -> arrears + debt
        }

        if (typeIndex >= 0 && !hasDualSides) {
            val typeRaw = cols.getOrNull(typeIndex).orEmpty()
            if (typeRaw.contains("له") || typeRaw.contains("دائن") || typeRaw.equals("credit", ignoreCase = true)) {
                balance = -abs(balance)
            } else if (typeRaw.contains("عليه") || typeRaw.contains("مدين") || typeRaw.equals("debit", ignoreCase = true)) {
                balance = abs(balance)
            }
        }

        val debitSide = if (debitAmountIndex >= 0 || creditAmountIndex >= 0) {
            abs(debitVal ?: 0.0)
        } else if (balance > 0.004) {
            balance
        } else {
            0.0
        }
        val creditSide = if (debitAmountIndex >= 0 || creditAmountIndex >= 0) {
            abs(creditVal ?: 0.0)
        } else if (balance < -0.004) {
            abs(balance)
        } else {
            0.0
        }

        return ResolvedBalance(
            arrears = arrears,
            debt = debt,
            balance = balance,
            debitBalance = debitSide,
            creditBalance = creditSide,
            hadAnyNumericCell = hadNum,
        )
    }

    private fun isSummaryOrHeaderRow(name: String): Boolean {
        val norm = normalizeHeaderToken(name)
        return norm == "العميل" || norm == "الاسم" || norm == "اسم العميل" ||
            norm == "الرصيد الحالي" || norm == "الرصيد" || norm == "المبلغ" ||
            norm == "الاجمالي" || norm == "المجموع" || norm == "الاجمالي العام" ||
            norm == "الاجمالي الكلي" || norm == "المجموع الكلي" ||
            norm == "الرصيد الاجمالي" || norm.startsWith("الرصيد الاجمالي") ||
            norm == "المتاخرات الماليه" || norm == "الذمه الماليه" ||
            norm == "total" || norm == "grand total" || norm == "subtotal" ||
            norm.startsWith("اجمالي ال") || norm.startsWith("اجمالي المبالغ") ||
            norm.startsWith("مجموع ال") ||
            name.startsWith("القائم بالطباعة")
    }

    fun markInternalDuplicates(items: List<ParsedCsvCustomer>): List<ParsedCsvCustomer> {
        val seenNames = HashSet<String>()
        val seenPhones = HashSet<String>()
        return items.map { item ->
            val reason = when {
                !seenNames.add(item.normalizedName) -> DuplicateReason.DUPLICATE_NAME_IN_FILE
                item.normalizedPhone.isNotEmpty() && !seenPhones.add(item.normalizedPhone) ->
                    DuplicateReason.DUPLICATE_PHONE_IN_FILE
                else -> DuplicateReason.NONE
            }
            val matchDetail = when (reason) {
                DuplicateReason.DUPLICATE_NAME_IN_FILE -> "تكرار بنفس الاسم داخل الملف"
                DuplicateReason.DUPLICATE_PHONE_IN_FILE -> "تكرار بنفس رقم الهاتف داخل الملف"
                else -> ""
            }
            item.copy(
                duplicateReason = reason,
                matchReasonDetail = matchDetail,
                selectedForImport = reason == DuplicateReason.NONE,
            )
        }
    }

    private data class ColumnMapping(
        val hasHeader: Boolean,
        val score: Int,
        val nameIndex: Int,
        val phoneIndices: List<Int>,
        val reservedIndices: Set<Int>,
        val amountIndex: Int,
        val arrearsIndex: Int,
        val debtIndex: Int,
        val debitAmountIndex: Int = -1,
        val creditAmountIndex: Int = -1,
        val typeIndex: Int,
        val currencyIndex: Int,
        val notesIndex: Int,
    )

    private fun normalizeHeaderToken(raw: String): String {
        return NormalizationUtils.normalizeName(raw)
            .replace("ة", "ه")
            .replace(":", "")
            .replace("_", " ")
            .trim()
    }

    private fun detectColumnMapping(
        headers: List<String>,
        sampleRows: List<List<String>> = emptyList(),
    ): ColumnMapping {
        var nameIdx = -1
        val mobilePhoneIndices = mutableListOf<Int>()
        val regularPhoneIndices = mutableListOf<Int>()
        val ambiguousNumberIndices = mutableListOf<Int>()
        val reservedIdCols = mutableSetOf<Int>()
        var amountIdx = -1
        var arrearsIdx = -1
        var debtIdx = -1
        var debitAmountIdx = -1
        var creditAmountIdx = -1
        var typeIdx = -1
        var currencyIdx = -1
        var notesIdx = -1
        var score = 0

        headers.forEachIndexed { idx, raw ->
            val h = normalizeHeaderToken(raw)
            if (h.isEmpty()) return@forEachIndexed
            when {
                h == "م" || h == "#" || h == "ت" || h == "no" || h == "no." || h == "sr" ||
                    h == "s/n" || h == "seq" || h == "رمز" || h == "الرمز" ||
                    (h.contains("حساب") && !h.contains("اسم") && !h.contains("نوع") &&
                        !h.contains("حاله") && !h.contains("رصيد") && !h.contains("مبلغ")) ||
                    h.contains("فاتور") ||
                    h.contains("تسلسل") || h.contains("مسلسل") || h.contains("قيد") ||
                    h.contains("مرجع") || h == "كود" || h.startsWith("كود ") ||
                    h == "المعرف" || h == "id" || h == "code" || h == "acct" || h == "account" -> {
                    reservedIdCols.add(idx)
                }
                h.contains("جوال") || h.contains("موبايل") || h.contains("مبايل") ||
                    h.contains("واتس") || h.contains("mobile") || h == "mob" ||
                    h.contains("whatsapp") || h == "wa" || h.contains("cell") -> {
                    mobilePhoneIndices.add(idx)
                    score++
                }
                h.contains("هاتف") || h.contains("تلفون") || h.contains("تليفون") ||
                    h.contains("نقال") || h.contains("خلوي") || h.contains("تواصل") ||
                    h == "الاتصال" || h.contains("اتصال") ||
                    h.contains("phone") || h.contains("tel") || h.contains("contact") -> {
                    regularPhoneIndices.add(idx)
                    score++
                }
                h == "الرقم" || h == "رقم" || h == "رقم العميل" || h == "number" || h == "num" -> {
                    ambiguousNumberIndices.add(idx)
                    reservedIdCols.add(idx)
                }
                nameIdx < 0 && (
                    h.contains("اسم") || h == "العميل" || h == "عميل" || h == "الزبون" || h == "زبون" ||
                        h == "المورد" || h == "الشركه" || h == "الجهه" ||
                        (h.contains("عميل") && !h.contains("رقم")) ||
                        (h.contains("زبون") && !h.contains("رقم")) ||
                        h == "name" || h.contains("customer") || h.contains("client") || h.contains("party")
                    ) -> {
                    nameIdx = idx
                    score++
                }
                arrearsIdx < 0 && (h.contains("متاخر") || h.contains("متآخر") || h.contains("arrears") || h.contains("overdue")) -> {
                    arrearsIdx = idx
                    score++
                }
                debtIdx < 0 && (h.contains("ذمه") || h.contains("مديوني") || h.contains("debt")) -> {
                    debtIdx = idx
                    score++
                }
                debitAmountIdx < 0 && !h.contains("نوع") && !h.contains("حاله") && (
                    h == "مدين" || h == "المدين" || h == "عليه" || h == "سحب" ||
                        h == "debit" || h == "dr" || h.contains("رصيد مدين")
                    ) -> {
                    debitAmountIdx = idx
                    score++
                }
                creditAmountIdx < 0 && !h.contains("نوع") && !h.contains("حاله") && (
                    h == "دائن" || h == "الدائن" || h == "له" || h == "سداد" ||
                        h == "credit" || h == "cr" || h.contains("رصيد دائن")
                    ) -> {
                    creditAmountIdx = idx
                    score++
                }
                amountIdx < 0 && (
                    h.contains("مبلغ") || h.contains("رصيد") || h.contains("اجمالي") ||
                        h.contains("مستحق") || h.contains("متبقي") || h.contains("باقي") ||
                        h.contains("صافي") || h.contains("amount") || h.contains("balance") ||
                        h.contains("total") || h.contains("due")
                    ) -> {
                    amountIdx = idx
                    score++
                }
                typeIdx < 0 && (h.contains("نوع") || h.contains("حاله") || h == "type" || h == "status" || h == "direction") -> {
                    typeIdx = idx
                    score++
                }
                currencyIdx < 0 && (h.contains("عمله") || h.contains("currency")) -> {
                    currencyIdx = idx
                    score++
                }
                notesIdx < 0 && (h.contains("ملاحظ") || h.contains("بيان") || h.contains("عنوان") || h.contains("وصف") || h.contains("note") || h.contains("address")) -> {
                    notesIdx = idx
                    score++
                }
            }
        }

        val resolvedPhoneIndices = mutableListOf<Int>()
        resolvedPhoneIndices.addAll(mobilePhoneIndices)
        resolvedPhoneIndices.addAll(regularPhoneIndices)

        if (resolvedPhoneIndices.isEmpty() && ambiguousNumberIndices.isNotEmpty()) {
            for (candIdx in ambiguousNumberIndices) {
                val values = sampleRows.mapNotNull { r -> r.getOrNull(candIdx)?.trim()?.takeIf { it.isNotEmpty() } }
                if (values.isNotEmpty()) {
                    val phoneLikeCount = values.count { NormalizationUtils.looksLikePhoneNumber(it) }
                    if (phoneLikeCount * 10 >= values.size * 4) {
                        resolvedPhoneIndices.add(candIdx)
                        reservedIdCols.remove(candIdx)
                        score++
                    }
                } else {
                    resolvedPhoneIndices.add(candIdx)
                    reservedIdCols.remove(candIdx)
                    score++
                }
            }
        }

        val hasHeader = nameIdx >= 0 || resolvedPhoneIndices.isNotEmpty() ||
            amountIdx >= 0 || arrearsIdx >= 0 || debtIdx >= 0 ||
            debitAmountIdx >= 0 || creditAmountIdx >= 0
        if (!hasHeader) {
            return inferHeaderlessColumnMapping(listOf(headers) + sampleRows)
        } else if (nameIdx < 0) {
            nameIdx = 0
        }

        return ColumnMapping(
            hasHeader = true,
            score = score,
            nameIndex = nameIdx,
            phoneIndices = resolvedPhoneIndices.distinct(),
            reservedIndices = reservedIdCols,
            amountIndex = amountIdx,
            arrearsIndex = arrearsIdx,
            debtIndex = debtIdx,
            debitAmountIndex = debitAmountIdx,
            creditAmountIndex = creditAmountIdx,
            typeIndex = typeIdx,
            currencyIndex = currencyIdx,
            notesIndex = notesIdx,
        )
    }

    private fun inferHeaderlessColumnMapping(sampleRows: List<List<String>>): ColumnMapping {
        val maxCols = sampleRows.maxOfOrNull { it.size } ?: 0
        if (maxCols == 0) {
            return ColumnMapping(false, 0, 0, emptyList(), emptySet(), -1, -1, -1, -1, -1, -1, -1, -1)
        }

        val phoneIndices = mutableListOf<Int>()
        val reservedCols = mutableSetOf<Int>()
        val textCols = mutableListOf<Pair<Int, Int>>()
        val numericCols = mutableListOf<Int>()
        var typeIdx = -1

        for (colIdx in 0 until maxCols) {
            val vals = sampleRows.mapNotNull { row -> row.getOrNull(colIdx)?.trim()?.takeIf { it.isNotEmpty() } }
            if (vals.isEmpty()) continue

            val phoneHits = vals.count { NormalizationUtils.looksLikePhoneNumber(it) }
            val typeHits = vals.count { v ->
                v == "له" || v == "عليه" || v == "دائن" || v == "مدين" ||
                    v.equals("debit", ignoreCase = true) || v.equals("credit", ignoreCase = true)
            }
            val letterHits = vals.count { v ->
                v.any { it.isLetter() } && !numericOnlyNameRegex.matches(v)
            }
            val numHits = vals.count { v ->
                NormalizationUtils.parseLocalizedNumber(v) != null && v.none { it.isLetter() }
            }

            when {
                phoneHits * 2 >= vals.size && phoneHits >= 1 -> phoneIndices.add(colIdx)
                typeHits * 2 >= vals.size && typeHits >= 1 && typeIdx < 0 -> typeIdx = colIdx
                letterHits * 2 >= vals.size && letterHits >= 1 -> textCols.add(colIdx to letterHits)
                numHits * 2 >= vals.size && numHits >= 1 -> numericCols.add(colIdx)
            }
        }

        val parsedNumsByCol = numericCols.associateWith { colIdx ->
            sampleRows.mapNotNull { r ->
                r.getOrNull(colIdx)?.trim()?.let { NormalizationUtils.parseLocalizedNumber(it) }
            }
        }
        val filteredAmountCols = numericCols.filter { colIdx ->
            val nums = parsedNumsByCol[colIdx].orEmpty()
            val intSeq = sampleRows.mapNotNull { r ->
                r.getOrNull(colIdx)?.trim()?.takeIf { it.isNotEmpty() && it.all(Char::isDigit) }?.toIntOrNull()
            }
            val isSerialSeq = (nums.size >= 3 &&
                nums.zipWithNext().all { (a, b) -> abs((b - a) - 1.0) < 0.001 } &&
                nums.all { it >= 1.0 && it <= 1000.0 && it == kotlin.math.floor(it) }) ||
                (intSeq.size >= 3 &&
                    intSeq.zipWithNext().all { (a, b) -> b - a == 1 } &&
                    intSeq.all { it in 1..1000 })
            if (isSerialSeq) {
                reservedCols.add(colIdx)
                false
            } else {
                true
            }
        }

        val nameIdx = textCols.maxByOrNull { it.second }?.first ?: 0
        val notesIdx = textCols.firstOrNull { it.first != nameIdx }?.first ?: -1

        var arrearsIdx = -1
        var debtIdx = -1
        var amountIdx = -1
        when (filteredAmountCols.size) {
            1 -> amountIdx = filteredAmountCols[0]
            2 -> amountIdx = filteredAmountCols.last()
            in 3..Int.MAX_VALUE -> {
                arrearsIdx = filteredAmountCols[0]
                debtIdx = filteredAmountCols[1]
                amountIdx = filteredAmountCols.last()
            }
        }

        return ColumnMapping(
            hasHeader = false,
            score = 0,
            nameIndex = nameIdx,
            phoneIndices = phoneIndices,
            reservedIndices = reservedCols,
            amountIndex = amountIdx,
            arrearsIndex = arrearsIdx,
            debtIndex = debtIdx,
            debitAmountIndex = -1,
            creditAmountIndex = -1,
            typeIndex = typeIdx,
            currencyIndex = -1,
            notesIndex = notesIdx,
        )
    }

    private fun detectDelimiterAcrossSample(sampleLines: List<String>): Char {
        var bestDelim = ','
        var bestScore = 0
        for (delim in charArrayOf(';', '\t', '|', ',')) {
            val counts = sampleLines.map { it.count { ch -> ch == delim } }.filter { it > 0 }
            val score = counts.size * 100 + counts.sum()
            if (counts.isNotEmpty() && score > bestScore) {
                bestScore = score
                bestDelim = delim
            }
        }
        return bestDelim
    }

    private fun splitCsvLine(line: String, delimiter: Char): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        current.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == delimiter && !inQuotes -> {
                    result.add(current.toString())
                    current.clear()
                }
                else -> current.append(ch)
            }
            i++
        }
        result.add(current.toString())
        return result
    }

    private fun readAllBytes(inputStream: InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (true) {
            val read = inputStream.read(buf)
            if (read <= 0) break
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }

    private fun decodeTextSmart(bytes: ByteArray): String {
        if (bytes.size >= 2) {
            if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
                return String(bytes, 2, bytes.size - 2, StandardCharsets.UTF_16LE)
            }
            if (bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
                return String(bytes, 2, bytes.size - 2, StandardCharsets.UTF_16BE)
            }
        }
        val offset = if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()
        ) 3 else 0

        val decoder = StandardCharsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)

        return try {
            decoder.decode(ByteBuffer.wrap(bytes, offset, bytes.size - offset)).toString()
        } catch (_: Exception) {
            runCatching {
                String(bytes, offset, bytes.size - offset, Charset.forName("windows-1256"))
            }.getOrElse {
                String(bytes, offset, bytes.size - offset, StandardCharsets.UTF_8)
            }
        }
    }
}
