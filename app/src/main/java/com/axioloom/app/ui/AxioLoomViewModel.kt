package com.axioloom.app.ui

import android.app.Application
import android.os.SystemClock
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.ink.strokes.Stroke
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.axioloom.app.data.storage.NotebookPageMeta
import com.axioloom.app.data.storage.NotebookRepository
import com.axioloom.app.domain.cas.OfflineCasEngine
import com.axioloom.app.domain.clustering.InkWorkspaceReducer
import com.axioloom.app.domain.clustering.InkWorkspaceState
import com.axioloom.app.domain.clustering.WorkspaceDiff
import com.axioloom.app.domain.clustering.WorkspaceHistoryManager
import com.axioloom.app.domain.dag.FastNumericPropagator
import com.axioloom.app.domain.dag.FastNumericResult
import com.axioloom.app.domain.dag.ReactiveGraphSnapshot
import com.axioloom.app.domain.dag.ReactiveSymbolGraph
import com.axioloom.app.domain.export.MarkdownExporter
import com.axioloom.app.domain.export.PdfExporter
import com.axioloom.app.domain.export.PdfTheme
import com.axioloom.app.domain.model.BlockDisplayMode
import com.axioloom.app.domain.model.BlockRevision
import com.axioloom.app.domain.model.BlockStatus
import com.axioloom.app.domain.model.CasMode
import com.axioloom.app.domain.model.MathIntent
import com.axioloom.app.domain.model.SymbolicTransform
import com.axioloom.app.domain.model.TimedStroke
import com.axioloom.app.domain.model.definedSymbol
import com.axioloom.app.domain.model.references
import com.axioloom.app.domain.parser.AmbiguousSolveVariableException
import com.axioloom.app.domain.parser.LatexToSymjaTranspiler
import com.axioloom.app.ml.hmer.BlockRecognitionOutcome
import com.axioloom.app.ml.hmer.HmerInferenceResult
import com.axioloom.app.ml.hmer.HmerRecognitionCoordinator
import com.axioloom.app.ml.hmer.OnnxHmerEngine
import com.axioloom.app.ml.hmer.RecognitionSource
import com.axioloom.app.ml.hmer.StrokeBitmapRasterizer
import com.axioloom.app.ml.hmer.SymbolPrototypeClassifier
import com.axioloom.app.ui.canvas.CanvasToolMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.OutputStream
import java.util.UUID

class AxioLoomViewModel(application: Application) : AndroidViewModel(application) {
    private val cas = OfflineCasEngine()
    private val parser = LatexToSymjaTranspiler()
    private val graph = ReactiveSymbolGraph(cas)
    private val reducer = InkWorkspaceReducer()
    private val rasterizer = StrokeBitmapRasterizer()
    private val hmerEngine = OnnxHmerEngine(application.applicationContext)
    val prototypeClassifier = SymbolPrototypeClassifier(application.applicationContext)
    val spatialSynthesizer = com.axioloom.app.domain.clustering.SpatialStructureSynthesizer(parser)
    val calculusAnalyzer = com.axioloom.app.domain.cas.CalculusTheoremAnalyzer(cas)
    val matrixAnalyzer = com.axioloom.app.domain.cas.MatrixAnalyzer(cas)
    private val historyManager = WorkspaceHistoryManager(maxDepth = 50)
    private val notebookRepo = NotebookRepository(application.applicationContext)
    val externalModelManager = com.axioloom.app.ml.hmer.ExternalModelManager(application.applicationContext)

    private val mutableInkWorkspace = MutableStateFlow(InkWorkspaceState())
    private val mutableRecognitionMessages = MutableStateFlow<Map<UUID, String>>(emptyMap())
    private val mutableFastNumericOverrides = MutableStateFlow<Map<UUID, FastNumericResult>>(emptyMap())
    private val mutableInputError = MutableStateFlow<String?>(null)
    private val mutableWarmupError = MutableStateFlow<String?>(null)
    private val mutableCanUndo = MutableStateFlow(false)
    private val mutableCanRedo = MutableStateFlow(false)
    private val mutableToolMode = MutableStateFlow(CanvasToolMode.DRAW)
    private val mutablePhysicalConstantsEnabled = MutableStateFlow(false)
    private val mutableCasMode = MutableStateFlow(CasMode.SYMBOLIC)
    private val mutableTelemetry = MutableStateFlow(com.axioloom.app.ui.canvas.SubsystemTelemetry())

    private val mutablePages = MutableStateFlow<List<NotebookPageMeta>>(emptyList())
    private val mutableCurrentPage = MutableStateFlow<NotebookPageMeta?>(null)

    val inkWorkspace: StateFlow<InkWorkspaceState> = mutableInkWorkspace.asStateFlow()
    val workspace: StateFlow<ReactiveGraphSnapshot> = graph.state
    val fastNumericOverrides: StateFlow<Map<UUID, FastNumericResult>> = mutableFastNumericOverrides.asStateFlow()
    val recognitionMessages: StateFlow<Map<UUID, String>> = mutableRecognitionMessages.asStateFlow()
    val inputError: StateFlow<String?> = mutableInputError.asStateFlow()
    val warmupError: StateFlow<String?> = mutableWarmupError.asStateFlow()
    val canUndo: StateFlow<Boolean> = mutableCanUndo.asStateFlow()
    val canRedo: StateFlow<Boolean> = mutableCanRedo.asStateFlow()
    val toolMode: StateFlow<CanvasToolMode> = mutableToolMode.asStateFlow()
    val physicalConstantsEnabled: StateFlow<Boolean> = mutablePhysicalConstantsEnabled.asStateFlow()
    val casMode: StateFlow<CasMode> = mutableCasMode.asStateFlow()
    val telemetry: StateFlow<com.axioloom.app.ui.canvas.SubsystemTelemetry> = mutableTelemetry.asStateFlow()
    val pages: StateFlow<List<NotebookPageMeta>> = mutablePages.asStateFlow()
    val currentPage: StateFlow<NotebookPageMeta?> = mutableCurrentPage.asStateFlow()
    val isHmerNeuralReady = MutableStateFlow(false)
    private val mutableIsCustomModelActive = MutableStateFlow(false)
    val isCustomModelActive: StateFlow<Boolean> = mutableIsCustomModelActive.asStateFlow()
    private val mutableExternalModelStatus = MutableStateFlow(
        com.axioloom.app.ml.hmer.ExternalModelStatus(
            hasCustomModel = false,
            activeSource = com.axioloom.app.ml.hmer.ActiveModelSource.BUNDLED
        )
    )
    val externalModelStatus: StateFlow<com.axioloom.app.ml.hmer.ExternalModelStatus> = mutableExternalModelStatus.asStateFlow()
    private val mutableCustomPrototypes = MutableStateFlow<List<com.axioloom.app.ml.hmer.SymbolPrototype>>(emptyList())
    val customPrototypes: StateFlow<List<com.axioloom.app.ml.hmer.SymbolPrototype>> = mutableCustomPrototypes.asStateFlow()

