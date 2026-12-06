package com.rasid.balances.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rasid.balances.ui.components.AppIcons
import com.rasid.balances.ui.theme.DesignTokens
import com.rasid.balances.ui.theme.RasidSemanticColors
import com.rasid.balances.ui.viewmodel.MainViewModel
import com.rasid.balances.util.NormalizationUtils
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text

/**
 * الرئيسية: first screen. Stats, alerts and quick actions in one place.
 * Terms used everywhere: "عليهم" (customers owe the store) and "لهم" (the store owes customers).
 */
@Composable
fun HomeScreen(
    viewModel: MainViewModel,
    isDark: Boolean,
    onNewCustomer: () -> Unit,
    onOpenCustomers: () -> Unit,
    onOpenOverdue: () -> Unit,
    onOpenCustomer: (Long) -> Unit,
    onImport: () -> Unit,
    onMessaging: () -> Unit,
    onAnalytics: () -> Unit,
    onMatchPhones: () -> Unit,
    onArchived: () -> Unit,
    onSettings: () -> Unit,
) {
    val stats by viewModel.customerStats.collectAsState()
    val allCustomers by viewModel.allCustomers.collectAsState()
    val topOwing = remember(allCustomers) {
        allCustomers.filter { !it.isArchived && it.balance > 0.004 }.sortedByDescending { it.balance }.take(5)
    }
    val topOwed = remember(allCustomers) {
        allCustomers.filter { !it.isArchived && it.balance < -0.004 }.sortedBy { it.balance }.take(3)
    }
    val settings by viewModel.settings.collectAsState()
    val currency = settings.defaultCurrency
    val primary = RasidSemanticColors.primary(isDark)
    val oweColor = RasidSemanticColors.oweText(isDark)
    val owedColor = RasidSemanticColors.owedToText(isDark)
    val net = stats.netBalance
    val netLabel = when {
        net > 0.004 -> "صافي عليهم"
        net < -0.004 -> "صافي لهم"
        else -> "الحسابات متوازنة"
    }
    val netColor = when {
        net > 0.004 -> oweColor
        net < -0.004 -> owedColor
        else -> RasidSemanticColors.textSecondary(isDark)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = DesignTokens.ScreenMargin)
            .padding(top = 8.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.SectionGap),
    ) {
        // Hero card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF2A2E35), Color(0xFF3A404A)),
                    ),
                )
                .padding(20.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(
                    text = settings.companyName.ifEmpty { "أهلاً بك" },
                    fontSize = 14.sp,
                    color = Color.White.copy(alpha = 0.85f),
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = netLabel,
                    fontSize = 14.sp,
                    color = Color.White.copy(alpha = 0.85f),
                )
                Text(
                    text = "${NormalizationUtils.formatAbsAmount(net)} $currency",
                    fontSize = 32.sp,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HeroSide(
                        modifier = Modifier.weight(1f),
                        title = "عليهم (${stats.oweCount})",
                        amount = "${NormalizationUtils.formatAbsAmount(stats.totalReceivable)} $currency",
                    )
                    HeroSide(
                        modifier = Modifier.weight(1f),
                        title = "لهم (${stats.owedToCount})",
                        amount = "${NormalizationUtils.formatAbsAmount(stats.totalPayable)} $currency",
                    )
                }
            }
        }

        // Stats row
        Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.CardGap)) {
            StatBox(Modifier.weight(1f), "${stats.totalCount}", "العملاء", primary, isDark, onOpenCustomers)
            StatBox(Modifier.weight(1f), "${stats.overdueCount}", "متأخرون", RasidSemanticColors.warningText(isDark), isDark, onOpenOverdue)
            StatBox(Modifier.weight(1f), "${stats.missingPhoneCount}", "بدون رقم", RasidSemanticColors.textSecondary(isDark), isDark, onMatchPhones)
        }

        // Alerts
        val hasAlerts = stats.overdueCount > 0 || stats.missingPhoneCount > 0 || stats.pendingPhoneConfirmCount > 0
        if (hasAlerts) {
            Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.CardGap)) {
                SectionTitle("التنبيهات", isDark)
                if (stats.overdueCount > 0) {
                    AlertRow(
                        icon = AppIcons.AlertTriangle,
                        text = "${stats.overdueCount} عميل تجاوز حد الدين",
                        tint = RasidSemanticColors.warningText(isDark),
                        bg = RasidSemanticColors.warningBg(isDark),
                        onClick = onOpenOverdue,
                    )
                }
                if (stats.missingPhoneCount > 0) {
                    AlertRow(
                        icon = AppIcons.Phone,
                        text = "${stats.missingPhoneCount} عميل بدون رقم هاتف",
                        tint = primary,
                        bg = RasidSemanticColors.primaryBg(isDark),
                        onClick = onMatchPhones,
                    )
                }
                if (stats.pendingPhoneConfirmCount > 0) {
                    AlertRow(
                        icon = AppIcons.Info,
                        text = "${stats.pendingPhoneConfirmCount} رقم يحتاج تأكيد",
                        tint = primary,
                        bg = RasidSemanticColors.primaryBg(isDark),
                        onClick = onOpenCustomers,
                    )
                }
            }
        }

        // Top balances
        if (topOwing.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.CardGap)) {
                SectionTitle("أعلى الأرصدة عليهم", isDark)
                topOwing.forEach { c ->
                    BalanceRow(c.name, "${NormalizationUtils.formatAbsAmount(c.balance)} ${c.currency}", oweColor, isDark) { onOpenCustomer(c.id) }
                }
            }
        }
        if (topOwed.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.CardGap)) {
                SectionTitle("أعلى الأرصدة لهم", isDark)
                topOwed.forEach { c ->
                    BalanceRow(c.name, "${NormalizationUtils.formatAbsAmount(c.balance)} ${c.currency}", owedColor, isDark) { onOpenCustomer(c.id) }
                }
            }
        }

        // Quick actions
        Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.CardGap)) {
            SectionTitle("إجراءات سريعة", isDark)
            Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.CardGap)) {
                ActionTile(Modifier.weight(1f), "عميل جديد", AppIcons.Plus, primary, isDark, onNewCustomer)
                ActionTile(Modifier.weight(1f), "الإحصائيات", AppIcons.TrendingUp, primary, isDark, onAnalytics)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.CardGap)) {
                ActionTile(Modifier.weight(1f), "استيراد ملف", AppIcons.Upload, primary, isDark, onImport)
                ActionTile(Modifier.weight(1f), "إرسال رسائل", AppIcons.Send, primary, isDark, onMessaging)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.CardGap)) {
                ActionTile(Modifier.weight(1f), "مطابقة الأرقام", AppIcons.Contacts, primary, isDark, onMatchPhones)
                ActionTile(Modifier.weight(1f), "المؤرشفون (${stats.archivedCount})", AppIcons.Archive, RasidSemanticColors.textSecondary(isDark), isDark, onArchived)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.CardGap)) {
                ActionTile(Modifier.weight(1f), "كل العملاء", AppIcons.Users, primary, isDark, onOpenCustomers)
                ActionTile(Modifier.weight(1f), "الإعدادات", AppIcons.SlidersHorizontal, RasidSemanticColors.textSecondary(isDark), isDark, onSettings)
            }
        }
    }
}

