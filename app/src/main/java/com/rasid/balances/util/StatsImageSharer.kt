package com.rasid.balances.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.rasid.balances.R
import com.rasid.balances.ui.viewmodel.CustomersStats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs

/**
 * Renders a high-resolution, cohesive Arabic RTL PNG card snapshot of ONLY:
 * 1) Top Net Balance card ("صافي الرصيد")
 * 2) Distribution card ("توزيع الرصيد")
 * 3) The 4 KPI cards below it
 * and launches Android's share sheet with a short promotional caption for "حوّل".
 */
object StatsImageSharer {

    private const val WIDTH_PX = 1080
    private const val PAD_PX = 48f
    private const val CARD_GAP = 28f

    suspend fun shareStatisticsSnapshot(
        context: Context,
        stats: CustomersStats,
        currency: String,
        businessName: String,
        isDark: Boolean,
    ): Result<File> = runCatching {
        val file = withContext(Dispatchers.IO) {
            val regularFont = ResourcesCompat.getFont(context, R.font.thmanyahsans_regular) ?: Typeface.DEFAULT
            val boldFont = ResourcesCompat.getFont(context, R.font.thmanyahsans_bold) ?: Typeface.DEFAULT_BOLD
            val blackFont = ResourcesCompat.getFont(context, R.font.thmanyahsans_black) ?: boldFont

            val totalVolume = (stats.totalReceivable + stats.totalPayable).coerceAtLeast(0.0)
            val debitPct = if (totalVolume > 0.0) ((stats.totalReceivable / totalVolume) * 100.0).toInt().coerceIn(0, 100) else 0
            val creditPct = if (totalVolume > 0.0) (100 - debitPct).coerceIn(0, 100) else 0
            val overduePct = if (stats.totalReceivable > 0.0) {
                ((stats.overdueTotalAmount / stats.totalReceivable) * 100.0).toInt().coerceIn(0, 100)
            } else 0
            val hasOverdue = stats.overdueCount > 0

            val heroHeight = 290f
            val distHeight = if (hasOverdue) 690f else 610f
            val kpiRowHeight = 205f
            val footerHeight = 90f
            val totalHeight = (PAD_PX + heroHeight + CARD_GAP + distHeight + CARD_GAP + kpiRowHeight + 22f + kpiRowHeight + footerHeight + PAD_PX).toInt()

            val bitmap = Bitmap.createBitmap(WIDTH_PX, totalHeight, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)

            val bgColor = if (isDark) 0xFF101318.toInt() else 0xFFF5F6F8.toInt()
            val cardBg = if (isDark) 0xFF181C24.toInt() else 0xFFFFFFFF.toInt()
            val subBg = if (isDark) 0xFF222834.toInt() else 0xFFEEF1F6.toInt()
            val borderColor = if (isDark) 0xFF2B3241.toInt() else 0xFFE3E7F0.toInt()
            val textPrimary = if (isDark) 0xFFF2F4F8.toInt() else 0xFF20242D.toInt()
            val textSecondary = if (isDark) 0xFFA9B2C2.toInt() else 0xFF5C6474.toInt()

            val primaryColor = if (isDark) 0xFF569BFF.toInt() else 0xFF2878EA.toInt()
            val oweColor = if (isDark) 0xFFFF6E7F.toInt() else 0xFFD9485A.toInt()
            val owedToColor = if (isDark) 0xFF2FD096.toInt() else 0xFF15966A.toInt()
            val warnColor = if (isDark) 0xFFE9B34D.toInt() else 0xFF9F6E14.toInt()

            val oweBg = if (isDark) 0x2EFF6E7F else 0x1CD9485A
            val owedToBg = if (isDark) 0x2E2FD096 else 0x1C15966A
            val warnBg = if (isDark) 0x2EE9B34D else 0x24D49A32

            canvas.drawColor(bgColor)

            val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2f
                color = borderColor
            }

            fun drawRtlText(
                text: String,
                left: Float,
                top: Float,
                width: Float,
                sizePx: Float,
                color: Int,
                typeface: Typeface,
                align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL,
                fitSingleLine: Boolean = false,
            ) {
                var effectiveSize = sizePx
                val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.color = color
                    this.textSize = effectiveSize
                    this.typeface = typeface
                }
                if (fitSingleLine) {
                    while (effectiveSize > 26f && tp.measureText(text) > width) {
                        effectiveSize -= 3f
                        tp.textSize = effectiveSize
                    }
                }
                val layout = StaticLayout.Builder.obtain(text, 0, text.length, tp, width.toInt().coerceAtLeast(10))
                    .setAlignment(align)
                    .setTextDirection(TextDirectionHeuristics.RTL)
                    .setMaxLines(if (fitSingleLine) 1 else 2)
                    .build()
                canvas.save()
                canvas.translate(left, top)
                layout.draw(canvas)
                canvas.restore()
            }

