package com.rasid.balances.util

import java.io.ByteArrayOutputStream
import java.io.InputStream

enum class SupportedImportType {
    CSV,
    EXCEL,
    PDF,
}

sealed interface ImportParseOutcome {
    data class Success(
        val type: SupportedImportType,
        val parseResult: CsvParseResult,
        val fileHashSha256: String = "",
        val workbook: RawTabularWorkbook? = null,
    ) : ImportParseOutcome

    data class UnsupportedOrInvalid(val errorMessage: String) : ImportParseOutcome
}

/**
 * Validates and routes imported files across CSV, Excel (.xlsx / .xls), and readable PDF,
 * computing a SHA-256 fingerprint for duplicate-import detection and producing a RawTabularWorkbook
 * for pre-comparison inspection & column mapping.
 */
object ImportFileRouter {

    private val csvExtensions = setOf("csv")
    private val excelExtensions = setOf("xlsx", "xls")
    private val pdfExtensions = setOf("pdf")

    private val csvMimeTypes = setOf(
        "text/csv",
        "text/comma-separated-values",
        "application/csv",
        "application/x-csv",
        "text/x-csv",
        "text/x-comma-separated-values",
    )

    private val excelMimeTypes = setOf(
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "application/vnd.ms-excel",
        "application/msexcel",
        "application/x-msexcel",
        "application/xls",
        "application/xlsx",
    )

    private val ambiguousMimes = setOf(
        "application/vnd.ms-excel",
        "text/plain",
        "application/octet-stream",
    )

    private const val MAX_IMPORT_BYTES = 25 * 1024 * 1024

    fun parseAndValidateStream(
        inputStream: InputStream,
        fileName: String?,
        mimeType: String?,
        defaultCurrency: String,
        defaultCountryCode: String,
    ): ImportParseOutcome {
        val bytes = readAllBytesCapped(inputStream)
            ?: return ImportParseOutcome.UnsupportedOrInvalid("حجم الملف يتجاوز الحد المسموح (25 م.ب)")
        return parseAndValidateBytes(
            bytes = bytes,
            fileName = fileName,
            mimeType = mimeType,
            defaultCurrency = defaultCurrency,
            defaultCountryCode = defaultCountryCode,
        )
    }

