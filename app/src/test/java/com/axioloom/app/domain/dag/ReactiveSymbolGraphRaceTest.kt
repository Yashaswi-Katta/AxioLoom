package com.axioloom.app.domain.dag

import com.axioloom.app.domain.cas.OfflineCasEngine
import com.axioloom.app.domain.model.BlockStatus
import com.axioloom.app.domain.model.CasMode
import com.axioloom.app.domain.model.MathExpr
import com.axioloom.app.domain.model.MathIntent
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class ReactiveSymbolGraphRaceTest {

    @Test
    fun duplicateSymbolOwnershipExcludedFromBindingSnapshot() = runBlocking {
        val cas = OfflineCasEngine()
        try {
            cas.warmUp()
            val graph = ReactiveSymbolGraph(cas)
            val idA = UUID.randomUUID()
            val idB = UUID.randomUUID()
            val idC = UUID.randomUUID()

            graph.upsert(idA, MathIntent.Assignment("k", MathExpr.Number("2")))
            graph.upsert(idB, MathIntent.Assignment("k", MathExpr.Number("5")))
            graph.upsert(idC, MathIntent.Assignment("m", MathExpr.Number("7")))

            val snap = graph.state.value.toBindingSnapshot()
            assertFalse("Ambiguous duplicate symbol k must be excluded from snapshot", "k" in snap.values)
            assertTrue("Unique symbol m must stay in snapshot", "m" in snap.values)
            assertTrue(graph.state.value.blocks[idA]?.status is BlockStatus.Error)
            assertTrue(graph.state.value.blocks[idB]?.status is BlockStatus.Error)

            graph.remove(idB)
            val afterRemove = graph.state.value.toBindingSnapshot()
            assertTrue("Once duplicate is removed, k becomes unambiguous", "k" in afterRemove.values)
            assertTrue(graph.state.value.blocks[idA]?.status is BlockStatus.Ready)
        } finally {
            cas.close()
        }
    }

    @Test
    fun concurrentUpsertsAndModeSwitchStayConsistent() = runBlocking {
        val cas = OfflineCasEngine()
        try {
            cas.warmUp()
            val graph = ReactiveSymbolGraph(cas)
            val ids = List(8) { UUID.randomUUID() }

            val jobs = ids.mapIndexed { idx, id ->
                async {
                    graph.upsert(id, MathIntent.Assignment("v$idx", MathExpr.Number("${idx + 1}")))
                }
            }
            jobs.awaitAll()

            graph.setMode(CasMode.NUMERIC)
            val state = graph.state.value
            assertEquals(8, state.blocks.size)
            assertEquals(CasMode.NUMERIC, state.mode)
            assertTrue(state.blocks.values.all { it.status is BlockStatus.Ready })
        } finally {
            cas.close()
        }
    }
}
