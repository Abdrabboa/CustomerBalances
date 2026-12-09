package com.rasid.balances.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rasid.balances.ui.components.AppCard
import com.rasid.balances.ui.components.AppIcons
import com.rasid.balances.ui.components.FintechSectionTitle
import com.rasid.balances.ui.components.FintechSquircleTile
import com.rasid.balances.ui.components.HeroObsidianCard
import com.rasid.balances.ui.theme.DesignTokens
import com.rasid.balances.ui.theme.RasidPalette
import com.rasid.balances.ui.theme.RasidSemanticColors
import com.rasid.balances.ui.theme.RasidTypography
import com.rasid.balances.ui.viewmodel.CustomerFilterTab
import com.rasid.balances.ui.viewmodel.CustomersStats
import com.rasid.balances.ui.viewmodel.MainViewModel
import com.rasid.balances.util.NormalizationUtils
import kotlin.math.abs

/**
 * Clean, distraction-free Home Screen ("الرئيسية"):
 * - Net Balance Wallet (single-currency isolated, zero inline indicator graphs/bars)
 * - Dual Portfolio Totals ("لنا" vs "لهم")
 * - Unique Quick Actions Bento Dock (zero duplicates of Bottom Nav tabs, zero notifications)
 */
@Composable
fun HomeScreen(
    viewModel: MainViewModel,
    isDark: Boolean,
    onAddCustomer: () -> Unit,
    onOpenCustomersTab: (CustomerFilterTab) -> Unit,
    onOpenAnalytics: () -> Unit,
    onOpenContactMatcher: () -> Unit,
    onOpenTestSend: () -> Unit,
    onOpenSendLogs: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val stats by viewModel.customerStats.collectAsState()
    val availableCurrencies by viewModel.availableCurrencies.collectAsState()
    val activeCurrency by viewModel.activeStatsCurrency.collectAsState()

    var hideAmounts by rememberSaveable { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = DesignTokens.ScreenMargin,
            end = DesignTokens.ScreenMargin,
            top = 8.dp,
            bottom = 112.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 1. Clean Obsidian Wallet Card (No inline sparkline/indicator bars, no duplicate buttons)
        item(key = "home_hero") {
            HomeHeroWalletCard(
                stats = stats,
                currency = activeCurrency,
                availableCurrencies = availableCurrencies,
                hideAmounts = hideAmounts,
                isDark = isDark,
                onToggleHide = { hideAmounts = !hideAmounts },
                onSelectCurrency = { next -> viewModel.setSelectedStatsCurrency(next) },
            )
        }

        // 2. Clean Split KPI Cards
        item(key = "home_dual_stats") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(DesignTokens.CardGap),
            ) {
                HomeSplitStatCard(
                    title = "عليهم (لنا)",
                    subtitle = "${stats.oweCount} عميل",
                    amountText = if (hideAmounts) "••••" else NormalizationUtils.formatAbsAmount(stats.totalReceivable),
                    icon = AppIcons.ArrowUpRight,
                    accentColor = RasidSemanticColors.oweText(isDark),
                    accentBg = RasidSemanticColors.oweBg(isDark),
                    isDark = isDark,
                    onClick = { onOpenCustomersTab(CustomerFilterTab.OWE) },
                    modifier = Modifier.weight(1f),
                )
                HomeSplitStatCard(
                    title = "لهم (علينا)",
                    subtitle = "${stats.owedToCount} عميل",
                    amountText = if (hideAmounts) "••••" else NormalizationUtils.formatAbsAmount(stats.totalPayable),
                    icon = AppIcons.ArrowDownLeft,
                    accentColor = RasidSemanticColors.owedToText(isDark),
                    accentBg = RasidSemanticColors.owedToBg(isDark),
                    isDark = isDark,
                    onClick = { onOpenCustomersTab(CustomerFilterTab.OWED_TO) },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // 3. Quick Actions Dock — ONLY unique shortcuts (no duplicates of Bottom Nav or Hero)
        item(key = "home_quick_actions") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FintechSectionTitle(title = "الإجراءات السريعة", isDark = isDark)

                AppCard(isDark = isDark, cornerRadius = DesignTokens.CardRadius) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FintechSquircleTile(
                                title = "عميل جديد",
                                icon = AppIcons.Plus,
                                tint = Color.White,
                                iconBg = RasidSemanticColors.primary(isDark),
                                isDark = isDark,
                                onClick = onAddCustomer,
                                modifier = Modifier.weight(1f),
                            )
                            FintechSquircleTile(
                                title = "الإحصائيات",
                                icon = AppIcons.PieChart,
                                tint = RasidSemanticColors.primary(isDark),
                                iconBg = RasidSemanticColors.primaryBg(isDark),
                                isDark = isDark,
                                onClick = onOpenAnalytics,
                                modifier = Modifier.weight(1f),
                            )
                            FintechSquircleTile(
                                title = "ربط الأرقام",
                                icon = AppIcons.Contacts,
                                tint = RasidSemanticColors.warningText(isDark),
                                iconBg = RasidSemanticColors.warningBg(isDark),
                                isDark = isDark,
                                badgeCount = stats.missingPhoneCount,
                                onClick = onOpenContactMatcher,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FintechSquircleTile(
                                title = "الأرشيف",
                                icon = AppIcons.Archive,
                                tint = RasidSemanticColors.textSecondary(isDark),
                                iconBg = RasidSemanticColors.subSurface(isDark),
                                isDark = isDark,
                                badgeCount = stats.archivedCount,
                                onClick = { onOpenCustomersTab(CustomerFilterTab.ARCHIVED) },
                                modifier = Modifier.weight(1f),
                            )
                            FintechSquircleTile(
                                title = "إرسال تجريبي",
                                icon = AppIcons.FlaskTest,
                                tint = RasidSemanticColors.primary(isDark),
                                iconBg = RasidSemanticColors.primaryBg(isDark),
                                isDark = isDark,
                                onClick = onOpenTestSend,
                                modifier = Modifier.weight(1f),
                            )
                            FintechSquircleTile(
                                title = "سجل الإرسال",
                                icon = AppIcons.History,
                                tint = RasidSemanticColors.whatsAppGreen,
                                iconBg = RasidSemanticColors.whatsAppBg(isDark),
                                isDark = isDark,
                                onClick = onOpenSendLogs,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeHeroWalletCard(
    stats: CustomersStats,
    currency: String,
    availableCurrencies: List<String>,
    hideAmounts: Boolean,
    isDark: Boolean,
    onToggleHide: () -> Unit,
    onSelectCurrency: (String) -> Unit,
) {
    val netPositive = stats.netBalance >= -0.004
    val isZero = abs(stats.netBalance) < 0.005

    HeroObsidianCard(isDark = isDark) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "صافي الرصيد",
                    style = RasidTypography.caption,
                    color = Color.White.copy(alpha = 0.78f),
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (availableCurrencies.size > 1) {
                        val nextIdx = (availableCurrencies.indexOf(currency) + 1) % availableCurrencies.size
                        Row(
                            modifier = Modifier
                                .defaultMinSize(minHeight = 36.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Color.White.copy(alpha = 0.16f))
                                .border(0.75.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(50))
                                .clickable(role = Role.Button) {
                                    onSelectCurrency(availableCurrencies[nextIdx])
                                }
                                .padding(horizontal = 11.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = currency,
                                style = RasidTypography.badge,
                                color = Color.White,
                            )
                            Icon(
                                imageVector = AppIcons.Swap,
                                contentDescription = "تبديل العملة",
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(12.dp),
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.13f))
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = "${stats.currencyCustomerCount} عميل",
                            style = RasidTypography.badge,
                            color = Color.White,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.13f))
                            .clickable(role = Role.Button, onClick = onToggleHide),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (hideAmounts) AppIcons.EyeOff else AppIcons.Eye,
                            contentDescription = "إخفاء الأرقام",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (hideAmounts) "••••••" else "${NormalizationUtils.formatAbsAmount(stats.netBalance)} $currency",
                    style = RasidTypography.heroAmount,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                val badgeText = when {
                    isZero -> "متوازن"
                    netPositive -> "مستحق لنا ↑"
                    else -> "مستحق علينا ↓"
                }
                val badgeTint = when {
                    isZero -> Color.White.copy(alpha = 0.85f)
                    netPositive -> RasidPalette.DebitDark
                    else -> RasidPalette.CreditDark
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(badgeTint.copy(alpha = 0.18f))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(text = badgeText, style = RasidTypography.badge, color = badgeTint)
                }
            }
        }
    }
}

@Composable
private fun HomeSplitStatCard(
    title: String,
    subtitle: String,
    amountText: String,
    icon: ImageVector,
    accentColor: Color,
    accentBg: Color,
    isDark: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AppCard(isDark = isDark, modifier = modifier, onClick = onClick) {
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
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(accentBg),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(imageVector = icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(16.dp))
                }
                Text(text = subtitle, style = RasidTypography.badge, color = RasidSemanticColors.textSecondary(isDark))
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = RasidTypography.caption,
                    color = RasidSemanticColors.textSecondary(isDark),
                    maxLines = 1,
                )
                Text(
                    text = amountText,
                    style = RasidTypography.kpiAmount,
                    color = accentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
