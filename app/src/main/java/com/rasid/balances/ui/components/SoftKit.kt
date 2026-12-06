package com.rasid.balances.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rasid.balances.ui.theme.RasidSemanticColors
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text

/** Dark hero card used at the top of Messaging, Import and Settings. */
@Composable
fun HeroCard(
    label: String,
    value: String,
    sub: String,
    modifier: Modifier = Modifier,
    pill: String? = null,
    progress: Float? = null,
) {
    val shape = RoundedCornerShape(28.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .shadow(8.dp, shape, ambientColor = Color(0x33000000), spotColor = Color(0x33000000))
            .clip(shape)
            .background(Color(0xFF23262C))
            .padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = label, fontSize = 14.sp, color = Color.White.copy(alpha = 0.7f))
            if (pill != null) {
                Text(
                    text = pill,
                    fontSize = 13.sp,
                    color = Color.White,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.14f))
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                )
            }
        }
        Text(text = value, fontSize = 32.sp, color = Color.White, fontWeight = FontWeight.Bold)
        if (progress != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.16f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress.coerceIn(0f, 1f))
                        .height(7.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.White),
                )
            }
        }
        Text(text = sub, fontSize = 13.sp, color = Color.White.copy(alpha = 0.6f))
    }
}

private fun iconForTitle(title: String): ImageVector = when {
    title.contains("اسم") -> AppIcons.Edit
    title.contains("العملة") -> AppIcons.Wallet
    title.contains("رمز") -> AppIcons.Phone
    title.contains("حد ") -> AppIcons.AlertTriangle
    title.contains("قوالب") -> AppIcons.FileText
    title.contains("اختبار") && title.contains("إرسال") -> AppIcons.FlaskTest
    title.contains("استعادة") -> AppIcons.ArchiveRestore
    title.contains("سلامة") -> AppIcons.ShieldCheck
    title.contains("نسخة") || title.contains("نسخ") -> AppIcons.Download
    title.contains("مطابقة") -> AppIcons.Contacts
    title.contains("CSV") -> AppIcons.FileSpreadsheet
    title.contains("مسح") -> AppIcons.Trash
    title.contains("السماح") || title.contains("خدمة") -> AppIcons.Lock
    else -> AppIcons.Info
}

/** Settings row: muted icon box, title, optional summary, chevron. Replaces the stock arrow preference. */
@Composable
fun ArrowPreference(
    isDark: Boolean,
    title: String,
    summary: String? = null,
    endActions: (@Composable RowScope.() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val isDanger = title.contains("مسح")
    val tint = if (isDanger) RasidSemanticColors.oweText(isDark) else RasidSemanticColors.textPrimary(isDark)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(RasidSemanticColors.subSurface(isDark)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(imageVector = iconForTitle(title), contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = tint)
            if (!summary.isNullOrEmpty()) {
                Text(text = summary, fontSize = 13.sp, color = RasidSemanticColors.textSecondary(isDark))
            }
        }
        if (endActions != null) endActions()
        Text(text = "‹", fontSize = 22.sp, color = RasidSemanticColors.textMuted(isDark))
    }
}
