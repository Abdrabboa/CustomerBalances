package com.rasid.balances.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.rasid.balances.BuildConfig
import com.rasid.balances.data.local.CustomerEntity
import com.rasid.balances.data.local.MessageTemplateEntity
import com.rasid.balances.data.prefs.AppThemeMode
import com.rasid.balances.data.prefs.WhatsAppAppMode
import com.rasid.balances.ui.components.AppCard
import com.rasid.balances.ui.components.AppFormField
import com.rasid.balances.ui.components.AppIcons
import com.rasid.balances.ui.components.BackupInspectDialog
import com.rasid.balances.ui.components.FilterChipPill
import com.rasid.balances.ui.components.FintechBottomSheet
import com.rasid.balances.ui.components.FintechDialog
import com.rasid.balances.ui.components.FintechDivider
import com.rasid.balances.ui.components.FintechInlineTextButton
import com.rasid.balances.ui.components.FintechPreferenceRow
import com.rasid.balances.ui.components.FintechSectionTitle
import com.rasid.balances.ui.components.FintechSegmentedBar
import com.rasid.balances.ui.components.FintechSelectorPreferenceRow
import com.rasid.balances.ui.components.FintechSwitchRow
import com.rasid.balances.ui.components.HeroObsidianCard
import com.rasid.balances.ui.components.LtrPhoneText
import com.rasid.balances.ui.components.PrimaryActionButton
import com.rasid.balances.ui.components.SecondaryActionButton
import com.rasid.balances.ui.components.StatusPill
import com.rasid.balances.ui.theme.DesignTokens
import com.rasid.balances.ui.theme.RasidPalette
import com.rasid.balances.ui.theme.RasidSemanticColors
import com.rasid.balances.ui.theme.RasidTypography
import com.rasid.balances.ui.viewmodel.AppUpdatePhase
import com.rasid.balances.ui.viewmodel.MainViewModel
import com.rasid.balances.util.BalanceDirection
import com.rasid.balances.util.NormalizationUtils
import com.rasid.balances.util.PermissionHelper
import com.rasid.balances.util.TemplateEngine
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(
    viewModel: MainViewModel,
    isDark: Boolean,
    onOpenTemplatesSheet: () -> Unit,
    onOpenContactMatcher: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val settings by viewModel.settings.collectAsState()
    val templates by viewModel.templates.collectAsState()
    val allCustomers by viewModel.allCustomers.collectAsState()
    val stats by viewModel.customerStats.collectAsState()
    val backupState by viewModel.backupState.collectAsState()
    val updateState by viewModel.updateState.collectAsState()

    var hasAccessibility by remember { mutableStateOf(PermissionHelper.isAccessibilityServiceEnabled(context)) }
    var hasOverlay by remember { mutableStateOf(PermissionHelper.canDrawOverlays(context)) }
    var hasSendSms by remember { mutableStateOf(PermissionHelper.hasSendSmsPermission(context)) }
    var hasPhoneState by remember { mutableStateOf(PermissionHelper.hasPhoneStatePermission(context)) }
    var activeSims by remember { mutableStateOf(PermissionHelper.getActiveSimCards(context)) }
    var hasOfficialWa by remember { mutableStateOf(PermissionHelper.isPackageInstalled(context, "com.whatsapp")) }
    var hasBusinessWa by remember { mutableStateOf(PermissionHelper.isPackageInstalled(context, "com.whatsapp.w4b")) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasAccessibility = PermissionHelper.isAccessibilityServiceEnabled(context)
                hasOverlay = PermissionHelper.canDrawOverlays(context)
                hasSendSms = PermissionHelper.hasSendSmsPermission(context)
                hasPhoneState = PermissionHelper.hasPhoneStatePermission(context)
                activeSims = PermissionHelper.getActiveSimCards(context)
                hasOfficialWa = PermissionHelper.isPackageInstalled(context, "com.whatsapp")
                hasBusinessWa = PermissionHelper.isPackageInstalled(context, "com.whatsapp.w4b")
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var showCompanyDialog by remember { mutableStateOf(false) }
    var showCountryCodeDialog by remember { mutableStateOf(false) }
    var showOverdueThresholdDialog by remember { mutableStateOf(false) }
    var showTestPhoneDialog by remember { mutableStateOf(false) }
    var showBackupExportDialog by remember { mutableStateOf(false) }
    var pendingBackupPassword by remember { mutableStateOf<String?>(null) }
    var showClearDataDialog by remember { mutableStateOf(false) }
    var showAboutSheet by remember { mutableStateOf(false) }
    var showPrivacySheet by remember { mutableStateOf(false) }
    var showDeveloperSheet by remember { mutableStateOf(false) }

    val dateFmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US) }

    val createBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        val pass = pendingBackupPassword
        pendingBackupPassword = null
        if (uri != null) {
            viewModel.exportBackupToUri(uri, pass)
        }
    }

    val openBackupForRestoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.inspectBackupFromUri(uri, forRestore = true)
        }
    }

    val openBackupForVerifyLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.inspectBackupFromUri(uri, forRestore = false)
        }
    }

    var pendingEnableSmsFallback by remember { mutableStateOf(false) }
    var pendingSelectSmsDirectMode by remember { mutableStateOf(false) }

    val smsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasSendSms = granted
        if (granted) {
            if (pendingEnableSmsFallback) {
                viewModel.updateSmsFallbackWhenNotOnWhatsApp(true)
            }
            if (pendingSelectSmsDirectMode) {
                viewModel.updateWhatsAppMode(WhatsAppAppMode.SMS_DIRECT)
                viewModel.showToastMessage("تم اختيار رسائل SMS المباشرة كبرنامج مراسلة افتراضي")
            }
        } else {
            if (pendingEnableSmsFallback) {
                viewModel.updateSmsFallbackWhenNotOnWhatsApp(false)
            }
            viewModel.showToastMessage("يلزم منح إذن إرسال SMS للاستمرار", isError = true)
        }
        pendingEnableSmsFallback = false
        pendingSelectSmsDirectMode = false
    }

    val phoneStateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasPhoneState = granted
        activeSims = if (granted) PermissionHelper.getActiveSimCards(context) else emptyList()
        if (!granted) {
            viewModel.showToastMessage("سيتم استخدام شريحة الرسائل الافتراضية بالنظام")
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
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "sec_backup_hero") {
            val backupMeta = if (settings.lastBackupAt > 0L) {
                val kb = maxOf(1L, settings.lastBackupSizeBytes / 1024L)
                "آخر نسخة: ${dateFmt.format(Date(settings.lastBackupAt))} • $kb ك.ب"
            } else {
                "لم يتم حفظ نسخة احتياطية مشفرة بعد"
            }
            HeroObsidianCard(isDark = isDark) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "خزنة النسخ الاحتياطي",
                                style = RasidTypography.cardTitle,
                                fontSize = 17.sp,
                                color = Color.White,
                            )
                            Text(
                                text = backupMeta,
                                style = RasidTypography.caption,
                                color = Color.White.copy(alpha = 0.72f),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = AppIcons.ShieldCheck,
                                contentDescription = null,
                                tint = RasidPalette.CreditDark,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(50))
                                .background(Color.White)
                                .clickable { showBackupExportDialog = true }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "تصدير نسخة",
                                style = RasidTypography.badge,
                                color = RasidPalette.HeroObsidianStartLight,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(50))
                                .background(Color.White.copy(alpha = 0.14f))
                                .clickable { openBackupForRestoreLauncher.launch(arrayOf("*/*")) }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "استعادة نسخة",
                                style = RasidTypography.badge,
                                color = Color.White,
                            )
                        }
                    }
                }
            }
        }

        item(key = "sec_business") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FintechSectionTitle(title = "النشاط والعملة", isDark = isDark)
                AppCard(isDark = isDark) {
                    FintechPreferenceRow(
                        title = "اسم النشاط",
                        summary = settings.companyName.ifEmpty { "غير محدد" },
                        icon = AppIcons.Wallet,
                        isDark = isDark,
                        onClick = { showCompanyDialog = true },
                    )
                    FintechDivider(isDark = isDark)
                    val currencyValues = listOf("ريال يمني", "ريال سعودي", "دولار")
                    val currencyLabels = listOf("ريال يمني (افتراضي)", "ريال سعودي", "دولار")
                    val curIdx = currencyValues.indexOf(settings.defaultCurrency).takeIf { it >= 0 } ?: 0
                    FintechSelectorPreferenceRow(
                        title = "العملة الافتراضية",
                        items = currencyLabels,
                        selectedIndex = curIdx,
                        icon = AppIcons.TrendingUp,
                        iconTint = RasidSemanticColors.owedToText(isDark),
                        iconBg = RasidSemanticColors.owedToBg(isDark),
                        isDark = isDark,
                        onSelectedIndexChange = { idx -> viewModel.updateDefaultCurrency(currencyValues[idx]) },
                    )
                    FintechDivider(isDark = isDark)
                    FintechPreferenceRow(
                        title = "رمز الدولة",
                        valuePill = if (settings.defaultCountryCode.isEmpty()) "بدون" else "+${settings.defaultCountryCode}",
                        icon = AppIcons.Phone,
                        isDark = isDark,
                        onClick = { showCountryCodeDialog = true },
                    )
                    FintechDivider(isDark = isDark)
                    FintechPreferenceRow(
                        title = "حد تنبيه الديون المرتفعة",
                        summary = if (settings.overdueAlertThreshold > 0.004) {
                            "${NormalizationUtils.formatAbsAmount(settings.overdueAlertThreshold)} ${settings.defaultCurrency}"
                        } else {
                            "الاعتماد على المتأخرات فقط"
                        },
                        icon = AppIcons.AlertTriangle,
                        iconTint = RasidSemanticColors.warningText(isDark),
                        iconBg = RasidSemanticColors.warningBg(isDark),
                        isDark = isDark,
                        onClick = { showOverdueThresholdDialog = true },
                    )
                }
            }
        }

        item(key = "sec_templates") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FintechSectionTitle(title = "القوالب والمراسلة", isDark = isDark)
                AppCard(isDark = isDark) {
                    FintechPreferenceRow(
                        title = "قوالب الرسائل",
                        summary = "${templates.size} قوالب محفوظة",
                        icon = AppIcons.FileText,
                        isDark = isDark,
                        onClick = onOpenTemplatesSheet,
                    )
                    FintechDivider(isDark = isDark)

                    FintechSwitchRow(
                        title = "فصل رسائل الدائن والمدين",
                        summary = "قالب لـ (عليه) وآخر لـ (له)",
                        icon = AppIcons.Swap,
                        checked = settings.useSeparateTemplatesByDirection,
                        onCheckedChange = viewModel::updateSeparateTemplatesByDirection,
                        isDark = isDark,
                    )
                    FintechDivider(isDark = isDark)

                    val channelOptions = listOf(
                        "تلقائي (واتساب)",
                        if (hasOfficialWa) "واتساب الرسمي ✓" else "واتساب الرسمي",
                        if (hasBusinessWa) "واتساب للأعمال ✓" else "واتساب للأعمال",
                        "رسائل SMS المباشرة",
                    )
                    val channelModes = listOf(
                        WhatsAppAppMode.AUTO,
                        WhatsAppAppMode.OFFICIAL,
                        WhatsAppAppMode.BUSINESS,
                        WhatsAppAppMode.SMS_DIRECT,
                    )
                    FintechSelectorPreferenceRow(
                        title = "برنامج المراسلة الإفتراضي",
                        items = channelOptions,
                        selectedIndex = channelModes.indexOf(settings.whatsAppAppMode).coerceAtLeast(0),
                        icon = if (settings.whatsAppAppMode == WhatsAppAppMode.SMS_DIRECT) AppIcons.Sms else AppIcons.MessageCircle,
                        iconTint = if (settings.whatsAppAppMode == WhatsAppAppMode.SMS_DIRECT) {
                            RasidSemanticColors.primary(isDark)
                        } else {
                            RasidSemanticColors.whatsAppGreen
                        },
                        iconBg = if (settings.whatsAppAppMode == WhatsAppAppMode.SMS_DIRECT) {
                            RasidSemanticColors.primaryBg(isDark)
                        } else {
                            RasidSemanticColors.whatsAppBg(isDark)
                        },
                        isDark = isDark,
                        onSelectedIndexChange = { idx ->
                            val picked = channelModes[idx]
                            if (picked == WhatsAppAppMode.SMS_DIRECT && !PermissionHelper.hasSendSmsPermission(context)) {
                                pendingSelectSmsDirectMode = true
                                pendingEnableSmsFallback = false
                                smsPermissionLauncher.launch(Manifest.permission.SEND_SMS)
                            } else {
                                viewModel.updateWhatsAppMode(picked)
                            }
                        },
                    )
                    FintechDivider(isDark = isDark)

                    if (settings.whatsAppAppMode != WhatsAppAppMode.SMS_DIRECT) {
                        FintechSwitchRow(
                            title = "إرسال SMS تلقائياً عند عدم وجود واتساب",
                            summary = when {
                                settings.smsFallbackWhenNotOnWhatsApp && !hasSendSms -> "مفعّل — يلزم منح إذن إرسال SMS"
                                settings.smsFallbackWhenNotOnWhatsApp -> "يرسل رسالة مباشرة بالخلفية إذا لم يكن الرقم في واتساب"
                                else -> "إرسال رسالة نصية مباشرة كبديل تلقائي"
                            },
                            icon = AppIcons.Sms,
                            iconTint = RasidSemanticColors.primary(isDark),
                            iconBg = RasidSemanticColors.primaryBg(isDark),
                            checked = settings.smsFallbackWhenNotOnWhatsApp,
                            onCheckedChange = { wantEnable ->
                                if (!wantEnable) {
                                    viewModel.updateSmsFallbackWhenNotOnWhatsApp(false)
                                } else if (PermissionHelper.hasSendSmsPermission(context)) {
                                    hasSendSms = true
                                    viewModel.updateSmsFallbackWhenNotOnWhatsApp(true)
                                } else {
                                    pendingEnableSmsFallback = true
                                    pendingSelectSmsDirectMode = false
                                    smsPermissionLauncher.launch(Manifest.permission.SEND_SMS)
                                }
                            },
                            isDark = isDark,
                        )
                        FintechDivider(isDark = isDark)
                    }

                    if (settings.whatsAppAppMode == WhatsAppAppMode.SMS_DIRECT || settings.smsFallbackWhenNotOnWhatsApp) {
                        if (hasPhoneState && activeSims.isNotEmpty()) {
                            val simIds = listOf(-1) + activeSims.map { it.subscriptionId }
                            val simLabels = listOf("الشريحة الافتراضية بالنظام") + activeSims.map { it.displayName }
                            val simIdx = simIds.indexOf(settings.preferredSmsSubscriptionId).takeIf { it >= 0 } ?: 0
                            FintechSelectorPreferenceRow(
                                title = "شريحة الإرسال (SIM)",
                                items = simLabels,
                                selectedIndex = simIdx,
                                icon = AppIcons.SimCard,
                                iconTint = RasidSemanticColors.primary(isDark),
                                iconBg = RasidSemanticColors.primaryBg(isDark),
                                isDark = isDark,
                                onSelectedIndexChange = { idx -> viewModel.updatePreferredSmsSubscriptionId(simIds[idx]) },
                            )
                        } else {
                            FintechPreferenceRow(
                                title = "شريحة الإرسال (SIM)",
                                summary = if (hasPhoneState) "الشريحة الافتراضية بالنظام" else "اضغط لاكتشاف الشرائح (للهواتف بشريحتين)",
                                valuePill = "الافتراضية",
                                icon = AppIcons.SimCard,
                                isDark = isDark,
                                onClick = {
                                    if (!hasPhoneState) {
                                        phoneStateLauncher.launch(Manifest.permission.READ_PHONE_STATE)
                                    }
                                },
                            )
                        }
                        FintechDivider(isDark = isDark)
                    }

                    FintechPreferenceRow(
                        title = "رقم الإرسال الاختباري",
                        summary = settings.testWhatsAppPhone.ifEmpty { "حدد رقماً لتجربة القالب" },
                        icon = AppIcons.FlaskTest,
                        isDark = isDark,
                        onClick = { showTestPhoneDialog = true },
                    )
                    FintechDivider(isDark = isDark)

                    val delayOptions = listOf(3, 5, 7, 10, 15)
                    FintechSelectorPreferenceRow(
                        title = "الفاصل بين الرسائل",
                        items = delayOptions.map { "$it ثوانٍ" },
                        selectedIndex = delayOptions.indexOf(settings.delayBetweenMessagesSec).takeIf { it >= 0 } ?: 1,
                        icon = AppIcons.History,
                        isDark = isDark,
                        onSelectedIndexChange = { idx -> viewModel.updateDelaySeconds(delayOptions[idx]) },
                    )
                    FintechDivider(isDark = isDark)

                    val timeoutOptions = listOf(8, 12, 16, 20)
                    FintechSelectorPreferenceRow(
                        title = "مهلة زر الإرسال",
                        items = timeoutOptions.map { "$it ثانية" },
                        selectedIndex = timeoutOptions.indexOf(settings.sendButtonTimeoutSec).takeIf { it >= 0 } ?: 1,
                        icon = AppIcons.SlidersHorizontal,
                        isDark = isDark,
                        onSelectedIndexChange = { idx -> viewModel.updateTimeoutSeconds(timeoutOptions[idx]) },
                    )
                }
            }
        }

        item(key = "sec_backup") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FintechSectionTitle(title = "النسخ الاحتياطي والأمان", isDark = isDark)
                AppCard(isDark = isDark) {
                    FintechPreferenceRow(
                        title = "اختبار سلامة نسخة احتياطية",
                        summary = "التحقق من التوقيع SHA-256 دون استبدال",
                        icon = AppIcons.ShieldCheck,
                        iconTint = RasidSemanticColors.owedToText(isDark),
                        iconBg = RasidSemanticColors.owedToBg(isDark),
                        isDark = isDark,
                        onClick = { openBackupForVerifyLauncher.launch(arrayOf("*/*")) },
                    )
                    FintechDivider(isDark = isDark)

                    val reminderValues = listOf(0, 1, 3, 7, 30)
                    val reminderLabels = listOf("معطّل", "يومياً", "كل 3 أيام", "أسبوعياً", "شهرياً")
                    FintechSelectorPreferenceRow(
                        title = "التذكير الدوري بالنسخ",
                        items = reminderLabels,
                        selectedIndex = reminderValues.indexOf(settings.backupReminderDays).takeIf { it >= 0 } ?: 3,
                        icon = AppIcons.Bell,
                        iconTint = RasidSemanticColors.warningText(isDark),
                        iconBg = RasidSemanticColors.warningBg(isDark),
                        isDark = isDark,
                        onSelectedIndexChange = { idx -> viewModel.updateBackupReminderDays(reminderValues[idx]) },
                    )
                }
            }
        }

        item(key = "sec_permissions") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FintechSectionTitle(title = "الأذونات", isDark = isDark)
                AppCard(isDark = isDark) {
                    FintechPreferenceRow(
                        title = "خدمة إمكانية الوصول",
                        summary = if (hasAccessibility) "مفعّلة للإرسال التلقائي" else "مطلوبة للضغط التلقائي",
                        isDark = isDark,
                        trailingBadge = {
                            StatusPill(
                                text = if (hasAccessibility) "مفعّل" else "معطّل",
                                textColor = if (hasAccessibility) RasidSemanticColors.owedToText(isDark) else RasidSemanticColors.oweText(isDark),
                                backgroundColor = if (hasAccessibility) RasidSemanticColors.owedToBg(isDark) else RasidSemanticColors.oweBg(isDark),
                            )
                        },
                        onClick = { PermissionHelper.openAccessibilitySettings(context) },
                    )
                    FintechDivider(isDark = isDark)
                    FintechPreferenceRow(
                        title = "الظهور فوق التطبيقات",
                        summary = if (hasOverlay) "مفعّل للنافذة العائمة" else "مطلوب للنافذة العائمة",
                        isDark = isDark,
                        trailingBadge = {
                            StatusPill(
                                text = if (hasOverlay) "مفعّل" else "معطّل",
                                textColor = if (hasOverlay) RasidSemanticColors.owedToText(isDark) else RasidSemanticColors.oweText(isDark),
                                backgroundColor = if (hasOverlay) RasidSemanticColors.owedToBg(isDark) else RasidSemanticColors.oweBg(isDark),
                            )
                        },
                        onClick = { PermissionHelper.openOverlaySettings(context) },
                    )
                    FintechDivider(isDark = isDark)
                    FintechPreferenceRow(
                        title = "إرسال الرسائل النصية (SMS)",
                        summary = if (hasSendSms) "مفعّل للإرسال المباشر بالخلفية" else "مطلوب عند تفعيل بديل SMS",
                        isDark = isDark,
                        trailingBadge = {
                            StatusPill(
                                text = if (hasSendSms) "مفعّل" else "معطّل",
                                textColor = if (hasSendSms) RasidSemanticColors.owedToText(isDark) else RasidSemanticColors.warningText(isDark),
                                backgroundColor = if (hasSendSms) RasidSemanticColors.owedToBg(isDark) else RasidSemanticColors.warningBg(isDark),
                            )
                        },
                        onClick = {
                            if (!hasSendSms) {
                                smsPermissionLauncher.launch(Manifest.permission.SEND_SMS)
                            } else {
                                PermissionHelper.openAppDetailsSettings(context)
                            }
                        },
                    )
                    FintechDivider(isDark = isDark)
                    FintechPreferenceRow(
                        title = "الإعدادات المقيدة",
                        summary = "معلومات التطبيق ← (⋮) ← السماح بالإعدادات المقيدة",
                        isDark = isDark,
                        onClick = { PermissionHelper.openAppDetailsSettings(context) },
                    )
                }
            }
        }

        item(key = "sec_appearance_data") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FintechSectionTitle(title = "المظهر والبيانات", isDark = isDark)
                AppCard(isDark = isDark) {
                    val themeLabels = listOf("حسب النظام", "فاتح", "داكن", "ألوان ديناميكية (Monet)")
                    val themeValues = listOf(AppThemeMode.SYSTEM, AppThemeMode.LIGHT, AppThemeMode.DARK, AppThemeMode.MONET)
                    FintechSelectorPreferenceRow(
                        title = "مظهر التطبيق",
                        items = themeLabels,
                        selectedIndex = themeValues.indexOf(settings.themeMode).coerceAtLeast(0),
                        isDark = isDark,
                        onSelectedIndexChange = { idx -> viewModel.updateThemeMode(themeValues[idx]) },
                    )
                    FintechDivider(isDark = isDark)
                    FintechPreferenceRow(
                        title = "مطابقة الأرقام من جهات الاتصال",
                        summary = if (stats.missingPhoneCount > 0) {
                            "${stats.missingPhoneCount} عميل بدون رقم"
                        } else {
                            "جميع الأرقام مكتملة"
                        },
                        icon = AppIcons.Contacts,
                        isDark = isDark,
                        onClick = onOpenContactMatcher,
                    )
                    FintechDivider(isDark = isDark)
                    FintechPreferenceRow(
                        title = "تصدير جدول CSV مبسط",
                        summary = "مشاركة قائمة الأرصدة فقط",
                        icon = AppIcons.Download,
                        isDark = isDark,
                        onClick = { viewModel.exportAllCustomersCsv() },
                    )
                    FintechDivider(isDark = isDark)
                    FintechPreferenceRow(
                        title = "مسح كافة البيانات",
                        summary = "حذف جميع السجلات نهائياً",
                        icon = AppIcons.Trash,
                        iconTint = RasidSemanticColors.oweText(isDark),
                        iconBg = RasidSemanticColors.oweBg(isDark),
                        isDark = isDark,
                        onClick = { showClearDataDialog = true },
                    )
                }
            }
        }

        item(key = "sec_about") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FintechSectionTitle(title = "حول التطبيق", isDark = isDark)
                AppCard(isDark = isDark) {
                    FintechPreferenceRow(
                        title = "حول تطبيق حوّل",
                        summary = updateState.info?.let { "الإصدار ${BuildConfig.VERSION_NAME} • يتوفر تحديث v${it.versionName}" }
                            ?: "الإصدار ${BuildConfig.VERSION_NAME}",
                        icon = AppIcons.Info,
                        iconTint = RasidSemanticColors.primary(isDark),
                        iconBg = RasidSemanticColors.primaryBg(isDark),
                        isDark = isDark,
                        onClick = { showAboutSheet = true },
                    )
                    FintechDivider(isDark = isDark)
                    val updateSummary = when (updateState.phase) {
                        AppUpdatePhase.CHECKING -> "جاري البحث عن تحديثات..."
                        AppUpdatePhase.DOWNLOADING -> "جاري التنزيل (${updateState.downloadPercent}%)..."
                        AppUpdatePhase.READY_TO_INSTALL -> "الإصدار v${updateState.info?.versionName.orEmpty()} جاهز للتثبيت"
                        AppUpdatePhase.AVAILABLE -> "يتوفر الإصدار الجديد v${updateState.info?.versionName.orEmpty()}"
                        AppUpdatePhase.UP_TO_DATE -> "تستخدم أحدث إصدار (${BuildConfig.VERSION_NAME})"
                        AppUpdatePhase.ERROR -> updateState.errorMessage ?: "تعذر الفحص — اضغط للمحاولة"
                        AppUpdatePhase.IDLE -> "الإصدار الحالي ${BuildConfig.VERSION_NAME} • اضغط للفحص"
                    }
                    FintechPreferenceRow(
                        title = "التحقق من التحديثات",
                        summary = updateSummary,
                        icon = AppIcons.Download,
                        iconTint = if (updateState.info != null) RasidSemanticColors.owedToText(isDark) else RasidSemanticColors.primary(isDark),
                        iconBg = if (updateState.info != null) RasidSemanticColors.owedToBg(isDark) else RasidSemanticColors.primaryBg(isDark),
                        trailingBadge = {
                            if (updateState.info != null) {
                                StatusPill(
                                    text = if (updateState.phase == AppUpdatePhase.READY_TO_INSTALL) "تثبيت" else "تحديث",
                                    textColor = RasidSemanticColors.owedToText(isDark),
                                    backgroundColor = RasidSemanticColors.owedToBg(isDark),
                                )
                            } else if (updateState.phase == AppUpdatePhase.UP_TO_DATE) {
                                StatusPill(
                                    text = "محدّث ✓",
                                    textColor = RasidSemanticColors.primary(isDark),
                                    backgroundColor = RasidSemanticColors.primaryBg(isDark),
                                )
                            }
                        },
                        isDark = isDark,
                        onClick = {
                            if (updateState.info != null) {
                                viewModel.openAvailableUpdateDialog()
                            } else {
                                viewModel.checkForAppUpdates(manual = true)
                            }
                        },
                    )
                    FintechDivider(isDark = isDark)
                    FintechPreferenceRow(
                        title = "سياسة الخصوصية",
                        summary = "حماية البيانات المحلية والأذونات",
                        icon = AppIcons.ShieldCheck,
                        iconTint = RasidSemanticColors.owedToText(isDark),
                        iconBg = RasidSemanticColors.owedToBg(isDark),
                        isDark = isDark,
                        onClick = { showPrivacySheet = true },
                    )
                    FintechDivider(isDark = isDark)
                    FintechPreferenceRow(
                        title = "المطور",
                        summary = "المهندس عبدربه الهملي • تواصل واتساب",
                        icon = AppIcons.Contacts,
                        iconTint = RasidSemanticColors.whatsAppGreen,
                        iconBg = RasidSemanticColors.whatsAppBg(isDark),
                        isDark = isDark,
                        onClick = { showDeveloperSheet = true },
                    )
                }
            }
        }
    }

    SingleTextSettingDialog(
        show = showCompanyDialog,
        title = "اسم النشاط",
        label = "اسم النشاط التجاري",
        initialValue = settings.companyName,
        keyboardType = KeyboardType.Text,
        isDark = isDark,
        onDismiss = { showCompanyDialog = false },
        onSave = {
            viewModel.updateCompanyName(it)
            showCompanyDialog = false
            true
        },
    )

    SingleTextSettingDialog(
        show = showCountryCodeDialog,
        title = "رمز الدولة",
        label = "مثال: 967",
        initialValue = settings.defaultCountryCode,
        keyboardType = KeyboardType.Number,
        isDark = isDark,
        validator = { raw ->
            val digits = raw.filter { it.isDigit() }
            if (digits.length !in 1..4) "أدخل رمز دولة صحيحاً (1 إلى 4 أرقام)" else null
        },
        onDismiss = { showCountryCodeDialog = false },
        onSave = {
            viewModel.updateDefaultCountryCode(it)
            showCountryCodeDialog = false
            true
        },
    )

    SingleTextSettingDialog(
        show = showOverdueThresholdDialog,
        title = "حد تنبيه الديون المرتفعة",
        label = "المبلغ (0 للمتأخرات فقط)",
        initialValue = if (settings.overdueAlertThreshold > 0.004) {
            settings.overdueAlertThreshold.toBigDecimal().stripTrailingZeros().toPlainString()
        } else "0",
        keyboardType = KeyboardType.Decimal,
        isDark = isDark,
        validator = { raw ->
            val num = NormalizationUtils.parseLocalizedNumber(raw)
            when {
                raw.isBlank() || num == null -> "أدخل رقماً صحيحاً"
                num < 0.0 -> "المبلغ لا يكون سالباً"
                else -> null
            }
        },
        onDismiss = { showOverdueThresholdDialog = false },
        onSave = {
            val saved = viewModel.updateOverdueAlertThreshold(it)
            if (saved) showOverdueThresholdDialog = false
            saved
        },
    )

    // Test WhatsApp Phone Dialog
    var testPhoneInput by remember(settings.testWhatsAppPhone, showTestPhoneDialog) { mutableStateOf(settings.testWhatsAppPhone) }
    var testSampleDirIdx by remember(showTestPhoneDialog) { mutableIntStateOf(0) }
    FintechDialog(
        show = showTestPhoneDialog,
        title = "رقم الإرسال الاختباري",
        summary = "احفظ رقماً لتجربة القوالب.",
        isDark = isDark,
        onDismissRequest = { showTestPhoneDialog = false },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            AppFormField(
                value = testPhoneInput,
                onValueChange = { testPhoneInput = it },
                label = "رقم الهاتف",
                placeholder = "مثال: 77xxxxxxx",
                isDark = isDark,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            )
            FintechSegmentedBar(
                tabs = listOf("نموذج (عليه)", "نموذج (له)"),
                selectedIndex = testSampleDirIdx,
                onSelect = { testSampleDirIdx = it },
                isDark = isDark,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SecondaryActionButton(
                    text = "حفظ",
                    isDark = isDark,
                    onClick = {
                        viewModel.updateTestWhatsAppPhone(testPhoneInput)
                        showTestPhoneDialog = false
                    },
                    modifier = Modifier.weight(1f),
                )
                SecondaryActionButton(
                    text = "حفظ وإرسال",
                    isDark = isDark,
                    containerColor = RasidSemanticColors.primary(isDark),
                    textColor = Color.White,
                    enabled = testPhoneInput.isNotBlank(),
                    onClick = {
                        viewModel.updateTestWhatsAppPhone(testPhoneInput)
                        viewModel.sendTestWhatsAppMessage(
                            rawPhoneOverride = testPhoneInput,
                            direction = if (testSampleDirIdx == 0) BalanceDirection.DEBIT_ON_CUSTOMER else BalanceDirection.CREDIT_TO_CUSTOMER,
                        )
                        showTestPhoneDialog = false
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    // Export Backup Password / Location Dialog
    var encryptBackup by remember(showBackupExportDialog) { mutableStateOf(false) }
    var backupPassword by remember(showBackupExportDialog) { mutableStateOf("") }
    FintechDialog(
        show = showBackupExportDialog,
        title = "تصدير نسخة احتياطية",
        summary = "تصدير كافة العملاء والحركات والقوالب وسجل الإرسال.",
        isDark = isDark,
        onDismissRequest = { showBackupExportDialog = false },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            AppCard(isDark = isDark, cornerRadius = DesignTokens.SubCardRadius) {
                FintechSwitchRow(
                    title = "تشفير بكلمة مرور (AES-256)",
                    checked = encryptBackup,
                    onCheckedChange = { encryptBackup = it },
                    isDark = isDark,
                )
            }
            if (encryptBackup) {
                AppFormField(
                    value = backupPassword,
                    onValueChange = { backupPassword = it },
                    label = "كلمة المرور",
                    placeholder = "4 أحرف على الأقل",
                    isDark = isDark,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SecondaryActionButton(
                    text = "إلغاء",
                    isDark = isDark,
                    onClick = { showBackupExportDialog = false },
                    modifier = Modifier.weight(1f),
                )
                SecondaryActionButton(
                    text = "حفظ النسخة",
                    isDark = isDark,
                    containerColor = RasidSemanticColors.primary(isDark),
                    textColor = Color.White,
                    enabled = !encryptBackup || backupPassword.length >= 4,
                    onClick = {
                        pendingBackupPassword = if (encryptBackup) backupPassword else null
                        showBackupExportDialog = false
                        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
                        createBackupLauncher.launch("rasid-backup-$stamp.rbackup")
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    BackupInspectDialog(
        state = backupState,
        isDark = isDark,
        onSubmitPassword = viewModel::submitBackupPassword,
        onConfirmRestore = viewModel::confirmRestoreVerifiedBackup,
        onDismiss = viewModel::dismissBackupInspectSheet,
    )

    var clearConfirmText by remember(showClearDataDialog) { mutableStateOf("") }
    FintechDialog(
        show = showClearDataDialog,
        title = "مسح قاعدة البيانات",
        summary = "اكتب كلمة «حذف» لتأكيد مسح جميع العملاء والحركات وسجلات الإرسال نهائياً.",
        isDark = isDark,
        onDismissRequest = { showClearDataDialog = false },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            AppFormField(
                value = clearConfirmText,
                onValueChange = { clearConfirmText = it },
                label = "تأكيد الحذف",
                placeholder = "حذف",
                isDark = isDark,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SecondaryActionButton(
                    text = "إلغاء",
                    isDark = isDark,
                    onClick = { showClearDataDialog = false },
                    modifier = Modifier.weight(1f),
                )
                SecondaryActionButton(
                    text = "مسح الكل",
                    isDark = isDark,
                    containerColor = RasidSemanticColors.oweBg(isDark),
                    textColor = RasidSemanticColors.oweText(isDark),
                    enabled = clearConfirmText.trim() == "حذف",
                    onClick = {
                        viewModel.clearAllCustomers()
                        showClearDataDialog = false
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    // TemplatesManagerSheet is hosted at root level in MainActivity so both Home/Messaging and Settings open it cleanly.

    // About App Bottom Sheet
    FintechBottomSheet(
        show = showAboutSheet,
        title = "عن تطبيق حوّل",
        subtitle = "الإصدار ${BuildConfig.VERSION_NAME}",
        isDark = isDark,
        onDismissRequest = { showAboutSheet = false },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            HeroObsidianCard(isDark = isDark) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "حوّل — أرصدة العملاء",
                        style = RasidTypography.cardTitle,
                        fontSize = 18.sp,
                        color = Color.White,
                    )
                    Text(
                        text = "الإصدار ${BuildConfig.VERSION_NAME}",
                        style = RasidTypography.badge,
                        color = RasidPalette.CreditDark,
                    )
                }
            }
            AppCard(isDark = isDark) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("فكرة التطبيق", style = RasidTypography.sectionHeader)
                    Text(
                        text = "إدارة أرصدة العملاء واستيراد كشوفات Excel وCSV وPDF دون إنترنت، مع إشعارات الرصيد عبر واتساب وSMS.",
                        style = RasidTypography.body,
                        color = RasidSemanticColors.textSecondary(isDark),
                    )
                    FintechDivider(isDark = isDark)
                    val sheetUpdateText = when (updateState.phase) {
                        AppUpdatePhase.CHECKING -> "جاري البحث عن التحديثات..."
                        AppUpdatePhase.AVAILABLE -> "عرض التحديث الجديد (v${updateState.info?.versionName.orEmpty()})"
                        AppUpdatePhase.DOWNLOADING -> "جاري تنزيل التحديث (${updateState.downloadPercent}%)"
                        AppUpdatePhase.READY_TO_INSTALL -> "تثبيت التحديث v${updateState.info?.versionName.orEmpty()}"
                        else -> "التحقق من وجود تحديث"
                    }
                    PrimaryActionButton(
                        text = sheetUpdateText,
                        enabled = updateState.phase != AppUpdatePhase.CHECKING,
                        onClick = {
                            showAboutSheet = false
                            if (updateState.info != null) {
                                viewModel.openAvailableUpdateDialog()
                            } else {
                                viewModel.checkForAppUpdates(manual = true)
                            }
                        },
                    )
                }
            }
        }
    }

    // Privacy Policy Bottom Sheet
    FintechBottomSheet(
        show = showPrivacySheet,
        title = "سياسة الخصوصية",
        isDark = isDark,
        onDismissRequest = { showPrivacySheet = false },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AppCard(isDark = isDark) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("تخزين محلي 100%", style = RasidTypography.sectionHeader)
                    Text(
                        text = "جميع بيانات العملاء والحسابات محفوظة محلياً على جهازك فقط ولا تُرسل لأي خادم خارجي. يُستخدم اتصال الإنترنت فقط عند الفحص عن تحديثات التطبيق وتنزيلها من مستودع المشروع الرسمي على GitHub.",
                        style = RasidTypography.body,
                        color = RasidSemanticColors.textSecondary(isDark),
                    )
                    FintechDivider(isDark = isDark)
                    Text("استخدام الأذونات", style = RasidTypography.sectionHeader)
                    Text(
                        text = "• جهات الاتصال: لمطابقة أرقام العملاء المفقودة.\n• SMS والشريحة: للإرسال المباشر عند تفعيله فقط.\n• إمكانية الوصول والظهور العائم: للإرسال الآلي عبر واتساب.\n• الإنترنت وتثبيت الحزم: لفحص التحديثات وتثبيتها من داخل التطبيق.",
                        style = RasidTypography.body,
                        color = RasidSemanticColors.textSecondary(isDark),
                    )
                }
            }
        }
    }

    // Developer Sheet
    FintechBottomSheet(
        show = showDeveloperSheet,
        title = "معلومات المطور",
        isDark = isDark,
        onDismissRequest = { showDeveloperSheet = false },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            HeroObsidianCard(isDark = isDark) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "المطور: المهندس عبدربه الهملي",
                        style = RasidTypography.cardTitle,
                        fontSize = 17.sp,
                        color = Color.White,
                    )
                    Text(
                        text = "الهدف: تطوير حلول وبرمجيات عملية موثوقة تساعد التجار وأصحاب الأنشطة على ضبط حساباتهم ومتابعة أرصدتهم بوضوح وسرعة.",
                        style = RasidTypography.caption,
                        color = Color.White.copy(alpha = 0.80f),
                    )
                }
            }
            AppCard(
                isDark = isDark,
                onClick = {
                    val waUri = Uri.parse("https://wa.me/967773451882")
                    val intent = Intent(Intent.ACTION_VIEW, waUri).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    runCatching { context.startActivity(intent) }.onFailure {
                        viewModel.showToastMessage("تعذر فتح رابط واتساب", isError = true)
                    }
                },
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(RasidSemanticColors.whatsAppBg(isDark)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = AppIcons.MessageCircle,
                                contentDescription = null,
                                tint = RasidSemanticColors.whatsAppGreen,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("تواصل مباشر عبر واتساب", style = RasidTypography.cardTitle, fontSize = 14.sp)
                            LtrPhoneText(phone = "+967773451882", color = RasidSemanticColors.whatsAppGreen, fontSizeSp = 13f)
                        }
                    }
                    StatusPill(
                        text = "مراسلة",
                        textColor = Color.White,
                        backgroundColor = RasidSemanticColors.whatsAppGreen,
                    )
                }
            }
        }
    }
}

