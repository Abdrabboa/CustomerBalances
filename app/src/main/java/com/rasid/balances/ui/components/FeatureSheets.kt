package com.rasid.balances.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rasid.balances.data.local.CustomerEntity
import com.rasid.balances.data.local.ImportBatchEntity
import com.rasid.balances.ui.theme.DesignTokens
import com.rasid.balances.ui.theme.RasidSemanticColors
import com.rasid.balances.ui.theme.RasidTypography
import com.rasid.balances.ui.viewmodel.BackupUiState
import com.rasid.balances.ui.viewmodel.ContactMatchUiState
import com.rasid.balances.ui.viewmodel.CustomersStats
import com.rasid.balances.util.ContactMatchQuality
import com.rasid.balances.util.ContactPhoneMatch
import com.rasid.balances.util.NormalizationUtils
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@Composable
fun ContactMatchSheet(
    show: Boolean,
    state: ContactMatchUiState,
    defaultCurrency: String,
    isDark: Boolean,
    onToggleMatch: (Long) -> Unit,
    onSelectAll: (Boolean) -> Unit,
    onApply: () -> Unit,
    onDismiss: () -> Unit,
) {
    OverlayBottomSheet(
        show = show,
        title = "مطابقة الأرقام من جهات الاتصال",
        onDismissRequest = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.ItemInnerGap),
        ) {
            if (state.isScanning) {
                AppCard(isDark = isDark) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        InfiniteProgressIndicator()
                        Text(
                            text = "جاري فحص ${state.missingCustomersCount} عميل ومطابقتهم مع جهات الاتصال...",
                            style = RasidTypography.body,
                            color = RasidSemanticColors.textSecondary(isDark),
                        )
                    }
                }
            } else {
                AppCard(
                    isDark = isDark,
                    containerColor = RasidSemanticColors.subSurface(isDark),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "تم فحص ${state.scannedContactsCount} رقم هاتف محفوظ",
                                style = RasidTypography.caption,
                                color = RasidSemanticColors.textSecondary(isDark),
                            )
                            StatusPill(
                                text = "${state.matches.size} تطابق",
                                textColor = if (state.matches.isNotEmpty()) {
                                    RasidSemanticColors.owedToText(isDark)
                                } else {
                                    RasidSemanticColors.warningText(isDark)
                                },
                                backgroundColor = if (state.matches.isNotEmpty()) {
                                    RasidSemanticColors.owedToBg(isDark)
                                } else {
                                    RasidSemanticColors.warningBg(isDark)
                                },
                            )
                        }

                        if (state.matches.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "الأرقام المضافة تتطلب تأكيداً قبل المراسلة",
                                    style = RasidTypography.caption,
                                    color = RasidSemanticColors.warningText(isDark),
                                )
                                TextButton(
                                    text = if (state.selectedCount == state.matches.size) "إلغاء الكل" else "تحديد الكل",
                                    onClick = { onSelectAll(state.selectedCount < state.matches.size) },
                                )
                            }
                        }
                    }
                }

                if (state.matches.isEmpty()) {
                    EmptyStateCard(
                        icon = AppIcons.Contacts,
                        title = "لا توجد أسماء مطابقة في جهات الاتصال",
                        isDark = isDark,
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(vertical = 2.dp),
                    ) {
                        items(state.matches, key = { it.customerId }) { match ->
                            ContactMatchRowCard(
                                match = match,
                                defaultCurrency = defaultCurrency,
                                isDark = isDark,
                                onToggle = { onToggleMatch(match.customerId) },
                            )
                        }
                    }

                    PrimaryActionButton(
                        text = if (state.isApplying) {
                            "جاري الحفظ..."
                        } else {
                            "ربط الأرقام المحددة (${state.selectedCount})"
                        },
                        onClick = onApply,
                        enabled = state.selectedCount > 0 && !state.isApplying,
                    )
                }
            }
        }
    }
}

