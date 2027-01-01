package com.axioloom.app.ui.canvas

import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.ink.geometry.AffineTransform
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import androidx.ink.strokes.Stroke
import com.axioloom.app.domain.clustering.InkWorkspaceState
import com.axioloom.app.domain.dag.ReactiveGraphSnapshot
import com.axioloom.app.domain.model.BlockDisplayMode
import com.axioloom.app.domain.model.BlockStatus
import com.axioloom.app.domain.model.MathIntent
import com.axioloom.app.domain.model.TimedStroke
import com.axioloom.app.domain.model.touches
import com.axioloom.app.ui.renderer.LatexCanvasRenderer
import com.axioloom.app.ui.theme.UmbraTheme
import java.util.UUID

/**
 * Renders completed vector strokes, mathematical expressions, and registration overlays
 * in the Umbra technical canvas coordinate system with dot-matrix grid and corner L-brackets.
 */
@Composable
fun DryInkCanvas(
    workspace: InkWorkspaceState,
    graph: ReactiveGraphSnapshot,
    viewport: ViewportState,
    selectedBlockId: UUID?,
    fastNumericOverrides: Map<UUID, com.axioloom.app.domain.dag.FastNumericResult> = emptyMap(),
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
    val recolorCache = remember(inkArgb) { HashMap<Long, Stroke>() }

    DisposableEffect(latexRenderer) {
        onDispose { runCatching { latexRenderer.clear() } }
    }

    val bracketPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    }
    val errTextPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.MONOSPACE }
    }
    val errBgPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    }
    val errBorderPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    }
    val fallbackPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3.5f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
    }
    val fallbackPath = remember { android.graphics.Path() }
    val badgeRect = remember { RectF() }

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

        val badgeFontPx = 10.sp.toPx()
        val badgePadXPx = 7.dp.toPx()
        val badgeHeightPx = 20.dp.toPx()
        val badgeRadiusPx = 3.dp.toPx()
        val badgeGapPx = 10.dp.toPx()
        val invScale = 1f / viewport.scale.coerceAtLeast(1e-3f)

        val visibleWorld = viewport.visibleWorldRect(size.width, size.height)

        drawIntoCanvas { composeCanvas ->
            val canvas = composeCanvas.nativeCanvas
            val save = canvas.save()
            canvas.concat(viewport.worldToScreenMatrix())
            try {
                workspace.blocks.forEach { block ->
                    val bounds = block.bounds
                    val statusPeek = graph.blocks[block.id]?.status ?: block.status
                    val rightMargin = if (statusPeek is BlockStatus.Error) maxOf(600f, 1600f * invScale) else maxOf(1000f, 1200f * invScale)
                    val vertMargin = maxOf(120f, 160f * invScale)
                    val anchorPeek = block.resultAnchorPoint
                    val expandedBounds = Rect(
                        minOf(bounds.left - 32f, (anchorPeek?.x ?: bounds.left) - 32f),
                        minOf(bounds.top - vertMargin, (anchorPeek?.y ?: bounds.top) - vertMargin),
                        maxOf(bounds.right + rightMargin, (anchorPeek?.x ?: bounds.right) + rightMargin),
                        maxOf(bounds.bottom + vertMargin, (anchorPeek?.y ?: bounds.bottom) + vertMargin)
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
                                    val nativeStroke = timedStroke.stroke
                                    val renderStroke = if (nativeStroke.brush.colorIntArgb != inkArgb) {
                                        recolorCache.getOrPut(nativeStroke.nativeAddress) {
                                            nativeStroke.copy(nativeStroke.brush.copyWithColorIntArgb(inkArgb))
                                        }
                                    } else {
                                        nativeStroke
                                    }
                                    if (timedStroke.translationOffset != Offset.Zero) {
                                        val saveCount = canvas.save()
                                        canvas.translate(timedStroke.translationOffset.x, timedStroke.translationOffset.y)
                                        try {
                                            strokeRenderer.draw(canvas, renderStroke, AffineTransform.IDENTITY)
                                        } finally {
                                            canvas.restoreToCount(saveCount)
                                        }
                                    } else {
                                        strokeRenderer.draw(canvas, renderStroke, AffineTransform.IDENTITY)
                                    }
                                }.isSuccess
                                if (!ok) {
                                    drawFallbackStroke(canvas, timedStroke, inkArgb, fallbackPaint, fallbackPath)
                                }
                            } else {
                                drawFallbackStroke(canvas, timedStroke, inkArgb, fallbackPaint, fallbackPath)
                            }
                        }
                    }

                    val graphBlock = graph.blocks[block.id]
                    val status = graphBlock?.status ?: block.status
                    val result = graphBlock?.result ?: block.result

                    // Umbra Corner L-Bracket registration ticks
                    bracketPaint.color = when {
                        block.id == selectedBlockId -> selectedArgb
                        status is BlockStatus.Error -> dangerArgb
                        status is BlockStatus.Ready -> readyBracketArgb
                        else -> idleBracketArgb
                    }
                    bracketPaint.strokeWidth = (if (block.id == selectedBlockId) 1.6f else 1.0f) * invScale

                    val arm = 8f * invScale
                    val pad = 4f * invScale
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

                    // Inline error badge scaled properly by screen density
                    if (status is BlockStatus.Error) {
                        val errorMsg = status.message
                        val shortMsg = if (errorMsg.length > 64) errorMsg.take(61) + "..." else errorMsg
                        errTextPaint.color = dangerArgb
                        errTextPaint.textSize = badgeFontPx * invScale
                        errBgPaint.color = dangerBgArgb
                        errBorderPaint.color = dangerArgb
                        errBorderPaint.strokeWidth = 1.dp.toPx() * invScale

                        val textW = errTextPaint.measureText(shortMsg)
                        val padX = badgePadXPx * invScale
                        val badgeH = badgeHeightPx * invScale
                        val badgeLeft = bounds.right + badgeGapPx * invScale
                        val badgeTop = bounds.top
                        badgeRect.set(badgeLeft, badgeTop, badgeLeft + textW + padX * 2f, badgeTop + badgeH)
                        val radius = badgeRadiusPx * invScale
                        canvas.drawRoundRect(badgeRect, radius, radius, errBgPaint)
                        canvas.drawRoundRect(badgeRect, radius, radius, errBorderPaint)
                        val baseline = badgeRect.centerY() - (errTextPaint.ascent() + errTextPaint.descent()) / 2f
                        canvas.drawText(shortMsg, badgeLeft + padX, baseline, errTextPaint)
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
    timedStroke: TimedStroke,
    colorArgb: Int,
    paint: Paint,
    path: android.graphics.Path
) {
    val pts = timedStroke.geometry.points
    if (pts.isEmpty()) return
    // TimedStroke.translate already translates geometry.points; do not add translationOffset again.
    paint.color = colorArgb
    if (pts.size == 1) {
        paint.style = Paint.Style.FILL
        canvas.drawCircle(pts[0].x, pts[0].y, 2.0f, paint)
        paint.style = Paint.Style.STROKE
        return
    }
    path.reset()
    path.moveTo(pts[0].x, pts[0].y)
    for (i in 1 until pts.size) {
        path.lineTo(pts[i].x, pts[i].y)
    }
    canvas.drawPath(path, paint)
}
