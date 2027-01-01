package com.axioloom.app.domain.cas

import com.axioloom.app.domain.model.BindingSnapshot
import com.axioloom.app.domain.model.CasMode
import com.axioloom.app.domain.model.CasResult
import com.axioloom.app.domain.model.MathExpr
import com.axioloom.app.domain.model.MathIntent
import com.axioloom.app.domain.model.SymbolKey
import com.axioloom.app.domain.model.SymbolicTransform
import com.axioloom.app.domain.model.SymjaCompiler
import com.axioloom.app.domain.model.referencedSymbols
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import org.matheclipse.core.basic.Config
import org.matheclipse.core.eval.EvalEngine
import org.matheclipse.core.eval.ExprEvaluator
import org.matheclipse.core.eval.TeXUtilities
import org.matheclipse.core.expression.F
import java.io.Closeable
import java.io.StringWriter
import java.util.concurrent.Executors

class CasEvaluationException(message: String, cause: Throwable? = null) : RuntimeException(message, cause)

/**
 * Keeps Symja and its EvalEngine confined to one worker thread. Only AST-compiled commands are
 * accepted; HMER text is never handed to Symja's parser directly.
 */
class OfflineCasEngine : Closeable {
    companion object {
        private var configured = false

        @Synchronized
        fun configureSymjaForAndroid() {
            if (configured) return
            Config.JAS_NO_THREADS = true
            Config.JAVA_AWT_DESKTOP_AVAILABLE = false
            Config.FILESYSTEM_ENABLED = false
            Config.SERVER_MODE = true
            Config.FUZZY_PARSER = false
            F.initSymbols()
            configured = true
        }
    }

    private val executor = Executors.newSingleThreadExecutor { task ->
        Thread(null, task, "AxioLoom-Symja", 8L * 1024L * 1024L).apply {
            isDaemon = true
        }
    }
    private val dispatcher: CoroutineDispatcher = executor.asCoroutineDispatcher()

    @Volatile
    private var evaluatorInstance: ExprEvaluator? = null

    private fun getEvaluator(): ExprEvaluator {
        evaluatorInstance?.let { return it }
        synchronized(this) {
            evaluatorInstance?.let { return it }
            configureSymjaForAndroid()
            return try {
                ExprEvaluator(false, 100.toShort()).also { evaluatorInstance = it }
            } catch (t: Throwable) {
                android.util.Log.e("OfflineCasEngine", "Failed to initialize ExprEvaluator", t)
                val detail = t.cause?.message ?: t.message ?: t.javaClass.simpleName
                throw CasEvaluationException("Failed to initialize offline CAS engine: $detail", t)
            }
        }
    }

    suspend fun warmUp(): Unit = withContext(dispatcher) {
        try {
            val active = getEvaluator()
            val engine = active.evalEngine
            EvalEngine.set(engine)
            val res = active.eval("1+1").toString()
            check(res == "2") { "Symja warm-up check expected '2', got '$res'" }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Throwable) {
            android.util.Log.e("OfflineCasEngine", "Offline CAS warmUp failed", failure)
            val detail = failure.cause?.message ?: failure.message ?: failure.javaClass.simpleName
            throw CasEvaluationException("Offline CAS initialization failed: $detail", failure)
        }
    }

    suspend fun evaluate(
        intent: MathIntent,
        bindings: BindingSnapshot = BindingSnapshot(),
        mode: CasMode = CasMode.SYMBOLIC,
        transform: SymbolicTransform = SymbolicTransform.AUTO
    ): CasResult = withContext(dispatcher) {
        try {
            val compiled = SymjaCompiler.compile(intent, bindings)
            val approximate = intent.isApproximate || mode == CasMode.NUMERIC
            val baseCommand = when (transform) {
                SymbolicTransform.AUTO -> compiled.command
                SymbolicTransform.SIMPLIFY -> "Simplify(${compiled.command})"
                SymbolicTransform.FACTOR -> "Factor(${compiled.command})"
                SymbolicTransform.EXPAND -> "Expand(${compiled.command})"
                SymbolicTransform.PARTIAL_FRACTIONS -> "Apart(${compiled.command})"
                SymbolicTransform.TOGETHER -> "Together(${compiled.command})"
                SymbolicTransform.TRIG_EXPAND -> "TrigExpand(${compiled.command})"
                SymbolicTransform.TRIG_REDUCE -> "TrigReduce(${compiled.command})"
                SymbolicTransform.TAYLOR_SERIES -> {
                    val primarySymbol = when (intent) {
                        is MathIntent.FunctionDef -> intent.params.firstOrNull()
                        is MathIntent.EquationSolve -> intent.targetVar
                        else -> intent.referencedSymbols.firstOrNull { it.kind == SymbolKey.Kind.VALUE }?.name
                    } ?: "x"
                    val seriesVar = SymjaCompiler.encode(primarySymbol)
                    "Normal(Series(${compiled.command},{$seriesVar,0,5}))"
                }
            }
            val command = if (approximate) "N($baseCommand,6)" else baseCommand
            val active = getEvaluator()
            EvalEngine.set(active.evalEngine)
            var result = active.eval(command)
            if (intent is MathIntent.OdeSolve && result.toString().contains("DSolve(")) {
                val fallbackExpr = trySolveSecondOrderHomogeneousOde(intent, active)
                if (fallbackExpr != null) {
                    result = active.eval(if (approximate) "N($fallbackExpr,6)" else fallbackExpr)
                }
            }
            val writer = StringWriter()
            EvalEngine.set(active.evalEngine)
            val converted = TeXUtilities(active.evalEngine, false).toTeX(result, writer)
            val latexOutput = writer.toString()
            val latex = if (converted && latexOutput.isNotEmpty()) applyLatexAliases(latexOutput, compiled.latexAliases) else SymjaCompiler.decode(result.toString())
            CasResult(SymjaCompiler.decode(result.toString()), latex, approximate)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Throwable) {
            if (failure is CasEvaluationException) throw failure
            throw CasEvaluationException(failure.message ?: "Symja could not evaluate this expression", failure)
        }
    }