    @Volatile private var autoSaveJob: Job? = null
    private val autoSaveLock = Any()
    private val workspaceEpoch = java.util.concurrent.atomic.AtomicLong(0L)
    private lateinit var warmupJob: Job
    private val pageMutex = Mutex()
    private val eraseMutex = Mutex()
    private val modelMutex = Mutex()
    private val constantsMutex = Mutex()

    private val coordinator = HmerRecognitionCoordinator(
        scope = viewModelScope,
        rasterizer = rasterizer,
        engine = hmerEngine,
        prototypeClassifier = prototypeClassifier,
        onResult = ::handleRecognitionOutcome
    ).apply {
        onTiming = { rMs, iMs ->
            mutableTelemetry.update { it.copy(rasterTimeMs = rMs, hmerInferenceTimeMs = iMs) }
        }
    }

    init {
        warmupJob = viewModelScope.launch(Dispatchers.Default) {
            try {
                cas.warmUp()
                val avail = hmerEngine.open()
                isHmerNeuralReady.value = avail is com.axioloom.app.ml.hmer.HmerAvailability.Ready
                mutableIsCustomModelActive.value = hmerEngine.isCustomModelActive()
                mutableExternalModelStatus.value = externalModelManager.getStatus()
                mutableCustomPrototypes.value = prototypeClassifier.getPrototypes().filter { it.isCustom }
                mutableWarmupError.value = null
            } catch (c: kotlinx.coroutines.CancellationException) {
                throw c
            } catch (failure: Exception) {
                mutableWarmupError.value = failure.message ?: "Offline CAS warm-up failed"
            }
        }

        val initialEpoch = workspaceEpoch.get()
        viewModelScope.launch(Dispatchers.IO) {
            warmupJob.join()
            pageMutex.withLock {
                try {
                    val allPages = notebookRepo.listPages()
                    mutablePages.value = allPages
                    val activeId = notebookRepo.getActivePageId()
                    val activeMeta = allPages.firstOrNull { it.id == activeId }
                        ?: allPages.firstOrNull()
                        ?: notebookRepo.createPage("Main Notebook")
                    mutableCurrentPage.value = activeMeta

                    if (workspaceEpoch.get() != initialEpoch) return@withLock
                    val restored = notebookRepo.loadPage(activeMeta.id, parser, graph)
                    if (workspaceEpoch.get() != initialEpoch) return@withLock
                    if (restored != null && restored.strokes.isNotEmpty()) {
                        restored.blocks.forEach { coordinator.registerTicket(it.ticket) }
                        var mergedAny = false
                        mutableInkWorkspace.update { live ->
                            if (workspaceEpoch.get() != initialEpoch) {
                                live
                            } else if (live.strokes.isEmpty()) {
                                restored
                            } else {
                                mergedAny = true
                                live.copy(
                                    strokes = (restored.strokes + live.strokes).distinctBy { it.id },
                                    blocks = (restored.blocks + live.blocks).distinctBy { it.id },
                                    version = live.version + 1
                                )
                            }
                        }
                        updateCanUndoRedo()
                        if (mergedAny) scheduleAutoSave()
                    }
                } catch (c: kotlinx.coroutines.CancellationException) {
                    throw c
                } catch (e: Exception) {
                    android.util.Log.e("AxioLoomViewModel", "Error loading initial page", e)
                }
            }
        }
    }

    fun setToolMode(mode: CanvasToolMode) {
        mutableToolMode.value = mode
    }

    private fun updateCanUndoRedo() {
        mutableCanUndo.value = historyManager.canUndo
        mutableCanRedo.value = historyManager.canRedo
    }

    private fun cancelAutoSave() = synchronized(autoSaveLock) {
        autoSaveJob?.cancel()
        autoSaveJob = null
    }

    private fun cancelSliderJobs() {
        scrubSequence.incrementAndGet()
        sliderScrubJob?.cancel()
        sliderScrubJob = null
        sliderCommitJob?.cancel()
        sliderCommitJob = null
        mutableFastNumericOverrides.value = emptyMap()
    }

    private fun scheduleAutoSave() = synchronized(autoSaveLock) {
        autoSaveJob?.cancel()
        val expectedEpoch = workspaceEpoch.get()
        autoSaveJob = viewModelScope.launch(Dispatchers.IO) {
            delay(1000L)
            pageMutex.withLock {
                ensureActive()
                if (workspaceEpoch.get() != expectedEpoch) return@withLock
                val currentId = mutableCurrentPage.value?.id ?: return@withLock
                val snapshot = mutableInkWorkspace.value
                notebookRepo.savePage(currentId, snapshot)
                val allPages = notebookRepo.listPages()
                mutablePages.value = allPages
                if (mutableCurrentPage.value?.id == currentId) {
                    mutableCurrentPage.value = allPages.firstOrNull { it.id == currentId }
                }
            }
        }
    }

    fun undo() {
        val diff = historyManager.undo(mutableInkWorkspace.value) ?: return
        updateCanUndoRedo()
        applyWorkspaceDiff(diff)
    }

    fun redo() {
        val diff = historyManager.redo(mutableInkWorkspace.value) ?: return
        updateCanUndoRedo()
        applyWorkspaceDiff(diff)
    }

    private fun applyWorkspaceDiff(diff: WorkspaceDiff) {
        mutableInkWorkspace.value = diff.targetState
        diff.removedBlockIds.forEach { id ->
            coordinator.forget(id)
            mutableRecognitionMessages.update { it - id }
            viewModelScope.launch { graph.remove(id) }
        }
        diff.addedOrChangedBlocks.forEach { block ->
            coordinator.registerTicket(block.ticket)
            if (block.intent != null) {
                viewModelScope.launch { graph.upsert(block.id, block.intent, block.transform) }
            } else if (block.needsRecognition) {
                mutableRecognitionMessages.update { it + (block.id to "Recognizing handwriting...") }
                coordinator.submit(block)
            }
        }
        scheduleAutoSave()
    }

    fun commitFinishedTimedStroke(timed: TimedStroke) {
        try {
            val previousState = mutableInkWorkspace.value
            val tCluster0 = System.nanoTime()
            val commitResult = reducer.commit(previousState, timed)
            val tCluster = (System.nanoTime() - tCluster0) / 1e6
            mutableTelemetry.update { it.copy(clusteringTimeMs = tCluster) }

            historyManager.recordCommit(previousState)
            updateCanUndoRedo()

            mutableInkWorkspace.value = commitResult.state
            mutableInputError.value = null

            commitResult.removedBlockIds.forEach { id ->
                coordinator.forget(id)
                mutableRecognitionMessages.update { it - id }
                viewModelScope.launch { graph.remove(id) }
            }

            commitResult.invalidatedBlockIds.forEach { id ->
                viewModelScope.launch { graph.remove(id) }
            }

            val blocksById = commitResult.state.blocks.associateBy { it.id }
            commitResult.dirtyBlockIds.forEach { id ->
                blocksById[id]?.let { block ->
                    mutableRecognitionMessages.update { it + (id to "Recognizing handwriting...") }
                    coordinator.submit(block)
                }
            }
            scheduleAutoSave()
        } catch (failure: Exception) {
            mutableInputError.value = failure.message ?: "Failed to commit stroke"
        }
    }

