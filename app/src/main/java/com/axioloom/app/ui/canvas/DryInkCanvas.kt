package com.axioloom.app.ui.canvas

import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.ink.geometry.AffineTransform
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import com.axioloom.app.domain.clustering.InkWorkspaceState
import com.axioloom.app.domain.dag.ReactiveGraphSnapshot
import com.axioloom.app.domain.model.BlockDisplayMode
import com.axioloom.app.domain.model.BlockStatus
import com.axioloom.app.domain.model.MathIntent
import com.axioloom.app.domain.model.touches
import com.axioloom.app.ui.renderer.LatexCanvasRenderer
import com.axioloom.app.ui.theme.UmbraTheme

/**
 * Renders completed vector strokes, mathematical expressions, and registration overlays
 * in the Umbra technical canvas coordinate system with dot-matrix grid and corner L-brackets.
 */
@Composable
fun DryInkCanvas(
    workspace: InkWorkspaceState,
    graph: ReactiveGraphSnapshot,
    viewport: ViewportState,
    selectedBlockId: java.util.UUID?,
    fastNumericOverrides: Map<java.util.UUID, com.axioloom.app.domain.dag.FastNumericResult> = emptyMap(),
    modifier: Modifier = Modifier
) {
    val colors = UmbraTheme.colors
    val inkArgb = colors.inkPrimary.toArgb()
    val resultArgb = colors.inkSecondary.toArgb()
    val selectedArgb = colors.accentAmber.toArgb()
    val dangerArgb = colors.accentDanger.toArgb()
    val dangerBgArgb = colors.bgActiveDanger.copy(alpha = 0.94f).toArgb()
    val readyBracketArgb = colors.gridCrosshair.toArgb()
    val idleBracketArgb = colors.borderSubtle.toArgb()

    val strokeRenderer = remember { runCatching { CanvasStrokeRenderer.create() }.getOrNull() }
    val latexRenderer = remember { LatexCanvasRenderer() }

    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(colors.bgRecessed)

        // Architectural micro-dot matrix grid
        val gridStep = if (viewport.scale < 0.6f) 48f else 24f
        val startX = ((viewport.translation.x % gridStep) + gridStep) % gridStep
        val startY = ((viewport.translation.y % gridStep) + gridStep) % gridStep
        var y = startY
        while (y < size.height) {
            var x = startX
            while (x < size.width) {
                drawCircle(colors.gridDot, radius = 1.0f, center = Offset(x, y))
                x += gridStep
            }
            y += gridStep
        }

        val visibleWorld = viewport.visibleWorldRect(size.width, size.height)

        drawIntoCanvas { composeCanvas ->
            val canvas = composeCanvas.nativeCanvas
            val save = canvas.save()
            canvas.concat(viewport.worldToScreenMatrix())
            try {
                workspace.blocks.forEach { block ->
                    val bounds = block.bounds
                    val statusPeek = graph.blocks[block.id]?.status ?: block.status
                    val rightMargin = if (statusPeek is BlockStatus.Error) maxOf(350f, 1200f / viewport.scale) else 500f
                    val anchorPeek = block.resultAnchorPoint
                    val expandedBounds = androidx.compose.ui.geometry.Rect(
                        minOf(bounds.left - 16f, (anchorPeek?.x ?: bounds.left) - 16f),
                        minOf(bounds.top - 16f, (anchorPeek?.y ?: bounds.top) - 48f),
                        maxOf(bounds.right + rightMargin, (anchorPeek?.x ?: bounds.right) + rightMargin),
                        maxOf(bounds.bottom + 16f, (anchorPeek?.y ?: bounds.bottom) + 48f)
                    )
                    if (!visibleWorld.touches(expandedBounds)) return@forEach

                    if (block.displayMode == BlockDisplayMode.TYPESET && !block.recognizedLatex.isNullOrBlank()) {
                        latexRenderer.drawAt(
                            canvas = canvas,
                            latex = block.recognizedLatex,
                            left = bounds.left + 4f,
                            centerY = (bounds.top + bounds.bottom) / 2f,
                            targetHeight = (bounds.height * 0.85f).coerceIn(20f, 64f),
                            color = inkArgb
                        )
                    } else {
                        block.strokes.forEach { timedStroke ->
                            if (strokeRenderer != null && timedStroke.hasNativeStroke) {
                                val ok = runCatching {
                                    if (timedStroke.translationOffset != Offset.Zero) {
                                        val saveCount = canvas.save()
                                        canvas.translate(timedStroke.translationOffset.x, timedStroke.translationOffset.y)
                                        try {
                                            strokeRenderer.draw(canvas, timedStroke.stroke, AffineTransform.IDENTITY)
                                        } finally {
                                            canvas.restoreToCount(saveCount)
                                        }
                                    } else {
                                        strokeRenderer.draw(canvas, timedStroke.stroke, AffineTransform.IDENTITY)
                                    }
                                }.isSuccess
                                if (!ok) {
                                    drawFallbackStroke(canvas, timedStroke, inkArgb)
                                }
                            } else {
                                drawFallbackStroke(canvas, timedStroke, inkArgb)
                            }
                        }
                    }

                    val graphBlock = graph.blocks[block.id]
                    val status = graphBlock?.status ?: block.status
                    val result = graphBlock?.result ?: block.result

                    // Umbra Corner L-Bracket registration ticks
                    val bracketColor = when {
                        block.id == selectedBlockId -> selectedArgb
                        status is BlockStatus.Error -> dangerArgb
                        status is BlockStatus.Ready -> readyBracketArgb
                        else -> idleBracketArgb
                    }
                    val bracketPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = bracketColor
                        style = Paint.Style.STROKE
                        strokeWidth = (if (block.id == selectedBlockId) 1.6f else 1.0f) / viewport.scale
                    }

                    val arm = 8f / viewport.scale
                    val pad = 4f / viewport.scale
                    val l = bounds.left - pad
                    val t = bounds.top - pad
                    val r = bounds.right + pad
                    val b = bounds.bottom + pad

                    canvas.drawLine(l, t + arm, l, t, bracketPaint)
                    canvas.drawLine(l, t, l + arm, t, bracketPaint)
                    canvas.drawLine(r - arm, t, r, t, bracketPaint)
                    canvas.drawLine(r, t, r, t + arm, bracketPaint)
                    canvas.drawLine(l, b - arm, l, b, bracketPaint)
                    canvas.drawLine(l, b, l + arm, b, bracketPaint)
                    canvas.drawLine(r - arm, b, r, b, bracketPaint)
                    canvas.drawLine(r, b, r, b - arm, bracketPaint)

                    // Inline error badge (flat oxidized crimson wash + 1px hairline border)
                    if (status is BlockStatus.Error) {
                        val errorMsg = status.message
                        val shortMsg = if (errorMsg.length > 64) errorMsg.take(61) + "..." else errorMsg
                        val errTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = dangerArgb
                            textSize = 10f / viewport.scale
                            typeface = android.graphics.Typeface.MONOSPACE
                        }
                        val errBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = dangerBgArgb
                            style = Paint.Style.FILL
                        }
                        val errBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = dangerArgb
                            style = Paint.Style.STROKE
                            strokeWidth = 1f / viewport.scale
                        }
                        val textW = errTextPaint.measureText(shortMsg)
                        val badgeLeft = bounds.right + 10f / viewport.scale
                        val badgeTop = bounds.top
                        val badgeRect = RectF(
                            badgeLeft,
                            badgeTop,
                            badgeLeft + textW + 14f / viewport.scale,
                            badgeTop + 20f / viewport.scale
                        )
                        val radius = 3f / viewport.scale
                        canvas.drawRoundRect(badgeRect, radius, radius, errBgPaint)
                        canvas.drawRoundRect(badgeRect, radius, radius, errBorderPaint)
                        val baseline = badgeRect.centerY() - (errTextPaint.ascent() + errTextPaint.descent()) / 2f
                        canvas.drawText(shortMsg, badgeLeft + 7f / viewport.scale, baseline, errTextPaint)
                    }

                    val fastOverride = fastNumericOverrides[block.id]
                    val rawResult = result?.latex
                    val resultLatex = when {
                        fastOverride != null -> if (block.resultAnchorPoint == null) "= ${fastOverride.formattedPreview}" else fastOverride.formattedPreview
                        rawResult != null -> {
                            if (block.resultAnchorPoint == null && !rawResult.trimStart().startsWith("=") &&
                                (block.intent is MathIntent.EvaluationQuery || block.intent == null)
                            ) {
                                "= $rawResult"
                            } else {
                                rawResult
                            }
                        }
                        else -> null
                    }
                    if (!resultLatex.isNullOrBlank()) {
                        val anchor = block.resultAnchorPoint
                        val left = (anchor?.x ?: bounds.right) + 12f
                        val centerY = anchor?.y ?: (bounds.top + bounds.bottom) / 2f
                        latexRenderer.drawAt(
                            canvas = canvas,
                            latex = resultLatex,
                            left = left,
                            centerY = centerY,
                            targetHeight = block.medianStrokeHeight.coerceAtLeast(24f),
                            color = resultArgb
                        )
                    }
                }
            } finally {
                canvas.restoreToCount(save)
            }
        }
    }
}

private fun drawFallbackStroke(
    canvas: android.graphics.Canvas,
    timedStroke: com.axioloom.app.domain.model.TimedStroke,
    colorArgb: Int
) {
    val pts = timedStroke.geometry.points
    if (pts.isEmpty()) return
    // TimedStroke.translate already translates geometry.points; do not add translationOffset again.
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = colorArgb
        style = Paint.Style.STROKE
        strokeWidth = 3.5f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    if (pts.size == 1) {
        paint.style = Paint.Style.FILL
        canvas.drawCircle(pts[0].x, pts[0].y, 2.0f, paint)
        return
    }
    val path = android.graphics.Path()
    path.moveTo(pts[0].x, pts[0].y)
    for (i in 1 until pts.size) {
        path.lineTo(pts[i].x, pts[i].y)
    }
    canvas.drawPath(path, paint)
}
