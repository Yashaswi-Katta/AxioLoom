package com.axioloom.app.data.storage

import android.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.axioloom.app.domain.clustering.InkWorkspaceState
import com.axioloom.app.domain.dag.ReactiveSymbolGraph
import com.axioloom.app.domain.model.BlockDisplayMode
import com.axioloom.app.domain.model.BlockStatus
import com.axioloom.app.domain.model.EquationBlock
import com.axioloom.app.domain.model.InkPoint
import com.axioloom.app.domain.model.MathIntent
import com.axioloom.app.domain.model.StrokeGeometry
import com.axioloom.app.domain.model.SymbolicTransform
import com.axioloom.app.domain.model.TimedStroke
import com.axioloom.app.domain.model.unionBounds
import com.axioloom.app.domain.parser.AmbiguousSolveVariableException
import com.axioloom.app.domain.parser.LatexToSymjaTranspiler
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID
import kotlin.math.max
import kotlin.math.min

/**
 * Shared atomic JSON codec for AxioLoom workspaces (used by both NotebookRepository and WorkspaceStorage).
 */
internal object WorkspaceJsonCodec {
    private val ASSIGN_REGEX = Regex("""^([a-zA-Z][a-zA-Z0-9]*(?:_[a-zA-Z0-9]+)?)\s*=(?!=)(.*)$""")

    fun encode(state: InkWorkspaceState, includeBlockErrors: Boolean = false): JSONObject {
        val root = JSONObject()
        root.put("version", state.version)

        val strokesArray = JSONArray()
        for (timed in state.strokes) {
            val strokeObj = JSONObject()
            strokeObj.put("id", timed.id.toString())
            strokeObj.put("finishedAtMillis", timed.finishedAtMillis)
            val brushSize = if (timed.hasNativeStroke) {
                runCatching { timed.stroke.brush.size.toDouble() }.getOrDefault(3.5).takeIf { it.isFinite() } ?: 3.5
            } else 3.5
            strokeObj.put("brushSize", brushSize)
            strokeObj.put("brushColor", Color.WHITE)

            val pointsArray = JSONArray()
            for (pt in timed.points) {
                val ptObj = JSONObject()
                ptObj.put("x", pt.x.toDouble())
                ptObj.put("y", pt.y.toDouble())
                ptObj.put("t", pt.elapsedTimeMillis)
                pointsArray.put(ptObj)
            }
            strokeObj.put("points", pointsArray)
            strokesArray.put(strokeObj)
        }
        root.put("strokes", strokesArray)

        val blocksArray = JSONArray()
        for (block in state.blocks) {
            val blockObj = JSONObject()
            blockObj.put("id", block.id.toString())
            blockObj.put("revision", block.revision)

            val strokeIdsArray = JSONArray()
            for (sId in block.strokeIds) strokeIdsArray.put(sId.toString())
            blockObj.put("strokeIds", strokeIdsArray)
            blockObj.put("recognizedLatex", block.recognizedLatex ?: JSONObject.NULL)
            blockObj.put("solveTarget", block.solveTarget ?: JSONObject.NULL)
            blockObj.put("displayMode", block.displayMode.name)
            blockObj.put("transform", block.transform.name)
            if (includeBlockErrors) {
                val errStatus = block.status as? BlockStatus.Error
                blockObj.put("errorMessage", errStatus?.message ?: JSONObject.NULL)
            }

            val candidateArray = JSONArray()
            for (c in block.candidateSolveVars) candidateArray.put(c)
            blockObj.put("candidateSolveVars", candidateArray)

            if (block.resultAnchorPoint != null) {
                blockObj.put("resultAnchorX", block.resultAnchorPoint.x.toDouble())
                blockObj.put("resultAnchorY", block.resultAnchorPoint.y.toDouble())
            }
            val altsArray = JSONArray()
            for (alt in block.alternatives) altsArray.put(alt)
            blockObj.put("alternatives", altsArray)

            blocksArray.put(blockObj)
        }
        root.put("blocks", blocksArray)
        return root
    }