    fun commitFinishedStroke(stroke: Stroke) {
        try {
            val timed = TimedStroke.fromStroke(stroke, SystemClock.elapsedRealtime())
            commitFinishedTimedStroke(timed)
        } catch (failure: Exception) {
            mutableInputError.value = failure.message ?: "Failed to process native stroke"
        }
    }

    fun recordMoveBlockUndo() {
        historyManager.recordCommit(mutableInkWorkspace.value)
        mutableCanUndo.value = historyManager.canUndo
        mutableCanRedo.value = historyManager.canRedo
    }

    fun moveBlock(blockId: UUID, deltaWorld: Offset) {
        if (deltaWorld.x == 0f && deltaWorld.y == 0f) return
        var moved = false
        mutableInkWorkspace.update { state ->
            val targetBlock = state.blocks.firstOrNull { it.id == blockId } ?: return@update state
            moved = true
            val blockStrokeIds = targetBlock.strokeIds
            val updatedBlocks = state.blocks.map { block ->
                if (block.id == blockId) {
                    val translatedStrokes = block.strokes.map { it.translate(deltaWorld.x, deltaWorld.y) }
                    val newBounds = Rect(
                        block.bounds.left + deltaWorld.x,
                        block.bounds.top + deltaWorld.y,
                        block.bounds.right + deltaWorld.x,
                        block.bounds.bottom + deltaWorld.y
                    )
                    val newAnchor = block.resultAnchorPoint?.let { it + deltaWorld }
                    block.copy(
                        strokes = translatedStrokes,
                        bounds = newBounds,
                        resultAnchorPoint = newAnchor
                    )
                } else block
            }
            val updatedStrokes = state.strokes.map { stroke ->
                if (stroke.id in blockStrokeIds) {
                    stroke.translate(deltaWorld.x, deltaWorld.y)
                } else stroke
            }
            state.copy(strokes = updatedStrokes, blocks = updatedBlocks, version = state.version + 1)
        }
        if (moved) scheduleAutoSave()
    }

    fun toggleBlockDisplayMode(blockId: UUID) {
        mutableInkWorkspace.update { state ->
            state.copy(
                blocks = state.blocks.map { b ->
                    if (b.id == blockId) {
                        val next = if (b.displayMode == BlockDisplayMode.HANDWRITTEN) BlockDisplayMode.TYPESET else BlockDisplayMode.HANDWRITTEN
                        b.copy(displayMode = next)
                    } else b
                },
                version = state.version + 1
            )
        }
        scheduleAutoSave()
    }

    fun setBlockTransform(blockId: UUID, transform: SymbolicTransform) {
        mutableInkWorkspace.update { state ->
            state.copy(
                blocks = state.blocks.map { b ->
                    if (b.id == blockId) b.copy(transform = transform) else b
                },
                version = state.version + 1
            )
        }
        viewModelScope.launch {
            graph.setTransform(blockId, transform)
            scheduleAutoSave()
        }
    }

    fun injectManualLatex(ticket: BlockRevision, latex: String): Boolean {
        return coordinator.injectManualLatex(ticket, latex)
    }

    fun selectBlockAlternative(blockId: UUID, alternativeLatex: String) {
        val block = mutableInkWorkspace.value.blocks.firstOrNull { it.id == blockId } ?: return
        val currentLatex = block.recognizedLatex
        val newAlts = (listOfNotNull(currentLatex) + block.alternatives)
            .distinct()
            .filter { it != alternativeLatex }
        coordinator.injectManualLatex(block.ticket, alternativeLatex, newAlts)
    }

    suspend fun getDerivationSteps(blockId: UUID): List<com.axioloom.app.domain.cas.DerivationStep> {
        val block = mutableInkWorkspace.value.blocks.firstOrNull { it.id == blockId } ?: return emptyList()
        val bindings = graph.getBindingsForBlock(blockId)
        return com.axioloom.app.domain.cas.StepDerivationEngine.deriveSteps(block, bindings, cas)
    }

    fun togglePhysicalConstants() {
        val next = !mutablePhysicalConstantsEnabled.value
        mutablePhysicalConstantsEnabled.value = next
        viewModelScope.launch {
            constantsMutex.withLock {
                val desired = mutablePhysicalConstantsEnabled.value
                if (desired) {
                    graph.setGlobalConstants(com.axioloom.app.domain.model.EngineeringConstants.getPhysicalConstantsBindings())
                } else {
                    graph.setGlobalConstants(emptyMap())
                }
                scheduleAutoSave()
            }
        }
    }

    fun setBlockSolveTarget(blockId: UUID, targetVar: String) {
        val block = mutableInkWorkspace.value.blocks.firstOrNull { it.id == blockId } ?: return
        val latex = block.recognizedLatex ?: return
        viewModelScope.launch {
            try {
                val bound = graph.state.value.symbolOwners.keys
                    .filter { it != block.intent?.definedSymbol }
                    .map { it.name }
                    .toSet()
                val expectedEpoch = workspaceEpoch.get()
                val expectedTicket = block.ticket
                val transpiled = parser.transpile(latex, boundSymbols = bound, solveTarget = targetVar)
                var applied = false
                mutableInkWorkspace.update { state ->
                    if (workspaceEpoch.get() != expectedEpoch || state.blocks.none { it.ticket == expectedTicket }) {
                        applied = false
                        state
                    } else {
                        applied = true
                        state.copy(
                            blocks = state.blocks.map { b ->
                                if (b.id == blockId) {
                                    b.copy(
                                        intent = transpiled.intent,
                                        solveTarget = targetVar,
                                        status = BlockStatus.Dirty
                                    )
                                } else b
                            },
                            version = state.version + 1
                        )
                    }
                }
                if (!applied) return@launch
                val liveBlock = mutableInkWorkspace.value.blocks.firstOrNull { it.id == blockId } ?: return@launch
                if (workspaceEpoch.get() != expectedEpoch) return@launch
                graph.upsert(blockId, transpiled.intent, liveBlock.transform)
                scheduleAutoSave()
            } catch (c: kotlinx.coroutines.CancellationException) {
                throw c
            } catch (failure: Exception) {
                mutableInputError.value = failure.message ?: "Could not solve for $targetVar"
            }
        }
    }

    private var sliderCommitJob: Job? = null

    private var sliderScrubJob: Job? = null
    private val scrubSequence = java.util.concurrent.atomic.AtomicLong(0L)

    fun onParameterSliderScrub(varName: String, value: Double) {
        sliderCommitJob?.cancel()
        val ticket = scrubSequence.incrementAndGet()
        sliderScrubJob?.cancel()
        sliderScrubJob = viewModelScope.launch(Dispatchers.Default) {
            val results = FastNumericPropagator.propagate(
                graph = graph.state.value,
                blocks = mutableInkWorkspace.value.blocks,
                overrides = mapOf(varName to value)
            )
            ensureActive()
            if (scrubSequence.get() == ticket) {
                mutableFastNumericOverrides.value = results
            }
        }
    }