@Composable
private fun BalanceRow(name: String, amount: String, tint: Color, isDark: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(DesignTokens.SubCardRadius)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(RasidSemanticColors.cardSurface(isDark))
            .border(BorderStroke(0.8.dp, RasidSemanticColors.border(isDark)), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = name, fontSize = 14.sp, color = RasidSemanticColors.textPrimary(isDark), maxLines = 1, modifier = Modifier.weight(1f))
        Text(text = amount, fontSize = 14.sp, color = tint, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun HeroSide(modifier: Modifier, title: String, amount: String) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.16f))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(text = title, fontSize = 13.sp, color = Color.White.copy(alpha = 0.9f))
        Text(text = amount, fontSize = 16.sp, color = Color.White, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun StatBox(
    modifier: Modifier,
    value: String,
    label: String,
    tint: Color,
    isDark: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(DesignTokens.SubCardRadius)
    Column(
        modifier = modifier
            .clip(shape)
            .background(RasidSemanticColors.cardSurface(isDark))
            .border(BorderStroke(0.8.dp, RasidSemanticColors.border(isDark)), shape)
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(text = value, fontSize = 22.sp, color = tint, fontWeight = FontWeight.Bold)
        Text(text = label, fontSize = 13.sp, color = RasidSemanticColors.textSecondary(isDark))
    }
}

@Composable
private fun SectionTitle(text: String, isDark: Boolean) {
    Text(
        text = text,
        fontSize = 16.sp,
        fontWeight = FontWeight.Bold,
        color = RasidSemanticColors.textPrimary(isDark),
    )
}

@Composable
private fun AlertRow(
    icon: ImageVector,
    text: String,
    tint: Color,
    bg: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DesignTokens.SubCardRadius))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        Text(text = text, fontSize = 14.sp, color = tint, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ActionTile(
    modifier: Modifier,
    title: String,
    icon: ImageVector,
    tint: Color,
    isDark: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(DesignTokens.CardRadius)
    Row(
        modifier = modifier
            .clip(shape)
            .background(RasidSemanticColors.cardSurface(isDark))
            .border(BorderStroke(0.8.dp, RasidSemanticColors.border(isDark)), shape)
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(tint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        }
        Text(
            text = title,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = RasidSemanticColors.textPrimary(isDark),
            maxLines = 2,
        )
    }
}
