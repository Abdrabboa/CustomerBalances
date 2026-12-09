package com.rasid.balances.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rasid.balances.data.local.ImportBatchChangeEntity
import com.rasid.balances.data.local.ImportBatchEntity
import com.rasid.balances.ui.components.AppCard
import com.rasid.balances.ui.components.AppIcons
import com.rasid.balances.ui.components.BalanceBadge
import com.rasid.balances.ui.components.EmptyStateCard
import com.rasid.balances.ui.components.FilterChipPill
import com.rasid.balances.ui.components.FintechBottomSheet
import com.rasid.balances.ui.components.FintechCheckCircle
import com.rasid.balances.ui.components.FintechDialog
import com.rasid.balances.ui.components.FintechDivider
import com.rasid.balances.ui.components.FintechInlineTextButton
import com.rasid.balances.ui.components.FintechProgressSpinner
import com.rasid.balances.ui.components.FintechSectionTitle
import com.rasid.balances.ui.components.FintechSegmentedBar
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
import com.rasid.balances.ui.viewmodel.ImportPreviewFilter
import com.rasid.balances.ui.viewmodel.ImportStep
import com.rasid.balances.ui.viewmodel.MainViewModel
import com.rasid.balances.util.ColumnRole
import com.rasid.balances.util.DuplicateReason
import com.rasid.balances.util.ImportSkippedRow
import com.rasid.balances.util.NormalizationUtils
import com.rasid.balances.util.ParsedCsvCustomer
import com.rasid.balances.util.RawTableSheet
import com.rasid.balances.util.SupportedImportType
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@Composable
fun ImportScreen(
    viewModel: MainViewModel,
    isDark: Boolean,
    onImportCompleted: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.importState.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val importBatches by viewModel.importBatches.collectAsState()
    val selectedBatch by viewModel.selectedBatchDetail.collectAsState()
    val batchChanges by viewModel.selectedBatchChanges.collectAsState(initial = emptyList())

    var lastSelectedBatch by remember { mutableStateOf<ImportBatchEntity?>(null) }
    if (selectedBatch != null) lastSelectedBatch = selectedBatch

    var editingColumnIndex by remember { mutableStateOf<Int?>(null) }
    var showHeaderPicker by remember { mutableStateOf(false) }
    var rollbackCandidate by remember { mutableStateOf<ImportBatchEntity?>(null) }
    var lastRollbackCandidate by remember { mutableStateOf<ImportBatchEntity?>(null) }
    if (rollbackCandidate != null) lastRollbackCandidate = rollbackCandidate

    val timeFmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US) }
    val latestActiveBatchId = remember(importBatches) {
        importBatches.firstOrNull { !it.isRolledBack }?.id
    }

    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.loadCsvFromUri(uri)
        }
    }

    val filteredPreview = when (state.filter) {
        ImportPreviewFilter.ALL -> state.previewItems
        ImportPreviewFilter.CHANGED -> state.previewItems.filter { it.previousBalance != null && it.hasBalanceChanged }
        ImportPreviewFilter.WITH_PHONE -> state.previewItems.filter { it.normalizedPhone.isNotEmpty() }
        ImportPreviewFilter.NEW_ONLY -> state.previewItems.filter { !it.isDuplicate }
        ImportPreviewFilter.DUPLICATES -> state.previewItems.filter { it.isDuplicate }
        ImportPreviewFilter.UNREADABLE -> emptyList()
    }

    val hasLoadedFile = state.step != ImportStep.IDLE && state.workbook != null || state.previewItems.isNotEmpty()
    val activeSheet = state.workbook?.sheets?.getOrNull(state.selectedSheetIndex)

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = DesignTokens.ScreenMargin,
                end = DesignTokens.ScreenMargin,
                top = 8.dp,
                bottom = if (hasLoadedFile) 196.dp else 124.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.CardGap),
        ) {
            item(key = "import_sources") {
                val launchPicker = {
                    documentPicker.launch(
                        arrayOf(
                            "text/csv",
                            "text/comma-separated-values",
                            "application/csv",
                            "application/vnd.ms-excel",
                            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                            "text/plain",
                            "application/pdf",
                            "application/octet-stream",
                        ),
                    )
                }
                HeroObsidianCard(isDark = isDark) {
                    if (hasLoadedFile || state.isLoading) {
                        // Compact header bar while importing/mapping so preview & table stay spacious
                        Row(
                            modifier = Modifier.fillMaxWidth(),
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
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Upload,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                    Text(
                                        text = "استيراد ومقارنة الأرصدة",
                                        style = RasidTypography.cardTitle,
                                        fontSize = 14.5.sp,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = if (state.isLoading) "جاري قراءة الملف..." else state.sourceFileName.ifEmpty { "ملف جاهز للمقارنة" },
                                        style = RasidTypography.badge,
                                        color = Color.White.copy(alpha = 0.72f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 38.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(Color.White)
                                    .semantics { role = Role.Button }
                                    .clickable { launchPicker() }
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "تغيير الملف",
                                    style = RasidTypography.badge,
                                    color = RasidPalette.HeroObsidianStartLight,
                                )
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    listOf("CSV", "XLSX", "XLS", "PDF").forEach { fmtLabel ->
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .background(Color.White.copy(alpha = 0.12f))
                                                .padding(horizontal = 9.dp, vertical = 3.dp),
                                        ) {
                                            Text(
                                                text = fmtLabel,
                                                style = RasidTypography.badge,
                                                color = Color.White.copy(alpha = 0.9f),
                                            )
                                        }
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.12f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Upload,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = "استيراد ومقارنة الأرصدة",
                                    style = RasidTypography.cardTitle,
                                    fontSize = 17.sp,
                                    color = Color.White,
                                )
                                Text(
                                    text = "معاينة الجدول، ربط الأعمدة، وكشف الفروقات بأمان",
                                    style = RasidTypography.caption,
                                    color = Color.White.copy(alpha = 0.72f),
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(50))
                                    .background(Color.White)
                                    .clickable { launchPicker() }
                                    .padding(horizontal = 16.dp, vertical = 11.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                                ) {
                                    Icon(
                                        imageVector = AppIcons.FileSpreadsheet,
                                        contentDescription = null,
                                        tint = RasidPalette.HeroObsidianStartLight,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = "اختيار ملف من الجهاز",
                                        style = RasidTypography.badge,
                                        fontSize = 13.sp,
                                        color = RasidPalette.HeroObsidianStartLight,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (state.isLoading) {
                item(key = "loading") {
                    AppCard(isDark = isDark) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(26.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FintechProgressSpinner(isDark = isDark)
                        }
                    }
                }
            }

            if (hasLoadedFile && !state.isLoading) {
                // Header card + Step Switcher + Duplicate File Warning
                item(key = "file_header_and_steps") {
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
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = state.sourceFileName,
                                        style = RasidTypography.cardTitle,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = state.sourceLabel + (state.detectedCurrency?.let { " • $it" }.orEmpty()),
                                        style = RasidTypography.caption,
                                        color = RasidSemanticColors.textSecondary(isDark),
                                    )
                                }
                                FintechInlineTextButton(
                                    text = "إغلاق",
                                    color = RasidSemanticColors.oweText(isDark),
                                    onClick = viewModel::clearImportPreview,
                                )
                            }

                            FintechSegmentedBar(
                                tabs = listOf(
                                    "1. الجدول والأعمدة",
                                    "2. المقارنة (${state.totalCount})",
                                ),
                                selectedIndex = if (state.step == ImportStep.RAW_TABLE_MAPPING) 0 else 1,
                                onSelect = { idx ->
                                    viewModel.setImportStep(
                                        if (idx == 0) ImportStep.RAW_TABLE_MAPPING else ImportStep.COMPARISON_PREVIEW,
                                    )
                                },
                                isDark = isDark,
                            )
                        }
                    }
                }

                // Duplicate File Fingerprint Alert Banner
                state.duplicateFileBatch?.let { prior ->
                    item(key = "duplicate_file_warning") {
                        AppCard(
                            isDark = isDark,
                            containerColor = RasidSemanticColors.warningBg(isDark),
                            borderColor = RasidSemanticColors.warningText(isDark).copy(alpha = 0.35f),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 14.dp, bottom = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = AppIcons.AlertTriangle,
                                        contentDescription = null,
                                        tint = RasidSemanticColors.warningText(isDark),
                                        modifier = Modifier.size(19.dp),
                                    )
                                    Text(
                                        text = "تنبيه: هذا الملف سبق استيراده!",
                                        style = RasidTypography.sectionHeader,
                                        color = RasidSemanticColors.warningText(isDark),
                                    )
                                }
                                Text(
                                    text = "طابقت البصمة استيراد ${prior.fileName} (${timeFmt.format(Date(prior.timestamp))}). سيُضاف ${state.newCount} جديد ويُحدّث ${if (state.updateExistingDuplicates) state.duplicateCount else 0}.",
                                    style = RasidTypography.caption,
                                    color = RasidSemanticColors.textPrimary(isDark),
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                )
                                FintechSwitchRow(
                                    title = "أوافق على إعادة استيراد هذا الملف",
                                    checked = state.allowDuplicateFileReimport,
                                    onCheckedChange = viewModel::setAllowDuplicateFileReimport,
                                    isDark = isDark,
                                )
                            }
                        }
                    }
                }

                if (state.step == ImportStep.RAW_TABLE_MAPPING && activeSheet != null) {
                    item(key = "raw_sheet_controls") {
                        RawTableMappingSection(
                            sheet = activeSheet,
                            sheetNames = state.workbook?.sheets?.map { it.sheetName }.orEmpty(),
                            selectedSheetIndex = state.selectedSheetIndex,
                            headerRowIndex = state.headerRowIndex,
                            columnRoles = state.columnRoles,
                            isPdf = state.workbook?.sourceType == SupportedImportType.PDF,
                            isDark = isDark,
                            onSelectSheet = viewModel::selectImportSheet,
                            onPickHeaderRow = { showHeaderPicker = true },
                            onEditColumn = { colIdx -> editingColumnIndex = colIdx },
                        )
                    }
                } else {
                    // STEP 2: Comparison & Validation Cards
                    item(key = "preview_summary") {
                        val effectiveCurrency = state.overrideCurrency?.takeIf { it.isNotBlank() }
                            ?: state.detectedCurrency?.takeIf { it.isNotBlank() }
                            ?: settings.defaultCurrency
                        val currencyOptions = remember(settings.defaultCurrency, state.detectedCurrency, state.overrideCurrency) {
                            listOfNotNull(
                                state.detectedCurrency,
                                settings.defaultCurrency,
                                "ريال يمني",
                                "ريال سعودي",
                                "دولار",
                            ).map { it.trim() }.filter { it.isNotBlank() }.distinct()
                        }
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
                                ) {
                                    Column {
                                        Text("لنا عند العملاء ($effectiveCurrency)", style = RasidTypography.caption, color = RasidSemanticColors.textSecondary(isDark))
                                        Text(
                                            text = NormalizationUtils.formatAbsAmount(state.previewOweTotal),
                                            style = RasidTypography.kpiAmount,
                                            color = RasidSemanticColors.oweText(isDark),
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text("لهم عندنا ($effectiveCurrency)", style = RasidTypography.caption, color = RasidSemanticColors.textSecondary(isDark))
                                        Text(
                                            text = NormalizationUtils.formatAbsAmount(state.previewOwedToTotal),
                                            style = RasidTypography.kpiAmount,
                                            color = RasidSemanticColors.owedToText(isDark),
                                        )
                                    }
                                }

                                FintechDivider(isDark = isDark)
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "عملة الاستيراد",
                                        style = RasidTypography.badge,
                                        color = RasidSemanticColors.textSecondary(isDark),
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        currencyOptions.forEach { curr ->
                                            FilterChipPill(
                                                label = curr,
                                                selected = curr == effectiveCurrency,
                                                onClick = { viewModel.setImportOverrideCurrency(curr) },
                                                isDark = isDark,
                                            )
                                        }
                                    }
                                }

                                if (state.changedBalanceCount > 0 || state.duplicateCount > 0 || state.phoneChangeCount > 0) {
                                    FintechDivider(isDark = isDark)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text("تغيرات مقابل المحفوظ:", style = RasidTypography.sectionHeader, fontSize = 13.sp)
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            if (state.increasedBalanceCount > 0) {
                                                StatusPill(
                                                    text = "▲ ${state.increasedBalanceCount} ارتفع",
                                                    textColor = RasidSemanticColors.oweText(isDark),
                                                    backgroundColor = RasidSemanticColors.oweBg(isDark),
                                                )
                                            }
                                            if (state.decreasedBalanceCount > 0) {
                                                StatusPill(
                                                    text = "▼ ${state.decreasedBalanceCount} انخفض",
                                                    textColor = RasidSemanticColors.owedToText(isDark),
                                                    backgroundColor = RasidSemanticColors.owedToBg(isDark),
                                                )
                                            }
                                        }
                                    }
                                    if (state.changedBalanceCount > 0 && !state.updateExistingDuplicates) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(RasidSemanticColors.primaryBg(isDark))
                                                .clickable { viewModel.setUpdateExistingDuplicates(true) }
                                                .padding(horizontal = 10.dp, vertical = 8.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = "توجد ${state.changedBalanceCount} أرصدة متغيرة — اضغط لتفعيل التحديث",
                                                style = RasidTypography.badge,
                                                color = RasidSemanticColors.primary(isDark),
                                            )
                                            Text("تفعيل ✓", style = RasidTypography.badge, color = RasidSemanticColors.primary(isDark))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item(key = "preview_controls") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (state.duplicateWithPhoneFillCount > 0 || state.duplicateCount > 0) {
                                AppCard(isDark = isDark) {
                                    if (state.duplicateWithPhoneFillCount > 0) {
                                        FintechSwitchRow(
                                            title = "استكمال الأرقام المفقودة (${state.duplicateWithPhoneFillCount})",
                                            summary = "حفظ الرقم للعملاء المسجلين بدون هاتف",
                                            checked = state.fillMissingPhones,
                                            onCheckedChange = viewModel::setFillMissingPhones,
                                            isDark = isDark,
                                        )
                                    }
                                    if (state.duplicateWithPhoneFillCount > 0 && state.duplicateCount > 0) {
                                        FintechDivider(isDark = isDark)
                                    }
                                    if (state.duplicateCount > 0) {
                                        FintechSwitchRow(
                                            title = "تحديث الأرصدة المسجلة (${state.duplicateCount})",
                                            summary = "يستبدل الرصيد السابق برصيد الملف الجديد ولا يجمعه فوقه، مع حفظ الفرق",
                                            checked = state.updateExistingDuplicates,
                                            onCheckedChange = viewModel::setUpdateExistingDuplicates,
                                            isDark = isDark,
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                LazyRow(
                                    modifier = Modifier.weight(1f),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    items(ImportPreviewFilter.entries) { filterTab ->
                                        val c = when (filterTab) {
                                            ImportPreviewFilter.ALL -> state.totalCount
                                            ImportPreviewFilter.CHANGED -> state.changedBalanceCount
                                            ImportPreviewFilter.NEW_ONLY -> state.newCount
                                            ImportPreviewFilter.DUPLICATES -> state.duplicateCount
                                            ImportPreviewFilter.WITH_PHONE -> state.withPhoneCount
                                            ImportPreviewFilter.UNREADABLE -> state.unreadableCount
                                        }
                                        FilterChipPill(
                                            label = filterTab.label,
                                            count = c,
                                            selected = state.filter == filterTab,
                                            isDark = isDark,
                                            onClick = { viewModel.setImportFilter(filterTab) },
                                        )
                                    }
                                }

                                if (state.filter != ImportPreviewFilter.UNREADABLE) {
                                    val selectedNewCount = state.previewItems.count { !it.isDuplicate && it.selectedForImport }
                                    FintechInlineTextButton(
                                        text = if (selectedNewCount == state.newCount && state.newCount > 0) {
                                            "إلغاء"
                                        } else {
                                            "تحديد الجديد"
                                        },
                                        color = RasidSemanticColors.primary(isDark),
                                        onClick = {
                                            viewModel.selectAllNewInPreview(selectedNewCount < state.newCount)
                                        },
                                    )
                                }
                            }
                        }
                    }

                    if (state.filter == ImportPreviewFilter.UNREADABLE) {
                        if (state.unreadableRows.isEmpty()) {
                            item(key = "no_unreadable") {
                                EmptyStateCard(
                                    icon = AppIcons.CheckCircle,
                                    title = "تمت قراءة جميع الصفوف دون أخطاء",
                                    isDark = isDark,
                                )
                            }
                        } else {
                            items(state.unreadableRows, key = { "skip_${it.rowNumber}_${it.reason}" }) { skipped ->
                                UnreadableRowCard(skipped = skipped, isDark = isDark)
                            }
                        }
                    } else {
                        items(filteredPreview, key = { "${it.rowNumber}_${it.name}" }) { item ->
                            PreviewRowCard(
                                item = item,
                                allowDuplicateSelection = state.updateExistingDuplicates,
                                allowPhoneEnrichment = state.fillMissingPhones,
                                isDark = isDark,
                                onToggle = { viewModel.togglePreviewItemSelection(item.rowNumber) },
                            )
                        }
                    }
                }
            } else if (!state.isLoading) {
                if (importBatches.isEmpty()) {
                    item(key = "preview_empty") {
                        EmptyStateCard(
                            icon = AppIcons.FileSpreadsheet,
                            title = "اختر ملف CSV أو Excel أو PDF للاستيراد",
                            isDark = isDark,
                        )
                    }
                } else {
                    item(key = "history_title") {
                        FintechSectionTitle(
                            title = "سجل الاستيرادات والمقارنات (${importBatches.size})",
                            isDark = isDark,
                        )
                    }
                    items(importBatches, key = { "batch_${it.id}" }) { batch ->
                        ImportBatchHistoryCard(
                            batch = batch,
                            canRollback = batch.id == latestActiveBatchId,
                            timeText = timeFmt.format(Date(batch.timestamp)),
                            isDark = isDark,
                            onRollback = { rollbackCandidate = batch },
                            onClick = { viewModel.openBatchDetail(batch.id) },
                        )
                    }
                }
            }
        }

        // Bottom Sticky CTA Bar
        if (hasLoadedFile && !state.isLoading) {
            AppCard(
                isDark = isDark,
                cornerRadius = DesignTokens.SheetRadius,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = DesignTokens.ScreenMargin)
                    .padding(bottom = 96.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (state.step == ImportStep.RAW_TABLE_MAPPING) {
                        PrimaryActionButton(
                            text = "تطبيق ربط الأعمدة والمتابعة للمقارنة (${state.previewItems.size})",
                            onClick = { viewModel.reEvaluateMappingAndCompare(moveToCompareStep = true) },
                        )
                    } else {
                        SecondaryActionButton(
                            text = "الأعمدة",
                            isDark = isDark,
                            onClick = { viewModel.setImportStep(ImportStep.RAW_TABLE_MAPPING) },
                            modifier = Modifier.weight(0.42f),
                        )
                        PrimaryActionButton(
                            text = when {
                                state.isImporting -> "جاري الحفظ..."
                                state.isDuplicateBlocked -> "وافق على إعادة الاستيراد أولاً"
                                else -> "تأكيد الاستيراد (${state.selectedCount})"
                            },
                            onClick = { viewModel.executeImport(onImportCompleted) },
                            enabled = state.selectedCount > 0 && !state.isImporting && !state.isDuplicateBlocked,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }

    // Column Role Picker Dialog
    val colBeingEdited = editingColumnIndex
    if (colBeingEdited != null && activeSheet != null) {
        val headerPreviewText = if (state.headerRowIndex in activeSheet.rows.indices) {
            activeSheet.rows[state.headerRowIndex].cells.getOrNull(colBeingEdited).orEmpty()
        } else {
            "العمود ${colBeingEdited + 1}"
        }
        FintechDialog(
            show = true,
            title = "تعيين دور العمود: ${headerPreviewText.ifBlank { "#${colBeingEdited + 1}" }}",
            isDark = isDark,
            onDismissRequest = { editingColumnIndex = null },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val currentRole = state.columnRoles[colBeingEdited] ?: ColumnRole.IGNORE
                ColumnRole.entries.forEach { role ->
                    val selected = role == currentRole
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (selected) RasidSemanticColors.primaryBg(isDark) else RasidSemanticColors.subSurface(isDark),
                            )
                            .clickable {
                                viewModel.updateImportColumnRole(colBeingEdited, role)
                                editingColumnIndex = null
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = role.label,
                            style = RasidTypography.body,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            color = if (selected) RasidSemanticColors.primary(isDark) else RasidSemanticColors.textPrimary(isDark),
                        )
                        if (selected) {
                            Icon(
                                imageVector = AppIcons.Check,
                                contentDescription = null,
                                tint = RasidSemanticColors.primary(isDark),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    // Header Row Selector Dialog
    if (showHeaderPicker && activeSheet != null) {
        FintechDialog(
            show = true,
            title = "تحديد صف عناوين الأعمدة",
            isDark = isDark,
            onDismissRequest = { showHeaderPicker = false },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (state.headerRowIndex < 0) RasidSemanticColors.primaryBg(isDark) else RasidSemanticColors.subSurface(isDark),
                        )
                        .clickable {
                            viewModel.updateImportHeaderRow(-1)
                            showHeaderPicker = false
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("جدول بدون صف ترويسة", style = RasidTypography.body)
                    if (state.headerRowIndex < 0) Text("✓", color = RasidSemanticColors.primary(isDark))
                }
                activeSheet.rows.take(25).forEachIndexed { idx, row ->
                    val selected = state.headerRowIndex == idx
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) RasidSemanticColors.primaryBg(isDark) else RasidSemanticColors.subSurface(isDark))
                            .clickable {
                                viewModel.updateImportHeaderRow(idx)
                                showHeaderPicker = false
                            }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "سطر ${row.rowNumber}: ${row.cells.filter { it.isNotBlank() }.take(3).joinToString(" | ")}",
                            style = RasidTypography.caption,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }

    // Batch Details BottomSheet
    lastSelectedBatch?.let { batch ->
        BatchComparisonSheet(
            show = selectedBatch != null,
            batch = selectedBatch ?: batch,
            canRollback = (selectedBatch ?: batch).id == latestActiveBatchId,
            changes = batchChanges,
            timeText = timeFmt.format(Date((selectedBatch ?: batch).timestamp)),
            isDark = isDark,
            onRequestRollback = {
                viewModel.openBatchDetail(null)
                rollbackCandidate = selectedBatch ?: batch
            },
            onDismiss = { viewModel.openBatchDetail(null) },
        )
    }

    // Rollback Confirmation Dialog
    FintechDialog(
        show = rollbackCandidate != null,
        title = "التراجع عن آخر عملية استيراد",
        summary = lastRollbackCandidate?.let { b ->
            "سيتم إرجاع قاعدة البيانات إلى حالتها الدقيقة قبل استيراد \"${b.fileName}\": حذف ${b.insertedCount} سجل جديد واستعادة أرصدة ${b.updatedCount + b.phonesAddedCount} سجل ضمن معاملة واحدة."
        },
        isDark = isDark,
        onDismissRequest = { rollbackCandidate = null },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SecondaryActionButton(
                text = "إلغاء",
                isDark = isDark,
                onClick = { rollbackCandidate = null },
                modifier = Modifier.weight(1f),
            )
            SecondaryActionButton(
                text = "تأكيد التراجع",
                isDark = isDark,
                containerColor = RasidSemanticColors.oweBg(isDark),
                textColor = RasidSemanticColors.oweText(isDark),
                onClick = {
                    rollbackCandidate?.let { viewModel.rollbackLatestImportBatch(it.id) }
                    rollbackCandidate = null
                },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun RawTableMappingSection(
    sheet: RawTableSheet,
    sheetNames: List<String>,
    selectedSheetIndex: Int,
    headerRowIndex: Int,
    columnRoles: Map<Int, ColumnRole>,
    isPdf: Boolean,
    isDark: Boolean,
    onSelectSheet: (Int) -> Unit,
    onPickHeaderRow: () -> Unit,
    onEditColumn: (Int) -> Unit,
) {
    val horizScroll = rememberScrollState()
    val colCount = sheet.columnCount.coerceAtLeast(1)
    val colWidths = remember(colCount, columnRoles) {
        List(colCount) { colIdx ->
            when (columnRoles[colIdx] ?: ColumnRole.IGNORE) {
                ColumnRole.NAME, ColumnRole.NOTES -> 144.dp
                ColumnRole.PHONE -> 128.dp
                else -> 116.dp
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (sheetNames.size > 1) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(sheetNames.size) { idx ->
                    FilterChipPill(
                        label = sheetNames[idx],
                        selected = idx == selectedSheetIndex,
                        isDark = isDark,
                        onClick = { onSelectSheet(idx) },
                    )
                }
            }
        }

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
                            text = if (isPdf) "جدول PDF المستخرج — تحقق من الأعمدة" else "معاينة الجدول الأصلي وربط الأعمدة",
                            style = RasidTypography.sectionHeader,
                        )
                        Text(
                            text = if (sheet.rows.size > 40) {
                                "أول 40 من أصل ${sheet.rows.size} صفاً • اضغط العمود للتعديل"
                            } else {
                                "اضغط العمود للتعديل (${sheet.rows.size} صفاً)"
                            },
                            style = RasidTypography.caption,
                            color = RasidSemanticColors.textSecondary(isDark),
                        )
                    }
                    Row(
                        modifier = Modifier
                            .heightIn(min = 38.dp)
                            .clip(RoundedCornerShape(50))
                            .background(RasidSemanticColors.primaryBg(isDark))
                            .semantics { role = Role.Button }
                            .clickable(onClick = onPickHeaderRow)
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = AppIcons.Edit,
                            contentDescription = null,
                            tint = RasidSemanticColors.primary(isDark),
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = if (headerRowIndex >= 0 && headerRowIndex in sheet.rows.indices) {
                                "الترويسة: سطر ${sheet.rows[headerRowIndex].rowNumber}"
                            } else {
                                "بدون ترويسة"
                            },
                            style = RasidTypography.badge,
                            color = RasidSemanticColors.primary(isDark),
                        )
                    }
                }

                // Horizontally scrollable spreadsheet grid inside a crisp bordered frame
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .border(0.75.dp, RasidSemanticColors.border(isDark), RoundedCornerShape(14.dp))
                        .background(RasidSemanticColors.subSurface(isDark).copy(alpha = 0.5f))
                        .horizontalScroll(horizScroll)
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    // Column role selector header bar
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(46.dp)
                                .padding(vertical = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("سطر", style = RasidTypography.badge, color = RasidSemanticColors.textMuted(isDark))
                        }
                        for (colIdx in 0 until colCount) {
                            val role = columnRoles[colIdx] ?: ColumnRole.IGNORE
                            val isAssigned = role != ColumnRole.IGNORE
                            val (pillBg, pillText, pillBorder) = when (role) {
                                ColumnRole.IGNORE -> Triple(
                                    RasidSemanticColors.cardSurface(isDark),
                                    RasidSemanticColors.textSecondary(isDark),
                                    RasidSemanticColors.border(isDark),
                                )
                                ColumnRole.DEBIT -> Triple(
                                    RasidSemanticColors.oweBg(isDark),
                                    RasidSemanticColors.oweText(isDark),
                                    RasidSemanticColors.oweText(isDark).copy(alpha = 0.45f),
                                )
                                ColumnRole.CREDIT -> Triple(
                                    RasidSemanticColors.owedToBg(isDark),
                                    RasidSemanticColors.owedToText(isDark),
                                    RasidSemanticColors.owedToText(isDark).copy(alpha = 0.45f),
                                )
                                else -> Triple(
                                    RasidSemanticColors.primaryBg(isDark),
                                    RasidSemanticColors.primary(isDark),
                                    RasidSemanticColors.primary(isDark).copy(alpha = 0.55f),
                                )
                            }
                            Column(
                                modifier = Modifier
                                    .width(colWidths[colIdx])
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(pillBg)
                                    .border(
                                        width = if (isAssigned) 1.dp else 0.75.dp,
                                        color = pillBorder,
                                        shape = RoundedCornerShape(10.dp),
                                    )
                                    .clickable { onEditColumn(colIdx) }
                                    .padding(horizontal = 9.dp, vertical = 7.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "عمود ${colIdx + 1}",
                                        style = RasidTypography.badge,
                                        color = RasidSemanticColors.textMuted(isDark),
                                    )
                                    Icon(
                                        imageVector = AppIcons.ChevronDown,
                                        contentDescription = null,
                                        tint = pillText,
                                        modifier = Modifier.size(12.dp),
                                    )
                                }
                                Text(
                                    text = role.label,
                                    style = RasidTypography.badge,
                                    fontWeight = FontWeight.Bold,
                                    color = pillText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    FintechDivider(isDark = isDark)

                    // Raw rows preview (first 40 rows for instant smooth rendering)
                    sheet.rows.take(40).forEachIndexed { rIdx, row ->
                        val isHdr = rIdx == headerRowIndex
                        val zebraBg = when {
                            isHdr -> RasidSemanticColors.primaryBg(isDark)
                            rIdx % 2 == 1 -> RasidSemanticColors.cardSurface(isDark).copy(alpha = 0.65f)
                            else -> Color.Transparent
                        }
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(zebraBg)
                                .padding(vertical = 5.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier.width(46.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "#${row.rowNumber}",
                                    style = RasidTypography.badge,
                                    color = if (isHdr) RasidSemanticColors.primary(isDark) else RasidSemanticColors.textMuted(isDark),
                                )
                            }
                            for (colIdx in 0 until colCount) {
                                val cellVal = row.cells.getOrNull(colIdx).orEmpty()
                                val role = columnRoles[colIdx] ?: ColumnRole.IGNORE
                                val cellHighlight = if (!isHdr && role != ColumnRole.IGNORE) {
                                    RasidSemanticColors.primary(isDark).copy(alpha = 0.04f)
                                } else {
                                    Color.Transparent
                                }
                                Box(
                                    modifier = Modifier
                                        .width(colWidths[colIdx])
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(cellHighlight)
                                        .padding(horizontal = 7.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        text = cellVal.ifEmpty { "—" },
                                        style = if (isHdr) RasidTypography.badge else RasidTypography.caption,
                                        fontWeight = if (isHdr) FontWeight.Bold else FontWeight.Normal,
                                        color = if (cellVal.isEmpty()) RasidSemanticColors.textMuted(isDark) else RasidSemanticColors.textPrimary(isDark),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                    if (sheet.rows.size > 40) {
                        Text(
                            text = "أول 40 من أصل ${sheet.rows.size} صفاً — يُعالج الباقي تلقائياً عند المقارنة",
                            style = RasidTypography.caption,
                            color = RasidSemanticColors.textMuted(isDark),
                            modifier = Modifier.padding(8.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UnreadableRowCard(
    skipped: ImportSkippedRow,
    isDark: Boolean,
) {
    AppCard(
        isDark = isDark,
        cornerRadius = DesignTokens.SubCardRadius,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "سطر #${skipped.rowNumber}",
                    style = RasidTypography.badge,
                    color = RasidSemanticColors.primary(isDark),
                )
                StatusPill(
                    text = skipped.reason,
                    textColor = RasidSemanticColors.warningText(isDark),
                    backgroundColor = RasidSemanticColors.warningBg(isDark),
                )
            }
            if (skipped.rawSummary.isNotBlank()) {
                Text(
                    text = skipped.rawSummary,
                    style = RasidTypography.caption,
                    color = RasidSemanticColors.textSecondary(isDark),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Clean 3-Level Import Preview Card:
 * Level 1: Original Row # + Customer Name + Net Amount
 * Level 2: Exact Match Reason / Balance Change Delta
 * Level 3: Footer (Phone / Change warning / Notes / Include-Exclude checkbox)
 */
@Composable
private fun PreviewRowCard(
    item: ParsedCsvCustomer,
    allowDuplicateSelection: Boolean,
    allowPhoneEnrichment: Boolean,
    isDark: Boolean,
    onToggle: () -> Unit,
) {
    val isFileDuplicate = item.duplicateReason == DuplicateReason.DUPLICATE_NAME_IN_FILE ||
        item.duplicateReason == DuplicateReason.DUPLICATE_PHONE_IN_FILE
    val isDbDuplicate = item.duplicateReason == DuplicateReason.DUPLICATE_NAME_IN_DB ||
        item.duplicateReason == DuplicateReason.DUPLICATE_PHONE_IN_DB
    val isPhoneFillEligible = item.duplicateReason == DuplicateReason.DUPLICATE_NAME_IN_DB &&
        !item.existingHasPhone &&
        item.normalizedPhone.isNotEmpty()
    val canToggle = !isFileDuplicate &&
        (!isDbDuplicate || allowDuplicateSelection || (isPhoneFillEligible && allowPhoneEnrichment))

    AppCard(
        isDark = isDark,
        cornerRadius = DesignTokens.CardRadius,
        onClick = if (canToggle) onToggle else null,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FintechCheckCircle(
                checked = item.selectedForImport,
                onToggle = if (canToggle) onToggle else null,
                isDark = isDark,
                enabled = canToggle,
            )

            @OptIn(ExperimentalLayoutApi::class)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                // Level 1: Row Number + Customer Name
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "#${item.rowNumber}",
                        style = RasidTypography.badge,
                        color = RasidSemanticColors.textMuted(isDark),
                    )
                    Text(
                        text = item.name,
                        style = RasidTypography.cardTitle,
                        fontSize = 14.5.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }

                // Level 2: Comparison / Match Reason & Delta
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (item.previousBalance != null) {
                        Text(
                            text = "السابق ${NormalizationUtils.formatAbsAmount(item.previousBalance)}",
                            style = RasidTypography.caption,
                            color = RasidSemanticColors.textSecondary(isDark),
                        )
                        if (item.hasBalanceChanged) {
                            val d = item.balanceDelta ?: 0.0
                            val sign = if (d > 0) "▲ +" else "▼ -"
                            StatusPill(
                                text = "$sign${NormalizationUtils.formatAbsAmount(d)}",
                                textColor = if (d > 0) RasidSemanticColors.oweText(isDark) else RasidSemanticColors.owedToText(isDark),
                                backgroundColor = if (d > 0) RasidSemanticColors.oweBg(isDark) else RasidSemanticColors.owedToBg(isDark),
                            )
                        } else {
                            Text(
                                text = "• ${item.matchReasonDetail}",
                                style = RasidTypography.caption,
                                color = RasidSemanticColors.textMuted(isDark),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    } else {
                        Text(
                            text = item.matchReasonDetail.ifEmpty { "سجل جديد" },
                            style = RasidTypography.caption,
                            color = if (isFileDuplicate) RasidSemanticColors.warningText(isDark) else RasidSemanticColors.primary(isDark),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                // Level 3: Phone + Phone Change Warning + Include/Exclude Status
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (item.phone.isNotEmpty()) {
                        LtrPhoneText(phone = item.phone, fontSizeSp = 11.5f)
                        if (item.phoneChangedFromExisting) {
                            Text(
                                text = "(رقم جديد عن ${item.existingPhone})",
                                style = RasidTypography.badge,
                                color = RasidSemanticColors.warningText(isDark),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    } else {
                        Text(
                            text = "بدون رقم هاتف",
                            style = RasidTypography.badge,
                            color = RasidSemanticColors.textMuted(isDark),
                        )
                    }
                    if (!item.selectedForImport && !isFileDuplicate) {
                        Text(
                            text = "• مستثنى",
                            style = RasidTypography.badge,
                            color = RasidSemanticColors.textMuted(isDark),
                        )
                    }
                }
            }

            BalanceBadge(
                balance = item.balance,
                currency = item.currency,
                isDark = isDark,
                showCurrency = false,
                debitBalance = item.debitBalance,
                creditBalance = item.creditBalance,
            )
        }
    }
}

@Composable
private fun ImportBatchHistoryCard(
    batch: ImportBatchEntity,
    canRollback: Boolean,
    timeText: String,
    isDark: Boolean,
    onRollback: () -> Unit,
    onClick: () -> Unit,
) {
    AppCard(
        isDark = isDark,
        onClick = onClick,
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
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = batch.fileName,
                        style = RasidTypography.cardTitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${batch.sourceLabel} • $timeText",
                        style = RasidTypography.caption,
                        color = RasidSemanticColors.textSecondary(isDark),
                    )
                }
                if (batch.isRolledBack) {
                    StatusPill(
                        text = "تم التراجع",
                        textColor = RasidSemanticColors.settledText(isDark),
                        backgroundColor = RasidSemanticColors.settledBg(isDark),
                    )
                } else if (canRollback) {
                    StatusPill(
                        text = "تراجع ↺",
                        textColor = RasidSemanticColors.oweText(isDark),
                        backgroundColor = RasidSemanticColors.oweBg(isDark),
                        modifier = Modifier.clickable(onClick = onRollback),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "+${batch.insertedCount} جديد • ${batch.updatedCount} محدث • +${batch.phonesAddedCount} هاتف",
                    style = RasidTypography.caption,
                    color = RasidSemanticColors.textSecondary(isDark),
                )
                val dr = batch.deltaReceivable
                if (abs(dr) > 0.004 && !batch.isRolledBack) {
                    val sign = if (dr > 0) "▲ +" else "▼ -"
                    Text(
                        text = "$sign${NormalizationUtils.formatAbsAmount(dr)}",
                        style = RasidTypography.badge,
                        color = if (dr > 0) RasidSemanticColors.oweText(isDark) else RasidSemanticColors.owedToText(isDark),
                    )
                }
            }
        }
    }
}

@Composable
private fun BatchComparisonSheet(
    show: Boolean,
    batch: ImportBatchEntity,
    canRollback: Boolean,
    changes: List<ImportBatchChangeEntity>,
    timeText: String,
    isDark: Boolean,
    onRequestRollback: () -> Unit,
    onDismiss: () -> Unit,
) {
    var searchQuery by remember(batch.id) { mutableStateOf("") }
    val normalizedQuery = remember(searchQuery) { NormalizationUtils.normalizeSearchText(searchQuery) }
    val filteredChanges = remember(changes, normalizedQuery, searchQuery) {
        if (searchQuery.isBlank()) {
            changes
        } else {
            changes.filter {
                NormalizationUtils.normalizeSearchText(it.customerName).contains(normalizedQuery) ||
                    it.customerName.contains(searchQuery.trim(), ignoreCase = true)
            }
        }
    }

    FintechBottomSheet(
        show = show,
        title = "تفاصيل دفعة الاستيراد",
        isDark = isDark,
        onDismissRequest = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AppCard(isDark = isDark) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(batch.fileName, style = RasidTypography.cardTitle)
                    Text(
                        text = "${batch.sourceLabel} • $timeText • ${batch.totalInFile} سجل",
                        style = RasidTypography.caption,
                        color = RasidSemanticColors.textSecondary(isDark),
                    )
                    FintechDivider(isDark = isDark)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column {
                            Text("إجمالي عليهم", style = RasidTypography.caption, color = RasidSemanticColors.textSecondary(isDark))
                            Text(NormalizationUtils.formatAbsAmount(batch.totalReceivable), style = RasidTypography.rowAmount, color = RasidSemanticColors.oweText(isDark))
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("إجمالي لهم", style = RasidTypography.caption, color = RasidSemanticColors.textSecondary(isDark))
                            Text(NormalizationUtils.formatAbsAmount(batch.totalPayable), style = RasidTypography.rowAmount, color = RasidSemanticColors.owedToText(isDark))
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("الفارق", style = RasidTypography.caption, color = RasidSemanticColors.textSecondary(isDark))
                            val dr = batch.deltaReceivable
                            val sign = if (dr > 0.004) "+" else if (dr < -0.004) "-" else ""
                            Text(
                                text = "$sign${NormalizationUtils.formatAbsAmount(dr)}",
                                style = RasidTypography.rowAmount,
                                color = if (dr > 0.004) RasidSemanticColors.oweText(isDark) else RasidSemanticColors.owedToText(isDark),
                            )
                        }
                    }

                    if (canRollback && !batch.isRolledBack) {
                        SecondaryActionButton(
                            text = "التراجع عن هذا الاستيراد بأمان",
                            isDark = isDark,
                            containerColor = RasidSemanticColors.oweBg(isDark),
                            textColor = RasidSemanticColors.oweText(isDark),
                            onClick = onRequestRollback,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            if (changes.isEmpty()) {
                EmptyStateCard(
                    icon = AppIcons.FileText,
                    title = "لا توجد فروقات مسجلة في هذه الدفعة",
                    isDark = isDark,
                )
            } else {
                MiuixSearchField(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    placeholder = "بحث بالاسم في سجلات الدفعة...",
                    isDark = isDark,
                )
                Text(
                    text = "السجلات المتأثرة (${filteredChanges.size})",
                    style = RasidTypography.sectionHeader,
                )
                if (filteredChanges.isEmpty()) {
                    EmptyStateCard(
                        icon = AppIcons.Search,
                        title = "لا توجد نتائج مطابقة للبحث",
                        isDark = isDark,
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(filteredChanges, key = { it.id }) { ch ->
                        val (label, textColor, bgColor) = when (ch.changeType) {
                            "INCREASED" -> Triple("▲ +${NormalizationUtils.formatAbsAmount(ch.deltaAmount)}", RasidSemanticColors.oweText(isDark), RasidSemanticColors.oweBg(isDark))
                            "DECREASED" -> Triple("▼ -${NormalizationUtils.formatAbsAmount(ch.deltaAmount)}", RasidSemanticColors.owedToText(isDark), RasidSemanticColors.owedToBg(isDark))
                            "PHONE_ADDED" -> Triple("أضيف رقم", RasidSemanticColors.owedToText(isDark), RasidSemanticColors.owedToBg(isDark))
                            "UPDATED" -> Triple("محدث", RasidSemanticColors.primary(isDark), RasidSemanticColors.primaryBg(isDark))
                            else -> Triple("جديد", RasidSemanticColors.primary(isDark), RasidSemanticColors.primaryBg(isDark))
                        }
                        AppCard(isDark = isDark, cornerRadius = DesignTokens.SubCardRadius) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(ch.customerName, style = RasidTypography.cardTitle, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    val sub = when (ch.changeType) {
                                        "INCREASED", "DECREASED", "UPDATED" ->
                                            "من ${NormalizationUtils.formatAbsAmount(ch.previousBalance)} إلى ${NormalizationUtils.formatAbsAmount(ch.newBalance)}"
                                        else -> "الرصيد: ${NormalizationUtils.formatAbsAmount(ch.newBalance)}"
                                    }
                                    Text(sub, style = RasidTypography.caption, color = RasidSemanticColors.textSecondary(isDark))
                                }
                                StatusPill(text = label, textColor = textColor, backgroundColor = bgColor)
                            }
                        }
                    }
                    }
                }
            }
        }
    }
}
