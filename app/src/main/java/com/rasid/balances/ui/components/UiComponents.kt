package com.rasid.balances.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rasid.balances.ui.theme.DesignTokens
import com.rasid.balances.ui.theme.RasidPalette
import com.rasid.balances.ui.theme.RasidSemanticColors
import com.rasid.balances.ui.theme.RasidTypography
import com.rasid.balances.ui.viewmodel.UiToastBanner
import com.rasid.balances.util.BalanceDirection
import com.rasid.balances.util.NormalizationUtils
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TextFieldDefaults
import top.yukonga.miuix.kmp.blur.BlendColorEntry
import top.yukonga.miuix.kmp.blur.BlurBlendMode
import top.yukonga.miuix.kmp.blur.BlurDefaults
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.highlight.BloomStroke
import top.yukonga.miuix.kmp.blur.highlight.Highlight
import top.yukonga.miuix.kmp.blur.highlight.LightPosition
import top.yukonga.miuix.kmp.blur.highlight.LightSource
import top.yukonga.miuix.kmp.blur.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.blur.textureBlur
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Unified clean card with consistent radius, subtle border, and optional click handler.
 */
@Composable
fun AppCard(
    isDark: Boolean,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = DesignTokens.CardRadius,
    containerColor: Color = RasidSemanticColors.cardSurface(isDark),
    borderColor: Color = RasidSemanticColors.border(isDark),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    val baseModifier = modifier
        .fillMaxWidth()
        .shadow(3.dp, shape, ambientColor = Color(0x14000000), spotColor = Color(0x14000000))
        .border(BorderStroke(0.5.dp, borderColor), shape)
    Card(
        modifier = baseModifier,
        cornerRadius = cornerRadius,
        colors = CardDefaults.defaultColors(color = containerColor),
        onClick = onClick,
        content = content,
    )
}

@Composable
fun StatusPill(
    text: String,
    textColor: Color,
    backgroundColor: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(backgroundColor)
            .padding(horizontal = 9.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = textColor,
            style = RasidTypography.badge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun PrimaryActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    TextButton(
        text = text,
        onClick = onClick,
        enabled = enabled,
        cornerRadius = DesignTokens.FieldRadius,
        colors = ButtonDefaults.textButtonColorsPrimary(),
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = DesignTokens.ButtonMinHeight),
    )
}

@Composable
fun SecondaryActionButton(
    text: String,
    isDark: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = RasidSemanticColors.subSurface(isDark),
    textColor: Color = RasidSemanticColors.textPrimary(isDark),
) {
    TextButton(
        text = text,
        onClick = onClick,
        enabled = enabled,
        cornerRadius = DesignTokens.FieldRadius,
        colors = ButtonDefaults.textButtonColors(
            color = containerColor,
            textColor = textColor,
        ),
        modifier = modifier
            .defaultMinSize(minHeight = DesignTokens.CompactButtonMinHeight),
    )
}

@Composable
fun AppFormField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else 5,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailingIcon: @Composable (() -> Unit)? = null,
) {
    TextField(
        value = value,
        onValueChange = onValueChange,
        label = label,
        singleLine = singleLine,
        minLines = minLines,
        maxLines = maxLines,
        cornerRadius = DesignTokens.FieldRadius,
        insideMargin = DpSize(14.dp, 13.dp),
        colors = TextFieldDefaults.textFieldColors(
            backgroundColor = RasidSemanticColors.subSurface(isDark),
        ),
        keyboardOptions = keyboardOptions,
        visualTransformation = visualTransformation,
        trailingIcon = trailingIcon,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = DesignTokens.FieldMinHeight),
    )
}

