package com.rasid.balances.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rasid.balances.data.local.BalanceTransactionEntity
import com.rasid.balances.data.local.CustomerEntity
import com.rasid.balances.data.local.CustomerPhoneHistoryEntity
import com.rasid.balances.data.local.SendLogEntity
import com.rasid.balances.data.repository.FinancialAdjustmentMode
import com.rasid.balances.data.repository.SaveCustomerResult
import com.rasid.balances.ui.components.AnalyticsDashboardSheet
import com.rasid.balances.ui.components.AppCard
import com.rasid.balances.ui.components.AppFormField
import com.rasid.balances.ui.components.AppIcons
import com.rasid.balances.ui.components.BalanceBadge
import com.rasid.balances.ui.components.CustomerAvatar
import com.rasid.balances.ui.components.EmptyStateCard
import com.rasid.balances.ui.components.FilterChipPill
import com.rasid.balances.ui.components.LtrPhoneText
import com.rasid.balances.ui.components.MiuixSearchField
import com.rasid.balances.ui.components.PrimaryActionButton
import com.rasid.balances.ui.components.SecondaryActionButton
import com.rasid.balances.ui.components.StatusPill
import com.rasid.balances.ui.theme.DesignTokens
import com.rasid.balances.ui.theme.RasidSemanticColors
import com.rasid.balances.ui.theme.RasidTypography
import com.rasid.balances.ui.viewmodel.CustomerFilterTab
import com.rasid.balances.ui.viewmodel.CustomerSortOrder
import com.rasid.balances.ui.viewmodel.CustomersStats
import com.rasid.balances.ui.viewmodel.MainViewModel
import com.rasid.balances.util.NormalizationUtils
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.TabRow
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.SwitchPreference
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@Composable
fun CustomersScreen(
    viewModel: MainViewModel,
    isDark: Boolean,
    showEditorSheet: Boolean,
    editingCustomer: CustomerEntity?,
    showAnalyticsSheet: Boolean,
    onOpenAnalytics: () -> Unit,
    onDismissAnalytics: () -> Unit,
    onOpenEditor: (CustomerEntity?) -> Unit,
    onDismissEditor: () -> Unit,
    onNavigateToImport: () -> Unit,
    onNavigateToBackup: () -> Unit,
    onOpenContactMatcher: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val customers by viewModel.filteredCustomers.collectAsState()
    val stats by viewModel.customerStats.collectAsState()
    val search by viewModel.customerSearch.collectAsState()
    val filter by viewModel.customerFilter.collectAsState()
    val sortOrder by viewModel.customerSort.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val importBatches by viewModel.importBatches.collectAsState()
    val detailCustomer by viewModel.selectedCustomerDetail.collectAsState()
    val transactions by viewModel.selectedCustomerTransactions.collectAsState(initial = emptyList())
    val customerSendLogs by viewModel.selectedCustomerSendLogs.collectAsState(initial = emptyList())
    val customerPhoneHistory by viewModel.selectedCustomerPhoneHistory.collectAsState(initial = emptyList())

    var lastDetailCustomer by remember { mutableStateOf<CustomerEntity?>(null) }
    if (detailCustomer != null) lastDetailCustomer = detailCustomer

    var adjustTarget by remember { mutableStateOf<CustomerEntity?>(null) }
    var lastAdjustTarget by remember { mutableStateOf<CustomerEntity?>(null) }
    if (adjustTarget != null) lastAdjustTarget = adjustTarget

    var deleteTarget by remember { mutableStateOf<CustomerEntity?>(null) }
    var lastDeleteTarget by remember { mutableStateOf<CustomerEntity?>(null) }
    if (deleteTarget != null) lastDeleteTarget = deleteTarget

    Column(
        modifier = modifier.fillMaxSize(),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = DesignTokens.ScreenMargin,
                end = DesignTokens.ScreenMargin,
                top = 8.dp,
                bottom = 128.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.CardGap),
        ) {
            item(key = "summary") {
                CustomersSummaryCard(
                    stats = stats,
                    currency = settings.defaultCurrency,
                    isDark = isDark,
                    onOpenDashboard = onOpenAnalytics,
                    onOpenContactMatcher = onOpenContactMatcher,
                )
            }

            if (stats.overdueCount > 0) {
                item(key = "overdue_alert") {
                    OverdueAlertBanner(
                        stats = stats,
                        currency = settings.defaultCurrency,
                        threshold = settings.overdueAlertThreshold,
                        isDark = isDark,
                        isOverdueFilterActive = filter == CustomerFilterTab.OVERDUE,
                        onToggleOverdueFilter = {
                            viewModel.setCustomerFilter(
                                if (filter == CustomerFilterTab.OVERDUE) CustomerFilterTab.ALL else CustomerFilterTab.OVERDUE,
                            )
                        },
                        onOpenDashboard = onOpenAnalytics,
                    )
                }
            }

            if (stats.totalCount >= 5 && settings.isBackupReminderDue()) {
                item(key = "backup_reminder") {
                    BackupDueStrip(
                        lastBackupAt = settings.lastBackupAt,
                        isDark = isDark,
                        onOpenBackup = onNavigateToBackup,
                    )
                }
            }

            item(key = "search_filters") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MiuixSearchField(
                            query = search,
                            onQueryChange = viewModel::setCustomerSearch,
                            placeholder = "بحث بالاسم أو الرقم...",
                            isDark = isDark,
                            modifier = Modifier.weight(1f),
                        )
                        AppCard(
                            isDark = isDark,
                            cornerRadius = 16.dp,
                            modifier = Modifier.weight(0.42f),
                            onClick = viewModel::cycleCustomerSort,
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                Icon(
                                    imageVector = AppIcons.ArrowUpDown,
                                    contentDescription = "ترتيب",
                                    tint = RasidSemanticColors.primary(isDark),
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "  ${sortOrder.label}",
                                    style = RasidTypography.badge,
                                    color = RasidSemanticColors.primary(isDark),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(CustomerFilterTab.entries) { tab ->
                            val count = when (tab) {
                                CustomerFilterTab.ALL -> stats.totalCount
                                CustomerFilterTab.OVERDUE -> stats.overdueCount
                                CustomerFilterTab.OWE -> stats.oweCount
                                CustomerFilterTab.OWED_TO -> stats.owedToCount
                                CustomerFilterTab.SETTLED -> stats.settledCount
                                CustomerFilterTab.NO_PHONE -> stats.missingPhoneCount
                                CustomerFilterTab.ARCHIVED -> stats.archivedCount
                            }
                            FilterChipPill(
                                label = tab.label,
                                count = count,
                                selected = filter == tab,
                                isDark = isDark,
                                onClick = { viewModel.setCustomerFilter(tab) },
                            )
                        }
                    }
                }
            }

            if (customers.isEmpty()) {
                item(key = "empty") {
                    EmptyStateCard(
                        icon = if (filter == CustomerFilterTab.ARCHIVED) AppIcons.Archive else AppIcons.Users,
                        title = when {
                            filter == CustomerFilterTab.ARCHIVED -> "الأرشيف فارغ"
                            stats.totalCount == 0 -> "لا يوجد عملاء مسجلون بعد"
                            else -> "لا توجد نتائج مطابقة للبحث"
                        },
                        actionLabel = if (stats.totalCount == 0 && filter != CustomerFilterTab.ARCHIVED) {
                            "استيراد ملف عملاء"
                        } else null,
                        onAction = if (stats.totalCount == 0) onNavigateToImport else null,
                        isDark = isDark,
                    )
                }
            } else {
                items(customers, key = { it.id }) { customer ->
                    CustomerRowCard(
                        customer = customer,
                        isDark = isDark,
                        isOverdueAlert = viewModel.isCustomerOverdueAlert(customer, settings.overdueAlertThreshold),
                        onClick = { viewModel.openCustomerDetail(customer.id) },
                    )
                }
            }
        }
    }

    lastDetailCustomer?.let { customer ->
        val currentCust = detailCustomer ?: customer
        CustomerDetailSheet(
            show = detailCustomer != null,
            customer = currentCust,
            transactions = transactions,
            sendLogs = customerSendLogs,
            phoneHistory = customerPhoneHistory,
            isDark = isDark,
            onDismiss = { viewModel.openCustomerDetail(null) },
            onAdjustBalance = { adjustTarget = currentCust },
            onSettleDualOffset = { viewModel.settleDualSidesOffset(currentCust.id) },
            onEdit = {
                viewModel.openCustomerDetail(null)
                onOpenEditor(currentCust)
            },
            onWhatsApp = { viewModel.openSingleWhatsAppChat(currentCust) },
            onDial = {
                if (currentCust.phone.isNotEmpty()) {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${currentCust.phone}")))
                    }
                } else {
                    viewModel.showToastMessage("لا يوجد رقم هاتف مسجل لهذا العميل", isError = true)
                }
            },
            onConfirmNewPhone = { viewModel.confirmCustomerPhone(currentCust.id) },
            onRevertOldPhone = { viewModel.revertCustomerPhone(currentCust.id) },
            onToggleExcluded = { viewModel.toggleCustomerExcluded(currentCust.id, !currentCust.excludedFromBroadcast) },
            onToggleArchive = { viewModel.setCustomerArchived(currentCust.id, !currentCust.isArchived) },
            onRequestSafeDelete = { deleteTarget = currentCust },
        )
    }

    CustomerEditorSheet(
        show = showEditorSheet,
        editingCustomer = editingCustomer,
        defaultCurrency = settings.defaultCurrency,
        isDark = isDark,
        onToast = { msg, err -> viewModel.showToastMessage(msg, isError = err) },
        onDismiss = onDismissEditor,
        onOpenExisting = { existing ->
            onDismissEditor()
            viewModel.openCustomerDetail(existing.id)
        },
        onSave = { name, phone, debit, credit, arrears, debt, currency, notes, excluded, callback ->
            viewModel.saveCustomer(
                editingId = editingCustomer?.id,
                name = name,
                phone = phone,
                debitAmountStr = debit,
                creditAmountStr = credit,
                arrearsStr = arrears,
                debtStr = debt,
                currency = currency,
                notes = notes,
                excluded = excluded,
                onResult = callback,
            )
        },
    )

    lastAdjustTarget?.let { target ->
        BalanceAdjustDialog(
            show = adjustTarget != null,
            customer = adjustTarget ?: target,
            isDark = isDark,
            onDismiss = { adjustTarget = null },
            onConfirm = { amountStr, mode, note ->
                viewModel.adjustBalance(target.id, amountStr, mode, note)
                adjustTarget = null
            },
        )
    }

    AnalyticsDashboardSheet(
        show = showAnalyticsSheet,
        stats = stats,
        currency = settings.defaultCurrency,
        overdueThreshold = settings.overdueAlertThreshold,
        importBatches = importBatches,
        isDark = isDark,
        onDismiss = onDismissAnalytics,
        onSelectCustomer = { viewModel.openCustomerDetail(it.id) },
        onQuickWhatsApp = { viewModel.openSingleWhatsAppChat(it) },
        onOpenContactMatcher = onOpenContactMatcher,
        onOpenOverdueFilter = { viewModel.setCustomerFilter(CustomerFilterTab.OVERDUE) },
        onNavigateToImports = onNavigateToImport,
    )

    // Controlled Safe Delete Confirmation Dialog
    OverlayDialog(
        show = deleteTarget != null,
        title = if (lastDeleteTarget?.isArchived == true) "تأكيد الحذف النهائي" else "حماية البيانات المحاسبية",
        summary = lastDeleteTarget?.let { c ->
            if (c.isArchived) {
                "حذف \"${c.name}\" سيمحو السجل نهائياً بما فيه رصيد (${NormalizationUtils.formatAbsAmount(c.balance)} ${c.currency}) وكافة حركاته."
            } else {
                "يُفضل نقل \"${c.name}\" إلى الأرشيف بدلاً من الحذف للحفاظ على سجل الحركات والديون."
            }
        },
        onDismissRequest = { deleteTarget = null },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            lastDeleteTarget?.let { target ->
                if (!target.isArchived) {
                    PrimaryActionButton(
                        text = "نقل إلى الأرشيف (موصى به)",
                        onClick = {
                            viewModel.setCustomerArchived(target.id, true)
                            deleteTarget = null
                        },
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TextButton(
                    text = "إلغاء",
                    onClick = { deleteTarget = null },
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    text = "حذف نهائي",
                    onClick = {
                        deleteTarget?.let { target ->
                            viewModel.deleteCustomerSafely(
                                customerId = target.id,
                                forceDeleteArchived = target.isArchived,
                            )
                        }
                        deleteTarget = null
                    },
                    colors = ButtonDefaults.textButtonColors(
                        color = RasidSemanticColors.oweBg(isDark),
                        textColor = RasidSemanticColors.oweText(isDark),
                    ),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun CustomersSummaryCard(
    stats: CustomersStats,
    currency: String,
    isDark: Boolean,
    onOpenDashboard: () -> Unit,
    onOpenContactMatcher: () -> Unit,
) {
    val sum = stats.totalReceivable + stats.totalPayable
    val oweFraction = if (sum > 0.0) (stats.totalReceivable / sum).toFloat().coerceIn(0.05f, 0.95f) else 0.5f
    val netPositive = stats.netBalance >= -0.004
    val netColor = when {
        abs(stats.netBalance) < 0.005 -> RasidSemanticColors.settledText(isDark)
        netPositive -> RasidSemanticColors.oweText(isDark)
        else -> RasidSemanticColors.owedToText(isDark)
    }

    AppCard(isDark = isDark) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(DesignTokens.CardPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Hero Net Balance row so user grasps financial standing instantly
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = when {
                            abs(stats.netBalance) < 0.005 -> "صافي المحفظة"
                            netPositive -> "صافي الأرصدة (مستحق لنا)"
                            else -> "صافي الأرصدة (مستحق للعملاء)"
                        },
                        style = RasidTypography.caption,
                        color = RasidSemanticColors.textSecondary(isDark),
                    )
                    Text(
                        text = "${NormalizationUtils.formatAbsAmount(stats.netBalance)} $currency",
                        style = RasidTypography.heroAmount,
                        color = netColor,
                        maxLines = 1,
                    )
                }

                StatusPill(
                    text = "${stats.totalCount} عميل",
                    textColor = RasidSemanticColors.primary(isDark),
                    backgroundColor = RasidSemanticColors.primaryBg(isDark),
                )
            }

            // Two clear Receivable vs Payable columns
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "عليهم (للمتجر) • ${stats.oweCount}",
                        style = RasidTypography.caption,
                        color = RasidSemanticColors.textSecondary(isDark),
                    )
                    Text(
                        text = NormalizationUtils.formatAbsAmount(stats.totalReceivable),
                        style = RasidTypography.kpiAmount,
                        color = RasidSemanticColors.oweText(isDark),
                        maxLines = 1,
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "لهم (عند المتجر) • ${stats.owedToCount}",
                        style = RasidTypography.caption,
                        color = RasidSemanticColors.textSecondary(isDark),
                    )
                    Text(
                        text = NormalizationUtils.formatAbsAmount(stats.totalPayable),
                        style = RasidTypography.kpiAmount,
                        color = RasidSemanticColors.owedToText(isDark),
                        maxLines = 1,
                    )
                }
            }

            if (sum > 0.0) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(50))
                        .background(RasidSemanticColors.owedToBg(isDark)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(oweFraction)
                            .clip(RoundedCornerShape(50))
                            .background(RasidSemanticColors.oweText(isDark)),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .weight(1f)
                            .background(RasidSemanticColors.owedToText(isDark)),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(RasidSemanticColors.subSurface(isDark))
                        .clickable(onClick = onOpenDashboard)
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = AppIcons.TrendingUp,
                        contentDescription = null,
                        tint = RasidSemanticColors.primary(isDark),
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "  الإحصائيات والاتجاهات",
                        style = RasidTypography.badge,
                        color = RasidSemanticColors.primary(isDark),
                        maxLines = 1,
                    )
                }

                if (stats.missingPhoneCount > 0) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(RasidSemanticColors.primaryBg(isDark))
                            .clickable(onClick = onOpenContactMatcher)
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = AppIcons.Contacts,
                            contentDescription = null,
                            tint = RasidSemanticColors.primary(isDark),
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "  ربط أرقام (${stats.missingPhoneCount})",
                            style = RasidTypography.badge,
                            color = RasidSemanticColors.primary(isDark),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OverdueAlertBanner(
    stats: CustomersStats,
    currency: String,
    threshold: Double,
    isDark: Boolean,
    isOverdueFilterActive: Boolean,
    onToggleOverdueFilter: () -> Unit,
    onOpenDashboard: () -> Unit,
) {
    val hasExplicitArrears = stats.arrearsTotalAmount > 0.004
    val accent = if (hasExplicitArrears) RasidSemanticColors.oweText(isDark) else RasidSemanticColors.warningText(isDark)
    val bg = if (hasExplicitArrears) RasidSemanticColors.oweBg(isDark) else RasidSemanticColors.warningBg(isDark)

    AppCard(
        isDark = isDark,
        cornerRadius = 16.dp,
        containerColor = bg,
        borderColor = accent.copy(alpha = 0.25f),
        onClick = onOpenDashboard,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = AppIcons.AlertTriangle,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(19.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    text = "تنبيه متأخرات (${stats.overdueCount} عميل)",
                    style = RasidTypography.sectionHeader,
                    fontSize = 13.sp,
                    color = accent,
                )
                val desc = if (hasExplicitArrears) {
                    "متأخرات ${NormalizationUtils.formatAbsAmount(stats.arrearsTotalAmount)} • إجمالي ${NormalizationUtils.formatAbsAmount(stats.overdueTotalAmount)} $currency"
                } else {
                    "أرصدة ≥ ${NormalizationUtils.formatAbsAmount(threshold)} (${NormalizationUtils.formatAbsAmount(stats.overdueTotalAmount)})"
                }
                Text(
                    text = desc,
                    style = RasidTypography.caption,
                    color = RasidSemanticColors.textSecondary(isDark),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(accent.copy(alpha = 0.16f))
                    .clickable(onClick = onToggleOverdueFilter)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
                Text(
                    text = if (isOverdueFilterActive) "الكل" else "تصفية",
                    style = RasidTypography.badge,
                    color = accent,
                )
            }
        }
    }
}

