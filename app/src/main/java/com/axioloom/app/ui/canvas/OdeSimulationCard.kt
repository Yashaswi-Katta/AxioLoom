package com.axioloom.app.ui.canvas

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.axioloom.app.domain.model.MathExpr
import com.axioloom.app.domain.model.MathIntent
import com.axioloom.app.domain.sim.OdeNumericalSimulator
import com.axioloom.app.domain.sim.OdeTrajectory
import com.axioloom.app.ui.theme.CloseIcon
import com.axioloom.app.ui.theme.UmbraChip
import com.axioloom.app.ui.theme.UmbraHorizontalRule
import com.axioloom.app.ui.theme.UmbraIconButton
import com.axioloom.app.ui.theme.UmbraRadii
import com.axioloom.app.ui.theme.UmbraRegistrationBrackets
import com.axioloom.app.ui.theme.UmbraTextStyles
import com.axioloom.app.ui.theme.UmbraTheme
import com.axioloom.app.ui.theme.umbraSliderColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

private fun finiteRange(arr: DoubleArray): Pair<Double, Double>? {
    var lo = Double.POSITIVE_INFINITY
    var hi = Double.NEGATIVE_INFINITY
    for (v in arr) {
        if (v.isFinite()) {
            if (v < lo) lo = v
            if (v > hi) hi = v
        }
    }
    return if (lo <= hi && lo.isFinite() && hi.isFinite()) lo to hi else null
}

enum class OdeSystemPreset(val title: String, val shortLabel: String) {
    VAN_DER_POL("Van der Pol Oscillator", "Van der Pol"),
    HARMONIC("Harmonic Oscillator", "Harmonic"),
    PENDULUM("Non-Linear Pendulum", "Pendulum"),
    LORENZ("Lorenz Attractor", "Lorenz")
}

