package com.axioloom.app.domain.clustering

import androidx.compose.ui.geometry.Offset
import com.axioloom.app.domain.model.TimedStroke
import java.util.UUID

/** Pure JVM hit-testing helper for the canvas eraser tool. */
object StrokeEraseHelper {
    fun findStrokeIdsAt(strokes: List<TimedStroke>, worldPos: Offset, radiusPx: Float = 24f): Set<UUID> {
        if (strokes.isEmpty() || !worldPos.x.isFinite() || !worldPos.y.isFinite() || !radiusPx.isFinite() || radiusPx < 0f) {
            return emptySet()
        }
        val radiusSq = radiusPx * radiusPx
        val hit = LinkedHashSet<UUID>()
        for (stroke in strokes) {
            val b = stroke.bounds
            if (worldPos.x < b.left - radiusPx || worldPos.x > b.right + radiusPx ||
                worldPos.y < b.top - radiusPx || worldPos.y > b.bottom + radiusPx
            ) continue
            val hitsPoint = stroke.points.any { p ->
                val dx = p.x - worldPos.x
                val dy = p.y - worldPos.y
                (dx * dx + dy * dy) <= radiusSq
            }
            val hitsSegment = !hitsPoint && (1 until stroke.points.size).any { i ->
                val p1 = stroke.points[i - 1]
                val p2 = stroke.points[i]
                distanceToSegmentSq(worldPos.x, worldPos.y, p1.x, p1.y, p2.x, p2.y) <= radiusSq
            }
            if (hitsPoint || hitsSegment) hit += stroke.id
        }
        return hit
    }

    fun distanceToSegmentSq(px: Float, py: Float, x1: Float, y1: Float, x2: Float, y2: Float): Float {
        val dx = x2 - x1
        val dy = y2 - y1
        val l2 = dx * dx + dy * dy
        if (l2 < 1e-6f) {
            val sx = px - x1
            val sy = py - y1
            return sx * sx + sy * sy
        }
        val t = (((px - x1) * dx + (py - y1) * dy) / l2).coerceIn(0f, 1f)
        val projX = x1 + t * dx
        val projY = y1 + t * dy
        val ex = px - projX
        val ey = py - projY
        return ex * ex + ey * ey
    }
}
