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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.rasid.balances.ui.theme.DesignTokens
import com.rasid.balances.ui.theme.RasidPalette
import com.rasid.balances.ui.theme.RasidSemanticColors
import com.rasid.balances.ui.theme.RasidTypography
import com.rasid.balances.ui.theme.ThmanyahSansFontFamily
import com.rasid.balances.ui.viewmodel.UiToastBanner
import com.rasid.balances.util.BalanceDirection
import com.rasid.balances.util.NormalizationUtils

/**
 * Clean elevated Fintech Bento Card with uniform radius and crisp hairline border.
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
    val shadowModifier = if (!isDark && containerColor == RasidSemanticColors.cardSurface(false)) {
        Modifier.shadow(
            elevation = 6.dp,
            shape = shape,
            clip = false,
            ambientColor = Color(0x140F172A),
            spotColor = Color(0x140F172A),
        )
    } else {
        Modifier
    }
    val clickModifier = if (onClick != null) {
        Modifier.clickable(onClick = onClick)
    } else {
        Modifier
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(shadowModifier)
            .clip(shape)
            .background(containerColor)
            .border(0.75.dp, borderColor, shape)
            .then(clickModifier),
        content = content,
    )
}

/**
 * High-contrast dark obsidian Bento Hero Card matching modern fintech wallets & dashboards.
 */
@Composable
fun HeroObsidianCard(
    isDark: Boolean,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = DesignTokens.HeroRadius,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    val bgBrush = Brush.linearGradient(
        colors = if (isDark) {
            listOf(RasidPalette.HeroObsidianStartDark, RasidPalette.HeroObsidianEndDark)
        } else {
            listOf(RasidPalette.HeroObsidianStartLight, RasidPalette.HeroObsidianEndLight)
        },
    )
    val glowBrush = Brush.radialGradient(
        colors = listOf(
            RasidSemanticColors.primary(isDark).copy(alpha = if (isDark) 0.24f else 0.20f),
            Color.Transparent,
        ),
        center = Offset(140f, 40f),
        radius = 520f,
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = if (isDark) 14.dp else 16.dp,
                shape = shape,
                clip = false,
                ambientColor = Color(0x360B101C),
                spotColor = Color(0x360B101C),
            )
            .clip(shape)
            .background(bgBrush)
            .background(glowBrush)
            .border(
                width = 0.9.dp,
                brush = Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.18f), Color.White.copy(alpha = 0.04f)),
                ),
                shape = shape,
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(DesignTokens.HeroPadding),
            content = content,
        )
    }
}

@Composable
fun HeaderCircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    isDark: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeDot: Boolean = false,
    badgeColor: Color = RasidSemanticColors.oweText(isDark),
    containerColor: Color = RasidSemanticColors.cardSurface(isDark),
    iconTint: Color = RasidSemanticColors.textPrimary(isDark),
) {
    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .then(
                    if (!isDark) {
                        Modifier.shadow(4.dp, CircleShape, clip = false, ambientColor = Color(0x140F172A), spotColor = Color(0x140F172A))
                    } else Modifier,
                )
                .clip(CircleShape)
                .background(containerColor)
                .border(0.8.dp, RasidSemanticColors.border(isDark), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = iconTint,
                modifier = Modifier.size(19.dp),
            )
            if (badgeDot) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(badgeColor)
                        .border(1.2.dp, containerColor, CircleShape),
                )
            }
        }
    }
}