    fun onParameterSliderRelease(blockId: UUID, varName: String, value: Double) {
        val epoch = workspaceEpoch.get()
        sliderCommitJob?.cancel()
        sliderCommitJob = viewModelScope.launch {
            delay(150L) // 150ms debounced CAS pass
            if (workspaceEpoch.get() != epoch) return@launch
            doCommitParameterScrub(blockId, varName, value, epoch)
        }
    }

    fun commitParameterScrub(blockId: UUID, varName: String, value: Double) {
        val epoch = workspaceEpoch.get()
        sliderCommitJob?.cancel()
        sliderCommitJob = viewModelScope.launch {
            doCommitParameterScrub(blockId, varName, value, epoch)
        }
    }

    private suspend fun doCommitParameterScrub(blockId: UUID, varName: String, value: Double, expectedEpoch: Long) {
        scrubSequence.incrementAndGet()
        sliderScrubJob?.cancel()
        val block = mutableInkWorkspace.value.blocks.firstOrNull { it.id == blockId } ?: run {
            mutableFastNumericOverrides.value = emptyMap()
            return
        }
        val formatted = FastNumericPropagator.formatSignificant(value, 4)
        val currentLatex = block.recognizedLatex ?: "$varName = $formatted"
        val newLatex = if (currentLatex.contains("=")) {
            "${currentLatex.substringBefore("=").trim()} = $formatted"
        } else {
            "$varName = $formatted"
        }
        val bound = graph.state.value.symbolOwners.keys
            .filter { it.name != varName }
            .map { it.name }
            .toSet()
        try {
            val expectedTicket = block.ticket
            val transpiled = parser.transpile(newLatex, boundSymbols = bound)
            if (workspaceEpoch.get() != expectedEpoch) return
            var applied = false
            mutableInkWorkspace.update { state ->
                if (workspaceEpoch.get() != expectedEpoch || state.blocks.none { it.ticket == expectedTicket }) {
                    applied = false
                    state
                } else {
                    applied = true
                    state.copy(
                        blocks = state.blocks.map { b ->
                            if (b.id == blockId) {
                                b.copy(
                                    recognizedLatex = transpiled.cleanLatex,
                                    intent = transpiled.intent,
                                    status = BlockStatus.Dirty
                                )
                            } else b
                        },
                        version = state.version + 1
                    )
                }
            }
            if (!applied) return
            mutableFastNumericOverrides.value = emptyMap()
            val liveBlock = mutableInkWorkspace.value.blocks.firstOrNull { it.id == blockId } ?: return
            if (workspaceEpoch.get() != expectedEpoch) return
            graph.upsert(blockId, transpiled.intent, liveBlock.transform)
            scheduleAutoSave()
        } catch (c: kotlinx.coroutines.CancellationException) {
            throw c
        } catch (_: Exception) {
            mutableFastNumericOverrides.value = emptyMap()
        }
    }

    fun addCustomPrototype(label: String, latex: String, strokePolylines: List<List<androidx.compose.ui.geometry.Offset>>) {
        viewModelScope.launch(Dispatchers.IO) {
            prototypeClassifier.addCustomPrototype(label, latex, strokePolylines, saveToFile = true)
            mutableCustomPrototypes.value = prototypeClassifier.getPrototypes().filter { it.isCustom }
        }
    }

    fun groupBlocksAsSystem(blockIds: List<UUID>) {
        val currentState = mutableInkWorkspace.value
        val blocks = currentState.blocks.filter { it.id in blockIds }
        val synthesized = spatialSynthesizer.synthesizeEquationSystem(blocks) ?: return
        val systemBlocks = synthesized.equationBlocks
        if (systemBlocks.size < 2) return
        val primaryBlock = systemBlocks.first()
        val primaryId = primaryBlock.id
        val remainingIds = systemBlocks.drop(1).map { it.id }.toSet()
        val mergedStrokes = systemBlocks.flatMap { it.strokes }.distinctBy { it.id }
        val mergedBounds = systemBlocks.drop(1).fold(primaryBlock.bounds) { acc, b ->
            Rect(
                minOf(acc.left, b.bounds.left),
                minOf(acc.top, b.bounds.top),
                maxOf(acc.right, b.bounds.right),
                maxOf(acc.bottom, b.bounds.bottom)
            )
        }
        val expectedEpoch = workspaceEpoch.get()
        historyManager.recordCommit(currentState)
        updateCanUndoRedo()
        systemBlocks.forEach { idBlock ->
            coordinator.forget(idBlock.id)
            mutableRecognitionMessages.update { msgs -> msgs - idBlock.id }
        }
        mutableInkWorkspace.update { state ->
            val updatedBlocks = state.blocks.filter { it.id !in remainingIds }.map { b ->
                if (b.id == primaryId) {
                    b.copy(
                        strokes = mergedStrokes,
                        bounds = mergedBounds,
                        recognizedLatex = synthesized.synthesizedLatex,
                        intent = synthesized.intent,
                        revision = b.revision + 1L,
                        status = BlockStatus.Dirty
                    )
                } else b
            }
            state.copy(blocks = updatedBlocks, version = state.version + 1)
        }
        val updatedPrimary = mutableInkWorkspace.value.blocks.firstOrNull { it.id == primaryId }
        val updatedTicket = updatedPrimary?.ticket
        updatedPrimary?.let { coordinator.registerTicket(it.ticket) }
        viewModelScope.launch {
            remainingIds.forEach { graph.remove(it) }
            graph.remove(primaryId)
            if (workspaceEpoch.get() == expectedEpoch && updatedTicket != null &&
                mutableInkWorkspace.value.blocks.any { it.ticket == updatedTicket }
            ) {
                graph.upsert(primaryId, synthesized.intent, updatedPrimary.transform)
                scheduleAutoSave()
            }
        }
    }