@Composable
private fun BackupDueStrip(
    lastBackupAt: Long,
    isDark: Boolean,
    onOpenBackup: () -> Unit,
) {
    AppCard(
        isDark = isDark,
        cornerRadius = 16.dp,
        containerColor = RasidSemanticColors.warningBg(isDark),
        borderColor = RasidSemanticColors.warningText(isDark).copy(alpha = 0.25f),
        onClick = onOpenBackup,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = AppIcons.ShieldCheck,
                contentDescription = null,
                tint = RasidSemanticColors.warningText(isDark),
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = if (lastBackupAt <= 0L) "تذكير: لم تحفظ نسخة احتياطية كاملة بعد" else "تذكير دوري: حان موعد أخذ نسخة احتياطية جديدة",
                style = RasidTypography.caption,
                fontWeight = FontWeight.Medium,
                color = RasidSemanticColors.warningText(isDark),
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "نسخ الآن ←",
                style = RasidTypography.badge,
                color = RasidSemanticColors.warningText(isDark),
            )
        }
    }
}

@Composable
private fun CustomerRowCard(
    customer: CustomerEntity,
    isDark: Boolean,
    isOverdueAlert: Boolean,
    onClick: () -> Unit,
) {
    AppCard(
        isDark = isDark,
        cornerRadius = DesignTokens.CardRadius,
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CustomerAvatar(
                name = customer.name,
                balance = customer.balance,
                isDark = isDark,
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = customer.name,
                    style = RasidTypography.cardTitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                // Clean single subtitle line (max 1 concise status tag, avoiding noisy chip clusters)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (customer.phone.isNotEmpty()) {
                        LtrPhoneText(
                            phone = customer.phone,
                            color = RasidSemanticColors.textSecondary(isDark),
                            fontSizeSp = 12f,
                        )
                    } else {
                        Text(
                            text = "بدون رقم",
                            style = RasidTypography.caption,
                            color = RasidSemanticColors.warningText(isDark),
                        )
                    }

                    when {
                        customer.isArchived -> Text(
                            text = "• مؤرشف",
                            style = RasidTypography.badge,
                            color = RasidSemanticColors.textMuted(isDark),
                        )
                        customer.pendingPhoneConfirmation -> Text(
                            text = "• تأكيد رقم",
                            style = RasidTypography.badge,
                            color = RasidSemanticColors.warningText(isDark),
                        )
                        isOverdueAlert -> Text(
                            text = if (customer.arrearsAmount > 0.004) "• متأخر" else "• مرتفع",
                            style = RasidTypography.badge,
                            color = RasidSemanticColors.oweText(isDark),
                        )
                        customer.excludedFromBroadcast -> Text(
                            text = "• مستثنى",
                            style = RasidTypography.badge,
                            color = RasidSemanticColors.textMuted(isDark),
                        )
                    }
                }
            }

            BalanceBadge(
                balance = customer.balance,
                currency = customer.currency,
                isDark = isDark,
                debitBalance = customer.debitBalance,
                creditBalance = customer.creditBalance,
            )
        }
    }
}

