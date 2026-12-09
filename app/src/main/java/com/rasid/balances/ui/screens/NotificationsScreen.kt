package com.rasid.balances.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import com.rasid.balances.data.local.CustomerEntity
import com.rasid.balances.data.local.SendLogEntity
import com.rasid.balances.data.prefs.AppSettings
import com.rasid.balances.ui.components.AppCard
import com.rasid.balances.ui.components.AppIcons
import com.rasid.balances.ui.components.CustomerAvatar
import com.rasid.balances.ui.components.EmptyStateCard
import com.rasid.balances.ui.components.FintechDivider
import com.rasid.balances.ui.components.FintechInlineTextButton
import com.rasid.balances.ui.components.FintechSectionTitle
import com.rasid.balances.ui.components.HeaderCircleIconButton
import com.rasid.balances.ui.components.HeroObsidianCard
import com.rasid.balances.ui.components.LtrPhoneText
import com.rasid.balances.ui.components.StackedMiniAvatars
import com.rasid.balances.ui.components.StatusPill
import com.rasid.balances.ui.theme.DesignTokens
import com.rasid.balances.ui.theme.RasidPalette
import com.rasid.balances.ui.theme.RasidSemanticColors
import com.rasid.balances.ui.theme.RasidTypography
import com.rasid.balances.ui.viewmodel.CustomersStats
import com.rasid.balances.util.NormalizationUtils
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Full-page Notifications & Alerts screen launched from the Customers tab top bell button.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NotificationsScreen(
    allCustomers: List<CustomerEntity>,
    stats: CustomersStats,
    settings: AppSettings,
    sendLogs: List<SendLogEntity>,
    isDark: Boolean,
    onBack: () -> Unit,
    onOpenCustomerDetail: (Long) -> Unit,
    onQuickMessageCustomer: (CustomerEntity) -> Unit,
    onConfirmPhone: (Long) -> Unit,
    onRevertPhone: (Long) -> Unit,
    onOpenContactMatcher: () -> Unit,
    onOpenOverdueFilter: () -> Unit,
    onOpenNoPhoneFilter: () -> Unit,
    onOpenBackupSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeCustomers = remember(allCustomers) { allCustomers.filter { !it.isArchived } }
    val pendingPhones = remember(activeCustomers) { activeCustomers.filter { it.pendingPhoneConfirmation } }
    val recentFailures = remember(sendLogs, settings.defaultCountryCode) {
        sendLogs
            .groupBy { log ->
                if (log.customerId > 0L) {
                    "id:${log.customerId}"
                } else {
                    "ph:${NormalizationUtils.normalizePhone(log.phone, settings.defaultCountryCode).ifEmpty { log.customerName }}"
                }
            }
            .values
            .mapNotNull { group -> group.maxByOrNull { it.timestamp } }
            .filter { it.status == "FAILED" }
            .sortedByDescending { it.timestamp }
            .take(6)
    }
    val backupDue = stats.totalCount >= 5 && settings.isBackupReminderDue()
    val activeCurrency = stats.currency.ifBlank { settings.defaultCurrency }
    val timeFmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.US) }

    val totalAlerts = listOf(
        stats.overdueCount > 0,
        pendingPhones.isNotEmpty(),
        stats.missingPhoneCount > 0,
        backupDue,
        recentFailures.isNotEmpty(),
    ).count { it }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(RasidSemanticColors.canvasBg(isDark))
            .navigationBarsPadding(),
    ) {
        // Dedicated Screen Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = DesignTokens.ScreenMargin, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f),
            ) {
                HeaderCircleIconButton(
                    icon = AppIcons.ChevronLeft,
                    contentDescription = "رجوع",
                    isDark = isDark,
                    onClick = onBack,
                )
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = "الإشعارات والتنبيهات",
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Black,
                        color = RasidSemanticColors.textPrimary(isDark),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (totalAlerts > 0) "$totalAlerts فئات تتطلب المراجعة" else "كل السجلات منتظمة",
                        style = RasidTypography.caption,
                        color = RasidSemanticColors.textSecondary(isDark),
                    )
                }
            }
            StatusPill(
                text = "$totalAlerts نشط",
                textColor = if (totalAlerts > 0) RasidSemanticColors.warningText(isDark) else RasidSemanticColors.owedToText(isDark),
                backgroundColor = if (totalAlerts > 0) RasidSemanticColors.warningBg(isDark) else RasidSemanticColors.owedToBg(isDark),
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = DesignTokens.ScreenMargin,
                end = DesignTokens.ScreenMargin,
                top = 4.dp,
                bottom = 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "notif_summary_hero") {
                HeroObsidianCard(isDark = isDark) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "مركز متابعة التنبيهات",
                                style = RasidTypography.cardTitle,
                                fontSize = 16.5.sp,
                                color = Color.White,
                            )
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = AppIcons.Bell,
                                    contentDescription = null,
                                    tint = if (totalAlerts > 0) RasidPalette.WarningDark else RasidPalette.CreditDark,
                                    modifier = Modifier.size(17.dp),
                                )
                            }
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            StatusPill(
                                text = "متأخرات: ${stats.overdueCount}",
                                textColor = if (stats.overdueCount > 0) RasidPalette.DebitDark else Color.White.copy(alpha = 0.8f),
                                backgroundColor = Color.White.copy(alpha = 0.12f),
                            )
                            StatusPill(
                                text = "أرقام جديدة: ${pendingPhones.size}",
                                textColor = if (pendingPhones.isNotEmpty()) RasidPalette.WarningDark else Color.White.copy(alpha = 0.8f),
                                backgroundColor = Color.White.copy(alpha = 0.12f),
                            )
                            StatusPill(
                                text = "بدون رقم: ${stats.missingPhoneCount}",
                                textColor = if (stats.missingPhoneCount > 0) RasidPalette.PrimaryDark else Color.White.copy(alpha = 0.8f),
                                backgroundColor = Color.White.copy(alpha = 0.12f),
                            )
                        }
                    }
                }
            }

            if (totalAlerts == 0) {
                item(key = "all_clear") {
                    EmptyStateCard(
                        icon = AppIcons.CheckCircle,
                        title = "لا توجد تنبيهات نشطة",
                        isDark = isDark,
                    )
                }
            }

            if (stats.overdueCount > 0) {
                item(key = "overdue_title") {
                    FintechSectionTitle(
                        title = "مستحقات متأخرة ومرتفعة (${stats.overdueCount})",
                        isDark = isDark,
                        actionText = "عرض الكل",
                        onActionClick = onOpenOverdueFilter,
                    )
                }
                item(key = "overdue_summary_banner") {
                    val hasExplicitArrears = stats.arrearsTotalAmount > 0.004
                    val accent = if (hasExplicitArrears) RasidSemanticColors.oweText(isDark) else RasidSemanticColors.warningText(isDark)
                    val accentBg = if (hasExplicitArrears) RasidSemanticColors.oweBg(isDark) else RasidSemanticColors.warningBg(isDark)
                    val summaryAmount = NormalizationUtils.formatAbsAmount(
                        if (hasExplicitArrears) stats.arrearsTotalAmount else stats.overdueTotalAmount,
                    )
                    AppCard(
                        isDark = isDark,
                        borderColor = accent.copy(alpha = 0.25f),
                        onClick = onOpenOverdueFilter,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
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
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(accentBg),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = AppIcons.AlertTriangle,
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(19.dp),
                                    )
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "${stats.overdueCount} عملاء لديهم مستحقات متأخرة",
                                        style = RasidTypography.cardTitle,
                                        fontSize = 14.sp,
                                    )
                                    Text(
                                        text = if (hasExplicitArrears) {
                                            "متأخرات $summaryAmount $activeCurrency"
                                        } else {
                                            "$summaryAmount $activeCurrency تتجاوز ${NormalizationUtils.formatAbsAmount(settings.overdueAlertThreshold)}"
                                        },
                                        style = RasidTypography.caption,
                                        color = accent,
                                    )
                                }
                            }
                            if (stats.topOverdueCustomers.isNotEmpty()) {
                                StackedMiniAvatars(
                                    names = stats.topOverdueCustomers.map { it.name },
                                    isDark = isDark,
                                )
                            }
                        }
                    }
                }
                items(stats.topOverdueCustomers, key = { "od_${it.id}" }) { cust ->
                    AppCard(
                        isDark = isDark,
                        onClick = { onOpenCustomerDetail(cust.id) },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CustomerAvatar(name = cust.name, balance = cust.balance, isDark = isDark)
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = cust.name,
                                    style = RasidTypography.cardTitle,
                                    fontSize = 14.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = if (cust.arrearsAmount > 0.004) {
                                        "متأخرات: ${NormalizationUtils.formatAbsAmount(cust.arrearsAmount)} ${cust.currency}"
                                    } else {
                                        "الرصيد: ${NormalizationUtils.formatAbsAmount(cust.balance)} ${cust.currency}"
                                    },
                                    style = RasidTypography.caption,
                                    color = RasidSemanticColors.oweText(isDark),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (cust.phone.isNotEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(RasidSemanticColors.whatsAppBg(isDark))
                                        .semantics { role = Role.Button }
                                        .clickable { onQuickMessageCustomer(cust) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Send,
                                        contentDescription = "تذكير سريع",
                                        tint = RasidSemanticColors.whatsAppGreen,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (pendingPhones.isNotEmpty()) {
                item(key = "pending_phones_title") {
                    FintechSectionTitle(
                        title = "أرقام هواتف بانتظار التأكيد (${pendingPhones.size})",
                        isDark = isDark,
                    )
                }
                items(pendingPhones, key = { "pp_${it.id}" }) { cust ->
                    AppCard(
                        isDark = isDark,
                        onClick = { onOpenCustomerDetail(cust.id) },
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
                                    text = cust.name,
                                    style = RasidTypography.cardTitle,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                LtrPhoneText(phone = cust.phone, color = RasidSemanticColors.primary(isDark), fontSizeSp = 12.5f)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = if (cust.previousPhone.isNotBlank()) "السابق: ${cust.previousPhone}" else "أُضيف من المطابقة",
                                    style = RasidTypography.caption,
                                    color = RasidSemanticColors.textSecondary(isDark),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (cust.previousPhone.isNotBlank()) {
                                        FintechInlineTextButton(
                                            text = "استرجاع",
                                            color = RasidSemanticColors.oweText(isDark),
                                            onClick = { onRevertPhone(cust.id) },
                                        )
                                    }
                                    FintechInlineTextButton(
                                        text = "تأكيد ✓",
                                        color = RasidSemanticColors.owedToText(isDark),
                                        onClick = { onConfirmPhone(cust.id) },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (stats.missingPhoneCount > 0 || backupDue) {
                item(key = "system_reminders_title") {
                    FintechSectionTitle(title = "تنبيهات البيانات والحفظ", isDark = isDark)
                }
                item(key = "system_reminders_card") {
                    AppCard(isDark = isDark) {
                        if (stats.missingPhoneCount > 0) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(onClick = onOpenContactMatcher)
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(RasidSemanticColors.primaryBg(isDark)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.Contacts,
                                            contentDescription = null,
                                            tint = RasidSemanticColors.primary(isDark),
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${stats.missingPhoneCount} عميل بدون رقم هاتف", style = RasidTypography.cardTitle, fontSize = 14.sp)
                                        Text("مطابقة من جهات الاتصال أو عرضهم", style = RasidTypography.caption, color = RasidSemanticColors.textSecondary(isDark))
                                    }
                                }
                                StatusPill(
                                    text = "مطابقة",
                                    textColor = RasidSemanticColors.primary(isDark),
                                    backgroundColor = RasidSemanticColors.primaryBg(isDark),
                                )
                            }
                        }
                        if (stats.missingPhoneCount > 0 && backupDue) {
                            FintechDivider(isDark = isDark)
                        }
                        if (backupDue) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(onClick = onOpenBackupSettings)
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(RasidSemanticColors.warningBg(isDark)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.ShieldCheck,
                                            contentDescription = null,
                                            tint = RasidSemanticColors.warningText(isDark),
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (settings.lastBackupAt <= 0L) "لم تُنشأ نسخة احتياطية" else "حان موعد النسخ الاحتياطي",
                                            style = RasidTypography.cardTitle,
                                            fontSize = 14.sp,
                                        )
                                        Text("تصدير نسخة مشفرة بسهولة", style = RasidTypography.caption, color = RasidSemanticColors.textSecondary(isDark))
                                    }
                                }
                                StatusPill(
                                    text = "نسخ الآن",
                                    textColor = RasidSemanticColors.warningText(isDark),
                                    backgroundColor = RasidSemanticColors.warningBg(isDark),
                                )
                            }
                        }
                        if (stats.missingPhoneCount > 0) {
                            FintechDivider(isDark = isDark)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(onClick = onOpenNoPhoneFilter)
                                    .padding(horizontal = 14.dp, vertical = 11.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("عرض العملاء بدون رقم", style = RasidTypography.badge, color = RasidSemanticColors.primary(isDark))
                                Icon(AppIcons.ChevronLeft, contentDescription = null, tint = RasidSemanticColors.primary(isDark), modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }

            if (recentFailures.isNotEmpty()) {
                item(key = "failed_logs_title") {
                    FintechSectionTitle(title = "تنبيهات تعذر الإرسال الأخيرة", isDark = isDark)
                }
                items(recentFailures, key = { "fl_${it.id}" }) { log ->
                    AppCard(
                        isDark = isDark,
                        onClick = { onOpenCustomerDetail(log.customerId) },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(log.customerName, style = RasidTypography.cardTitle, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = log.errorReason ?: "تعذر الإرسال",
                                    style = RasidTypography.caption,
                                    color = RasidSemanticColors.oweText(isDark),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(timeFmt.format(Date(log.timestamp)), style = RasidTypography.badge, color = RasidSemanticColors.textMuted(isDark))
                        }
                    }
                }
            }
        }
    }
}
