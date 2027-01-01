package com.axioloom.app.domain.dag

import com.axioloom.app.domain.cas.OfflineCasEngine
import com.axioloom.app.domain.model.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.PriorityQueue
import java.util.UUID

data class ReactiveBlockState(
    val id: UUID,
    val intent: MathIntent,
    val status: BlockStatus = BlockStatus.Dirty,
    val result: CasResult? = null,
    val transform: SymbolicTransform = SymbolicTransform.AUTO
)

data class ReactiveGraphSnapshot(
    val generation: Long = 0,
    val mode: CasMode = CasMode.SYMBOLIC,
    val blocks: Map<UUID, ReactiveBlockState> = emptyMap(),
    val symbolOwners: Map<SymbolKey, List<UUID>> = emptyMap(),
    /** For each block, the unique definition blocks whose symbols it references. */
    val dependencies: Map<UUID, Set<UUID>> = emptyMap(),
    val cyclicBlocks: Set<UUID> = emptySet(),
    val globalConstants: Map<String, MathExpr> = emptyMap()
) {
    fun toBindingSnapshot(): BindingSnapshot {
        val values = linkedMapOf<String, MathExpr>()
        values.putAll(globalConstants)
        val funcs = linkedMapOf<String, MathIntent.FunctionDef>()
        symbolOwners.forEach { (key, ids) ->
            if (ids.size != 1) return@forEach
            val b = blocks[ids.single()] ?: return@forEach
            if (b.status is BlockStatus.Error) return@forEach
            when (val intent = b.intent) {
                is MathIntent.Assignment -> values[intent.variableName] = intent.rhs
                is MathIntent.FunctionDef -> funcs[intent.funcName] = intent
                else -> Unit
            }
        }
        return BindingSnapshot(values, funcs)
    }
}