    private fun handleRecognitionOutcome(ticket: BlockRevision, outcome: BlockRecognitionOutcome) {
        viewModelScope.launch(Dispatchers.Main.immediate) {
            if (::warmupJob.isInitialized) warmupJob.join()
            val currentState = mutableInkWorkspace.value
            val targetBlock = currentState.blocks.firstOrNull { it.id == ticket.blockId } ?: return@launch
            if (targetBlock.ticket != ticket) return@launch

            when (outcome) {
                is BlockRecognitionOutcome.Recognized -> {
                    val sourceTag = when (outcome.source) {
                        RecognitionSource.MANUAL_TEST -> "Manual test input"
                        RecognitionSource.PROTOTYPE_FALLBACK -> "Handwriting Calibrator"
                        RecognitionSource.ONNX_MODEL -> "ONNX HMER"
                    }
                    try {
                        val bound = graph.state.value.symbolOwners.keys
                            .filter { it != targetBlock.intent?.definedSymbol }
                            .map { it.name }
                            .toSet()
                        val isManual = outcome.source == RecognitionSource.MANUAL_TEST
                        val candidates = if (isManual) mutableListOf() else targetBlock.candidateSolveVars.toMutableList()
                        var chosenTarget = if (isManual) null else targetBlock.solveTarget
                        val transpiled = try {
                            parser.transpile(outcome.latex, boundSymbols = bound, solveTarget = chosenTarget)
                        } catch (ambiguous: AmbiguousSolveVariableException) {
                            if (candidates.isEmpty()) candidates.addAll(ambiguous.candidates)
                            val defaultTarget = ambiguous.candidates.first()
                            chosenTarget = defaultTarget
                            parser.transpile(outcome.latex, boundSymbols = bound, solveTarget = defaultTarget)
                        }

                        mutableInkWorkspace.update { state ->
                            state.copy(
                                blocks = state.blocks.map { block ->
                                    if (block.ticket == ticket) {
                                        block.copy(
                                            recognizedLatex = transpiled.cleanLatex,
                                            intent = transpiled.intent,
                                            status = BlockStatus.Dirty,
                                            solveTarget = if (transpiled.intent is MathIntent.EquationSolve) transpiled.intent.targetVar else chosenTarget,
                                            candidateSolveVars = candidates,
                                            alternatives = outcome.alternatives
                                        )
                                    } else block
                                },
                                version = state.version + 1
                            )
                        }
                        mutableRecognitionMessages.update { it + (ticket.blockId to sourceTag) }
                        val liveTarget = mutableInkWorkspace.value.blocks.firstOrNull { it.ticket == ticket } ?: return@launch
                        val tCas0 = System.nanoTime()
                        graph.upsert(ticket.blockId, transpiled.intent, liveTarget.transform)
                        val tCas = (System.nanoTime() - tCas0) / 1e6
                        mutableTelemetry.update { it.copy(casEvalTimeMs = tCas) }

                        // Re-transpile EquationSolve blocks if newly bound symbol matches their solveTarget
                        val definedVar = when (val inT = transpiled.intent) {
                            is com.axioloom.app.domain.model.MathIntent.Assignment -> inT.variableName
                            is com.axioloom.app.domain.model.MathIntent.FunctionDef -> inT.funcName
                            else -> null
                        }
                        val recEpoch = workspaceEpoch.get()
                        if (definedVar != null) {
                            val allBound = graph.state.value.symbolOwners.keys.map { it.name }.toSet()
                            mutableInkWorkspace.value.blocks.filter { it.id != ticket.blockId }.forEach { otherBlock ->
                                if (workspaceEpoch.get() != recEpoch) return@forEach
                                val eqSolve = otherBlock.intent as? com.axioloom.app.domain.model.MathIntent.EquationSolve
                                if (eqSolve != null && (eqSolve.targetVar == definedVar || eqSolve.lhs.references().any { it.name == definedVar })) {
                                    val otherTicket = otherBlock.ticket
                                    otherBlock.recognizedLatex?.let { rawLatex ->
                                        try {
                                            val nextTarget = if (eqSolve.targetVar == definedVar) null else eqSolve.targetVar
                                            val retranspiled = try {
                                                parser.transpile(rawLatex, boundSymbols = allBound, solveTarget = nextTarget)
                                            } catch (ambiguous: AmbiguousSolveVariableException) {
                                                parser.transpile(rawLatex, boundSymbols = allBound, solveTarget = ambiguous.candidates.first())
                                            }
                                            var updatedOther = false
                                            mutableInkWorkspace.update { s ->
                                                if (workspaceEpoch.get() != recEpoch || s.blocks.none { it.ticket == otherTicket }) {
                                                    updatedOther = false
                                                    s
                                                } else {
                                                    updatedOther = true
                                                    s.copy(blocks = s.blocks.map { b ->
                                                        if (b.ticket == otherTicket) {
                                                            b.copy(
                                                                intent = retranspiled.intent,
                                                                solveTarget = (retranspiled.intent as? MathIntent.EquationSolve)?.targetVar,
                                                                status = BlockStatus.Dirty
                                                            )
                                                        } else b
                                                    }, version = s.version + 1)
                                                }
                                            }
                                            if (updatedOther && workspaceEpoch.get() == recEpoch) {
                                                val liveOther = mutableInkWorkspace.value.blocks.firstOrNull { it.ticket == otherTicket }
                                                if (liveOther != null) {
                                                    graph.upsert(otherBlock.id, retranspiled.intent, liveOther.transform)
                                                }
                                            }
                                        } catch (c: kotlinx.coroutines.CancellationException) {
                                            throw c
                                        } catch (_: Exception) {}
                                    }
                                }
                            }
                        }

                        scheduleAutoSave()
                    } catch (c: kotlinx.coroutines.CancellationException) {
                        throw c
                    } catch (parseFailure: Exception) {
                        val msg = parseFailure.message ?: "Parse error"
                        mutableInkWorkspace.update { state ->
                            state.copy(
                                blocks = state.blocks.map { block ->
                                    if (block.ticket == ticket) {
                                        block.copy(
                                            recognizedLatex = outcome.latex,
                                            intent = null,
                                            solveTarget = null,
                                            candidateSolveVars = emptyList(),
                                            status = BlockStatus.Error(msg),
                                            alternatives = outcome.alternatives
                                        )
                                    } else block
                                },
                                version = state.version + 1
                            )
                        }
                        mutableRecognitionMessages.update { it + (ticket.blockId to "$sourceTag \u00B7 Parse error") }
                        graph.remove(ticket.blockId)
                        scheduleAutoSave()
                    }
                }
                is BlockRecognitionOutcome.ModelUnavailable -> {
                    mutableRecognitionMessages.update {
                        it + (ticket.blockId to "${outcome.reason} (Long-press block to enter LaTeX)")
                    }
                }
                is BlockRecognitionOutcome.Failed -> {
                    mutableRecognitionMessages.update { it + (ticket.blockId to outcome.reason) }
                }
            }
        }
    }

    fun submitLatex(
        latex: String,
        blockId: UUID = UUID.randomUUID(),
        boundSymbols: Set<String> = emptySet(),
        solveTarget: String? = null
    ): UUID {
        viewModelScope.launch {
            try {
                val parsed = parser.transpile(latex, boundSymbols, solveTarget)
                graph.upsert(blockId, parsed.intent)
                mutableInputError.value = null
                scheduleAutoSave()
            } catch (failure: Throwable) {
                mutableInputError.value = failure.message ?: "Could not parse this expression"
            }
        }
        return blockId
    }

    fun removeBlock(blockId: UUID) {
        coordinator.forget(blockId)
        mutableRecognitionMessages.update { it - blockId }
        val previousState = mutableInkWorkspace.value
        val targetBlock = previousState.blocks.firstOrNull { it.id == blockId }
        val strokeIdsToRemove = targetBlock?.strokeIds ?: emptySet()
        historyManager.recordCommit(previousState)
        mutableInkWorkspace.update { state ->
            state.copy(
                blocks = state.blocks.filterNot { it.id == blockId },
                strokes = state.strokes.filterNot { it.id in strokeIdsToRemove },
                version = state.version + 1
            )
        }
        viewModelScope.launch { graph.remove(blockId) }
        updateCanUndoRedo()
        scheduleAutoSave()
    }