    fun parseAndValidateBytes(
        bytes: ByteArray,
        fileName: String?,
        mimeType: String?,
        defaultCurrency: String,
        defaultCountryCode: String,
    ): ImportParseOutcome {
        if (bytes.isEmpty()) {
            return ImportParseOutcome.UnsupportedOrInvalid("الملف فارغ")
        }

        val ext = extractExtension(fileName)
        val normMime = mimeType?.lowercase()?.substringBefore(';')?.trim().orEmpty()
        val hasPdfMagic = PdfCustomerParser.isPdfSignature(bytes)
        val hasZipMagic = ExcelParser.isZipSignature(bytes)
        val hasOle2Magic = ExcelParser.isOle2Signature(bytes)
        val fileHash = BackupManager.sha256Hex(bytes)

        // Reject known image/executable/archive binaries immediately
        if (!hasPdfMagic && !hasZipMagic && !hasOle2Magic && hasDisallowedImageOrExecMagic(bytes)) {
            return ImportParseOutcome.UnsupportedOrInvalid(
                "نوع الملف غير مدعوم — يُسمح بملفات CSV أو Excel (.xlsx/.xls) أو PDF القابلة للقراءة",
            )
        }

        // 1. PDF path
        if (hasPdfMagic || ext in pdfExtensions || normMime == "application/pdf") {
            if (!hasPdfMagic) {
                return ImportParseOutcome.UnsupportedOrInvalid("ملف PDF تالف أو غير صالح")
            }
            return try {
                val res = PdfCustomerParser.parseBytes(bytes, defaultCurrency, defaultCountryCode)
                val wb = PdfCustomerParser.extractRawWorkbook(bytes, fileHash, defaultCurrency, defaultCountryCode)
                ImportParseOutcome.Success(
                    type = SupportedImportType.PDF,
                    parseResult = res,
                    fileHashSha256 = fileHash,
                    workbook = wb,
                )
            } catch (e: PdfEncryptedException) {
                ImportParseOutcome.UnsupportedOrInvalid(e.message ?: "ملف PDF محمي بكلمة مرور")
            } catch (e: PdfNotReadableException) {
                ImportParseOutcome.UnsupportedOrInvalid(e.message ?: "ملف PDF غير قابل للقراءة")
            } catch (e: Exception) {
                ImportParseOutcome.UnsupportedOrInvalid(
                    "تعذر قراءة ملف PDF: ${e.localizedMessage ?: "صيغة غير مدعومة"}",
                )
            }
        }

        // 2. Excel (.xlsx / .xls) path
        val looksLikeExcelText = !hasZipMagic && !hasOle2Magic && (ext in excelExtensions) && looksLikeXmlOrHtmlExcel(bytes)
        if (hasZipMagic || hasOle2Magic || ext in excelExtensions || (normMime in excelMimeTypes && ext != "csv")) {
            if (ext != null && ext !in excelExtensions && ext !in csvExtensions) {
                return ImportParseOutcome.UnsupportedOrInvalid(
                    "نوع الملف غير مدعوم (.$ext) — يُسمح بملفات CSV أو Excel أو PDF فقط",
                )
            }
            if (!hasZipMagic && !hasOle2Magic && !looksLikeExcelText) {
                if (ext == "xls" || ext == "xlsx") {
                    // Some exported .xls files are UTF-8 CSV/TSV renamed with .xls extension
                    if (!looksLikeBinaryText(bytes) && containsCsvDelimiters(bytes)) {
                        val wb = CsvParser.extractRawWorkbook(bytes, fileHash)
                        val firstSheet = wb.sheets.firstOrNull()
                        val res = if (firstSheet != null) {
                            CsvParser.evaluateRawSheetWithMapping(
                                sheet = firstSheet,
                                headerRowIndex = firstSheet.headerRowIndex,
                                roleMap = firstSheet.suggestedMapping,
                                sourceLabel = "ملف جدولي ($ext)",
                                defaultCurrency = defaultCurrency,
                                defaultCountryCode = defaultCountryCode,
                            )
                        } else {
                            CsvParser.parseBytes(bytes, defaultCurrency, defaultCountryCode)
                        }
                        return ImportParseOutcome.Success(SupportedImportType.EXCEL, res, fileHash, wb)
                    }
                    return ImportParseOutcome.UnsupportedOrInvalid("ملف Excel تالف أو غير صالح")
                }
                return ImportParseOutcome.UnsupportedOrInvalid("نوع الملف غير مدعوم — يُسمح بملفات CSV أو Excel أو PDF")
            }

            return try {
                val wb = ExcelParser.extractRawSheets(bytes, fileHash)
                val firstSheet = wb.sheets.firstOrNull()
                    ?: throw ExcelParseException("لا توجد أوراق صالحة داخل ملف Excel")
                val res = CsvParser.evaluateRawSheetWithMapping(
                    sheet = firstSheet,
                    headerRowIndex = firstSheet.headerRowIndex,
                    roleMap = firstSheet.suggestedMapping,
                    sourceLabel = wb.sourceLabel,
                    defaultCurrency = defaultCurrency,
                    defaultCountryCode = defaultCountryCode,
                )
                ImportParseOutcome.Success(
                    type = SupportedImportType.EXCEL,
                    parseResult = res,
                    fileHashSha256 = fileHash,
                    workbook = wb,
                )
            } catch (e: ExcelParseException) {
                ImportParseOutcome.UnsupportedOrInvalid(e.message ?: "تعذر قراءة ملف Excel")
            } catch (e: Exception) {
                ImportParseOutcome.UnsupportedOrInvalid("تعذر قراءة ملف Excel: ${e.localizedMessage ?: "صيغة غير مدعومة"}")
            }
        }

        // 3. Reject explicit unsupported extensions (e.g. .txt, .docx, .jpg, .json)
        if (ext != null && ext !in csvExtensions) {
            return ImportParseOutcome.UnsupportedOrInvalid(
                "يُسمح فقط باستيراد ملفات CSV أو Excel (.xlsx/.xls) أو PDF (المختار: .$ext)",
            )
        }

        val isCsvMime = normMime in csvMimeTypes
        val isAmbiguousMime = normMime.isEmpty() || normMime in ambiguousMimes
        if (!isCsvMime && !isAmbiguousMime) {
            return ImportParseOutcome.UnsupportedOrInvalid(
                "نوع الملف غير مدعوم — يُسمح بملفات CSV أو Excel أو PDF فقط",
            )
        }

        if (looksLikeBinaryText(bytes)) {
            return ImportParseOutcome.UnsupportedOrInvalid("المحتوى ليس ملف CSV نصياً صالحاً")
        }

        if (ext == null && !isCsvMime && !containsCsvDelimiters(bytes)) {
            return ImportParseOutcome.UnsupportedOrInvalid(
                "نوع الملف غير مؤكد — يرجى اختيار ملف بامتداد .csv أو .xlsx أو .xls أو .pdf",
            )
        }

        val workbook = CsvParser.extractRawWorkbook(bytes, fileHash)
        val csvResult = CsvParser.parseBytes(bytes, defaultCurrency, defaultCountryCode)
        return ImportParseOutcome.Success(
            type = SupportedImportType.CSV,
            parseResult = csvResult,
            fileHashSha256 = fileHash,
            workbook = workbook,
        )
    }

