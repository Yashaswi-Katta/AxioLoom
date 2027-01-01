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
        } finally {
            cas.close()
        }
    }
}
