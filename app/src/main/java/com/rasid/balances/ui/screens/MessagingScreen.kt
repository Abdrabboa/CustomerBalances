package com.rasid.balances.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.rasid.balances.automation.AutomationMode
import com.rasid.balances.automation.WhatsAppAutomationManager
import com.rasid.balances.data.local.CustomerEntity
import com.rasid.balances.data.local.SendLogEntity
import com.rasid.balances.ui.components.AppCard
import com.rasid.balances.ui.components.AppFormField
import com.rasid.balances.ui.components.AppIcons
import com.rasid.balances.ui.components.BalanceBadge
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
import com.rasid.balances.ui.viewmodel.BroadcastFilter
import com.rasid.balances.ui.viewmodel.MainViewModel
import com.rasid.balances.util.BalanceDirection
import com.rasid.balances.util.NormalizationUtils
import com.rasid.balances.util.PermissionHelper
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.TabRow
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MessagingScreen(
    viewModel: MainViewModel,
    isDark: Boolean,
    showLogsSheet: Boolean,
    showTestSendDialog: Boolean,
    onOpenLogsSheet: () -> Unit,
    onDismissLogsSheet: () -> Unit,
    onOpenTestSendDialog: () -> Unit,
    onDismissTestSendDialog: () -> Unit,
    onOpenTemplatesManager: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val allCustomers by viewModel.allCustomers.collectAsState()
    val templates by viewModel.templates.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val search by viewModel.broadcastSearch.collectAsState()
    val filter by viewModel.broadcastFilter.collectAsState()
    val selectedIds by viewModel.selectedRecipientIds.collectAsState()
    val automation by viewModel.automationSnapshot.collectAsState()
    val sendLogs by viewModel.sendLogs.collectAsState()

    var hasAccessibility by remember { mutableStateOf(PermissionHelper.isAccessibilityServiceEnabled(context)) }
    var hasOverlay by remember { mutableStateOf(PermissionHelper.canDrawOverlays(context)) }
    var preferredMode by remember(hasAccessibility) {
        mutableStateOf(if (hasAccessibility) AutomationMode.FULL_AUTO else AutomationMode.FLOATING_ASSIST)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasAccessibility = PermissionHelper.isAccessibilityServiceEnabled(context)
                hasOverlay = PermissionHelper.canDrawOverlays(context)
                if (hasAccessibility) {
                    preferredMode = AutomationMode.FULL_AUTO
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var showPermissionsDialog by remember { mutableStateOf(false) }
    var showConfirmStartDialog by remember { mutableStateOf(false) }
    var samplePreviewDirectionIdx by remember { mutableIntStateOf(0) }

    val activeCustomers = remember(allCustomers) { allCustomers.filter { !it.isArchived } }
    val q = search.trim()
    val qNorm = if (q.isNotEmpty()) NormalizationUtils.normalizeName(q) else ""
    val qDigits = NormalizationUtils.toAsciiDigits(q).filter { it.isDigit() }

    val visibleCustomers = remember(activeCustomers, filter, q) {
        activeCustomers.filter { c ->
            val matchesFilter = when (filter) {
                BroadcastFilter.ELIGIBLE -> c.normalizedPhone.isNotEmpty() && !c.excludedFromBroadcast
                BroadcastFilter.OWE_ONLY -> c.normalizedPhone.isNotEmpty() && !c.excludedFromBroadcast &&
                    NormalizationUtils.directionOf(c.balance) == BalanceDirection.DEBIT_ON_CUSTOMER
                BroadcastFilter.OWED_TO_ONLY -> c.normalizedPhone.isNotEmpty() && !c.excludedFromBroadcast &&
                    NormalizationUtils.directionOf(c.balance) == BalanceDirection.CREDIT_TO_CUSTOMER
                BroadcastFilter.PENDING_PHONE -> c.pendingPhoneConfirmation
                BroadcastFilter.EXCLUDED -> c.excludedFromBroadcast || c.normalizedPhone.isEmpty()
            }
            if (!matchesFilter) return@filter false
            if (q.isEmpty()) return@filter true
            c.normalizedName.contains(qNorm) ||
                c.name.contains(q, ignoreCase = true) ||
                (qDigits.isNotEmpty() && c.normalizedPhone.contains(qDigits))
        }
    }

    val eligibleCustomers = remember(activeCustomers) {
        activeCustomers.filter { it.normalizedPhone.isNotEmpty() && !it.excludedFromBroadcast }
    }
    val pendingPhoneCount = remember(activeCustomers) {
        activeCustomers.count { it.pendingPhoneConfirmation }
    }
    val excludedCount = remember(activeCustomers) {
        activeCustomers.count { it.excludedFromBroadcast || it.normalizedPhone.isEmpty() }
    }
    val selectedReadyCount = remember(eligibleCustomers, selectedIds) {
        eligibleCustomers.count { it.id in selectedIds }
    }

    val previewDirection = if (samplePreviewDirectionIdx == 0) {
        BalanceDirection.DEBIT_ON_CUSTOMER
    } else {
        BalanceDirection.CREDIT_TO_CUSTOMER
    }
    val previewBody = viewModel.previewMessageFor(null, previewDirection)

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = DesignTokens.ScreenMargin,
                end = DesignTokens.ScreenMargin,
                top = 8.dp,
                bottom = 196.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.CardGap),
        ) {
            item(key = "msg_hero") {
                com.rasid.balances.ui.components.HeroCard(
                    label = "جاهزون للإرسال",
                    value = "$selectedReadyCount / ${eligibleCustomers.size}",
                    sub = "المحددون من المؤهلين للمراسلة",
                    pill = if (hasAccessibility && hasOverlay) "تلقائي جاهز" else "بحاجة أذونات",
                    progress = if (eligibleCustomers.isEmpty()) 0f else selectedReadyCount.toFloat() / eligibleCustomers.size,
                )
            }

            if (automation.isRunning || automation.statusText.isNotEmpty()) {
                item(key = "live_campaign") {
                    AppCard(isDark = isDark) {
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
                                    text = if (automation.isRunning) "حملة نشطة" else "نتيجة الحملة",
                                    style = RasidTypography.cardTitle,
                                )
                                StatusPill(
                                    text = "${automation.currentIndex} / ${automation.totalCount}",
                                    textColor = RasidSemanticColors.primary(isDark),
                                    backgroundColor = RasidSemanticColors.primaryBg(isDark),
                                )
                            }
                            Text(
                                text = automation.statusText,
                                style = RasidTypography.body,
                                color = RasidSemanticColors.textSecondary(isDark),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (automation.isRunning) {
                                    SecondaryActionButton(
                                        text = if (automation.isPaused) "استئناف" else "إيقاف مؤقت",
                                        isDark = isDark,
                                        onClick = { WhatsAppAutomationManager.togglePause() },
                                        modifier = Modifier.weight(1f),
                                    )
                                    SecondaryActionButton(
                                        text = "إيقاف",
                                        isDark = isDark,
                                        containerColor = RasidSemanticColors.oweBg(isDark),
                                        textColor = RasidSemanticColors.oweText(isDark),
                                        onClick = { WhatsAppAutomationManager.stopCampaign(context) },
                                        modifier = Modifier.weight(1f),
                                    )
                                } else {
                                    SecondaryActionButton(
                                        text = "إخفاء",
                                        isDark = isDark,
                                        onClick = { WhatsAppAutomationManager.dismissCompletedBanner(context) },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 1. Clean Single Readiness Status Card (uncluttered!)
            item(key = "readiness_card") {
                val statusTitle: String
                val statusSub: String
                val statusColor: Color
                val statusBg: Color
                when {
                    hasAccessibility && hasOverlay -> {
                        statusTitle = "الإرسال التلقائي جاهز"
                        statusSub = "الفاصل ${settings.delayBetweenMessagesSec} ثوانٍ • الوضع التلقائي مفعّل"
                        statusColor = RasidSemanticColors.owedToText(isDark)
                        statusBg = RasidSemanticColors.owedToBg(isDark)
                    }
                    hasOverlay -> {
                        statusTitle = "الوضع العائم السريع جاهز"
                        statusSub = "افتح الإعدادات إذا رغبت بتفعيل الضغط التلقائي"
                        statusColor = RasidSemanticColors.primary(isDark)
                        statusBg = RasidSemanticColors.primaryBg(isDark)
                    }
                    else -> {
                        statusTitle = "يتطلب تفعيل إذن الظهور العائم"
                        statusSub = "اضغط لضبط أذونات المراسلة التلقائية"
                        statusColor = RasidSemanticColors.warningText(isDark)
                        statusBg = RasidSemanticColors.warningBg(isDark)
                    }
                }

                AppCard(
                    isDark = isDark,
                    onClick = { showPermissionsDialog = true },
                ) {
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
                                    text = statusTitle,
                                    style = RasidTypography.cardTitle,
                                    color = statusColor,
                                )
                                Text(
                                    text = statusSub,
                                    style = RasidTypography.caption,
                                    color = RasidSemanticColors.textSecondary(isDark),
                                )
                            }
                            StatusPill(
                                text = "الأذونات",
                                textColor = statusColor,
                                backgroundColor = statusBg,
                            )
                        }

                        TabRow(
                            tabs = listOf("تلقائي بالكامل", "نافذة عائمة سريعة"),
                            selectedTabIndex = if (preferredMode == AutomationMode.FULL_AUTO) 0 else 1,
                            onTabSelected = { idx ->
                                preferredMode = if (idx == 0) AutomationMode.FULL_AUTO else AutomationMode.FLOATING_ASSIST
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            // 2. Templates & Separate Debit/Credit Messages Card + Test Send
            item(key = "template_card") {
                AppCard(isDark = isDark) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        SwitchPreference(
                            checked = settings.useSeparateTemplatesByDirection,
                            onCheckedChange = viewModel::updateSeparateTemplatesByDirection,
                            title = "رسائل منفصلة لعليهم ولهم",
                            summary = if (settings.useSeparateTemplatesByDirection) {
                                "يتم إرسال رسالة خاصة لكل طرف تلقائياً"
                            } else {
                                "استخدام قالب موحد ذكي لجميع العملاء"
                            },
                        )
                        HorizontalDivider()

                        if (templates.isNotEmpty()) {
                            if (settings.useSeparateTemplatesByDirection) {
                                val debitIdx = templates.indexOfFirst { it.id == settings.selectedDebitTemplateId }.takeIf { it >= 0 } ?: 0
                                OverlayDropdownPreference(
                                    items = templates.map { it.title },
                                    selectedIndex = debitIdx,
                                    title = "قالب عملاء (عليهم)",
                                    onSelectedIndexChange = { idx ->
                                        templates.getOrNull(idx)?.let { viewModel.selectDebitTemplate(it.id) }
                                    },
                                )
                                HorizontalDivider()
                                val creditIdx = templates.indexOfFirst { it.id == settings.selectedCreditTemplateId }.takeIf { it >= 0 } ?: 0
                                OverlayDropdownPreference(
                                    items = templates.map { it.title },
                                    selectedIndex = creditIdx,
                                    title = "قالب عملاء (لهم)",
                                    onSelectedIndexChange = { idx ->
                                        templates.getOrNull(idx)?.let { viewModel.selectCreditTemplate(it.id) }
                                    },
                                )
                            } else {
                                val selectedIdx = templates.indexOfFirst { it.id == settings.selectedTemplateId }.takeIf { it >= 0 } ?: 0
                                OverlayDropdownPreference(
                                    items = templates.map { it.title },
                                    selectedIndex = selectedIdx,
                                    title = "القالب المعتمد",
                                    onSelectedIndexChange = { idx ->
                                        templates.getOrNull(idx)?.let { viewModel.selectTemplate(it.id) }
                                    },
                                )
                            }
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            TabRow(
                                tabs = listOf("معاينة (عليه)", "معاينة (له)"),
                                selectedTabIndex = samplePreviewDirectionIdx,
                                onTabSelected = { samplePreviewDirectionIdx = it },
                                modifier = Modifier.fillMaxWidth(),
                            )

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(DesignTokens.SubCardRadius))
                                    .background(RasidSemanticColors.whatsAppBg(isDark))
                                    .border(
                                        0.75.dp,
                                        RasidSemanticColors.whatsAppGreen.copy(alpha = 0.25f),
                                        RoundedCornerShape(DesignTokens.SubCardRadius),
                                    )
                                    .padding(12.dp),
                            ) {
                                Text(
                                    text = previewBody,
                                    style = RasidTypography.body,
                                    lineHeight = 20.sp,
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                SecondaryActionButton(
                                    text = "إدارة القوالب",
                                    isDark = isDark,
                                    onClick = onOpenTemplatesManager,
                                    modifier = Modifier.weight(1f),
                                )
                                SecondaryActionButton(
                                    text = "إرسال اختباري",
                                    isDark = isDark,
                                    containerColor = RasidSemanticColors.primaryBg(isDark),
                                    textColor = RasidSemanticColors.primary(isDark),
                                    onClick = onOpenTestSendDialog,
                                    modifier = Modifier.weight(1f),
                                )
                                SecondaryActionButton(
                                    text = "السجل (${sendLogs.size})",
                                    isDark = isDark,
                                    onClick = onOpenLogsSheet,
                                    modifier = Modifier.weight(0.8f),
                                )
                            }
                        }
                    }
                }
            }

            // 3. Audience Filter & Search
            item(key = "audience_header") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MiuixSearchField(
                        query = search,
                        onQueryChange = viewModel::setBroadcastSearch,
                        placeholder = "بحث في قائمة المراسلة...",
                        isDark = isDark,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LazyRow(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(BroadcastFilter.entries) { f ->
                                val badgeCount = when (f) {
                                    BroadcastFilter.ELIGIBLE -> eligibleCustomers.size
                                    BroadcastFilter.PENDING_PHONE -> pendingPhoneCount
                                    BroadcastFilter.EXCLUDED -> excludedCount
                                    else -> null
                                }
                                FilterChipPill(
                                    label = f.label,
                                    count = badgeCount,
                                    selected = filter == f,
                                    isDark = isDark,
                                    onClick = { viewModel.setBroadcastFilter(f) },
                                )
                            }
                        }
                        if (filter != BroadcastFilter.EXCLUDED) {
                            val allSelected = selectedReadyCount == eligibleCustomers.size && eligibleCustomers.isNotEmpty()
                            TextButton(
                                text = if (allSelected) "إلغاء" else "الكل",
                                onClick = {
                                    if (allSelected) viewModel.clearRecipientSelection()
                                    else viewModel.selectAllEligible(allCustomers)
                                },
                            )
                        }
                    }
                }
            }

            if (visibleCustomers.isEmpty()) {
                item(key = "empty_recipients") {
                    EmptyStateCard(
                        icon = AppIcons.MessageCircle,
                        title = when (filter) {
                            BroadcastFilter.EXCLUDED -> "لا يوجد عملاء مستثنون أو بدون أرقام"
                            BroadcastFilter.PENDING_PHONE -> "لا توجد أرقام متغيرة بانتظار التأكيد"
                            else -> "لا يوجد عملاء مطابقون جاهزون للإرسال"
                        },
                        isDark = isDark,
                    )
                }
            } else {
                items(visibleCustomers, key = { it.id }) { customer ->
                    val isEligible = customer.normalizedPhone.isNotEmpty() && !customer.excludedFromBroadcast
                    val isChecked = isEligible && customer.id in selectedIds
                    RecipientRowCard(
                        customer = customer,
                        isEligible = isEligible,
                        isChecked = isChecked,
                        isDark = isDark,
                        onToggleSelect = {
                            if (isEligible) viewModel.toggleRecipientSelected(customer.id)
                        },
                        onToggleExclude = {
                            viewModel.toggleCustomerExcluded(customer.id, !customer.excludedFromBroadcast)
                        },
                        onConfirmPhone = { viewModel.confirmCustomerPhone(customer.id) },
                        onRevertPhone = { viewModel.revertCustomerPhone(customer.id) },
                        onQuickCall = {
                            if (customer.phone.isNotEmpty()) {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${customer.phone}")))
                                }
                            }
                        },
                        onQuickWhatsApp = { viewModel.openSingleWhatsAppChat(customer) },
                    )
                }
            }
        }

        // Sticky Launch CTA
        AppCard(
            isDark = isDark,
            cornerRadius = DesignTokens.SheetRadius,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = DesignTokens.ScreenMargin)
                .padding(bottom = 96.dp),
        ) {
            Box(modifier = Modifier.padding(12.dp)) {
                PrimaryActionButton(
                    text = when {
                        automation.isRunning -> "جاري الإرسال (${automation.currentIndex}/${automation.totalCount})"
                        preferredMode == AutomationMode.FLOATING_ASSIST -> "بدء الإرسال السريع ($selectedReadyCount عميل)"
                        else -> "بدء الإرسال التلقائي ($selectedReadyCount عميل)"
                    },
                    onClick = {
                        hasAccessibility = PermissionHelper.isAccessibilityServiceEnabled(context)
                        hasOverlay = PermissionHelper.canDrawOverlays(context)
                        val needsAccessibility = preferredMode == AutomationMode.FULL_AUTO && !hasAccessibility
                        if (!hasOverlay || needsAccessibility) {
                            showPermissionsDialog = true
                        } else {
                            showConfirmStartDialog = true
                        }
                    },
                    enabled = selectedReadyCount > 0 && !automation.isRunning,
                )
            }
        }
    }

    // Test Send Dialog (Pre-filled from Settings OR entered ad-hoc)
    var testPhone by remember(settings.testWhatsAppPhone, showTestSendDialog) { mutableStateOf(settings.testWhatsAppPhone) }
    var testDirIdx by remember(showTestSendDialog) { mutableIntStateOf(0) }
    OverlayDialog(
        show = showTestSendDialog,
        title = "إرسال رسالة تجريبية",
        onDismissRequest = onDismissTestSendDialog,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            AppFormField(
                value = testPhone,
                onValueChange = { testPhone = it },
                label = "رقم الاختبار (مثال: 770000000)",
                isDark = isDark,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            )
            TabRow(
                tabs = listOf("نموذج (عليه)", "نموذج (له)"),
                selectedTabIndex = testDirIdx,
                onTabSelected = { testDirIdx = it },
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TextButton(
                    text = "إغلاق",
                    onClick = onDismissTestSendDialog,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    text = "إرسال اختباري",
                    onClick = {
                        viewModel.updateTestWhatsAppPhone(testPhone)
                        viewModel.sendTestWhatsAppMessage(
                            rawPhoneOverride = testPhone,
                            direction = if (testDirIdx == 0) BalanceDirection.DEBIT_ON_CUSTOMER else BalanceDirection.CREDIT_TO_CUSTOMER,
                        )
                        onDismissTestSendDialog()
                    },
                    enabled = testPhone.isNotBlank(),
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    // Permissions Guide Dialog
    OverlayDialog(
        show = showPermissionsDialog,
        title = "إعداد أذونات الإرسال",
        onDismissRequest = { showPermissionsDialog = false },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AppCard(
                isDark = isDark,
                cornerRadius = DesignTokens.SubCardRadius,
                onClick = { PermissionHelper.openOverlaySettings(context) },
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("1. الظهور فوق التطبيقات", style = RasidTypography.body, fontWeight = FontWeight.SemiBold)
                    StatusPill(
                        text = if (hasOverlay) "مفعّل ✓" else "تفعيل",
                        textColor = if (hasOverlay) RasidSemanticColors.owedToText(isDark) else RasidSemanticColors.oweText(isDark),
                        backgroundColor = if (hasOverlay) RasidSemanticColors.owedToBg(isDark) else RasidSemanticColors.oweBg(isDark),
                    )
                }
            }

            AppCard(
                isDark = isDark,
                cornerRadius = DesignTokens.SubCardRadius,
                onClick = { PermissionHelper.openAppDetailsSettings(context) },
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("2. السماح بالإعدادات المقيدة", style = RasidTypography.body, fontWeight = FontWeight.SemiBold)
                    StatusPill(
                        text = "فتح",
                        textColor = RasidSemanticColors.primary(isDark),
                        backgroundColor = RasidSemanticColors.primaryBg(isDark),
                    )
                }
            }

            AppCard(
                isDark = isDark,
                cornerRadius = DesignTokens.SubCardRadius,
                onClick = { PermissionHelper.openAccessibilitySettings(context) },
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("3. خدمة إمكانية الوصول", style = RasidTypography.body, fontWeight = FontWeight.SemiBold)
                    StatusPill(
                        text = if (hasAccessibility) "مفعّل ✓" else "تفعيل",
                        textColor = if (hasAccessibility) RasidSemanticColors.owedToText(isDark) else RasidSemanticColors.oweText(isDark),
                        backgroundColor = if (hasAccessibility) RasidSemanticColors.owedToBg(isDark) else RasidSemanticColors.oweBg(isDark),
                    )
                }
            }

            if (hasOverlay && selectedReadyCount > 0) {
                PrimaryActionButton(
                    text = "بدء بالوضع العائم فوراً ($selectedReadyCount)",
                    onClick = {
                        preferredMode = AutomationMode.FLOATING_ASSIST
                        showPermissionsDialog = false
                        viewModel.startWhatsAppCampaign(AutomationMode.FLOATING_ASSIST)
                    },
                )
            }

            TextButton(
                text = "إغلاق",
                onClick = { showPermissionsDialog = false },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    val confirmDesc = if (preferredMode == AutomationMode.FULL_AUTO) {
        "سيتم إرسال الرسائل إلى $selectedReadyCount عميل تلقائياً بالكامل بفاصل ${settings.delayBetweenMessagesSec} ثوانٍ."
    } else {
        "سيتم فتح محادثة كل عميل من الـ $selectedReadyCount بالرسالة المخصصة مع زر عائم للانتقال السريع للتالي."
    }
    OverlayDialog(
        show = showConfirmStartDialog,
        title = if (preferredMode == AutomationMode.FULL_AUTO) "تأكيد الإرسال التلقائي" else "تأكيد الإرسال السريع",
        summary = confirmDesc,
        onDismissRequest = { showConfirmStartDialog = false },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TextButton(
                text = "إلغاء",
                onClick = { showConfirmStartDialog = false },
                modifier = Modifier.weight(1f),
            )
            TextButton(
                text = "ابدأ الآن",
                onClick = {
                    showConfirmStartDialog = false
                    viewModel.startWhatsAppCampaign(preferredMode)
                },
                colors = ButtonDefaults.textButtonColorsPrimary(),
                modifier = Modifier.weight(1f),
            )
        }
    }

    SendLogsBottomSheet(
        show = showLogsSheet,
        logs = sendLogs,
        isDark = isDark,
        onClear = viewModel::clearSendLogs,
        onDismiss = onDismissLogsSheet,
    )
}

