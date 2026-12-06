package com.rasid.balances.util

enum class ColumnRole(val label: String) {
    IGNORE("تجاهل"),
    NAME("اسم العميل"),
    PHONE("رقم الهاتف / جوال"),
    BALANCE("الرصيد الصافي"),
    DEBIT("عليه (مدين)"),
    CREDIT("له (دائن)"),
    ARREARS("المتأخرات المالية"),
    DEBT("الذمة المالية"),
    DIRECTION_TYPE("الحالة (عليه/له)"),
    CURRENCY("العملة"),
    NOTES("ملاحظات / بيان"),
}

data class RawTableRow(
    val rowNumber: Int,
    val cells: List<String>,
)

data class RawTableSheet(
    val sheetName: String,
    val headerRowIndex: Int,
    val rows: List<RawTableRow>,
    val columnCount: Int,
    val detectedCurrency: String? = null,
    val suggestedMapping: Map<Int, ColumnRole> = emptyMap(),
)

data class ImportSkippedRow(
    val rowNumber: Int,
    val rawSummary: String,
    val reason: String,
)

data class RawTabularWorkbook(
    val sourceType: SupportedImportType,
    val sourceLabel: String,
    val fileHashSha256: String,
    val sheets: List<RawTableSheet>,
)
