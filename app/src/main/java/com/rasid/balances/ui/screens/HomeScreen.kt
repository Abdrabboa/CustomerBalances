package com.rasid.balances.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rasid.balances.ui.components.AppIcons
import com.rasid.balances.ui.theme.DesignTokens
import com.rasid.balances.ui.theme.RasidSemanticColors
import com.rasid.balances.ui.viewmodel.MainViewModel
import com.rasid.balances.util.NormalizationUtils
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text

private val SoftShadow = Color(0x18000000)

private fun Modifier.softCard(isDark: Boolean, radius: Int = 24): Modifier {
    val shape = RoundedCornerShape(radius.dp)
    return this
        .fillMaxWidth()
        .shadow(4.dp, shape, ambientColor = SoftShadow, spotColor = SoftShadow)
        .clip(shape)
        .background(RasidSemanticColors.cardSurface(isDark))
}

/**
 * الرئيسية: everything in one place. Terms: "عليهم" (customers owe the store), "لهم" (the store owes customers).
 */
@Composable
fun HomeScreen(
    viewModel: MainViewModel,
    isDark: Boolean,
    onNewCustomer: () -> Unit,
    onOpenCustomers: () -> Unit,
    onOpenOverdue: () -> Unit,
    onOpenCustomer: (Long) -> Unit,
    onImport: () -> Unit,
    onMessaging: () -> Unit,
    onAnalytics: () -> Unit,
    onMatchPhones: () -> Unit,
    onArchived: () -> Unit,
    onSettings: () -> Unit,
) {
    val stats by viewModel.customerStats.collectAsState()
    val allCustomers by viewModel.allCustomers.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val topOwing = remember(allCustomers) {
        allCustomers.filter { !it.isArchived && it.balance > 0.004 }.sortedByDescending { it.balance }.take(5)
    }
    val topOwed = remember(allCustomers) {
        allCustomers.filter { !it.isArchived && it.balance < -0.004 }.sortedBy { it.balance }.take(3)
    }
    val currency = settings.defaultCurrency
    val primary = RasidSemanticColors.primary(isDark)
    val oweColor = RasidSemanticColors.oweText(isDark)
    val owedColor = RasidSemanticColors.owedToText(isDark)
    val warnColor = RasidSemanticColors.warningText(isDark)
    val textPrimary = RasidSemanticColors.textPrimary(isDark)
    val textSecondary = RasidSemanticColors.textSecondary(isDark)
    val net = stats.netBalance
    val netLabel = when {
        net > 0.004 -> "صافي عليهم"
        net < -0.004 -> "صافي لهم"
        else -> "الحسابات متوازنة"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = DesignTokens.ScreenMargin)
            .padding(top = 8.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Hero: dark card with the net balance
        val heroShape = RoundedCornerShape(28.dp)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(8.dp, heroShape, ambientColor = Color(0x33000000), spotColor = Color(0x33000000))
                .clip(heroShape)
                .background(Color(0xFF23262C))
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = settings.companyName.ifEmpty { netLabel },
                    fontSize = 14.sp,
                    color = Color.White.copy(alpha = 0.7f),
                )
                Text(
                    text = netLabel,
                    fontSize = 13.sp,
                    color = Color.White,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.14f))
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                )
            }
            Text(
                text = "${NormalizationUtils.formatAbsAmount(net)} $currency",
                fontSize = 34.sp,
                color = Color.White,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "${stats.totalCount} عميل نشط",
                fontSize = 13.sp,
                color = Color.White.copy(alpha = 0.6f),
            )
        }

        // Three summary figures
        Row(
            modifier = Modifier
                .softCard(isDark)
                .padding(vertical = 16.dp, horizontal = 8.dp),
        ) {
            Figure(Modifier.weight(1f), oweColor, "عليهم", "${NormalizationUtils.formatAbsAmount(stats.totalReceivable)}", "${stats.oweCount} عميل", isDark)
            Figure(Modifier.weight(1f), owedColor, "لهم", "${NormalizationUtils.formatAbsAmount(stats.totalPayable)}", "${stats.owedToCount} عميل", isDark)
            Figure(Modifier.weight(1f), warnColor, "متأخرون", "${stats.overdueCount}", "تجاوزوا الحد", isDark)
        }

        // Quick access (round tiles)
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Tile("عميل جديد", AppIcons.Plus, isDark, true, onNewCustomer)
                Tile("استيراد", AppIcons.Upload, isDark, false, onImport)
                Tile("مراسلة", AppIcons.Send, isDark, false, onMessaging)
                Tile("إحصائيات", AppIcons.TrendingUp, isDark, false, onAnalytics)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Tile("العملاء", AppIcons.Users, isDark, false, onOpenCustomers)
                Tile("مطابقة", AppIcons.Contacts, isDark, false, onMatchPhones)
                Tile("الأرشيف", AppIcons.Archive, isDark, false, onArchived)
                Tile("الإعدادات", AppIcons.SlidersHorizontal, isDark, false, onSettings)
            }
        }

        // Balance split: donut + progress bars
        val total = stats.totalReceivable + stats.totalPayable
        val oweShare = if (total > 0.004) (stats.totalReceivable / total).toFloat() else 0f
        Column(
            modifier = Modifier.softCard(isDark).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("توزيع الأرصدة", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = textPrimary)
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(modifier = Modifier.size(150.dp), contentAlignment = Alignment.Center) {
                    val track = RasidSemanticColors.subSurface(isDark)
                    Canvas(modifier = Modifier.size(150.dp)) {
                        val stroke = 18.dp.toPx()
                        val inset = stroke / 2f
                        val arcSize = Size(size.width - stroke, size.height - stroke)
                        drawArc(
                            color = track,
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(width = stroke),
                        )
                        if (total > 0.004) {
                            drawArc(
                                color = oweColor,
                                startAngle = -90f,
                                sweepAngle = 360f * oweShare,
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = arcSize,
                                style = Stroke(width = stroke, cap = StrokeCap.Butt),
                            )
                            drawArc(
                                color = owedColor,
                                startAngle = -90f + 360f * oweShare,
                                sweepAngle = 360f * (1f - oweShare),
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = arcSize,
                                style = Stroke(width = stroke, cap = StrokeCap.Butt),
                            )
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "${(oweShare * 100).toInt()}%",
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            color = textPrimary,
                            textAlign = TextAlign.Center,
                        )
                        Text("عليهم", fontSize = 13.sp, color = textSecondary)
                    }
                }
            }
            val count = stats.totalCount.coerceAtLeast(1).toFloat()
            Bar("عليهم", "${stats.oweCount}", stats.oweCount / count, oweColor, isDark)
            Bar("لهم", "${stats.owedToCount}", stats.owedToCount / count, owedColor, isDark)
            Bar("متأخرون", "${stats.overdueCount}", stats.overdueCount / count, warnColor, isDark)
            Bar("بدون رقم", "${stats.missingPhoneCount}", stats.missingPhoneCount / count, textSecondary, isDark)
        }

        // Alerts
        if (stats.overdueCount > 0 || stats.pendingPhoneConfirmCount > 0) {
            Column(
                modifier = Modifier.softCard(isDark).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("التنبيهات", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = textPrimary)
                if (stats.overdueCount > 0) {
                    AlertLine(AppIcons.AlertTriangle, "${stats.overdueCount} عميل تجاوز حد الدين", warnColor, onOpenOverdue)
                }
                if (stats.pendingPhoneConfirmCount > 0) {
                    AlertLine(AppIcons.Info, "${stats.pendingPhoneConfirmCount} رقم يحتاج تأكيد", textSecondary, onOpenCustomers)
                }
                if (stats.overdueCount > 0) {
                    Text(
                        text = "إرسال تذكير للمتأخرين",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(50))
                            .background(Color(0xFF23262C))
                            .clickable(onClick = onMessaging)
                            .padding(vertical = 15.dp),
                    )
                }
            }
        }

        // Top balances
        if (topOwing.isNotEmpty() || topOwed.isNotEmpty()) {
            Column(
                modifier = Modifier.softCard(isDark).padding(horizontal = 18.dp, vertical = 14.dp),
            ) {
                Text("أعلى الأرصدة", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = textPrimary, modifier = Modifier.padding(bottom = 6.dp))
                val rows = topOwing.map { Triple(it, oweColor, "عليه") } + topOwed.map { Triple(it, owedColor, "له") }
                rows.forEachIndexed { index, (c, tint, label) ->
                    if (index > 0) HorizontalDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenCustomer(c.id) }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(RasidSemanticColors.subSurface(isDark)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = c.name.trim().firstOrNull()?.toString() ?: "؟",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = textPrimary,
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(c.name, fontSize = 15.sp, color = textPrimary, maxLines = 1, fontWeight = FontWeight.SemiBold)
                            Text(label, fontSize = 13.sp, color = tint)
                        }
                        Text(
                            text = "${NormalizationUtils.formatAbsAmount(c.balance)} ${c.currency}",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = textPrimary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Figure(modifier: Modifier, dot: Color, label: String, value: String, sub: String, isDark: Boolean) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(dot))
            Text(label, fontSize = 13.sp, color = RasidSemanticColors.textSecondary(isDark))
        }
        Text(value, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = RasidSemanticColors.textPrimary(isDark), maxLines = 1)
        Text(sub, fontSize = 13.sp, color = RasidSemanticColors.textMuted(isDark))
    }
}

