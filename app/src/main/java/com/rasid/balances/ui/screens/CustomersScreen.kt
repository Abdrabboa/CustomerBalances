package com.rasid.balances.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rasid.balances.automation.AutomationMode
import com.rasid.balances.data.local.BalanceTransactionEntity
import com.rasid.balances.data.local.CustomerEntity
import com.rasid.balances.data.local.CustomerPhoneHistoryEntity
import com.rasid.balances.data.local.SendLogEntity
import com.rasid.balances.data.prefs.WhatsAppAppMode
import com.rasid.balances.data.repository.FinancialAdjustmentMode
import com.rasid.balances.data.repository.SaveCustomerResult
import com.rasid.balances.ui.components.AppCard
import com.rasid.balances.ui.components.AppFormField
import com.rasid.balances.ui.components.AppIcons
import com.rasid.balances.ui.components.BalanceBadge
import com.rasid.balances.ui.components.CustomerAvatar
import com.rasid.balances.ui.components.EmptyStateCard
import com.rasid.balances.ui.components.FilterChipPill
import com.rasid.balances.ui.components.FintechBottomSheet
import com.rasid.balances.ui.components.FintechCheckCircle
import com.rasid.balances.ui.components.FintechDialog
import com.rasid.balances.ui.components.FintechDivider
import com.rasid.balances.ui.components.FintechInlineTextButton
import com.rasid.balances.ui.components.FintechSectionTitle
import com.rasid.balances.ui.components.FintechSegmentedBar
import com.rasid.balances.ui.components.FintechSquircleTile
import com.rasid.balances.ui.components.FintechSwitchRow
import com.rasid.balances.ui.components.HeroObsidianCard
import com.rasid.balances.ui.components.LtrPhoneText
import com.rasid.balances.ui.components.MiuixSearchField
import com.rasid.balances.ui.components.PrimaryActionButton
import com.rasid.balances.ui.components.SecondaryActionButton
import com.rasid.balances.ui.components.StatusPill
import com.rasid.balances.ui.theme.DesignTokens
import com.rasid.balances.ui.theme.RasidPalette
import com.rasid.balances.ui.theme.RasidSemanticColors
import com.rasid.balances.ui.theme.RasidTypography
import com.rasid.balances.ui.viewmodel.CustomerFilterTab
import com.rasid.balances.ui.viewmodel.MainViewModel
import com.rasid.balances.util.BalanceDirection
import com.rasid.balances.util.NormalizationUtils
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/**
 * Calm, focused Customers directory screen.
 * All portfolio KPIs, alert banners, and secondary tools live cleanly on HomeScreen.
 */