@Composable
private fun SingleTextSettingDialog(
    show: Boolean,
    title: String,
    label: String,
    initialValue: String,
    keyboardType: KeyboardType,
    isDark: Boolean,
    validator: (String) -> String? = { null },
    onDismiss: () -> Unit,
    onSave: (String) -> Boolean,
) {
    var value by remember(initialValue, show) { mutableStateOf(initialValue) }
    var errorText by remember(initialValue, show) { mutableStateOf<String?>(null) }
    FintechDialog(
        show = show,
        title = title,
        isDark = isDark,
        onDismissRequest = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            AppFormField(
                value = value,
                onValueChange = {
                    value = it
                    errorText = null
                },
                label = label,
                placeholder = label,
                isDark = isDark,
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                errorText = errorText,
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
                    text = "حفظ",
                    isDark = isDark,
                    containerColor = RasidSemanticColors.primary(isDark),
                    textColor = Color.White,
                    onClick = {
                        val validationError = validator(value)
                        if (validationError != null) {
                            errorText = validationError
                        } else if (!onSave(value)) {
                            errorText = "قيمة غير صالحة"
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
fun TemplatesManagerSheet(
    show: Boolean,
    templates: List<MessageTemplateEntity>,
    selectedTemplateId: Long,
    companyName: String,
    defaultCurrency: String,
    sampleCustomers: List<CustomerEntity>,
    isDark: Boolean,
    onDismiss: () -> Unit,
    onSelectDefault: (Long) -> Unit,
    onSaveTemplate: (editingId: Long?, title: String, body: String, makeDefault: Boolean, targetDirection: String) -> Unit,
    onDeleteTemplate: (Long) -> Unit,
) {
    var editingTemplate by remember { mutableStateOf<MessageTemplateEntity?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var deleteCandidate by remember { mutableStateOf<MessageTemplateEntity?>(null) }
    var lastDeleteCandidate by remember { mutableStateOf<MessageTemplateEntity?>(null) }
    if (deleteCandidate != null) lastDeleteCandidate = deleteCandidate

    FintechBottomSheet(
        show = show,
        title = "قوالب الرسائل",
        isDark = isDark,
        endAction = {
            FintechInlineTextButton(
                text = "+ جديد",
                color = RasidSemanticColors.primary(isDark),
                onClick = {
                    editingTemplate = null
                    showEditor = true
                },
            )
        },
        onDismissRequest = onDismiss,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(templates, key = { it.id }) { tpl ->
                val isSelected = tpl.id == selectedTemplateId || (selectedTemplateId <= 0 && tpl.isDefault)
                val borderColor = if (isSelected) RasidSemanticColors.primary(isDark) else RasidSemanticColors.border(isDark)

                AppCard(
                    isDark = isDark,
                    borderColor = borderColor,
                    onClick = { onSelectDefault(tpl.id) },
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
                            Text(
                                text = tpl.title,
                                style = RasidTypography.cardTitle,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            val dirTag = when (tpl.targetDirection) {
                                "DEBIT" -> "عليه"
                                "CREDIT" -> "له"
                                else -> "عام"
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                StatusPill(
                                    text = dirTag,
                                    textColor = RasidSemanticColors.textSecondary(isDark),
                                    backgroundColor = RasidSemanticColors.subSurface(isDark),
                                )
                                StatusPill(
                                    text = if (isSelected) "المعتمد ✓" else "تفعيل",
                                    textColor = if (isSelected) RasidSemanticColors.owedToText(isDark) else RasidSemanticColors.primary(isDark),
                                    backgroundColor = if (isSelected) RasidSemanticColors.owedToBg(isDark) else RasidSemanticColors.primaryBg(isDark),
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(DesignTokens.SubCardRadius))
                                .background(RasidSemanticColors.subSurface(isDark))
                                .padding(11.dp),
                        ) {
                            Text(
                                text = tpl.body,
                                style = RasidTypography.caption,
                                color = RasidSemanticColors.textSecondary(isDark),
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SecondaryActionButton(
                                text = "تعديل",
                                isDark = isDark,
                                containerColor = RasidSemanticColors.primaryBg(isDark),
                                textColor = RasidSemanticColors.primary(isDark),
                                onClick = {
                                    editingTemplate = tpl
                                    showEditor = true
                                },
                                modifier = Modifier.weight(1f),
                            )
                            if (templates.size > 1) {
                                SecondaryActionButton(
                                    text = "حذف",
                                    isDark = isDark,
                                    containerColor = RasidSemanticColors.oweBg(isDark),
                                    textColor = RasidSemanticColors.oweText(isDark),
                                    onClick = { deleteCandidate = tpl },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    TemplateEditorDialog(
        show = showEditor,
        editing = editingTemplate,
        companyName = companyName,
        defaultCurrency = defaultCurrency,
        sampleCustomers = sampleCustomers,
        isDark = isDark,
        onDismiss = { showEditor = false },
        onSave = { title, body, makeDefault, dir ->
            onSaveTemplate(editingTemplate?.id, title, body, makeDefault, dir)
            showEditor = false
        },
    )

    FintechDialog(
        show = deleteCandidate != null,
        title = "حذف القالب",
        summary = lastDeleteCandidate?.let { "هل تريد حذف قالب \"${it.title}\"؟" },
        isDark = isDark,
        onDismissRequest = { deleteCandidate = null },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SecondaryActionButton(
                text = "إلغاء",
                isDark = isDark,
                onClick = { deleteCandidate = null },
                modifier = Modifier.weight(1f),
            )
            SecondaryActionButton(
                text = "حذف",
                isDark = isDark,
                containerColor = RasidSemanticColors.oweBg(isDark),
                textColor = RasidSemanticColors.oweText(isDark),
                onClick = {
                    deleteCandidate?.let { onDeleteTemplate(it.id) }
                    deleteCandidate = null
                },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun TemplateEditorDialog(
    show: Boolean,
    editing: MessageTemplateEntity?,
    companyName: String,
    defaultCurrency: String,
    sampleCustomers: List<CustomerEntity>,
    isDark: Boolean,
    onDismiss: () -> Unit,
    onSave: (title: String, body: String, makeDefault: Boolean, targetDirection: String) -> Unit,
) {
    var title by remember(editing?.id, show) { mutableStateOf(editing?.title.orEmpty()) }
    var bodyValue by remember(editing?.id, show) {
        val initialBody = editing?.body ?: "مرحباً [اسم العميل]، معكم [اسم النشاط].\n[عليكم أو لكم] مبلغ [المبلغ] [العملة]."
        mutableStateOf(TextFieldValue(initialBody, TextRange(initialBody.length)))
    }
    var makeDefault by remember(editing?.id, show) { mutableStateOf(editing?.isDefault ?: false) }
    val dirOptions = listOf("BOTH", "DEBIT", "CREDIT")
    var targetDirIdx by remember(editing?.id, show) {
        mutableIntStateOf(dirOptions.indexOf(editing?.targetDirection ?: "BOTH").coerceAtLeast(0))
    }

    val sampleCustomer = remember(defaultCurrency, targetDirIdx, sampleCustomers) {
        val isCred = targetDirIdx == 2
        val targetDir = if (isCred) BalanceDirection.CREDIT_TO_CUSTOMER else BalanceDirection.DEBIT_ON_CUSTOMER
        sampleCustomers.firstOrNull { !it.isArchived && NormalizationUtils.directionOf(it.balance) == targetDir }
            ?: sampleCustomers.firstOrNull { !it.isArchived }
            ?: CustomerEntity(
                name = "اسم العميل",
                normalizedName = "اسم العميل",
                phone = "رقم الهاتف",
                normalizedPhone = "",
                arrearsAmount = 0.0,
                currentDebtAmount = 0.0,
                balance = if (isCred) -1000.0 else 1000.0,
                debitBalance = if (isCred) 0.0 else 1000.0,
                creditBalance = if (isCred) 1000.0 else 0.0,
                currency = defaultCurrency,
            )
    }

    FintechDialog(
        show = show,
        title = if (editing == null) "قالب جديد" else "تعديل القالب",
        isDark = isDark,
        onDismissRequest = onDismiss,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AppFormField(
                value = title,
                onValueChange = { title = it },
                label = "عنوان القالب",
                placeholder = "مثال: تذكير ودي",
                isDark = isDark,
            )

            FintechSegmentedBar(
                tabs = listOf("الكل", "لـ (عليه)", "لـ (له)"),
                selectedIndex = targetDirIdx,
                onSelect = { targetDirIdx = it },
                isDark = isDark,
            )

            AppFormField(
                value = bodyValue,
                onValueChange = { bodyValue = it },
                label = "نص الرسالة",
                placeholder = "...",
                isDark = isDark,
                singleLine = false,
                minLines = 3,
                maxLines = 6,
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(TemplateEngine.availablePlaceholders) { token ->
                    FilterChipPill(
                        label = token,
                        selected = false,
                        isDark = isDark,
                        onClick = {
                            val src = bodyValue.text
                            val start = bodyValue.selection.start.coerceIn(0, src.length)
                            val end = bodyValue.selection.end.coerceIn(0, src.length)
                            val minIdx = minOf(start, end)
                            val maxIdx = maxOf(start, end)
                            val prefixNeedSpace = minIdx > 0 && !src[minIdx - 1].isWhitespace()
                            val insertStr = if (prefixNeedSpace) " $token" else token
                            val nextText = buildString(src.length + insertStr.length) {
                                append(src, 0, minIdx)
                                append(insertStr)
                                append(src, maxIdx, src.length)
                            }
                            val nextCursor = (minIdx + insertStr.length).coerceIn(0, nextText.length)
                            bodyValue = TextFieldValue(nextText, TextRange(nextCursor))
                        },
                    )
                }
            }

            AppCard(isDark = isDark, containerColor = RasidSemanticColors.subSurface(isDark), cornerRadius = 14.dp) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("معاينة:", style = RasidTypography.badge, color = RasidSemanticColors.textSecondary(isDark))
                    Text(TemplateEngine.render(bodyValue.text, sampleCustomer, companyName), style = RasidTypography.caption)
                }
            }

            AppCard(isDark = isDark, cornerRadius = 14.dp) {
                FintechSwitchRow(
                    title = "تعيين كقالب افتراضي عام",
                    checked = makeDefault,
                    onCheckedChange = { makeDefault = it },
                    isDark = isDark,
                )
            }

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
                    text = "حفظ",
                    isDark = isDark,
                    containerColor = RasidSemanticColors.primary(isDark),
                    textColor = Color.White,
                    enabled = bodyValue.text.isNotBlank(),
                    onClick = { onSave(title, bodyValue.text, makeDefault, dirOptions[targetDirIdx]) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