/** Serialized transactional graph updates; HMER is never rerun by this class. */
class ReactiveSymbolGraph(
    private val cas: OfflineCasEngine,
    initialMode: CasMode = CasMode.SYMBOLIC
) {
    private val mutex = Mutex()
    private var intents = linkedMapOf<UUID, MathIntent>()
    private var transforms = linkedMapOf<UUID, SymbolicTransform>()
    private var owners: Map<SymbolKey, List<UUID>> = emptyMap()
    private var dependencies: Map<UUID, Set<UUID>> = emptyMap()
    private var globalConstants: Map<String, MathExpr> = emptyMap()
    private var mode = initialMode
    private val mutableSnapshot = MutableStateFlow(ReactiveGraphSnapshot(mode = initialMode))
    val state: StateFlow<ReactiveGraphSnapshot> = mutableSnapshot.asStateFlow()

    suspend fun upsert(
        blockId: UUID,
        intent: MathIntent,
        transform: SymbolicTransform? = null
    ): ReactiveGraphSnapshot = mutex.withLock {
        val snapIntents = LinkedHashMap(intents)
        val snapTransforms = LinkedHashMap(transforms)
        val snapOwners = owners
        val snapDeps = dependencies
        try {
            transforms[blockId] = transform ?: transforms[blockId] ?: SymbolicTransform.AUTO
            val oldIntents = intents.toMap()
            val oldOwners = owners
            val oldDependencies = dependencies
            val changedKeys = setOfNotNull(oldIntents[blockId]?.definedSymbol, intent.definedSymbol)
            intents[blockId] = intent
            rebuildGraph()
            val seeds = changedRoots(oldIntents, oldOwners, changedKeys, setOf(blockId))
            recompute(oldIntents, oldDependencies, seeds)
        } catch (t: Throwable) {
            intents = snapIntents; transforms = snapTransforms; owners = snapOwners; dependencies = snapDeps
            throw t
        }
    }

    suspend fun setTransform(blockId: UUID, transform: SymbolicTransform): ReactiveGraphSnapshot = mutex.withLock {
        if (blockId !in intents || transforms[blockId] == transform) return@withLock mutableSnapshot.value
        val snapTransforms = LinkedHashMap(transforms)
        try {
            transforms[blockId] = transform
            val oldIntents = intents.toMap()
            val oldDependencies = dependencies
            recompute(oldIntents, oldDependencies, setOf(blockId))
        } catch (t: Throwable) {
            transforms = snapTransforms
            throw t
        }
    }

    suspend fun upsert(intent: MathIntent): UUID {
        val id = UUID.randomUUID()
        upsert(id, intent)
        return id
    }

    suspend fun remove(blockId: UUID): ReactiveGraphSnapshot = mutex.withLock {
        if (blockId !in intents) return@withLock mutableSnapshot.value
        val snapIntents = LinkedHashMap(intents)
        val snapTransforms = LinkedHashMap(transforms)
        val snapOwners = owners
        val snapDeps = dependencies
        try {
            transforms.remove(blockId)
            val oldIntents = intents.toMap()
            val oldOwners = owners
            val oldDependencies = dependencies
            val changedKeys = setOfNotNull(oldIntents[blockId]?.definedSymbol)
            intents.remove(blockId)
            rebuildGraph()
            val seeds = changedRoots(oldIntents, oldOwners, changedKeys, setOf(blockId))
            recompute(oldIntents, oldDependencies, seeds)
        } catch (t: Throwable) {
            intents = snapIntents; transforms = snapTransforms; owners = snapOwners; dependencies = snapDeps
            throw t
        }
    }

    suspend fun setMode(newMode: CasMode): ReactiveGraphSnapshot = mutex.withLock {
        if (mode == newMode) return@withLock mutableSnapshot.value
        val snapMode = mode
        val snapOwners = owners
        val snapDeps = dependencies
        try {
            mode = newMode
            val oldIntents = intents.toMap()
            val oldDependencies = dependencies
            rebuildGraph()
            recompute(oldIntents, oldDependencies, intents.keys.toSet())
        } catch (t: Throwable) {
            mode = snapMode; owners = snapOwners; dependencies = snapDeps
            throw t
        }
    }

    suspend fun setGlobalConstants(constants: Map<String, MathExpr>): ReactiveGraphSnapshot = mutex.withLock {
        val snapConstants = globalConstants
        try {
            globalConstants = constants.toMap()
            val oldIntents = intents.toMap()
            val oldDependencies = dependencies
            recompute(oldIntents, oldDependencies, intents.keys.toSet())
        } catch (t: Throwable) {
            globalConstants = snapConstants
            throw t
        }
    }

    fun getBindingsForBlock(blockId: UUID): BindingSnapshot {
        val snap = mutableSnapshot.value
        val values = linkedMapOf<String, MathExpr>()
        values.putAll(snap.globalConstants)
        val functions = linkedMapOf<String, MathIntent.FunctionDef>()
        snap.symbolOwners.forEach { (key, ids) ->
            if (ids.size != 1) return@forEach
            val ownerId = ids.single()
            val ownerState = snap.blocks[ownerId] ?: return@forEach
            if (ownerId == blockId || ownerState.status is BlockStatus.Error) return@forEach
            when (val definition = ownerState.intent) {
                is MathIntent.Assignment -> values[key.name] = definition.rhs
                is MathIntent.FunctionDef -> functions[key.name] = definition
                else -> Unit
            }
        }
        return BindingSnapshot(values, functions)
    }

    private fun changedRoots(
        oldIntents: Map<UUID, MathIntent>,
        oldOwners: Map<SymbolKey, List<UUID>>,
        changedKeys: Set<SymbolKey>,
        direct: Set<UUID>
    ): Set<UUID> {
        if (changedKeys.isEmpty()) return direct
        val affectedRefs = (oldIntents + intents).filterValues { intent -> intent.referencedSymbols.any(changedKeys::contains) }.keys
        // Owner ids are seeds too, including duplicate owners whose edges are intentionally absent.
        return direct + affectedRefs + changedKeys.flatMap { key -> oldOwners[key].orEmpty() + owners[key].orEmpty() }
    }

    private fun rebuildGraph() {
        owners = intents.entries.mapNotNull { (id, intent) -> intent.definedSymbol?.let { it to id } }
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, ids) -> ids.sortedBy(UUID::toString) }
        dependencies = intents.mapValues { (_, intent) ->
            intent.referencedSymbols.flatMap { key ->
                val definitions = owners[key].orEmpty()
                if (definitions.size == 1) definitions else emptyList()
            }.toSet()
        }
    }

    private suspend fun recompute(
        oldIntents: Map<UUID, MathIntent>,
        oldDependencies: Map<UUID, Set<UUID>>,
        seeds: Set<UUID>
    ): ReactiveGraphSnapshot {
        val oldDependents = reverse(oldDependencies)
        val newDependents = reverse(dependencies)
        val affected = downstream(oldDependents, seeds) + downstream(newDependents, seeds)
        val activeIds = affected.intersect(intents.keys)
        val oldState = mutableSnapshot.value
        val blocks = oldState.blocks.filterKeys { it in intents }.toMutableMap()
        intents.forEach { (id, intent) ->
            if (id !in blocks) blocks[id] = ReactiveBlockState(id, intent)
            else if (blocks.getValue(id).intent != intent) blocks[id] = blocks.getValue(id).copy(intent = intent)
        }
        activeIds.forEach { id -> blocks[id] = blocks.getValue(id).copy(status = BlockStatus.Dirty, result = null) }

        val cycleNodes = findCycleMembers(newDependents, intents.keys)
        val directErrors = linkedMapOf<UUID, String>()
        owners.filterValues { it.size > 1 }.forEach { (key, ids) ->
            ids.forEach { directErrors[it] = "Duplicate definition of '${key.displayName}'" }
        }
        intents.forEach { (id, intent) ->
            val ambiguous = intent.referencedSymbols.firstOrNull { owners[it].orEmpty().size > 1 }
            if (ambiguous != null) directErrors[id] = "Ambiguous definition of '${ambiguous.displayName}'"
        }
        cycleNodes.forEach { directErrors[it] = "Circular variable dependency" }
        directErrors.forEach { (id, message) ->
            if (id in activeIds) blocks[id] = blocks.getValue(id).copy(
                status = BlockStatus.Error(message), result = null, transform = transforms[id] ?: SymbolicTransform.AUTO
            )
        }

        val evaluable = intents.keys - directErrors.keys
        val order = topologicalOrder(evaluable, dependencies)
        for (id in order) {
            if (id !in activeIds) continue
            val failedDependency = dependencies[id].orEmpty().firstOrNull { blocks[it]?.status is BlockStatus.Error }
            if (failedDependency != null) {
                val depSymbol = intents[failedDependency]?.definedSymbol?.displayName ?: "upstream block"
                blocks[id] = blocks.getValue(id).copy(
                    status = BlockStatus.Error("Dependency '$depSymbol' is invalid"), result = null, transform = transforms[id] ?: SymbolicTransform.AUTO
                )
                continue
            }
            val bindings = makeBindings(id, blocks)
            val transform = transforms[id] ?: SymbolicTransform.AUTO
            try {
                val result = cas.evaluate(intents.getValue(id), bindings, mode, transform)
                blocks[id] = blocks.getValue(id).copy(status = BlockStatus.Ready, result = result, transform = transform)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                blocks[id] = blocks.getValue(id).copy(
                    status = BlockStatus.Error(failure.message ?: "Offline evaluation failed"), result = null, transform = transform
                )
            }
        }
        mutableSnapshot.value = ReactiveGraphSnapshot(
            generation = oldState.generation + 1,
            mode = mode,
            blocks = blocks.toMap(),
            symbolOwners = owners,
            dependencies = dependencies,
            cyclicBlocks = cycleNodes,
            globalConstants = globalConstants
        )
        return mutableSnapshot.value
    }

    private fun makeBindings(forBlock: UUID, blocks: Map<UUID, ReactiveBlockState>): BindingSnapshot {
        val values = linkedMapOf<String, MathExpr>()
        values.putAll(globalConstants)
        val functions = linkedMapOf<String, MathIntent.FunctionDef>()
        owners.forEach { (key, ids) ->
            if (ids.size != 1) return@forEach
            val ownerId = ids.single()
            if (ownerId == forBlock || blocks[ownerId]?.status is BlockStatus.Error) return@forEach
            when (val definition = intents[ownerId]) {
                is MathIntent.Assignment -> values[key.name] = definition.rhs
                is MathIntent.FunctionDef -> functions[key.name] = definition
                else -> Unit
            }
        }
        return BindingSnapshot(values, functions)
    }

    private fun findCycleMembers(outgoing: Map<UUID, Set<UUID>>, ids: Set<UUID>): Set<UUID> {
        var index = 0
        val indices = mutableMapOf<UUID, Int>()
        val lowlink = mutableMapOf<UUID, Int>()
        val onStack = mutableSetOf<UUID>()
        val stack = ArrayDeque<UUID>()
        val cycles = linkedSetOf<UUID>()

        fun strongConnect(v: UUID) {
            indices[v] = index
            lowlink[v] = index
            index++
            stack.addLast(v)
            onStack.add(v)

            outgoing[v].orEmpty().sortedBy(UUID::toString).forEach { w ->
                if (w !in ids) return@forEach
                if (w !in indices) {
                    strongConnect(w)
                    lowlink[v] = minOf(lowlink.getValue(v), lowlink.getValue(w))
                } else if (w in onStack) {
                    lowlink[v] = minOf(lowlink.getValue(v), indices.getValue(w))
                }
            }

            if (lowlink.getValue(v) == indices.getValue(v)) {
                val scc = mutableListOf<UUID>()
                while (true) {
                    val w = stack.removeLast()
                    onStack.remove(w)
                    scc += w
                    if (w == v) break
                }
                if (scc.size > 1 || (scc.size == 1 && v in outgoing[v].orEmpty())) {
                    cycles += scc
                }
            }
        }

        ids.sortedBy(UUID::toString).forEach { if (it !in indices) strongConnect(it) }
        return cycles
    }

    private fun topologicalOrder(ids: Set<UUID>, incoming: Map<UUID, Set<UUID>>): List<UUID> {
        val indegree = ids.associateWith { id -> incoming[id].orEmpty().count { it in ids } }.toMutableMap()
        val ready = PriorityQueue<UUID>(compareBy(UUID::toString))
        indegree.filterValues { it == 0 }.keys.forEach(ready::add)
        val order = mutableListOf<UUID>()
        val outgoing = reverse(incoming)
        while (ready.isNotEmpty()) {
            val id = ready.remove()
            order += id
            outgoing[id].orEmpty().filter { it in ids }.sortedBy(UUID::toString).forEach { dependent ->
                indegree[dependent] = indegree.getValue(dependent) - 1
                if (indegree.getValue(dependent) == 0) ready.add(dependent)
            }
        }
        return order
    }

    private fun reverse(incoming: Map<UUID, Set<UUID>>): Map<UUID, Set<UUID>> {
        val outgoing = linkedMapOf<UUID, MutableSet<UUID>>()
        incoming.forEach { (dependent, prerequisites) ->
            prerequisites.forEach { prerequisite -> outgoing.getOrPut(prerequisite) { linkedSetOf() }.add(dependent) }
        }
        return outgoing.mapValues { it.value.toSet() }
    }

    private fun downstream(outgoing: Map<UUID, Set<UUID>>, roots: Set<UUID>): Set<UUID> {
        val seen = linkedSetOf<UUID>()
        val queue = ArrayDeque<UUID>()
        roots.forEach { if (seen.add(it)) queue.addLast(it) }
        while (queue.isNotEmpty()) {
            outgoing[queue.removeFirst()].orEmpty().forEach { if (seen.add(it)) queue.addLast(it) }
        }
        return seen
    }
}