@Composable
fun OdeSimulationCard(
    modifier: Modifier = Modifier,
    canvasOde: MathIntent.OdeSolve? = null,
    onClose: () -> Unit = {}
) {
    val colors = UmbraTheme.colors
    var selectedPreset by remember { mutableStateOf(OdeSystemPreset.VAN_DER_POL) }
    var useCanvasOde by remember(canvasOde) { mutableStateOf(canvasOde != null) }
    var paramSlider by remember { mutableFloatStateOf(1.5f) }
    var canvasTSpan by remember { mutableFloatStateOf(15.0f) }
    var initialPos by remember { mutableFloatStateOf(0.5f) }
    var selectedViewMode by remember { mutableIntStateOf(0) } // 0 = Time Domain, 1 = Phase Plane
    val parsedCanvasOde = remember(canvasOde) {
        canvasOde?.let { com.axioloom.app.domain.model.LinearOdeParser.parse(it) }
    }
    val canvasActive = useCanvasOde && canvasOde != null && parsedCanvasOde != null

    val trajectory by produceState<OdeTrajectory?>(
        initialValue = null,
        selectedPreset,
        useCanvasOde,
        canvasOde,
        paramSlider,
        canvasTSpan,
        initialPos
    ) {
        value = null
        val job = coroutineContext[kotlinx.coroutines.Job]
        value = withContext(Dispatchers.Default) {
            if (canvasActive && canvasOde != null) {
                OdeNumericalSimulator.simulateLinearHomogeneousOde(
                    ode = canvasOde,
                    fallbackY0 = initialPos.toDouble(),
                    tSpan = canvasTSpan.toDouble(),
                    isCancelled = { job?.isActive == false }
                )?.let { return@withContext it }
            }
            when (selectedPreset) {
                OdeSystemPreset.VAN_DER_POL ->
                    OdeNumericalSimulator.vanDerPol(mu = paramSlider.toDouble(), y0 = initialPos.toDouble(), isCancelled = { job?.isActive == false })
                OdeSystemPreset.HARMONIC ->
                    OdeNumericalSimulator.harmonicOscillator(omega = paramSlider.toDouble(), y0 = initialPos.toDouble(), isCancelled = { job?.isActive == false })
                OdeSystemPreset.PENDULUM ->
                    OdeNumericalSimulator.nonLinearPendulum(damping = paramSlider.toDouble() * 0.1, theta0 = initialPos.toDouble() * 2.0, isCancelled = { job?.isActive == false })
                OdeSystemPreset.LORENZ ->
                    OdeNumericalSimulator.lorenzAttractor(
                        rho = 28.0 * (paramSlider.toDouble() / 1.5),
                        x0 = if (initialPos == 0f) 0.01 else initialPos.toDouble(),
                        isCancelled = { job?.isActive == false }
                    )
            }
        }
    }
    val series0 = remember(trajectory) { trajectory?.getSeries(0) }
    val series1 = remember(trajectory) { trajectory?.let { if (it.stateCount > 1) it.getSeries(1) else null } }

    val outerShape = RoundedCornerShape(UmbraRadii.Md)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.bgSurface, outerShape)
            .border(1.dp, colors.borderSubtle, outerShape)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f, fill = false).padding(end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "ODE  /  RK45 SOLVER",
                    color = colors.textMuted,
                    style = UmbraTextStyles.Taxonomy,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (canvasActive) "Canvas ODE IVP" else selectedPreset.title,
                    color = colors.textPrimary,
                    fontSize = 14.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            UmbraIconButton(
                contentDescription = "Close ODE simulator",
                visualSize = 26.dp,
                onClick = onClose
            ) { tint -> CloseIcon(size = 12.dp, tint = tint) }
        }
        UmbraHorizontalRule()

        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Presets row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (canvasOde != null && parsedCanvasOde != null) {
                    UmbraChip(
                        label = "Canvas ODE",
                        isSelected = useCanvasOde,
                        onClick = { useCanvasOde = true }
                    )
                }
                OdeSystemPreset.values().forEach { preset ->
                    UmbraChip(
                        label = preset.shortLabel,
                        isSelected = !useCanvasOde && selectedPreset == preset,
                        onClick = {
                            useCanvasOde = false
                            selectedPreset = preset
                        }
                    )
                }
            }

            // View mode toggle + step readout
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState())
                        .padding(end = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    UmbraChip(
                        label = "Time Domain",
                        isSelected = selectedViewMode == 0,
                        onClick = { selectedViewMode = 0 }
                    )
                    UmbraChip(
                        label = "Phase Plane",
                        isSelected = selectedViewMode == 1,
                        onClick = { selectedViewMode = 1 }
                    )
                }
                Text(
                    text = "${trajectory?.stepCount ?: 0} steps",
                    color = colors.textMuted,
                    style = UmbraTextStyles.Readout.copy(fontSize = 10.sp)
                )
            }

            // Plot viewport well
            val wellShape = RoundedCornerShape(UmbraRadii.Xs)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .clip(wellShape)
                    .background(colors.bgRecessed, wellShape)
                    .border(1.dp, colors.borderHairline, wellShape)
            ) {
                if (trajectory == null) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "INTEGRATING...",
                            color = colors.textMuted,
                            style = UmbraTextStyles.Telemetry
                        )
                    }
                } else {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height
                        val traj = trajectory
                        if (traj == null || w <= 0f || h <= 0f || traj.stepCount < 2) return@Canvas

                        if (selectedViewMode == 0) {
                            val tRange = finiteRange(traj.timePoints) ?: return@Canvas
                            val tMin = tRange.first
                            val tMax = tRange.second
                            val dt = max(1e-4, tMax - tMin)
                            if (!dt.isFinite()) return@Canvas

                            val s1 = series0 ?: return@Canvas
                            val s2 = series1
                            val r1 = finiteRange(s1)
                            val r2 = s2?.let { finiteRange(it) }
                            if (r1 == null && r2 == null) return@Canvas
                            var yMin = r1?.first ?: r2!!.first
                            var yMax = r1?.second ?: r2!!.second
                            if (r2 != null) {
                                yMin = min(yMin, r2.first)
                                yMax = max(yMax, r2.second)
                            }
                            val dy = max(1e-4, yMax - yMin)
                            if (!dy.isFinite()) return@Canvas

                            if (yMin < 0.0 && yMax > 0.0) {
                                val yZero = (h * (1.0 - (0.0 - yMin) / dy)).toFloat()
                                if (yZero.isFinite()) {
                                    drawLine(colors.gridCrosshair, Offset(0f, yZero), Offset(w, yZero), 1.25f)
                                }
                            }

                            val path1 = Path()
                            var started1 = false
                            for (i in 0 until traj.stepCount) {
                                val t = traj.timePoints[i]
                                val v = s1[i]
                                if (!t.isFinite() || !v.isFinite()) { started1 = false; continue }
                                val px = (w * (t - tMin) / dt).toFloat()
                                val py = (h * (1.0 - (v - yMin) / dy)).toFloat()
                                if (!px.isFinite() || !py.isFinite()) { started1 = false; continue }
                                if (!started1) { path1.moveTo(px, py); started1 = true } else path1.lineTo(px, py)
                            }
                            drawPath(path1, colors.accentAmber, style = Stroke(width = 2.dp.toPx()))

                            if (s2 != null) {
                                val path2 = Path()
                                var started2 = false
                                for (i in 0 until traj.stepCount) {
                                    val t = traj.timePoints[i]
                                    val v = s2[i]
                                    if (!t.isFinite() || !v.isFinite()) { started2 = false; continue }
                                    val px = (w * (t - tMin) / dt).toFloat()
                                    val py = (h * (1.0 - (v - yMin) / dy)).toFloat()
                                    if (!px.isFinite() || !py.isFinite()) { started2 = false; continue }
                                    if (!started2) { path2.moveTo(px, py); started2 = true } else path2.lineTo(px, py)
                                }
                                drawPath(path2, colors.accentGreen, style = Stroke(width = 1.5.dp.toPx()))
                            }
                        } else {
                            val s1 = series0 ?: return@Canvas
                            val s2 = series1 ?: s1
                            val r1 = finiteRange(s1) ?: return@Canvas
                            val r2 = finiteRange(s2) ?: return@Canvas
                            val xMin = r1.first; val xMax = r1.second
                            val yMin = r2.first; val yMax = r2.second
                            val dx = max(1e-4, xMax - xMin)
                            val dy = max(1e-4, yMax - yMin)
                            if (!dx.isFinite() || !dy.isFinite()) return@Canvas

                            val cx = (w * (0.0 - xMin) / dx).toFloat()
                            val cy = (h * (1.0 - (0.0 - yMin) / dy)).toFloat()
                            if (cx.isFinite() && cx in 0f..w) drawLine(colors.gridCrosshair, Offset(cx, 0f), Offset(cx, h), 1f)
                            if (cy.isFinite() && cy in 0f..h) drawLine(colors.gridCrosshair, Offset(0f, cy), Offset(w, cy), 1f)

                            val path = Path()
                            var started = false
                            for (i in 0 until traj.stepCount) {
                                val v1 = s1[i]; val v2 = s2[i]
                                if (!v1.isFinite() || !v2.isFinite()) { started = false; continue }
                                val px = (w * (v1 - xMin) / dx).toFloat()
                                val py = (h * (1.0 - (v2 - yMin) / dy)).toFloat()
                                if (!px.isFinite() || !py.isFinite()) { started = false; continue }
                                if (!started) { path.moveTo(px, py); started = true } else path.lineTo(px, py)
                            }
                            drawPath(path, colors.accentAmber, style = Stroke(width = 2.dp.toPx()))

                            if (s1[0].isFinite() && s2[0].isFinite()) {
                                val sx = (w * (s1[0] - xMin) / dx).toFloat()
                                val sy = (h * (1.0 - (s2[0] - yMin) / dy)).toFloat()
                                if (sx.isFinite() && sy.isFinite()) {
                                    drawCircle(colors.accentDanger, radius = 4.dp.toPx(), center = Offset(sx, sy))
                                }
                            }
                        }
                    }
                }
                UmbraRegistrationBrackets(color = colors.gridCrosshair, modifier = Modifier.fillMaxSize())
            }

            // Legend row
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (selectedViewMode == 0) {
                    LegendItem(colors.accentAmber, "x₁(t)")
                    LegendItem(colors.accentGreen, "x₂(t)")
                } else {
                    LegendItem(colors.accentAmber, "Orbit (x₂ vs x₁)")
                    LegendItem(colors.accentDanger, "t₀")
                }
            }

            // Sliders
            if (canvasActive && parsedCanvasOde != null) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Span ${String.format(Locale.US, "%.1f", canvasTSpan)}",
                        style = UmbraTextStyles.Readout.copy(fontSize = 11.sp),
                        color = colors.textSecondary,
                        modifier = Modifier.width(88.dp)
                    )
                    Slider(
                        value = canvasTSpan,
                        onValueChange = { canvasTSpan = it },
                        valueRange = 2.0f..30.0f,
                        colors = umbraSliderColors(),
                        modifier = Modifier.weight(1f)
                    )
                }
                if (parsedCanvasOde.hasIc0) {
                    val icSummary = buildString {
                        append("${parsedCanvasOde.depVar}(${String.format(Locale.US, "%.2f", parsedCanvasOde.t0)}) = ${String.format(Locale.US, "%.2f", parsedCanvasOde.y0)}")
                        if (parsedCanvasOde.hasIc1) {
                            append("  ·  ${parsedCanvasOde.depVar}'(${String.format(Locale.US, "%.2f", parsedCanvasOde.t0)}) = ${String.format(Locale.US, "%.2f", parsedCanvasOde.v0)}")
                        }
                    }
                    Text(
                        text = "ICs from canvas: $icSummary",
                        style = UmbraTextStyles.Readout.copy(fontSize = 10.sp),
                        color = colors.textMuted
                    )
                } else {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Init ${parsedCanvasOde.depVar}(0) ${String.format(Locale.US, "%.2f", initialPos)}",
                            style = UmbraTextStyles.Readout.copy(fontSize = 11.sp),
                            color = colors.textSecondary,
                            modifier = Modifier.width(88.dp)
                        )
                        Slider(
                            value = initialPos,
                            onValueChange = { initialPos = it },
                            valueRange = -2.0f..2.0f,
                            colors = umbraSliderColors(),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            } else {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Param ${String.format(Locale.US, "%.2f", paramSlider)}",
                        style = UmbraTextStyles.Readout.copy(fontSize = 11.sp),
                        color = colors.textSecondary,
                        modifier = Modifier.width(88.dp)
                    )
                    Slider(
                        value = paramSlider,
                        onValueChange = { paramSlider = it },
                        valueRange = 0.1f..5.0f,
                        colors = umbraSliderColors(),
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Init x₀ ${String.format(Locale.US, "%.2f", initialPos)}",
                        style = UmbraTextStyles.Readout.copy(fontSize = 11.sp),
                        color = colors.textSecondary,
                        modifier = Modifier.width(88.dp)
                    )
                    Slider(
                        value = initialPos,
                        onValueChange = { initialPos = it },
                        valueRange = -2.0f..2.0f,
                        colors = umbraSliderColors(),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun LegendItem(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp, 2.dp).background(color))
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            color = UmbraTheme.colors.textMuted,
            style = UmbraTextStyles.Readout.copy(fontSize = 10.sp)
        )
    }
}