@Composable
fun BalanceBadge(
    balance: Double,
    currency: String,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    showCurrency: Boolean = true,
    debitBalance: Double = 0.0,
    creditBalance: Double = 0.0,
) {
    val dir = NormalizationUtils.directionOf(balance)
    val label = NormalizationUtils.directionLabel(balance)
    val formatted = NormalizationUtils.formatAbsAmount(balance)
    val hasDual = debitBalance > 0.004 && creditBalance > 0.004

    val textColor = when (dir) {
        BalanceDirection.DEBIT_ON_CUSTOMER -> RasidSemanticColors.oweText(isDark)
        BalanceDirection.CREDIT_TO_CUSTOMER -> RasidSemanticColors.owedToText(isDark)
        BalanceDirection.SETTLED -> RasidSemanticColors.settledText(isDark)
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                text = formatted,
                color = textColor,
                style = RasidTypography.rowAmount,
                maxLines = 1,
            )
            Text(
                text = label,
                color = textColor,
                style = RasidTypography.badge,
                maxLines = 1,
            )
        }
        if (hasDual) {
            Text(
                text = "عليه ${NormalizationUtils.formatAbsAmount(debitBalance)} • له ${NormalizationUtils.formatAbsAmount(creditBalance)}",
                color = RasidSemanticColors.textMuted(isDark),
                style = RasidTypography.badge,
                maxLines = 1,
            )
        } else if (showCurrency && currency.isNotEmpty()) {
            Text(
                text = currency,
                color = RasidSemanticColors.textMuted(isDark),
                fontSize = 13.sp,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun CustomerAvatar(
    name: String,
    balance: Double,
    isDark: Boolean,
    modifier: Modifier = Modifier,
) {
    val dir = NormalizationUtils.directionOf(balance)
    val textColor = when (dir) {
        BalanceDirection.DEBIT_ON_CUSTOMER -> RasidSemanticColors.oweText(isDark)
        BalanceDirection.CREDIT_TO_CUSTOMER -> RasidSemanticColors.owedToText(isDark)
        BalanceDirection.SETTLED -> RasidSemanticColors.settledText(isDark)
    }
    val bgColor = when (dir) {
        BalanceDirection.DEBIT_ON_CUSTOMER -> RasidSemanticColors.oweBg(isDark)
        BalanceDirection.CREDIT_TO_CUSTOMER -> RasidSemanticColors.owedToBg(isDark)
        BalanceDirection.SETTLED -> RasidSemanticColors.settledBg(isDark)
    }
    val initial = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "؟"
    Box(
        modifier = modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(bgColor),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initial,
            color = textColor,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
fun LtrPhoneText(
    phone: String,
    color: Color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
    fontSizeSp: Float = 12.5f,
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Text(
            text = phone,
            color = color,
            fontSize = fontSizeSp.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun MiuixSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    isDark: Boolean = false,
    modifier: Modifier = Modifier,
) {
    TextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp),
        label = placeholder,
        useLabelAsPlaceholder = true,
        singleLine = true,
        cornerRadius = 16.dp,
        insideMargin = DpSize(14.dp, 11.dp),
        colors = TextFieldDefaults.textFieldColors(
            backgroundColor = RasidSemanticColors.cardSurface(isDark),
        ),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        leadingIcon = {
            Icon(
                imageVector = AppIcons.Search,
                contentDescription = null,
                tint = RasidSemanticColors.textMuted(isDark),
                modifier = Modifier
                    .padding(end = 8.dp)
                    .size(18.dp),
            )
        },
        trailingIcon = if (query.isNotEmpty()) {
            {
                IconButton(
                    onClick = { onQueryChange("") },
                    minWidth = 28.dp,
                    minHeight = 28.dp,
                ) {
                    Icon(
                        imageVector = AppIcons.Close,
                        contentDescription = "مسح",
                        tint = RasidSemanticColors.textMuted(isDark),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        } else null,
    )
}

@Composable
fun FilterChipPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    count: Int? = null,
    isDark: Boolean = false,
) {
    val bg = if (selected) {
        RasidSemanticColors.primary(isDark)
    } else {
        RasidSemanticColors.cardSurface(isDark)
    }
    val fg = if (selected) {
        Color.White
    } else {
        RasidSemanticColors.textSecondary(isDark)
    }
    val border = if (selected) {
        RasidSemanticColors.primary(isDark)
    } else {
        RasidSemanticColors.border(isDark)
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(0.8.dp, border, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(
            text = if (count != null) "$label ($count)" else label,
            color = fg,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
fun QuickActionTile(
    title: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = MiuixTheme.colorScheme.surfaceContainerHigh,
) {
    Card(
        modifier = modifier,
        cornerRadius = DesignTokens.SubCardRadius,
        colors = CardDefaults.defaultColors(
            color = containerColor,
        ),
        onClick = onClick,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = tint,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = title,
                fontSize = 13.sp,
                color = tint,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

data class LiquidNavTab(
    val title: String,
    val icon: ImageVector,
)

/**
 * Apple-style floating Liquid Glass capsule navigation bar powered by Miuix runtime backdrop blur
 * and dual-peak specular edge highlights on API 33+, with a crisp frosted glass fallback below.
 */
@Composable
fun LiquidGlassFloatingNavBar(
    tabs: List<LiquidNavTab>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    backdrop: LayerBackdrop?,
    isDark: Boolean,
    modifier: Modifier = Modifier,
) {
    val capsuleShape = RoundedCornerShape(34.dp)
    val supportsShader = remember(backdrop) { backdrop != null && isRuntimeShaderSupported() }

    val glassColors = BlurDefaults.blurColors(
        blendColors = if (isDark) {
            listOf(
                BlendColorEntry(Color(0xB8181C24), BlurBlendMode.SrcOver),
                BlendColorEntry(Color(0x16FFFFFF), BlurBlendMode.PlusLighter),
            )
        } else {
            listOf(
                BlendColorEntry(Color(0xCAFFFFFF), BlurBlendMode.SrcOver),
                BlendColorEntry(Color(0x28EEF3FC), BlurBlendMode.Screen),
            )
        },
        contrast = 1.05f,
        saturation = 1.3f,
    )

    val glassHighlight = remember(isDark) {
        Highlight(
            width = 1.dp,
            alpha = if (isDark) 0.78f else 0.92f,
            style = BloomStroke(
                color = if (isDark) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.72f),
                innerBlurRadius = 3.dp,
                primaryLight = LightSource(
                    position = LightPosition(0.25f, 0.1f, -0.45f),
                    color = Color.White,
                    intensity = if (isDark) 0.55f else 0.9f,
                ),
                secondaryLight = LightSource(
                    position = LightPosition(0.75f, 0.9f, -0.45f),
                    color = Color.White,
                    intensity = if (isDark) 0.24f else 0.35f,
                ),
                dualPeak = true,
            ),
        )
    }

    val fallbackBg = if (isDark) Color(0xEB181C24) else Color(0xF5FFFFFF)
    val rimBrush = Brush.verticalGradient(
        colors = if (isDark) {
            listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.06f))
        } else {
            listOf(Color.White, RasidPalette.BorderLight)
        },
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = DesignTokens.ScreenMargin, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(66.dp)
                .shadow(
                    elevation = if (isDark) 20.dp else 12.dp,
                    shape = capsuleShape,
                    clip = false,
                    ambientColor = Color.Black.copy(alpha = if (isDark) 0.55f else 0.14f),
                    spotColor = Color.Black.copy(alpha = if (isDark) 0.55f else 0.14f),
                )
                .then(
                    if (supportsShader && backdrop != null) {
                        Modifier.textureBlur(
                            backdrop = backdrop,
                            shape = capsuleShape,
                            blurRadius = 26f,
                            colors = glassColors,
                            highlight = glassHighlight,
                        )
                    } else {
                        Modifier
                            .clip(capsuleShape)
                            .background(fallbackBg)
                            .border(width = 1.dp, brush = rimBrush, shape = capsuleShape)
                    },
                )
                .padding(5.dp),
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val safeCount = tabs.size.coerceAtLeast(1)
                val slotWidth = maxWidth / safeCount
                val pillOffset by animateDpAsState(
                    targetValue = slotWidth * selectedIndex.coerceIn(0, safeCount - 1),
                    animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
                    label = "liquid_nav_pill_offset",
                )

                val lensBrush = Brush.verticalGradient(
                    colors = if (isDark) {
                        listOf(
                            RasidSemanticColors.primary(true).copy(alpha = 0.22f),
                            RasidSemanticColors.primary(true).copy(alpha = 0.10f),
                        )
                    } else {
                        listOf(
                            Color.White.copy(alpha = 0.94f),
                            RasidPalette.Primary.copy(alpha = 0.12f),
                        )
                    },
                )
                val lensBorderBrush = Brush.verticalGradient(
                    colors = if (isDark) {
                        listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.06f))
                    } else {
                        listOf(Color.White, RasidPalette.Primary.copy(alpha = 0.18f))
                    },
                )

                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .offset(x = pillOffset)
                        .width(slotWidth)
                        .fillMaxHeight()
                        .padding(1.dp)
                        .clip(RoundedCornerShape(28.dp))
                        .background(lensBrush)
                        .border(0.8.dp, lensBorderBrush, RoundedCornerShape(28.dp)),
                )

                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    tabs.forEachIndexed { idx, tab ->
                        val isSelected = idx == selectedIndex
                        val interactionSource = remember { MutableInteractionSource() }
                        val isPressed by interactionSource.collectIsPressedAsState()

                        val targetScale = when {
                            isPressed -> 0.93f
                            isSelected -> 1.04f
                            else -> 1f
                        }
                        val itemScale by animateFloatAsState(
                            targetValue = targetScale,
                            animationSpec = spring(dampingRatio = 0.7f, stiffness = 480f),
                            label = "liquid_nav_scale_$idx",
                        )
                        val contentColor by animateColorAsState(
                            targetValue = if (isSelected) {
                                RasidSemanticColors.primary(isDark)
                            } else {
                                RasidSemanticColors.textSecondary(isDark)
                            },
                            animationSpec = tween(200),
                            label = "liquid_nav_color_$idx",
                        )

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(28.dp))
                                .selectable(
                                    selected = isSelected,
                                    onClick = { onSelect(idx) },
                                    role = Role.Tab,
                                    interactionSource = interactionSource,
                                    indication = null,
                                )
                                .graphicsLayer {
                                    scaleX = itemScale
                                    scaleY = itemScale
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.title,
                                tint = contentColor,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = tab.title,
                                color = contentColor,
                                fontSize = 10.5.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Elevated floating toast pill rendered inside the root MiuixPopupHost overlay layer so it always
 * appears above BottomSheets and Dialogs.
 */
@Composable
fun FloatingToastOverlay(
    toast: UiToastBanner?,
    isDark: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        AnimatedVisibility(
            visible = toast != null,
            enter = slideInVertically(
                initialOffsetY = { -it * 2 },
                animationSpec = spring(dampingRatio = 0.78f, stiffness = 460f),
            ) + fadeIn(animationSpec = tween(180)),
            exit = slideOutVertically(
                targetOffsetY = { -it * 2 },
                animationSpec = tween(180),
            ) + fadeOut(animationSpec = tween(150)),
        ) {
            toast?.let { banner ->
                val bg = when {
                    banner.isError && isDark -> Color(0xFF421A22)
                    banner.isError -> Color(0xFFFDEDF0)
                    isDark -> Color(0xFF1F2733)
                    else -> RasidPalette.TextPrimaryLight
                }
                val fg = when {
                    banner.isError -> RasidSemanticColors.oweText(isDark)
                    else -> Color.White
                }
                val iconTint = when {
                    banner.isError -> fg
                    else -> RasidPalette.CreditDark
                }

                Row(
                    modifier = Modifier
                        .shadow(14.dp, RoundedCornerShape(50))
                        .clip(RoundedCornerShape(50))
                        .background(bg)
                        .border(
                            0.75.dp,
                            if (banner.isError) fg.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.14f),
                            RoundedCornerShape(50),
                        )
                        .clickable(onClick = onDismiss)
                        .padding(horizontal = 16.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    Icon(
                        imageVector = if (banner.isError) AppIcons.AlertTriangle else AppIcons.CheckCircle,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = banner.message,
                        color = fg,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    isDark: Boolean = false,
    modifier: Modifier = Modifier,
) {
    AppCard(
        isDark = isDark,
        modifier = modifier,
        cornerRadius = DesignTokens.CardRadius,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 34.dp, horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(RasidSemanticColors.primaryBg(isDark)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = RasidSemanticColors.primary(isDark),
                    modifier = Modifier.size(26.dp),
                )
            }
            Text(
                text = title,
                style = RasidTypography.cardTitle,
                color = RasidSemanticColors.textSecondary(isDark),
            )
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.width(4.dp))
                SecondaryActionButton(
                    text = actionLabel,
                    isDark = isDark,
                    containerColor = RasidSemanticColors.primary(isDark),
                    textColor = Color.White,
                    onClick = onAction,
                )
            }
        }
    }
}
