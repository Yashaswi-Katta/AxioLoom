package com.axioloom.app.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class UmbraButtonVariant { NEUTRAL, PRIMARY, DANGER }

/** GPU-only subtle spring press compression (0.97f), respecting system reduced motion. */
@Composable
fun Modifier.umbraPressScale(
    interactionSource: MutableInteractionSource,
    enabled: Boolean = true,
    pressedScale: Float = 0.97f
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val reducedMotion = rememberReducedMotion()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled && !reducedMotion) pressedScale else 1f,
        animationSpec = UmbraMotion.pressSpring(reducedMotion),
        label = "umbraPressScale"
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/** Crisp vertical 1px structural hairline rule for inline chrome separation. */
@Composable
fun UmbraVerticalRule(
    height: Dp = 20.dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .width(1.dp)
            .height(height)
            .background(UmbraTheme.colors.borderHairline)
    )
}

/** Crisp horizontal 1px structural hairline rule. */
@Composable
fun UmbraHorizontalRule(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(UmbraTheme.colors.borderHairline)
    )
}

/**
 * Corner L-bracket registration ticks framing technical canvas wells.
 * Drawn as a non-interactive overlay so internal layouts never shift.
 */
@Composable
fun UmbraRegistrationBrackets(
    modifier: Modifier = Modifier,
    armLength: Dp = 8.dp,
    color: Color = UmbraTheme.colors.gridCrosshair
) {
    Canvas(modifier = modifier) {
        val s = 1.dp.toPx()
        val arm = armLength.toPx()
        val half = s / 2f
        val r = size.width - half
        val b = size.height - half
        // Top-left
        drawLine(color, Offset(half, half + arm), Offset(half, half), s, StrokeCap.Square)
        drawLine(color, Offset(half, half), Offset(half + arm, half), s, StrokeCap.Square)
        // Top-right
        drawLine(color, Offset(r - arm, half), Offset(r, half), s, StrokeCap.Square)
        drawLine(color, Offset(r, half), Offset(r, half + arm), s, StrokeCap.Square)
        // Bottom-left
        drawLine(color, Offset(half, b - arm), Offset(half, b), s, StrokeCap.Square)
        drawLine(color, Offset(half, b), Offset(half + arm, b), s, StrokeCap.Square)
        // Bottom-right
        drawLine(color, Offset(r - arm, b), Offset(r, b), s, StrokeCap.Square)
        drawLine(color, Offset(r, b), Offset(r, b - arm), s, StrokeCap.Square)
    }
}

/**
 * Architectural horizontal tab with no outer box border and an animated 2dp
 * bottom amber underline flush against the section hairline.
 */
@Composable
fun UmbraToolTab(
    label: String,
    isActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: (@Composable (tint: Color) -> Unit)? = null
) {
    val colors = UmbraTheme.colors
    val reducedMotion = rememberReducedMotion()
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()

    val textColor by animateColorAsState(
        targetValue = if (isActive || focused) colors.textPrimary else colors.textSecondary,
        animationSpec = UmbraMotion.latchColorSpec(reducedMotion),
        label = "tabText"
    )
    val iconColor by animateColorAsState(
        targetValue = if (isActive) colors.accentAmber else colors.textSecondary,
        animationSpec = UmbraMotion.latchColorSpec(reducedMotion),
        label = "tabIcon"
    )
    val underlineHeight by animateDpAsState(
        targetValue = if (isActive) 2.dp else 0.dp,
        animationSpec = UmbraMotion.latchColorSpec(reducedMotion),
        label = "tabUnderline"
    )

    Box(
        modifier = modifier
            .fillMaxHeight()
            .defaultMinSize(minWidth = 48.dp)
            .width(IntrinsicSize.Max)
            .umbraPressScale(interactionSource)
            .then(
                if (focused) Modifier.border(1.dp, colors.borderFocus, RoundedCornerShape(UmbraRadii.Xs))
                else Modifier
            )
            .semantics {
                selected = isActive
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = onClick
            )
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            icon?.invoke(iconColor)
            Text(
                text = label,
                color = textColor,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (isActive) FontWeight.Medium else FontWeight.Normal,
                maxLines = 1
            )
        }
        if (underlineHeight > 0.dp) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(underlineHeight)
                    .background(colors.accentAmber)
            )
        }
    }
}

/**
 * Swiss-grid latched control tile with 3dp solid amber left bar on active state
 * and compensated padding (14dp -> 12dp) so text and icons never jitter.
 */
