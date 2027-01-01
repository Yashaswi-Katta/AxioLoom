package com.axioloom.app.ui.canvas

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.axioloom.app.ui.theme.UmbraHorizontalRule
import com.axioloom.app.ui.theme.UmbraMotion
import com.axioloom.app.ui.theme.UmbraRadii
import com.axioloom.app.ui.theme.UmbraTextStyles
import com.axioloom.app.ui.theme.UmbraTheme
import com.axioloom.app.ui.theme.rememberReducedMotion
import com.axioloom.app.ui.theme.umbraPressScale
import java.util.Locale

data class SubsystemTelemetry(
    val clusteringTimeMs: Double = 0.8,
    val rasterTimeMs: Double = 1.4,
    val hmerInferenceTimeMs: Double = 42.0,
    val casEvalTimeMs: Double = 6.1,
    val jvmHeapUsedMb: Long = ((Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / (1024 * 1024))
)

@Composable
fun PerformanceOverlayBadge(
    modifier: Modifier = Modifier,
    telemetry: SubsystemTelemetry = SubsystemTelemetry()
) {
    val colors = UmbraTheme.colors
    val reducedMotion = rememberReducedMotion()
    var expanded by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(UmbraRadii.Sm)

    Box(
        modifier = modifier
            .umbraPressScale(interactionSource)
            .background(colors.bgElevated.copy(alpha = 0.94f), shape)
            .border(1.dp, colors.borderSubtle, shape)
            .animateContentSize(animationSpec = androidx.compose.animation.core.tween(if (reducedMotion) 1 else UmbraMotion.ENTER_MS, easing = UmbraMotion.EaseOutExpo))
            .semantics {
                contentDescription = if (expanded) "Collapse telemetry HUD" else "Expand telemetry HUD"
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = { expanded = !expanded }
            )
    ) {
        if (!expanded) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(Modifier.size(5.dp).background(colors.accentGreen, CircleShape))
                Text(
                    text = "CLU ${String.format(Locale.US, "%.1f", telemetry.clusteringTimeMs)}ms",
                    color = colors.textSecondary,
                    style = UmbraTextStyles.Readout.copy(fontSize = 10.sp)
                )
                Text(
                    text = "HMER ${String.format(Locale.US, "%.0f", telemetry.hmerInferenceTimeMs)}ms",
                    color = colors.accentAmber,
                    style = UmbraTextStyles.Readout.copy(fontSize = 10.sp)
                )
                Text(
                    text = "CAS ${String.format(Locale.US, "%.1f", telemetry.casEvalTimeMs)}ms",
                    color = colors.textPrimary,
                    style = UmbraTextStyles.Readout.copy(fontSize = 10.sp)
                )
                Text(
                    text = "${telemetry.jvmHeapUsedMb}MB",
                    color = colors.accentGreen,
                    style = UmbraTextStyles.Readout.copy(fontSize = 10.sp)
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .width(236.dp)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "TELEMETRY  /  LIVE",
                        color = colors.textMuted,
                        style = UmbraTextStyles.Telemetry
                    )
                    Box(Modifier.size(6.dp).background(colors.accentGreen, CircleShape))
                }
                UmbraHorizontalRule()
                TelemetryRow("Clustering", "${String.format(Locale.US, "%.2f", telemetry.clusteringTimeMs)} ms", colors.textPrimary)
                TelemetryRow("Rasterization", "${String.format(Locale.US, "%.2f", telemetry.rasterTimeMs)} ms", colors.textPrimary)
                TelemetryRow("HMER Inference", "${String.format(Locale.US, "%.2f", telemetry.hmerInferenceTimeMs)} ms", colors.accentAmber)
                TelemetryRow("Symja CAS", "${String.format(Locale.US, "%.2f", telemetry.casEvalTimeMs)} ms", colors.accentAmberDim)
                TelemetryRow("JVM Heap", "${telemetry.jvmHeapUsedMb} MB", colors.accentGreen)
            }
        }
    }
}

@Composable
private fun TelemetryRow(label: String, value: String, valueColor: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = UmbraTheme.colors.textSecondary,
            fontSize = 11.sp
        )
        Text(
            text = value,
            color = valueColor,
            style = UmbraTextStyles.Readout.copy(fontSize = 11.sp)
        )
    }
}
