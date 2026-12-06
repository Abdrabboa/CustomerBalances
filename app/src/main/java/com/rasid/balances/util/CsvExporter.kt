package com.rasid.balances.util

import android.content.Context
import com.rasid.balances.data.local.CustomerEntity
import java.io.File
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CsvExporter {

    fun exportToCacheFile(context: Context, customers: List<CustomerEntity>): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val outFile = File(dir, "customer_balances_$stamp.csv")
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.appendLine("الاسم,رقم الهاتف,المتأخرات المالية,الذمة المالية,الرصيد الحالي,الحالة,العملة,ملاحظات")
        for (c in customers) {
            val row = listOf(
                escapeCsv(c.name),
                escapeCsv(c.phone),
                c.arrearsAmount.toString(),
                c.currentDebtAmount.toString(),
                c.balance.toString(),
                escapeCsv(NormalizationUtils.directionLabel(c.balance)),
                escapeCsv(c.currency),
                escapeCsv(c.notes),
            ).joinToString(",")
            sb.appendLine(row)
        }
        outFile.writeText(sb.toString(), StandardCharsets.UTF_8)
        return outFile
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
