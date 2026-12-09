package com.rasid.balances.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rasid.balances.data.local.CustomerEntity
import com.rasid.balances.data.local.ImportBatchEntity
import com.rasid.balances.ui.theme.DesignTokens
import com.rasid.balances.ui.theme.RasidPalette
import com.rasid.balances.ui.theme.RasidSemanticColors
import com.rasid.balances.ui.theme.RasidTypography
import com.rasid.balances.ui.viewmodel.BackupUiState
import com.rasid.balances.ui.viewmodel.ContactMatchUiState
import com.rasid.balances.ui.viewmodel.CustomersStats
import com.rasid.balances.util.ContactMatchQuality
import com.rasid.balances.util.ContactPhoneMatch
import kotlinx.coroutines.launch
import com.rasid.balances.util.NormalizationUtils
import com.rasid.balances.util.StatsImageSharer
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
    FintechBottomSheet(
        show = show,
        title = "مطابقة الأرقام من جهات الاتصال",
        isDark = isDark,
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
                        FintechProgressSpinner(isDark = isDark)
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
                                text = "تم فحص ${state.scannedContactsCount} جهة اتصال",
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
                                FintechInlineTextButton(
                                    text = if (state.selectedCount == state.matches.size) "إلغاء الكل" else "تحديد الكل",
                                    color = RasidSemanticColors.primary(isDark),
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
            FintechCheckCircle(
                checked = match.selected,
                onToggle = onToggle,
                isDark = isDark,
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
    availableCurrencies: List<String> = emptyList(),
    onSelectCurrency: (String) -> Unit = {},
    businessName: String = "",
    overdueThreshold: Double,
    importBatches: List<ImportBatchEntity>,
    activeCustomers: List<CustomerEntity> = emptyList(),
    isDark: Boolean,
    onDismiss: () -> Unit,
    onSelectCustomer: (CustomerEntity) -> Unit,
    onQuickWhatsApp: (CustomerEntity) -> Unit,
    onOpenContactMatcher: () -> Unit,
    onOpenOverdueFilter: () -> Unit,
    onOpenNoPhoneFilter: () -> Unit = {},
    onNavigateToImports: () -> Unit,
    onToast: (String, Boolean) -> Unit = { _, _ -> },
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isSharing by remember { mutableStateOf(false) }
    val displayCurrency = currency.ifBlank { stats.currency }
    val activeBatches = remember(importBatches, displayCurrency) {
        importBatches
            .filter { !it.isRolledBack && (it.currency.isBlank() || it.currency == displayCurrency) }
            .sortedBy { it.timestamp }
    }
    val currencyCustomers = remember(activeCustomers, displayCurrency) {
        activeCustomers.filter { it.currency.ifBlank { displayCurrency } == displayCurrency }
    }
    val latestBatch = activeBatches.lastOrNull()
    val fmt = remember { SimpleDateFormat("dd-MM HH:mm", Locale.US) }

    FintechBottomSheet(
        show = show,
        title = "الإحصائيات",
        isDark = isDark,
        endAction = {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(RasidSemanticColors.primaryBg(isDark))
                    .semantics { role = Role.Button }
                    .clickable(enabled = !isSharing) {
                        isSharing = true
                        scope.launch {
                            val result = StatsImageSharer.shareStatisticsSnapshot(
                                context = context,
                                stats = stats,
                                currency = displayCurrency,
                                businessName = businessName,
                                isDark = isDark,
                            )
                            isSharing = false
                            result.onFailure {
                                onToast("تعذر إنشاء صورة الإحصائيات", true)
                            }
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                if (isSharing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = RasidSemanticColors.primary(isDark),
                    )
                } else {
                    Icon(
                        imageVector = AppIcons.Share,
                        contentDescription = "مشاركة",
                        tint = RasidSemanticColors.primary(isDark),
                        modifier = Modifier.size(14.dp),
                    )
                }
                Text(
                    text = if (isSharing) "جاري التجهيز" else "مشاركة",
                    style = RasidTypography.badge,
                    color = RasidSemanticColors.primary(isDark),
                )
            }
        },
        onDismissRequest = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (availableCurrencies.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    availableCurrencies.forEach { curr ->
                        FilterChipPill(
                            label = curr,
                            selected = curr == displayCurrency,
                            onClick = { onSelectCurrency(curr) },
                            isDark = isDark,
                        )
                    }
                }
            }

            // Obsidian Hero Portfolio Card + Donut Chart Breakdown (Image 4 Monsy style)
            val netPositive = stats.netBalance >= -0.004
            val dirTint = when {
                abs(stats.netBalance) < 0.005 -> Color.White.copy(alpha = 0.85f)
                netPositive -> RasidPalette.DebitDark
                else -> RasidPalette.CreditDark
            }
            HeroObsidianCard(isDark = isDark) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = when {
                                abs(stats.netBalance) < 0.005 -> "صافي الرصيد (متوازن)"
                                netPositive -> "صافي الرصيد (مستحق لنا)"
                                else -> "صافي الرصيد (مستحق علينا)"
                            },
                            style = RasidTypography.caption,
                            color = Color.White.copy(alpha = 0.72f),
                        )
                        Text(
                            text = "${NormalizationUtils.formatAbsAmount(stats.netBalance)} $displayCurrency",
                            style = RasidTypography.heroAmount,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(dirTint.copy(alpha = 0.18f))
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = if (availableCurrencies.size > 1) {
                                "${stats.currencyCustomerCount} / ${stats.totalCount} عميل"
                            } else {
                                "${stats.currencyCustomerCount} عميل"
                            },
                            style = RasidTypography.badge,
                            color = dirTint,
                        )
                    }
                }
            }

            // Portfolio Donut Breakdown Card (Image 4 Monsy Ring Chart + Progress Bars)
            PortfolioDonutBreakdownCard(
                stats = stats,
                currency = displayCurrency,
                isDark = isDark,
            )

            // 2x2 KPI Grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DashboardKpiCard(
                    title = "إجمالي عليهم (مدين)",
                    value = NormalizationUtils.formatAbsAmount(stats.totalReceivable),
                    subtitle = "${stats.oweCount} عميل • $displayCurrency",
                    valueColor = RasidSemanticColors.oweText(isDark),
                    isDark = isDark,
                    modifier = Modifier.weight(1f),
                )
                DashboardKpiCard(
                    title = "إجمالي لهم (دائن)",
                    value = NormalizationUtils.formatAbsAmount(stats.totalPayable),
                    subtitle = "${stats.owedToCount} عميل • $displayCurrency",
                    valueColor = RasidSemanticColors.owedToText(isDark),
                    isDark = isDark,
                    modifier = Modifier.weight(1f),
                )
            }

            val globalWithPhone = (stats.totalCount - stats.missingPhoneCount).coerceAtLeast(0)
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
                    title = "أرقام الهواتف",
                    value = "${stats.phoneCoveragePercent}%",
                    subtitle = "$globalWithPhone من أصل ${stats.totalCount}",
                    valueColor = RasidSemanticColors.primary(isDark),
                    isDark = isDark,
                    modifier = Modifier.weight(1f),
                )
            }

            // Balances & Numbers Indicator + Multi-Import Evolution Chart
            PortfolioTrendChartCard(
                stats = stats,
                activeCustomers = currencyCustomers,
                batches = activeBatches,
                currency = displayCurrency,
                isDark = isDark,
                onOpenImports = {
                    onDismiss()
                    onNavigateToImports()
                },
                onOpenNoPhone = {
                    onDismiss()
                    onOpenNoPhoneFilter()
                },
                onSelectCustomer = {
                    onDismiss()
                    onSelectCustomer(it)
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
                            FintechInlineTextButton(
                                text = "عرض الكل",
                                color = RasidSemanticColors.primary(isDark),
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
                            if (idx > 0) FintechDivider(isDark = isDark)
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
                                            Box(
                                                modifier = Modifier
                                                    .size(36.dp)
                                                    .clip(CircleShape)
                                                    .background(RasidSemanticColors.whatsAppBg(isDark))
                                                    .semantics { role = Role.Button }
                                                    .clickable { onQuickWhatsApp(cust) },
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    imageVector = AppIcons.Send,
                                                    contentDescription = "تذكير واتساب",
                                                    tint = RasidSemanticColors.whatsAppGreen,
                                                    modifier = Modifier.size(15.dp),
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
    stats: CustomersStats,
    activeCustomers: List<CustomerEntity>,
    batches: List<ImportBatchEntity>,
    currency: String,
    isDark: Boolean,
    onOpenImports: () -> Unit,
    onOpenNoPhone: () -> Unit,
    onSelectCustomer: (CustomerEntity) -> Unit,
) {
    val points = remember(batches) { batches.takeLast(12) }
    val topBalances = remember(activeCustomers) {
        activeCustomers.filter { abs(it.balance) > 0.004 }.sortedByDescending { abs(it.balance) }.take(4)
    }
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(RasidSemanticColors.primaryBg(isDark)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = AppIcons.TrendingUp,
                            contentDescription = null,
                            tint = primaryColor,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = if (points.size >= 2) "مؤشر الأرصدة والأرقام عبر الزمن" else "مؤشر الأرصدة والأرقام",
                            style = RasidTypography.cardTitle,
                            fontSize = 14.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "أرقام الهواتف ${stats.phoneCoveragePercent}% (${stats.withPhoneCount}/${stats.totalCount})",
                            style = RasidTypography.caption,
                            color = RasidSemanticColors.textSecondary(isDark),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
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
                } else if (stats.missingPhoneCount > 0) {
                    StatusPill(
                        text = "${stats.missingPhoneCount} بدون رقم",
                        textColor = RasidSemanticColors.warningText(isDark),
                        backgroundColor = RasidSemanticColors.warningBg(isDark),
                        modifier = Modifier.clickable(onClick = onOpenNoPhone),
                    )
                }
            }

            if (points.size >= 2) {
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
                    val debPts = points.mapIndexed { idx, b -> Offset(idx * stepX, yFor(b.totalReceivable)) }
                    val credPts = points.mapIndexed { idx, b -> Offset(idx * stepX, yFor(b.totalPayable)) }
                    val netPts = points.mapIndexed { idx, b ->
                        Offset(idx * stepX, yFor((b.totalReceivable - b.totalPayable).coerceAtLeast(0.0)))
                    }

                    fun smoothPath(pts: List<Offset>): Path = Path().apply {
                        if (pts.isEmpty()) return@apply
                        moveTo(pts[0].x, pts[0].y)
                        for (i in 0 until pts.lastIndex) {
                            val p0 = pts[i]
                            val p1 = pts[i + 1]
                            val cx = (p0.x + p1.x) / 2f
                            cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
                        }
                    }

                    val debitPath = smoothPath(debPts)
                    val debitFillPath = smoothPath(debPts).apply {
                        lineTo(w, h - botPad)
                        lineTo(0f, h - botPad)
                        close()
                    }
                    val creditPath = smoothPath(credPts)
                    val netPath = smoothPath(netPts)

                    drawPath(
                        path = debitFillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(debitColor.copy(alpha = 0.22f), Color.Transparent),
                        ),
                    )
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

                    debPts.forEach { pt ->
                        drawCircle(color = Color.White, radius = 5.5.dp.toPx(), center = pt)
                        drawCircle(color = debitColor, radius = 3.8.dp.toPx(), center = pt)
                    }
                    credPts.forEach { pt ->
                        drawCircle(color = creditColor, radius = 3.2.dp.toPx(), center = pt)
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
            } else if (topBalances.isNotEmpty()) {
                val maxAbs = topBalances.maxOf { abs(it.balance) }.coerceAtLeast(1.0)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    topBalances.forEach { c ->
                        val frac = (abs(c.balance) / maxAbs).toFloat().coerceIn(0.08f, 1f)
                        val isOwe = c.balance > 0.004
                        val barColor = if (isOwe) debitColor else creditColor
                        val barTrack = if (isOwe) RasidSemanticColors.oweBg(isDark) else RasidSemanticColors.owedToBg(isDark)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelectCustomer(c) }
                                .padding(vertical = 2.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = c.name,
                                    style = RasidTypography.caption,
                                    fontWeight = FontWeight.SemiBold,
                                    color = RasidSemanticColors.textPrimary(isDark),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = "${NormalizationUtils.formatAbsAmount(c.balance)} ${NormalizationUtils.directionLabel(c.balance)}",
                                    style = RasidTypography.badge,
                                    color = barColor,
                                    maxLines = 1,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(barTrack),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(frac)
                                        .clip(RoundedCornerShape(50))
                                        .background(barColor),
                                )
                            }
                        }
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(DesignTokens.SubCardRadius))
                        .background(RasidSemanticColors.subSurface(isDark))
                        .clickable(onClick = onOpenImports)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "استورد تقريراً ثانياً لرسم منحنى المقارنة",
                        style = RasidTypography.caption,
                        color = RasidSemanticColors.textSecondary(isDark),
                    )
                }
            } else {
                Text(
                    text = "مسدّد: ${stats.settledCount} • طرفين: ${stats.dualSideCount} • مؤرشف: ${stats.archivedCount}",
                    style = RasidTypography.caption,
                    color = RasidSemanticColors.textSecondary(isDark),
                )
            }
        }
    }
}