    fun eraseStrokes(erasedStrokeIds: Set<UUID>) {
        if (erasedStrokeIds.isEmpty()) return
        val startEpoch = workspaceEpoch.get()
        viewModelScope.launch(Dispatchers.Default) {
            eraseMutex.withLock {
                if (workspaceEpoch.get() != startEpoch) return@withLock
                val previousState = mutableInkWorkspace.value
                var result = reducer.erase(previousState, erasedStrokeIds)
                if (result.state.version == previousState.version) return@withLock

                var applied = false
                var committedState = result.state
                var undoBaseline = previousState
                mutableInkWorkspace.update { liveState ->
                    applied = false
                    if (workspaceEpoch.get() != startEpoch) {
                        liveState
                    } else if (liveState.version == previousState.version) {
                        applied = true
                        undoBaseline = previousState
                        committedState = result.state
                        result.state
                    } else {
                        val retried = reducer.erase(liveState, erasedStrokeIds)
                        result = retried
                        applied = retried.state.version != liveState.version
                        undoBaseline = liveState
                        committedState = retried.state
                        retried.state
                    }
                }
                if (!applied) return@withLock
                historyManager.recordCommit(undoBaseline)
                updateCanUndoRedo()

                result.removedBlockIds.forEach { id ->
                    if (workspaceEpoch.get() != startEpoch) return@withLock
                    coordinator.forget(id)
                    mutableRecognitionMessages.update { it - id }
                    graph.remove(id)
                }
                result.invalidatedBlockIds.forEach { id ->
                    if (workspaceEpoch.get() != startEpoch) return@withLock
                    coordinator.forget(id)
                    mutableRecognitionMessages.update { it - id }
                    graph.remove(id)
                }
                if (workspaceEpoch.get() != startEpoch) return@withLock
                val blocksById = committedState.blocks.associateBy { it.id }
                result.dirtyBlockIds.forEach { id ->
                    if (workspaceEpoch.get() != startEpoch) return@withLock
                    val block = blocksById[id] ?: return@forEach
                    coordinator.submit(block)
                }
                scheduleAutoSave()
            }
        }
    }

    fun eraseAt(worldPos: Offset, radiusPx: Float = 24f): Boolean {
        val currentState = mutableInkWorkspace.value
        if (currentState.strokes.isEmpty()) return false

        val radiusSq = radiusPx * radiusPx
        val erasedStrokes = currentState.strokes.filter { stroke ->
            val b = stroke.bounds
            if (worldPos.x < b.left - radiusPx || worldPos.x > b.right + radiusPx ||
                worldPos.y < b.top - radiusPx || worldPos.y > b.bottom + radiusPx) {
                false
            } else {
                stroke.points.any { p ->
                    val dx = p.x - worldPos.x
                    val dy = p.y - worldPos.y
                    (dx * dx + dy * dy) <= radiusSq
                } || (1 until stroke.points.size).any { i ->
                    val p1 = stroke.points[i - 1]
                    val p2 = stroke.points[i]
                    distanceToSegmentSq(worldPos.x, worldPos.y, p1.x, p1.y, p2.x, p2.y) <= radiusSq
                }
            }
        }

        if (erasedStrokes.isEmpty()) return false

        val erasedIds = erasedStrokes.mapTo(HashSet()) { it.id }
        eraseStrokes(erasedIds)
        return true
    }

    private fun distanceToSegmentSq(px: Float, py: Float, x1: Float, y1: Float, x2: Float, y2: Float): Float {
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

    fun clearWorkspace() {
        val clearEpoch = workspaceEpoch.incrementAndGet()
        cancelAutoSave()
        cancelSliderJobs()
        val currentId = mutableCurrentPage.value?.id
        if (currentId != null) {
            viewModelScope.launch(Dispatchers.IO) {
                pageMutex.withLock {
                    if (workspaceEpoch.get() != clearEpoch) return@withLock
                    notebookRepo.savePage(currentId, InkWorkspaceState())
                    val allPages = notebookRepo.listPages()
                    mutablePages.value = allPages
                    if (mutableCurrentPage.value?.id == currentId) {
                        mutableCurrentPage.value = allPages.firstOrNull { it.id == currentId }
                    }
                }
            }
        }
        historyManager.clear()
        updateCanUndoRedo()

        val previousIds = mutableInkWorkspace.value.blocks.map { it.id }
        mutableInkWorkspace.value = InkWorkspaceState()
        mutableRecognitionMessages.value = emptyMap()
        mutableInputError.value = null
        previousIds.forEach { id ->
            coordinator.forget(id)
            viewModelScope.launch { graph.remove(id) }
        }
    }

    fun loadTemplate(template: com.axioloom.app.domain.templates.EngineeringTemplate) {
        val epoch = workspaceEpoch.incrementAndGet()
        cancelAutoSave()
        cancelSliderJobs()
        val previousState = mutableInkWorkspace.value
        val prevIds = previousState.blocks.map { it.id }
        viewModelScope.launch {
            prevIds.forEach {
                coordinator.forget(it)
                graph.remove(it)
            }

            val templateState = com.axioloom.app.domain.templates.WorkspaceTemplates.instantiateTemplate(template)
            if (workspaceEpoch.get() != epoch) return@launch
            historyManager.recordCommit(previousState)
            updateCanUndoRedo()

            val bound = mutableSetOf<String>()
            val populatedBlocks = mutableListOf<com.axioloom.app.domain.model.EquationBlock>()

            for (block in templateState.blocks) {
                if (workspaceEpoch.get() != epoch) return@launch
                val latex = block.recognizedLatex
                if (latex != null) {
                    try {
                        val transpiled = parser.transpile(latex, boundSymbols = bound)
                        graph.upsert(block.id, transpiled.intent)
                        val gb = graph.state.value.blocks[block.id]
                        val updatedBlock = block.copy(
                            intent = transpiled.intent,
                            result = gb?.result,
                            status = gb?.status ?: com.axioloom.app.domain.model.BlockStatus.Ready
                        )
                        populatedBlocks += updatedBlock
                        transpiled.intent.let {
                            if (it is com.axioloom.app.domain.model.MathIntent.Assignment) bound += it.variableName
                            else if (it is com.axioloom.app.domain.model.MathIntent.FunctionDef) bound += it.funcName
                        }
                    } catch (c: kotlinx.coroutines.CancellationException) {
                        throw c
                    } catch (e: Exception) {
                        populatedBlocks += block.copy(status = BlockStatus.Error(e.message ?: "Parse error"))
                    }
                } else {
                    populatedBlocks += block
                }
            }

            if (workspaceEpoch.get() != epoch) return@launch
            populatedBlocks.forEach { coordinator.registerTicket(it.ticket) }
            mutableInkWorkspace.value = templateState.copy(blocks = populatedBlocks, version = previousState.version + 1L)
            mutableRecognitionMessages.value = emptyMap()
            mutableInputError.value = null
            scheduleAutoSave()
        }
    }

    fun importCustomHmerModel(modelUri: android.net.Uri, vocabUri: android.net.Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            if (::warmupJob.isInitialized) warmupJob.join()
            modelMutex.withLock {
                try {
                    val resolver = getApplication<Application>().contentResolver
                    val importResult = resolver.openInputStream(modelUri)?.use { mStream ->
                        resolver.openInputStream(vocabUri)?.use { vStream ->
                            externalModelManager.importCustomModel(mStream, vStream)
                        }
                    } ?: run {
                        mutableInputError.value = "Could not open selected model or vocabulary file"
                        return@withLock
                    }
                    importResult.onFailure { err ->
                        mutableInputError.value = "Model import failed: ${err.message ?: err.javaClass.simpleName}"
                        mutableExternalModelStatus.value = externalModelManager.getStatus()
                        return@withLock
                    }
                    val res = hmerEngine.reload()
                    val customLoaded = hmerEngine.isCustomModelActive()
                    if (!customLoaded) {
                        externalModelManager.clearCustomModel()
                        mutableInputError.value = "Imported ONNX model failed to load; reverted to bundled model"
                    } else {
                        mutableInputError.value = null
                    }
                    isHmerNeuralReady.value = res is com.axioloom.app.ml.hmer.HmerAvailability.Ready
                    mutableIsCustomModelActive.value = customLoaded
                    mutableExternalModelStatus.value = externalModelManager.getStatus()
                } catch (c: kotlinx.coroutines.CancellationException) {
                    throw c
                } catch (e: Exception) {
                    mutableInputError.value = "Model import failed: ${e.message ?: e.javaClass.simpleName}"
                }
            }
        }
    }

