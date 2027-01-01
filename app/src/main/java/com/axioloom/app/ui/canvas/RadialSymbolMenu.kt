package com.axioloom.app.ui.canvas

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.axioloom.app.ui.theme.UmbraMotion
import com.axioloom.app.ui.theme.UmbraTheme
import com.axioloom.app.ui.theme.rememberReducedMotion
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

data class RadialMenuItem(
    val label: String,
    val templateLatex: String
)

val RADIAL_MENU_ITEMS = listOf(
    RadialMenuItem("∫", "\\int_{0}^{1} x^2 d x ="),
    RadialMenuItem("d/dx", "\\frac{d}{d x}(x^3) ="),
    RadialMenuItem("∑", "\\sum_{n=1}^{10} n ="),
    RadialMenuItem("[M]", "\\begin{bmatrix} 1 & 0 \\\\ 0 & 1 \\end{bmatrix}"),
    RadialMenuItem("ℒ", "\\mathcal{L}\\{e^{-2t}\\} ="),
    RadialMenuItem("H(s)", "H(s) = \\frac{10}{s + 2}"),
    RadialMenuItem("||", "R_1 \\parallel R_2 ="),
    RadialMenuItem("lim", "\\lim_{x \\to 0} \\frac{\\sin x}{x} =")
)