@Composable
private fun ContactMatchRowCard(
    match: ContactPhoneMatch,
    defaultCurrency: String,
    isDark: Boolean,
    onToggle: () -> Unit,
) {
    val (qColor, qBg) = when (match.quality) {
        ContactMatchQuality.EXACT -> RasidSemanticColors.owedToText(isDark) to RasidSemanticColors.owedToBg(isDark)
        ContactMatchQuality.STRONG -> RasidSemanticColors.primary(isDark) to RasidSemanticColors.primaryBg(isDark)
        ContactMatchQuality.CLOSE -> RasidSemanticColors.warningText(isDark) to RasidSemanticColors.warningBg(isDark)
    }

    AppCard(
        isDark = isDark,
        cornerRadius = DesignTokens.SubCardRadius,
        onClick = onToggle,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Checkbox(
                state = if (match.selected) ToggleableState.On else ToggleableState.Off,
                onClick = onToggle,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = match.customerName,
                    style = RasidTypography.cardTitle,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "جهة الاتصال: ${match.contactDisplayName}",
                    style = RasidTypography.caption,
                    color = RasidSemanticColors.textSecondary(isDark),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    LtrPhoneText(
                        phone = match.formattedPhone,
                        color = RasidSemanticColors.primary(isDark),
                        fontSizeSp = 12f,
                    )
                    StatusPill(
                        text = match.quality.label,
                        textColor = qColor,
                        backgroundColor = qBg,
                    )
                }
            }
            if (abs(match.customerBalance) > 0.004) {
                BalanceBadge(
                    balance = match.customerBalance,
                    currency = defaultCurrency,
                    isDark = isDark,
                    showCurrency = false,
                )
            }
        }
    }
}