@Composable
private fun Tile(title: String, icon: ImageVector, isDark: Boolean, highlighted: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .padding(2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(
            modifier = Modifier
                .size(62.dp)
                .shadow(4.dp, shape, ambientColor = SoftShadow, spotColor = SoftShadow)
                .clip(shape)
                .background(if (highlighted) Color(0xFF23262C) else RasidSemanticColors.cardSurface(isDark)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = if (highlighted) Color.White else RasidSemanticColors.textPrimary(isDark),
                modifier = Modifier.size(24.dp),
            )
        }
        Text(title, fontSize = 13.sp, color = RasidSemanticColors.textSecondary(isDark), maxLines = 1)
    }
}

@Composable
private fun Bar(label: String, value: String, fraction: Float, color: Color, isDark: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, fontSize = 14.sp, color = RasidSemanticColors.textPrimary(isDark))
            Text(value, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = RasidSemanticColors.textPrimary(isDark))
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp)
                .clip(RoundedCornerShape(50))
                .background(RasidSemanticColors.subSurface(isDark)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction.coerceIn(0f, 1f))
                    .height(7.dp)
                    .clip(RoundedCornerShape(50))
                    .background(color),
            )
        }
    }
}

@Composable
private fun AlertLine(icon: ImageVector, text: String, tint: Color, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        Text(text = text, fontSize = 14.sp, color = tint, fontWeight = FontWeight.SemiBold)
    }
}
