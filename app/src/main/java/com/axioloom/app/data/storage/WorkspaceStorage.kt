package com.axioloom.app.data.storage

import android.content.Context
import com.axioloom.app.domain.clustering.InkWorkspaceState
import com.axioloom.app.domain.dag.ReactiveSymbolGraph
import com.axioloom.app.domain.parser.LatexToSymjaTranspiler
import java.io.File

/**
 * 100% offline, zero-dependency JSON workspace persistence.
 * Delegates serialization and atomic file replacement to [WorkspaceJsonCodec].
 */
class WorkspaceStorage(private val context: Context) {
    private val workspaceFile = File(context.filesDir, "workspace_v1.json")
    private val tmpFile = File(context.filesDir, "workspace_v1.json.tmp")

    @Synchronized
    fun save(state: InkWorkspaceState) {
        val root = WorkspaceJsonCodec.encode(state, includeBlockErrors = false)
        WorkspaceJsonCodec.atomicWrite(workspaceFile, tmpFile, root.toString())
    }

    suspend fun load(
        parser: LatexToSymjaTranspiler,
        graph: ReactiveSymbolGraph
    ): InkWorkspaceState? {
        val text = synchronized(this) {
            if (!workspaceFile.exists() || workspaceFile.length() == 0L) return null
            runCatching { workspaceFile.readText(Charsets.UTF_8) }.getOrNull()
        } ?: return null
        return WorkspaceJsonCodec.decode(text, parser, graph, restoreBlockErrors = false)
    }

    @Synchronized
    fun clear() {
        if (workspaceFile.exists()) workspaceFile.delete()
        if (tmpFile.exists()) tmpFile.delete()
    }
}