@Composable
private fun CustomerDetailSheet(
    show: Boolean,
    customer: CustomerEntity,
    transactions: List<BalanceTransactionEntity>,
    sendLogs: List<SendLogEntity>,
    phoneHistory: List<CustomerPhoneHistoryEntity>,
    isDark: Boolean,
    onDismiss: () -> Unit,
    onAdjustBalance: () -> Unit,
    onSettleDualOffset: () -> Unit,
    onEdit: () -> Unit,
    onWhatsApp: () -> Unit,
    onDial: () -> Unit,
    onConfirmNewPhone: () -> Unit,
    onRevertOldPhone: () -> Unit,
    onToggleExcluded: () -> Unit,
    onToggleArchive: () -> Unit,
    onRequestSafeDelete: () -> Unit,
) {
    var selectedHistoryTab by remember(customer.id) { mutableIntStateOf(0) }
    val dateFmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US) }

    val lastTx = transactions.firstOrNull()
    val totalTxDebits = transactions.filter { it.deltaAmount > 0.004 }.sumOf { it.deltaAmount }
    val totalTxCredits = transactions.filter { it.deltaAmount < -0.004 }.sumOf { abs(it.deltaAmount) }

    OverlayBottomSheet(
        show = show,
        title = customer.name,
        onDismissRequest = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 1. Two-Sided Accounting Summary Card (or clear Net balance card)
            AppCard(isDark = isDark) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (customer.hasDualSides) {
                        Text(
                            text = "كشف طرفي الحساب (بدون خلط)",
                            style = RasidTypography.sectionHeader,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("عليه للمتجر", style = RasidTypography.body, color = RasidSemanticColors.textSecondary(isDark))
                            Text(
                                text = "${NormalizationUtils.formatAbsAmount(customer.debitBalance)} ${customer.currency}",
                                style = RasidTypography.rowAmount,
                                color = RasidSemanticColors.oweText(isDark),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("له عند المتجر", style = RasidTypography.body, color = RasidSemanticColors.textSecondary(isDark))
                            Text(
                                text = "${NormalizationUtils.formatAbsAmount(customer.creditBalance)} ${customer.currency}",
                                style = RasidTypography.rowAmount,
                                color = RasidSemanticColors.owedToText(isDark),
                            )
                        }
                        HorizontalDivider()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("الصافي", style = RasidTypography.cardTitle)
                            BalanceBadge(
                                balance = customer.balance,
                                currency = customer.currency,
                                isDark = isDark,
                                showCurrency = true,
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = "الرصيد الحالي",
                                    style = RasidTypography.caption,
                                    color = RasidSemanticColors.textSecondary(isDark),
                                )
                                if (customer.phone.isNotEmpty()) {
                                    LtrPhoneText(phone = customer.phone, fontSizeSp = 14f)
                                } else {
                                    Text(
                                        text = "بدون رقم هاتف",
                                        style = RasidTypography.badge,
                                        color = RasidSemanticColors.warningText(isDark),
                                    )
                                }
                            }
                            BalanceBadge(
                                balance = customer.balance,
                                currency = customer.currency,
                                isDark = isDark,
                            )
                        }
                    }

                    if (customer.arrearsAmount > 0.004 || customer.currentDebtAmount > 0.004) {
                        HorizontalDivider()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column {
                                Text("المتأخرات المالية", style = RasidTypography.caption, color = RasidSemanticColors.textSecondary(isDark))
                                Text(
                                    text = NormalizationUtils.formatAbsAmount(customer.arrearsAmount),
                                    style = RasidTypography.rowAmount,
                                    fontSize = 14.sp,
                                    color = RasidSemanticColors.oweText(isDark),
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("الذمة المالية", style = RasidTypography.caption, color = RasidSemanticColors.textSecondary(isDark))
                                Text(
                                    text = NormalizationUtils.formatAbsAmount(customer.currentDebtAmount),
                                    style = RasidTypography.rowAmount,
                                    fontSize = 14.sp,
                                )
                            }
                        }
                    }

                    if (customer.notes.isNotEmpty()) {
                        HorizontalDivider()
                        Text(
                            text = customer.notes,
                            style = RasidTypography.caption,
                            color = RasidSemanticColors.textSecondary(isDark),
                        )
                    }
                }
            }

            // Phone Change Confirmation Banner (never lose or silently message unconfirmed number)
            if (customer.pendingPhoneConfirmation) {
                AppCard(
                    isDark = isDark,
                    containerColor = RasidSemanticColors.warningBg(isDark),
                    borderColor = RasidSemanticColors.warningText(isDark).copy(alpha = 0.3f),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "تغيّر رقم الهاتف إلى ${customer.phone}" +
                                if (customer.previousPhone.isNotEmpty()) " (السابق: ${customer.previousPhone})" else "",
                            style = RasidTypography.caption,
                            fontWeight = FontWeight.SemiBold,
                            color = RasidSemanticColors.warningText(isDark),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SecondaryActionButton(
                                text = "تأكيد الجديد ✓",
                                isDark = isDark,
                                containerColor = RasidSemanticColors.owedToText(isDark),
                                textColor = Color.White,
                                onClick = onConfirmNewPhone,
                                modifier = Modifier.weight(1f),
                            )
                            if (customer.previousPhone.isNotEmpty()) {
                                SecondaryActionButton(
                                    text = "استرجاع السابق",
                                    isDark = isDark,
                                    onClick = onRevertOldPhone,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }

            // 2. Prioritized Actions Hierarchy
            // Primary Action (Full Width)
            PrimaryActionButton(
                text = "تسجيل حركة مالية (قبض / قيد)",
                onClick = onAdjustBalance,
            )

            if (customer.hasDualSides) {
                SecondaryActionButton(
                    text = "تسوية ومقاصة الرصيدين (${NormalizationUtils.formatAbsAmount(minOf(customer.debitBalance, customer.creditBalance))})",
                    isDark = isDark,
                    containerColor = RasidSemanticColors.primaryBg(isDark),
                    textColor = RasidSemanticColors.primary(isDark),
                    onClick = onSettleDualOffset,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            // Secondary Row: Statement focus + Contact + Edit
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SecondaryActionButton(
                    text = "واتساب",
                    isDark = isDark,
                    containerColor = RasidSemanticColors.whatsAppBg(isDark),
                    textColor = RasidSemanticColors.whatsAppGreen,
                    onClick = onWhatsApp,
                    modifier = Modifier.weight(1f),
                )
                SecondaryActionButton(
                    text = "اتصال",
                    isDark = isDark,
                    containerColor = RasidSemanticColors.primaryBg(isDark),
                    textColor = RasidSemanticColors.primary(isDark),
                    onClick = onDial,
                    modifier = Modifier.weight(1f),
                )
                SecondaryActionButton(
                    text = "تعديل البيانات",
                    isDark = isDark,
                    onClick = onEdit,
                    modifier = Modifier.weight(1f),
                )
            }

            // 3. Temporal & Cumulative Metrics Card
            AppCard(
                isDark = isDark,
                containerColor = RasidSemanticColors.subSurface(isDark),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("الملخص الزمني والحركات", style = RasidTypography.sectionHeader, fontSize = 13.sp)
                    TemporalRow(
                        label = "آخر حركة مالية",
                        value = lastTx?.let {
                            "${it.type} (${if (it.deltaAmount >= 0) "+" else "-"}${NormalizationUtils.formatAbsAmount(it.deltaAmount)}) • ${dateFmt.format(Date(it.timestamp))}"
                        } ?: "لا توجد حركات مسجلة",
                        isDark = isDark,
                    )
                    TemporalRow(
                        label = "آخر تواصل واتساب",
                        value = customer.lastMessagedAt?.let {
                            val st = when (customer.lastMessageStatus) {
                                "SENT" -> "تم الإرسال"
                                "FAILED" -> "فشل"
                                else -> "تمت المحاولة"
                            }
                            "$st • ${dateFmt.format(Date(it))}"
                        } ?: "لم يُراسل بعد",
                        isDark = isDark,
                    )
                    if (transactions.isNotEmpty()) {
                        TemporalRow(
                            label = "مجموع حركات المدين / الدائن",
                            value = "+${NormalizationUtils.formatAbsAmount(totalTxDebits)} مدين / -${NormalizationUtils.formatAbsAmount(totalTxCredits)} دائن",
                            isDark = isDark,
                        )
                    }
                }
            }

            AppCard(isDark = isDark) {
                SwitchPreference(
                    checked = customer.excludedFromBroadcast,
                    onCheckedChange = { onToggleExcluded() },
                    title = "استثناء من مراسلة واتساب الجماعية",
                )
            }

            // 4. Statement, Messaging Logs & Phone Audit Tabs
            AppCard(isDark = isDark) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TabRow(
                        tabs = listOf(
                            "الحركات (${transactions.size})",
                            "المراسلات (${sendLogs.size})",
                            "الأرقام (${phoneHistory.size})",
                        ),
                        selectedTabIndex = selectedHistoryTab,
                        onTabSelected = { selectedHistoryTab = it },
                        modifier = Modifier.fillMaxWidth(),
                    )

                    when (selectedHistoryTab) {
                        0 -> {
                            if (transactions.isEmpty()) {
                                Text(
                                    text = "لا توجد حركات مالية مسجلة بعد",
                                    style = RasidTypography.caption,
                                    color = RasidSemanticColors.textSecondary(isDark),
                                    modifier = Modifier.padding(6.dp),
                                )
                            } else {
                                transactions.take(20).forEachIndexed { idx, tx ->
                                    if (idx > 0) HorizontalDivider()
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 5.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(tx.type, style = RasidTypography.body, fontWeight = FontWeight.SemiBold)
                                            if (tx.note.isNotBlank()) {
                                                Text(tx.note, style = RasidTypography.caption, color = RasidSemanticColors.textSecondary(isDark))
                                            }
                                            Text(
                                                text = "${dateFmt.format(Date(tx.timestamp))} • الرصيد: ${NormalizationUtils.formatAbsAmount(tx.newBalance)}",
                                                style = RasidTypography.badge,
                                                color = RasidSemanticColors.textMuted(isDark),
                                            )
                                        }
                                        if (abs(tx.deltaAmount) > 0.004) {
                                            val sign = if (tx.deltaAmount >= 0) "+" else "-"
                                            StatusPill(
                                                text = "$sign${NormalizationUtils.formatAbsAmount(tx.deltaAmount)}",
                                                textColor = if (tx.deltaAmount >= 0) RasidSemanticColors.oweText(isDark) else RasidSemanticColors.owedToText(isDark),
                                                backgroundColor = if (tx.deltaAmount >= 0) RasidSemanticColors.oweBg(isDark) else RasidSemanticColors.owedToBg(isDark),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        1 -> {
                            if (sendLogs.isEmpty()) {
                                Text(
                                    text = "لم تُرسل رسائل واتساب لهذا العميل بعد",
                                    style = RasidTypography.caption,
                                    color = RasidSemanticColors.textSecondary(isDark),
                                    modifier = Modifier.padding(6.dp),
                                )
                            } else {
                                sendLogs.take(20).forEachIndexed { idx, log ->
                                    if (idx > 0) HorizontalDivider()
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 5.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            val (label, tc, bg) = when (log.status) {
                                                "SENT" -> Triple("تم الإرسال ✓", RasidSemanticColors.owedToText(isDark), RasidSemanticColors.owedToBg(isDark))
                                                "SKIPPED" -> Triple("تخطي", RasidSemanticColors.warningText(isDark), RasidSemanticColors.warningBg(isDark))
                                                else -> Triple("فشل", RasidSemanticColors.oweText(isDark), RasidSemanticColors.oweBg(isDark))
                                            }
                                            StatusPill(text = label, textColor = tc, backgroundColor = bg)
                                            Text(dateFmt.format(Date(log.timestamp)), style = RasidTypography.badge, color = RasidSemanticColors.textMuted(isDark))
                                        }
                                        if (log.renderedMessage.isNotBlank()) {
                                            Text(
                                                text = log.renderedMessage,
                                                style = RasidTypography.caption,
                                                color = RasidSemanticColors.textSecondary(isDark),
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        else -> {
                            if (phoneHistory.isEmpty()) {
                                Text(
                                    text = "لا يوجد سجل تغييرات لرقم الهاتف",
                                    style = RasidTypography.caption,
                                    color = RasidSemanticColors.textSecondary(isDark),
                                    modifier = Modifier.padding(6.dp),
                                )
                            } else {
                                phoneHistory.forEachIndexed { idx, ph ->
                                    if (idx > 0) HorizontalDivider()
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 5.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(ph.sourceLabel, style = RasidTypography.badge, color = RasidSemanticColors.primary(isDark))
                                            Text(dateFmt.format(Date(ph.timestamp)), style = RasidTypography.badge, color = RasidSemanticColors.textMuted(isDark))
                                        }
                                        val desc = if (ph.oldPhone.isNotEmpty()) "${ph.oldPhone} ← ${ph.newPhone}" else ph.newPhone
                                        LtrPhoneText(phone = desc, fontSizeSp = 12f)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 5. Controlled Archiving & Safe Delete
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SecondaryActionButton(
                    text = if (customer.isArchived) "استعادة من الأرشيف" else "نقل إلى الأرشيف",
                    isDark = isDark,
                    containerColor = RasidSemanticColors.warningBg(isDark),
                    textColor = RasidSemanticColors.warningText(isDark),
                    onClick = onToggleArchive,
                    modifier = Modifier.weight(1.4f),
                )
                SecondaryActionButton(
                    text = "حذف نهائي",
                    isDark = isDark,
                    containerColor = RasidSemanticColors.oweBg(isDark),
                    textColor = RasidSemanticColors.oweText(isDark),
                    onClick = onRequestSafeDelete,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun TemporalRow(label: String, value: String, isDark: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = RasidTypography.caption, color = RasidSemanticColors.textSecondary(isDark))
        Text(
            text = value,
            style = RasidTypography.badge,
            color = RasidSemanticColors.textPrimary(isDark),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private data class PickedContactResult(
    val name: String,
    val phone: String,
    val needsPermission: Boolean = false,
)

private fun extractContactFromUri(context: Context, uri: Uri): PickedContactResult {
    return try {
        val cr = context.contentResolver
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.NORMALIZED_NUMBER,
            ContactsContract.Contacts._ID,
        )
        var pickedName = ""
        var pickedPhone = ""
        var fallbackContactId: String? = null

        cr.query(uri, projection, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val normIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NORMALIZED_NUMBER)
                val idIdx = cursor.getColumnIndex(ContactsContract.Contacts._ID)

                if (nameIdx >= 0) pickedName = cursor.getString(nameIdx).orEmpty().trim()
                if (numIdx >= 0) pickedPhone = cursor.getString(numIdx).orEmpty().trim()
                if (pickedPhone.isBlank() && normIdx >= 0) pickedPhone = cursor.getString(normIdx).orEmpty().trim()
                if (pickedPhone.isBlank() && idIdx >= 0) fallbackContactId = cursor.getString(idIdx)
            }
        }

        if (pickedPhone.isBlank() && !fallbackContactId.isNullOrBlank()) {
            cr.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER,
                ),
                "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?",
                arrayOf(fallbackContactId),
                null,
            )?.use { phoneCursor ->
                if (phoneCursor.moveToFirst()) {
                    val cName = phoneCursor.getString(0).orEmpty().trim()
                    val cNum = phoneCursor.getString(1).orEmpty().trim()
                    if (pickedName.isBlank() && cName.isNotBlank()) pickedName = cName
                    if (cNum.isNotBlank()) pickedPhone = cNum
                }
            }
        }
        PickedContactResult(name = pickedName, phone = pickedPhone)
    } catch (_: SecurityException) {
        PickedContactResult(name = "", phone = "", needsPermission = true)
    } catch (_: Exception) {
        PickedContactResult(name = "", phone = "")
    }
}

@Composable
fun CustomerEditorSheet(
    show: Boolean,
    editingCustomer: CustomerEntity?,
    defaultCurrency: String,
    isDark: Boolean,
    onToast: (String, Boolean) -> Unit,
    onDismiss: () -> Unit,
    onOpenExisting: (CustomerEntity) -> Unit,
    onSave: (
        name: String,
        phone: String,
        debitAmount: String,
        creditAmount: String,
        arrears: String,
        debt: String,
        currency: String,
        notes: String,
        excluded: Boolean,
        callback: (SaveCustomerResult) -> Unit,
    ) -> Unit,
) {
    val context = LocalContext.current
    var name by remember(editingCustomer?.id, show) { mutableStateOf(editingCustomer?.name.orEmpty()) }
    var phone by remember(editingCustomer?.id, show) { mutableStateOf(editingCustomer?.phone.orEmpty()) }
    var debitAmount by remember(editingCustomer?.id, show) {
        mutableStateOf(
            editingCustomer?.takeIf { it.debitBalance > 0.004 }?.debitBalance?.toBigDecimal()?.stripTrailingZeros()?.toPlainString().orEmpty(),
        )
    }
    var creditAmount by remember(editingCustomer?.id, show) {
        mutableStateOf(
            editingCustomer?.takeIf { it.creditBalance > 0.004 }?.creditBalance?.toBigDecimal()?.stripTrailingZeros()?.toPlainString().orEmpty(),
        )
    }
    var arrears by remember(editingCustomer?.id, show) {
        mutableStateOf(
            editingCustomer?.takeIf { it.arrearsAmount != 0.0 }?.arrearsAmount?.toBigDecimal()?.stripTrailingZeros()?.toPlainString().orEmpty(),
        )
    }
    var debt by remember(editingCustomer?.id, show) {
        mutableStateOf(
            editingCustomer?.takeIf { it.currentDebtAmount != 0.0 }?.currentDebtAmount?.toBigDecimal()?.stripTrailingZeros()?.toPlainString().orEmpty(),
        )
    }
    var currency by remember(editingCustomer?.id, show) { mutableStateOf(editingCustomer?.currency ?: defaultCurrency) }
    var notes by remember(editingCustomer?.id, show) { mutableStateOf(editingCustomer?.notes.orEmpty()) }
    var excluded by remember(editingCustomer?.id, show) { mutableStateOf(editingCustomer?.excludedFromBroadcast ?: false) }

    var errorText by remember(editingCustomer?.id, show) { mutableStateOf<String?>(null) }
    var duplicateMatch by remember(editingCustomer?.id, show) { mutableStateOf<CustomerEntity?>(null) }
    var pendingContactUri by remember { mutableStateOf<Uri?>(null) }

    fun applyContactExtraction(res: PickedContactResult) {
        var changed = false
        if (res.name.isNotBlank() && name.isBlank()) {
            name = res.name
            changed = true
        }
        if (res.phone.isNotBlank()) {
            phone = res.phone
            changed = true
        }
        if (changed) {
            errorText = null
            duplicateMatch = null
            val summary = listOf(res.name, res.phone).filter { it.isNotBlank() }.joinToString(" • ")
            onToast("تم جلب: $summary", false)
        } else {
            onToast("جهة الاتصال لا تحتوي على رقم هاتف", true)
        }
    }

    val readContactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val pending = pendingContactUri
        pendingContactUri = null
        if (granted && pending != null) {
            applyContactExtraction(extractContactFromUri(context, pending))
        } else if (!granted) {
            onToast("يلزم إذن جهات الاتصال لقراءة الرقم", true)
        }
    }

    val contactLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { activityResult ->
        if (activityResult.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        val uri = activityResult.data?.data ?: return@rememberLauncherForActivityResult
        val extracted = extractContactFromUri(context, uri)
        if (extracted.needsPermission) {
            pendingContactUri = uri
            readContactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
        } else {
            applyContactExtraction(extracted)
        }
    }

    OverlayBottomSheet(
        show = show,
        title = if (editingCustomer == null) "إضافة عميل" else "تعديل بيانات العميل",
        onDismissRequest = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (errorText != null) {
                AppCard(isDark = isDark, containerColor = RasidSemanticColors.oweBg(isDark)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(errorText!!, style = RasidTypography.body, color = RasidSemanticColors.oweText(isDark), fontWeight = FontWeight.SemiBold)
                        duplicateMatch?.let { dup ->
                            TextButton(text = "فتح العميل المسجل: ${dup.name}", onClick = { onOpenExisting(dup) })
                        }
                    }
                }
            }

            AppFormField(
                value = name,
                onValueChange = {
                    name = it
                    errorText = null
                    duplicateMatch = null
                },
                label = "اسم العميل",
                isDark = isDark,
            )

            AppFormField(
                value = phone,
                onValueChange = {
                    phone = it
                    errorText = null
                    duplicateMatch = null
                },
                label = "رقم الهاتف / واتساب",
                isDark = isDark,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                trailingIcon = {
                    IconButton(
                        onClick = {
                            val pickIntent = Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)
                            runCatching { contactLauncher.launch(pickIntent) }.onFailure {
                                onToast("تعذر فتح جهات الاتصال", true)
                            }
                        },
                        minWidth = 36.dp,
                        minHeight = 36.dp,
                    ) {
                        Icon(
                            imageVector = AppIcons.Contacts,
                            contentDescription = "جهات الاتصال",
                            tint = RasidSemanticColors.primary(isDark),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                },
            )

            // Explicit Dual-Sided Accounting Fields (can record debit, credit, or BOTH simultaneously)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AppFormField(
                    value = debitAmount,
                    onValueChange = { debitAmount = it },
                    label = "عليه للمتجر (مدين)",
                    isDark = isDark,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                )
                AppFormField(
                    value = creditAmount,
                    onValueChange = { creditAmount = it },
                    label = "له عند المتجر (دائن)",
                    isDark = isDark,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                )
            }

            val debNum = abs(NormalizationUtils.parseLocalizedNumber(debitAmount) ?: 0.0)
            val credNum = abs(NormalizationUtils.parseLocalizedNumber(creditAmount) ?: 0.0)
            if (debNum > 0.004 && credNum > 0.004) {
                val net = debNum - credNum
                Text(
                    text = "الصافي المحسوب: ${NormalizationUtils.formatAbsAmount(net)} ${NormalizationUtils.directionLabel(net)}",
                    style = RasidTypography.badge,
                    color = RasidSemanticColors.primary(isDark),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AppFormField(
                    value = arrears,
                    onValueChange = { arrears = it },
                    label = "المتأخرات (اختياري)",
                    isDark = isDark,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                )
                AppFormField(
                    value = debt,
                    onValueChange = { debt = it },
                    label = "الذمة (اختياري)",
                    isDark = isDark,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AppFormField(
                    value = currency,
                    onValueChange = { currency = it },
                    label = "العملة",
                    isDark = isDark,
                    modifier = Modifier.weight(1f),
                )
                AppFormField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = "ملاحظة (اختياري)",
                    isDark = isDark,
                    modifier = Modifier.weight(1.4f),
                )
            }

            AppCard(isDark = isDark) {
                SwitchPreference(
                    checked = excluded,
                    onCheckedChange = { excluded = it },
                    title = "استثناء من مراسلة واتساب",
                )
            }

            PrimaryActionButton(
                text = if (editingCustomer == null) "حفظ العميل" else "حفظ التعديلات",
                onClick = {
                    onSave(
                        name,
                        phone,
                        debitAmount,
                        creditAmount,
                        arrears,
                        debt,
                        currency,
                        notes,
                        excluded,
                    ) { result ->
                        when (result) {
                            is SaveCustomerResult.Success -> onDismiss()
                            is SaveCustomerResult.ValidationError -> {
                                errorText = result.message
                                onToast(result.message, true)
                            }
                            is SaveCustomerResult.DuplicateFound -> {
                                duplicateMatch = result.existingCustomer
                                val msg = if (result.isPhoneDuplicate) {
                                    "رقم الهاتف مسجل مسبقاً لعميل آخر"
                                } else {
                                    "اسم العميل مسجل مسبقاً"
                                }
                                errorText = msg
                                onToast(msg, true)
                            }
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun BalanceAdjustDialog(
    show: Boolean,
    customer: CustomerEntity,
    isDark: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (amount: String, mode: FinancialAdjustmentMode, note: String) -> Unit,
) {
    val modes = listOf(
        FinancialAdjustmentMode.PAYMENT_RECEIVED,
        FinancialAdjustmentMode.ADD_DEBIT,
        FinancialAdjustmentMode.ADD_CREDIT,
    )
    var selectedModeIdx by remember(customer.id, show) { mutableIntStateOf(0) }
    var amount by remember(customer.id, show) { mutableStateOf("") }
    var note by remember(customer.id, show) { mutableStateOf("") }

    OverlayDialog(
        show = show,
        title = "حركة مالية — ${customer.name}",
        onDismissRequest = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TabRow(
                tabs = listOf("قبض / دفعة", "عليه (+)", "له (+)"),
                selectedTabIndex = selectedModeIdx,
                onTabSelected = { selectedModeIdx = it },
            )
            AppFormField(
                value = amount,
                onValueChange = { amount = it },
                label = "المبلغ (${customer.currency})",
                isDark = isDark,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            AppFormField(
                value = note,
                onValueChange = { note = it },
                label = "البيان / ملاحظة (اختياري)",
                isDark = isDark,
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
                val mode = modes[selectedModeIdx]
                TextButton(
                    text = "تأكيد القيد",
                    onClick = { onConfirm(amount, mode, note) },
                    enabled = (NormalizationUtils.parseLocalizedNumber(amount) ?: 0.0) > 0.0,
                    colors = ButtonDefaults.textButtonColors(
                        color = if (mode == FinancialAdjustmentMode.ADD_DEBIT) {
                            RasidSemanticColors.oweBg(isDark)
                        } else {
                            RasidSemanticColors.owedToBg(isDark)
                        },
                        textColor = if (mode == FinancialAdjustmentMode.ADD_DEBIT) {
                            RasidSemanticColors.oweText(isDark)
                        } else {
                            RasidSemanticColors.owedToText(isDark)
                        },
                    ),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
