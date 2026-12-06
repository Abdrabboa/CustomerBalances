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
    val Primary = Color(0xFF475C73)
    val PrimaryDark = Color(0xFF9DB1C6)

    val Credit = Color(0xFF4A7D6A)
    val CreditDark = Color(0xFF86B8A3)

    val Debit = Color(0xFFA85C5C)
    val DebitDark = Color(0xFFD49A9A)

    val Warning = Color(0xFFB08D4A)
    val WarningTextLight = Color(0xFF8A6A25)
    val WarningDark = Color(0xFFD1B070)

    val BackgroundLight = Color(0xFFF6F5F2)
    val CardLight = Color(0xFFFFFFFF)
    val SurfaceMutedLight = Color(0xFFEFEDE8)
    val BorderLight = Color(0xFFE5E2DB)
    val TextPrimaryLight = Color(0xFF1F2328)
    val TextSecondaryLight = Color(0xFF5E6269)
    val TextMutedLight = Color(0xFF8E9096)

    val BackgroundDark = Color(0xFF121315)
    val CardDark = Color(0xFF1A1B1E)
    val SurfaceMutedDark = Color(0xFF242528)
    val BorderDark = Color(0xFF2D2F33)
    val TextPrimaryDark = Color(0xFFF2F4F8)
    val TextSecondaryDark = Color(0xFFABAEB5)
    val TextMutedDark = Color(0xFF7D8087)

    val WhatsAppGreen = Color(0xFF4A8A68)
}

/**
 * Shared spacing, corner radius, and control sizing grid across all views.
 */
object DesignTokens {
    val ScreenMargin = 16.dp
    val SectionGap = 24.dp
    val CardGap = 10.dp
    val CardPadding = 16.dp
    val ItemInnerGap = 10.dp

    val CardRadius = 18.dp
    val SubCardRadius = 14.dp
    val FieldRadius = 14.dp
    val SheetRadius = 22.dp

    val FieldMinHeight = 54.dp
    val ButtonMinHeight = 52.dp
    val CompactButtonMinHeight = 42.dp
}
