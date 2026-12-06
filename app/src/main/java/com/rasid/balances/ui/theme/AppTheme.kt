package com.rasid.balances.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import com.rasid.balances.R
import com.rasid.balances.data.prefs.AppThemeMode
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.TextStyles
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.defaultTextStyles
import top.yukonga.miuix.kmp.theme.lightColorScheme

val ThmanyahSansFontFamily = FontFamily(
    Font(R.font.thmanyahsans_light, FontWeight.Light),
    Font(R.font.thmanyahsans_regular, FontWeight.Normal),
    Font(R.font.thmanyahsans_medium, FontWeight.Medium),
    Font(R.font.thmanyahsans_bold, FontWeight.Bold),
    Font(R.font.thmanyahsans_black, FontWeight.Black),
)

/**
 * Consistent financial and editorial typography built exclusively on Thmanyah Sans.
 */
object RasidTypography {
    val heroAmount = TextStyle(
        fontFamily = ThmanyahSansFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        fontFeatureSettings = "tnum",
    )

    val kpiAmount = TextStyle(
        fontFamily = ThmanyahSansFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        fontFeatureSettings = "tnum",
    )

    val rowAmount = TextStyle(
        fontFamily = ThmanyahSansFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 15.5.sp,
        lineHeight = 20.sp,
        fontFeatureSettings = "tnum",
    )

    val cardTitle = TextStyle(
        fontFamily = ThmanyahSansFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
        lineHeight = 21.sp,
    )

    val sectionHeader = TextStyle(
        fontFamily = ThmanyahSansFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 13.5.sp,
        lineHeight = 18.sp,
    )

    val body = TextStyle(
        fontFamily = ThmanyahSansFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 19.sp,
    )

    val caption = TextStyle(
        fontFamily = ThmanyahSansFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    )

    val badge = TextStyle(
        fontFamily = ThmanyahSansFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        lineHeight = 14.sp,
    )
}

object RasidSemanticColors {
    fun primary(isDark: Boolean): Color = if (isDark) RasidPalette.PrimaryDark else RasidPalette.Primary
    fun primaryBg(isDark: Boolean): Color = primary(isDark).copy(alpha = if (isDark) 0.18f else 0.11f)

    // Debit ("عليه") -> Red
    fun oweText(isDark: Boolean): Color = if (isDark) RasidPalette.DebitDark else RasidPalette.Debit
    fun oweBg(isDark: Boolean): Color = oweText(isDark).copy(alpha = if (isDark) 0.18f else 0.11f)

    // Credit ("له") -> Green
    fun owedToText(isDark: Boolean): Color = if (isDark) RasidPalette.CreditDark else RasidPalette.Credit
    fun owedToBg(isDark: Boolean): Color = owedToText(isDark).copy(alpha = if (isDark) 0.18f else 0.11f)

    // Settled ("مسدّد") -> Neutral
    fun settledText(isDark: Boolean): Color = if (isDark) RasidPalette.TextMutedDark else RasidPalette.TextSecondaryLight
    fun settledBg(isDark: Boolean): Color = settledText(isDark).copy(alpha = if (isDark) 0.16f else 0.10f)

    // Warning ("تنبيه") -> Amber
    fun warningText(isDark: Boolean): Color = if (isDark) RasidPalette.WarningDark else RasidPalette.WarningTextLight
    fun warningBg(isDark: Boolean): Color = (if (isDark) RasidPalette.WarningDark else RasidPalette.Warning).copy(
        alpha = if (isDark) 0.18f else 0.14f,
    )

    fun infoText(isDark: Boolean): Color = primary(isDark)
    fun infoBg(isDark: Boolean): Color = primaryBg(isDark)

    fun whatsAppBg(isDark: Boolean): Color = RasidPalette.WhatsAppGreen.copy(alpha = if (isDark) 0.20f else 0.12f)
    val whatsAppGreen = RasidPalette.WhatsAppGreen

    fun canvasBg(isDark: Boolean): Color = if (isDark) RasidPalette.BackgroundDark else RasidPalette.BackgroundLight
    fun cardSurface(isDark: Boolean): Color = if (isDark) RasidPalette.CardDark else RasidPalette.CardLight
    fun subSurface(isDark: Boolean): Color = if (isDark) RasidPalette.SurfaceMutedDark else RasidPalette.SurfaceMutedLight
    fun border(isDark: Boolean): Color = if (isDark) RasidPalette.BorderDark else RasidPalette.BorderLight
    fun textPrimary(isDark: Boolean): Color = if (isDark) RasidPalette.TextPrimaryDark else RasidPalette.TextPrimaryLight
    fun textSecondary(isDark: Boolean): Color = if (isDark) RasidPalette.TextSecondaryDark else RasidPalette.TextSecondaryLight
    fun textMuted(isDark: Boolean): Color = if (isDark) RasidPalette.TextMutedDark else RasidPalette.TextMutedLight
}

@Composable
fun isAppInDarkTheme(mode: AppThemeMode): Boolean {
    return when (mode) {
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
        AppThemeMode.SYSTEM, AppThemeMode.MONET -> isSystemInDarkTheme()
    }
}

