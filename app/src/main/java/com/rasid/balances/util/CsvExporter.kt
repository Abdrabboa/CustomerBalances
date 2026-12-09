package com.rasid.balances.util

import android.content.Context
import com.rasid.balances.data.local.CustomerEntity
import java.io.File
import java.math.BigDecimal
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CsvExporter {

    fun exportToCacheFile(context: Context, customers: List<CustomerEntity>): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val outFile = File(dir, "customer_balances_$stamp.csv")
        outFile.writeText(buildCsvContent(customers), StandardCharsets.UTF_8)
        return outFile
    }

    fun buildCsvContent(customers: List<CustomerEntity>): String {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.appendLine("الاسم,رقم الهاتف,المتأخرات المالية,الذمة المالية,الرصيد الحالي,الحالة,العملة,ملاحظات")
        for (c in customers) {
            val row = listOf(
                escapeCsv(c.name),
                escapeCsv(c.phone),
                formatPlainCsvNumber(c.arrearsAmount),
                formatPlainCsvNumber(c.currentDebtAmount),
                formatPlainCsvNumber(c.balance),
                escapeCsv(NormalizationUtils.directionLabel(c.balance)),
                escapeCsv(c.currency),
                escapeCsv(c.notes),
            ).joinToString(",")
            sb.appendLine(row)
        }
        return sb.toString()
    }

    fun formatPlainCsvNumber(value: Double): String {
        if (!value.isFinite() || kotlin.math.abs(value) < 0.0001) return "0"
        val bd = BigDecimal.valueOf(value).stripTrailingZeros()
        val plain = bd.toPlainString()
        return if (plain == "-0") "0" else plain
    }

    private fun escapeCsv(value: String): String {
        val needsQuote = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains(';')
        return if (needsQuote) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }
    }
}
