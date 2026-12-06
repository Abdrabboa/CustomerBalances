package com.rasid.balances.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.rasid.balances.data.local.CustomerEntity
import com.rasid.balances.data.local.MessageTemplateEntity
import com.rasid.balances.data.prefs.AppThemeMode
import com.rasid.balances.data.prefs.WhatsAppAppMode
import com.rasid.balances.ui.components.AppCard
import com.rasid.balances.ui.components.AppFormField
import com.rasid.balances.ui.components.AppIcons
import com.rasid.balances.ui.components.BackupInspectDialog
import com.rasid.balances.ui.components.FilterChipPill
import com.rasid.balances.ui.components.PrimaryActionButton
import com.rasid.balances.ui.components.StatusPill
import com.rasid.balances.ui.theme.DesignTokens
import com.rasid.balances.ui.theme.RasidSemanticColors
import com.rasid.balances.ui.theme.RasidTypography
import com.rasid.balances.ui.viewmodel.MainViewModel
import com.rasid.balances.util.BalanceDirection
import com.rasid.balances.util.NormalizationUtils
import com.rasid.balances.util.PermissionHelper
import com.rasid.balances.util.TemplateEngine
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.TabRow
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import com.rasid.balances.ui.components.ArrowPreference
import com.rasid.balances.ui.components.HeroCard
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(
    viewModel: MainViewModel,
    isDark: Boolean,
    showTemplatesSheet: Boolean,
    onOpenTemplatesSheet: () -> Unit,
    onDismissTemplatesSheet: () -> Unit,
    onOpenContactMatcher: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val settings by viewModel.settings.collectAsState()
    val templates by viewModel.templates.collectAsState()
    val stats by viewModel.customerStats.collectAsState()
    val backupState by viewModel.backupState.collectAsState()

    var hasAccessibility by remember { mutableStateOf(PermissionHelper.isAccessibilityServiceEnabled(context)) }
    var hasOverlay by remember { mutableStateOf(PermissionHelper.canDrawOverlays(context)) }
    var hasOfficialWa by remember { mutableStateOf(PermissionHelper.isPackageInstalled(context, "com.whatsapp")) }
    var hasBusinessWa by remember { mutableStateOf(PermissionHelper.isPackageInstalled(context, "com.whatsapp.w4b")) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasAccessibility = PermissionHelper.isAccessibilityServiceEnabled(context)
                hasOverlay = PermissionHelper.canDrawOverlays(context)
                hasOfficialWa = PermissionHelper.isPackageInstalled(context, "com.whatsapp")
                hasBusinessWa = PermissionHelper.isPackageInstalled(context, "com.whatsapp.w4b")
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var showCompanyDialog by remember { mutableStateOf(false) }
    var showCurrencyDialog by remember { mutableStateOf(false) }
    var showCountryCodeDialog by remember { mutableStateOf(false) }
    var showOverdueThresholdDialog by remember { mutableStateOf(false) }
    var showTestPhoneDialog by remember { mutableStateOf(false) }
    var showBackupExportDialog by remember { mutableStateOf(false) }
    var pendingBackupPassword by remember { mutableStateOf<String?>(null) }
    var showClearDataDialog by remember { mutableStateOf(false) }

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

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = DesignTokens.ScreenMargin,
            end = DesignTokens.ScreenMargin,
            top = 8.dp,
            bottom = 124.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.CardGap),
    ) {
        item(key = "hero") {
            HeroCard(
                label = "الإعدادات",
                value = settings.companyName.ifEmpty { "نشاطك" },
                sub = "${settings.defaultCurrency} • ${templates.size} قوالب",
                pill = if (settings.defaultCountryCode.isEmpty()) null else "+${settings.defaultCountryCode}",
            )
        }

        item(key = "sec_business") {
            SmallTitle(text = "بيانات النشاط والتنبيهات", insideMargin = PaddingValues(horizontal = 6.dp, vertical = 6.dp))
            AppCard(isDark = isDark) {
                ArrowPreference(
                    isDark = isDark,
                    title = "اسم الشركة",
                    summary = settings.companyName.ifEmpty { "غير محدد (اضغط للإدخال)" },
                    onClick = { showCompanyDialog = true },
                )
                HorizontalDivider()
                ArrowPreference(
                    isDark = isDark,
                    title = "العملة الافتراضية",
                    summary = settings.defaultCurrency,
                    onClick = { showCurrencyDialog = true },
                )
                HorizontalDivider()
                ArrowPreference(
                    isDark = isDark,
                    title = "رمز الدولة الافتراضي",
                    summary = if (settings.defaultCountryCode.isEmpty()) "بدون" else "+${settings.defaultCountryCode}",
                    onClick = { showCountryCodeDialog = true },
                )
                HorizontalDivider()
                ArrowPreference(
                    isDark = isDark,
                    title = "حد تنبيه الديون المرتفعة",
                    summary = if (settings.overdueAlertThreshold > 0.004) {
                        "${NormalizationUtils.formatAbsAmount(settings.overdueAlertThreshold)} ${settings.defaultCurrency}"
                    } else {
                        "الاعتماد على عمود المتأخرات فقط"
                    },
                    onClick = { showOverdueThresholdDialog = true },
                )
            }
        }

        item(key = "sec_templates") {
            SmallTitle(text = "القوالب وواتساب الافتراضي", insideMargin = PaddingValues(horizontal = 6.dp, vertical = 6.dp))
            AppCard(isDark = isDark) {
                ArrowPreference(
                    isDark = isDark,
                    title = "إدارة قوالب الرسائل",
                    summary = "${templates.size} قوالب محفوظة (عليه / له / مشترك)",
                    onClick = onOpenTemplatesSheet,
                )
                HorizontalDivider()

                SwitchPreference(
                    checked = settings.useSeparateTemplatesByDirection,
                    onCheckedChange = viewModel::updateSeparateTemplatesByDirection,
                    title = "فصل رسائل عليهم ولهم",
                )
                HorizontalDivider()

                val installedSummary = buildList {
                    if (hasOfficialWa) add("واتساب الرسمي")
                    if (hasBusinessWa) add("واتساب للأعمال")
                }.ifEmpty { listOf("لم يُكتشف واتساب") }.joinToString(" + ")

                val waOptions = listOf(
                    "تلقائي ($installedSummary)",
                    if (hasOfficialWa) "واتساب الرسمي ✓" else "واتساب الرسمي (غير مثبت)",
                    if (hasBusinessWa) "واتساب للأعمال ✓" else "واتساب للأعمال (غير مثبت)",
                )
                val waModes = listOf(WhatsAppAppMode.AUTO, WhatsAppAppMode.OFFICIAL, WhatsAppAppMode.BUSINESS)
                OverlayDropdownPreference(
                    items = waOptions,
                    selectedIndex = waModes.indexOf(settings.whatsAppAppMode).coerceAtLeast(0),
                    title = "تطبيق واتساب الافتراضي",
                    onSelectedIndexChange = { idx -> viewModel.updateWhatsAppMode(waModes[idx]) },
                )
                HorizontalDivider()

                ArrowPreference(
                    isDark = isDark,
                    title = "إرسال اختباري إلى رقم مخصص",
                    summary = settings.testWhatsAppPhone.ifEmpty { "حدد رقماً لتجربة القالب قبل المراسلة" },
                    onClick = { showTestPhoneDialog = true },
                )
                HorizontalDivider()

                val delayOptions = listOf(3, 5, 7, 10, 15)
                OverlayDropdownPreference(
                    items = delayOptions.map { "$it ثوانٍ" },
                    selectedIndex = delayOptions.indexOf(settings.delayBetweenMessagesSec).takeIf { it >= 0 } ?: 1,
                    title = "الفاصل بين كل عميل",
                    onSelectedIndexChange = { idx -> viewModel.updateDelaySeconds(delayOptions[idx]) },
                )
                HorizontalDivider()

                val timeoutOptions = listOf(8, 12, 16, 20)
                OverlayDropdownPreference(
                    items = timeoutOptions.map { "$it ثانية" },
                    selectedIndex = timeoutOptions.indexOf(settings.sendButtonTimeoutSec).takeIf { it >= 0 } ?: 1,
                    title = "مهلة انتظار زر الإرسال",
                    onSelectedIndexChange = { idx -> viewModel.updateTimeoutSeconds(timeoutOptions[idx]) },
                )
            }
        }

        item(key = "sec_backup") {
            SmallTitle(text = "النسخ الاحتياطي والاستعادة", insideMargin = PaddingValues(horizontal = 6.dp, vertical = 6.dp))
            AppCard(isDark = isDark) {
                val backupMeta = if (settings.lastBackupAt > 0L) {
                    val kb = maxOf(1L, settings.lastBackupSizeBytes / 1024L)
                    "آخر نسخة: ${dateFmt.format(Date(settings.lastBackupAt))} ($kb ك.ب)"
                } else {
                    "لم يتم إنشاء نسخة احتياطية كاملة بعد"
                }

                ArrowPreference(
                    isDark = isDark,
                    title = "تصدير نسخة احتياطية كاملة",
                    summary = "$backupMeta • تشمل العملاء والحركات والسجلات مع خيار التشفير",
                    onClick = { showBackupExportDialog = true },
                )
                HorizontalDivider()

                ArrowPreference(
                    isDark = isDark,
                    title = "استعادة نسخة احتياطية سابقة",
                    onClick = { openBackupForRestoreLauncher.launch(arrayOf("*/*")) },
                )
                HorizontalDivider()

                ArrowPreference(
                    isDark = isDark,
                    title = "اختبار سلامة نسخة احتياطية",
                    onClick = { openBackupForVerifyLauncher.launch(arrayOf("*/*")) },
                )
                HorizontalDivider()

                val reminderValues = listOf(0, 1, 3, 7, 30)
                val reminderLabels = listOf("معطّل", "يومياً", "كل 3 أيام", "أسبوعياً", "شهرياً")
                OverlayDropdownPreference(
                    items = reminderLabels,
                    selectedIndex = reminderValues.indexOf(settings.backupReminderDays).coerceAtLeast(3),
                    title = "تذكير دوري بالنسخ الاحتياطي",
                    onSelectedIndexChange = { idx -> viewModel.updateBackupReminderDays(reminderValues[idx]) },
                )
            }
        }

        item(key = "sec_permissions") {
            SmallTitle(text = "الأذونات", insideMargin = PaddingValues(horizontal = 6.dp, vertical = 6.dp))
            AppCard(isDark = isDark) {
                ArrowPreference(
                    isDark = isDark,
                    title = "السماح بالإعدادات المقيدة",
                    onClick = { PermissionHelper.openAppDetailsSettings(context) },
                )
                HorizontalDivider()
                ArrowPreference(
                    isDark = isDark,
                    title = "خدمة إمكانية الوصول",
                    summary = if (hasAccessibility) "مفعّلة (إرسال تلقائي بالكامل)" else "مطلوبة للضغط التلقائي على زر الإرسال",
                    endActions = {
                        StatusPill(
                            text = if (hasAccessibility) "مفعّل" else "معطّل",
                            textColor = if (hasAccessibility) RasidSemanticColors.owedToText(isDark) else RasidSemanticColors.oweText(isDark),
                            backgroundColor = if (hasAccessibility) RasidSemanticColors.owedToBg(isDark) else RasidSemanticColors.oweBg(isDark),
                        )
                    },
                    onClick = { PermissionHelper.openAccessibilitySettings(context) },
                )
                HorizontalDivider()
                ArrowPreference(
                    isDark = isDark,
                    title = "الظهور فوق التطبيقات",
                    summary = if (hasOverlay) "مفعّل" else "مطلوب للنافذة العائمة",
                    endActions = {
                        StatusPill(
                            text = if (hasOverlay) "مفعّل" else "معطّل",
                            textColor = if (hasOverlay) RasidSemanticColors.owedToText(isDark) else RasidSemanticColors.oweText(isDark),
                            backgroundColor = if (hasOverlay) RasidSemanticColors.owedToBg(isDark) else RasidSemanticColors.oweBg(isDark),
                        )
                    },
                    onClick = { PermissionHelper.openOverlaySettings(context) },
                )
            }
        }

        item(key = "sec_appearance_data") {
            SmallTitle(text = "المظهر والبيانات", insideMargin = PaddingValues(horizontal = 6.dp, vertical = 6.dp))
            AppCard(isDark = isDark) {
                val themeLabels = listOf("حسب النظام", "فاتح", "داكن", "ألوان ديناميكية (Monet)")
                val themeValues = listOf(AppThemeMode.SYSTEM, AppThemeMode.LIGHT, AppThemeMode.DARK, AppThemeMode.MONET)
                OverlayDropdownPreference(
                    items = themeLabels,
                    selectedIndex = themeValues.indexOf(settings.themeMode).coerceAtLeast(0),
                    title = "مظهر التطبيق",
                    onSelectedIndexChange = { idx -> viewModel.updateThemeMode(themeValues[idx]) },
                )
                HorizontalDivider()
                ArrowPreference(
                    isDark = isDark,
                    title = "مطابقة أرقام العملاء من جهات الاتصال",
                    summary = if (stats.missingPhoneCount > 0) {
                        "${stats.missingPhoneCount} عميل بدون رقم هاتف"
                    } else {
                        "جميع العملاء لديهم أرقام مسجلة"
                    },
                    onClick = onOpenContactMatcher,
                )
                HorizontalDivider()
                ArrowPreference(
                    isDark = isDark,
                    title = "تصدير جدول CSV مبسط",
                    onClick = { viewModel.exportAllCustomersCsv() },
                )
                HorizontalDivider()
                ArrowPreference(
                    isDark = isDark,
                    title = "مسح كافة البيانات",
                    onClick = { showClearDataDialog = true },
                )
            }
        }
    }

    SingleTextSettingDialog(
        show = showCompanyDialog,
        title = "اسم الشركة",
        label = "اسم الشركة / النشاط",
        initialValue = settings.companyName,
        keyboardType = KeyboardType.Text,
        isDark = isDark,
        onDismiss = { showCompanyDialog = false },
        onSave = {
            viewModel.updateCompanyName(it)
            showCompanyDialog = false
        },
    )

    SingleTextSettingDialog(
        show = showCurrencyDialog,
        title = "العملة الافتراضية",
        label = "مثال: ريال يمني",
        initialValue = settings.defaultCurrency,
        keyboardType = KeyboardType.Text,
        isDark = isDark,
        onDismiss = { showCurrencyDialog = false },
        onSave = {
            viewModel.updateDefaultCurrency(it)
            showCurrencyDialog = false
        },
    )

    SingleTextSettingDialog(
        show = showCountryCodeDialog,
        title = "رمز الدولة الافتراضي",
        label = "مثال: 967",
        initialValue = settings.defaultCountryCode,
        keyboardType = KeyboardType.Number,
        isDark = isDark,
        onDismiss = { showCountryCodeDialog = false },
        onSave = {
            viewModel.updateDefaultCountryCode(it)
            showCountryCodeDialog = false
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
        onDismiss = { showOverdueThresholdDialog = false },
        onSave = {
            viewModel.updateOverdueAlertThreshold(it)
            showOverdueThresholdDialog = false
        },
    )

    // Test WhatsApp Phone & Quick Send Dialog
    var testPhoneInput by remember(settings.testWhatsAppPhone, showTestPhoneDialog) { mutableStateOf(settings.testWhatsAppPhone) }
    var testSampleDirIdx by remember(showTestPhoneDialog) { mutableIntStateOf(0) }
    OverlayDialog(
        show = showTestPhoneDialog,
        title = "رقم الإرسال الاختباري",
        onDismissRequest = { showTestPhoneDialog = false },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            AppFormField(
                value = testPhoneInput,
                onValueChange = { testPhoneInput = it },
                label = "رقم الهاتف التجريبي",
                isDark = isDark,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            )
            TabRow(
                tabs = listOf("نموذج (عليه)", "نموذج (له)"),
                selectedTabIndex = testSampleDirIdx,
                onTabSelected = { testSampleDirIdx = it },
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextButton(
                    text = "حفظ فقط",
                    onClick = {
                        viewModel.updateTestWhatsAppPhone(testPhoneInput)
                        showTestPhoneDialog = false
                    },
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    text = "حفظ وإرسال",
                    onClick = {
                        viewModel.updateTestWhatsAppPhone(testPhoneInput)
                        viewModel.sendTestWhatsAppMessage(
                            rawPhoneOverride = testPhoneInput,
                            direction = if (testSampleDirIdx == 0) BalanceDirection.DEBIT_ON_CUSTOMER else BalanceDirection.CREDIT_TO_CUSTOMER,
                        )
                        showTestPhoneDialog = false
                    },
                    enabled = testPhoneInput.isNotBlank(),
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    // Export Backup Password / Location Dialog
    var encryptBackup by remember(showBackupExportDialog) { mutableStateOf(false) }
    var backupPassword by remember(showBackupExportDialog) { mutableStateOf("") }
    OverlayDialog(
        show = showBackupExportDialog,
        title = "تصدير نسخة احتياطية كاملة",
        onDismissRequest = { showBackupExportDialog = false },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            AppCard(isDark = isDark) {
                SwitchPreference(
                    checked = encryptBackup,
                    onCheckedChange = { encryptBackup = it },
                    title = "تشفير النسخة بكلمة مرور (AES-256)",
                )
            }
            if (encryptBackup) {
                AppFormField(
                    value = backupPassword,
                    onValueChange = { backupPassword = it },
                    label = "كلمة مرور النسخة الاحتياطية",
                    isDark = isDark,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TextButton(
                    text = "إلغاء",
                    onClick = { showBackupExportDialog = false },
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    text = "حفظ النسخة",
                    onClick = {
                        pendingBackupPassword = if (encryptBackup) backupPassword else null
                        showBackupExportDialog = false
                        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
                        createBackupLauncher.launch("rasid-backup-$stamp.rbackup")
                    },
                    enabled = !encryptBackup || backupPassword.length >= 4,
                    colors = ButtonDefaults.textButtonColorsPrimary(),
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

    OverlayDialog(
        show = showClearDataDialog,
        title = "مسح قاعدة البيانات",
        onDismissRequest = { showClearDataDialog = false },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TextButton(
                text = "إلغاء",
                onClick = { showClearDataDialog = false },
                modifier = Modifier.weight(1f),
            )
            TextButton(
                text = "مسح الكل",
                onClick = {
                    viewModel.clearAllCustomers()
                    showClearDataDialog = false
                },
                colors = ButtonDefaults.textButtonColors(
                    color = RasidSemanticColors.oweBg(isDark),
                    textColor = RasidSemanticColors.oweText(isDark),
                ),
                modifier = Modifier.weight(1f),
            )
        }
    }

    TemplatesManagerSheet(
        show = showTemplatesSheet,
        templates = templates,
        selectedTemplateId = settings.selectedTemplateId,
        companyName = settings.companyName,
        defaultCurrency = settings.defaultCurrency,
        isDark = isDark,
        onDismiss = onDismissTemplatesSheet,
        onSelectDefault = viewModel::selectTemplate,
        onSaveTemplate = viewModel::saveTemplate,
        onDeleteTemplate = viewModel::deleteTemplate,
    )
}

@Composable
private fun SingleTextSettingDialog(
    show: Boolean,
    title: String,
    label: String,
    initialValue: String,
    keyboardType: KeyboardType,
    isDark: Boolean,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var value by remember(initialValue, show) { mutableStateOf(initialValue) }
    OverlayDialog(
        show = show,
        title = title,
        onDismissRequest = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            AppFormField(
                value = value,
                onValueChange = { value = it },
                label = label,
                isDark = isDark,
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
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
                    text = "حفظ",
                    onClick = { onSave(value) },
                    colors = ButtonDefaults.textButtonColorsPrimary(),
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

    OverlayBottomSheet(
        show = show,
        title = "قوالب الرسائل",
        endAction = {
            IconButton(
                onClick = {
                    editingTemplate = null
                    showEditor = true
                },
            ) {
                Icon(
                    imageVector = AppIcons.Plus,
                    contentDescription = "إضافة قالب",
                    tint = RasidSemanticColors.primary(isDark),
                    modifier = Modifier.size(20.dp),
                )
            }
        },
        onDismissRequest = onDismiss,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "templates_header_bar") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StatusPill(
                        text = "${templates.size} قوالب محفوظة",
                        textColor = RasidSemanticColors.textPrimary(isDark),
                        backgroundColor = RasidSemanticColors.subSurface(isDark),
                    )
                    TextButton(
                        text = "+ قالب جديد",
                        onClick = {
                            editingTemplate = null
                            showEditor = true
                        },
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                    )
                }
            }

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
                            TextButton(
                                text = "تعديل",
                                onClick = {
                                    editingTemplate = tpl
                                    showEditor = true
                                },
                                colors = ButtonDefaults.textButtonColors(
                                    color = RasidSemanticColors.primaryBg(isDark),
                                    textColor = RasidSemanticColors.primary(isDark),
                                ),
                                modifier = Modifier.weight(1f),
                            )
                            if (templates.size > 1) {
                                TextButton(
                                    text = "حذف",
                                    onClick = { deleteCandidate = tpl },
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
            }
        }
    }

    TemplateEditorDialog(
        show = showEditor,
        editing = editingTemplate,
        companyName = companyName,
        defaultCurrency = defaultCurrency,
        isDark = isDark,
        onDismiss = { showEditor = false },
        onSave = { title, body, makeDefault, dir ->
            onSaveTemplate(editingTemplate?.id, title, body, makeDefault, dir)
            showEditor = false
        },
    )

    OverlayDialog(
        show = deleteCandidate != null,
        title = "تأكيد حذف القالب",
        summary = lastDeleteCandidate?.let { "هل أنت متأكد من حذف قالب \"${it.title}\"؟" },
        onDismissRequest = { deleteCandidate = null },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TextButton(
                text = "إلغاء",
                onClick = { deleteCandidate = null },
                modifier = Modifier.weight(1f),
            )
            TextButton(
                text = "حذف",
                onClick = {
                    deleteCandidate?.let { onDeleteTemplate(it.id) }
                    deleteCandidate = null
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

@Composable
private fun TemplateEditorDialog(
    show: Boolean,
    editing: MessageTemplateEntity?,
    companyName: String,
    defaultCurrency: String,
    isDark: Boolean,
    onDismiss: () -> Unit,
    onSave: (title: String, body: String, makeDefault: Boolean, targetDirection: String) -> Unit,
) {
    var title by remember(editing?.id, show) { mutableStateOf(editing?.title.orEmpty()) }
    var body by remember(editing?.id, show) {
        mutableStateOf(
            editing?.body ?: "مرحباً [اسم العميل]، معكم [اسم الشركة].\n[عليكم أو لكم] مبلغ [المبلغ] [العملة].",
        )
    }
    var makeDefault by remember(editing?.id, show) { mutableStateOf(editing?.isDefault ?: false) }
    val dirOptions = listOf("BOTH", "DEBIT", "CREDIT")
    var targetDirIdx by remember(editing?.id, show) {
        mutableIntStateOf(dirOptions.indexOf(editing?.targetDirection ?: "BOTH").coerceAtLeast(0))
    }

    val sampleCustomer = remember(defaultCurrency, targetDirIdx) {
        val isCred = targetDirIdx == 2
        CustomerEntity(
            name = "إبراهيم أحمد",
            normalizedName = "ابراهيم احمد",
            phone = "+967770000000",
            normalizedPhone = "967770000000",
            arrearsAmount = if (isCred) 0.0 else 20000.0,
            currentDebtAmount = if (isCred) 0.0 else 11300.0,
            balance = if (isCred) -31300.0 else 31300.0,
            debitBalance = if (isCred) 0.0 else 31300.0,
            creditBalance = if (isCred) 31300.0 else 0.0,
            currency = defaultCurrency,
        )
    }

    OverlayDialog(
        show = show,
        title = if (editing == null) "قالب جديد" else "تعديل القالب",
        onDismissRequest = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AppFormField(
                value = title,
                onValueChange = { title = it },
                label = "عنوان القالب",
                isDark = isDark,
            )

            TabRow(
                tabs = listOf("الكل", "لـ (عليه)", "لـ (له)"),
                selectedTabIndex = targetDirIdx,
                onTabSelected = { targetDirIdx = it },
            )

            AppFormField(
                value = body,
                onValueChange = { body = it },
                label = "نص الرسالة",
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
                            body = if (body.isEmpty() || body.endsWith(" ") || body.endsWith("\n")) {
                                body + token
                            } else {
                                "$body $token"
                            }
                        },
                    )
                }
            }

            AppCard(isDark = isDark, containerColor = RasidSemanticColors.subSurface(isDark), cornerRadius = 14.dp) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("معاينة:", style = RasidTypography.badge, color = RasidSemanticColors.textSecondary(isDark))
                    Text(TemplateEngine.render(body, sampleCustomer, companyName), style = RasidTypography.caption)
                }
            }

            AppCard(isDark = isDark, cornerRadius = 14.dp) {
                SwitchPreference(
                    checked = makeDefault,
                    onCheckedChange = { makeDefault = it },
                    title = "تعيين كقالب افتراضي عام",
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TextButton(text = "إلغاء", onClick = onDismiss, modifier = Modifier.weight(1f))
                TextButton(
                    text = "حفظ",
                    onClick = { onSave(title, body, makeDefault, dirOptions[targetDirIdx]) },
                    enabled = body.isNotBlank(),
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
