package com.axioloom.app.data.storage

import android.content.Context
import android.graphics.Color
import com.axioloom.app.domain.clustering.InkWorkspaceState
import com.axioloom.app.domain.dag.ReactiveSymbolGraph
import com.axioloom.app.domain.model.BlockDisplayMode
import com.axioloom.app.domain.model.BlockStatus
import com.axioloom.app.domain.model.EquationBlock
import com.axioloom.app.domain.model.InkPoint
import com.axioloom.app.domain.model.StrokeGeometry
import com.axioloom.app.domain.model.SymbolicTransform
import com.axioloom.app.domain.model.TimedStroke
import com.axioloom.app.domain.model.unionBounds
import com.axioloom.app.domain.parser.AmbiguousSolveVariableException
import com.axioloom.app.domain.parser.LatexToSymjaTranspiler
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class NotebookPageMeta(
    val id: UUID,
    val title: String,
    val updatedAtMillis: Long,
    val blockCount: Int
)

/**
 * 100% offline multi-page notebook repository.
 * Manages indexed notebook pages with atomic JSON persistence, Jetpack Ink stroke reconstruction,
 * and seamless migration from legacy single-workspace storage.
 */
class NotebookRepository(private val context: Context) {
    private val notebooksDir = File(context.filesDir, "notebooks").apply { mkdirs() }
    private val indexFile = File(notebooksDir, "notebooks_index.json")
    private val legacyFile = File(context.filesDir, "workspace_v1.json")

    private val lock = Any()

    init {
        synchronized(lock) {
            ensureInitialized()
        }
    }

    private fun ensureInitialized() {
        if (!indexFile.exists() || indexFile.length() == 0L) {
            val existingPages = notebooksDir.listFiles()?.mapNotNull { f ->
                val match = Regex("""^page_([0-9a-fA-F\-]+)\.json$""").matchEntire(f.name) ?: return@mapNotNull null
                val uid = runCatching { UUID.fromString(match.groupValues[1]) }.getOrNull() ?: return@mapNotNull null
                NotebookPageMeta(uid, "Recovered Page", f.lastModified(), 0)
            }.orEmpty().sortedByDescending { it.updatedAtMillis }
            if (existingPages.isNotEmpty()) {
                writeIndex(existingPages, activeId = existingPages.first().id)
                return
            }

            val initialId = UUID.randomUUID()
            val initialTitle = "Main Notebook"
            val now = System.currentTimeMillis()

            if (legacyFile.exists() && legacyFile.length() > 0L) {
                val targetFile = getPageFile(initialId)
                val tmp = getTmpFile(initialId)
                runCatching {
                    java.io.FileInputStream(legacyFile).use { input ->
                        java.io.FileOutputStream(tmp).use { out ->
                            input.copyTo(out)
                            out.flush()
                            out.fd.sync()
                        }
                    }
                    check(tmp.renameTo(targetFile)) { "Failed to move migrated legacy page" }
                    legacyFile.renameTo(File(context.filesDir, "workspace_v1.json.migrated"))
                }
                if (tmp.exists()) tmp.delete()
            }

            val meta = NotebookPageMeta(
                id = initialId,
                title = initialTitle,
                updatedAtMillis = now,
                blockCount = 0
            )
            writeIndex(listOf(meta), activeId = initialId)
        }
    }

    private fun getPageFile(id: UUID): File = File(notebooksDir, "page_${id}.json")
    private fun getTmpFile(id: UUID): File = File(notebooksDir, "page_${id}.json.tmp")

    fun listPages(): List<NotebookPageMeta> = synchronized(lock) {
        readIndex().first
    }

    fun getActivePageId(): UUID = synchronized(lock) {
        val (pages, activeId) = readIndex()
        if (pages.any { it.id == activeId }) activeId
        else pages.firstOrNull()?.id ?: createPage("Main Notebook").id
    }

    fun setActivePageId(id: UUID) = synchronized(lock) {
        val (pages, _) = readIndex()
        if (pages.any { it.id == id }) {
            writeIndex(pages, activeId = id)
        }
    }

    fun createPage(title: String = "Untitled"): NotebookPageMeta = synchronized(lock) {
        val (pages, _) = readIndex()
        val newPage = NotebookPageMeta(
            id = UUID.randomUUID(),
            title = title.ifBlank { "Untitled" },
            updatedAtMillis = System.currentTimeMillis(),
            blockCount = 0
        )
        val updated = listOf(newPage) + pages
        writeIndex(updated, activeId = newPage.id)
        newPage
    }

    fun renamePage(id: UUID, newTitle: String) = synchronized(lock) {
        val (pages, activeId) = readIndex()
        val updated = pages.map { page ->
            if (page.id == id) page.copy(title = newTitle.ifBlank { "Untitled" }, updatedAtMillis = System.currentTimeMillis())
            else page
        }
        writeIndex(updated, activeId = activeId)
    }