private fun buildThmanyahTextStyles(): TextStyles {
    val base = defaultTextStyles()
    return base.copy(
        main = base.main.copy(fontFamily = ThmanyahSansFontFamily),
        paragraph = base.paragraph.copy(fontFamily = ThmanyahSansFontFamily),
        body1 = base.body1.copy(fontFamily = ThmanyahSansFontFamily),
        body2 = base.body2.copy(fontFamily = ThmanyahSansFontFamily),
        button = base.button.copy(fontFamily = ThmanyahSansFontFamily, fontWeight = FontWeight.SemiBold),
        footnote1 = base.footnote1.copy(fontFamily = ThmanyahSansFontFamily),
        footnote2 = base.footnote2.copy(fontFamily = ThmanyahSansFontFamily),
        headline1 = base.headline1.copy(fontFamily = ThmanyahSansFontFamily, fontWeight = FontWeight.Bold),
        headline2 = base.headline2.copy(fontFamily = ThmanyahSansFontFamily, fontWeight = FontWeight.Bold),
        subtitle = base.subtitle.copy(fontFamily = ThmanyahSansFontFamily, fontWeight = FontWeight.SemiBold),
        title1 = base.title1.copy(fontFamily = ThmanyahSansFontFamily, fontWeight = FontWeight.Bold),
        title2 = base.title2.copy(fontFamily = ThmanyahSansFontFamily, fontWeight = FontWeight.Bold),
        title3 = base.title3.copy(fontFamily = ThmanyahSansFontFamily, fontWeight = FontWeight.Bold),
        title4 = base.title4.copy(fontFamily = ThmanyahSansFontFamily, fontWeight = FontWeight.Bold),
    )
}

private val RasidLightColors = lightColorScheme().copy(
    primary = RasidPalette.Primary,
    onPrimary = Color.White,
    primaryVariant = Color(0xFF1F63C9),
    onPrimaryVariant = Color.White,
    primaryContainer = Color(0xFFE6F0FD),
    onPrimaryContainer = Color(0xFF164A9A),
    error = RasidPalette.Debit,
    onError = Color.White,
    errorContainer = Color(0xFFFCEAED),
    onErrorContainer = Color(0xFFA02436),
    background = RasidPalette.BackgroundLight,
    onBackground = RasidPalette.TextPrimaryLight,
    onBackgroundVariant = RasidPalette.TextSecondaryLight,
    surface = RasidPalette.BackgroundLight,
    onSurface = RasidPalette.TextPrimaryLight,
    surfaceVariant = RasidPalette.CardLight,
    onSurfaceSecondary = RasidPalette.TextSecondaryLight,
    onSurfaceVariantSummary = RasidPalette.TextSecondaryLight,
    onSurfaceVariantActions = RasidPalette.TextMutedLight,
    surfaceContainer = RasidPalette.CardLight,
    onSurfaceContainer = RasidPalette.TextPrimaryLight,
    onSurfaceContainerVariant = RasidPalette.TextSecondaryLight,
    surfaceContainerHigh = RasidPalette.SurfaceMutedLight,
    onSurfaceContainerHigh = RasidPalette.TextPrimaryLight,
    surfaceContainerHighest = Color(0xFFE4E8F1),
    onSurfaceContainerHighest = RasidPalette.TextPrimaryLight,
    outline = RasidPalette.BorderLight,
    dividerLine = RasidPalette.BorderLight,
)

private val RasidDarkColors = darkColorScheme().copy(
    primary = RasidPalette.PrimaryDark,
    onPrimary = Color(0xFF0A1D3D),
    primaryVariant = RasidPalette.Primary,
    onPrimaryVariant = Color.White,
    primaryContainer = Color(0xFF183159),
    onPrimaryContainer = Color(0xFFD1E4FF),
    error = RasidPalette.DebitDark,
    onError = Color(0xFF3E0A14),
    errorContainer = Color(0xFF421A22),
    onErrorContainer = Color(0xFFFFD6DC),
    background = RasidPalette.BackgroundDark,
    onBackground = RasidPalette.TextPrimaryDark,
    onBackgroundVariant = RasidPalette.TextSecondaryDark,
    surface = RasidPalette.BackgroundDark,
    onSurface = RasidPalette.TextPrimaryDark,
    surfaceVariant = RasidPalette.CardDark,
    onSurfaceSecondary = RasidPalette.TextSecondaryDark,
    onSurfaceVariantSummary = RasidPalette.TextSecondaryDark,
    onSurfaceVariantActions = RasidPalette.TextMutedDark,
    surfaceContainer = RasidPalette.CardDark,
    onSurfaceContainer = RasidPalette.TextPrimaryDark,
    onSurfaceContainerVariant = RasidPalette.TextSecondaryDark,
    surfaceContainerHigh = RasidPalette.SurfaceMutedDark,
    onSurfaceContainerHigh = RasidPalette.TextPrimaryDark,
    surfaceContainerHighest = Color(0xFF2B3242),
    onSurfaceContainerHighest = RasidPalette.TextPrimaryDark,
    outline = RasidPalette.BorderDark,
    dividerLine = RasidPalette.BorderDark,
)

@Composable
fun RasidAppTheme(
    themeMode: AppThemeMode,
    content: @Composable () -> Unit,
) {
    val isDark = isAppInDarkTheme(themeMode)
    val textStyles = remember { buildThmanyahTextStyles() }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        if (themeMode == AppThemeMode.MONET) {
            val controller = remember {
                ThemeController(
                    colorSchemeMode = ColorSchemeMode.MonetSystem,
                    keyColor = RasidPalette.Primary,
                )
            }
            MiuixTheme(
                controller = controller,
                textStyles = textStyles,
                content = content,
            )
        } else {
            MiuixTheme(
                colors = if (isDark) RasidDarkColors else RasidLightColors,
                textStyles = textStyles,
                content = content,
            )
        }
    }
}