@Composable
fun AnalyticsDashboardSheet(
    show: Boolean,
    stats: CustomersStats,
    currency: String,
    overdueThreshold: Double,
    importBatches: List<ImportBatchEntity>,
    isDark: Boolean,
    onDismiss: () -> Unit,
    onSelectCustomer: (CustomerEntity) -> Unit,
    onQuickWhatsApp: (CustomerEntity) -> Unit,
    onOpenContactMatcher: () -> Unit,
    onOpenOverdueFilter: () -> Unit,
    onNavigateToImports: () -> Unit,
) {
    val activeBatches = remember(importBatches) {
        importBatches.filter { !it.isRolledBack }.sortedBy { it.timestamp }
    }
    val latestBatch = activeBatches.lastOrNull()
    val fmt = remember { SimpleDateFormat("dd-MM HH:mm", Locale.US) }

    OverlayBottomSheet(
        show = show,
        title = "لوحة الإحصائيات وتحليل الاتجاهات",
        onDismissRequest = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Hero Net Balance KPI
            val netPositive = stats.netBalance >= -0.004
            val netColor = if (abs(stats.netBalance) < 0.005) {
                RasidSemanticColors.settledText(isDark)
            } else if (netPositive) {
                RasidSemanticColors.oweText(isDark)
            } else {
                RasidSemanticColors.owedToText(isDark)
            }
            AppCard(
                isDark = isDark,
                containerColor = if (abs(stats.netBalance) < 0.005) {
                    RasidSemanticColors.cardSurface(isDark)
                } else if (netPositive) {
                    RasidSemanticColors.oweBg(isDark)
                } else {
                    RasidSemanticColors.owedToBg(isDark)
                },
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = if (netPositive) "صافي المحفظة (مستحق لنا)" else "صافي المحفظة (مستحق علينا)",
                            style = RasidTypography.caption,
                            color = RasidSemanticColors.textSecondary(isDark),
                        )
                        Text(
                            text = "${NormalizationUtils.formatAbsAmount(stats.netBalance)} $currency",
                            style = RasidTypography.heroAmount,
                            color = netColor,
                        )
                    }
                    StatusPill(
                        text = "${stats.totalCount} عميل",
                        textColor = RasidSemanticColors.primary(isDark),
                        backgroundColor = RasidSemanticColors.primaryBg(isDark),
                    )
                }
            }

            // 2x2 KPI Grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DashboardKpiCard(
                    title = "إجمالي عليهم (مدين)",
                    value = NormalizationUtils.formatAbsAmount(stats.totalReceivable),
                    subtitle = "${stats.oweCount} عميل • $currency",
                    valueColor = RasidSemanticColors.oweText(isDark),
                    isDark = isDark,
                    modifier = Modifier.weight(1f),
                )
                DashboardKpiCard(
                    title = "إجمالي لهم (دائن)",
                    value = NormalizationUtils.formatAbsAmount(stats.totalPayable),
                    subtitle = "${stats.owedToCount} عميل • $currency",
                    valueColor = RasidSemanticColors.owedToText(isDark),
                    isDark = isDark,
                    modifier = Modifier.weight(1f),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DashboardKpiCard(
                    title = "ديون متأخرة / مرتفعة",
                    value = "${stats.overdueCount} عميل",
                    subtitle = NormalizationUtils.formatAbsAmount(stats.overdueTotalAmount),
                    valueColor = if (stats.overdueCount > 0) RasidSemanticColors.warningText(isDark) else RasidSemanticColors.owedToText(isDark),
                    isDark = isDark,
                    modifier = Modifier.weight(1f),
                )
                DashboardKpiCard(
                    title = "تغطية أرقام الهواتف",
                    value = "${stats.phoneCoveragePercent}%",
                    subtitle = "${stats.withPhoneCount} من أصل ${stats.totalCount}",
                    valueColor = RasidSemanticColors.primary(isDark),
                    isDark = isDark,
                    modifier = Modifier.weight(1f),
                )
            }

            // Balance Evolution Trend Chart Across Imports
            PortfolioTrendChartCard(
                batches = activeBatches,
                currency = currency,
                isDark = isDark,
                onOpenImports = {
                    onDismiss()
                    onNavigateToImports()
                },
            )

            // Contact Coverage & Missing Phones Quick Action
            if (stats.missingPhoneCount > 0 || stats.dualSideCount > 0) {
                AppCard(isDark = isDark) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (stats.dualSideCount > 0) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "عملاء بأرصدة مزدوجة (له وعليه معاً)",
                                    style = RasidTypography.body,
                                )
                                StatusPill(
                                    text = "${stats.dualSideCount} عميل",
                                    textColor = RasidSemanticColors.warningText(isDark),
                                    backgroundColor = RasidSemanticColors.warningBg(isDark),
                                )
                            }
                        }
                        if (stats.missingPhoneCount > 0) {
                            PrimaryActionButton(
                                text = "مطابقة الأرقام المفقودة (${stats.missingPhoneCount} عميل)",
                                onClick = {
                                    onDismiss()
                                    onOpenContactMatcher()
                                },
                            )
                        }
                    }
                }
            }

            // Latest Batch Snapshot Link
            if (latestBatch != null) {
                AppCard(
                    isDark = isDark,
                    onClick = {
                        onDismiss()
                        onNavigateToImports()
                    },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "آخر استيراد: ${latestBatch.fileName}",
                                style = RasidTypography.cardTitle,
                                fontSize = 13.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${fmt.format(Date(latestBatch.timestamp))} • +${latestBatch.insertedCount} جديد، ${latestBatch.updatedCount} محدث",
                                style = RasidTypography.caption,
                                color = RasidSemanticColors.textSecondary(isDark),
                            )
                        }
                        val dr = latestBatch.deltaReceivable
                        val sign = if (dr > 0.004) "+" else if (dr < -0.004) "-" else ""
                        StatusPill(
                            text = "$sign${NormalizationUtils.formatAbsAmount(dr)}",
                            textColor = if (dr > 0.004) RasidSemanticColors.oweText(isDark) else RasidSemanticColors.owedToText(isDark),
                            backgroundColor = if (dr > 0.004) RasidSemanticColors.oweBg(isDark) else RasidSemanticColors.owedToBg(isDark),
                        )
                    }
                }
            }

            // Top Overdue Debtors List
            AppCard(isDark = isDark) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "أعلى الديون المتأخرة والمرتفعة",
                                style = RasidTypography.cardTitle,
                            )
                            val ruleNote = if (overdueThreshold > 0.004) {
                                "متأخرات صريحة أو رصيد ≥ ${NormalizationUtils.formatAbsAmount(overdueThreshold)}"
                            } else {
                                "العملاء ذوو المتأخرات المالية المسجلة"
                            }
                            Text(
                                text = ruleNote,
                                style = RasidTypography.caption,
                                color = RasidSemanticColors.textSecondary(isDark),
                            )
                        }
                        if (stats.overdueCount > 0) {
                            TextButton(
                                text = "عرض الكل",
                                onClick = {
                                    onDismiss()
                                    onOpenOverdueFilter()
                                },
                            )
                        }
                    }

                    if (stats.topOverdueCustomers.isEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(vertical = 6.dp),
                        ) {
                            Icon(
                                imageVector = AppIcons.CheckCircle,
                                contentDescription = null,
                                tint = RasidSemanticColors.owedToText(isDark),
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "لا توجد ديون تتجاوز حد التنبيه حالياً",
                                style = RasidTypography.body,
                                color = RasidSemanticColors.owedToText(isDark),
                            )
                        }
                    } else {
                        val maxDebt = stats.topOverdueCustomers.maxOf { it.balance }.coerceAtLeast(1.0)
                        stats.topOverdueCustomers.forEachIndexed { idx, cust ->
                            if (idx > 0) HorizontalDivider()
                            val barRatio = (cust.balance / maxDebt).toFloat().coerceIn(0.08f, 1f)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onDismiss()
                                        onSelectCustomer(cust)
                                    }
                                    .padding(vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${idx + 1}. ${cust.name}",
                                            style = RasidTypography.body,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (cust.arrearsAmount > 0.004) {
                                            Text(
                                                text = "متأخرات: ${NormalizationUtils.formatAbsAmount(cust.arrearsAmount)}",
                                                style = RasidTypography.caption,
                                                color = RasidSemanticColors.oweText(isDark),
                                            )
                                        }
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = NormalizationUtils.formatAbsAmount(cust.balance),
                                            style = RasidTypography.rowAmount,
                                            color = RasidSemanticColors.oweText(isDark),
                                        )
                                        if (cust.phone.isNotEmpty()) {
                                            IconButton(
                                                onClick = { onQuickWhatsApp(cust) },
                                                minWidth = 30.dp,
                                                minHeight = 30.dp,
                                            ) {
                                                Icon(
                                                    imageVector = AppIcons.Send,
                                                    contentDescription = "تذكير واتساب",
                                                    tint = RasidSemanticColors.whatsAppGreen,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(RasidSemanticColors.oweBg(isDark)),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .fillMaxWidth(barRatio)
                                            .clip(RoundedCornerShape(50))
                                            .background(RasidSemanticColors.oweText(isDark)),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PortfolioTrendChartCard(
    batches: List<ImportBatchEntity>,
    currency: String,
    isDark: Boolean,
    onOpenImports: () -> Unit,
) {
    val points = remember(batches) { batches.takeLast(12) }
    val dateFmt = remember { SimpleDateFormat("dd/MM", Locale.US) }

    val debitColor = RasidSemanticColors.oweText(isDark)
    val creditColor = RasidSemanticColors.owedToText(isDark)
    val primaryColor = RasidSemanticColors.primary(isDark)
    val gridColor = RasidSemanticColors.border(isDark)

    AppCard(isDark = isDark) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = AppIcons.TrendingUp,
                        contentDescription = null,
                        tint = primaryColor,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "تحليل تطور الأرصدة عبر الزمن",
                        style = RasidTypography.cardTitle,
                    )
                }
                if (points.size >= 2) {
                    val firstRec = points.first().totalReceivable
                    val lastRec = points.last().totalReceivable
                    val diff = lastRec - firstRec
                    val sign = if (diff > 0.004) "▲ +" else if (diff < -0.004) "▼ -" else ""
                    StatusPill(
                        text = "$sign${NormalizationUtils.formatAbsAmount(diff)}",
                        textColor = if (diff > 0.004) debitColor else creditColor,
                        backgroundColor = if (diff > 0.004) RasidSemanticColors.oweBg(isDark) else RasidSemanticColors.owedToBg(isDark),
                    )
                }
            }

            if (points.size < 2) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(DesignTokens.SubCardRadius))
                        .background(RasidSemanticColors.subSurface(isDark))
                        .clickable(onClick = onOpenImports)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "يتكوّن الرسم البياني تلقائياً مع تكرار عمليات الاستيراد",
                        style = RasidTypography.body,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = "استورد تقريراً ثانياً مستقبلاً لمقارنة اتجاه الديون والتحصيل زمنياً",
                        style = RasidTypography.caption,
                        color = RasidSemanticColors.textSecondary(isDark),
                    )
                }
            } else {
                val maxVal = points.maxOf { maxOf(it.totalReceivable, it.totalPayable, 1.0) }.toFloat()

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(145.dp)
                        .padding(vertical = 6.dp, horizontal = 4.dp),
                ) {
                    val w = size.width
                    val h = size.height
                    val topPad = 12.dp.toPx()
                    val botPad = 12.dp.toPx()
                    val usableH = (h - topPad - botPad).coerceAtLeast(10f)

                    // Horizontal subtle reference lines
                    for (step in 0..3) {
                        val y = topPad + (usableH * step / 3f)
                        drawLine(
                            color = gridColor,
                            start = Offset(0f, y),
                            end = Offset(w, y),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f),
                        )
                    }

                    fun yFor(v: Double): Float {
                        val norm = (v.toFloat() / maxVal).coerceIn(0f, 1f)
                        return topPad + usableH * (1f - norm)
                    }

                    val stepX = if (points.size > 1) w / (points.size - 1) else w
                    val debitPath = Path()
                    val creditPath = Path()
                    val netPath = Path()

                    points.forEachIndexed { idx, batch ->
                        val x = idx * stepX
                        val yDeb = yFor(batch.totalReceivable)
                        val yCred = yFor(batch.totalPayable)
                        val yNet = yFor((batch.totalReceivable - batch.totalPayable).coerceAtLeast(0.0))

                        if (idx == 0) {
                            debitPath.moveTo(x, yDeb)
                            creditPath.moveTo(x, yCred)
                            netPath.moveTo(x, yNet)
                        } else {
                            debitPath.lineTo(x, yDeb)
                            creditPath.lineTo(x, yCred)
                            netPath.lineTo(x, yNet)
                        }
                    }

                    drawPath(
                        path = netPath,
                        color = primaryColor.copy(alpha = 0.7f),
                        style = Stroke(
                            width = 2.dp.toPx(),
                            cap = StrokeCap.Round,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f),
                        ),
                    )
                    drawPath(
                        path = creditPath,
                        color = creditColor,
                        style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                    drawPath(
                        path = debitPath,
                        color = debitColor,
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )

                    points.forEachIndexed { idx, batch ->
                        val x = idx * stepX
                        drawCircle(color = debitColor, radius = 4.dp.toPx(), center = Offset(x, yFor(batch.totalReceivable)))
                        drawCircle(color = creditColor, radius = 3.5.dp.toPx(), center = Offset(x, yFor(batch.totalPayable)))
                    }
                }

                // Date range & Legend
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = dateFmt.format(Date(points.first().timestamp)),
                        style = RasidTypography.caption,
                        color = RasidSemanticColors.textMuted(isDark),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        LegendDot(label = "عليهم", color = debitColor, isDark = isDark)
                        LegendDot(label = "صافي", color = primaryColor, isDark = isDark)
                        LegendDot(label = "لهم", color = creditColor, isDark = isDark)
                    }
                    Text(
                        text = dateFmt.format(Date(points.last().timestamp)),
                        style = RasidTypography.caption,
                        color = RasidSemanticColors.textMuted(isDark),
                    )
                }

                Text(
                    text = "القمة العليا: ${NormalizationUtils.formatAbsAmount(maxVal.toDouble())} $currency عبر ${points.size} دفعات",
                    style = RasidTypography.caption,
                    color = RasidSemanticColors.textSecondary(isDark),
                )
            }
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color, isDark: Boolean) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(RoundedCornerShape(50))
                .background(color),
        )
        Text(
            text = label,
            style = RasidTypography.badge,
            color = RasidSemanticColors.textSecondary(isDark),
        )
    }
}

