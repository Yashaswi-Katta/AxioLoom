package com.axioloom.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.axioloom.app.domain.cas.OfflineCasEngine
import com.axioloom.app.domain.parser.LatexToSymjaTranspiler
import com.axioloom.app.ml.hmer.HmerAvailability
import com.axioloom.app.ml.hmer.HmerVocabulary
import com.axioloom.app.ml.hmer.OnnxHmerEngine
import com.axioloom.app.ml.hmer.SymbolPrototypeClassifier
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class AxioLoomInstrumentationTest {

    @Test
    fun useAppContextAndVerifyOfflinePrototypeStorage() {
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals("com.axioloom.app", appContext.packageName)

        val classifier = SymbolPrototypeClassifier(appContext)
        val dummyStrokes = listOf(
            listOf(
                androidx.compose.ui.geometry.Offset(10f, 10f),
                androidx.compose.ui.geometry.Offset(90f, 90f)
            )
        )
        classifier.addCustomPrototype("custom_slash", "/", dummyStrokes, saveToFile = true)

        val prototypesFile = File(appContext.filesDir, SymbolPrototypeClassifier.PROTOTYPES_FILE_NAME)
        assertTrue("User prototypes file should exist", prototypesFile.exists())
        assertTrue("Prototypes file should contain custom_slash", prototypesFile.readText().contains("custom_slash"))
    }

    @Test
    fun bundledOnnxHmerEngineInitializesOnArt() = runBlocking {
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        val vocab = HmerVocabulary.load(appContext)
        assertTrue("Bundled vocabulary should contain tokens", vocab.size > 0)

        val engine = OnnxHmerEngine(appContext)
        try {
            val availability = engine.open()
            assertTrue("Expected bundled ONNX HMER engine to be Ready, got $availability", availability is HmerAvailability.Ready)
        } finally {
            engine.close()
        }
    }

    @Test
    fun offlineCasEvaluatesArithmeticOnArt() = runBlocking {
        val parser = LatexToSymjaTranspiler()
        val cas = OfflineCasEngine()
        try {
            cas.warmUp()
            val transpiled = parser.transpile("1 + 1 =")
            val result = cas.evaluate(transpiled.intent)
            assertEquals("2", result.expression)
        } finally {
            cas.close()
        }
    }
}