    private fun extractExtension(fileName: String?): String? {
        if (fileName.isNullOrBlank()) return null
        val base = fileName.substringAfterLast('/').substringAfterLast('\\').trim()
        val dotIdx = base.lastIndexOf('.')
        if (dotIdx <= 0 || dotIdx >= base.length - 1) return null
        return base.substring(dotIdx + 1).lowercase()
    }

    private fun looksLikeXmlOrHtmlExcel(bytes: ByteArray): Boolean {
        val sample = String(bytes, 0, minOf(bytes.size, 2048), Charsets.UTF_8).lowercase()
        return sample.contains("<workbook") ||
            sample.contains("schemas-microsoft-com:office:spreadsheet") ||
            (sample.contains("<table") && sample.contains("<tr"))
    }

    private fun hasDisallowedImageOrExecMagic(bytes: ByteArray): Boolean {
        if (bytes.size >= 4) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            val b2 = bytes[2].toInt() and 0xFF
            val b3 = bytes[3].toInt() and 0xFF
            if (b0 == 0x89 && b1 == 0x50 && b2 == 0x4E && b3 == 0x47) return true // PNG
            if (b0 == 0xFF && b1 == 0xD8 && b2 == 0xFF) return true // JPEG
            if (b0 == 0x47 && b1 == 0x49 && b2 == 0x46 && b3 == 0x38) return true // GIF
            if (b0 == 0x7F && b1 == 0x45 && b2 == 0x4C && b3 == 0x46) return true // ELF
            if (b0 == 0x52 && b1 == 0x61 && b2 == 0x72 && b3 == 0x21) return true // RAR
            if (b0 == 0x1F && b1 == 0x8B) return true // GZIP
            if (b0 == 0x37 && b1 == 0x7A && b2 == 0xBC && b3 == 0xAF) return true // 7z
        }
        return false
    }

    private fun looksLikeBinaryText(bytes: ByteArray): Boolean {
        if (bytes.size >= 2) {
            if ((bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) ||
                (bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte())
            ) {
                return false
            }
        }
        val checkLen = minOf(bytes.size, 4096)
        var controlCount = 0
        for (i in 0 until checkLen) {
            val v = bytes[i].toInt() and 0xFF
            if (v == 0) return true
            if (v < 0x09 || (v in 0x0E..0x1F)) controlCount++
        }
        return controlCount > checkLen / 10
    }

    private fun containsCsvDelimiters(bytes: ByteArray): Boolean {
        val sample = String(bytes, 0, minOf(bytes.size, 2048), Charsets.UTF_8)
        return sample.contains(';') || sample.contains(',') || sample.contains('\t')
    }

    private fun readAllBytesCapped(inputStream: InputStream): ByteArray? {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val r = inputStream.read(buf)
            if (r <= 0) break
            total += r
            if (total > MAX_IMPORT_BYTES) return null
            out.write(buf, 0, r)
        }
        return out.toByteArray()
    }
}
