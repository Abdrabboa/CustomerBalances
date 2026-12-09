package com.rasid.balances

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.rasid.balances.ui.components.AppUpdateDialog
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.compose.ui.semantics.Role
import com.rasid.balances.automation.AutomationMode
import com.rasid.balances.data.local.CustomerEntity
import com.rasid.balances.ui.components.AnalyticsDashboardSheet
import com.rasid.balances.ui.components.AppFormField
import com.rasid.balances.ui.components.AppIcons
import com.rasid.balances.ui.components.ContactMatchSheet
import com.rasid.balances.ui.components.FilterChipPill
import com.rasid.balances.ui.components.FintechDialog
import com.rasid.balances.ui.components.FintechFloatingNavBar
import com.rasid.balances.ui.components.FloatingToastOverlay
import com.rasid.balances.ui.components.HeaderCircleIconButton
import com.rasid.balances.ui.components.LiquidNavTab
import com.rasid.balances.ui.components.SecondaryActionButton
import com.rasid.balances.ui.screens.CustomerModalsHost
import com.rasid.balances.ui.screens.CustomersScreen
import com.rasid.balances.ui.screens.HomeScreen
import com.rasid.balances.ui.screens.ImportScreen
import com.rasid.balances.ui.screens.MessagingModalsHost
import com.rasid.balances.ui.screens.MessagingScreen
import com.rasid.balances.ui.screens.NotificationsScreen
import com.rasid.balances.ui.screens.SettingsScreen
import com.rasid.balances.ui.screens.TemplatesManagerSheet
import com.rasid.balances.ui.theme.DesignTokens
import com.rasid.balances.ui.theme.RasidAppTheme
import com.rasid.balances.ui.theme.RasidPalette
import com.rasid.balances.ui.theme.RasidSemanticColors
import com.rasid.balances.ui.theme.RasidTypography
import com.rasid.balances.ui.theme.isAppInDarkTheme
import com.rasid.balances.ui.viewmodel.CustomerFilterTab
import com.rasid.balances.ui.viewmodel.MainViewModel
import com.rasid.balances.util.PermissionHelper
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()
    private val incomingCsvUriFlow = MutableStateFlow<Pair<Long, Uri>?>(null)

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* Optional foreground service notification permission */ }

    private val contactsMatchPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            viewModel.scanAndMatchContacts(this)
        } else {
            viewModel.showToastMessage("يلزم إذن جهات الاتصال لمطابقة الأرقام تلقائياً", isError = true)
        }
    }

    private fun triggerContactAutoMatch() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            viewModel.scanAndMatchContacts(this)
        } else {
            contactsMatchPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (savedInstanceState == null &&
            (intent?.flags ?: 0) and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0
        ) {
            extractIncomingFileUri(intent)?.let { uri ->
                incomingCsvUriFlow.value = System.nanoTime() to uri
            }
        }

        setContent {
            val settings by viewModel.settings.collectAsState()
            val stats by viewModel.customerStats.collectAsState()
            val availableCurrencies by viewModel.availableCurrencies.collectAsState()
            val activeStatsCurrency by viewModel.activeStatsCurrency.collectAsState()
            val allCustomers by viewModel.allCustomers.collectAsState()
            val templates by viewModel.templates.collectAsState()
            val sendLogs by viewModel.sendLogs.collectAsState()
            val importBatches by viewModel.importBatches.collectAsState()
            val contactMatchState by viewModel.contactMatchState.collectAsState()
            val selectedMessagingMode by viewModel.selectedMessagingMode.collectAsState()
            val floatingToast by viewModel.floatingToast.collectAsState()
            val updateState by viewModel.updateState.collectAsState()
            val incomingCsvEvent by incomingCsvUriFlow.collectAsState()
            val isDark = isAppInDarkTheme(settings.themeMode)
            val lifecycleOwner = LocalLifecycleOwner.current

            val showCompanyOnboarding = settings.companyName.isBlank() && !settings.hasPromptedCompany
            var hasRequestedNotifPermission by rememberSaveable { mutableStateOf(false) }

            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        viewModel.recheckInstallPermissionAndLaunch()
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            LaunchedEffect(showCompanyOnboarding) {
                if (!showCompanyOnboarding &&
                    !hasRequestedNotifPermission &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !PermissionHelper.hasNotificationPermission(this@MainActivity)
                ) {
                    hasRequestedNotifPermission = true
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                if (!showCompanyOnboarding) {
                    viewModel.checkForAppUpdates(manual = false)
                }
            }

            // Default start screen = 0 ("الرئيسية")
            var selectedTab by rememberSaveable { mutableIntStateOf(0) }
            var showNotificationsScreen by rememberSaveable { mutableStateOf(false) }
            var showEditorSheet by rememberSaveable { mutableStateOf(false) }
            var editingCustomerId by rememberSaveable { mutableStateOf<Long?>(null) }
            val editingCustomer = remember(editingCustomerId, allCustomers) {
                editingCustomerId?.let { id -> allCustomers.firstOrNull { it.id == id } }
            }
            var showAnalyticsSheet by rememberSaveable { mutableStateOf(false) }
            var showTemplatesSheet by rememberSaveable { mutableStateOf(false) }
            var showLogsSheet by rememberSaveable { mutableStateOf(false) }
            var showTestSendDialog by rememberSaveable { mutableStateOf(false) }

            BackHandler(enabled = showNotificationsScreen) {
                showNotificationsScreen = false
            }

            LaunchedEffect(isDark) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDark) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    },
                    navigationBarStyle = if (isDark) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    },
                )
            }

            val tabs = remember {
                listOf(
                    LiquidNavTab("الرئيسية", AppIcons.Home),
                    LiquidNavTab("العملاء", AppIcons.Users),
                    LiquidNavTab("الاستيراد", AppIcons.FileSpreadsheet),
                    LiquidNavTab("المراسلة", AppIcons.MessageCircle),
                    LiquidNavTab("الإعدادات", AppIcons.SlidersHorizontal),
                )
            }

            LaunchedEffect(incomingCsvEvent) {
                incomingCsvEvent?.let { (_, uri) ->
                    selectedTab = 2
                    viewModel.loadCsvFromUri(uri)
                    incomingCsvUriFlow.value = null
                }
            }

            RasidAppTheme(themeMode = settings.themeMode) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Scaffold(
                        containerColor = RasidSemanticColors.canvasBg(isDark),
                        topBar = {
                            val title = when (selectedTab) {
                                0 -> settings.companyName.ifEmpty { "حوّل" }
                                1 -> "العملاء"
                                2 -> "استيراد الأرصدة"
                                3 -> "المراسلة"
                                else -> "الإعدادات"
                            }
                            val subtitle = when (selectedTab) {
                                0 -> ""
                                1 -> "${stats.totalCount} عميل"
                                2 -> "CSV • Excel • PDF"
                                3 -> "واتساب • SMS"
                                else -> "الضبط والنسخ"
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(RasidSemanticColors.canvasBg(isDark))
                                    .statusBarsPadding()
                                    .padding(horizontal = DesignTokens.ScreenMargin, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(11.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(RoundedCornerShape(13.dp))
                                            .background(
                                                if (isDark) RasidPalette.HeroObsidianEndDark else RasidPalette.HeroObsidianStartLight,
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.Wallet,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(19.dp),
                                        )
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                        Text(
                                            text = title,
                                            fontSize = 20.sp,
                                            fontWeight = FontWeight.Black,
                                            color = RasidSemanticColors.textPrimary(isDark),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (subtitle.isNotBlank()) {
                                            Text(
                                                text = subtitle,
                                                style = RasidTypography.caption,
                                                color = RasidSemanticColors.textSecondary(isDark),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }

                                // Bell & Alerts live strictly outside HomeScreen (only shown in Customers tab)
                                if (selectedTab == 1) {
                                    val hasUrgentAlerts = stats.overdueCount > 0 ||
                                        allCustomers.any { !it.isArchived && it.pendingPhoneConfirmation } ||
                                        (stats.totalCount >= 5 && settings.isBackupReminderDue())
                                    HeaderCircleIconButton(
                                        icon = AppIcons.Bell,
                                        contentDescription = "التنبيهات والإشعارات",
                                        isDark = isDark,
                                        badgeDot = hasUrgentAlerts,
                                        onClick = { showNotificationsScreen = true },
                                    )
                                }
                            }
                        },
                        bottomBar = {
                            FintechFloatingNavBar(
                                tabs = tabs,
                                selectedIndex = selectedTab,
                                onSelect = { selectedTab = it },
                                isDark = isDark,
                            )
                        },
                        floatingActionButton = {
                            if (selectedTab == 1) {
                                FloatingActionButton(
                                    shape = CircleShape,
                                    containerColor = RasidSemanticColors.primary(isDark),
                                    contentColor = Color.White,
                                    elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 8.dp),
                                    onClick = {
                                        editingCustomerId = null
                                        showEditorSheet = true
                                    },
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Plus,
                                        contentDescription = "إضافة عميل",
                                        tint = Color.White,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                            }
                        },
                    ) { paddingValues ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(RasidSemanticColors.canvasBg(isDark))
                                .padding(top = paddingValues.calculateTopPadding()),
                            contentAlignment = Alignment.TopCenter,
                        ) {
                            Box(
                                modifier = Modifier
                                    .widthIn(max = 680.dp)
                                    .fillMaxSize(),
                            ) {
                                when (selectedTab) {
                                0 -> HomeScreen(
                                    viewModel = viewModel,
                                    isDark = isDark,
                                    onAddCustomer = {
                                        editingCustomerId = null
                                        showEditorSheet = true
                                    },
                                    onOpenCustomersTab = { targetFilter ->
                                        viewModel.setCustomerFilter(targetFilter)
                                        selectedTab = 1
                                    },
                                    onOpenAnalytics = { showAnalyticsSheet = true },
                                    onOpenContactMatcher = { triggerContactAutoMatch() },
                                    onOpenTestSend = { showTestSendDialog = true },
                                    onOpenSendLogs = { showLogsSheet = true },
                                )
                                1 -> CustomersScreen(
                                    viewModel = viewModel,
                                    isDark = isDark,
                                    onNavigateToImport = { selectedTab = 2 },
                                )
                                2 -> ImportScreen(
                                    viewModel = viewModel,
                                    isDark = isDark,
                                    onImportCompleted = { selectedTab = 1 },
                                )
                                3 -> MessagingScreen(
                                    viewModel = viewModel,
                                    isDark = isDark,
                                    showLogsSheet = showLogsSheet,
                                    showTestSendDialog = showTestSendDialog,
                                    onOpenLogsSheet = { showLogsSheet = true },
                                    onDismissLogsSheet = { showLogsSheet = false },
                                    onOpenTestSendDialog = { showTestSendDialog = true },
                                    onDismissTestSendDialog = { showTestSendDialog = false },
                                    onOpenTemplatesManager = { showTemplatesSheet = true },
                                    hostModals = false,
                                )
                                else -> SettingsScreen(
                                    viewModel = viewModel,
                                    isDark = isDark,
                                    onOpenTemplatesSheet = { showTemplatesSheet = true },
                                    onOpenContactMatcher = { triggerContactAutoMatch() },
                                )
                            }
                            }
                        }

                        // Dedicated Full-Page Notifications & Alerts Screen (opened from Home bell)
                        AnimatedVisibility(
                            visible = showNotificationsScreen,
                            enter = fadeIn(),
                            exit = fadeOut(),
                        ) {
                            NotificationsScreen(
                                allCustomers = allCustomers,
                                stats = stats,
                                settings = settings,
                                sendLogs = sendLogs,
                                isDark = isDark,
                                onBack = { showNotificationsScreen = false },
                                onOpenCustomerDetail = { custId -> viewModel.openCustomerDetail(custId) },
                                onQuickMessageCustomer = { c -> viewModel.openSingleWhatsAppChat(c) },
                                onConfirmPhone = { id -> viewModel.confirmCustomerPhone(id) },
                                onRevertPhone = { id -> viewModel.revertCustomerPhone(id) },
                                onOpenContactMatcher = { triggerContactAutoMatch() },
                                onOpenOverdueFilter = {
                                    showNotificationsScreen = false
                                    viewModel.setCustomerFilter(CustomerFilterTab.OVERDUE)
                                    selectedTab = 1
                                },
                                onOpenNoPhoneFilter = {
                                    showNotificationsScreen = false
                                    viewModel.setCustomerFilter(CustomerFilterTab.NO_PHONE)
                                    selectedTab = 1
                                },
                                onOpenBackupSettings = {
                                    showNotificationsScreen = false
                                    selectedTab = 4
                                },
                            )
                        }

                        // Shared Customer Detail, Add/Edit, Balance Adjust & Safe Delete Modals
                        CustomerModalsHost(
                            viewModel = viewModel,
                            isDark = isDark,
                            showEditorSheet = showEditorSheet,
                            editingCustomer = editingCustomer,
                            onOpenEditor = { customer ->
                                editingCustomerId = customer?.id
                                showEditorSheet = true
                            },
                            onDismissEditor = {
                                showEditorSheet = false
                                editingCustomerId = null
                            },
                        )

                        // Shared Messaging Modals (Test Send, Full Logs, Live SMS Progress & Report)
                        MessagingModalsHost(
                            viewModel = viewModel,
                            isDark = isDark,
                            showLogsSheet = showLogsSheet,
                            showTestSendDialog = showTestSendDialog,
                            activeModeOverride = selectedMessagingMode,
                            onDismissLogsSheet = { showLogsSheet = false },
                            onDismissTestSendDialog = { showTestSendDialog = false },
                        )

                        // Shared Templates Manager Sheet (opened from Messaging or Settings without switching tabs)
                        TemplatesManagerSheet(
                            show = showTemplatesSheet,
                            templates = templates,
                            selectedTemplateId = settings.selectedTemplateId,
                            companyName = settings.companyName,
                            defaultCurrency = settings.defaultCurrency,
                            sampleCustomers = allCustomers,
                            isDark = isDark,
                            onDismiss = { showTemplatesSheet = false },
                            onSelectDefault = viewModel::selectTemplate,
                            onSaveTemplate = viewModel::saveTemplate,
                            onDeleteTemplate = viewModel::deleteTemplate,
                        )

                        // Full Portfolio Analytics Sheet
                        val activeCustomersList = remember(allCustomers) { allCustomers.filter { !it.isArchived } }
                        AnalyticsDashboardSheet(
                            show = showAnalyticsSheet,
                            stats = stats,
                            currency = activeStatsCurrency,
                            availableCurrencies = availableCurrencies,
                            onSelectCurrency = viewModel::setSelectedStatsCurrency,
                            businessName = settings.companyName,
                            overdueThreshold = settings.overdueAlertThreshold,
                            importBatches = importBatches,
                            activeCustomers = activeCustomersList,
                            isDark = isDark,
                            onDismiss = { showAnalyticsSheet = false },
                            onSelectCustomer = { viewModel.openCustomerDetail(it.id) },
                            onQuickWhatsApp = { viewModel.openSingleWhatsAppChat(it) },
                            onOpenContactMatcher = { triggerContactAutoMatch() },
                            onOpenOverdueFilter = {
                                viewModel.setCustomerFilter(CustomerFilterTab.OVERDUE)
                                selectedTab = 1
                            },
                            onOpenNoPhoneFilter = {
                                viewModel.setCustomerFilter(CustomerFilterTab.NO_PHONE)
                                selectedTab = 1
                            },
                            onNavigateToImports = { selectedTab = 2 },
                            onToast = { msg, isErr -> viewModel.showToastMessage(msg, isErr) },
                        )

                        // Automatic Contacts Phone Matcher Sheet
                        ContactMatchSheet(
                            show = contactMatchState.showSheet,
                            state = contactMatchState,
                            defaultCurrency = settings.defaultCurrency,
                            isDark = isDark,
                            onToggleMatch = viewModel::toggleContactMatchSelection,
                            onSelectAll = viewModel::selectAllContactMatches,
                            onApply = viewModel::applyMatchedContactPhones,
                            onDismiss = viewModel::dismissContactMatchSheet,
                        )

                        // Self-Hosted In-App Update Dialog
                        AppUpdateDialog(
                            state = updateState,
                            isDark = isDark,
                            onStartDownload = viewModel::startUpdateDownload,
                            onCancelDownload = viewModel::cancelUpdateDownload,
                            onInstallNow = viewModel::installDownloadedUpdate,
                            onOpenInstallPermission = viewModel::openUnknownSourcesPermission,
                            onIgnoreVersion = viewModel::ignoreCurrentUpdate,
                            onDismiss = viewModel::dismissUpdateDialog,
                        )

                        // First-launch onboarding prompt (Name + Default Currency)
                        var onboardingCompany by remember(showCompanyOnboarding) { mutableStateOf("") }
                        var onboardingCurrency by remember(showCompanyOnboarding) { mutableStateOf(settings.defaultCurrency) }
                        val currencyChoices = remember { listOf("ريال يمني", "ريال سعودي", "دولار") }
                        FintechDialog(
                            show = showCompanyOnboarding,
                            title = "إعداد النشاط",
                            isDark = isDark,
                            onDismissRequest = { viewModel.markCompanyPromptHandled() },
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                AppFormField(
                                    value = onboardingCompany,
                                    onValueChange = { onboardingCompany = it },
                                    label = "اسم النشاط",
                                    placeholder = "مثال: مؤسسة النخبة",
                                    isDark = isDark,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    currencyChoices.forEach { curr ->
                                        FilterChipPill(
                                            label = curr,
                                            selected = onboardingCurrency == curr,
                                            isDark = isDark,
                                            onClick = { onboardingCurrency = curr },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    SecondaryActionButton(
                                        text = "لاحقاً",
                                        isDark = isDark,
                                        onClick = { viewModel.markCompanyPromptHandled() },
                                        modifier = Modifier.weight(1f),
                                    )
                                    SecondaryActionButton(
                                        text = "حفظ",
                                        isDark = isDark,
                                        containerColor = RasidSemanticColors.primary(isDark),
                                        textColor = Color.White,
                                        enabled = onboardingCompany.isNotBlank(),
                                        onClick = {
                                            viewModel.updateDefaultCurrency(onboardingCurrency)
                                            viewModel.updateCompanyName(onboardingCompany)
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }

                    FloatingToastOverlay(
                        toast = floatingToast,
                        isDark = isDark,
                        onDismiss = viewModel::dismissToast,
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractIncomingFileUri(intent)?.let { uri ->
            incomingCsvUriFlow.value = System.nanoTime() to uri
        }
    }

    private fun extractIncomingFileUri(intent: Intent?): Uri? {
        if (intent == null) return null
        return when (intent.action) {
            Intent.ACTION_SEND -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
            }
            Intent.ACTION_VIEW -> intent.data
            else -> null
        }
    }
}
