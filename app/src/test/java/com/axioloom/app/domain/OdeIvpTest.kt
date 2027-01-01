package com.axioloom.app.domain

import com.axioloom.app.domain.cas.OfflineCasEngine
import com.axioloom.app.domain.cas.StepDerivationEngine
import com.axioloom.app.domain.model.BindingSnapshot
import com.axioloom.app.domain.model.BlockStatus
import com.axioloom.app.domain.model.EquationBlock
import com.axioloom.app.domain.model.MathIntent
import com.axioloom.app.domain.parser.LatexToSymjaTranspiler
import com.axioloom.app.domain.sim.OdeNumericalSimulator
import androidx.compose.ui.geometry.Rect
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID
import kotlin.math.abs

class OdeIvpTest {
    private val parser = LatexToSymjaTranspiler()

    @Test
    fun parsesAndSolvesFirstOrderIvp() = runBlocking {
        val transpiled = parser.transpile("y' + y = 0, y(0) = 2")
        val ode = transpiled.intent as MathIntent.OdeSolve
        assertEquals(1, ode.initialConditions.size)
        assertEquals(0, ode.initialConditions[0].order)

        val cas = OfflineCasEngine()
        try {
            cas.warmUp()
            val result = cas.evaluate(ode)
            val norm = result.expression.replace(" ", "")
            assertTrue("Expected particular solution for y'+y=0, y(0)=2, got $norm", norm.contains("2") && !norm.contains("C(1)"))
        } finally {
            cas.close()
        }
    }

    @Test
    fun parsesAndSolvesSecondOrderIvpAndSimulatesNumerically() = runBlocking {
        val transpiled = parser.transpile("y'' + y = 0, y(0) = 1, y'(0) = 0")
        val ode = transpiled.intent as MathIntent.OdeSolve
        assertEquals(2, ode.initialConditions.size)
        assertEquals(0, ode.initialConditions[0].order)
        assertEquals(1, ode.initialConditions[1].order)

        // Numeric RK45 matches cos(t)
        val traj = OdeNumericalSimulator.simulateLinearHomogeneousOde(ode, tSpan = Math.PI)
        assertNotNull("Expected custom RK45 trajectory for y'' + y = 0", traj)
        val ySeries = traj!!.getSeries(0)
        assertEquals(1.0, ySeries.first(), 1e-6)
        assertTrue("y(pi) should be near -1.0, got ${ySeries.last()}", abs(ySeries.last() - (-1.0)) < 0.05)

        val cas = OfflineCasEngine()
        try {
            cas.warmUp()
            val result = cas.evaluate(ode)
            assertTrue("Expected Cos solution without integration constants: ${result.expression}", result.expression.contains("Cos") && !result.expression.contains("C(1)"))

            val block = EquationBlock(
                id = UUID.randomUUID(),
                strokes = emptyList(),
                bounds = Rect(0f, 0f, 100f, 40f),
                recognizedLatex = null,
                intent = ode,
                status = BlockStatus.Ready
            )
            val steps = StepDerivationEngine.deriveSteps(block, BindingSnapshot(), cas)
            assertTrue("Initial problem step should include initial conditions", steps.first().latexExpression.contains("y(0) = 1"))
            assertTrue(
                "Expected Laplace Transform derivation step for 2nd-order IVP, got: ${steps.map { it.title }}",
                steps.any { it.title.contains("Laplace Transform of ODE") }
            )
        } finally {
            cas.close()
        }
    }

    @Test
    fun linearOdeParserAndStrokeEraseHelperWorkOnJvm() {
        val ode1 = parser.transpile("2y' + 6y = 0, y(0) = 4").intent as MathIntent.OdeSolve
        val parsed = com.axioloom.app.domain.model.LinearOdeParser.parse(ode1)
        assertNotNull(parsed)
        assertTrue(parsed!!.isFirstOrder)
        assertEquals(2.0, parsed.b, 1e-9)
        assertEquals(6.0, parsed.c, 1e-9)
        assertEquals(4.0, parsed.y0, 1e-9)
        assertTrue(parsed.hasIc0)

        val stroke = com.axioloom.app.domain.model.TimedStroke.fromPoints(
            listOf(
                com.axioloom.app.domain.model.InkPoint(0f, 0f, 0L),
                com.axioloom.app.domain.model.InkPoint(100f, 0f, 100L)
            )
        )
        val hit = com.axioloom.app.domain.clustering.StrokeEraseHelper.findStrokeIdsAt(
            listOf(stroke),
            androidx.compose.ui.geometry.Offset(50f, 10f),
            radiusPx = 15f
        )
        assertEquals(setOf(stroke.id), hit)
        val miss = com.axioloom.app.domain.clustering.StrokeEraseHelper.findStrokeIdsAt(
            listOf(stroke),
            androidx.compose.ui.geometry.Offset(50f, 30f),
            radiusPx = 15f
        )
        assertTrue(miss.isEmpty())
    }
}