@Composable
fun CustomersScreen(
    viewModel: MainViewModel,
    isDark: Boolean,
    onNavigateToImport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val customers by viewModel.filteredCustomers.collectAsState()
    val stats by viewModel.customerStats.collectAsState()
    val search by viewModel.customerSearch.collectAsState()
    val filter by viewModel.customerFilter.collectAsState()
    val sortOrder by viewModel.customerSort.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val availableCurrencies by viewModel.availableCurrencies.collectAsState()

    var selectedCustomerIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showBatchDeleteDialog by remember { mutableStateOf(false) }

    val selectionMode = selectedCustomerIds.isNotEmpty()
    val toggleCustomerSelection: (Long) -> Unit = { id ->
        selectedCustomerIds = if (id in selectedCustomerIds) {
            selectedCustomerIds - id
        } else {
            selectedCustomerIds + id
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = DesignTokens.ScreenMargin,
            end = DesignTokens.ScreenMargin,
            top = 6.dp,
            bottom = 128.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (selectionMode) {
            item(key = "selection_bar") {
                val visibleIds = customers.map { it.id }.toSet()
                val allVisibleSelected = visibleIds.isNotEmpty() && visibleIds.all { it in selectedCustomerIds }
                HeroObsidianCard(isDark = isDark) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${selectedCustomerIds.size} محدد",
                            style = RasidTypography.cardTitle,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SelectionCircleIconButton(
                                icon = AppIcons.CheckSquare,
                                contentDescription = if (allVisibleSelected) "إلغاء الكل" else "تحديد الكل",
                                containerColor = if (allVisibleSelected) Color.White else Color.White.copy(alpha = 0.16f),
                                iconTint = if (allVisibleSelected) RasidPalette.HeroObsidianStartLight else Color.White,
                                onClick = {
                                    selectedCustomerIds = if (allVisibleSelected) {
                                        emptySet()
                                    } else {
                                        selectedCustomerIds + visibleIds
                                    }
                                },
                            )
                            if (filter != CustomerFilterTab.ARCHIVED) {
                                SelectionCircleIconButton(
                                    icon = AppIcons.Archive,
                                    contentDescription = "أرشفة المحدد",
                                    containerColor = Color.White.copy(alpha = 0.16f),
                                    iconTint = Color.White,
                                    onClick = {
                                        viewModel.archiveCustomersBatch(selectedCustomerIds)
                                        selectedCustomerIds = emptySet()
                                    },
                                )
                            }
                            SelectionCircleIconButton(
                                icon = AppIcons.Trash,
                                contentDescription = "حذف المحدد",
                                containerColor = RasidPalette.DebitDark,
                                iconTint = Color.White,
                                onClick = { showBatchDeleteDialog = true },
                            )
                            SelectionCircleIconButton(
                                icon = AppIcons.Close,
                                contentDescription = "إلغاء التحديد",
                                containerColor = Color.White.copy(alpha = 0.16f),
                                iconTint = Color.White,
                                onClick = { selectedCustomerIds = emptySet() },
                            )
                        }
                    }
                }
            }
        }

        item(key = "search_filters") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                    if (customers.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .then(
                                    if (!isDark) {
                                        Modifier.shadow(5.dp, CircleShape, clip = false, ambientColor = Color(0x160F172A))
                                    } else Modifier,
                                )
                                .clip(CircleShape)
                                .background(
                                    if (selectionMode) RasidSemanticColors.primary(isDark) else RasidSemanticColors.cardSurface(isDark),
                                )
                                .border(
                                    0.8.dp,
                                    if (selectionMode) RasidSemanticColors.primary(isDark) else RasidSemanticColors.border(isDark),
                                    CircleShape,
                                )
                                .clickable(role = Role.Button) {
                                    selectedCustomerIds = if (selectionMode) {
                                        emptySet()
                                    } else {
                                        setOf(customers.first().id)
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = AppIcons.CheckSquare,
                                contentDescription = if (selectionMode) "إنهاء التحديد" else "تحديد متعدد",
                                tint = if (selectionMode) Color.White else RasidSemanticColors.textPrimary(isDark),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .then(
                                if (!isDark) {
                                    Modifier.shadow(5.dp, CircleShape, clip = false, ambientColor = Color(0x200F172A))
                                } else Modifier,
                            )
                            .clip(CircleShape)
                            .background(if (isDark) RasidSemanticColors.primary(true) else RasidPalette.HeroObsidianStartLight)
                            .clickable(onClick = viewModel::cycleCustomerSort),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = AppIcons.ArrowUpDown,
                            contentDescription = "ترتيب: ${sortOrder.label}",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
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

                FintechSectionTitle(
                    title = if (filter == CustomerFilterTab.ALL) {
                        "العملاء (${customers.size})"
                    } else {
                        "${filter.label} (${customers.size})"
                    },
                    isDark = isDark,
                    actionText = "الترتيب: ${sortOrder.label}",
                    onActionClick = viewModel::cycleCustomerSort,
                )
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
                val isSelected = customer.id in selectedCustomerIds
                CustomerRowCard(
                    customer = customer,
                    isDark = isDark,
                    isOverdueAlert = viewModel.isCustomerOverdueAlert(customer, settings.overdueAlertThreshold),
                    defaultCountryCode = settings.defaultCountryCode,
                    showCurrency = availableCurrencies.size > 1 || customer.currency != settings.defaultCurrency,
                    isSelectionMode = selectionMode,
                    isSelected = isSelected,
                    onClick = {
                        if (selectionMode) {
                            toggleCustomerSelection(customer.id)
                        } else {
                            viewModel.openCustomerDetail(customer.id)
                        }
                    },
                    onLongClick = { toggleCustomerSelection(customer.id) },
                )
            }
        }
    }

    val selectedBalanceProtectedCount = remember(customers, selectedCustomerIds) {
        customers.count { c ->
            c.id in selectedCustomerIds && !c.isArchived &&
                (abs(c.balance) > 0.004 || c.debitBalance > 0.004 || c.creditBalance > 0.004)
        }
    }
    FintechDialog(
        show = showBatchDeleteDialog,
        title = "حذف ${selectedCustomerIds.size} عميل",
        summary = if (selectedBalanceProtectedCount > 0) {
            "سيُحتفظ بـ $selectedBalanceProtectedCount لديهم أرصدة نشطة دون حذف (انقلهم للأرشيف أولاً)."
        } else {
            "سيتم حذف المحددين نهائياً."
        },
        isDark = isDark,
        onDismissRequest = { showBatchDeleteDialog = false },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SecondaryActionButton(
                    text = "إلغاء",
                    isDark = isDark,
                    onClick = { showBatchDeleteDialog = false },
                    modifier = Modifier.weight(1f),
                )
                if (filter != CustomerFilterTab.ARCHIVED) {
                    SecondaryActionButton(
                        text = "أرشفة فقط",
                        isDark = isDark,
                        containerColor = RasidSemanticColors.primaryBg(isDark),
                        textColor = RasidSemanticColors.primary(isDark),
                        onClick = {
                            viewModel.archiveCustomersBatch(selectedCustomerIds)
                            selectedCustomerIds = emptySet()
                            showBatchDeleteDialog = false
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            SecondaryActionButton(
                text = "حذف نهائي (${selectedCustomerIds.size})",
                isDark = isDark,
                containerColor = RasidSemanticColors.oweBg(isDark),
                textColor = RasidSemanticColors.oweText(isDark),
                onClick = {
                    viewModel.deleteCustomersBatch(selectedCustomerIds)
                    selectedCustomerIds = emptySet()
                    showBatchDeleteDialog = false
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/**
 * Shared Customer Modals (Detail Sheet, Add/Edit Sheet, Balance Adjust Dialog, Safe Delete Dialog)
 * hosted above tabs so HomeScreen and CustomersScreen open them instantaneously.
 */
@Composable
fun CustomerModalsHost(
    viewModel: MainViewModel,
    isDark: Boolean,
    showEditorSheet: Boolean,
    editingCustomer: CustomerEntity?,
    onOpenEditor: (CustomerEntity?) -> Unit,
    onDismissEditor: () -> Unit,
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsState()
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

    lastDetailCustomer?.let { customer ->
        val currentCust = detailCustomer ?: customer
        val isSmsMode = (viewModel.selectedMessagingMode.collectAsState().value == AutomationMode.SMS_DIRECT) ||
            (settings.whatsAppAppMode == WhatsAppAppMode.SMS_DIRECT && viewModel.selectedMessagingMode.collectAsState().value == null)
        CustomerDetailSheet(
            show = detailCustomer != null,
            customer = currentCust,
            transactions = transactions,
            sendLogs = customerSendLogs,
            phoneHistory = customerPhoneHistory,
            isSmsDirectMode = isSmsMode,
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
                    viewModel.showToastMessage("لا يوجد رقم هاتف مسجل", isError = true)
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
        defaultCountryCode = settings.defaultCountryCode,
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
                val ok = viewModel.adjustBalance(target.id, amountStr, mode, note)
                if (ok) adjustTarget = null
            },
        )
    }

    FintechDialog(
        show = deleteTarget != null,
        title = if (lastDeleteTarget?.isArchived == true) "حذف نهائي" else "حماية البيانات",
        summary = lastDeleteTarget?.let { c ->
            if (c.isArchived) {
                "حذف \"${c.name}\" نهائياً؟"
            } else {
                "انقل \"${c.name}\" للأرشيف للحفاظ على سجلاته."
            }
        },
        isDark = isDark,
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
                SecondaryActionButton(
                    text = "إلغاء",
                    isDark = isDark,
                    onClick = { deleteTarget = null },
                    modifier = Modifier.weight(1f),
                )
                SecondaryActionButton(
                    text = "حذف نهائي",
                    isDark = isDark,
                    containerColor = RasidSemanticColors.oweBg(isDark),
                    textColor = RasidSemanticColors.oweText(isDark),
                    onClick = {
                        deleteTarget?.let { target ->
                            viewModel.deleteCustomerSafely(
                                customerId = target.id,
                                forceDeleteArchived = target.isArchived,
                            )
                        }
                        deleteTarget = null
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun SelectionCircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    containerColor: Color,
    iconTint: Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(containerColor),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = iconTint,
                modifier = Modifier.size(17.dp),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun CustomerRowCard(
    customer: CustomerEntity,
    isDark: Boolean,
    isOverdueAlert: Boolean,
    defaultCountryCode: String = "967",
    showCurrency: Boolean = false,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
) {
    AppCard(
        isDark = isDark,
        cornerRadius = DesignTokens.CardRadius,
        borderColor = if (isSelected) RasidSemanticColors.primary(isDark) else RasidSemanticColors.border(isDark),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(DesignTokens.CardRadius))
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick,
                )
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (isSelectionMode) {
                FintechCheckCircle(
                    checked = isSelected,
                    onToggle = onClick,
                    isDark = isDark,
                )
            }

            CustomerAvatar(
                name = customer.name,
                balance = customer.balance,
                isDark = isDark,
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = customer.name,
                    style = RasidTypography.cardTitle,
                    color = RasidSemanticColors.textPrimary(isDark),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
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

                    val badges = buildList {
                        if (customer.isArchived) add("• مؤرشف" to RasidSemanticColors.textMuted(isDark))
                        if (customer.pendingPhoneConfirmation) add("• تأكيد رقم" to RasidSemanticColors.warningText(isDark))
                        if (NormalizationUtils.isLikelyIncompleteMobilePhone(customer.normalizedPhone, defaultCountryCode)) {
                            add("• رقم ناقص" to RasidSemanticColors.warningText(isDark))
                        }
                        if (isOverdueAlert && !customer.isArchived) {
                            add((if (customer.arrearsAmount > 0.004) "• متأخر" else "• مرتفع") to RasidSemanticColors.oweText(isDark))
                        }
                        if (customer.excludedFromBroadcast) add("• مستثنى" to RasidSemanticColors.textMuted(isDark))
                    }
                    badges.take(3).forEach { (badgeLabel, badgeColor) ->
                        Text(
                            text = badgeLabel,
                            style = RasidTypography.badge,
                            color = badgeColor,
                        )
                    }
                }
            }

            BalanceBadge(
                balance = customer.balance,
                currency = customer.currency,
                isDark = isDark,
                showCurrency = showCurrency,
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
    isSmsDirectMode: Boolean,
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
    var showAllTransactions by remember(customer.id) { mutableStateOf(false) }
    var showAllLogs by remember(customer.id) { mutableStateOf(false) }
    val dateFmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US) }

    val lastTx = transactions.firstOrNull()
    val totalTxDebits = transactions.filter { it.deltaAmount > 0.004 }.sumOf { it.deltaAmount }
    val totalTxCredits = transactions.filter { it.deltaAmount < -0.004 }.sumOf { abs(it.deltaAmount) }

    FintechBottomSheet(
        show = show,
        title = customer.name,
        isDark = isDark,
        onDismissRequest = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 1. Obsidian Fintech Hero Card inside Customer Detail Sheet
            HeroObsidianCard(isDark = isDark) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "صافي رصيد العميل",
                                style = RasidTypography.caption,
                                color = Color.White.copy(alpha = 0.72f),
                            )
                            Text(
                                text = "${NormalizationUtils.formatAbsAmount(customer.balance)} ${customer.currency}",
                                style = RasidTypography.heroAmount,
                                color = Color.White,
                            )
                        }
                        val dirLabel = NormalizationUtils.directionLabel(customer.balance)
                        val dirTint = when (NormalizationUtils.directionOf(customer.balance)) {
                            BalanceDirection.DEBIT_ON_CUSTOMER -> RasidPalette.DebitDark
                            BalanceDirection.CREDIT_TO_CUSTOMER -> RasidPalette.CreditDark
                            BalanceDirection.SETTLED -> Color.White
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(dirTint.copy(alpha = 0.18f))
                                .padding(horizontal = 12.dp, vertical = 5.dp),
                        ) {
                            Text(text = dirLabel, style = RasidTypography.badge, color = dirTint)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (customer.phone.isNotEmpty()) {
                            LtrPhoneText(
                                phone = customer.phone,
                                color = Color.White.copy(alpha = 0.85f),
                                fontSizeSp = 13.5f,
                            )
                        } else {
                            Text(
                                text = "بدون رقم هاتف",
                                style = RasidTypography.badge,
                                color = RasidPalette.WarningDark,
                            )
                        }
                        if (customer.isArchived) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(Color.White.copy(alpha = 0.14f))
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                            ) {
                                Text("مؤرشف", style = RasidTypography.badge, color = Color.White.copy(alpha = 0.85f))
                            }
                        }
                    }

                    if (customer.hasDualSides) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color.White.copy(alpha = 0.09f))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text("عليه", style = RasidTypography.badge, color = Color.White.copy(alpha = 0.7f))
                                Text(
                                    text = "${NormalizationUtils.formatAbsAmount(customer.debitBalance)} ${customer.currency}",
                                    style = RasidTypography.rowAmount,
                                    color = RasidPalette.DebitDark,
                                )
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color.White.copy(alpha = 0.09f))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text("له", style = RasidTypography.badge, color = Color.White.copy(alpha = 0.7f))
                                Text(
                                    text = "${NormalizationUtils.formatAbsAmount(customer.creditBalance)} ${customer.currency}",
                                    style = RasidTypography.rowAmount,
                                    color = RasidPalette.CreditDark,
                                )
                            }
                        }
                    }

                    if (customer.arrearsAmount > 0.004 || customer.currentDebtAmount > 0.004) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.White.copy(alpha = 0.08f))
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column {
                                Text("المتأخرات", style = RasidTypography.badge, color = Color.White.copy(alpha = 0.65f))
                                Text(
                                    text = NormalizationUtils.formatAbsAmount(customer.arrearsAmount),
                                    style = RasidTypography.rowAmount,
                                    color = RasidPalette.DebitDark,
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("الذمة", style = RasidTypography.badge, color = Color.White.copy(alpha = 0.65f))
                                Text(
                                    text = NormalizationUtils.formatAbsAmount(customer.currentDebtAmount),
                                    style = RasidTypography.rowAmount,
                                    color = Color.White,
                                )
                            }
                        }
                    }

                    if (customer.notes.isNotEmpty()) {
                        Text(
                            text = customer.notes,
                            style = RasidTypography.caption,
                            color = Color.White.copy(alpha = 0.78f),
                        )
                    }
                }
            }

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
                            text = "تغيّر الرقم إلى ${customer.phone}" +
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

            PrimaryActionButton(
                text = "تسجيل حركة",
                onClick = onAdjustBalance,
            )

            if (customer.hasDualSides) {
                SecondaryActionButton(
                    text = "مقاصة (${NormalizationUtils.formatAbsAmount(minOf(customer.debitBalance, customer.creditBalance))})",
                    isDark = isDark,
                    containerColor = RasidSemanticColors.primaryBg(isDark),
                    textColor = RasidSemanticColors.primary(isDark),
                    onClick = onSettleDualOffset,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                FintechSquircleTile(
                    title = if (isSmsDirectMode) "SMS" else "واتساب",
                    icon = if (isSmsDirectMode) AppIcons.Sms else AppIcons.MessageCircle,
                    tint = if (isSmsDirectMode) RasidSemanticColors.primary(isDark) else RasidSemanticColors.whatsAppGreen,
                    iconBg = if (isSmsDirectMode) RasidSemanticColors.primaryBg(isDark) else RasidSemanticColors.whatsAppBg(isDark),
                    isDark = isDark,
                    onClick = onWhatsApp,
                    modifier = Modifier.weight(1f),
                )
                FintechSquircleTile(
                    title = "اتصال",
                    icon = AppIcons.Phone,
                    tint = RasidSemanticColors.primary(isDark),
                    iconBg = RasidSemanticColors.primaryBg(isDark),
                    isDark = isDark,
                    onClick = onDial,
                    modifier = Modifier.weight(1f),
                )
                FintechSquircleTile(
                    title = "تعديل",
                    icon = AppIcons.Edit,
                    tint = RasidSemanticColors.textPrimary(isDark),
                    iconBg = RasidSemanticColors.subSurface(isDark),
                    isDark = isDark,
                    onClick = onEdit,
                    modifier = Modifier.weight(1f),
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
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("الملخص الزمني", style = RasidTypography.sectionHeader, fontSize = 13.sp)
                    TemporalRow(
                        label = "آخر حركة مالية",
                        value = lastTx?.let {
                            "${it.type} (${if (it.deltaAmount >= 0) "+" else "-"}${NormalizationUtils.formatAbsAmount(it.deltaAmount)}) • ${dateFmt.format(Date(it.timestamp))}"
                        } ?: "لا توجد حركات",
                        isDark = isDark,
                    )
                    TemporalRow(
                        label = "آخر تواصل",
                        value = customer.lastMessagedAt?.let {
                            val st = when (customer.lastMessageStatus) {
                                "SENT" -> "تم الإرسال (واتساب)"
                                "SMS_SENT" -> "تم الإرسال (SMS)"
                                "FAILED" -> "فشل"
                                else -> "تمت المحاولة"
                            }
                            "$st • ${dateFmt.format(Date(it))}"
                        } ?: "لم يُراسل بعد",
                        isDark = isDark,
                    )
                    if (transactions.isNotEmpty()) {
                        TemporalRow(
                            label = "مجموع الحركات",
                            value = "+${NormalizationUtils.formatAbsAmount(totalTxDebits)} مدين / -${NormalizationUtils.formatAbsAmount(totalTxCredits)} دائن",
                            isDark = isDark,
                        )
                    }
                }
            }

            AppCard(isDark = isDark) {
                FintechSwitchRow(
                    title = "استثناء من مراسلة واتساب",
                    checked = customer.excludedFromBroadcast,
                    onCheckedChange = { onToggleExcluded() },
                    isDark = isDark,
                )
            }

            AppCard(isDark = isDark) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FintechSegmentedBar(
                        tabs = listOf(
                            "الحركات (${transactions.size})",
                            "المراسلات (${sendLogs.size})",
                            "الأرقام (${phoneHistory.size})",
                        ),
                        selectedIndex = selectedHistoryTab,
                        onSelect = { selectedHistoryTab = it },
                        isDark = isDark,
                    )

                    when (selectedHistoryTab) {
                        0 -> {
                            if (transactions.isEmpty()) {
                                Text(
                                    text = "لا توجد حركات مسجلة",
                                    style = RasidTypography.caption,
                                    color = RasidSemanticColors.textSecondary(isDark),
                                    modifier = Modifier.padding(6.dp),
                                )
                            } else {
                                val visibleTxs = if (showAllTransactions) transactions else transactions.take(20)
                                visibleTxs.forEachIndexed { idx, tx ->
                                    val dotColor = when {
                                        tx.deltaAmount > 0.004 -> RasidSemanticColors.oweText(isDark)
                                        tx.deltaAmount < -0.004 -> RasidSemanticColors.owedToText(isDark)
                                        else -> RasidSemanticColors.primary(isDark)
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.Top,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier.padding(top = 4.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(10.dp)
                                                    .clip(CircleShape)
                                                    .background(dotColor),
                                            )
                                            if (idx < visibleTxs.lastIndex) {
                                                Box(
                                                    modifier = Modifier
                                                        .padding(top = 3.dp)
                                                        .width(1.5.dp)
                                                        .height(32.dp)
                                                        .background(RasidSemanticColors.border(isDark)),
                                                )
                                            }
                                        }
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
                                                textColor = dotColor,
                                                backgroundColor = if (tx.deltaAmount >= 0) RasidSemanticColors.oweBg(isDark) else RasidSemanticColors.owedToBg(isDark),
                                            )
                                        }
                                    }
                                }
                                if (transactions.size > 20) {
                                    FintechInlineTextButton(
                                        text = if (showAllTransactions) "عرض أقل" else "عرض الكل (${transactions.size})",
                                        color = RasidSemanticColors.primary(isDark),
                                        onClick = { showAllTransactions = !showAllTransactions },
                                        modifier = Modifier.align(Alignment.CenterHorizontally),
                                    )
                                }
                            }
                        }
                        1 -> {
                            if (sendLogs.isEmpty()) {
                                Text(
                                    text = "لم تُرسل رسائل بعد",
                                    style = RasidTypography.caption,
                                    color = RasidSemanticColors.textSecondary(isDark),
                                    modifier = Modifier.padding(6.dp),
                                )
                            } else {
                                val visibleLogs = if (showAllLogs) sendLogs else sendLogs.take(20)
                                visibleLogs.forEachIndexed { idx, log ->
                                    if (idx > 0) FintechDivider(isDark = isDark)
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 6.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            val (label, tc, bg) = when (log.status) {
                                                "SENT" -> Triple("تم ✓", RasidSemanticColors.owedToText(isDark), RasidSemanticColors.owedToBg(isDark))
                                                "SMS_SENT" -> Triple("SMS ✓", RasidSemanticColors.primary(isDark), RasidSemanticColors.primaryBg(isDark))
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
                                if (sendLogs.size > 20) {
                                    FintechInlineTextButton(
                                        text = if (showAllLogs) "عرض أقل" else "عرض الكل (${sendLogs.size})",
                                        color = RasidSemanticColors.primary(isDark),
                                        onClick = { showAllLogs = !showAllLogs },
                                        modifier = Modifier.align(Alignment.CenterHorizontally),
                                    )
                                }
                            }
                        }
                        else -> {
                            if (phoneHistory.isEmpty()) {
                                Text(
                                    text = "لا يوجد سجل تغييرات",
                                    style = RasidTypography.caption,
                                    color = RasidSemanticColors.textSecondary(isDark),
                                    modifier = Modifier.padding(6.dp),
                                )
                            } else {
                                phoneHistory.forEachIndexed { idx, ph ->
                                    if (idx > 0) FintechDivider(isDark = isDark)
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 6.dp),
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

/**
 * Clean, modern Fintech Add/Edit Customer BottomSheet with concise fields and zero verbose text.
 */
@Composable
fun CustomerEditorSheet(
    show: Boolean,
    editingCustomer: CustomerEntity?,
    defaultCurrency: String,
    defaultCountryCode: String = "967",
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

    val initialSideMode = remember(editingCustomer?.id, show) {
        when {
            editingCustomer == null -> 0
            editingCustomer.debitBalance > 0.004 && editingCustomer.creditBalance > 0.004 -> 2
            editingCustomer.creditBalance > 0.004 -> 1
            else -> 0
        }
    }
    var balanceSideMode by remember(editingCustomer?.id, show) { mutableIntStateOf(initialSideMode) }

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

    val hasAdvancedValues = remember(editingCustomer?.id, show) {
        editingCustomer != null && (
            editingCustomer.arrearsAmount > 0.004 ||
                editingCustomer.currentDebtAmount > 0.004 ||
                editingCustomer.notes.isNotBlank() ||
                editingCustomer.excludedFromBroadcast ||
                editingCustomer.currency != defaultCurrency
            )
    }
    var showAdvanced by remember(editingCustomer?.id, show) { mutableStateOf(hasAdvancedValues) }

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
            onToast("لا يوجد رقم في جهة الاتصال", true)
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
            onToast("يلزم إذن جهات الاتصال", true)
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

    FintechBottomSheet(
        show = show,
        title = if (editingCustomer == null) "عميل جديد" else "تعديل العميل",
        isDark = isDark,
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
                AppCard(
                    isDark = isDark,
                    containerColor = RasidSemanticColors.oweBg(isDark),
                    borderColor = RasidSemanticColors.oweText(isDark).copy(alpha = 0.28f),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = errorText!!,
                            style = RasidTypography.caption,
                            color = RasidSemanticColors.oweText(isDark),
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                        duplicateMatch?.let { dup ->
                            FintechInlineTextButton(
                                text = "فتح الملف",
                                color = RasidSemanticColors.primary(isDark),
                                onClick = { onOpenExisting(dup) },
                            )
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
                label = "الاسم",
                placeholder = "الاسم الكامل",
                isDark = isDark,
            )

            AppFormField(
                value = phone,
                onValueChange = {
                    phone = it
                    errorText = null
                    duplicateMatch = null
                },
                label = "رقم الهاتف",
                placeholder = "مثال: 77xxxxxxx",
                isDark = isDark,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                trailingIcon = {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(RasidSemanticColors.primaryBg(isDark))
                            .clickable {
                                val pickIntent = Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)
                                runCatching { contactLauncher.launch(pickIntent) }.onFailure {
                                    onToast("تعذر فتح جهات الاتصال", true)
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = AppIcons.Contacts,
                            contentDescription = "جهات الاتصال",
                            tint = RasidSemanticColors.primary(isDark),
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "جهات الاتصال",
                            style = RasidTypography.badge,
                            color = RasidSemanticColors.primary(isDark),
                        )
                    }
                },
            )

            val typedNormalizedPhone = remember(phone, defaultCountryCode) {
                if (phone.isBlank()) "" else NormalizationUtils.normalizePhone(phone, defaultCountryCode)
            }
            if (typedNormalizedPhone.isNotEmpty() &&
                NormalizationUtils.isLikelyIncompleteMobilePhone(typedNormalizedPhone, defaultCountryCode)
            ) {
                Text(
                    text = "تنبيه: يبدو أن رقم الجوال ناقص (أرقام الجوال عادة 9 أرقام)",
                    style = RasidTypography.badge,
                    color = RasidSemanticColors.warningText(isDark),
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "الرصيد",
                    style = RasidTypography.badge,
                    color = RasidSemanticColors.textSecondary(isDark),
                    modifier = Modifier.padding(horizontal = 4.dp),
                )

                FintechSegmentedBar(
                    tabs = listOf("عليه (لنا)", "له (علينا)", "الطرفين"),
                    selectedIndex = balanceSideMode,
                    onSelect = { newMode ->
                        if (balanceSideMode == 0 && newMode == 1 && creditAmount.isBlank() && debitAmount.isNotBlank()) {
                            creditAmount = debitAmount
                            debitAmount = ""
                        } else if (balanceSideMode == 1 && newMode == 0 && debitAmount.isBlank() && creditAmount.isNotBlank()) {
                            debitAmount = creditAmount
                            creditAmount = ""
                        }
                        balanceSideMode = newMode
                    },
                    isDark = isDark,
                )

                when (balanceSideMode) {
                    0 -> AppFormField(
                        value = debitAmount,
                        onValueChange = { debitAmount = it },
                        label = "",
                        placeholder = "0.00",
                        showLabelAbove = false,
                        isDark = isDark,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        trailingIcon = {
                            StatusPill(
                                text = currency.ifBlank { defaultCurrency },
                                textColor = RasidSemanticColors.oweText(isDark),
                                backgroundColor = RasidSemanticColors.oweBg(isDark),
                            )
                        },
                    )
                    1 -> AppFormField(
                        value = creditAmount,
                        onValueChange = { creditAmount = it },
                        label = "",
                        placeholder = "0.00",
                        showLabelAbove = false,
                        isDark = isDark,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        trailingIcon = {
                            StatusPill(
                                text = currency.ifBlank { defaultCurrency },
                                textColor = RasidSemanticColors.owedToText(isDark),
                                backgroundColor = RasidSemanticColors.owedToBg(isDark),
                            )
                        },
                    )
                    else -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            AppFormField(
                                value = debitAmount,
                                onValueChange = { debitAmount = it },
                                label = "عليه (لنا)",
                                placeholder = "0.00",
                                isDark = isDark,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.weight(1f),
                            )
                            AppFormField(
                                value = creditAmount,
                                onValueChange = { creditAmount = it },
                                label = "له (علينا)",
                                placeholder = "0.00",
                                isDark = isDark,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.weight(1f),
                            )
                        }
                        val debNum = abs(NormalizationUtils.parseLocalizedNumber(debitAmount) ?: 0.0)
                        val credNum = abs(NormalizationUtils.parseLocalizedNumber(creditAmount) ?: 0.0)
                        if (debNum > 0.004 || credNum > 0.004) {
                            val net = debNum - credNum
                            StatusPill(
                                text = "الصافي: ${NormalizationUtils.formatAbsAmount(net)} ${NormalizationUtils.directionLabel(net)}",
                                textColor = RasidSemanticColors.primary(isDark),
                                backgroundColor = RasidSemanticColors.primaryBg(isDark),
                            )
                        }
                    }
                }
            }

            // Sleek collapsible additional fields so the primary form stays spacious & effortless
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(RasidSemanticColors.subSurface(isDark))
                    .clickable { showAdvanced = !showAdvanced }
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "خيارات إضافية (متأخرات • العملة • ملاحظة)",
                    style = RasidTypography.badge,
                    color = RasidSemanticColors.textSecondary(isDark),
                )
                Icon(
                    imageVector = AppIcons.ChevronDown,
                    contentDescription = null,
                    tint = RasidSemanticColors.textSecondary(isDark),
                    modifier = Modifier.size(16.dp),
                )
            }

            AnimatedVisibility(visible = showAdvanced) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        AppFormField(
                            value = arrears,
                            onValueChange = { arrears = it },
                            label = "المتأخرات",
                            placeholder = "0",
                            isDark = isDark,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                        )
                        AppFormField(
                            value = debt,
                            onValueChange = { debt = it },
                            label = "الذمة",
                            placeholder = "0",
                            isDark = isDark,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                        )
                    }

                    val baseCurrencies = listOf("ريال يمني", "ريال سعودي", "دولار")
                    val currencyOptions = if (currency.isNotBlank() && currency !in baseCurrencies) {
                        baseCurrencies + currency
                    } else {
                        baseCurrencies
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "العملة",
                            style = RasidTypography.caption,
                            color = RasidSemanticColors.textSecondary(isDark),
                        )
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(currencyOptions) { opt ->
                                val selected = currency == opt
                                FilterChipPill(
                                    label = opt,
                                    selected = selected,
                                    isDark = isDark,
                                    onClick = { currency = opt },
                                )
                            }
                        }
                    }

                    AppFormField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = "ملاحظة",
                        placeholder = "...",
                        isDark = isDark,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    AppCard(isDark = isDark, cornerRadius = DesignTokens.SubCardRadius) {
                        FintechSwitchRow(
                            title = "استثناء من مراسلة واتساب",
                            checked = excluded,
                            onCheckedChange = { excluded = it },
                            isDark = isDark,
                        )
                    }
                }
            }

            PrimaryActionButton(
                text = if (editingCustomer == null) "حفظ العميل" else "حفظ التعديلات",
                containerColor = if (isDark) RasidSemanticColors.primary(true) else RasidPalette.HeroObsidianStartLight,
                onClick = {
                    val effectiveDebit = when (balanceSideMode) {
                        0, 2 -> debitAmount
                        else -> ""
                    }
                    val effectiveCredit = when (balanceSideMode) {
                        1, 2 -> creditAmount
                        else -> ""
                    }
                    onSave(
                        name,
                        phone,
                        effectiveDebit,
                        effectiveCredit,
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
                                    "رقم الهاتف مسجل مسبقاً"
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

    val parsedAmt = NormalizationUtils.parseLocalizedNumber(amount)
    val invalidError = if (amount.isNotBlank() && (parsedAmt == null || parsedAmt <= 0.0)) {
        "أدخل مبلغاً صحيحاً أكبر من صفر"
    } else null
    val mode = modes[selectedModeIdx]
    val previewNextNet = remember(customer.debitBalance, customer.creditBalance, parsedAmt, mode) {
        val clean = abs(parsedAmt ?: 0.0)
        if (clean <= 0.004) {
            customer.balance
        } else {
            var nd = customer.debitBalance
            var nc = customer.creditBalance
            when (mode) {
                FinancialAdjustmentMode.PAYMENT_RECEIVED -> {
                    if (nd >= clean) nd -= clean else {
                        nc += (clean - nd)
                        nd = 0.0
                    }
                }
                FinancialAdjustmentMode.ADD_DEBIT -> nd += clean
                FinancialAdjustmentMode.ADD_CREDIT -> nc += clean
            }
            nd - nc
        }
    }

    FintechDialog(
        show = show,
        title = customer.name,
        isDark = isDark,
        onDismissRequest = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FintechSegmentedBar(
                tabs = listOf("قبض", "عليه +", "له +"),
                selectedIndex = selectedModeIdx,
                onSelect = { selectedModeIdx = it },
                isDark = isDark,
            )
            AppCard(
                isDark = isDark,
                cornerRadius = 12.dp,
                containerColor = RasidSemanticColors.subSurface(isDark),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "الحالي: ${NormalizationUtils.formatAbsAmount(customer.balance)} ${NormalizationUtils.directionLabel(customer.balance)}",
                        style = RasidTypography.caption,
                        color = RasidSemanticColors.textSecondary(isDark),
                    )
                    Text(
                        text = "بعد: ${NormalizationUtils.formatAbsAmount(previewNextNet)} ${NormalizationUtils.directionLabel(previewNextNet)}",
                        style = RasidTypography.badge,
                        color = when {
                            previewNextNet > 0.004 -> RasidSemanticColors.oweText(isDark)
                            previewNextNet < -0.004 -> RasidSemanticColors.owedToText(isDark)
                            else -> RasidSemanticColors.settledText(isDark)
                        },
                    )
                }
            }
            AppFormField(
                value = amount,
                onValueChange = { amount = it },
                label = "المبلغ (${customer.currency})",
                placeholder = "0.00",
                errorText = invalidError,
                isDark = isDark,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            AppFormField(
                value = note,
                onValueChange = { note = it },
                label = "البيان",
                placeholder = "اختياري",
                isDark = isDark,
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
                val actionBg = if (mode == FinancialAdjustmentMode.ADD_DEBIT) {
                    RasidSemanticColors.oweText(isDark)
                } else {
                    RasidSemanticColors.owedToText(isDark)
                }
                SecondaryActionButton(
                    text = "تأكيد",
                    isDark = isDark,
                    enabled = (parsedAmt ?: 0.0) > 0.0,
                    containerColor = actionBg,
                    textColor = Color.White,
                    onClick = { onConfirm(amount, mode, note) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
