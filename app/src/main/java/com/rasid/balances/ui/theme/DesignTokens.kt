package com.rasid.balances.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Unified brand & semantic color tokens across all screens.
 * - Primary: #2878EA (actions, selection, focus)
 * - Credit:  #15966A (business owes customer / "له")
 * - Debit:   #D9485A (customer owes business / "عليه")
 * - Warning: #D49A32 (alerts, duplicate files, pending confirmations)
 */
object RasidPalette {
    val Primary = Color(0xFF2878EA)
    val PrimaryDark = Color(0xFF569BFF)

    val Credit = Color(0xFF15966A)
    val CreditDark = Color(0xFF2FD096)

    val Debit = Color(0xFFD9485A)
    val DebitDark = Color(0xFFFF6E7F)

    val Warning = Color(0xFFD49A32)
    val WarningTextLight = Color(0xFF9F6E14)
    val WarningDark = Color(0xFFE9B34D)

    val BackgroundLight = Color(0xFFF5F6F8)
    val CardLight = Color(0xFFFFFFFF)
    val SurfaceMutedLight = Color(0xFFEEF1F6)
    val BorderLight = Color(0xFFE3E7F0)
    val TextPrimaryLight = Color(0xFF20242D)
    val TextSecondaryLight = Color(0xFF555E6E)
    val TextMutedLight = Color(0xFF636B7B)

    val BackgroundDark = Color(0xFF101318)
    val CardDark = Color(0xFF181C24)
    val SurfaceMutedDark = Color(0xFF222834)
    val BorderDark = Color(0xFF2B3241)
    val TextPrimaryDark = Color(0xFFF2F4F8)
    val TextSecondaryDark = Color(0xFFB4BDCE)
    val TextMutedDark = Color(0xFF9AA3B5)

    // Modern Fintech Bento Hero & Floating Capsule tokens
    val HeroObsidianStartLight = Color(0xFF121620)
    val HeroObsidianEndLight = Color(0xFF1E2434)
    val HeroObsidianStartDark = Color(0xFF1A202F)
    val HeroObsidianEndDark = Color(0xFF252D40)

    val NavCapsuleBgLight = Color(0xF5141822)
    val NavCapsuleBgDark = Color(0xEB1D2331)

    val WhatsAppGreen = Color(0xFF1EA954)
}

/**
 * Shared spacing, corner radius, and control sizing grid across all views.
 */
object DesignTokens {
    val ScreenMargin = 16.dp
    val SectionGap = 20.dp
    val CardGap = 12.dp
    val CardPadding = 16.dp
    val HeroPadding = 20.dp
    val ItemInnerGap = 10.dp

    val HeroRadius = 26.dp
    val CardRadius = 22.dp
    val SubCardRadius = 16.dp
    val SquircleRadius = 18.dp
    val FieldRadius = 16.dp
    val SheetRadius = 26.dp

    val FieldMinHeight = 54.dp
    val ButtonMinHeight = 52.dp
    val CompactButtonMinHeight = 44.dp
}