@Composable
private fun RecipientRowCard(
    customer: CustomerEntity,
    isEligible: Boolean,
    isChecked: Boolean,
    isDark: Boolean,
    onToggleSelect: () -> Unit,
    onToggleExclude: () -> Unit,
    onConfirmPhone: () -> Unit,
    onRevertPhone: () -> Unit,
    onQuickCall: () -> Unit,
    onQuickWhatsApp: () -> Unit,
) {
    AppCard(
        isDark = isDark,
        onClick = if (isEligible) onToggleSelect else null,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Checkbox(
                    state = if (isChecked) ToggleableState.On else ToggleableState.Off,
                    onClick = if (isEligible) onToggleSelect else null,
                    enabled = isEligible,
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = customer.name,
                        style = RasidTypography.cardTitle,
                        fontSize = 14.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (customer.phone.isNotEmpty()) {
                            LtrPhoneText(phone = customer.phone, fontSizeSp = 13f)
                        } else {
                            StatusPill(
                                text = "بدون رقم",
                                textColor = RasidSemanticColors.warningText(isDark),
                                backgroundColor = RasidSemanticColors.warningBg(isDark),
                            )
                        }

                        // Clear state differentiation across ALL send states
                        when {
                            customer.excludedFromBroadcast -> StatusPill(
                                text = "مستثنى",
                                textColor = RasidSemanticColors.settledText(isDark),
                                backgroundColor = RasidSemanticColors.settledBg(isDark),
                            )
                            customer.lastMessageStatus == "SENT" -> StatusPill(
                                text = "تم الإرسال ✓",
                                textColor = RasidSemanticColors.owedToText(isDark),
                                backgroundColor = RasidSemanticColors.owedToBg(isDark),
                            )
                            customer.lastMessageStatus == "FAILED" -> StatusPill(
                                text = "فشل ✕",
                                textColor = RasidSemanticColors.oweText(isDark),
                                backgroundColor = RasidSemanticColors.oweBg(isDark),
                            )
                            isChecked -> StatusPill(
                                text = "جاهز للإرسال",
                                textColor = RasidSemanticColors.primary(isDark),
                                backgroundColor = RasidSemanticColors.primaryBg(isDark),
                            )
                        }
                    }
                }

                BalanceBadge(
                    balance = customer.balance,
                    currency = customer.currency,
                    isDark = isDark,
                    showCurrency = false,
                    debitBalance = customer.debitBalance,
                    creditBalance = customer.creditBalance,
                )
            }

            if (customer.pendingPhoneConfirmation) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(RasidSemanticColors.warningBg(isDark))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "رقم متغيّر (السابق: ${customer.previousPhone.ifEmpty { "غير مسجل" }})",
                        style = RasidTypography.badge,
                        color = RasidSemanticColors.warningText(isDark),
                        modifier = Modifier.weight(1f),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "تأكيد ✓",
                            style = RasidTypography.badge,
                            color = RasidSemanticColors.owedToText(isDark),
                            modifier = Modifier.clickable(onClick = onConfirmPhone),
                        )
                        if (customer.previousPhone.isNotEmpty()) {
                            Text(
                                text = "استرجاع",
                                style = RasidTypography.badge,
                                color = RasidSemanticColors.oweText(isDark),
                                modifier = Modifier.clickable(onClick = onRevertPhone),
                            )
                        }
                    }
                }
            }

            HorizontalDivider()

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RecipientActionPill(
                    label = if (customer.excludedFromBroadcast) "تضمين" else "استثناء",
                    icon = if (customer.excludedFromBroadcast) AppIcons.Check else AppIcons.Close,
                    textColor = if (customer.excludedFromBroadcast) RasidSemanticColors.owedToText(isDark) else RasidSemanticColors.oweText(isDark),
                    bgColor = if (customer.excludedFromBroadcast) RasidSemanticColors.owedToBg(isDark) else RasidSemanticColors.oweBg(isDark),
                    onClick = onToggleExclude,
                )

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (customer.phone.isNotEmpty()) {
                        RecipientActionPill(
                            label = "اتصال",
                            icon = AppIcons.Phone,
                            textColor = RasidSemanticColors.primary(isDark),
                            bgColor = RasidSemanticColors.primaryBg(isDark),
                            onClick = onQuickCall,
                        )
                        RecipientActionPill(
                            label = "واتساب",
                            icon = AppIcons.Send,
                            textColor = RasidSemanticColors.whatsAppGreen,
                            bgColor = RasidSemanticColors.whatsAppBg(isDark),
                            onClick = onQuickWhatsApp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecipientActionPill(
    label: String,
    icon: ImageVector,
    textColor: Color,
    bgColor: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(bgColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = textColor,
            modifier = Modifier.size(13.dp),
        )
        Text(
            text = label,
            color = textColor,
            style = RasidTypography.badge,
            maxLines = 1,
        )
    }
}

@Composable
private fun SendLogsBottomSheet(
    show: Boolean,
    logs: List<SendLogEntity>,
    isDark: Boolean,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    val fmt = remember { SimpleDateFormat("dd-MM HH:mm", Locale.US) }
    OverlayBottomSheet(
        show = show,
        title = "سجل الإرسال",
        endAction = if (logs.isNotEmpty()) {
            { TextButton(text = "مسح", onClick = onClear) }
        } else null,
        onDismissRequest = onDismiss,
    ) {
        if (logs.isEmpty()) {
            Box(modifier = Modifier.padding(bottom = 24.dp)) {
                EmptyStateCard(icon = AppIcons.Send, title = "لا يوجد سجل إرسال بعد", isDark = isDark)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(logs, key = { it.id }) { log ->
                    AppCard(isDark = isDark, cornerRadius = DesignTokens.SubCardRadius) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(log.customerName, style = RasidTypography.cardTitle, fontSize = 14.sp)
                                LtrPhoneText(phone = log.phone, fontSizeSp = 13f)
                                if (!log.errorReason.isNullOrEmpty()) {
                                    Text(log.errorReason, style = RasidTypography.badge, color = RasidSemanticColors.oweText(isDark))
                                }
                            }
                            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                val (statusLabel, tc, bg) = when (log.status) {
                                    "SENT" -> Triple("نجح ✓", RasidSemanticColors.owedToText(isDark), RasidSemanticColors.owedToBg(isDark))
                                    "SKIPPED" -> Triple("تخطي", RasidSemanticColors.warningText(isDark), RasidSemanticColors.warningBg(isDark))
                                    else -> Triple("فشل ✕", RasidSemanticColors.oweText(isDark), RasidSemanticColors.oweBg(isDark))
                                }
                                StatusPill(text = statusLabel, textColor = tc, backgroundColor = bg)
                                Text(fmt.format(Date(log.timestamp)), style = RasidTypography.badge, color = RasidSemanticColors.textMuted(isDark))
                            }
                        }
                    }
                }
            }
        }
    }
}