@Composable
private fun DashboardKpiCard(
    title: String,
    value: String,
    subtitle: String,
    valueColor: Color,
    isDark: Boolean,
    modifier: Modifier = Modifier,
) {
    AppCard(
        isDark = isDark,
        modifier = modifier,
        cornerRadius = DesignTokens.SubCardRadius,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = title,
                style = RasidTypography.caption,
                color = RasidSemanticColors.textSecondary(isDark),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = value,
                style = RasidTypography.kpiAmount,
                color = valueColor,
                maxLines = 1,
            )
            Text(
                text = subtitle,
                style = RasidTypography.badge,
                color = RasidSemanticColors.textMuted(isDark),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun BackupInspectDialog(
    state: BackupUiState,
    isDark: Boolean,
    onSubmitPassword: (String) -> Unit,
    onConfirmRestore: () -> Unit,
    onDismiss: () -> Unit,
) {
    val fmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US) }
    var passInput by remember(state.needsPasswordPrompt, state.wrongPasswordError) { mutableStateOf("") }

    val dialogTitle = when {
        state.needsPasswordPrompt -> "فك تشفير النسخة الاحتياطية"
        state.isRestoreIntent -> "تأكيد استعادة النسخة الاحتياطية"
        else -> "فحص سلامة النسخة الاحتياطية"
    }

    OverlayDialog(
        show = state.showInspectSheet,
        title = dialogTitle,
        onDismissRequest = onDismiss,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when {
                state.isBusy -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp),
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        InfiniteProgressIndicator()
                    }
                }
                state.needsPasswordPrompt -> {
                    Text(
                        text = "هذه النسخة محمية بتشفير AES-256. أدخل كلمة المرور للتحقق من المحتوى.",
                        style = RasidTypography.body,
                        color = RasidSemanticColors.textSecondary(isDark),
                    )
                    if (state.wrongPasswordError) {
                        Text(
                            text = "كلمة المرور غير صحيحة أو الملف تالف",
                            style = RasidTypography.badge,
                            color = RasidSemanticColors.oweText(isDark),
                        )
                    }
                    AppFormField(
                        value = passInput,
                        onValueChange = { passInput = it },
                        label = "كلمة المرور",
                        isDark = isDark,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        TextButton(
                            text = "إلغاء",
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            text = "تحقق",
                            onClick = { onSubmitPassword(passInput) },
                            enabled = passInput.isNotEmpty(),
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                state.errorMessage != null -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(DesignTokens.SubCardRadius))
                            .background(RasidSemanticColors.oweBg(isDark))
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = AppIcons.AlertTriangle,
                            contentDescription = null,
                            tint = RasidSemanticColors.oweText(isDark),
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = state.errorMessage,
                            style = RasidTypography.body,
                            color = RasidSemanticColors.oweText(isDark),
                        )
                    }
                    TextButton(
                        text = "إغلاق",
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                state.verifiedSummary != null -> {
                    val s = state.verifiedSummary
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(DesignTokens.SubCardRadius))
                            .background(RasidSemanticColors.owedToBg(isDark))
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = AppIcons.ShieldCheck,
                            contentDescription = null,
                            tint = RasidSemanticColors.owedToText(isDark),
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "تم التحقق من السلامة والتوقيع SHA-256 بنجاح" + if (s.isEncrypted) " (مشفرة 🔒)" else "",
                            style = RasidTypography.badge,
                            color = RasidSemanticColors.owedToText(isDark),
                        )
                    }

                    AppCard(
                        isDark = isDark,
                        containerColor = RasidSemanticColors.subSurface(isDark),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            if (s.companyName.isNotEmpty()) {
                                Text("النشاط: ${s.companyName}", style = RasidTypography.cardTitle, fontSize = 13.5.sp)
                            }
                            Text(
                                text = "تاريخ النسخة: ${fmt.format(Date(s.createdAt))}",
                                style = RasidTypography.caption,
                                color = RasidSemanticColors.textSecondary(isDark),
                            )
                            Text(
                                text = "العملاء: ${s.customersCount} • الحركات: ${s.transactionsCount} • القوالب: ${s.templatesCount}",
                                style = RasidTypography.caption,
                            )
                            Text(
                                text = "سجل الإرسال: ${s.sendLogsCount} • دفعات الاستيراد: ${s.batchesCount} • سجل الأرقام: ${s.phoneHistoryCount}",
                                style = RasidTypography.caption,
                                color = RasidSemanticColors.textSecondary(isDark),
                            )
                        }
                    }

                    if (state.isRestoreIntent) {
                        Text(
                            text = "تنبيه: ستستبدل الاستعادة جميع البيانات الحالية بمحتوى هذه النسخة.",
                            style = RasidTypography.caption,
                            color = RasidSemanticColors.warningText(isDark),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            TextButton(
                                text = "إلغاء",
                                onClick = onDismiss,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                text = "استعادة كاملة",
                                onClick = onConfirmRestore,
                                colors = ButtonDefaults.textButtonColorsPrimary(),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    } else {
                        TextButton(
                            text = "حسناً",
                            onClick = onDismiss,
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}