    fun clearCustomHmerModel() {
        viewModelScope.launch(Dispatchers.IO) {
            if (::warmupJob.isInitialized) warmupJob.join()
            modelMutex.withLock {
                try {
                    externalModelManager.clearCustomModel()
                    val res = hmerEngine.reload()
                    val customLoaded = hmerEngine.isCustomModelActive()
                    if (!customLoaded) {
                        externalModelManager.clearCustomModel()
                        mutableInputError.value = "Imported ONNX model failed to load; reverted to bundled model"
                    } else {
                        mutableInputError.value = null
                    }
                    isHmerNeuralReady.value = res is com.axioloom.app.ml.hmer.HmerAvailability.Ready
                    mutableIsCustomModelActive.value = customLoaded
                    mutableExternalModelStatus.value = externalModelManager.getStatus()
                } catch (c: kotlinx.coroutines.CancellationException) {
                    throw c
                } catch (e: Exception) {
                    mutableInputError.value = "Failed to clear custom model: ${e.message ?: e.javaClass.simpleName}"
                }
            }
        }
    }

    fun importImageBitmap(bitmap: android.graphics.Bitmap) {
        viewModelScope.launch(Dispatchers.Default) {
            try {
                val t0 = System.nanoTime()
                val tensor = com.axioloom.app.ml.hmer.ImageMathPreprocessor.preprocess(bitmap)
                val tRaster = (System.nanoTime() - t0) / 1e6

                val tInfer0 = System.nanoTime()
                val outcome = hmerEngine.recognize(tensor)
                val tInfer = (System.nanoTime() - tInfer0) / 1e6

                when {
                    outcome is HmerInferenceResult.Recognized && outcome.latex.isNotBlank() -> {
                        insertEquationTemplate(outcome.latex, Offset(200f, 200f))
                    }
                    outcome is HmerInferenceResult.Failed -> {
                        mutableInputError.value = outcome.reason
                    }
                    outcome is HmerInferenceResult.Unavailable -> {
                        mutableInputError.value = outcome.reason
                    }
                    else -> {
                        mutableInputError.value = "HMER ONNX model is required for camera OCR import"
                    }
                }

                mutableTelemetry.update {
                    it.copy(
                        rasterTimeMs = tRaster,
                        hmerInferenceTimeMs = tInfer,
                        jvmHeapUsedMb = (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / (1024 * 1024)
                    )
                }
            } catch (c: kotlinx.coroutines.CancellationException) {
                throw c
            } catch (e: Throwable) {
                mutableInputError.value = "Image OCR failed: ${e.message ?: e.javaClass.simpleName}"
            }
        }
    }

    fun insertEquationTemplate(templateLatex: String, worldPos: Offset) {
        viewModelScope.launch {
            val blockId = UUID.randomUUID()
            val strokeId = UUID.randomUUID()
            val bounds = Rect(worldPos.x, worldPos.y, worldPos.x + 220f, worldPos.y + 60f)
            val p1 = com.axioloom.app.domain.model.InkPoint(bounds.left, bounds.center.y, 0L)
            val p2 = com.axioloom.app.domain.model.InkPoint(bounds.right, bounds.center.y, 10L)
            val geom = com.axioloom.app.domain.model.StrokeGeometry(strokeId, listOf(p1, p2), bounds)
            val stroke = com.axioloom.app.domain.model.TimedStroke.forTesting(geom)

            val bound = graph.state.value.symbolOwners.keys.map { it.name }.toSet()
            val transpiled = try {
                parser.transpile(templateLatex, boundSymbols = bound)
            } catch (_: Exception) {
                null
            }

            val newBlock = com.axioloom.app.domain.model.EquationBlock(
                id = blockId,
                strokes = listOf(stroke),
                bounds = bounds,
                medianStrokeHeight = 24f,
                resultAnchorPoint = Offset(bounds.right + 20f, bounds.center.y),
                recognizedLatex = templateLatex,
                intent = transpiled?.intent,
                displayMode = com.axioloom.app.domain.model.BlockDisplayMode.TYPESET,
                status = if (transpiled != null) com.axioloom.app.domain.model.BlockStatus.Ready else com.axioloom.app.domain.model.BlockStatus.Error("Parse error")
            )

            coordinator.registerTicket(newBlock.ticket)
            val prevSnapshot = mutableInkWorkspace.value
            mutableInkWorkspace.update { current ->
                current.copy(
                    strokes = current.strokes + stroke,
                    blocks = current.blocks + newBlock,
                    version = current.version + 1
                )
            }
            historyManager.recordCommit(prevSnapshot)
            updateCanUndoRedo()
            if (transpiled != null) {
                graph.upsert(newBlock.id, transpiled.intent)
                val gb = graph.state.value.blocks[newBlock.id]
                if (gb != null) {
                    mutableInkWorkspace.update { s ->
                        s.copy(
                            blocks = s.blocks.map { if (it.id == newBlock.id) it.copy(result = gb.result, status = gb.status) else it },
                            version = s.version + 1
                        )
                    }
                }
            }
            scheduleAutoSave()
        }
    }

    fun createNewPage(title: String = "Untitled") {
        val epoch = workspaceEpoch.incrementAndGet()
        cancelAutoSave()
        cancelSliderJobs()
        viewModelScope.launch(Dispatchers.IO) {
            pageMutex.withLock {
                if (workspaceEpoch.get() != epoch) return@withLock
                val currentId = mutableCurrentPage.value?.id
                if (currentId != null) {
                    notebookRepo.savePage(currentId, mutableInkWorkspace.value)
                }
                val newMeta = notebookRepo.createPage(title)
                val allPages = notebookRepo.listPages()

                historyManager.clear()
                updateCanUndoRedo()
                val prevIds = mutableInkWorkspace.value.blocks.map { it.id }
                prevIds.forEach {
                    coordinator.forget(it)
                    graph.remove(it)
                }
                mutableInkWorkspace.value = InkWorkspaceState()
                mutablePages.value = allPages
                mutableCurrentPage.value = newMeta
                mutableRecognitionMessages.value = emptyMap()
                mutableInputError.value = null
            }
        }
    }

    fun switchPage(id: UUID) {
        val epoch = workspaceEpoch.incrementAndGet()
        cancelAutoSave()
        cancelSliderJobs()
        viewModelScope.launch(Dispatchers.IO) {
            pageMutex.withLock {
                if (workspaceEpoch.get() != epoch) return@withLock
                val currentId = mutableCurrentPage.value?.id
                if (currentId != null) {
                    notebookRepo.savePage(currentId, mutableInkWorkspace.value)
                }
                notebookRepo.setActivePageId(id)
                val allPages = notebookRepo.listPages()
                val targetMeta = allPages.firstOrNull { it.id == id } ?: return@withLock

                historyManager.clear()
                updateCanUndoRedo()
                val prevIds = mutableInkWorkspace.value.blocks.map { it.id }
                prevIds.forEach {
                    coordinator.forget(it)
                    graph.remove(it)
                }

                val loaded = notebookRepo.loadPage(id, parser, graph) ?: InkWorkspaceState()
                loaded.blocks.forEach { coordinator.registerTicket(it.ticket) }
                mutableInkWorkspace.value = loaded
                mutablePages.value = allPages
                mutableCurrentPage.value = targetMeta
                mutableRecognitionMessages.value = emptyMap()
                mutableInputError.value = null
            }
        }
    }

    fun renameCurrentPage(newTitle: String) {
        viewModelScope.launch(Dispatchers.IO) {
            pageMutex.withLock {
                val currentId = mutableCurrentPage.value?.id ?: return@withLock
                notebookRepo.renamePage(currentId, newTitle)
                val allPages = notebookRepo.listPages()
                mutablePages.value = allPages
                if (mutableCurrentPage.value?.id == currentId) {
                    mutableCurrentPage.value = allPages.firstOrNull { it.id == currentId }
                }
            }
        }
    }

    fun deleteCurrentPage() {
        val epoch = workspaceEpoch.incrementAndGet()
        cancelAutoSave()
        cancelSliderJobs()
        viewModelScope.launch(Dispatchers.IO) {
            pageMutex.withLock {
                if (workspaceEpoch.get() != epoch) return@withLock
                val currentId = mutableCurrentPage.value?.id ?: return@withLock
                val success = notebookRepo.deletePage(currentId)
                if (!success) return@withLock
                val allPages = notebookRepo.listPages()
                val newActiveId = notebookRepo.getActivePageId()
                val targetMeta = allPages.firstOrNull { it.id == newActiveId }
                historyManager.clear()
                updateCanUndoRedo()
                val prevIds = mutableInkWorkspace.value.blocks.map { it.id }
                prevIds.forEach {
                    coordinator.forget(it)
                    graph.remove(it)
                }
                val loaded = notebookRepo.loadPage(newActiveId, parser, graph) ?: InkWorkspaceState()
                loaded.blocks.forEach { coordinator.registerTicket(it.ticket) }
                mutableInkWorkspace.value = loaded
                mutablePages.value = allPages
                mutableCurrentPage.value = targetMeta
                mutableRecognitionMessages.value = emptyMap()
                mutableInputError.value = null
            }
        }
    }

    fun exportMarkdown(): String {
        val title = mutableCurrentPage.value?.title ?: "Main Notebook"
        return MarkdownExporter.export(title, mutableInkWorkspace.value, graph.state.value)
    }

    fun exportPdf(outputStream: OutputStream, theme: PdfTheme = PdfTheme.DARK_ENGINEERING) {
        val title = mutableCurrentPage.value?.title ?: "Main Notebook"
        PdfExporter.export(title, mutableInkWorkspace.value, graph.state.value, outputStream, theme)
    }

    fun toggleCasMode() {
        val next = if (mutableCasMode.value == CasMode.SYMBOLIC) CasMode.NUMERIC else CasMode.SYMBOLIC
        setMode(next)
    }

    fun setMode(mode: CasMode) {
        mutableCasMode.value = mode
        viewModelScope.launch { graph.setMode(mode) }
    }

    fun isCustomModelActive(): Boolean = hmerEngine.isCustomModelActive()

    fun getCustomPrototypes(): List<com.axioloom.app.ml.hmer.SymbolPrototype> =
        prototypeClassifier.getPrototypes().filter { it.isCustom }

    fun removeCustomPrototype(proto: com.axioloom.app.ml.hmer.SymbolPrototype) {
        viewModelScope.launch(Dispatchers.IO) {
            prototypeClassifier.removeCustomPrototype(proto)
            mutableCustomPrototypes.value = prototypeClassifier.getPrototypes().filter { it.isCustom }
        }
    }

    fun synthesizeMatrixFromWorkspace() {
        viewModelScope.launch {
            val state = mutableInkWorkspace.value
            val cellClusters = state.blocks.filter { it.recognizedLatex?.isNotBlank() == true }.map {
                com.axioloom.app.domain.clustering.CellCluster(it.bounds, it.recognizedLatex.orEmpty(), it.strokeIds)
            }
            val synth = spatialSynthesizer.synthesizeMatrix(state.strokes, cellClusters) ?: return@launch
            insertEquationTemplate(synth.latex, synth.bounds.topLeft)
        }
    }

    override fun onCleared() {
        val pendingSave = synchronized(autoSaveLock) {
            val wasPending = autoSaveJob?.isActive == true
            autoSaveJob?.cancel()
            autoSaveJob = null
            wasPending
        }
        val currentId = mutableCurrentPage.value?.id
        val snapshot = mutableInkWorkspace.value
        if (pendingSave && currentId != null) {
            val flushExecutor = java.util.concurrent.Executors.newSingleThreadExecutor()
            try {
                flushExecutor.submit { runCatching { notebookRepo.savePage(currentId, snapshot) } }.get(1500, java.util.concurrent.TimeUnit.MILLISECONDS)
            } catch (_: Exception) {
            } finally {
                flushExecutor.shutdownNow()
            }
        }
        super.onCleared()
        coordinator.close()
        Thread {
            runCatching { hmerEngine.close() }
            runCatching { cas.close() }
        }.start()
    }
}