    private fun trySolveSecondOrderHomogeneousOde(intent: MathIntent.OdeSolve, active: ExprEvaluator): String? {
        val dep = intent.dependentVar
        val indep = intent.independentVar
        val coeffs = doubleArrayOf(0.0, 0.0, 0.0) // [c (order 0), b (order 1), a (order 2)]
        fun collect(expr: MathExpr, sign: Double): Boolean = when (expr) {
            is MathExpr.Number -> expr.value.toDoubleOrNull()?.let { it == 0.0 } ?: false
            is MathExpr.Unary -> collect(expr.value, if (expr.negative) -sign else sign)
            is MathExpr.Binary -> when (expr.op) {
                MathExpr.Op.ADD -> collect(expr.left, sign) && collect(expr.right, sign)
                MathExpr.Op.SUBTRACT -> collect(expr.left, sign) && collect(expr.right, -sign)
                MathExpr.Op.MULTIPLY -> {
                    val leftNum = (expr.left as? MathExpr.Number)?.value?.toDoubleOrNull()
                        ?: (expr.left as? MathExpr.Unary)?.takeIf { it.negative }?.let { (it.value as? MathExpr.Number)?.value?.toDoubleOrNull()?.unaryMinus() }
                    val rightNum = (expr.right as? MathExpr.Number)?.value?.toDoubleOrNull()
                        ?: (expr.right as? MathExpr.Unary)?.takeIf { it.negative }?.let { (it.value as? MathExpr.Number)?.value?.toDoubleOrNull()?.unaryMinus() }
                    when {
                        leftNum != null -> collect(expr.right, sign * leftNum)
                        rightNum != null -> collect(expr.left, sign * rightNum)
                        else -> false
                    }
                }
                else -> false
            }
            is MathExpr.Symbol -> {
                if (expr.name == dep) { coeffs[0] += sign; true } else false
            }
            is MathExpr.Derivative -> {
                if (expr.variable == indep && expr.body is MathExpr.Symbol && (expr.body as MathExpr.Symbol).name == dep && expr.order in 1..2) {
                    coeffs[expr.order] += sign; true
                } else false
            }
            else -> false
        }
        if (!collect(intent.lhs, 1.0) || !collect(intent.rhs, -1.0)) return null
        val rawA = coeffs[2]
        if (kotlin.math.abs(rawA) < 1e-12) return null
        val bn = coeffs[1] / rawA
        val cn = coeffs[0] / rawA
        val disc = bn * bn - 4.0 * cn
        if (!bn.isFinite() || !cn.isFinite() || !disc.isFinite()) return null
        val x = SymjaCompiler.encode(indep)
        val y = SymjaCompiler.encode(dep)
        val discTol = 1e-9 * maxOf(1.0, bn * bn + 4.0 * kotlin.math.abs(cn))
        if (!discTol.isFinite()) return null
        fun fmt(v: Double): String {
            val rounded = kotlin.math.round(v)
            return if (kotlin.math.abs(v) < 1e15 && kotlin.math.abs(v - rounded) < 1e-9) {
                rounded.toLong().toString()
            } else {
                v.toString().replace(Regex("[eE]([+-]?[0-9]+)"), "*^$1")
            }
        }
        fun evalConst(expr: MathExpr): Double? = when (expr) {
            is MathExpr.Number -> expr.value.toDoubleOrNull()?.takeIf { it.isFinite() }
            is MathExpr.Unary -> evalConst(expr.value)?.let { if (expr.negative) -it else it }
            is MathExpr.Binary -> {
                val l = evalConst(expr.left)
                val r = evalConst(expr.right)
                if (l != null && r != null) when (expr.op) {
                    MathExpr.Op.ADD -> l + r
                    MathExpr.Op.SUBTRACT -> l - r
                    MathExpr.Op.MULTIPLY -> l * r
                    MathExpr.Op.DIVIDE -> if (r != 0.0) l / r else null
                    else -> null
                }?.takeIf { it.isFinite() } else null
            }
            else -> null
        }

        val ic0 = intent.initialConditions.firstOrNull { it.order == 0 }
        val ic1 = intent.initialConditions.firstOrNull { it.order == 1 }
        val t0 = ic0?.let { evalConst(it.at) }
        val y0 = ic0?.let { evalConst(it.value) }
        val t1 = ic1?.let { evalConst(it.at) }
        val v0 = ic1?.let { evalConst(it.value) }
        val applyIc = intent.initialConditions.size == 2 && t0 != null && y0 != null && t1 != null && v0 != null && kotlin.math.abs(t0 - t1) < 1e-12

        val rhs = when {
            disc > discTol -> {
                val r1 = (-bn + kotlin.math.sqrt(disc)) / 2.0
                val r2 = (-bn - kotlin.math.sqrt(disc)) / 2.0
                if (!r1.isFinite() || !r2.isFinite()) return null
                if (applyIc) {
                    val denom = r2 - r1
                    if (kotlin.math.abs(denom) < 1e-12) return null
                    val c2 = (v0!! - r1 * y0!!) / denom
                    val c1 = y0 - c2
                    val e1 = kotlin.math.exp(-r1 * t0!!)
                    val e2 = kotlin.math.exp(-r2 * t0)
                    val k1 = c1 * e1
                    val k2 = c2 * e2
                    if (!k1.isFinite() || !k2.isFinite()) return null
                    "(${fmt(k1)})*E^(${fmt(r1)}*$x) + (${fmt(k2)})*E^(${fmt(r2)}*$x)"
                } else {
                    "C(1)*E^(${fmt(r1)}*$x) + C(2)*E^(${fmt(r2)}*$x)"
                }
            }
            kotlin.math.abs(disc) <= discTol -> {
                val r = -bn / 2.0
                if (!r.isFinite()) return null
                if (applyIc) {
                    val scale = kotlin.math.exp(-r * t0!!)
                    val c2 = (v0!! - r * y0!!) * scale
                    val c1 = y0 * scale - c2 * t0
                    if (!c1.isFinite() || !c2.isFinite()) return null
                    "(${fmt(c1)} + (${fmt(c2)})*$x)*E^(${fmt(r)}*$x)"
                } else {
                    "(C(1) + C(2)*$x)*E^(${fmt(r)}*$x)"
                }
            }
            else -> {
                val alpha = -bn / 2.0
                val beta = kotlin.math.sqrt(-disc) / 2.0
                if (!alpha.isFinite() || !beta.isFinite()) return null
                val env = if (kotlin.math.abs(alpha) < 1e-9) "" else "E^(${fmt(alpha)}*$x)*"
                if (applyIc) {
                    val envAt = kotlin.math.exp(-alpha * t0!!)
                    val u0 = y0!! * envAt
                    val du0 = (v0!! - alpha * y0) * envAt
                    val cosT = kotlin.math.cos(beta * t0)
                    val sinT = kotlin.math.sin(beta * t0)
                    val c1 = u0 * cosT - (du0 / beta) * sinT
                    val c2 = u0 * sinT + (du0 / beta) * cosT
                    if (!c1.isFinite() || !c2.isFinite()) return null
                    "${env}((${fmt(c1)})*Cos(${fmt(beta)}*$x) + (${fmt(c2)})*Sin(${fmt(beta)}*$x))"
                } else {
                    "${env}(C(1)*Cos(${fmt(beta)}*$x) + C(2)*Sin(${fmt(beta)}*$x))"
                }
            }
        }
        return "$y[$x] -> $rhs"
    }