    suspend fun decode(
        text: String,
        parser: LatexToSymjaTranspiler,
        graph: ReactiveSymbolGraph,
        restoreBlockErrors: Boolean = false
    ): InkWorkspaceState? = try {
        val root = JSONObject(text)
        val version = root.optLong("version", 0L)

        val reconstructedStrokes = mutableListOf<TimedStroke>()
        val strokesById = mutableMapOf<UUID, TimedStroke>()
        val strokesArray = root.optJSONArray("strokes") ?: JSONArray()
        for (i in 0 until strokesArray.length()) {
            val strokeObj = strokesArray.getJSONObject(i)
            val strokeId = UUID.fromString(strokeObj.getString("id"))
            val finishedAt = strokeObj.getLong("finishedAtMillis")
            val rawBrush = strokeObj.optDouble("brushSize", 3.5).toFloat()
            val brushSize = if (rawBrush.isFinite() && rawBrush >= 0f) rawBrush else 3.5f

            val pointsArray = strokeObj.getJSONArray("points")
            val points = ArrayList<InkPoint>(pointsArray.length())
            for (j in 0 until pointsArray.length()) {
                val p = pointsArray.getJSONObject(j)
                val px = p.getDouble("x").toFloat()
                val py = p.getDouble("y").toFloat()
                val pt = p.getLong("t")
                if (px.isFinite() && py.isFinite()) {
                    points += InkPoint(px, py, pt)
                }
            }
            if (points.isEmpty()) continue

            var left = Float.POSITIVE_INFINITY
            var top = Float.POSITIVE_INFINITY
            var right = Float.NEGATIVE_INFINITY
            var bottom = Float.NEGATIVE_INFINITY
            points.forEach { pt ->
                left = min(left, pt.x); top = min(top, pt.y)
                right = max(right, pt.x); bottom = max(bottom, pt.y)
            }
            val radius = brushSize / 2f
            val bounds = Rect(left - radius, top - radius, right + radius, bottom + radius)
            val timed = TimedStroke(null, finishedAt, StrokeGeometry(strokeId, points, bounds))
            reconstructedStrokes += timed
            strokesById[strokeId] = timed
        }

        val blocksArray = root.optJSONArray("blocks") ?: JSONArray()
        val definedInWorkspace = mutableSetOf<String>()
        for (k in 0 until blocksArray.length()) {
            val bObj = blocksArray.getJSONObject(k)
            if (bObj.isNull("recognizedLatex")) continue
            val latex = bObj.getString("recognizedLatex").trim()
            val match = ASSIGN_REGEX.find(latex) ?: continue
            val lhs = match.groupValues[1]
            val rhs = match.groupValues[2]
            if (!Regex("""\b${Regex.escape(lhs)}\b""").containsMatchIn(rhs)) {
                definedInWorkspace.add(lhs)
            }
        }

        data class PendingUpsert(val id: UUID, val intent: MathIntent, val transform: SymbolicTransform)
        val pendingUpserts = mutableListOf<PendingUpsert>()
        val draftBlocks = mutableListOf<EquationBlock>()

        for (i in 0 until blocksArray.length()) {
            val blockObj = blocksArray.getJSONObject(i)
            val blockId = UUID.fromString(blockObj.getString("id"))
            val revision = blockObj.optLong("revision", 0L)
            val sIdsArray = blockObj.getJSONArray("strokeIds")
            val blockStrokes = mutableListOf<TimedStroke>()
            for (j in 0 until sIdsArray.length()) {
                val sId = UUID.fromString(sIdsArray.getString(j))
                strokesById[sId]?.let { blockStrokes += it }
            }
            if (blockStrokes.isEmpty()) continue

            val bounds = blockStrokes.drop(1).fold(blockStrokes.first().bounds) { acc, s -> acc.unionBounds(s.bounds) }
            val heights = blockStrokes.map { it.bounds.height }.filter { it > 4f }.sorted()
            val medianHeight = if (heights.isNotEmpty()) heights[heights.size / 2] else 24f

            val recognizedLatex = if (!blockObj.isNull("recognizedLatex")) blockObj.getString("recognizedLatex") else null
            val solveTarget = if (!blockObj.isNull("solveTarget")) blockObj.getString("solveTarget") else null
            val displayModeName = blockObj.optString("displayMode", BlockDisplayMode.HANDWRITTEN.name)
            val displayMode = runCatching { BlockDisplayMode.valueOf(displayModeName) }.getOrDefault(BlockDisplayMode.HANDWRITTEN)
            val transformName = blockObj.optString("transform", SymbolicTransform.AUTO.name)
            val transform = runCatching { SymbolicTransform.valueOf(transformName) }.getOrDefault(SymbolicTransform.AUTO)

            val candidateList = mutableListOf<String>()
            blockObj.optJSONArray("candidateSolveVars")?.let { arr ->
                for (k in 0 until arr.length()) candidateList += arr.getString(k)
            }
            val altsList = mutableListOf<String>()
            blockObj.optJSONArray("alternatives")?.let { arr ->
                for (k in 0 until arr.length()) altsList += arr.getString(k)
            }
            val anchorPoint = if (!blockObj.isNull("resultAnchorX") && !blockObj.isNull("resultAnchorY")) {
                val ax = blockObj.getDouble("resultAnchorX").toFloat()
                val ay = blockObj.getDouble("resultAnchorY").toFloat()
                if (ax.isFinite() && ay.isFinite()) Offset(ax, ay) else null
            } else null

            val savedError = if (restoreBlockErrors && !blockObj.isNull("errorMessage")) blockObj.getString("errorMessage") else null
            var intent: MathIntent? = null
            var cleanLatex = recognizedLatex
            var finalTarget = solveTarget
            var initialStatus: BlockStatus = if (savedError != null) BlockStatus.Error(savedError) else BlockStatus.Dirty

            if (recognizedLatex != null) {
                try {
                    val bound = graph.state.value.symbolOwners.keys.map { it.name }.toSet() + definedInWorkspace
                    val transpiled = try {
                        parser.transpile(recognizedLatex, boundSymbols = bound, solveTarget = solveTarget)
                    } catch (ambiguous: AmbiguousSolveVariableException) {
                        if (candidateList.isEmpty()) candidateList.addAll(ambiguous.candidates)
                        finalTarget = ambiguous.candidates.first()
                        parser.transpile(recognizedLatex, boundSymbols = bound, solveTarget = finalTarget)
                    }
                    intent = transpiled.intent
                    cleanLatex = transpiled.cleanLatex
                    pendingUpserts += PendingUpsert(blockId, transpiled.intent, transform)
                } catch (e: Exception) {
                    initialStatus = BlockStatus.Error(e.message ?: "Parse error")
                }
            }

            draftBlocks += EquationBlock(
                id = blockId,
                strokes = blockStrokes,
                bounds = bounds,
                medianStrokeHeight = medianHeight.coerceAtLeast(16f),
                resultAnchorPoint = anchorPoint,
                revision = revision,
                recognizedLatex = cleanLatex,
                intent = intent,
                result = null,
                status = initialStatus,
                solveTarget = finalTarget,
                candidateSolveVars = candidateList,
                displayMode = displayMode,
                transform = transform,
                alternatives = altsList
            )
        }

        // Only upsert into graph after all JSON blocks parsed cleanly
        pendingUpserts.forEach { graph.upsert(it.id, it.intent, it.transform) }
        val reconstructedBlocks = draftBlocks.map { b ->
            val gb = graph.state.value.blocks[b.id]
            if (gb != null) b.copy(result = gb.result, status = gb.status) else b
        }

        InkWorkspaceState(
            strokes = reconstructedStrokes,
            blocks = reconstructedBlocks,
            version = version
        )
    } catch (c: CancellationException) {
        throw c
    } catch (_: Exception) {
        null
    }

    fun atomicWrite(target: File, tmp: File, content: String) {
        try {
            FileOutputStream(tmp).use { out ->
                out.write(content.toByteArray(Charsets.UTF_8))
                out.flush()
                out.fd.sync()
            }
            if (!tmp.renameTo(target)) {
                throw IOException("Failed to atomically replace ${target.name}")
            }
        } finally {
            if (tmp.exists()) tmp.delete()
        }
    }
}