    fun deletePage(id: UUID): Boolean = synchronized(lock) {
        val (pages, activeId) = readIndex()
        if (pages.size <= 1) return false // Prevent deleting the last page
        val target = pages.firstOrNull { it.id == id } ?: return false

        val remaining = pages.filterNot { it.id == id }
        val newActiveId = if (activeId == id) remaining.first().id else activeId

        writeIndex(remaining, activeId = newActiveId)
        getPageFile(id).delete()
        getTmpFile(id).delete()
        true
    }

    fun savePage(id: UUID, state: InkWorkspaceState) = synchronized(lock) {
        val (currentPages, currentActiveId) = readIndex()
        if (currentPages.none { it.id == id }) return@synchronized
        val file = getPageFile(id)
        val tmp = getTmpFile(id)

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
            for (sId in block.strokeIds) {
                strokeIdsArray.put(sId.toString())
            }
            blockObj.put("strokeIds", strokeIdsArray)
            blockObj.put("recognizedLatex", block.recognizedLatex ?: JSONObject.NULL)
            blockObj.put("solveTarget", block.solveTarget ?: JSONObject.NULL)
            blockObj.put("displayMode", block.displayMode.name)
            blockObj.put("transform", block.transform.name)
            val errStatus = block.status as? BlockStatus.Error
            blockObj.put("errorMessage", errStatus?.message ?: JSONObject.NULL)

            val candidateArray = JSONArray()
            for (c in block.candidateSolveVars) {
                candidateArray.put(c)
            }
            blockObj.put("candidateSolveVars", candidateArray)

            if (block.resultAnchorPoint != null) {
                blockObj.put("resultAnchorX", block.resultAnchorPoint.x.toDouble())
                blockObj.put("resultAnchorY", block.resultAnchorPoint.y.toDouble())
            }
            val altsArray = JSONArray()
            for (alt in block.alternatives) {
                altsArray.put(alt)
            }
            blockObj.put("alternatives", altsArray)

            blocksArray.put(blockObj)
        }
        root.put("blocks", blocksArray)

        try {
            java.io.FileOutputStream(tmp).use { out ->
                out.write(root.toString().toByteArray(Charsets.UTF_8))
                out.flush()
                out.fd.sync()
            }
            if (!tmp.renameTo(file)) {
                throw java.io.IOException("Failed to atomically replace ${file.name}")
            }
        } finally {
            if (tmp.exists()) tmp.delete()
        }