@Composable
fun FintechSquircleTile(
    title: String,
    icon: ImageVector,
    tint: Color,
    iconBg: Color,
    isDark: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeCount: Int = 0,
) {
    val shape = RoundedCornerShape(DesignTokens.SquircleRadius)
    Column(
        modifier = modifier
            .clip(shape)
            .clickable(onClick = onClick)
            .padding(vertical = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .then(
                    if (!isDark) {
                        Modifier.shadow(5.dp, shape, clip = false, ambientColor = Color(0x120F172A), spotColor = Color(0x120F172A))
                    } else Modifier,
                )
                .clip(shape)
                .background(RasidSemanticColors.cardSurface(isDark))
                .border(0.8.dp, RasidSemanticColors.border(isDark), shape),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = tint,
                    modifier = Modifier.size(18.dp),
                )
            }
            if (badgeCount > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .clip(RoundedCornerShape(50))
                        .background(RasidSemanticColors.oweText(isDark))
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                ) {
                    Text(
                        text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                        color = Color.White,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
        Text(
            text = title,
            style = RasidTypography.badge,
            fontSize = 11.5.sp,
            color = RasidSemanticColors.textPrimary(isDark),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun StackedMiniAvatars(
    names: List<String>,
    isDark: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = listOf(
        RasidSemanticColors.oweText(isDark),
        RasidPalette.HeroObsidianEndLight,
        RasidSemanticColors.primary(isDark),
    )
    val shown = names.take(3)
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy((-8).dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        shown.forEachIndexed { idx, name ->
            val ch = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "ع"
            val ringBg = RasidSemanticColors.cardSurface(isDark)
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(palette[idx % palette.size])
                    .border(1.5.dp, ringBg, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = ch,
                    color = Color.White,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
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
            .padding(horizontal = 10.dp, vertical = 4.dp),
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
    containerColor: Color = RasidSemanticColors.primary(false),
    textColor: Color = Color.White,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(50),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = textColor,
            disabledContainerColor = containerColor.copy(alpha = 0.38f),
            disabledContentColor = textColor.copy(alpha = 0.7f),
        ),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = DesignTokens.ButtonMinHeight),
    ) {
        Text(
            text = text,
            fontFamily = ThmanyahSansFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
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
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(50),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = textColor,
            disabledContainerColor = containerColor.copy(alpha = 0.45f),
            disabledContentColor = textColor.copy(alpha = 0.5f),
        ),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
        modifier = modifier.defaultMinSize(minHeight = DesignTokens.CompactButtonMinHeight),
    ) {
        Text(
            text = text,
            fontFamily = ThmanyahSansFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun FintechInlineTextButton(
    text: String,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 44.dp, minHeight = 40.dp)
            .clip(RoundedCornerShape(50))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = RasidTypography.badge,
            color = color,
            maxLines = 1,
        )
    }
}

/**
 * Clean modern Fintech input box with crisp focus ring and optional concise caption label above.
 */
@Composable
fun AppFormField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    placeholder: String = label,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else 5,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    showLabelAbove: Boolean = true,
    errorText: String? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    AppFormFieldShell(
        isEmpty = value.isEmpty(),
        label = label,
        placeholder = placeholder,
        isDark = isDark,
        singleLine = singleLine,
        interactionSource = interactionSource,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        showLabelAbove = showLabelAbove,
        errorText = errorText,
        modifier = modifier,
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            minLines = minLines,
            maxLines = maxLines,
            keyboardOptions = keyboardOptions,
            visualTransformation = visualTransformation,
            interactionSource = interactionSource,
            cursorBrush = SolidColor(RasidSemanticColors.primary(isDark)),
            textStyle = TextStyle(
                fontFamily = ThmanyahSansFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = RasidSemanticColors.textPrimary(isDark),
            ),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
fun AppFormField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    label: String,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    placeholder: String = label,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else 5,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    showLabelAbove: Boolean = true,
    errorText: String? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    AppFormFieldShell(
        isEmpty = value.text.isEmpty(),
        label = label,
        placeholder = placeholder,
        isDark = isDark,
        singleLine = singleLine,
        interactionSource = interactionSource,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        showLabelAbove = showLabelAbove,
        errorText = errorText,
        modifier = modifier,
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            minLines = minLines,
            maxLines = maxLines,
            keyboardOptions = keyboardOptions,
            visualTransformation = visualTransformation,
            interactionSource = interactionSource,
            cursorBrush = SolidColor(RasidSemanticColors.primary(isDark)),
            textStyle = TextStyle(
                fontFamily = ThmanyahSansFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = RasidSemanticColors.textPrimary(isDark),
            ),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun AppFormFieldShell(
    isEmpty: Boolean,
    label: String,
    placeholder: String,
    isDark: Boolean,
    singleLine: Boolean,
    interactionSource: MutableInteractionSource,
    leadingIcon: @Composable (() -> Unit)?,
    trailingIcon: @Composable (() -> Unit)?,
    showLabelAbove: Boolean,
    errorText: String?,
    modifier: Modifier = Modifier,
    inputContent: @Composable () -> Unit,
) {
    val isFocused by interactionSource.collectIsFocusedAsState()
    val hasError = !errorText.isNullOrBlank()
    val borderColor by animateColorAsState(
        targetValue = when {
            hasError -> RasidSemanticColors.oweText(isDark)
            isFocused -> RasidSemanticColors.primary(isDark)
            else -> RasidSemanticColors.border(isDark)
        },
        animationSpec = tween(150),
        label = "field_border",
    )
    val bgColor = if (isFocused) RasidSemanticColors.cardSurface(isDark) else RasidSemanticColors.subSurface(isDark)
    val shape = RoundedCornerShape(DesignTokens.FieldRadius)

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (showLabelAbove && label.isNotBlank()) {
            Text(
                text = label,
                style = RasidTypography.badge,
                color = when {
                    hasError -> RasidSemanticColors.oweText(isDark)
                    isFocused -> RasidSemanticColors.primary(isDark)
                    else -> RasidSemanticColors.textSecondary(isDark)
                },
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = if (singleLine) 50.dp else 92.dp)
                .clip(shape)
                .background(bgColor)
                .border(if (isFocused) 1.3.dp else 0.8.dp, borderColor, shape)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (leadingIcon != null) leadingIcon()

            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart,
            ) {
                if (isEmpty && placeholder.isNotEmpty()) {
                    Text(
                        text = placeholder,
                        style = RasidTypography.body,
                        color = RasidSemanticColors.textMuted(isDark),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                inputContent()
            }

            if (trailingIcon != null) trailingIcon()
        }

        if (hasError) {
            Text(
                text = errorText!!,
                style = RasidTypography.caption,
                color = RasidSemanticColors.oweText(isDark),
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}

/**
 * Sleek segmented pill control replacing chunky system TabRows.
 */
@Composable
fun FintechSegmentedBar(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    isDark: Boolean,
    modifier: Modifier = Modifier,
) {
    val trackBg = RasidSemanticColors.subSurface(isDark)
    val activeBg = RasidSemanticColors.cardSurface(isDark)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(50))
            .background(trackBg)
            .border(0.75.dp, RasidSemanticColors.border(isDark), RoundedCornerShape(50))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        tabs.forEachIndexed { idx, label ->
            val selected = idx == selectedIndex
            val bg by animateColorAsState(
                targetValue = if (selected) activeBg else Color.Transparent,
                animationSpec = tween(180),
                label = "seg_bg_$idx",
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .then(
                        if (selected && !isDark) {
                            Modifier.shadow(2.dp, RoundedCornerShape(50), clip = false, ambientColor = Color(0x14000000))
                        } else Modifier,
                    )
                    .clip(RoundedCornerShape(50))
                    .background(bg)
                    .selectable(
                        selected = selected,
                        role = Role.Tab,
                        onClick = { onSelect(idx) },
                    )
                    .padding(vertical = 10.dp, horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = RasidTypography.badge,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) RasidSemanticColors.textPrimary(isDark) else RasidSemanticColors.textSecondary(isDark),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Modern iOS/Fintech pill toggle switch + row.
 */
@Composable
fun FintechSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    isDark: Boolean,
    modifier: Modifier = Modifier,
) {
    val trackColor by animateColorAsState(
        targetValue = if (checked) RasidSemanticColors.primary(isDark) else RasidSemanticColors.border(isDark),
        animationSpec = tween(180),
        label = "switch_track",
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 20.dp else 2.dp,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = 480f),
        label = "switch_thumb",
    )
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(
            modifier = modifier
                .width(46.dp)
                .height(26.dp)
                .clip(RoundedCornerShape(50))
                .background(trackColor)
                .toggleable(
                    value = checked,
                    role = Role.Switch,
                    onValueChange = onCheckedChange,
                )
                .padding(vertical = 2.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                modifier = Modifier
                    .offset(x = thumbOffset)
                    .size(22.dp)
                    .shadow(2.dp, CircleShape, clip = false)
                    .clip(CircleShape)
                    .background(Color.White),
            )
        }
    }
}

@Composable
fun FintechSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    summary: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = RasidSemanticColors.primary(isDark),
    iconBg: Color = RasidSemanticColors.primaryBg(isDark),
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (icon != null) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(imageVector = icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(17.dp))
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = title, style = RasidTypography.body, fontWeight = FontWeight.SemiBold, color = RasidSemanticColors.textPrimary(isDark))
            if (!summary.isNullOrBlank()) {
                Text(text = summary, style = RasidTypography.caption, color = RasidSemanticColors.textSecondary(isDark))
            }
        }
        FintechSwitch(checked = checked, onCheckedChange = onCheckedChange, isDark = isDark)
    }
}

@Composable
fun FintechPreferenceRow(
    title: String,
    isDark: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    valuePill: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = RasidSemanticColors.primary(isDark),
    iconBg: Color = RasidSemanticColors.primaryBg(isDark),
    trailingBadge: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (icon != null) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(imageVector = icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(17.dp))
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = title, style = RasidTypography.body, fontWeight = FontWeight.SemiBold, color = RasidSemanticColors.textPrimary(isDark))
            if (!summary.isNullOrBlank()) {
                Text(
                    text = summary,
                    style = RasidTypography.caption,
                    color = RasidSemanticColors.textSecondary(isDark),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailingBadge != null) {
            trailingBadge()
        } else if (!valuePill.isNullOrBlank()) {
            StatusPill(
                text = valuePill,
                textColor = RasidSemanticColors.textSecondary(isDark),
                backgroundColor = RasidSemanticColors.subSurface(isDark),
            )
        }
        Icon(
            imageVector = AppIcons.ChevronLeft,
            contentDescription = null,
            tint = RasidSemanticColors.textMuted(isDark),
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
fun FintechSelectorPreferenceRow(
    title: String,
    items: List<String>,
    selectedIndex: Int,
    onSelectedIndexChange: (Int) -> Unit,
    isDark: Boolean,
    icon: ImageVector? = null,
    iconTint: Color = RasidSemanticColors.primary(isDark),
    iconBg: Color = RasidSemanticColors.primaryBg(isDark),
) {
    var openPicker by remember { mutableStateOf(false) }
    val currentText = items.getOrNull(selectedIndex).orEmpty()

    FintechPreferenceRow(
        title = title,
        valuePill = currentText,
        icon = icon,
        iconTint = iconTint,
        iconBg = iconBg,
        isDark = isDark,
        onClick = { openPicker = true },
    )

    FintechDialog(
        show = openPicker,
        title = title,
        isDark = isDark,
        onDismissRequest = { openPicker = false },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items.forEachIndexed { idx, label ->
                val selected = idx == selectedIndex
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (selected) RasidSemanticColors.primaryBg(isDark) else RasidSemanticColors.subSurface(isDark),
                        )
                        .clickable {
                            onSelectedIndexChange(idx)
                            openPicker = false
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = label,
                        style = RasidTypography.body,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) RasidSemanticColors.primary(isDark) else RasidSemanticColors.textPrimary(isDark),
                        modifier = Modifier.weight(1f),
                    )
                    if (selected) {
                        Icon(
                            imageVector = AppIcons.Check,
                            contentDescription = null,
                            tint = RasidSemanticColors.primary(isDark),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun FintechCheckCircle(
    checked: Boolean,
    onToggle: (() -> Unit)?,
    isDark: Boolean,
    enabled: Boolean = true,
) {
    val bg = when {
        !enabled -> RasidSemanticColors.subSurface(isDark)
        checked -> RasidSemanticColors.primary(isDark)
        else -> Color.Transparent
    }
    val border = when {
        !enabled -> RasidSemanticColors.border(isDark)
        checked -> RasidSemanticColors.primary(isDark)
        else -> RasidSemanticColors.textMuted(isDark)
    }
    Box(
        modifier = Modifier
            .defaultMinSize(minWidth = 34.dp, minHeight = 34.dp)
            .clip(RoundedCornerShape(10.dp))
            .then(
                if (enabled && onToggle != null) {
                    Modifier.toggleable(value = checked, role = Role.Checkbox, onValueChange = { onToggle() })
                } else Modifier,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(bg)
                .border(1.4.dp, border, RoundedCornerShape(7.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) {
                Icon(
                    imageVector = AppIcons.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(13.dp),
                )
            }
        }
    }
}

@Composable
fun FintechDivider(isDark: Boolean, modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier,
        thickness = 0.75.dp,
        color = RasidSemanticColors.border(isDark),
    )
}

@Composable
fun FintechSectionTitle(
    title: String,
    isDark: Boolean,
    actionText: String? = null,
    onActionClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = RasidTypography.sectionHeader,
            color = RasidSemanticColors.textPrimary(isDark),
        )
        if (!actionText.isNullOrBlank() && onActionClick != null) {
            Text(
                text = actionText,
                style = RasidTypography.badge,
                color = RasidSemanticColors.primary(isDark),
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onActionClick)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }
    }
}

@Composable
fun FintechProgressSpinner(isDark: Boolean, modifier: Modifier = Modifier) {
    CircularProgressIndicator(
        modifier = modifier.size(28.dp),
        strokeWidth = 2.6.dp,
        color = RasidSemanticColors.primary(isDark),
        trackColor = RasidSemanticColors.primaryBg(isDark),
    )
}

/**
 * Clean Material 3 ModalBottomSheet styled as a crisp Fintech sheet (no MIUI chrome).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FintechBottomSheet(
    show: Boolean,
    title: String,
    isDark: Boolean,
    onDismissRequest: () -> Unit,
    subtitle: String? = null,
    endAction: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!show) return
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = RasidSemanticColors.cardSurface(isDark),
        contentColor = RasidSemanticColors.textPrimary(isDark),
        scrimColor = Color.Black.copy(alpha = 0.45f),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 6.dp)
                    .width(42.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(RasidSemanticColors.border(isDark)),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = DesignTokens.ScreenMargin),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = title,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black,
                        color = RasidSemanticColors.textPrimary(isDark),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = RasidTypography.caption,
                            color = RasidSemanticColors.textSecondary(isDark),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (endAction != null) endAction()
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.Button, onClick = onDismissRequest),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(RasidSemanticColors.subSurface(isDark)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = AppIcons.Close,
                                contentDescription = "إغلاق",
                                tint = RasidSemanticColors.textSecondary(isDark),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }

            content()
        }
    }
}

@Composable
fun FintechDialog(
    show: Boolean,
    title: String,
    isDark: Boolean,
    onDismissRequest: () -> Unit,
    summary: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!show) return
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            shape = RoundedCornerShape(DesignTokens.SheetRadius),
            color = RasidSemanticColors.cardSurface(isDark),
            shadowElevation = 18.dp,
            border = androidx.compose.foundation.BorderStroke(0.8.dp, RasidSemanticColors.border(isDark)),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 600.dp)
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = title,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Black,
                        color = RasidSemanticColors.textPrimary(isDark),
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.Button, onClick = onDismissRequest),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(RasidSemanticColors.subSurface(isDark)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = AppIcons.Close,
                                contentDescription = "إغلاق",
                                tint = RasidSemanticColors.textSecondary(isDark),
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
                if (!summary.isNullOrBlank()) {
                    Text(
                        text = summary,
                        style = RasidTypography.body,
                        color = RasidSemanticColors.textSecondary(isDark),
                    )
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    content = content,
                )
            }
        }
    }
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
        modifier = modifier.widthIn(max = 156.dp),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                    text = formatted,
                    color = textColor,
                    style = RasidTypography.rowAmount,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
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
                overflow = TextOverflow.Ellipsis,
            )
        } else if (showCurrency && currency.isNotEmpty()) {
            Text(
                text = currency,
                color = RasidSemanticColors.textMuted(isDark),
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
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
    val squircle = RoundedCornerShape(14.dp)
    Box(
        modifier = modifier
            .size(44.dp)
            .clip(squircle)
            .background(bgColor)
            .border(0.75.dp, textColor.copy(alpha = 0.16f), squircle),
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
    color: Color = Color.Unspecified,
    fontSizeSp: Float = 12.5f,
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Text(
            text = phone,
            color = color,
            fontFamily = ThmanyahSansFontFamily,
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
    val shape = RoundedCornerShape(50)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .then(
                if (!isDark) {
                    Modifier.shadow(4.dp, shape, clip = false, ambientColor = Color(0x100F172A), spotColor = Color(0x100F172A))
                } else Modifier,
            )
            .clip(shape)
            .background(RasidSemanticColors.cardSurface(isDark))
            .border(0.8.dp, RasidSemanticColors.border(isDark), shape)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = AppIcons.Search,
            contentDescription = null,
            tint = RasidSemanticColors.textMuted(isDark),
            modifier = Modifier.size(18.dp),
        )
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (query.isEmpty()) {
                Text(
                    text = placeholder,
                    style = RasidTypography.body,
                    color = RasidSemanticColors.textMuted(isDark),
                    maxLines = 1,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                cursorBrush = SolidColor(RasidSemanticColors.primary(isDark)),
                textStyle = TextStyle(
                    fontFamily = ThmanyahSansFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.sp,
                    color = RasidSemanticColors.textPrimary(isDark),
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (query.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(RasidSemanticColors.subSurface(isDark))
                    .clickable { onQueryChange("") },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = AppIcons.Close,
                    contentDescription = "مسح",
                    tint = RasidSemanticColors.textSecondary(isDark),
                    modifier = Modifier.size(13.dp),
                )
            }
        }
    }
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
        if (isDark) RasidSemanticColors.primary(true) else RasidPalette.HeroObsidianStartLight
    } else {
        RasidSemanticColors.cardSurface(isDark)
    }
    val fg = if (selected) Color.White else RasidSemanticColors.textSecondary(isDark)
    val border = if (selected) bg else RasidSemanticColors.border(isDark)

    Row(
        modifier = modifier
            .defaultMinSize(minHeight = 36.dp)
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(0.8.dp, border, RoundedCornerShape(50))
            .selectable(
                selected = selected,
                role = Role.Tab,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(
            text = if (count != null) "$label ($count)" else label,
            color = fg,
            fontFamily = ThmanyahSansFontFamily,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

data class LiquidNavTab(
    val title: String,
    val icon: ImageVector,
)

/**
 * Sleek Fintech Floating Capsule Navigation Bar matching modern Finance App / Wallet UI:
 * The active tab expands cleanly into a glowing white/primary pill with Icon + Label,
 * while inactive tabs rest as crisp monochrome icons so 5 tabs breathe effortlessly.
 */
@Composable
fun FintechFloatingNavBar(
    tabs: List<LiquidNavTab>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    isDark: Boolean,
    modifier: Modifier = Modifier,
) {
    val capsuleShape = RoundedCornerShape(34.dp)
    val capsuleBg = if (isDark) RasidPalette.NavCapsuleBgDark else RasidPalette.NavCapsuleBgLight
    val rimBrush = Brush.verticalGradient(
        colors = listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.05f)),
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = DesignTokens.ScreenMargin, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .shadow(
                    elevation = if (isDark) 22.dp else 18.dp,
                    shape = capsuleShape,
                    clip = false,
                    ambientColor = Color.Black.copy(alpha = if (isDark) 0.55f else 0.28f),
                    spotColor = Color.Black.copy(alpha = if (isDark) 0.55f else 0.28f),
                )
                .clip(capsuleShape)
                .background(capsuleBg)
                .border(0.9.dp, rimBrush, capsuleShape)
                .padding(5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            tabs.forEachIndexed { idx, tab ->
                val isSelected = idx == selectedIndex
                val interactionSource = remember { MutableInteractionSource() }
                val isPressed by interactionSource.collectIsPressedAsState()

                val weightVal by animateFloatAsState(
                    targetValue = if (isSelected) 1.75f else 0.9f,
                    animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
                    label = "nav_weight_$idx",
                )
                val itemScale by animateFloatAsState(
                    targetValue = if (isPressed) 0.93f else 1f,
                    animationSpec = spring(dampingRatio = 0.7f, stiffness = 480f),
                    label = "nav_scale_$idx",
                )
                val pillBg by animateColorAsState(
                    targetValue = when {
                        isSelected && isDark -> RasidSemanticColors.primary(true)
                        isSelected -> Color.White
                        else -> Color.Transparent
                    },
                    animationSpec = tween(200),
                    label = "nav_pill_bg_$idx",
                )
                val fg by animateColorAsState(
                    targetValue = when {
                        isSelected && isDark -> Color.White
                        isSelected -> RasidPalette.HeroObsidianStartLight
                        else -> Color.White.copy(alpha = 0.65f)
                    },
                    animationSpec = tween(180),
                    label = "nav_fg_$idx",
                )

                Row(
                    modifier = Modifier
                        .weight(weightVal)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(28.dp))
                        .background(pillBg)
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
                        }
                        .padding(horizontal = if (isSelected) 10.dp else 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.title,
                        tint = fg,
                        modifier = Modifier.size(19.dp),
                    )
                    if (isSelected) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = tab.title,
                            color = fg,
                            fontFamily = ThmanyahSansFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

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
                    else -> RasidPalette.HeroObsidianStartLight
                }
                val fg = if (banner.isError) RasidSemanticColors.oweText(isDark) else Color.White
                val iconTint = if (banner.isError) fg else RasidPalette.CreditDark

                Row(
                    modifier = Modifier
                        .semantics { liveRegion = LiveRegionMode.Polite }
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
                        fontFamily = ThmanyahSansFontFamily,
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
                .padding(vertical = 36.dp, horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(18.dp))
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
                textAlign = TextAlign.Center,
            )
            if (actionLabel != null && onAction != null) {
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