@Composable
private fun PortfolioDonutBreakdownCard(
    stats: CustomersStats,
    currency: String,
    isDark: Boolean,
) {
    val totalVolume = (stats.totalReceivable + stats.totalPayable).coerceAtLeast(0.0)
    val debitPct = if (totalVolume > 0.0) ((stats.totalReceivable / totalVolume) * 100.0).toInt().coerceIn(0, 100) else 0
    val creditPct = if (totalVolume > 0.0) (100 - debitPct).coerceIn(0, 100) else 0
    val overduePctOfRec = if (stats.totalReceivable > 0.0) {
        ((stats.overdueTotalAmount / stats.totalReceivable) * 100.0).toInt().coerceIn(0, 100)
    } else 0

    val debitColor = RasidSemanticColors.oweText(isDark)
    val creditColor = RasidSemanticColors.owedToText(isDark)
    val warnColor = RasidSemanticColors.warningText(isDark)
    val primaryColor = RasidSemanticColors.primary(isDark)
    val trackColor = RasidSemanticColors.subSurface(isDark)

    AppCard(isDark = isDark) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("توزيع الرصيد", style = RasidTypography.cardTitle)
                Text(
                    text = "${stats.phoneCoveragePercent}% أرقام",
                    style = RasidTypography.badge,
                    color = primaryColor,
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier.size(152.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val strokePx = 18.dp.toPx()
                        val pad = strokePx / 2f
                        val arcSize = Size(size.width - strokePx, size.height - strokePx)
                        val topLeft = Offset(pad, pad)

                        drawArc(
                            color = trackColor,
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round),
                        )

                        if (totalVolume > 0.0) {
                            val debitSweep = (stats.totalReceivable / totalVolume).toFloat() * 340f
                            val creditSweep = (stats.totalPayable / totalVolume).toFloat() * 340f
                            var cursor = -90f
                            if (debitSweep > 4f) {
                                drawArc(
                                    color = debitColor,
                                    startAngle = cursor,
                                    sweepAngle = debitSweep,
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                                )
                                cursor += debitSweep + 10f
                            }
                            if (creditSweep > 4f) {
                                drawArc(
                                    color = creditColor,
                                    startAngle = cursor,
                                    sweepAngle = creditSweep,
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                                )
                            }
                        }
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = NormalizationUtils.formatAbsAmount(totalVolume),
                            style = RasidTypography.kpiAmount,
                            color = RasidSemanticColors.textPrimary(isDark),
                            maxLines = 1,
                        )
                        Text(
                            text = "حجم الأرصدة ($currency)",
                            style = RasidTypography.badge,
                            color = RasidSemanticColors.textMuted(isDark),
                            maxLines = 1,
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                BreakdownAllocationRow(
                    label = "عليهم (مدين)",
                    amountText = NormalizationUtils.formatAbsAmount(stats.totalReceivable),
                    pct = debitPct,
                    color = debitColor,
                    trackBg = RasidSemanticColors.oweBg(isDark),
                    isDark = isDark,
                )
                BreakdownAllocationRow(
                    label = "لهم (دائن)",
                    amountText = NormalizationUtils.formatAbsAmount(stats.totalPayable),
                    pct = creditPct,
                    color = creditColor,
                    trackBg = RasidSemanticColors.owedToBg(isDark),
                    isDark = isDark,
                )
                if (stats.overdueCount > 0) {
                    BreakdownAllocationRow(
                        label = "متأخرات من إجمالي المدين",
                        amountText = NormalizationUtils.formatAbsAmount(stats.overdueTotalAmount),
                        pct = overduePctOfRec,
                        color = warnColor,
                        trackBg = RasidSemanticColors.warningBg(isDark),
                        isDark = isDark,
                    )
                }
            }
        }
    }
}