        // Update block count & timestamp in index
        val updated = currentPages.map { page ->
            if (page.id == id) page.copy(blockCount = state.blocks.size, updatedAtMillis = System.currentTimeMillis())
            else page
        }
        writeIndex(updated, activeId = currentActiveId)
    }

    suspend fun loadPage(
        id: UUID,
        parser: LatexToSymjaTranspiler,
        graph: ReactiveSymbolGraph
    ): InkWorkspaceState? {
        val text = synchronized(lock) {
            val file = getPageFile(id)
            if (!file.exists() || file.length() == 0L) return null
            runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
        } ?: return null

        return try {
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
                val brushColor = strokeObj.optInt("brushColor", Color.WHITE)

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
                    left = kotlin.math.min(left, pt.x); top = kotlin.math.min(top, pt.y)
                    right = kotlin.math.max(right, pt.x); bottom = kotlin.math.max(bottom, pt.y)
                }
                val radius = brushSize / 2f
                val bounds = androidx.compose.ui.geometry.Rect(left - radius, top - radius, right + radius, bottom + radius)
                val timed = TimedStroke(null, finishedAt, StrokeGeometry(strokeId, points, bounds))
                reconstructedStrokes += timed
                strokesById[strokeId] = timed
            }

            val blocksArray = root.optJSONArray("blocks") ?: JSONArray()
            val definedInWorkspace = mutableSetOf<String>()
            val assignRegex = Regex("""^([a-zA-Z][a-zA-Z0-9]*(?:_[a-zA-Z0-9]+)?)\s*=(?!=)(.*)$""")
            for (k in 0 until blocksArray.length()) {
                val bObj = blocksArray.getJSONObject(k)
                if (bObj.isNull("recognizedLatex")) continue
                val latex = bObj.getString("recognizedLatex").trim()
                val match = assignRegex.find(latex) ?: continue
                val lhs = match.groupValues[1]
                val rhs = match.groupValues[2]
                if (!Regex("""\b${Regex.escape(lhs)}\b""").containsMatchIn(rhs)) {
                    definedInWorkspace.add(lhs)
                }
            }
            data class PendingUpsert(val id: UUID, val intent: com.axioloom.app.domain.model.MathIntent, val transform: SymbolicTransform)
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
                val cArray = blockObj.optJSONArray("candidateSolveVars")
                if (cArray != null) {
                    for (k in 0 until cArray.length()) {
                        candidateList += cArray.getString(k)
                    }
                }

                val altsList = mutableListOf<String>()
                val aArray = blockObj.optJSONArray("alternatives")
                if (aArray != null) {
                    for (k in 0 until aArray.length()) {
                        altsList += aArray.getString(k)
                    }
                }

                val anchorPoint = if (!blockObj.isNull("resultAnchorX") && !blockObj.isNull("resultAnchorY")) {
                    val ax = blockObj.getDouble("resultAnchorX").toFloat()
                    val ay = blockObj.getDouble("resultAnchorY").toFloat()
                    if (ax.isFinite() && ay.isFinite()) androidx.compose.ui.geometry.Offset(ax, ay) else null
                } else null

                val savedError = if (!blockObj.isNull("errorMessage")) blockObj.getString("errorMessage") else null
                var intent = null as com.axioloom.app.domain.model.MathIntent?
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
        } catch (c: kotlinx.coroutines.CancellationException) {
            throw c
        } catch (_: Exception) {
            null
        }
    }

    private fun readIndex(): Pair<List<NotebookPageMeta>, UUID> {
        try {
            if (!indexFile.exists() || indexFile.length() == 0L) {
                ensureInitialized()
            }
            val text = indexFile.readText(Charsets.UTF_8)
            val root = JSONObject(text)
            val activeIdStr = root.optString("activeId", "")
            val activeId = if (activeIdStr.isNotBlank()) runCatching { UUID.fromString(activeIdStr) }.getOrNull() ?: UUID.randomUUID() else UUID.randomUUID()
            val pagesArray = root.optJSONArray("pages") ?: JSONArray()
            val pages = mutableListOf<NotebookPageMeta>()
            for (i in 0 until pagesArray.length()) {
                val obj = pagesArray.optJSONObject(i) ?: continue
                val idStr = obj.optString("id", "")
                val id = runCatching { UUID.fromString(idStr) }.getOrNull() ?: continue
                pages += NotebookPageMeta(
                    id = id,
                    title = obj.optString("title", "Untitled"),
                    updatedAtMillis = obj.optLong("updatedAtMillis", System.currentTimeMillis()),
                    blockCount = obj.optInt("blockCount", 0)
                )
            }
            if (pages.isEmpty()) {
                val defaultPage = NotebookPageMeta(UUID.randomUUID(), "Main Notebook", System.currentTimeMillis(), 0)
                writeIndex(listOf(defaultPage), defaultPage.id)
                return listOf(defaultPage) to defaultPage.id
            }
            return pages to activeId
        } catch (_: Exception) {
            // Attempt recovery by scanning existing page_*.json files before creating a blank page
            val recovered = notebooksDir.listFiles()?.mapNotNull { f ->
                val match = Regex("""^page_([0-9a-fA-F\-]+)\.json$""").matchEntire(f.name) ?: return@mapNotNull null
                val uid = runCatching { UUID.fromString(match.groupValues[1]) }.getOrNull() ?: return@mapNotNull null
                NotebookPageMeta(uid, "Recovered Page", f.lastModified(), 0)
            }.orEmpty().sortedByDescending { it.updatedAtMillis }
            if (recovered.isNotEmpty()) {
                runCatching { writeIndex(recovered, recovered.first().id) }
                return recovered to recovered.first().id
            }
            val defaultPage = NotebookPageMeta(UUID.randomUUID(), "Main Notebook", System.currentTimeMillis(), 0)
            runCatching { writeIndex(listOf(defaultPage), defaultPage.id) }
            return listOf(defaultPage) to defaultPage.id
        }
    }

    private fun writeIndex(pages: List<NotebookPageMeta>, activeId: UUID) {
        val root = JSONObject()
        root.put("activeId", activeId.toString())
        val array = JSONArray()
        for (p in pages) {
            val obj = JSONObject()
            obj.put("id", p.id.toString())
            obj.put("title", p.title)
            obj.put("updatedAtMillis", p.updatedAtMillis)
            obj.put("blockCount", p.blockCount)
            array.put(obj)
        }
        root.put("pages", array)

        val tmp = File(notebooksDir, "notebooks_index.json.tmp")
        try {
            java.io.FileOutputStream(tmp).use { out ->
                out.write(root.toString().toByteArray(Charsets.UTF_8))
                out.flush()
                out.fd.sync()
            }
            if (!tmp.renameTo(indexFile)) {
                throw java.io.IOException("Failed to atomically replace ${indexFile.name}")
            }
        } finally {
            if (tmp.exists()) tmp.delete()
        }
    }
}
