package com.axioloom.app.domain

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.axioloom.app.domain.cas.OfflineCasEngine
import com.axioloom.app.domain.model.InkPoint
import com.axioloom.app.domain.model.MathExpr
import com.axioloom.app.domain.model.MathIntent
import com.axioloom.app.domain.model.StrokeGeometry
import com.axioloom.app.domain.model.TimedStroke
import com.axioloom.app.domain.parser.LatexToSymjaTranspiler
import com.axioloom.app.ml.hmer.SymbolPrototypeClassifier
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

/**
 * End-to-end verification of the core AxioLoom math pipeline:
 * Arithmetic (including synthetic handwritten 1 + 1) -> Algebra -> Calculus -> ODEs -> Laplace transforms.
 */
class CoreMathPipelineTest {

    private val parser = LatexToSymjaTranspiler()

    @Test
    fun handwrittenOnePlusOneEvaluatesToTwo() = runBlocking {
        // Construct synthetic strokes for "1 + 1"
        val s1 = makeStroke(listOf(Offset(50f, 50f), Offset(50f, 120f)), 0L)
        val sPlusV = makeStroke(listOf(Offset(130f, 65f), Offset(130f, 105f)), 200L)
        val sPlusH = makeStroke(listOf(Offset(110f, 85f), Offset(150f, 85f)), 400L)
        val s2 = makeStroke(listOf(Offset(210f, 50f), Offset(210f, 120f)), 600L)

        val classifier = SymbolPrototypeClassifier()
        val recognition = classifier.recognizeExpression(listOf(s1, sPlusV, sPlusH, s2))
        assertNotNull("Expected recognition result for handwritten 1 + 1", recognition)
        assertEquals("1 + 1", recognition!!.latex)

        val cas = OfflineCasEngine()
        try {
            cas.warmUp()
            val transpiled = parser.transpile(recognition.latex)
            val result = cas.evaluate(transpiled.intent)
            assertEquals("2", result.expression)
        } finally {
            cas.close()
        }
    }

    @Test
    fun arithmeticAlgebraAndCalculusEvaluateCorrectly() = runBlocking {
        val cas = OfflineCasEngine()
        try {
            cas.warmUp()

            assertEquals("2", cas.evaluate(parser.transpile("1 + 1").intent).expression)
            assertEquals("10", cas.evaluate(parser.transpile("2 * 3 + 4").intent).expression)
            assertEquals("3", cas.evaluate(parser.transpile("\\frac{6}{2}").intent).expression)

            // Derivative
            val deriv = cas.evaluate(parser.transpile("\\frac{d}{dx} x^3").intent)
            assertTrue("Expected 3*x^2, got ${deriv.expression}", deriv.expression.contains("3") && deriv.expression.contains("x^2"))

            // Definite integral
            val integ = cas.evaluate(parser.transpile("\\int_{0}^{2} 3 x^2 d x").intent)
            assertEquals("8", integ.expression)
        } finally {
            cas.close()
        }
    }

    @Test
    fun differentialEquationsParseAndSolve() = runBlocking {
        val cas = OfflineCasEngine()
        try {
            cas.warmUp()

            val ode1 = parser.transpile("y' = y")
            assertTrue("Expected OdeSolve for y' = y", ode1.intent is MathIntent.OdeSolve)
            val res1 = cas.evaluate(ode1.intent)
            assertTrue("Expected exponential solution for y' = y, got ${res1.expression}", res1.expression.contains("E^") || res1.expression.contains("Exp"))

            val ode2 = parser.transpile("\\frac{dy}{dx} = 2 x")
            assertTrue("Expected OdeSolve for dy/dx = 2x", ode2.intent is MathIntent.OdeSolve)
            val res2 = cas.evaluate(ode2.intent)
            assertTrue("Expected x^2 term in ODE solution, got ${res2.expression}", res2.expression.contains("x^2"))

            val ode3 = parser.transpile("y'' + y = 0")
            assertTrue("Expected OdeSolve for y'' + y = 0", ode3.intent is MathIntent.OdeSolve)
            val res3 = cas.evaluate(ode3.intent)
            assertTrue(
                "Expected trig solution for y'' + y = 0, got ${res3.expression}",
                res3.expression.contains("Sin") || res3.expression.contains("Cos") || res3.expression.contains("E^")
            )
        } finally {
            cas.close()
        }
    }

    @Test
    fun laplaceAndInverseLaplaceParseAndEvaluate() = runBlocking {
        val cas = OfflineCasEngine()
        try {
            cas.warmUp()

            val lap1 = parser.transpile("\\mathcal{L}{t}")
            assertTrue(
                "Expected LaplaceTransform AST node",
                (lap1.intent as MathIntent.EvaluationQuery).expression is MathExpr.LaplaceTransform
            )
            val res1 = cas.evaluate(lap1.intent)
            assertTrue("Expected 1/s^2 for L{t}, got ${res1.expression}", res1.expression.contains("s") && res1.expression.contains("2"))

            val lap2 = parser.transpile("\\mathcal{L}{e^{-2 t}}")
            val res2 = cas.evaluate(lap2.intent)
            assertTrue("Expected 1/(2+s) for L{e^(-2t)}, got ${res2.expression}", res2.expression.contains("2") && res2.expression.contains("s"))

            val ilap1 = parser.transpile("\\mathcal{L}^{-1}{\\frac{1}{s + 1}}")
            assertTrue(
                "Expected InverseLaplaceTransform AST node",
                (ilap1.intent as MathIntent.EvaluationQuery).expression is MathExpr.InverseLaplaceTransform
            )
            val res3 = cas.evaluate(ilap1.intent)
            assertTrue("Expected exponential for L^-1{1/(s+1)}, got ${res3.expression}", res3.expression.contains("E^") || res3.expression.contains("Exp"))
        } finally {
            cas.close()
        }
    }

    private fun makeStroke(offsets: List<Offset>, startTimeMs: Long): TimedStroke {
        val id = UUID.randomUUID()
        val points = offsets.mapIndexed { idx, p -> InkPoint(p.x, p.y, startTimeMs + idx * 10L) }
        val minX = offsets.minOf { it.x }
        val maxX = offsets.maxOf { it.x }
        val minY = offsets.minOf { it.y }
        val maxY = offsets.maxOf { it.y }
        val bounds = Rect(minX, minY, maxX, maxY)
        val geom = StrokeGeometry(id, points, bounds)
        return TimedStroke.forTesting(geom, finishedAtMillis = startTimeMs + points.size * 10L)
    }
}