    suspend fun evalRaw(command: String): String = withContext(dispatcher) {
        try {
            val active = getEvaluator()
            EvalEngine.set(active.evalEngine)
            active.eval(command).toString()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Throwable) {
            throw CasEvaluationException(failure.message ?: "Evaluation failed: $command", failure)
        }
    }

    suspend fun evalCommandToLatex(command: String, aliases: Map<String, String> = emptyMap()): String = withContext(dispatcher) {
        try {
            val active = getEvaluator()
            EvalEngine.set(active.evalEngine)
            val result = active.eval(command)
            val writer = StringWriter()
            EvalEngine.set(active.evalEngine)
            val converted = TeXUtilities(active.evalEngine, false).toTeX(result, writer)
            val latexOutput = writer.toString()
            if (converted && latexOutput.isNotEmpty()) applyLatexAliases(latexOutput, aliases) else SymjaCompiler.decode(result.toString())
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Throwable) {
            throw CasEvaluationException(failure.message ?: "Evaluation failed", failure)
        }
    }

    private fun applyLatexAliases(latex: String, aliases: Map<String, String>): String {
        var output = latex
        aliases.entries.sortedByDescending { it.key.length }.forEach { (encoded, replacement) ->
            output = output.replace(encoded, replacement)
        }
        return output
    }

    override fun close() {
        (dispatcher as? Closeable)?.close()
        executor.shutdown()
    }
}
