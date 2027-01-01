package com.axioloom.app.ui.canvas

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.axioloom.app.domain.dag.FastNumericPropagator
import com.axioloom.app.ui.theme.PauseIcon
import com.axioloom.app.ui.theme.PlayIcon
import com.axioloom.app.ui.theme.UmbraChip
import com.axioloom.app.ui.theme.UmbraIconButton
import com.axioloom.app.ui.theme.UmbraRadii
import com.axioloom.app.ui.theme.UmbraTextStyles
import com.axioloom.app.ui.theme.UmbraTheme
import com.axioloom.app.ui.theme.umbraSliderColors
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Umbra parameter scrubbing control with 60fps oscillating playback,
 * auto-range bounds, and tabular numeric readouts.
 */
@Composable
fun ParameterSliderPill(
    variableName: String,
    initialValue: Double,
    onValueChange: (Double) -> Unit,
    onValueChangeFinished: (Double) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = UmbraTheme.colors
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentOnValueChangeFinished by rememberUpdatedState(onValueChangeFinished)

    val safeInitial = remember(variableName) {
        if (initialValue.isFinite() && initialValue.toFloat().isFinite()) initialValue.toFloat() else 0f
    }
    val defaultMin = remember(variableName) {
        val raw = if (safeInitial == 0f) -10f else min(-abs(safeInitial) * 2f, safeInitial * 0.1f)
        if (raw.isFinite()) raw else -10f
    }
    val defaultMax = remember(variableName) {
        val raw = if (safeInitial == 0f) 10f else max(abs(safeInitial) * 2f, safeInitial * 2f)
        if (raw.isFinite() && raw > defaultMin) raw else max(defaultMin + 20f, 10f)
    }

    var rangeMin by remember(variableName) {
        val minVal = if (safeInitial < defaultMin) safeInitial * 1.5f else defaultMin
        mutableFloatStateOf(if (minVal.isFinite()) minVal else -10f)
    }
    var rangeMax by remember(variableName) {
        val maxVal = if (safeInitial > defaultMax) safeInitial * 1.5f else defaultMax
        mutableFloatStateOf(if (maxVal.isFinite() && maxVal > rangeMin) maxVal else rangeMin + 20f)
    }
    var sliderValue by remember(variableName) {
        mutableFloatStateOf(safeInitial.coerceIn(rangeMin, rangeMax))
    }
    var isDragging by remember(variableName) { mutableStateOf(false) }
    var isPlaying by remember(variableName) { mutableStateOf(false) }
    var hasModified by remember(variableName) { mutableStateOf(false) }

    LaunchedEffect(initialValue) {
        if (!isPlaying && !isDragging && initialValue.isFinite() && initialValue.toFloat().isFinite()) {
            val target = initialValue.toFloat()
            if (abs(target - sliderValue) > 1e-4f) {
                if (target < rangeMin) rangeMin = target
                if (target > rangeMax) rangeMax = target
                sliderValue = target.coerceIn(rangeMin, rangeMax)
            }
        }
    }

    DisposableEffect(variableName) {
        onDispose {
            if (hasModified) {
                currentOnValueChangeFinished(sliderValue.toDouble())
                hasModified = false
            }
        }
    }

    LaunchedEffect(variableName, isPlaying, rangeMin, rangeMax) {
        if (!isPlaying) return@LaunchedEffect
        var forward = true
        val speedDouble = (rangeMax.toDouble() - rangeMin.toDouble()) / 120.0
        if (!speedDouble.isFinite() || speedDouble <= 0.0) {
            isPlaying = false
            return@LaunchedEffect
        }
        while (isActive && isPlaying) {
            val step = if (forward) speedDouble else -speedDouble
            var next = sliderValue.toDouble() + step
            if (next >= rangeMax.toDouble()) {
                next = rangeMax.toDouble()
                forward = false
            } else if (next <= rangeMin.toDouble()) {
                next = rangeMin.toDouble()
                forward = true
            }
            sliderValue = next.toFloat()
            hasModified = true
            currentOnValueChange(next)
            kotlinx.coroutines.delay(16L)
        }
    }

    val shape = RoundedCornerShape(UmbraRadii.Md)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .background(colors.bgSurface, shape)
            .border(1.dp, if (isPlaying) colors.borderAmber else colors.borderSubtle, shape)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = variableName,
                    color = colors.accentAmber,
                    style = UmbraTextStyles.SymbolicPrefix.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    )
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "=  ${FastNumericPropagator.formatSignificant(sliderValue.toDouble(), 4)}",
                    color = colors.textPrimary,
                    style = UmbraTextStyles.Readout
                )
            }

            UmbraIconButton(
                contentDescription = if (isPlaying) "Pause $variableName animation" else "Animate $variableName",
                onClick = {
                    isPlaying = !isPlaying
                    if (!isPlaying && hasModified) {
                        hasModified = false
                        currentOnValueChangeFinished(sliderValue.toDouble())
                    }
                },
                active = isPlaying
            ) { tint ->
                if (isPlaying) PauseIcon(size = 12.dp, tint = tint)
                else PlayIcon(size = 12.dp, tint = tint)
            }
        }

        Slider(
            value = sliderValue.coerceIn(rangeMin, rangeMax),
            onValueChange = { newVal ->
                if (isPlaying) isPlaying = false
                isDragging = true
                sliderValue = newVal
                hasModified = true
                currentOnValueChange(newVal.toDouble())
            },
            onValueChangeFinished = {
                isDragging = false
                if (hasModified) {
                    hasModified = false
                    currentOnValueChangeFinished(sliderValue.toDouble())
                }
            },
            valueRange = rangeMin..rangeMax,
            colors = umbraSliderColors(),
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "[${FastNumericPropagator.formatSignificant(rangeMin.toDouble(), 3)}, ${FastNumericPropagator.formatSignificant(rangeMax.toDouble(), 3)}]",
                style = UmbraTextStyles.Readout.copy(fontSize = 10.sp),
                color = colors.textMuted,
                modifier = Modifier.padding(end = 4.dp)
            )

            val applyRange = { lo: Float, hi: Float ->
                rangeMin = lo
                rangeMax = hi
                val clamped = sliderValue.coerceIn(lo, hi)
                if (clamped != sliderValue) {
                    sliderValue = clamped
                    hasModified = false
                    currentOnValueChange(clamped.toDouble())
                    currentOnValueChangeFinished(clamped.toDouble())
                }
            }

            UmbraChip(
                label = "[-10, 10]",
                isSelected = rangeMin == -10f && rangeMax == 10f,
                mono = true,
                onClick = { applyRange(-10f, 10f) }
            )
            UmbraChip(
                label = "[0, 100]",
                isSelected = rangeMin == 0f && rangeMax == 100f,
                mono = true,
                onClick = { applyRange(0f, 100f) }
            )
            UmbraChip(
                label = "[0, 2\u03C0]",
                isSelected = rangeMin == 0f && abs(rangeMax - (2f * PI.toFloat())) < 0.01f,
                mono = true,
                onClick = { applyRange(0f, (2.0 * PI).toFloat()) }
            )
            UmbraChip(
                label = "Default",
                isSelected = rangeMin == defaultMin && rangeMax == defaultMax,
                onClick = { applyRange(defaultMin, defaultMax) }
            )
        }
    }
}
