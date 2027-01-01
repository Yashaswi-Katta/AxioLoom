package com.axioloom.app.domain.export

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.pdf.PdfDocument
import com.axioloom.app.domain.clustering.InkWorkspaceState
import com.axioloom.app.domain.dag.ReactiveGraphSnapshot
import com.axioloom.app.domain.model.BlockDisplayMode
import com.axioloom.app.domain.model.EquationBlock
import com.axioloom.app.domain.model.unionBounds
import com.axioloom.app.ui.renderer.LatexCanvasRenderer
import java.io.OutputStream
import kotlin.math.max
import kotlin.math.min

enum class PdfTheme {
    DARK_ENGINEERING,
    PRINT_LIGHT
}

/**
 * 100% offline native vector PDF exporter using Android's built-in [android.graphics.pdf.PdfDocument].
 * Renders mathematical equations, handwritten vector strokes, and typeset JLatexMath symbols
 * scaled to an A4 layout.
 */
object PdfExporter {

    private const val A4_WIDTH_PT = 595
    private const val A4_HEIGHT_PT = 842
    private const val MARGIN_PT = 36f

    fun export(
        title: String,
        state: InkWorkspaceState,
        graph: ReactiveGraphSnapshot,
        outputStream: OutputStream,
        theme: PdfTheme = PdfTheme.DARK_ENGINEERING
    ) {
        val document = PdfDocument()
        val latexRenderer = LatexCanvasRenderer()

        try {
            val pageInfo = PdfDocument.PageInfo.Builder(A4_WIDTH_PT, A4_HEIGHT_PT, 1).create()
            val page = document.startPage(pageInfo)
            try {
                val canvas = page.canvas

                val bgColor = if (theme == PdfTheme.DARK_ENGINEERING) Color.rgb(18, 20, 23) else Color.WHITE
                val strokeColor = if (theme == PdfTheme.DARK_ENGINEERING) Color.WHITE else Color.rgb(25, 29, 34)
                val resultColor = if (theme == PdfTheme.DARK_ENGINEERING) Color.rgb(255, 179, 0) else Color.rgb(13, 71, 161)
                val headerColor = if (theme == PdfTheme.DARK_ENGINEERING) Color.rgb(244, 245, 247) else Color.rgb(33, 37, 41)
                val subheaderColor = if (theme == PdfTheme.DARK_ENGINEERING) Color.rgb(173, 181, 189) else Color.rgb(108, 117, 125)

                // Fill page background
                canvas.drawColor(bgColor)

                // Draw Header (ellipsized to page width)
                val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = headerColor
                    textSize = 20f
                    isFakeBoldText = true
                }
                val maxTitleW = A4_WIDTH_PT - 2f * MARGIN_PT
                val fittedTitle = if (headerPaint.measureText(title) > maxTitleW) {
                    val count = headerPaint.breakText(title, true, maxTitleW - headerPaint.measureText("..."), null)
                    title.take(max(0, count)) + "..."
                } else title
                canvas.drawText(fittedTitle, MARGIN_PT, MARGIN_PT + 16f, headerPaint)

                val subheaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = subheaderColor
                    textSize = 10f
                }
                canvas.drawText("AxioLoom Offline Engineering Notebook", MARGIN_PT, MARGIN_PT + 32f, subheaderPaint)

                val sortedBlocks = MarkdownExporter.sortByReadingOrder(state.blocks)

                if (sortedBlocks.isNotEmpty()) {
                    // Include estimated result boxes so results are not clipped off the page
                    var totalBounds = sortedBlocks.first().bounds
                    for (b in sortedBlocks) {
                        totalBounds = totalBounds.unionBounds(b.bounds)
                        val res = (if (b.id in graph.blocks) graph.blocks[b.id]?.result else b.result)?.latex
                        if (!res.isNullOrBlank()) {
                            val anchor = b.resultAnchorPoint
                            val left = (anchor?.x ?: b.bounds.right) + 12f
                            val th = b.medianStrokeHeight.coerceAtLeast(24f)
                            val estW = max(120f, res.length * max(14f, th * 0.65f))
                            val cy = anchor?.y ?: (b.bounds.top + b.bounds.bottom) / 2f
                            val halfH = max(24f, th * 1.5f)
                            totalBounds = totalBounds.unionBounds(
                                androidx.compose.ui.geometry.Rect(left, cy - halfH, left + estW, cy + halfH)
                            )
                        }
                    }

                    val availableWidth = (A4_WIDTH_PT - 2 * MARGIN_PT)
                    val availableHeight = (A4_HEIGHT_PT - MARGIN_PT - 60f - MARGIN_PT)

                    val scaleX = availableWidth / max(100f, totalBounds.width)
                    val scaleY = availableHeight / max(100f, totalBounds.height)
                    val scale = min(scaleX, scaleY).coerceAtMost(2.5f)

                    val offsetX = MARGIN_PT - totalBounds.left * scale
                    val offsetY = (MARGIN_PT + 50f) - totalBounds.top * scale

                    val saveCount = canvas.save()
                    try {
                        canvas.translate(offsetX, offsetY)
                        canvas.scale(scale, scale)

                        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = strokeColor
                            style = Paint.Style.STROKE
                            strokeCap = Paint.Cap.ROUND
                            strokeJoin = Paint.Join.ROUND
                        }

                        for (block in sortedBlocks) {
                            val bounds = block.bounds

                            if (block.displayMode == BlockDisplayMode.TYPESET && !block.recognizedLatex.isNullOrBlank()) {
                                latexRenderer.drawAt(
                                    canvas = canvas,
                                    latex = block.recognizedLatex,
                                    left = bounds.left + 4f,
                                    centerY = (bounds.top + bounds.bottom) / 2f,
                                    targetHeight = (bounds.height * 0.85f).coerceIn(20f, 64f),
                                    color = strokeColor
                                )
                            } else {
                                // Render handwritten vector strokes
                                for (stroke in block.strokes) {
                                    strokePaint.strokeWidth = 3.5f
                                    val points = stroke.points
                                    if (points.size == 1) {
                                        strokePaint.style = Paint.Style.FILL
                                        canvas.drawCircle(points[0].x, points[0].y, 2f, strokePaint)
                                        strokePaint.style = Paint.Style.STROKE
                                    } else if (points.size > 1) {
                                        val path = Path()
                                        path.moveTo(points.first().x, points.first().y)
                                        for (i in 1 until points.size) {
                                            path.lineTo(points[i].x, points[i].y)
                                        }
                                        canvas.drawPath(path, strokePaint)
                                    }
                                }
                            }

                            // Render CAS Result
                            val result = if (block.id in graph.blocks) graph.blocks[block.id]?.result else block.result
                            val resultLatex = result?.latex
                            if (!resultLatex.isNullOrBlank()) {
                                val anchor = block.resultAnchorPoint
                                val left = (anchor?.x ?: bounds.right) + 12f
                                val centerY = anchor?.y ?: (bounds.top + bounds.bottom) / 2f
                                latexRenderer.drawAt(
                                    canvas = canvas,
                                    latex = "= $resultLatex",
                                    left = left,
                                    centerY = centerY,
                                    targetHeight = block.medianStrokeHeight.coerceAtLeast(24f),
                                    color = resultColor
                                )
                            }
                        }
                    } finally {
                        canvas.restoreToCount(saveCount)
                    }
                }
            } finally {
                document.finishPage(page)
            }
            document.writeTo(outputStream)
        } finally {
            document.close()
        }
    }
}
