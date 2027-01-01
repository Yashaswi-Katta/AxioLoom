package com.axioloom.app.ui.canvas

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.axioloom.app.domain.dag.FastNumericPropagator
import com.axioloom.app.domain.evaluator.FastPlotEvaluator
import com.axioloom.app.domain.model.MathIntent
import com.axioloom.app.ui.theme.CloseIcon
import com.axioloom.app.ui.theme.MinusIcon
import com.axioloom.app.ui.theme.PlusIcon
import com.axioloom.app.ui.theme.ResetIcon
import com.axioloom.app.ui.theme.UmbraChip
import com.axioloom.app.ui.theme.UmbraHorizontalRule
import com.axioloom.app.ui.theme.UmbraIconButton
import com.axioloom.app.ui.theme.UmbraRadii
import com.axioloom.app.ui.theme.UmbraRegistrationBrackets
import com.axioloom.app.ui.theme.UmbraTextStyles
import com.axioloom.app.ui.theme.UmbraTheme
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

enum class PlotCoordinateMode {
    CARTESIAN,
    POLAR,
    PARAMETRIC
}

/**
 * 60fps Umbra 2D multi-coordinate function plotter.
 * Supports Cartesian, Polar, and Parametric modes with live touch scrubbing.
 */
@Composable
fun FunctionPlotCard(
    functionDef: MathIntent.FunctionDef,
    boundValues: Map<String, Double> = emptyMap(),
    allFunctions: List<MathIntent.FunctionDef> = emptyList(),
    onDismiss: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = UmbraTheme.colors
    val paramName = functionDef.params.firstOrNull() ?: "x"
    val isPolarDefault = functionDef.funcName.equals("r", ignoreCase = true) ||
        paramName in setOf("theta", "\\theta", "θ")

    var coordMode by remember(functionDef.funcName) {
        mutableStateOf(if (isPolarDefault) PlotCoordinateMode.POLAR else PlotCoordinateMode.CARTESIAN)
    }

    var xMin by remember(functionDef.funcName) { mutableDoubleStateOf(-10.0) }
    var xMax by remember(functionDef.funcName) { mutableDoubleStateOf(10.0) }
    var scrubParam by remember(functionDef.funcName) { mutableStateOf<Double?>(null) }

    val parametricYDef = remember(functionDef, allFunctions, paramName) {
        if (functionDef.funcName.equals("x", ignoreCase = true)) {
            allFunctions.firstOrNull {
                it.funcName.equals("y", ignoreCase = true) && it.params.firstOrNull() == paramName
            }
        } else null
    }
    LaunchedEffect(parametricYDef) {
        if (coordMode == PlotCoordinateMode.PARAMETRIC && parametricYDef == null) {
            coordMode = PlotCoordinateMode.CARTESIAN
        }
    }

    val functionMap = remember(allFunctions) { allFunctions.associateBy { it.funcName } }
    val cartesianPoints = remember(functionDef, boundValues, functionMap, xMin, xMax) {
        if (xMin.isFinite() && xMax.isFinite() && xMin < xMax) {
            FastPlotEvaluator.sample(
                expr = functionDef.body,
                paramName = paramName,
                xMin = xMin,
                xMax = xMax,
                sampleCount = 180,
                bindings = boundValues,
                functions = functionMap
            )
        } else emptyList()
    }
    val polarPoints = remember(functionDef, boundValues, functionMap) {
        FastPlotEvaluator.samplePolar(
            expr = functionDef.body,
            paramName = paramName,
            sampleCount = 360,
            bindings = boundValues,
            functions = functionMap
        )
    }
    val parametricPoints = remember(functionDef, parametricYDef, boundValues, functionMap) {
        if (parametricYDef != null) {
            FastPlotEvaluator.sampleParametric(
                xExpr = functionDef.body,
                yExpr = parametricYDef.body,
                paramName = paramName,
                sampleCount = 200,
                bindings = boundValues,
                functions = functionMap
            )
        } else emptyList()
    }

    val validY = cartesianPoints.mapNotNull { if (it.second.isFinite() && abs(it.second) < 1e150) it.second else null }
    val rawYMin = if (validY.isNotEmpty()) validY.minOrNull() ?: -10.0 else -10.0
    val rawYMax = if (validY.isNotEmpty()) validY.maxOrNull() ?: 10.0 else 10.0
    val ySpan = rawYMax - rawYMin
    val yPadding = if (ySpan.isFinite() && ySpan > 0.0) max(ySpan * 0.12, abs(rawYMax) * 1e-6) else max(2.0, abs(rawYMax) * 0.1)
    val yMin = rawYMin - yPadding
    val yMax = rawYMax + yPadding

    val scrubValue = scrubParam?.let { sx ->
        FastPlotEvaluator.evaluate(functionDef.body, mapOf(paramName to sx), boundValues, functionMap)
    }

    val outerShape = RoundedCornerShape(UmbraRadii.Md)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.bgSurface, outerShape)
            .border(1.dp, colors.borderSubtle, outerShape)
    ) {
        // Header band
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f, fill = false).padding(end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "PLOT  /  ${coordMode.name}",
                    color = colors.textMuted,
                    style = UmbraTextStyles.Taxonomy,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${functionDef.funcName}($paramName)",
                    color = colors.accentAmber,
                    style = UmbraTextStyles.SymbolicPrefix.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (coordMode == PlotCoordinateMode.CARTESIAN) {
                    UmbraIconButton(
                        contentDescription = "Zoom in",
                        visualSize = 26.dp,
                        onClick = {
                            val span = ((xMax - xMin) * 0.75).coerceIn(1e-6, 1e9)
                            val mid = (xMin + xMax) / 2.0
                            xMin = mid - span / 2.0
                            xMax = mid + span / 2.0
                            scrubParam = scrubParam?.coerceIn(xMin, xMax)
                        }
                    ) { tint -> PlusIcon(size = 12.dp, tint = tint) }
                    UmbraIconButton(
                        contentDescription = "Zoom out",
                        visualSize = 26.dp,
                        onClick = {
                            val span = ((xMax - xMin) * 1.33).coerceIn(1e-6, 1e9)
                            val mid = (xMin + xMax) / 2.0
                            xMin = mid - span / 2.0
                            xMax = mid + span / 2.0
                            scrubParam = scrubParam?.coerceIn(xMin, xMax)
                        }
                    ) { tint -> MinusIcon(size = 12.dp, tint = tint) }
                    UmbraIconButton(
                        contentDescription = "Reset plot bounds",
                        visualSize = 26.dp,
                        onClick = { xMin = -10.0; xMax = 10.0; scrubParam = null }
                    ) { tint -> ResetIcon(size = 12.dp, tint = tint) }
                }
                UmbraIconButton(
                    contentDescription = "Close plot",
                    visualSize = 26.dp,
                    onClick = onDismiss
                ) { tint -> CloseIcon(size = 12.dp, tint = tint) }
            }
        }
        UmbraHorizontalRule()

        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Coordinate mode chips + live scrub readout
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    UmbraChip(
                        label = "Cartesian",
                        isSelected = coordMode == PlotCoordinateMode.CARTESIAN,
                        onClick = { coordMode = PlotCoordinateMode.CARTESIAN }
                    )
                    UmbraChip(
                        label = "Polar",
                        isSelected = coordMode == PlotCoordinateMode.POLAR,
                        onClick = { coordMode = PlotCoordinateMode.POLAR }
                    )
                    if (parametricYDef != null) {
                        UmbraChip(
                            label = "Parametric",
                            isSelected = coordMode == PlotCoordinateMode.PARAMETRIC,
                            onClick = { coordMode = PlotCoordinateMode.PARAMETRIC }
                        )
                    }
                }

                if (coordMode == PlotCoordinateMode.CARTESIAN && scrubParam != null && scrubValue != null && scrubValue.isFinite()) {
                    Text(
                        text = "(${FastNumericPropagator.formatSignificant(scrubParam!!, 3)}, ${FastNumericPropagator.formatSignificant(scrubValue, 3)})",
                        color = colors.accentAmber,
                        style = UmbraTextStyles.Readout.copy(fontSize = 10.sp),
                        modifier = Modifier.padding(start = 6.dp)
                    )
                }
            }

            // Recessed plot well with registration L-brackets
            val wellShape = RoundedCornerShape(UmbraRadii.Xs)
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(wellShape)
                    .background(colors.bgRecessed, wellShape)
                    .border(1.dp, colors.borderHairline, wellShape)
                    .pointerInput(coordMode, xMin, xMax) {
                        detectTapGestures { offset ->
                            if (coordMode == PlotCoordinateMode.CARTESIAN && size.width > 0) {
                                scrubParam = xMin + (offset.x / size.width.toFloat()) * (xMax - xMin)
                            }
                        }
                    }
                    .pointerInput(coordMode, xMin, xMax) {
                        detectHorizontalDragGestures(
                            onHorizontalDrag = { change, _ ->
                                if (coordMode == PlotCoordinateMode.CARTESIAN && size.width > 0) {
                                    scrubParam = (xMin + (change.position.x / size.width.toFloat()) * (xMax - xMin)).coerceIn(xMin, xMax)
                                }
                            },
                            onDragEnd = { scrubParam = null },
                            onDragCancel = { scrubParam = null }
                        )
                    }
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    if (w <= 0f || h <= 0f) return@Canvas

                    when (coordMode) {
                        PlotCoordinateMode.CARTESIAN -> {
                            if (xMax <= xMin || yMax <= yMin) return@Canvas
                            fun worldX(x: Double): Float = ((x - xMin) / (xMax - xMin) * w).toFloat()
                            fun worldY(y: Double): Float = ((yMax - y) / (yMax - yMin) * h).toFloat()

                            for (i in 0..6) {
                                val sx = worldX(xMin + i * (xMax - xMin) / 6.0)
                                drawLine(colors.borderHairline, Offset(sx, 0f), Offset(sx, h), 1f)
                            }
                            for (i in 0..4) {
                                val sy = worldY(yMin + i * (yMax - yMin) / 4.0)
                                drawLine(colors.borderHairline, Offset(0f, sy), Offset(w, sy), 1f)
                            }
                            if (0.0 in xMin..xMax) {
                                val zx = worldX(0.0)
                                drawLine(colors.gridCrosshair, Offset(zx, 0f), Offset(zx, h), 1.25f)
                            }
                            if (0.0 in yMin..yMax) {
                                val zy = worldY(0.0)
                                drawLine(colors.gridCrosshair, Offset(0f, zy), Offset(w, zy), 1.25f)
                            }

                            val path = Path()
                            var inSeg = false
                            var prevY = 0.0
                            val plotYSpan = yMax - yMin
                            for (pt in cartesianPoints) {
                                val x = pt.first
                                val y = pt.second
                                if (y.isFinite() && abs(y) < 1e150 && y in (yMin - plotYSpan * 10.0)..(yMax + plotYSpan * 10.0)) {
                                    val sx = worldX(x)
                                    val sy = worldY(y)
                                    val jumpedAsymptote = inSeg && (y * prevY < 0.0) && abs(y - prevY) > plotYSpan * 2.0
                                    if (!sx.isFinite() || !sy.isFinite() || jumpedAsymptote) {
                                        if (sx.isFinite() && sy.isFinite()) {
                                            path.moveTo(sx, sy.coerceIn(-50f, h + 50f))
                                            inSeg = true
                                        } else {
                                            inSeg = false
                                        }
                                    } else if (!inSeg) {
                                        path.moveTo(sx, sy.coerceIn(-50f, h + 50f))
                                        inSeg = true
                                    } else {
                                        path.lineTo(sx, sy.coerceIn(-50f, h + 50f))
                                    }
                                    prevY = y
                                } else {
                                    inSeg = false
                                }
                            }
                            drawPath(path, color = colors.accentAmber, style = Stroke(width = 2.dp.toPx()))

                            scrubParam?.let { sx ->
                                val sy = scrubValue
                                if (sy != null && sy.isFinite()) {
                                    val px = worldX(sx)
                                    val py = worldY(sy).coerceIn(0f, h)
                                    drawLine(colors.textMuted, Offset(px, 0f), Offset(px, h), 1f)
                                    drawCircle(colors.bgRecessed, radius = 5.dp.toPx(), center = Offset(px, py))
                                    drawCircle(colors.accentAmber, radius = 4.dp.toPx(), center = Offset(px, py))
                                }
                            }
                        }

                        PlotCoordinateMode.POLAR -> {
                            val centerX = w / 2f
                            val centerY = h / 2f
                            val maxRadius = min(centerX, centerY) * 0.85f
                            val maxR = polarPoints.mapNotNull {
                                if (it.first.isFinite() && it.second.isFinite() && abs(it.first) < 1e150 && abs(it.second) < 1e150) {
                                    hypot(it.first, it.second)
                                } else null
                            }.maxOrNull()?.takeIf { it.isFinite() && it > 0.0 }?.coerceAtLeast(1e-4) ?: 1.0
                            val scale = (maxRadius / maxR).toFloat()

                            for (i in 1..4) {
                                drawCircle(
                                    colors.borderHairline,
                                    radius = maxRadius * (i / 4f),
                                    center = Offset(centerX, centerY),
                                    style = Stroke(1f)
                                )
                            }
                            for (deg in 0 until 360 step 30) {
                                val rad = deg * PI / 180.0
                                drawLine(
                                    colors.borderHairline,
                                    Offset(centerX, centerY),
                                    Offset(centerX + maxRadius * cos(rad).toFloat(), centerY - maxRadius * sin(rad).toFloat()),
                                    1f
                                )
                            }
                            drawLine(colors.gridCrosshair, Offset(centerX - maxRadius, centerY), Offset(centerX + maxRadius, centerY), 1.25f)
                            drawLine(colors.gridCrosshair, Offset(centerX, centerY - maxRadius), Offset(centerX, centerY + maxRadius), 1.25f)

                            val path = Path()
                            var inSeg = false
                            for (pt in polarPoints) {
                                if (pt.first.isFinite() && pt.second.isFinite() && abs(pt.first) < 1e150 && abs(pt.second) < 1e150) {
                                    val sx = centerX + (pt.first * scale).toFloat()
                                    val sy = centerY - (pt.second * scale).toFloat()
                                    if (sx.isFinite() && sy.isFinite()) {
                                        if (!inSeg) { path.moveTo(sx, sy); inSeg = true } else path.lineTo(sx, sy)
                                    } else inSeg = false
                                } else inSeg = false
                            }
                            drawPath(path, color = colors.accentAmber, style = Stroke(width = 2.dp.toPx()))
                        }

                        PlotCoordinateMode.PARAMETRIC -> {
                            val validX = parametricPoints.mapNotNull { if (it.first.isFinite() && abs(it.first) < 1e150) it.first else null }
                            val validYPar = parametricPoints.mapNotNull { if (it.second.isFinite() && abs(it.second) < 1e150) it.second else null }
                            if (validX.isNotEmpty() && validYPar.isNotEmpty()) {
                                val pXMin = validX.minOrNull() ?: -5.0
                                val pXMax = validX.maxOrNull() ?: 5.0
                                val pYMin = validYPar.minOrNull() ?: -5.0
                                val pYMax = validYPar.maxOrNull() ?: 5.0
                                val padX = max(max((pXMax - pXMin) * 0.1, 1.0), abs(pXMax) * 1e-6)
                                val padY = max(max((pYMax - pYMin) * 0.1, 1.0), abs(pYMax) * 1e-6)
                                val bXMin = pXMin - padX; val bXMax = pXMax + padX
                                val bYMin = pYMin - padY; val bYMax = pYMax + padY
                                if (bXMax <= bXMin || bYMax <= bYMin) return@Canvas
                                fun mapX(x: Double) = ((x - bXMin) / (bXMax - bXMin) * w).toFloat()
                                fun mapY(y: Double) = ((bYMax - y) / (bYMax - bYMin) * h).toFloat()

                                if (0.0 in bXMin..bXMax) {
                                    val zx = mapX(0.0)
                                    if (zx.isFinite()) drawLine(colors.gridCrosshair, Offset(zx, 0f), Offset(zx, h), 1.25f)
                                }
                                if (0.0 in bYMin..bYMax) {
                                    val zy = mapY(0.0)
                                    if (zy.isFinite()) drawLine(colors.gridCrosshair, Offset(0f, zy), Offset(w, zy), 1.25f)
                                }
                                val path = Path()
                                var inSeg = false
                                for (pt in parametricPoints) {
                                    if (pt.first.isFinite() && pt.second.isFinite() && abs(pt.first) < 1e150 && abs(pt.second) < 1e150) {
                                        val sx = mapX(pt.first)
                                        val sy = mapY(pt.second)
                                        if (sx.isFinite() && sy.isFinite()) {
                                            if (!inSeg) { path.moveTo(sx, sy); inSeg = true } else path.lineTo(sx, sy)
                                        } else inSeg = false
                                    } else inSeg = false
                                }
                                drawPath(path, color = colors.accentAmber, style = Stroke(width = 2.dp.toPx()))
                            }
                        }
                    }
                }
                UmbraRegistrationBrackets(color = colors.gridCrosshair, modifier = Modifier.fillMaxSize())
            }

            // Tabular domain bounds footer
            if (coordMode == PlotCoordinateMode.CARTESIAN) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "$paramName ∈ [${FastNumericPropagator.formatSignificant(xMin, 3)}, ${FastNumericPropagator.formatSignificant(xMax, 3)}]",
                        color = colors.textMuted,
                        style = UmbraTextStyles.Readout.copy(fontSize = 10.sp)
                    )
                    Text(
                        text = "y ∈ [${FastNumericPropagator.formatSignificant(yMin, 3)}, ${FastNumericPropagator.formatSignificant(yMax, 3)}]",
                        color = colors.textMuted,
                        style = UmbraTextStyles.Readout.copy(fontSize = 10.sp)
                    )
                }
            }
        }
    }
}
