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
        val root = WorkspaceJsonCodec.encode(state, includeBlockErrors = true)
        WorkspaceJsonCodec.atomicWrite(file, tmp, root.toString())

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
        return WorkspaceJsonCodec.decode(text, parser, graph, restoreBlockErrors = true)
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