@Composable
private fun BreakdownAllocationRow(
    label: String,
    amountText: String,
    pct: Int,
    color: Color,
    trackBg: Color,
    isDark: Boolean,
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(color),
                )
                Text(label, style = RasidTypography.caption, color = RasidSemanticColors.textSecondary(isDark))
            }
            Text(
                text = "$amountText ($pct%)",
                style = RasidTypography.badge,
                color = color,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(50))
                .background(trackBg),
        ) {
            if (pct > 0) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth((pct / 100f).coerceIn(0.04f, 1f))
                        .clip(RoundedCornerShape(50))
                        .background(color),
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

    FintechDialog(
        show = state.showInspectSheet,
        title = dialogTitle,
        isDark = isDark,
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
                        FintechProgressSpinner(isDark = isDark)
                    }
                }
                state.needsPasswordPrompt -> {
                    Text(
                        text = "نسخة مشفرة AES-256 — أدخل كلمة المرور",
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
                        SecondaryActionButton(
                            text = "إلغاء",
                            isDark = isDark,
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f),
                        )
                        SecondaryActionButton(
                            text = "تحقق",
                            isDark = isDark,
                            containerColor = RasidSemanticColors.primary(isDark),
                            textColor = Color.White,
                            enabled = passInput.isNotEmpty(),
                            onClick = { onSubmitPassword(passInput) },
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
                    SecondaryActionButton(
                        text = "إغلاق",
                        isDark = isDark,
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
                            text = "النسخة سليمة وموثقة SHA-256" + if (s.isEncrypted) " (مشفرة)" else "",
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
                            text = "تنبيه: ستُستبدل البيانات الحالية بمحتوى هذه النسخة.",
                            style = RasidTypography.caption,
                            color = RasidSemanticColors.warningText(isDark),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            SecondaryActionButton(
                                text = "إلغاء",
                                isDark = isDark,
                                onClick = onDismiss,
                                modifier = Modifier.weight(1f),
                            )
                            SecondaryActionButton(
                                text = "استعادة كاملة",
                                isDark = isDark,
                                containerColor = RasidSemanticColors.primary(isDark),
                                textColor = Color.White,
                                onClick = onConfirmRestore,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    } else {
                        PrimaryActionButton(
                            text = "حسناً",
                            onClick = onDismiss,
                        )
                    }
                }
            }
        }
    }
}
