package com.rasid.balances.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rasid.balances.BuildConfig
import com.rasid.balances.ui.theme.DesignTokens
import com.rasid.balances.ui.theme.RasidPalette
import com.rasid.balances.ui.theme.RasidSemanticColors
import com.rasid.balances.ui.theme.RasidTypography
import com.rasid.balances.ui.viewmodel.AppUpdatePhase
import com.rasid.balances.ui.viewmodel.AppUpdateUiState
import java.util.Locale

@Composable
fun AppUpdateDialog(
    state: AppUpdateUiState,
    isDark: Boolean,
    onStartDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstallNow: () -> Unit,
    onOpenInstallPermission: () -> Unit,
    onIgnoreVersion: () -> Unit,
    onDismiss: () -> Unit,
) {
    val info = state.info
    val title = when (state.phase) {
        AppUpdatePhase.DOWNLOADING -> "جاري تنزيل التحديث..."
        AppUpdatePhase.READY_TO_INSTALL -> "التحديث جاهز للتثبيت"
        AppUpdatePhase.ERROR -> "تعذر إكمال التحديث"
        else -> "يتوفر تحديث جديد لتطبيق حوّل"
    }

    val isDownloading = state.phase == AppUpdatePhase.DOWNLOADING
    val canDismiss = !isDownloading && info?.mandatory != true

    FintechDialog(
        show = state.showDialog && (info != null || state.phase == AppUpdatePhase.ERROR),
        title = title,
        summary = info?.let {
            "الإصدار ${it.versionName} • المثبت حالياً ${BuildConfig.VERSION_NAME}"
        },
        isDark = isDark,
        onDismissRequest = {
            if (canDismiss) onDismiss()
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (info != null) {
                HeroObsidianCard(isDark = isDark) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "الإصدار v${info.versionName}",
                                style = RasidTypography.cardTitle,
                                fontSize = 16.sp,
                                color = Color.White,
                            )
                            val sizeLabel = formatUpdateSize(
                                if (state.totalBytes > 0L) state.totalBytes else info.sizeBytes,
                            )
                            if (sizeLabel.isNotEmpty()) {
                                StatusPill(
                                    text = sizeLabel,
                                    textColor = RasidPalette.CreditDark,
                                    backgroundColor = RasidPalette.CreditDark.copy(alpha = 0.18f),
                                )
                            }
                        }
                        if (info.mandatory) {
                            StatusPill(
                                text = "تحديث مهم وموصى به",
                                textColor = RasidPalette.WarningDark,
                                backgroundColor = RasidPalette.WarningDark.copy(alpha = 0.2f),
                            )
                        }
                    }
                }

                AppCard(
                    isDark = isDark,
                    cornerRadius = DesignTokens.SubCardRadius,
                    containerColor = RasidSemanticColors.subSurface(isDark),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 150.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "ما الجديد في هذا الإصدار",
                            style = RasidTypography.badge,
                            color = RasidSemanticColors.primary(isDark),
                        )
                        Text(
                            text = info.changelog,
                            style = RasidTypography.caption,
                            color = RasidSemanticColors.textPrimary(isDark),
                        )
                    }
                }
            }

            if (isDownloading) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (state.downloadPercent in 0..100 && state.totalBytes > 0L) {
                        LinearProgressIndicator(
                            progress = { (state.downloadPercent / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(50)),
                            color = RasidSemanticColors.primary(isDark),
                            trackColor = RasidSemanticColors.subSurface(isDark),
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(50)),
                            color = RasidSemanticColors.primary(isDark),
                            trackColor = RasidSemanticColors.subSurface(isDark),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = if (state.totalBytes > 0L) {
                                "${formatUpdateSize(state.downloadedBytes)} / ${formatUpdateSize(state.totalBytes)}"
                            } else {
                                formatUpdateSize(state.downloadedBytes)
                            },
                            style = RasidTypography.badge,
                            color = RasidSemanticColors.textSecondary(isDark),
                        )
                        if (state.downloadPercent in 0..100) {
                            Text(
                                text = "${state.downloadPercent}%",
                                style = RasidTypography.badge,
                                color = RasidSemanticColors.primary(isDark),
                            )
                        }
                    }
                }
            }

            if (state.phase == AppUpdatePhase.READY_TO_INSTALL && state.needsUnknownSourcesPermission) {
                AppCard(
                    isDark = isDark,
                    cornerRadius = DesignTokens.SubCardRadius,
                    containerColor = RasidSemanticColors.warningBg(isDark),
                    borderColor = RasidSemanticColors.warningText(isDark).copy(alpha = 0.35f),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(11.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "يلزم السماح بتثبيت التحديثات من التطبيق",
                            style = RasidTypography.badge,
                            fontWeight = FontWeight.Bold,
                            color = RasidSemanticColors.warningText(isDark),
                        )
                        Text(
                            text = "افتح الإعدادات وفعّل خيار السماح لهذا المصدر، ثم عُد لإكمال التثبيت تلقائياً.",
                            style = RasidTypography.caption,
                            color = RasidSemanticColors.textPrimary(isDark),
                        )
                    }
                }
            }

            if (state.phase == AppUpdatePhase.READY_TO_INSTALL && !state.signatureMatchesCurrent) {
                AppCard(
                    isDark = isDark,
                    cornerRadius = DesignTokens.SubCardRadius,
                    containerColor = RasidSemanticColors.warningBg(isDark),
                ) {
                    Text(
                        text = "تنبيه التوقيع: هذه النسخة موقّعة بمفتاح جديد يختلف عن النسخة التجريبية المثبتة. إذا رفض النظام التثبيت، خذ نسخة احتياطية واحذف النسخة القديمة ثم ثبّت الجديدة.",
                        style = RasidTypography.caption,
                        color = RasidSemanticColors.warningText(isDark),
                        modifier = Modifier.padding(11.dp),
                    )
                }
            }

            if (state.phase == AppUpdatePhase.ERROR && !state.errorMessage.isNullOrBlank()) {
                AppCard(
                    isDark = isDark,
                    cornerRadius = DesignTokens.SubCardRadius,
                    containerColor = RasidSemanticColors.oweBg(isDark),
                ) {
                    Text(
                        text = state.errorMessage,
                        style = RasidTypography.caption,
                        color = RasidSemanticColors.oweText(isDark),
                        modifier = Modifier.padding(11.dp),
                    )
                }
            }

            // Friendly Google Play Protect sideload install guide
            if (state.phase == AppUpdatePhase.AVAILABLE || state.phase == AppUpdatePhase.READY_TO_INSTALL) {
                Text(
                    text = "ملاحظة Play Protect: عند ظهور رسالة الحماية لأول مرة، اضغط «فحص التطبيق» (أو «مزيد من التفاصيل ← التثبيت على أي حال»).",
                    style = RasidTypography.badge,
                    color = RasidSemanticColors.textSecondary(isDark),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(RasidSemanticColors.primaryBg(isDark))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            when (state.phase) {
                AppUpdatePhase.AVAILABLE -> {
                    PrimaryActionButton(
                        text = "تحديث الآن",
                        onClick = onStartDownload,
                    )
                    if (info?.mandatory != true) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SecondaryActionButton(
                                text = "لاحقاً",
                                isDark = isDark,
                                onClick = onDismiss,
                                modifier = Modifier.weight(1f),
                            )
                            SecondaryActionButton(
                                text = "تجاهل الإصدار",
                                isDark = isDark,
                                onClick = onIgnoreVersion,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
                AppUpdatePhase.DOWNLOADING -> {
                    SecondaryActionButton(
                        text = "إلغاء التنزيل",
                        isDark = isDark,
                        containerColor = RasidSemanticColors.oweBg(isDark),
                        textColor = RasidSemanticColors.oweText(isDark),
                        onClick = onCancelDownload,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                AppUpdatePhase.READY_TO_INSTALL -> {
                    if (state.needsUnknownSourcesPermission) {
                        PrimaryActionButton(
                            text = "فتح إذن التثبيت",
                            onClick = onOpenInstallPermission,
                        )
                    } else {
                        PrimaryActionButton(
                            text = "تثبيت التحديث الآن",
                            onClick = onInstallNow,
                        )
                    }
                    if (info?.mandatory != true) {
                        SecondaryActionButton(
                            text = "إغلاق",
                            isDark = isDark,
                            onClick = onDismiss,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                AppUpdatePhase.ERROR -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SecondaryActionButton(
                            text = "إغلاق",
                            isDark = isDark,
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f),
                        )
                        if (info != null) {
                            SecondaryActionButton(
                                text = "إعادة المحاولة",
                                isDark = isDark,
                                containerColor = RasidSemanticColors.primary(isDark),
                                textColor = Color.White,
                                onClick = onStartDownload,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
                else -> {
                    SecondaryActionButton(
                        text = "إغلاق",
                        isDark = isDark,
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

private fun formatUpdateSize(bytes: Long): String {
    if (bytes <= 0L) return ""
    val mb = bytes.toDouble() / (1024.0 * 1024.0)
    return if (mb >= 1.0) {
        String.format(Locale.US, "%.1f م.ب", mb)
    } else {
        "${(bytes / 1024L).coerceAtLeast(1L)} ك.ب"
    }
}
