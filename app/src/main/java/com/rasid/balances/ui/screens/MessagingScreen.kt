package com.rasid.balances.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.rasid.balances.automation.AutomationMode
import com.rasid.balances.automation.AutomationPhase
import com.rasid.balances.automation.AutomationSnapshot
import com.rasid.balances.automation.WhatsAppAutomationManager
import com.rasid.balances.data.local.CustomerEntity
import com.rasid.balances.data.local.SendLogEntity
import com.rasid.balances.data.prefs.WhatsAppAppMode
import com.rasid.balances.ui.components.AppCard
import com.rasid.balances.ui.components.AppFormField
import com.rasid.balances.ui.components.AppIcons
import com.rasid.balances.ui.components.BalanceBadge
import com.rasid.balances.ui.components.EmptyStateCard
import com.rasid.balances.ui.components.FilterChipPill
import com.rasid.balances.ui.components.FintechBottomSheet
import com.rasid.balances.ui.components.FintechCheckCircle
import com.rasid.balances.ui.components.FintechDialog
import com.rasid.balances.ui.components.FintechDivider
import com.rasid.balances.ui.components.FintechInlineTextButton
import com.rasid.balances.ui.components.FintechSegmentedBar
import com.rasid.balances.ui.components.FintechSelectorPreferenceRow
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
import com.rasid.balances.ui.viewmodel.BroadcastFilter
import com.rasid.balances.ui.viewmodel.MainViewModel
import com.rasid.balances.util.BalanceDirection
import com.rasid.balances.util.NormalizationUtils
import com.rasid.balances.util.PermissionHelper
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
    hostModals: Boolean = true,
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
    val manualMessagingMode by viewModel.selectedMessagingMode.collectAsState()

    var hasAccessibility by remember { mutableStateOf(PermissionHelper.isAccessibilityServiceEnabled(context)) }
    var hasOverlay by remember { mutableStateOf(PermissionHelper.canDrawOverlays(context)) }
    var hasSendSms by remember { mutableStateOf(PermissionHelper.hasSendSmsPermission(context)) }
    var hasPhoneState by remember { mutableStateOf(PermissionHelper.hasPhoneStatePermission(context)) }

    val preferredMode = remember(manualMessagingMode, settings.whatsAppAppMode, hasAccessibility) {
        manualMessagingMode ?: when {
            settings.whatsAppAppMode == WhatsAppAppMode.SMS_DIRECT -> AutomationMode.SMS_DIRECT
            hasAccessibility -> AutomationMode.FULL_AUTO
            else -> AutomationMode.FLOATING_ASSIST
        }
    }

    val smsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasSendSms = granted
        if (!granted) {
            viewModel.showToastMessage("لم يُمنح إذن إرسال SMS", isError = true)
        }
    }

    val phoneStateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasPhoneState = granted
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasAccessibility = PermissionHelper.isAccessibilityServiceEnabled(context)
                hasOverlay = PermissionHelper.canDrawOverlays(context)
                hasSendSms = PermissionHelper.hasSendSmsPermission(context)
                hasPhoneState = PermissionHelper.hasPhoneStatePermission(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var showPermissionsDialog by remember { mutableStateOf(false) }
    var showOfflineDialog by remember { mutableStateOf(false) }
    var showConfirmStartDialog by remember { mutableStateOf(false) }
    var showSmsMonitorDialog by remember { mutableStateOf(false) }
    var templateExpanded by remember { mutableStateOf(false) }
    var samplePreviewDirectionIdx by remember { mutableIntStateOf(0) }

    LaunchedEffect(automation.isRunning, automation.mode) {
        if (automation.isRunning && automation.mode == AutomationMode.SMS_DIRECT) {
            showSmsMonitorDialog = true
        }
    }

    val activeCustomers = remember(allCustomers) { allCustomers.filter { !it.isArchived } }
    val q = search.trim()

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
            NormalizationUtils.matchesCustomerSearch(c.name, c.phone, c.normalizedPhone, q)
        }
    }

    val eligibleCustomers = remember(activeCustomers) {
        activeCustomers.filter { it.normalizedPhone.isNotEmpty() && !it.excludedFromBroadcast }
    }
    val visibleEligibleCustomers = remember(visibleCustomers) {
        visibleCustomers.filter { it.normalizedPhone.isNotEmpty() && !it.excludedFromBroadcast }
    }
    val pendingPhoneCount = remember(activeCustomers) {
        activeCustomers.count { it.pendingPhoneConfirmation }
    }
    val excludedCount = remember(activeCustomers) {
        activeCustomers.count { it.excludedFromBroadcast || it.normalizedPhone.isEmpty() }
    }
    // Count ONLY customers belonging to the currently active filter & search!
    val selectedReadyCount = remember(visibleEligibleCustomers, selectedIds) {
        visibleEligibleCustomers.count { it.id in selectedIds }
    }
    val selectedIncompletePhoneCount = remember(visibleEligibleCustomers, selectedIds, settings.defaultCountryCode) {
        visibleEligibleCustomers.count {
            it.id in selectedIds &&
                NormalizationUtils.isLikelyIncompleteMobilePhone(it.normalizedPhone, settings.defaultCountryCode)
        }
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
                                    text = when {
                                        automation.isRunning && automation.mode == AutomationMode.SMS_DIRECT -> "حملة SMS مباشرة"
                                        automation.isRunning -> "حملة نشطة"
                                        automation.mode == AutomationMode.SMS_DIRECT -> "تقرير إرسال SMS"
                                        else -> "نتيجة الحملة"
                                    },
                                    style = RasidTypography.cardTitle,
                                    modifier = Modifier.weight(1f),
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (automation.smsSentCount > 0) {
                                        StatusPill(
                                            text = "SMS: ${automation.smsSentCount}",
                                            textColor = RasidSemanticColors.owedToText(isDark),
                                            backgroundColor = RasidSemanticColors.owedToBg(isDark),
                                        )
                                    }
                                    StatusPill(
                                        text = "${automation.currentIndex} / ${automation.totalCount}",
                                        textColor = RasidSemanticColors.primary(isDark),
                                        backgroundColor = RasidSemanticColors.primaryBg(isDark),
                                    )
                                }
                            }
                            if (automation.totalCount > 0) {
                                val frac = (automation.currentIndex.toFloat() / automation.totalCount.toFloat()).coerceIn(0f, 1f)
                                LinearProgressIndicator(
                                    progress = { frac },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(50)),
                                    color = if (automation.mode == AutomationMode.SMS_DIRECT) {
                                        RasidSemanticColors.owedToText(isDark)
                                    } else {
                                        RasidSemanticColors.primary(isDark)
                                    },
                                    trackColor = RasidSemanticColors.subSurface(isDark),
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
                                if (automation.mode == AutomationMode.SMS_DIRECT || automation.reportItems.isNotEmpty()) {
                                    SecondaryActionButton(
                                        text = "التفاصيل والتقرير",
                                        isDark = isDark,
                                        containerColor = RasidSemanticColors.primaryBg(isDark),
                                        textColor = RasidSemanticColors.primary(isDark),
                                        onClick = { showSmsMonitorDialog = true },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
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
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 1. Compact or Expanded Readiness Card
            item(key = "readiness_card") {
                val allPermsComplete = when (preferredMode) {
                    AutomationMode.SMS_DIRECT -> hasSendSms
                    AutomationMode.FULL_AUTO -> hasAccessibility && hasOverlay && (!settings.smsFallbackWhenNotOnWhatsApp || hasSendSms)
                    AutomationMode.FLOATING_ASSIST -> hasOverlay
                }
                val dotColor: Color
                val statusTitle: String
                val statusSub: String
                when {
                    preferredMode == AutomationMode.SMS_DIRECT && hasSendSms -> {
                        dotColor = RasidPalette.CreditDark
                        statusTitle = "الإرسال المباشر SMS جاهز"
                        val simNote = PermissionHelper.getActiveSimCards(context)
                            .firstOrNull { it.subscriptionId == settings.preferredSmsSubscriptionId }
                            ?.displayName ?: "الشريحة الافتراضية"
                        statusSub = "الفاصل ${settings.delayBetweenMessagesSec} ث • $simNote"
                    }
                    preferredMode == AutomationMode.SMS_DIRECT -> {
                        dotColor = RasidPalette.WarningDark
                        statusTitle = "يتطلب إذن إرسال SMS"
                        statusSub = "امنح صلاحية الرسائل القصيرة للإرسال المباشر"
                    }
                    hasAccessibility && hasOverlay -> {
                        dotColor = RasidPalette.CreditDark
                        statusTitle = "الإرسال التلقائي جاهز"
                        statusSub = if (settings.smsFallbackWhenNotOnWhatsApp) {
                            "الفاصل ${settings.delayBetweenMessagesSec} ث • تلقائي + بديل SMS"
                        } else {
                            "الفاصل ${settings.delayBetweenMessagesSec} ثوانٍ • الوضع التلقائي"
                        }
                    }
                    hasOverlay -> {
                        dotColor = RasidPalette.PrimaryDark
                        statusTitle = "الوضع العائم السريع جاهز"
                        statusSub = "فعّل إمكانية الوصول للإرسال التلقائي الكامل"
                    }
                    else -> {
                        dotColor = RasidPalette.WarningDark
                        statusTitle = "يتطلب تفعيل أذونات المراسلة"
                        statusSub = "اضبط الظهور العائم أو بدّل إلى SMS المباشر"
                    }
                }

                HeroObsidianCard(isDark = isDark) {
                    if (allPermsComplete) {
                        // Slim compact single-row strip when all permissions are active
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
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(dotColor),
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                    Text(
                                        text = statusTitle,
                                        style = RasidTypography.cardTitle,
                                        fontSize = 13.5.sp,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = statusSub,
                                        style = RasidTypography.badge,
                                        color = Color.White.copy(alpha = 0.72f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val nextMode = when (preferredMode) {
                                    AutomationMode.FULL_AUTO -> AutomationMode.FLOATING_ASSIST
                                    AutomationMode.FLOATING_ASSIST -> AutomationMode.SMS_DIRECT
                                    AutomationMode.SMS_DIRECT -> if (hasAccessibility) AutomationMode.FULL_AUTO else AutomationMode.FLOATING_ASSIST
                                }
                                val modeChipLabel = when (preferredMode) {
                                    AutomationMode.FULL_AUTO -> "تلقائي"
                                    AutomationMode.FLOATING_ASSIST -> "عائم"
                                    AutomationMode.SMS_DIRECT -> "SMS"
                                }
                                Box(
                                    modifier = Modifier
                                        .heightIn(min = 36.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(Color.White)
                                        .semantics { role = Role.Button }
                                        .clickable { viewModel.setSelectedMessagingMode(nextMode) }
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = modeChipLabel,
                                        style = RasidTypography.badge,
                                        color = RasidPalette.HeroObsidianStartLight,
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .heightIn(min = 36.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(Color.White.copy(alpha = 0.14f))
                                        .semantics { role = Role.Button }
                                        .clickable { showPermissionsDialog = true }
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text("الأذونات ✓", style = RasidTypography.badge, color = Color.White)
                                }
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(9.dp)
                                            .clip(CircleShape)
                                            .background(dotColor),
                                    )
                                    Text(
                                        text = statusTitle,
                                        style = RasidTypography.cardTitle,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .heightIn(min = 36.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(Color.White.copy(alpha = 0.14f))
                                        .semantics { role = Role.Button }
                                        .clickable { showPermissionsDialog = true }
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text("الأذونات", style = RasidTypography.badge, color = Color.White)
                                }
                            }

                            Text(
                                text = statusSub,
                                style = RasidTypography.caption,
                                color = Color.White.copy(alpha = 0.72f),
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                val modes = listOf(
                                    AutomationMode.FULL_AUTO to "تلقائي",
                                    AutomationMode.FLOATING_ASSIST to "عائم سريع",
                                    AutomationMode.SMS_DIRECT to "SMS مباشر",
                                )
                                modes.forEach { (m, label) ->
                                    val selected = preferredMode == m
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 36.dp)
                                            .clip(RoundedCornerShape(50))
                                            .background(if (selected) Color.White else Color.White.copy(alpha = 0.10f))
                                            .semantics { role = Role.Button }
                                            .clickable { viewModel.setSelectedMessagingMode(m) }
                                            .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = label,
                                            style = RasidTypography.badge,
                                            color = if (selected) RasidPalette.HeroObsidianStartLight else Color.White.copy(alpha = 0.85f),
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 2. Collapsible Templates & Separate Debit/Credit Preview Card
            item(key = "template_card") {
                val activeTemplateTitle = viewModel.activeTemplate()?.title ?: "القالب الافتراضي"
                AppCard(isDark = isDark) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { templateExpanded = !templateExpanded }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(RasidSemanticColors.primaryBg(isDark)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = AppIcons.FileText,
                                        contentDescription = null,
                                        tint = RasidSemanticColors.primary(isDark),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "القالب ومعاينة الرسالة",
                                        style = RasidTypography.cardTitle,
                                        fontSize = 14.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = if (settings.useSeparateTemplatesByDirection) {
                                            "قوالب منفصلة (عليه / له) • $activeTemplateTitle"
                                        } else {
                                            activeTemplateTitle
                                        },
                                        style = RasidTypography.caption,
                                        color = RasidSemanticColors.textMuted(isDark),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Icon(
                                imageVector = if (templateExpanded) AppIcons.ChevronUp else AppIcons.ChevronDown,
                                contentDescription = if (templateExpanded) "طي" else "توسيع",
                                tint = RasidSemanticColors.textMuted(isDark),
                                modifier = Modifier.size(18.dp),
                            )
                        }

                        AnimatedVisibility(
                            visible = templateExpanded,
                            enter = expandVertically(),
                            exit = shrinkVertically(),
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                FintechDivider(isDark = isDark)
                                FintechSwitchRow(
                                    title = "رسائل منفصلة لـ (عليه) و(له)",
                                    summary = if (settings.useSeparateTemplatesByDirection) {
                                        "رسالة خاصة لكل طرف تلقائياً"
                                    } else {
                                        "قالب موحد للجميع"
                                    },
                                    checked = settings.useSeparateTemplatesByDirection,
                                    onCheckedChange = viewModel::updateSeparateTemplatesByDirection,
                                    isDark = isDark,
                                )
                                FintechDivider(isDark = isDark)

                                if (templates.isNotEmpty()) {
                                    if (settings.useSeparateTemplatesByDirection) {
                                        val debitIdx = templates.indexOfFirst { it.id == settings.selectedDebitTemplateId }.takeIf { it >= 0 } ?: 0
                                        FintechSelectorPreferenceRow(
                                            title = "قالب عملاء (عليه)",
                                            items = templates.map { it.title },
                                            selectedIndex = debitIdx,
                                            isDark = isDark,
                                            onSelectedIndexChange = { idx ->
                                                templates.getOrNull(idx)?.let { viewModel.selectDebitTemplate(it.id) }
                                            },
                                        )
                                        FintechDivider(isDark = isDark)
                                        val creditIdx = templates.indexOfFirst { it.id == settings.selectedCreditTemplateId }.takeIf { it >= 0 } ?: 0
                                        FintechSelectorPreferenceRow(
                                            title = "قالب عملاء (له)",
                                            items = templates.map { it.title },
                                            selectedIndex = creditIdx,
                                            isDark = isDark,
                                            onSelectedIndexChange = { idx ->
                                                templates.getOrNull(idx)?.let { viewModel.selectCreditTemplate(it.id) }
                                            },
                                        )
                                    } else {
                                        val selectedIdx = templates.indexOfFirst { it.id == settings.selectedTemplateId }.takeIf { it >= 0 } ?: 0
                                        FintechSelectorPreferenceRow(
                                            title = "القالب المعتمد",
                                            items = templates.map { it.title },
                                            selectedIndex = selectedIdx,
                                            isDark = isDark,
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
                                    FintechSegmentedBar(
                                        tabs = listOf("معاينة (عليه)", "معاينة (له)"),
                                        selectedIndex = samplePreviewDirectionIdx,
                                        onSelect = { samplePreviewDirectionIdx = it },
                                        isDark = isDark,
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
                                        FintechSquircleTile(
                                            title = "القوالب",
                                            icon = AppIcons.FileText,
                                            tint = RasidSemanticColors.textPrimary(isDark),
                                            iconBg = RasidSemanticColors.subSurface(isDark),
                                            isDark = isDark,
                                            onClick = onOpenTemplatesManager,
                                            modifier = Modifier.weight(1f),
                                        )
                                        FintechSquircleTile(
                                            title = "إرسال اختباري",
                                            icon = AppIcons.FlaskTest,
                                            tint = RasidSemanticColors.primary(isDark),
                                            iconBg = RasidSemanticColors.primaryBg(isDark),
                                            isDark = isDark,
                                            onClick = onOpenTestSendDialog,
                                            modifier = Modifier.weight(1f),
                                        )
                                        FintechSquircleTile(
                                            title = "السجل",
                                            icon = AppIcons.History,
                                            tint = RasidSemanticColors.whatsAppGreen,
                                            iconBg = RasidSemanticColors.whatsAppBg(isDark),
                                            isDark = isDark,
                                            badgeCount = sendLogs.size,
                                            onClick = onOpenLogsSheet,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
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
                            val visibleIds = remember(visibleEligibleCustomers) {
                                visibleEligibleCustomers.map { it.id }.toSet()
                            }
                            val allSelected = visibleIds.isNotEmpty() && visibleIds.all { it in selectedIds }
                            FintechInlineTextButton(
                                text = if (allSelected) "إلغاء" else "الكل",
                                color = RasidSemanticColors.primary(isDark),
                                onClick = {
                                    if (allSelected) {
                                        viewModel.deselectRecipients(visibleIds)
                                    } else {
                                        viewModel.selectAllEligible(visibleEligibleCustomers)
                                    }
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
                        isSmsDirectMode = preferredMode == AutomationMode.SMS_DIRECT,
                        defaultCountryCode = settings.defaultCountryCode,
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
                        onQuickWhatsApp = {
                            viewModel.openSingleWhatsAppChat(customer, modeOverride = preferredMode)
                        },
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
                        automation.isRunning && automation.mode == AutomationMode.SMS_DIRECT ->
                            "جاري إرسال SMS (${automation.currentIndex}/${automation.totalCount})"
                        automation.isRunning -> "جاري الإرسال (${automation.currentIndex}/${automation.totalCount})"
                        preferredMode == AutomationMode.SMS_DIRECT -> "بدء إرسال SMS مباشر ($selectedReadyCount عميل)"
                        preferredMode == AutomationMode.FLOATING_ASSIST -> "بدء الإرسال السريع ($selectedReadyCount عميل)"
                        else -> "بدء الإرسال التلقائي ($selectedReadyCount عميل)"
                    },
                    onClick = {
                        hasAccessibility = PermissionHelper.isAccessibilityServiceEnabled(context)
                        hasOverlay = PermissionHelper.canDrawOverlays(context)
                        hasSendSms = PermissionHelper.hasSendSmsPermission(context)
                        hasPhoneState = PermissionHelper.hasPhoneStatePermission(context)
                        val missingPerms = when (preferredMode) {
                            AutomationMode.SMS_DIRECT -> !hasSendSms
                            AutomationMode.FULL_AUTO -> !hasOverlay || !hasAccessibility ||
                                (settings.smsFallbackWhenNotOnWhatsApp && !hasSendSms)
                            AutomationMode.FLOATING_ASSIST -> !hasOverlay
                        }
                        when {
                            missingPerms -> showPermissionsDialog = true
                            preferredMode != AutomationMode.SMS_DIRECT && !PermissionHelper.hasInternetConnection(context) ->
                                showOfflineDialog = true
                            else -> showConfirmStartDialog = true
                        }
                    },
                    enabled = selectedReadyCount > 0 && !automation.isRunning,
                )
            }
        }
    }

    if (hostModals) {
        MessagingModalsHost(
            viewModel = viewModel,
            isDark = isDark,
            showLogsSheet = showLogsSheet,
            showTestSendDialog = showTestSendDialog,
            activeModeOverride = preferredMode,
            onDismissLogsSheet = onDismissLogsSheet,
            onDismissTestSendDialog = onDismissTestSendDialog,
        )
    }

    SmsCampaignDashboardDialog(
        show = showSmsMonitorDialog,
        snapshot = automation,
        isDark = isDark,
        onTogglePause = { WhatsAppAutomationManager.togglePause() },
        onStop = { WhatsAppAutomationManager.stopCampaign(context) },
        onRetryFailed = { viewModel.retryFailedCampaign() },
        onOpenFullLogs = {
            showSmsMonitorDialog = false
            onOpenLogsSheet()
        },
        onDismiss = { showSmsMonitorDialog = false },
    )

    // Permissions Guide Dialog
    FintechDialog(
        show = showPermissionsDialog,
        title = if (preferredMode == AutomationMode.SMS_DIRECT) "إذن الرسائل القصيرة SMS" else "إعداد أذونات الإرسال",
        summary = if (preferredMode == AutomationMode.SMS_DIRECT) {
            "امنح إذن SMS للإرسال المباشر، وإذن الهاتف لاختيار الشريحة."
        } else {
            "فعّل الظهور فوق التطبيقات وإمكانية الوصول للبدء."
        },
        isDark = isDark,
        onDismissRequest = { showPermissionsDialog = false },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (preferredMode == AutomationMode.SMS_DIRECT) {
                AppCard(
                    isDark = isDark,
                    cornerRadius = DesignTokens.SubCardRadius,
                    onClick = { smsPermissionLauncher.launch(Manifest.permission.SEND_SMS) },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("1. إذن إرسال SMS المباشر", style = RasidTypography.body, fontWeight = FontWeight.SemiBold)
                        StatusPill(
                            text = if (hasSendSms) "مفعّل ✓" else "تفعيل",
                            textColor = if (hasSendSms) RasidSemanticColors.owedToText(isDark) else RasidSemanticColors.oweText(isDark),
                            backgroundColor = if (hasSendSms) RasidSemanticColors.owedToBg(isDark) else RasidSemanticColors.oweBg(isDark),
                        )
                    }
                }
                AppCard(
                    isDark = isDark,
                    cornerRadius = DesignTokens.SubCardRadius,
                    onClick = { phoneStateLauncher.launch(Manifest.permission.READ_PHONE_STATE) },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("2. إذن الشرائح (للهواتف بشريحتين)", style = RasidTypography.body, fontWeight = FontWeight.SemiBold)
                        StatusPill(
                            text = if (hasPhoneState) "مفعّل ✓" else "اختياري",
                            textColor = if (hasPhoneState) RasidSemanticColors.owedToText(isDark) else RasidSemanticColors.primary(isDark),
                            backgroundColor = if (hasPhoneState) RasidSemanticColors.owedToBg(isDark) else RasidSemanticColors.primaryBg(isDark),
                        )
                    }
                }
            } else {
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

                if (settings.smsFallbackWhenNotOnWhatsApp) {
                    AppCard(
                        isDark = isDark,
                        cornerRadius = DesignTokens.SubCardRadius,
                        onClick = { smsPermissionLauncher.launch(Manifest.permission.SEND_SMS) },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("4. إذن إرسال SMS تلقائياً", style = RasidTypography.body, fontWeight = FontWeight.SemiBold)
                            StatusPill(
                                text = if (hasSendSms) "مفعّل ✓" else "تفعيل",
                                textColor = if (hasSendSms) RasidSemanticColors.owedToText(isDark) else RasidSemanticColors.warningText(isDark),
                                backgroundColor = if (hasSendSms) RasidSemanticColors.owedToBg(isDark) else RasidSemanticColors.warningBg(isDark),
                            )
                        }
                    }
                }

                if (hasOverlay && selectedReadyCount > 0) {
                    PrimaryActionButton(
                        text = "بدء بالوضع العائم فوراً ($selectedReadyCount)",
                        onClick = {
                            viewModel.setSelectedMessagingMode(AutomationMode.FLOATING_ASSIST)
                            showPermissionsDialog = false
                            viewModel.startWhatsAppCampaign(AutomationMode.FLOATING_ASSIST)
                        },
                    )
                }
            }

            SecondaryActionButton(
                text = "إغلاق",
                isDark = isDark,
                onClick = { showPermissionsDialog = false },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    FintechDialog(
        show = showOfflineDialog,
        title = "لا يوجد اتصال بالإنترنت",
        summary = "يلزم اتصال بالإنترنت لإرسال رسائل واتساب. يمكنك التحويل إلى SMS مباشر دون إنترنت.",
        isDark = isDark,
        onDismissRequest = { showOfflineDialog = false },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SecondaryActionButton(
                    text = "إلغاء",
                    isDark = isDark,
                    onClick = { showOfflineDialog = false },
                    modifier = Modifier.weight(1f),
                )
                SecondaryActionButton(
                    text = "إرسال عبر SMS",
                    isDark = isDark,
                    containerColor = RasidSemanticColors.primary(isDark),
                    textColor = Color.White,
                    onClick = {
                        showOfflineDialog = false
                        viewModel.setSelectedMessagingMode(AutomationMode.SMS_DIRECT)
                        hasSendSms = PermissionHelper.hasSendSmsPermission(context)
                        if (hasSendSms) {
                            showConfirmStartDialog = true
                        } else {
                            showPermissionsDialog = true
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
            }
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                FintechInlineTextButton(
                    text = "متابعة بواتساب على أي حال",
                    color = RasidSemanticColors.textSecondary(isDark),
                    onClick = {
                        showOfflineDialog = false
                        showConfirmStartDialog = true
                    },
                )
            }
        }
    }

    val confirmDesc = when {
        preferredMode == AutomationMode.SMS_DIRECT ->
            "إرسال SMS مباشرة إلى $selectedReadyCount عميل (${filter.label})."
        preferredMode == AutomationMode.FULL_AUTO && settings.smsFallbackWhenNotOnWhatsApp ->
            "إرسال تلقائي إلى $selectedReadyCount عميل (${filter.label}) بفاصل ${settings.delayBetweenMessagesSec} ث، مع SMS عند غياب واتساب."
        preferredMode == AutomationMode.FULL_AUTO ->
            "إرسال تلقائي إلى $selectedReadyCount عميل (${filter.label}) بفاصل ${settings.delayBetweenMessagesSec} ث."
        else ->
            "إرسال سريع بالزر العائم إلى $selectedReadyCount عميل (${filter.label})."
    }
    FintechDialog(
        show = showConfirmStartDialog,
        title = when (preferredMode) {
            AutomationMode.SMS_DIRECT -> "تأكيد الإرسال المباشر SMS"
            AutomationMode.FULL_AUTO -> "تأكيد الإرسال التلقائي"
            AutomationMode.FLOATING_ASSIST -> "تأكيد الإرسال السريع"
        },
        summary = confirmDesc,
        isDark = isDark,
        onDismissRequest = { showConfirmStartDialog = false },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (selectedIncompletePhoneCount > 0) {
                StatusPill(
                    text = "تنبيه: $selectedIncompletePhoneCount عميل برقم ناقص الطول",
                    textColor = RasidSemanticColors.warningText(isDark),
                    backgroundColor = RasidSemanticColors.warningBg(isDark),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SecondaryActionButton(
                    text = "إلغاء",
                    isDark = isDark,
                    onClick = { showConfirmStartDialog = false },
                    modifier = Modifier.weight(1f),
                )
                SecondaryActionButton(
                    text = "ابدأ الآن",
                    isDark = isDark,
                    containerColor = RasidSemanticColors.primary(isDark),
                    textColor = Color.White,
                    onClick = {
                        showConfirmStartDialog = false
                        val ok = viewModel.startWhatsAppCampaign(preferredMode)
                        if (ok && preferredMode == AutomationMode.SMS_DIRECT) {
                            showSmsMonitorDialog = true
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
fun MessagingModalsHost(
    viewModel: MainViewModel,
    isDark: Boolean,
    showLogsSheet: Boolean,
    showTestSendDialog: Boolean,
    activeModeOverride: AutomationMode? = null,
    onDismissLogsSheet: () -> Unit,
    onDismissTestSendDialog: () -> Unit,
) {
    val settings by viewModel.settings.collectAsState()
    val sendLogs by viewModel.sendLogs.collectAsState()

    var testPhone by remember(settings.testWhatsAppPhone, showTestSendDialog) {
        mutableStateOf(settings.testWhatsAppPhone)
    }
    var testDirIdx by remember(showTestSendDialog) { mutableIntStateOf(0) }
    val isSmsDirectMode = activeModeOverride == AutomationMode.SMS_DIRECT ||
        (activeModeOverride == null && settings.whatsAppAppMode == WhatsAppAppMode.SMS_DIRECT)
    val channelLabel = if (isSmsDirectMode) "رسالة SMS" else "رسالة واتساب"

    FintechDialog(
        show = showTestSendDialog,
        title = "إرسال تجربة ($channelLabel)",
        summary = "اختبر القالب على رقم محدد.",
        isDark = isDark,
        onDismissRequest = onDismissTestSendDialog,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            AppFormField(
                value = testPhone,
                onValueChange = { testPhone = it },
                label = "رقم الاختبار",
                placeholder = "مثال: 77xxxxxxx",
                isDark = isDark,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            )
            FintechSegmentedBar(
                tabs = listOf("نموذج (عليه)", "نموذج (له)"),
                selectedIndex = testDirIdx,
                onSelect = { testDirIdx = it },
                isDark = isDark,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SecondaryActionButton(
                    text = "إغلاق",
                    isDark = isDark,
                    onClick = onDismissTestSendDialog,
                    modifier = Modifier.weight(1f),
                )
                SecondaryActionButton(
                    text = "إرسال اختباري",
                    isDark = isDark,
                    containerColor = RasidSemanticColors.primary(isDark),
                    textColor = Color.White,
                    enabled = testPhone.isNotBlank(),
                    onClick = {
                        viewModel.updateTestWhatsAppPhone(testPhone)
                        viewModel.sendTestWhatsAppMessage(
                            rawPhoneOverride = testPhone,
                            direction = if (testDirIdx == 0) BalanceDirection.DEBIT_ON_CUSTOMER else BalanceDirection.CREDIT_TO_CUSTOMER,
                            modeOverride = activeModeOverride,
                        )
                        onDismissTestSendDialog()
                    },
                    modifier = Modifier.weight(1f),
                )
            }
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
private fun SmsCampaignDashboardDialog(
    show: Boolean,
    snapshot: AutomationSnapshot,
    isDark: Boolean,
    onTogglePause: () -> Unit,
    onStop: () -> Unit,
    onRetryFailed: () -> Unit,
    onOpenFullLogs: () -> Unit,
    onDismiss: () -> Unit,
) {
    val title = when {
        snapshot.isRunning -> "حملة SMS المباشرة"
        snapshot.phase == AutomationPhase.COMPLETED -> "تقرير إرسال SMS"
        snapshot.phase == AutomationPhase.STOPPED -> "تقرير الحملة الموقوفة"
        else -> "متابعة إرسال SMS"
    }
    var reportFilterIdx by remember(show) { mutableIntStateOf(0) }
    FintechDialog(
        show = show,
        title = title,
        summary = snapshot.activeSimLabel.ifEmpty { "الشريحة الافتراضية" },
        isDark = isDark,
        onDismissRequest = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val total = snapshot.totalCount.coerceAtLeast(1)
            val progress = (snapshot.currentIndex.toFloat() / total.toFloat()).coerceIn(0f, 1f)
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(RoundedCornerShape(50)),
                color = RasidSemanticColors.owedToText(isDark),
                trackColor = RasidSemanticColors.subSurface(isDark),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                SmsCounterTile(
                    label = "تم التسليم",
                    count = snapshot.smsSentCount,
                    tint = RasidSemanticColors.owedToText(isDark),
                    bg = RasidSemanticColors.owedToBg(isDark),
                    modifier = Modifier.weight(1f),
                )
                SmsCounterTile(
                    label = "فشل",
                    count = snapshot.failedCount,
                    tint = RasidSemanticColors.oweText(isDark),
                    bg = RasidSemanticColors.oweBg(isDark),
                    modifier = Modifier.weight(1f),
                )
                SmsCounterTile(
                    label = "المتبقي",
                    count = (snapshot.totalCount - snapshot.currentIndex).coerceAtLeast(0),
                    tint = RasidSemanticColors.primary(isDark),
                    bg = RasidSemanticColors.primaryBg(isDark),
                    modifier = Modifier.weight(1f),
                )
            }

            if (snapshot.isRunning && snapshot.currentCustomerName.isNotEmpty()) {
                AppCard(isDark = isDark, cornerRadius = DesignTokens.SubCardRadius) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(11.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = snapshot.currentCustomerName,
                                style = RasidTypography.cardTitle,
                                fontSize = 13.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            LtrPhoneText(phone = snapshot.currentPhone, fontSizeSp = 11.5f)
                        }
                        if (snapshot.currentMessagePreview.isNotEmpty()) {
                            Text(
                                text = snapshot.currentMessagePreview,
                                style = RasidTypography.caption,
                                color = RasidSemanticColors.textSecondary(isDark),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = snapshot.statusText,
                            style = RasidTypography.badge,
                            color = RasidSemanticColors.primary(isDark),
                        )
                    }
                }
            } else if (snapshot.statusText.isNotEmpty()) {
                Text(
                    text = snapshot.statusText,
                    style = RasidTypography.body,
                    color = RasidSemanticColors.textSecondary(isDark),
                )
            }

            if (snapshot.reportItems.isNotEmpty()) {
                val failedItemsCount = remember(snapshot.reportItems) { snapshot.reportItems.count { !it.success } }
                val displayedReportItems = remember(snapshot.reportItems, reportFilterIdx) {
                    if (reportFilterIdx == 1) snapshot.reportItems.filter { !it.success } else snapshot.reportItems
                }
                FintechSegmentedBar(
                    tabs = listOf("الكل (${snapshot.reportItems.size})", "فاشلة ($failedItemsCount)"),
                    selectedIndex = reportFilterIdx,
                    onSelect = { reportFilterIdx = it },
                    isDark = isDark,
                )
                if (displayedReportItems.isEmpty()) {
                    Text(
                        text = "لا توجد حالات فاشلة ✓",
                        style = RasidTypography.body,
                        color = RasidSemanticColors.owedToText(isDark),
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 210.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(displayedReportItems, key = { "${it.customerId}_${it.timestamp}" }) { item ->
                        AppCard(isDark = isDark, cornerRadius = 12.dp) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = item.customerName,
                                        style = RasidTypography.cardTitle,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = item.detail,
                                        style = RasidTypography.badge,
                                        color = RasidSemanticColors.textMuted(isDark),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                StatusPill(
                                    text = if (item.success) "تم ✓ (${item.partsCount})" else "فشل ✕",
                                    textColor = if (item.success) RasidSemanticColors.owedToText(isDark) else RasidSemanticColors.oweText(isDark),
                                    backgroundColor = if (item.success) RasidSemanticColors.owedToBg(isDark) else RasidSemanticColors.oweBg(isDark),
                                )
                            }
                        }
                    }
                    }
                }
            }

            if (snapshot.isRunning) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SecondaryActionButton(
                        text = if (snapshot.isPaused) "استئناف" else "إيقاف مؤقت",
                        isDark = isDark,
                        onClick = onTogglePause,
                        modifier = Modifier.weight(1f),
                    )
                    SecondaryActionButton(
                        text = "إيقاف الحملة",
                        isDark = isDark,
                        containerColor = RasidSemanticColors.oweBg(isDark),
                        textColor = RasidSemanticColors.oweText(isDark),
                        onClick = onStop,
                        modifier = Modifier.weight(1f),
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (snapshot.failedCount > 0) {
                        SecondaryActionButton(
                            text = "إعادة الفاشلة (${snapshot.failedCount})",
                            isDark = isDark,
                            containerColor = RasidSemanticColors.warningBg(isDark),
                            textColor = RasidSemanticColors.warningText(isDark),
                            onClick = onRetryFailed,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    SecondaryActionButton(
                        text = "السجل الكامل",
                        isDark = isDark,
                        containerColor = RasidSemanticColors.primaryBg(isDark),
                        textColor = RasidSemanticColors.primary(isDark),
                        onClick = onOpenFullLogs,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            SecondaryActionButton(
                text = "إغلاق",
                isDark = isDark,
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun SmsCounterTile(
    label: String,
    count: Int,
    tint: Color,
    bg: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .padding(vertical = 8.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = count.toString(),
            style = RasidTypography.cardTitle,
            fontSize = 16.sp,
            color = tint,
        )
        Text(
            text = label,
            style = RasidTypography.badge,
            color = tint,
            maxLines = 1,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecipientRowCard(
    customer: CustomerEntity,
    isEligible: Boolean,
    isChecked: Boolean,
    isSmsDirectMode: Boolean,
    defaultCountryCode: String,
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
                FintechCheckCircle(
                    checked = isChecked,
                    onToggle = if (isEligible) onToggleSelect else null,
                    isDark = isDark,
                    enabled = isEligible,
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = customer.name,
                        style = RasidTypography.cardTitle,
                        fontSize = 14.5.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (customer.phone.isNotEmpty()) {
                            LtrPhoneText(phone = customer.phone, fontSizeSp = 12f)
                            if (NormalizationUtils.isLikelyIncompleteMobilePhone(customer.normalizedPhone, defaultCountryCode)) {
                                StatusPill(
                                    text = "رقم ناقص",
                                    textColor = RasidSemanticColors.warningText(isDark),
                                    backgroundColor = RasidSemanticColors.warningBg(isDark),
                                )
                            }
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
                            customer.lastMessageStatus == "SMS_SENT" -> StatusPill(
                                text = "تم إرسال SMS ✓",
                                textColor = RasidSemanticColors.primary(isDark),
                                backgroundColor = RasidSemanticColors.primaryBg(isDark),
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

            FintechDivider(isDark = isDark)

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
                            label = if (isSmsDirectMode) "SMS" else "واتساب",
                            icon = if (isSmsDirectMode) AppIcons.MessageCircle else AppIcons.Send,
                            textColor = if (isSmsDirectMode) RasidSemanticColors.primary(isDark) else RasidSemanticColors.whatsAppGreen,
                            bgColor = if (isSmsDirectMode) RasidSemanticColors.primaryBg(isDark) else RasidSemanticColors.whatsAppBg(isDark),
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
            .heightIn(min = 36.dp)
            .clip(RoundedCornerShape(50))
            .background(bgColor)
            .semantics { role = Role.Button }
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 7.dp),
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
    var filterIdx by remember(show) { mutableIntStateOf(0) }
    var showClearConfirm by remember { mutableStateOf(false) }

    val sentCount = remember(logs) { logs.count { it.status == "SENT" || it.status == "SMS_SENT" } }
    val failedCount = remember(logs) { logs.count { it.status == "FAILED" } }
    val filteredLogs = remember(logs, filterIdx) {
        when (filterIdx) {
            1 -> logs.filter { it.status == "SENT" || it.status == "SMS_SENT" }
            2 -> logs.filter { it.status == "FAILED" }
            else -> logs
        }
    }

    FintechBottomSheet(
        show = show,
        title = "سجل الإرسال",
        isDark = isDark,
        endAction = if (logs.isNotEmpty()) {
            {
                FintechInlineTextButton(
                    text = "مسح",
                    color = RasidSemanticColors.oweText(isDark),
                    onClick = { showClearConfirm = true },
                )
            }
        } else null,
        onDismissRequest = onDismiss,
    ) {
        if (logs.isEmpty()) {
            Box(modifier = Modifier.padding(bottom = 24.dp)) {
                EmptyStateCard(icon = AppIcons.Send, title = "لا يوجد سجل إرسال بعد", isDark = isDark)
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FintechSegmentedBar(
                    tabs = listOf("الكل (${logs.size})", "نجح ($sentCount)", "فشل ($failedCount)"),
                    selectedIndex = filterIdx,
                    onSelect = { filterIdx = it },
                    isDark = isDark,
                )
                if (filteredLogs.isEmpty()) {
                    EmptyStateCard(
                        icon = AppIcons.Send,
                        title = "لا توجد سجلات في هذا التصنيف",
                        isDark = isDark,
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                        contentPadding = PaddingValues(bottom = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(filteredLogs, key = { it.id }) { log ->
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
                                        LtrPhoneText(phone = log.phone, fontSizeSp = 12f)
                                        if (!log.errorReason.isNullOrEmpty()) {
                                            Text(
                                                text = log.errorReason,
                                                style = RasidTypography.badge,
                                                color = if (log.status == "SMS_SENT") {
                                                    RasidSemanticColors.primary(isDark)
                                                } else {
                                                    RasidSemanticColors.oweText(isDark)
                                                },
                                            )
                                        }
                                    }
                                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        val (statusLabel, tc, bg) = when (log.status) {
                                            "SENT" -> Triple("نجح ✓", RasidSemanticColors.owedToText(isDark), RasidSemanticColors.owedToBg(isDark))
                                            "SMS_SENT" -> Triple("SMS ✓", RasidSemanticColors.primary(isDark), RasidSemanticColors.primaryBg(isDark))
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
    }

    FintechDialog(
        show = showClearConfirm,
        title = "مسح سجل الإرسال",
        summary = "سيتم حذف جميع السجلات (${logs.size}).",
        isDark = isDark,
        onDismissRequest = { showClearConfirm = false },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SecondaryActionButton(
                text = "إلغاء",
                isDark = isDark,
                onClick = { showClearConfirm = false },
                modifier = Modifier.weight(1f),
            )
            SecondaryActionButton(
                text = "مسح الكل",
                isDark = isDark,
                containerColor = RasidSemanticColors.oweText(isDark),
                textColor = Color.White,
                onClick = {
                    showClearConfirm = false
                    onClear()
                },
                modifier = Modifier.weight(1f),
            )
        }
    }
}
