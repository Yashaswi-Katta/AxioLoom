package com.axioloom.app.ml.hmer

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.axioloom.app.domain.model.InkPoint
import com.axioloom.app.domain.model.StrokeGeometry
import com.axioloom.app.domain.model.TimedStroke
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.UUID

class HmerRecognitionBenchmarkTest {

    private fun makeStroke(points: List<Offset>, t0: Long = 0L): TimedStroke {
        val inkPoints = points.mapIndexed { idx, p -> InkPoint(p.x, p.y, t0 + idx * 10L) }
        val minX = points.minOf { it.x } - 2f
        val maxX = points.maxOf { it.x } + 2f
        val minY = points.minOf { it.y } - 2f
        val maxY = points.maxOf { it.y } + 2f
        return TimedStroke.fromPoints(inkPoints, finishedAtMillis = t0 + points.size * 10L)
    }

    @Test
    fun processStrokesHandlesHighStrokeCountsWithoutCrashing() {
        val counts = listOf(16, 17, 18, 25, 40)
        for (count in counts) {
            val polylines = (0 until count).map { i ->
                val x = i * 20f
                listOf(Offset(x, 0f), Offset(x + 10f, 30f))
            }
            val normalized = SymbolPrototypeClassifier.processStrokes(polylines)
            assertTrue("Expected non-empty normalized points for $count strokes", normalized.isNotEmpty())
            assertTrue(
                "All normalized points must be finite for $count strokes",
                normalized.all { it.x.isFinite() && it.y.isFinite() }
            )
        }
    }

    @Test
    fun coreArithmeticGeometryBenchmarkMaintainsExactRecognition() {
        val classifier = SymbolPrototypeClassifier(context = null)

        // 1 + 1
        val onePlusOne = listOf(
            makeStroke(listOf(Offset(10f, 10f), Offset(10f, 70f)), t0 = 0L),
            makeStroke(listOf(Offset(50f, 40f), Offset(90f, 40f)), t0 = 100L),
            makeStroke(listOf(Offset(70f, 20f), Offset(70f, 60f)), t0 = 200L),
            makeStroke(listOf(Offset(130f, 10f), Offset(130f, 70f)), t0 = 300L)
        )
        // 1 - 1
        val oneMinusOne = listOf(
            makeStroke(listOf(Offset(10f, 10f), Offset(10f, 70f)), t0 = 0L),
            makeStroke(listOf(Offset(50f, 40f), Offset(90f, 40f)), t0 = 100L),
            makeStroke(listOf(Offset(130f, 10f), Offset(130f, 70f)), t0 = 200L)
        )
        // 1 = 1
        val oneEqualsOne = listOf(
            makeStroke(listOf(Offset(10f, 10f), Offset(10f, 70f)), t0 = 0L),
            makeStroke(listOf(Offset(50f, 30f), Offset(90f, 30f)), t0 = 100L),
            makeStroke(listOf(Offset(50f, 50f), Offset(90f, 50f)), t0 = 200L),
            makeStroke(listOf(Offset(130f, 10f), Offset(130f, 70f)), t0 = 300L)
        )
        // \frac{1}{1}
        val fracOneOverOne = listOf(
            makeStroke(listOf(Offset(50f, 0f), Offset(50f, 40f)), t0 = 0L),
            makeStroke(listOf(Offset(20f, 60f), Offset(80f, 60f)), t0 = 100L),
            makeStroke(listOf(Offset(50f, 80f), Offset(50f, 120f)), t0 = 200L)
        )

        val cases = listOf(
            "1 + 1" to (onePlusOne to "1+1"),
            "1 - 1" to (oneMinusOne to "1-1"),
            "1 = 1" to (oneEqualsOne to "1=1"),
            "1/1 fraction" to (fracOneOverOne to "\\frac{1}{1}")
        )

        var passed = 0
        val failures = mutableListOf<String>()
        for ((name, pair) in cases) {
            val recognized = classifier.recognizeExpression(pair.first)?.latex?.replace(" ", "").orEmpty()
            val expected = pair.second
            if (recognized == expected) passed++ else failures += "$name: expected '$expected', got '$recognized'"
        }
        assertTrue(
            "Geometric HMER benchmark passed $passed/${cases.size}. Failures: ${failures.joinToString("; ")}",
            passed == cases.size
        )
    }

    @Test
    fun extendedTargetVocabularyIsValidForHmerDecoder() {
        val candidates = listOf(
            File("tools/hmer_export/hmer_vocab_extended.txt"),
            File("../tools/hmer_export/hmer_vocab_extended.txt")
        )
        val file = candidates.firstOrNull { it.exists() }
            ?: error("Could not locate tools/hmer_export/hmer_vocab_extended.txt from ${File(".").absolutePath}")
        val vocab = HmerVocabulary.fromLines(file.readLines())
        assertTrue("Extended vocab should exceed bundled 113 tokens", vocab.size > 113)
        for (required in listOf("\\partial", "\\mathcal", "\\begin", "\\end", "\\operatorname", "\\int", "\\frac", "\\sqrt", "\\lambda")) {
            assertEquals("Missing required token $required", required, vocab.tokenFor(vocab.exactIdFor(required)!!))
        }
    }
}