@Composable
fun RadialSymbolMenu(
    screenCenter: Offset,
    worldCenter: Offset,
    onSelectTemplate: (String, Offset) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = UmbraTheme.colors
    val reducedMotion = rememberReducedMotion()
    var revealed by remember { mutableStateOf(false) }
    var hoveredIndex by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(Unit) { revealed = true }

    val scale by animateFloatAsState(
        targetValue = if (revealed || reducedMotion) 1f else 0.92f,
        animationSpec = UmbraMotion.pressSpring(reducedMotion),
        label = "radialScale"
    )
    val alpha by animateFloatAsState(
        targetValue = if (revealed) 1f else 0f,
        animationSpec = UmbraMotion.enterSpec(reducedMotion),
        label = "radialAlpha"
    )

    val currentOnSelect by rememberUpdatedState(onSelectTemplate)
    val currentOnDismiss by rememberUpdatedState(onDismiss)

    BackHandler(onBack = onDismiss)

    fun hitSector(pos: Offset, width: Int, height: Int, rInner: Float, rOuter: Float, rimPx: Float): Int? {
        val cx = if (width > 2 * rOuter) screenCenter.x.coerceIn(rOuter, width - rOuter) else width / 2f
        val cy = if (height > 2 * rOuter) screenCenter.y.coerceIn(rOuter, height - rOuter) else height / 2f
        val dx = pos.x - cx
        val dy = pos.y - cy
        val dist = hypot(dx, dy)
        if (dist < rInner || dist > rOuter + rimPx) return null
        val angleDeg = (atan2(dy, dx) * 180.0 / PI + 360.0) % 360.0
        val sliceDeg = 360.0 / RADIAL_MENU_ITEMS.size
        return ((angleDeg + sliceDeg / 2.0) % 360.0 / sliceDeg).toInt()
            .coerceIn(0, RADIAL_MENU_ITEMS.size - 1)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { this.alpha = alpha }
            .semantics { contentDescription = "Symbol template radial menu. Press back or tap center to dismiss." }
            .pointerInput(screenCenter, worldCenter) {
                awaitEachGesture {
                    val maxRadius = minOf(size.width, size.height) / 2f - 8.dp.toPx()
                    val rOuter = minOf(112.dp.toPx(), maxRadius.coerceAtLeast(40.dp.toPx()))
                    val rInner = minOf(34.dp.toPx(), rOuter * 0.34f)
                    val rimPx = 6.dp.toPx()
                    var cancelled = false
                    var lastPos = Offset.Zero
                    try {
                        val down = awaitFirstDown()
                        down.consume()
                        lastPos = down.position
                        hoveredIndex = hitSector(lastPos, size.width, size.height, rInner, rOuter, rimPx)
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null || change.isConsumed) {
                                cancelled = true
                                break
                            }
                            lastPos = change.position
                            hoveredIndex = hitSector(lastPos, size.width, size.height, rInner, rOuter, rimPx)
                            change.consume()
                            if (!change.pressed) break
                        }
                    } finally {
                        hoveredIndex = null
                    }
                    if (!cancelled) {
                        val chosen = hitSector(lastPos, size.width, size.height, rInner, rOuter, rimPx)
                        if (chosen != null) {
                            currentOnSelect(RADIAL_MENU_ITEMS[chosen].templateLatex, worldCenter)
                        } else {
                            currentOnDismiss()
                        }
                    }
                }
            }
    ) {
        val textPrimaryArgb = colors.textPrimary.toArgb()
        val textAmberArgb = colors.accentAmber.toArgb()
        val textDangerArgb = colors.accentDanger.toArgb()

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
        ) {
            val maxRadius = minOf(size.width, size.height) / 2f - 8.dp.toPx()
            val rOuter = minOf(112.dp.toPx(), maxRadius.coerceAtLeast(40.dp.toPx()))
            val rInner = minOf(34.dp.toPx(), rOuter * 0.34f)
            val cx = if (size.width > 2 * rOuter) screenCenter.x.coerceIn(rOuter, size.width - rOuter) else size.width / 2f
            val cy = if (size.height > 2 * rOuter) screenCenter.y.coerceIn(rOuter, size.height - rOuter) else size.height / 2f
            val numSlices = RADIAL_MENU_ITEMS.size
            val sliceDeg = 360.0 / numSlices

            // Subtle matte scrim ring behind sectors
            drawCircle(
                color = colors.bgRecessed.copy(alpha = 0.72f),
                radius = rOuter + 6.dp.toPx(),
                center = Offset(cx, cy)
            )

            for (i in 0 until numSlices) {
                val startAngle = (i * sliceDeg - sliceDeg / 2.0).toFloat()
                val sweepAngle = (sliceDeg - 1.5).toFloat()
                val isHovered = hoveredIndex == i
                val fillColor = if (isHovered) colors.bgActiveAmber else colors.bgElevated
                val strokeColor = if (isHovered) colors.accentAmber else colors.borderSubtle

                val path = Path().apply {
                    val startRad = startAngle * PI / 180.0
                    val endRad = (startAngle + sweepAngle) * PI / 180.0
                    moveTo((cx + rInner * cos(startRad)).toFloat(), (cy + rInner * sin(startRad)).toFloat())
                    lineTo((cx + rOuter * cos(startRad)).toFloat(), (cy + rOuter * sin(startRad)).toFloat())
                    arcTo(
                        rect = Rect(cx - rOuter, cy - rOuter, cx + rOuter, cy + rOuter),
                        startAngleDegrees = startAngle,
                        sweepAngleDegrees = sweepAngle,
                        forceMoveTo = false
                    )
                    lineTo((cx + rInner * cos(endRad)).toFloat(), (cy + rInner * sin(endRad)).toFloat())
                    arcTo(
                        rect = Rect(cx - rInner, cy - rInner, cx + rInner, cy + rInner),
                        startAngleDegrees = startAngle + sweepAngle,
                        sweepAngleDegrees = -sweepAngle,
                        forceMoveTo = false
                    )
                    close()
                }

                drawPath(path = path, color = fillColor)
                drawPath(path = path, color = strokeColor, style = Stroke(width = 1.dp.toPx()))

                val midAngleRad = (i * sliceDeg) * PI / 180.0
                val labelR = (rInner + rOuter) / 2f
                val tx = (cx + labelR * cos(midAngleRad)).toFloat()
                val ty = (cy + labelR * sin(midAngleRad)).toFloat()

                drawIntoCanvas { canvas ->
                    val paint = android.graphics.Paint().apply {
                        color = if (isHovered) textAmberArgb else textPrimaryArgb
                        textSize = 13.sp.toPx()
                        isAntiAlias = true
                        textAlign = android.graphics.Paint.Align.CENTER
                        typeface = android.graphics.Typeface.MONOSPACE
                    }
                    val textOffsetY = -(paint.ascent() + paint.descent()) / 2f
                    canvas.nativeCanvas.drawText(RADIAL_MENU_ITEMS[i].label, tx, ty + textOffsetY, paint)
                }
            }

            // Center close disc
            drawCircle(color = colors.bgSurface, radius = rInner, center = Offset(cx, cy))
            drawCircle(
                color = colors.borderDanger,
                radius = rInner,
                center = Offset(cx, cy),
                style = Stroke(width = 1.dp.toPx())
            )
            drawIntoCanvas { canvas ->
                val paint = android.graphics.Paint().apply {
                    color = textDangerArgb
                    textSize = 13.sp.toPx()
                    isAntiAlias = true
                    textAlign = android.graphics.Paint.Align.CENTER
                    typeface = android.graphics.Typeface.MONOSPACE
                }
                val textOffsetY = -(paint.ascent() + paint.descent()) / 2f
                canvas.nativeCanvas.drawText("ESC", cx, cy + textOffsetY, paint)
            }
        }
    }
}
