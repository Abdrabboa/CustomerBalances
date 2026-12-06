package com.rasid.balances

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.rasid.balances.data.local.CustomerEntity
import com.rasid.balances.ui.components.AppFormField
import com.rasid.balances.ui.components.AppIcons
import com.rasid.balances.ui.components.ContactMatchSheet
import com.rasid.balances.ui.components.FloatingToastOverlay
import com.rasid.balances.ui.components.LiquidGlassFloatingNavBar
import com.rasid.balances.ui.components.LiquidNavTab
import com.rasid.balances.ui.screens.CustomersScreen
import com.rasid.balances.ui.screens.HomeScreen
import com.rasid.balances.ui.screens.CustomerEditorSheet
import com.rasid.balances.ui.components.AnalyticsDashboardSheet
import com.rasid.balances.ui.screens.ImportScreen
import com.rasid.balances.ui.screens.MessagingScreen
import com.rasid.balances.ui.screens.SettingsScreen
import com.rasid.balances.ui.theme.RasidAppTheme
import com.rasid.balances.ui.theme.RasidSemanticColors
import com.rasid.balances.ui.theme.RasidTypography
import com.rasid.balances.ui.theme.isAppInDarkTheme
import com.rasid.balances.ui.viewmodel.CustomerFilterTab
import com.rasid.balances.ui.viewmodel.MainViewModel
import com.rasid.balances.util.PermissionHelper
import kotlinx.coroutines.flow.MutableStateFlow
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.FloatingActionButton
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.ListPopupColumn
import top.yukonga.miuix.kmp.basic.PopupPositionProvider
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.blur.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.overlay.OverlayListPopup
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.MiuixPopupUtils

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

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !PermissionHelper.hasNotificationPermission(this)
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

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
            val contactMatchState by viewModel.contactMatchState.collectAsState()
            val floatingToast by viewModel.floatingToast.collectAsState()
            val importBatches by viewModel.importBatches.collectAsState()
            val incomingCsvEvent by incomingCsvUriFlow.collectAsState()
            val isDark = isAppInDarkTheme(settings.themeMode)

            var selectedTab by rememberSaveable { mutableIntStateOf(0) }
            var showEditorSheet by remember { mutableStateOf(false) }
            var editingCustomer by remember { mutableStateOf<CustomerEntity?>(null) }
            var showAnalyticsSheet by remember { mutableStateOf(false) }
            var showTemplatesSheet by remember { mutableStateOf(false) }
            var showLogsSheet by remember { mutableStateOf(false) }
            var showTestSendDialog by remember { mutableStateOf(false) }
            var showHeaderMoreMenu by remember { mutableStateOf(false) }

            val tabs = remember {
                listOf(
                    LiquidNavTab("الرئيسية", AppIcons.Wallet),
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
                val supportsShader = remember {
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && isRuntimeShaderSupported()
                }
                val backdrop = if (supportsShader) rememberLayerBackdrop() else null

                Scaffold(
                    topBar = {
                        val title = when (selectedTab) {
                            0 -> "الرئيسية"
                            1 -> "العملاء"
                            2 -> "استيراد الأرصدة"
                            3 -> "مراسلة واتساب"
                            else -> "الإعدادات"
                        }
                        val subtitle = when (selectedTab) {
                            0 -> settings.companyName.ifEmpty { "أرصدة العملاء" }
                            1 -> "${stats.totalCount} عميل نشط"
                            2 -> "CSV • Excel • PDF"
                            3 -> settings.companyName.ifEmpty { "إشعارات ومطالبات" }
                            else -> "التخصيص والنسخ الاحتياطي"
                        }
                        SmallTopAppBar(
                            title = title,
                            subtitle = subtitle,
                            color = RasidSemanticColors.canvasBg(isDark),
                            actions = {
                                if (selectedTab in 1..3) {
                                    Box {
                                        IconButton(onClick = { showHeaderMoreMenu = true }) {
                                            Icon(
                                                imageVector = AppIcons.MoreVertical,
                                                contentDescription = "المزيد",
                                                tint = RasidSemanticColors.textPrimary(isDark),
                                                modifier = Modifier.size(21.dp),
                                            )
                                        }
                                        OverlayListPopup(
                                            show = showHeaderMoreMenu,
                                            alignment = PopupPositionProvider.Align.TopEnd,
                                            onDismissRequest = { showHeaderMoreMenu = false },
                                        ) {
                                            ListPopupColumn {
                                                HeaderOverflowItem(
                                                    label = "الإحصائيات والاتجاهات",
                                                    icon = AppIcons.TrendingUp,
                                                    isDark = isDark,
                                                ) {
                                                    showHeaderMoreMenu = false
                                                    showAnalyticsSheet = true
                                                }
                                                HeaderOverflowItem(
                                                    label = "مطابقة الأرقام من الجهات",
                                                    icon = AppIcons.Contacts,
                                                    isDark = isDark,
                                                ) {
                                                    showHeaderMoreMenu = false
                                                    triggerContactAutoMatch()
                                                }
                                                HeaderOverflowItem(
                                                    label = "العملاء المؤرشفون (${stats.archivedCount})",
                                                    icon = AppIcons.Archive,
                                                    isDark = isDark,
                                                ) {
                                                    showHeaderMoreMenu = false
                                                    selectedTab = 1
                                                    viewModel.setCustomerFilter(CustomerFilterTab.ARCHIVED)
                                                }
                                                HeaderOverflowItem(
                                                    label = "إرسال رسالة تجريبية",
                                                    icon = AppIcons.FlaskTest,
                                                    isDark = isDark,
                                                ) {
                                                    showHeaderMoreMenu = false
                                                    selectedTab = 3
                                                    showTestSendDialog = true
                                                }
                                                HeaderOverflowItem(
                                                    label = "سجل إرسال واتساب",
                                                    icon = AppIcons.History,
                                                    isDark = isDark,
                                                ) {
                                                    showHeaderMoreMenu = false
                                                    selectedTab = 3
                                                    showLogsSheet = true
                                                }
                                            }
                                        }
                                    }
                                }
                            },
                        )
                    },
                    bottomBar = {
                        LiquidGlassFloatingNavBar(
                            tabs = tabs,
                            selectedIndex = selectedTab,
                            onSelect = { selectedTab = it },
                            backdrop = backdrop,
                            isDark = isDark,
                        )
                    },
                    floatingActionButton = {
                        if (selectedTab == 1) {
                            FloatingActionButton(
                                containerColor = RasidSemanticColors.primary(isDark),
                                onClick = {
                                    editingCustomer = null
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
                    popupHost = {
                        MiuixPopupUtils.MiuixPopupHost()
                        FloatingToastOverlay(
                            toast = floatingToast,
                            isDark = isDark,
                            onDismiss = viewModel::dismissToast,
                        )
                    },
                ) { paddingValues ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier)
                            .background(RasidSemanticColors.canvasBg(isDark))
                            .padding(top = paddingValues.calculateTopPadding()),
                    ) {
                        when (selectedTab) {
                            0 -> HomeScreen(
                                viewModel = viewModel,
                                isDark = isDark,
                                onNewCustomer = {
                                    editingCustomer = null
                                    showEditorSheet = true
                                },
                                onOpenCustomers = { selectedTab = 1 },
                                onOpenOverdue = {
                                    viewModel.setCustomerFilter(CustomerFilterTab.OVERDUE)
                                    selectedTab = 1
                                },
                                onOpenCustomer = { id ->
                                    selectedTab = 1
                                    viewModel.openCustomerDetail(id)
                                },
                                onImport = { selectedTab = 2 },
                                onMessaging = { selectedTab = 3 },
                                onAnalytics = { showAnalyticsSheet = true },
                                onMatchPhones = { triggerContactAutoMatch() },
                                onArchived = {
                                    selectedTab = 1
                                    viewModel.setCustomerFilter(CustomerFilterTab.ARCHIVED)
                                },
                                onSettings = { selectedTab = 4 },
                            )
                            1 -> CustomersScreen(
                                viewModel = viewModel,
                                isDark = isDark,
                                showEditorSheet = showEditorSheet,
                                editingCustomer = editingCustomer,
                                showAnalyticsSheet = showAnalyticsSheet,
                                onOpenAnalytics = { showAnalyticsSheet = true },
                                onDismissAnalytics = { showAnalyticsSheet = false },
                                onOpenEditor = { customer ->
                                    editingCustomer = customer
                                    showEditorSheet = true
                                },
                                onDismissEditor = { showEditorSheet = false },
                                onNavigateToImport = { selectedTab = 2 },
                                onNavigateToBackup = { selectedTab = 4 },
                                onOpenContactMatcher = { triggerContactAutoMatch() },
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
                                onOpenTemplatesManager = {
                                    selectedTab = 4
                                    showTemplatesSheet = true
                                },
                            )
                            4 -> SettingsScreen(
                                viewModel = viewModel,
                                isDark = isDark,
                                showTemplatesSheet = showTemplatesSheet,
                                onOpenTemplatesSheet = { showTemplatesSheet = true },
                                onDismissTemplatesSheet = { showTemplatesSheet = false },
                                onOpenContactMatcher = { triggerContactAutoMatch() },
                            )
                        }
                    }

                    CustomerEditorSheet(
                        show = showEditorSheet,
                        editingCustomer = editingCustomer,
                        defaultCurrency = settings.defaultCurrency,
                        isDark = isDark,
                        onToast = { msg, err -> viewModel.showToastMessage(msg, isError = err) },
                        onDismiss = { showEditorSheet = false },
                        onOpenExisting = { existing ->
                            showEditorSheet = false
                            selectedTab = 1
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

                    AnalyticsDashboardSheet(
                        show = showAnalyticsSheet,
                        stats = stats,
                        currency = settings.defaultCurrency,
                        overdueThreshold = settings.overdueAlertThreshold,
                        importBatches = importBatches,
                        isDark = isDark,
                        onDismiss = { showAnalyticsSheet = false },
                        onSelectCustomer = {
                            showAnalyticsSheet = false
                            selectedTab = 1
                            viewModel.openCustomerDetail(it.id)
                        },
                        onQuickWhatsApp = { viewModel.openSingleWhatsAppChat(it) },
                        onOpenContactMatcher = { triggerContactAutoMatch() },
                        onOpenOverdueFilter = {
                            showAnalyticsSheet = false
                            viewModel.setCustomerFilter(CustomerFilterTab.OVERDUE)
                            selectedTab = 1
                        },
                        onNavigateToImports = {
                            showAnalyticsSheet = false
                            selectedTab = 2
                        },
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

                    // First-launch onboarding prompt when company name has not been set yet
                    val showCompanyOnboarding = settings.companyName.isBlank() && !settings.hasPromptedCompany
                    var onboardingCompany by remember(showCompanyOnboarding) { mutableStateOf("") }
                    OverlayDialog(
                        show = showCompanyOnboarding,
                        title = "اسم الشركة أو المتجر",
                        summary = "أدخل اسم نشاطك ليظهر في قوالب رسائل واتساب والواجهة",
                        onDismissRequest = { viewModel.markCompanyPromptHandled() },
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            AppFormField(
                                value = onboardingCompany,
                                onValueChange = { onboardingCompany = it },
                                label = "اسم الشركة",
                                isDark = isDark,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                TextButton(
                                    text = "لاحقاً",
                                    onClick = { viewModel.markCompanyPromptHandled() },
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(
                                    text = "حفظ",
                                    onClick = { viewModel.updateCompanyName(onboardingCompany) },
                                    enabled = onboardingCompany.isNotBlank(),
                                    colors = ButtonDefaults.textButtonColorsPrimary(),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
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

@androidx.compose.runtime.Composable
private fun HeaderOverflowItem(
    label: String,
    icon: ImageVector,
    isDark: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .widthIn(min = 210.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = RasidSemanticColors.primary(isDark),
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = label,
            style = RasidTypography.body,
            color = RasidSemanticColors.textPrimary(isDark),
        )
    }
}
