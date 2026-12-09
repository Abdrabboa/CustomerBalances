package com.rasid.balances.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import com.rasid.balances.R
import com.rasid.balances.data.prefs.AppThemeMode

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
        fontWeight = FontWeight.Black,
        fontSize = 29.sp,
        lineHeight = 35.sp,
        fontFeatureSettings = "tnum",
    )

    val kpiAmount = TextStyle(
        fontFamily = ThmanyahSansFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 18.5.sp,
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
        fontSize = 14.sp,
        lineHeight = 19.sp,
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
        fontSize = 11.5.sp,
        lineHeight = 15.sp,
    )
}

private val LocalRasidPrimaryLight = compositionLocalOf { RasidPalette.Primary }
private val LocalRasidPrimaryDark = compositionLocalOf { RasidPalette.PrimaryDark }

object RasidSemanticColors {
    @Composable
    @ReadOnlyComposable
    fun primary(isDark: Boolean): Color = if (isDark) LocalRasidPrimaryDark.current else LocalRasidPrimaryLight.current

    @Composable
    @ReadOnlyComposable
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

    @Composable
    @ReadOnlyComposable
    fun infoText(isDark: Boolean): Color = primary(isDark)

    @Composable
    @ReadOnlyComposable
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

private fun buildMaterial3Typography(): Typography {
    val base = Typography()
    return Typography(
        displayLarge = base.displayLarge.copy(fontFamily = ThmanyahSansFontFamily, fontWeight = FontWeight.Black),
        displayMedium = base.displayMedium.copy(fontFamily = ThmanyahSansFontFamily, fontWeight = FontWeight.Bold),
        displaySmall = base.displaySmall.copy(fontFamily = ThmanyahSansFontFamily, fontWeight = FontWeight.Bold),
        headlineLarge = base.headlineLarge.copy(fontFamily = ThmanyahSansFontFamily, fontWeight = FontWeight.Bold),
        headlineMedium = base.headlineMedium.copy(fontFamily = ThmanyahSansFontFamily, fontWeight = FontWeight.Bold),
        headlineSmall = base.headlineSmall.copy(fontFamily = ThmanyahSansFontFamily, fontWeight = FontWeight.Bold),
        titleLarge = base.titleLarge.copy(fontFamily = ThmanyahSansFontFamily, fontWeight = FontWeight.Bold),
        titleMedium = base.titleMedium.copy(fontFamily = ThmanyahSansFontFamily, fontWeight = FontWeight.Bold),
        titleSmall = base.titleSmall.copy(fontFamily = ThmanyahSansFontFamily, fontWeight = FontWeight.SemiBold),
        bodyLarge = base.bodyLarge.copy(fontFamily = ThmanyahSansFontFamily),
        bodyMedium = base.bodyMedium.copy(fontFamily = ThmanyahSansFontFamily),
        bodySmall = base.bodySmall.copy(fontFamily = ThmanyahSansFontFamily),
        labelLarge = base.labelLarge.copy(fontFamily = ThmanyahSansFontFamily, fontWeight = FontWeight.SemiBold),
        labelMedium = base.labelMedium.copy(fontFamily = ThmanyahSansFontFamily, fontWeight = FontWeight.SemiBold),
        labelSmall = base.labelSmall.copy(fontFamily = ThmanyahSansFontFamily, fontWeight = FontWeight.Medium),
    )
}

private val RasidLightColorScheme = lightColorScheme(
    primary = RasidPalette.Primary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE6F0FD),
    onPrimaryContainer = Color(0xFF164A9A),
    secondary = RasidPalette.HeroObsidianStartLight,
    onSecondary = Color.White,
    secondaryContainer = RasidPalette.SurfaceMutedLight,
    onSecondaryContainer = RasidPalette.TextPrimaryLight,
    error = RasidPalette.Debit,
    onError = Color.White,
    errorContainer = Color(0xFFFCEAED),
    onErrorContainer = Color(0xFFA02436),
    background = RasidPalette.BackgroundLight,
    onBackground = RasidPalette.TextPrimaryLight,
    surface = RasidPalette.BackgroundLight,
    onSurface = RasidPalette.TextPrimaryLight,
    surfaceVariant = RasidPalette.SurfaceMutedLight,
    onSurfaceVariant = RasidPalette.TextSecondaryLight,
    surfaceContainer = RasidPalette.CardLight,
    surfaceContainerLow = RasidPalette.BackgroundLight,
    surfaceContainerHigh = RasidPalette.SurfaceMutedLight,
    surfaceContainerHighest = Color(0xFFE4E8F1),
    outline = RasidPalette.BorderLight,
    outlineVariant = RasidPalette.BorderLight,
)

private val RasidDarkColorScheme = darkColorScheme(
    primary = RasidPalette.PrimaryDark,
    onPrimary = Color(0xFF0A1D3D),
    primaryContainer = Color(0xFF183159),
    onPrimaryContainer = Color(0xFFD1E4FF),
    secondary = RasidPalette.TextPrimaryDark,
    onSecondary = RasidPalette.BackgroundDark,
    secondaryContainer = RasidPalette.SurfaceMutedDark,
    onSecondaryContainer = RasidPalette.TextPrimaryDark,
    error = RasidPalette.DebitDark,
    onError = Color(0xFF3E0A14),
    errorContainer = Color(0xFF421A22),
    onErrorContainer = Color(0xFFFFD6DC),
    background = RasidPalette.BackgroundDark,
    onBackground = RasidPalette.TextPrimaryDark,
    surface = RasidPalette.BackgroundDark,
    onSurface = RasidPalette.TextPrimaryDark,
    surfaceVariant = RasidPalette.SurfaceMutedDark,
    onSurfaceVariant = RasidPalette.TextSecondaryDark,
    surfaceContainer = RasidPalette.CardDark,
    surfaceContainerLow = RasidPalette.BackgroundDark,
    surfaceContainerHigh = RasidPalette.SurfaceMutedDark,
    surfaceContainerHighest = Color(0xFF2B3242),
    outline = RasidPalette.BorderDark,
    outlineVariant = RasidPalette.BorderDark,
)

@Composable
fun RasidAppTheme(
    themeMode: AppThemeMode,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val isDark = isAppInDarkTheme(themeMode)
    val typography = remember { buildMaterial3Typography() }
    val useMonet = themeMode == AppThemeMode.MONET && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val monetSchemeLight = if (useMonet) dynamicLightColorScheme(context) else null
    val monetSchemeDark = if (useMonet) dynamicDarkColorScheme(context) else null
    val colorScheme = when {
        useMonet && isDark -> monetSchemeDark!!
        useMonet -> monetSchemeLight!!
        isDark -> RasidDarkColorScheme
        else -> RasidLightColorScheme
    }

    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalContentColor provides RasidSemanticColors.textPrimary(isDark),
        LocalRasidPrimaryLight provides (monetSchemeLight?.primary ?: RasidPalette.Primary),
        LocalRasidPrimaryDark provides (monetSchemeDark?.primary ?: RasidPalette.PrimaryDark),
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            content = content,
        )
    }
}