            val contentW = WIDTH_PX - PAD_PX * 2
            var curY = PAD_PX

            // 1. Top Hero Card ("صافي الرصيد")
            val heroRect = RectF(PAD_PX, curY, PAD_PX + contentW, curY + heroHeight)
            val heroPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    heroRect.left,
                    heroRect.top,
                    heroRect.right,
                    heroRect.bottom,
                    if (isDark) 0xFF1A202F.toInt() else 0xFF121620.toInt(),
                    if (isDark) 0xFF252D40.toInt() else 0xFF1E2434.toInt(),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRoundRect(heroRect, 48f, 48f, heroPaint)

            val isZero = abs(stats.netBalance) < 0.005
            val netPositive = stats.netBalance >= -0.004
            val netSubtitle = when {
                isZero -> "صافي الرصيد (متوازن)"
                netPositive -> "صافي الرصيد (مستحق لنا)"
                else -> "صافي الرصيد (مستحق علينا)"
            }
            val titleBrand = businessName.trim().ifEmpty { "حوّل" }
            drawRtlText(titleBrand, PAD_PX + 42f, curY + 34f, contentW - 84f, 30f, 0xFFB8C4D9.toInt(), boldFont)
            drawRtlText(netSubtitle, PAD_PX + 42f, curY + 84f, contentW - 84f, 32f, 0xFFD4DEEE.toInt(), regularFont)
            val pillRect = RectF(PAD_PX + 42f, curY + 150f, PAD_PX + 230f, curY + 216f)
            val pillBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x2EFFFFFF }
            canvas.drawRoundRect(pillRect, 36f, 36f, pillBg)
            drawRtlText("${stats.currencyCustomerCount} عميل", pillRect.left + 8f, pillRect.top + 13f, pillRect.width() - 16f, 28f, 0xFFFFFFFF.toInt(), boldFont, Layout.Alignment.ALIGN_CENTER)

            drawRtlText(
                "${NormalizationUtils.formatAbsAmount(stats.netBalance)} $currency",
                PAD_PX + 250f,
                curY + 144f,
                contentW - 292f,
                60f,
                0xFFFFFFFF.toInt(),
                blackFont,
                Layout.Alignment.ALIGN_NORMAL,
                fitSingleLine = true,
            )

            curY += heroHeight + CARD_GAP

            // 2. Distribution Card ("توزيع الرصيد")
            val distRect = RectF(PAD_PX, curY, PAD_PX + contentW, curY + distHeight)
            cardPaint.color = cardBg
            canvas.drawRoundRect(distRect, 44f, 44f, cardPaint)
            canvas.drawRoundRect(distRect, 44f, 44f, strokePaint)

            drawRtlText("توزيع الرصيد", PAD_PX + 40f, curY + 36f, contentW - 80f, 38f, textPrimary, boldFont, Layout.Alignment.ALIGN_NORMAL)
            drawRtlText("${stats.phoneCoveragePercent}% أرقام", PAD_PX + 40f, curY + 42f, contentW - 80f, 30f, primaryColor, boldFont, Layout.Alignment.ALIGN_OPPOSITE)

            val ringCenterX = WIDTH_PX / 2f
            val ringCenterY = curY + 232f
            val ringRadius = 112f
            val arcRect = RectF(ringCenterX - ringRadius, ringCenterY - ringRadius, ringCenterX + ringRadius, ringCenterY + ringRadius)
            val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 34f
                strokeCap = Paint.Cap.ROUND
                color = subBg
            }
            canvas.drawArc(arcRect, 0f, 360f, false, arcPaint)
            if (totalVolume > 0.0) {
                val debSweep = ((stats.totalReceivable / totalVolume) * 340.0).toFloat()
                val credSweep = ((stats.totalPayable / totalVolume) * 340.0).toFloat()
                var startDeg = -90f
                if (debSweep > 4f) {
                    arcPaint.color = oweColor
                    canvas.drawArc(arcRect, startDeg, debSweep, false, arcPaint)
                    startDeg += debSweep + 10f
                }
                if (credSweep > 4f) {
                    arcPaint.color = owedToColor
                    canvas.drawArc(arcRect, startDeg, credSweep, false, arcPaint)
                }
            }
            drawRtlText(NormalizationUtils.formatAbsAmount(totalVolume), ringCenterX - 150f, ringCenterY - 34f, 300f, 36f, textPrimary, blackFont, Layout.Alignment.ALIGN_CENTER, fitSingleLine = true)
            drawRtlText(currency, ringCenterX - 120f, ringCenterY + 14f, 240f, 24f, textSecondary, regularFont, Layout.Alignment.ALIGN_CENTER)

            var rowY = curY + 402f
            fun drawBarRow(label: String, amount: Double, pct: Int, fg: Int, track: Int) {
                drawRtlText(label, PAD_PX + 40f, rowY, contentW - 80f, 29f, textSecondary, regularFont, Layout.Alignment.ALIGN_NORMAL)
                drawRtlText(
                    "${NormalizationUtils.formatAbsAmount(amount)} ($pct%)",
                    PAD_PX + 40f,
                    rowY,
                    contentW - 80f,
                    28f,
                    fg,
                    boldFont,
                    Layout.Alignment.ALIGN_OPPOSITE,
                )
                val barTop = rowY + 46f
                val barRect = RectF(PAD_PX + 40f, barTop, PAD_PX + contentW - 40f, barTop + 14f)
                cardPaint.color = track
                canvas.drawRoundRect(barRect, 8f, 8f, cardPaint)
                if (pct > 0) {
                    val fillW = (barRect.width() * (pct / 100f)).coerceAtLeast(18f)
                    val fillRect = RectF(barRect.right - fillW, barTop, barRect.right, barTop + 14f)
                    cardPaint.color = fg
                    canvas.drawRoundRect(fillRect, 8f, 8f, cardPaint)
                }
                rowY += 86f
            }

            drawBarRow("عليهم (لنا)", stats.totalReceivable, debitPct, oweColor, oweBg)
            drawBarRow("لهم (علينا)", stats.totalPayable, creditPct, owedToColor, owedToBg)
            if (hasOverdue) {
                drawBarRow("متأخرات من المدين", stats.overdueTotalAmount, overduePct, warnColor, warnBg)
            }

            curY += distHeight + CARD_GAP

            // 3. The 4 KPI Cards Below Distribution (2x2 Grid)
            val kpiGap = 22f
            val kpiW = (contentW - kpiGap) / 2f

            fun drawKpiCard(x: Float, y: Float, title: String, value: String, subtitle: String, accent: Int) {
                val rect = RectF(x, y, x + kpiW, y + kpiRowHeight)
                cardPaint.color = cardBg
                canvas.drawRoundRect(rect, 38f, 38f, cardPaint)
                canvas.drawRoundRect(rect, 38f, 38f, strokePaint)
                drawRtlText(title, x + 28f, y + 30f, kpiW - 56f, 26f, textSecondary, regularFont)
                drawRtlText(value, x + 28f, y + 78f, kpiW - 56f, 38f, accent, blackFont, fitSingleLine = true)
                drawRtlText(subtitle, x + 28f, y + 138f, kpiW - 56f, 24f, textSecondary, regularFont)
            }

            val leftX = PAD_PX
            val rightX = PAD_PX + kpiW + kpiGap
            drawKpiCard(rightX, curY, "عليهم (لنا)", NormalizationUtils.formatAbsAmount(stats.totalReceivable), "${stats.oweCount} عميل • $currency", oweColor)
            drawKpiCard(leftX, curY, "لهم (علينا)", NormalizationUtils.formatAbsAmount(stats.totalPayable), "${stats.owedToCount} عميل • $currency", owedToColor)

            curY += kpiRowHeight + kpiGap
            drawKpiCard(
                rightX,
                curY,
                "متأخرات",
                "${stats.overdueCount} عميل",
                "${NormalizationUtils.formatAbsAmount(stats.overdueTotalAmount)} $currency",
                if (stats.overdueCount > 0) warnColor else owedToColor,
            )
            drawKpiCard(
                leftX,
                curY,
                "أرقام الهواتف",
                "${stats.phoneCoveragePercent}%",
                "${stats.withPhoneCount} / ${stats.totalCount}",
                primaryColor,
            )

            curY += kpiRowHeight + 34f
            drawRtlText(
                "تطبيق حوّل",
                PAD_PX,
                curY,
                contentW,
                24f,
                textSecondary,
                boldFont,
                Layout.Alignment.ALIGN_CENTER,
            )

            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val cutoff = System.currentTimeMillis() - 24L * 60L * 60L * 1000L
            exportDir.listFiles()?.forEach { old ->
                if (old.isFile && old.lastModified() < cutoff) {
                    runCatching { old.delete() }
                }
            }
            val outFile = File(exportDir, "hawel_stats_${System.currentTimeMillis()}.png")
            FileOutputStream(outFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
            }
            bitmap.recycle()
            outFile
        }

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val promoText = if (businessName.isNotBlank()) "ملخص أرصدة $businessName — حوّل" else "ملخص الإحصائيات — حوّل"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, promoText)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "مشاركة الإحصائيات").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
        file
    }
}