@Composable
fun UmbraTile(
    label: String,
    isActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 44.dp,
    icon: (@Composable (tint: Color) -> Unit)? = null
) {
    val colors = UmbraTheme.colors
    val reducedMotion = rememberReducedMotion()
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()

    val bgColor by animateColorAsState(
        targetValue = if (isActive) colors.bgActiveAmber else colors.bgSurface,
        animationSpec = UmbraMotion.latchColorSpec(reducedMotion),
        label = "tileBg"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            focused -> colors.borderFocus
            isActive -> colors.borderAmber
            else -> colors.borderSubtle
        },
        animationSpec = UmbraMotion.latchColorSpec(reducedMotion),
        label = "tileBorder"
    )
    val textColor by animateColorAsState(
        targetValue = if (isActive) colors.textPrimary else colors.textSecondary,
        animationSpec = UmbraMotion.latchColorSpec(reducedMotion),
        label = "tileText"
    )
    val iconColor by animateColorAsState(
        targetValue = if (isActive) colors.accentAmber else colors.textSecondary,
        animationSpec = UmbraMotion.latchColorSpec(reducedMotion),
        label = "tileIcon"
    )
    val latchWidth by animateDpAsState(
        targetValue = if (isActive) 3.dp else 0.dp,
        animationSpec = UmbraMotion.latchColorSpec(reducedMotion),
        label = "tileLatch"
    )

    val shape = RoundedCornerShape(UmbraRadii.Sm)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .height(height)
            .umbraPressScale(interactionSource)
            .background(bgColor, shape)
            .border(1.dp, borderColor, shape)
            .semantics { selected = isActive }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = onClick
            )
    ) {
        if (latchWidth > 0.dp) {
            Box(
                modifier = Modifier
                    .width(latchWidth)
                    .fillMaxHeight()
                    .background(
                        colors.accentAmber,
                        RoundedCornerShape(topStart = UmbraRadii.Sm, bottomStart = UmbraRadii.Sm)
                    )
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(
                start = (14.dp - latchWidth).coerceAtLeast(0.dp),
                end = 14.dp
            )
        ) {
            icon?.invoke(iconColor)
            Text(
                text = label,
                color = textColor,
                fontSize = 12.sp,
                fontWeight = if (isActive) FontWeight.Medium else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Compact flat selectable chip replacing rounded Material FilterChip.
 * Zero elevation, 3dp micro-chamfered radius, surgical amber latch wash when selected.
 */
@Composable
fun UmbraChip(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    mono: Boolean = false
) {
    val colors = UmbraTheme.colors
    val reducedMotion = rememberReducedMotion()
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()

    val bg by animateColorAsState(
        targetValue = if (isSelected) colors.bgActiveAmber else colors.bgSurface,
        animationSpec = UmbraMotion.latchColorSpec(reducedMotion),
        label = "chipBg"
    )
    val border by animateColorAsState(
        targetValue = when {
            focused -> colors.borderFocus
            isSelected -> colors.borderAmber
            else -> colors.borderSubtle
        },
        animationSpec = UmbraMotion.latchColorSpec(reducedMotion),
        label = "chipBorder"
    )
    val fg by animateColorAsState(
        targetValue = if (isSelected) colors.accentAmber else colors.textSecondary,
        animationSpec = UmbraMotion.latchColorSpec(reducedMotion),
        label = "chipFg"
    )
    val shape = RoundedCornerShape(UmbraRadii.Sm)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .height(28.dp)
            .umbraPressScale(interactionSource)
            .background(bg, shape)
            .border(1.dp, border, shape)
            .semantics { selected = isSelected }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 8.dp)
    ) {
        if (isSelected) {
            Box(
                modifier = Modifier
                    .size(4.dp)
                    .background(colors.accentAmber, CircleShape)
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = label,
            color = fg,
            style = if (mono) UmbraTextStyles.Readout.copy(fontSize = 11.sp) else MaterialTheme.typography.labelMedium,
            fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Flat matte Umbra action button (zero solid accent flood fills!).
 * Semantic variants communicate emphasis via subtle wash, 1dp border, and crisp label color.
 */
@Composable
fun UmbraActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: UmbraButtonVariant = UmbraButtonVariant.NEUTRAL,
    enabled: Boolean = true,
    leadingIcon: (@Composable (tint: Color) -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
) {
    val colors = UmbraTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()

    val bg = when {
        !enabled -> colors.bgSurface
        variant == UmbraButtonVariant.PRIMARY -> colors.bgActiveAmber
        variant == UmbraButtonVariant.DANGER -> colors.bgActiveDanger
        else -> colors.bgSurface
    }
    val border = when {
        !enabled -> colors.borderHairline
        focused -> colors.borderFocus
        variant == UmbraButtonVariant.PRIMARY -> colors.borderAmber
        variant == UmbraButtonVariant.DANGER -> colors.borderDanger
        else -> colors.borderSubtle
    }
    val fg = when {
        !enabled -> colors.textMuted
        variant == UmbraButtonVariant.PRIMARY -> colors.accentAmber
        variant == UmbraButtonVariant.DANGER -> colors.accentDanger
        else -> colors.textPrimary
    }
    val shape = RoundedCornerShape(UmbraRadii.Sm)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .defaultMinSize(minHeight = 32.dp)
            .umbraPressScale(interactionSource, enabled = enabled)
            .background(bg, shape)
            .border(1.dp, border, shape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .padding(contentPadding)
    ) {
        if (leadingIcon != null) {
            leadingIcon(fg)
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = label,
            color = fg,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Accessible square utility icon button with 1dp border and press spring. */
@Composable
fun UmbraIconButton(
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    active: Boolean = false,
    visualSize: Dp = 28.dp,
    icon: @Composable (tint: Color) -> Unit
) {
    val colors = UmbraTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()

    val bg = if (active) colors.bgActiveAmber else colors.bgSurface
    val border = when {
        !enabled -> colors.borderHairline
        focused -> colors.borderFocus
        active -> colors.borderAmber
        else -> colors.borderSubtle
    }
    val tint = when {
        !enabled -> colors.textMuted.copy(alpha = 0.55f)
        active -> colors.accentAmber
        else -> colors.textPrimary
    }
    val shape = RoundedCornerShape(UmbraRadii.Sm)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(visualSize)
            .umbraPressScale(interactionSource, enabled = enabled)
            .background(bg, shape)
            .border(1.dp, border, shape)
            .semantics { this.contentDescription = contentDescription }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
    ) {
        icon(tint)
    }
}

/** Framed Umbra status/mode pill with solid 6dp indicator dot and 3dp radius. */
@Composable
fun UmbraStatusPill(
    label: String,
    dotColor: Color,
    textColor: Color,
    bgColor: Color,
    borderColor: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val shape = RoundedCornerShape(UmbraRadii.Sm)
    val base = modifier
        .height(28.dp)
        .then(if (onClick != null) Modifier.umbraPressScale(interactionSource) else Modifier)
        .background(bgColor, shape)
        .border(1.dp, if (focused) UmbraTheme.colors.borderFocus else borderColor, shape)
        .then(
            if (onClick != null) Modifier.clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            ) else Modifier
        )
        .padding(horizontal = 8.dp)

    Row(
        modifier = base,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(5.dp)
                .background(dotColor, CircleShape)
        )
        Text(
            text = label,
            color = textColor,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

/** Framed recessed inspection well with italic serif prefix and uppercase monospace taxonomy. */
@Composable
fun UmbraPanelWell(
    taxonomyLabel: String,
    modifier: Modifier = Modifier,
    symbolicPrefix: String = "fx",
    statusColor: Color = UmbraTheme.colors.accentGreen,
    content: @Composable () -> Unit
) {
    val colors = UmbraTheme.colors
    val shape = RoundedCornerShape(UmbraRadii.Md)
    Column(
        modifier = modifier
            .background(colors.bgRecessed, shape)
            .border(1.dp, colors.borderSubtle, shape)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = symbolicPrefix,
                    color = colors.textSecondary,
                    style = UmbraTextStyles.SymbolicPrefix
                )
                UmbraVerticalRule(height = 14.dp)
                Text(
                    text = taxonomyLabel,
                    color = colors.textMuted,
                    style = UmbraTextStyles.Telemetry,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(statusColor, CircleShape)
            )
        }
        UmbraHorizontalRule()
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(8.dp)
        ) {
            content()
        }
    }
}

/** Architectural empty state with geometric wireframe glyph and two crisp centered lines. */
@Composable
fun UmbraEmptyState(
    primaryMessage: String,
    secondaryMessage: String? = null,
    modifier: Modifier = Modifier
) {
    val colors = UmbraTheme.colors
    Column(
        modifier = modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        EmptyCanvasIcon(size = 28.dp, tint = colors.gridCrosshair)
        Spacer(Modifier.height(12.dp))
        Text(
            text = primaryMessage,
            color = colors.textSecondary,
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center
        )
        if (!secondaryMessage.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = secondaryMessage,
                color = colors.textMuted,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamilySansDefault,
                    letterSpacing = 0.1.sp
                ),
                textAlign = TextAlign.Center
            )
        }
    }
}

private val FontFamilySansDefault = androidx.compose.ui.text.font.FontFamily.SansSerif

/** Umbra slider color preset using flat matte tracks and amber active indicator. */
@Composable
fun umbraSliderColors() = SliderDefaults.colors(
    thumbColor = UmbraTheme.colors.accentAmber,
    activeTrackColor = UmbraTheme.colors.accentAmber,
    inactiveTrackColor = UmbraTheme.colors.borderSubtle,
    activeTickColor = UmbraTheme.colors.accentAmberDim,
    inactiveTickColor = UmbraTheme.colors.borderFocus
)

/** Consistent Umbra-styled AlertDialog wrapper with zero elevation and 1dp crisp frame. */
@Composable
fun UmbraAlertDialog(
    onDismissRequest: () -> Unit,
    title: String,
    taxonomy: String? = null,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val colors = UmbraTheme.colors
    AlertDialog(
        onDismissRequest = onDismissRequest,
        containerColor = colors.bgElevated,
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(UmbraRadii.Md),
        modifier = Modifier.border(1.dp, colors.borderSubtle, RoundedCornerShape(UmbraRadii.Md)),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (taxonomy != null) {
                    Text(
                        text = taxonomy,
                        color = colors.textMuted,
                        style = UmbraTextStyles.Taxonomy
                    )
                }
                Text(
                    text = title,
                    color = colors.textPrimary,
                    style = MaterialTheme.typography.titleMedium
                )
            }
        },
        text = {
            CompositionLocalProvider(LocalContentColor provides colors.textSecondary) {
                content()
            }
        },
        confirmButton = confirmButton,
        dismissButton = dismissButton
    )
}
