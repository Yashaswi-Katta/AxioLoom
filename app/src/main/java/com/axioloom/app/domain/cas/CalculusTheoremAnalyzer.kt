package com.axioloom.app.domain.cas

import com.axioloom.app.domain.evaluator.FastPlotEvaluator
import com.axioloom.app.domain.model.MathExpr
import com.axioloom.app.domain.model.MathIntent
import com.axioloom.app.domain.model.SymjaCompiler
import com.axioloom.app.domain.parser.LatexToSymjaTranspiler
import kotlin.math.abs

data class TangentLine(
    val c: Double,
    val fc: Double,
    val slope: Double,
    val equationLatex: String
)

data class RollesResult(
    val continuous: Boolean,
    val differentiable: Boolean,
    val faEqualsFb: Boolean,
    val a: Double,
    val b: Double,
    val fa: Double,
    val fb: Double,
    val derivativeLatex: String,
    val rootsC: List<Double>,
    val symbolicRootsC: List<String>,
    val isValid: Boolean,
    val summary: String
)

data class LagrangeMvtResult(
    val continuous: Boolean,
    val differentiable: Boolean,
    val a: Double,
    val b: Double,
    val fa: Double,
    val fb: Double,
    val secantSlope: Double,
    val secantSlopeLatex: String,
    val derivativeLatex: String,
    val rootsC: List<Double>,
    val symbolicRootsC: List<String>,
    val tangentLines: List<TangentLine>,
    val isValid: Boolean,
    val summary: String
)

data class CauchyMvtResult(
    val continuous: Boolean,
    val differentiable: Boolean,
    val a: Double,
    val b: Double,
    val fa: Double,
    val fb: Double,
    val ga: Double,
    val gb: Double,
    val ratio: Double,
    val ratioLatex: String,
    val rootsC: List<Double>,
    val symbolicRootsC: List<String>,
    val isValid: Boolean,
    val summary: String
)

/**
 * Symbolic & numeric verification engine for Rolle's, Lagrange's, and Cauchy's Mean Value Theorems.
 * Interrogates Symja on the dedicated worker thread and extracts valid interior roots c in (a, b).
 */
class CalculusTheoremAnalyzer(private val cas: OfflineCasEngine) {

    suspend fun verifyRolles(
        fSymjaExpr: String,
        variable: String = "x",
        a: Double,
        b: Double
    ): RollesResult {
        require(a.isFinite() && b.isFinite() && a < b) { "Interval must be finite with a < b, got [$a, $b]" }
        val (continuous, differentiable) = checkContinuityAndDifferentiability(fSymjaExpr, variable, a, b)

        val fa = evaluateNumeric(fSymjaExpr, variable, a)
        val fb = evaluateNumeric(fSymjaExpr, variable, b)
        val tol = 1e-4 * maxOf(1.0, abs(fa), abs(fb))
        val faEqualsFb = fa.isFinite() && fb.isFinite() && abs(fa - fb) < tol

        val derivLatex = cas.evalCommandToLatex("D($fSymjaExpr, $variable)")

        if (!continuous || !differentiable || !faEqualsFb) {
            val reason = when {
                !continuous -> "f($variable) is not continuous on [$a, $b]"
                !differentiable -> "f($variable) is not differentiable on ($a, $b)"
                else -> "f(a) != f(b) (f($a)=$fa, f($b)=$fb)"
            }
            return RollesResult(
                continuous = continuous,
                differentiable = differentiable,
                faEqualsFb = faEqualsFb,
                a = a,
                b = b,
                fa = fa,
                fb = fb,
                derivativeLatex = derivLatex,
                rootsC = emptyList(),
                symbolicRootsC = emptyList(),
                isValid = false,
                summary = "Rolle's theorem hypothesis not satisfied: $reason"
            )
        }

        // Solve f'(c) == 0 (handle constant-function tautology where f'(x) - 0 == 0 identically)
        val residExpr = "D($fSymjaExpr, $variable)"
        val isIdenticalZero = isIdenticallyZero(residExpr)
        val (symRoots, numRoots) = if (isIdenticalZero) {
            val mid = (a + b) / 2.0
            listOf(mid.toString()) to listOf(mid)
        } else {
            solveAndFilterRoots("Solve($residExpr == 0, $variable)", variable, a, b)
        }

        return RollesResult(
            continuous = true,
            differentiable = true,
            faEqualsFb = true,
            a = a,
            b = b,
            fa = fa,
            fb = fb,
            derivativeLatex = derivLatex,
            rootsC = numRoots,
            symbolicRootsC = symRoots,
            isValid = numRoots.isNotEmpty(),
            summary = when {
                isIdenticalZero -> "Rolle's theorem satisfied everywhere on ($a, $b) (constant derivative); e.g. c = ${symRoots.first()}"
                numRoots.isNotEmpty() -> "Rolle's theorem verified: found ${numRoots.size} critical point(s) in ($a, $b): ${symRoots.joinToString(", ")}"
                else -> "Rolle's theorem: no real roots found in interior ($a, $b)"
            }
        )
    }

    suspend fun verifyLagrange(
        fSymjaExpr: String,
        variable: String = "x",
        a: Double,
        b: Double
    ): LagrangeMvtResult {
        require(a.isFinite() && b.isFinite() && a < b) { "Interval must be finite with a < b, got [$a, $b]" }
        val (continuous, differentiable) = checkContinuityAndDifferentiability(fSymjaExpr, variable, a, b)

        val fa = evaluateNumeric(fSymjaExpr, variable, a)
        val fb = evaluateNumeric(fSymjaExpr, variable, b)
        val secantSlope = (fb - fa) / (b - a)

        val secantSlopeValid = !secantSlope.isNaN() && !secantSlope.isInfinite()
        val secantSlopeLatex = if (secantSlopeValid) cas.evalCommandToLatex("Together(((${fb.toSymja()}) - (${fa.toSymja()})) / ((${b.toSymja()}) - (${a.toSymja()})))") else "\\text{Undefined}"
        val derivLatex = cas.evalCommandToLatex("D($fSymjaExpr, $variable)")

        if (!continuous || !differentiable || !secantSlopeValid) {
            val reason = if (!continuous) "f($variable) is not continuous on [$a, $b]"
                         else if (!differentiable) "f($variable) is not differentiable on ($a, $b)"
                         else "Secant slope is undefined on [$a, $b]"
            return LagrangeMvtResult(
                continuous = continuous,
                differentiable = differentiable,
                a = a,
                b = b,
                fa = fa,
                fb = fb,
                secantSlope = secantSlope,
                secantSlopeLatex = secantSlopeLatex,
                derivativeLatex = derivLatex,
                rootsC = emptyList(),
                symbolicRootsC = emptyList(),
                tangentLines = emptyList(),
                isValid = false,
                summary = "Lagrange's MVT hypothesis not satisfied: $reason"
            )
        }

        // Solve f'(c) == secantSlope (handle linear-function tautology)
        val residExpr = "D($fSymjaExpr, $variable) - (${secantSlope.toSymja()})"
        val isIdenticalZero = isIdenticallyZero(residExpr)
        val (symRoots, numRoots) = if (isIdenticalZero) {
            val mid = (a + b) / 2.0
            listOf(mid.toString()) to listOf(mid)
        } else {
            solveAndFilterRoots("Solve($residExpr == 0, $variable)", variable, a, b)
        }

        val tangentLines = numRoots.mapNotNull { c ->
            val fc = evaluateNumeric(fSymjaExpr, variable, c)
            if (!fc.isFinite()) return@mapNotNull null
            val tangentEquation = cas.evalCommandToLatex("Expand((${secantSlope.toSymja()}) * ($variable - (${c.toSymja()})) + (${fc.toSymja()}))")
            TangentLine(
                c = c,
                fc = fc,
                slope = secantSlope,
                equationLatex = "y = $tangentEquation"
            )
        }

        return LagrangeMvtResult(
            continuous = true,
            differentiable = true,
            a = a,
            b = b,
            fa = fa,
            fb = fb,
            secantSlope = secantSlope,
            secantSlopeLatex = secantSlopeLatex,
            derivativeLatex = derivLatex,
            rootsC = numRoots,
            symbolicRootsC = symRoots,
            tangentLines = tangentLines,
            isValid = numRoots.isNotEmpty(),
            summary = when {
                isIdenticalZero -> "Lagrange's MVT satisfied everywhere on ($a, $b) (linear function); e.g. c = ${symRoots.first()}"
                numRoots.isNotEmpty() -> "Lagrange's MVT verified: found ${numRoots.size} tangent point(s) in ($a, $b): c = ${symRoots.joinToString(", ")}"
                else -> "Lagrange's MVT: no real roots found in interior ($a, $b)"
            }
        )
    }

    suspend fun verifyCauchy(
        fSymjaExpr: String,
        gSymjaExpr: String,
        variable: String = "x",
        a: Double,
        b: Double
    ): CauchyMvtResult {
        require(a.isFinite() && b.isFinite() && a < b) { "Interval must be finite with a < b, got [$a, $b]" }
        val (fCont, fDiff) = checkContinuityAndDifferentiability(fSymjaExpr, variable, a, b)
        val (gCont, gDiff) = checkContinuityAndDifferentiability(gSymjaExpr, variable, a, b)

        val fa = evaluateNumeric(fSymjaExpr, variable, a)
        val fb = evaluateNumeric(fSymjaExpr, variable, b)
        val ga = evaluateNumeric(gSymjaExpr, variable, a)
        val gb = evaluateNumeric(gSymjaExpr, variable, b)

        val endpointsFinite = ga.isFinite() && gb.isFinite() && fa.isFinite() && fb.isFinite()
        val gTol = 1e-12 * maxOf(1.0, abs(ga), abs(gb))
        val gDiffNonZero = endpointsFinite && abs(gb - ga) > gTol
        val ratio = if (gDiffNonZero) (fb - fa) / (gb - ga) else Double.NaN
        val ratioValid = ratio.isFinite()
        val ratioLatex = if (gDiffNonZero && ratioValid) cas.evalCommandToLatex("Together(((${fb.toSymja()}) - (${fa.toSymja()})) / ((${gb.toSymja()}) - (${ga.toSymja()})))") else "\\text{Undefined}"

        val continuous = fCont && gCont
        val differentiable = fDiff && gDiff

        if (!continuous || !differentiable || !gDiffNonZero || !ratioValid) {
            return CauchyMvtResult(
                continuous = continuous,
                differentiable = differentiable,
                a = a,
                b = b,
                fa = fa,
                fb = fb,
                ga = ga,
                gb = gb,
                ratio = ratio,
                ratioLatex = ratioLatex,
                rootsC = emptyList(),
                symbolicRootsC = emptyList(),
                isValid = false,
                summary = "Cauchy's MVT hypothesis not satisfied"
            )
        }

        // Solve f'(c) / g'(c) == ratio => f'(c) - ratio * g'(c) == 0, excluding points where g'(c) == 0
        val residExpr = "D($fSymjaExpr, $variable) - (${ratio.toSymja()}) * D($gSymjaExpr, $variable)"
        val gPrimeExpr = "D($gSymjaExpr, $variable)"
        val isIdenticalZero = isIdenticallyZero(residExpr)
        val symRoots = mutableListOf<String>()
        val numRoots = mutableListOf<Double>()
        if (isIdenticalZero) {
            val mid = (a + b) / 2.0
            val gPrimeMid = evaluateNumeric(gPrimeExpr, variable, mid)
            val probe = if (gPrimeMid.isFinite() && abs(gPrimeMid) > 1e-9) mid else {
                val quarter = a + (b - a) * 0.25
                val gPrimeQ = evaluateNumeric(gPrimeExpr, variable, quarter)
                if (gPrimeQ.isFinite() && abs(gPrimeQ) > 1e-9) quarter else Double.NaN
            }
            if (probe.isFinite()) {
                symRoots += probe.toString()
                numRoots += probe
            }
        } else {
            val solveCmd = "Solve($residExpr == 0, $variable)"
            val (rawSymRoots, rawNumRoots) = solveAndFilterRoots(solveCmd, variable, a, b)
            for (i in rawNumRoots.indices) {
                val gPrimeAtC = evaluateNumeric(gPrimeExpr, variable, rawNumRoots[i])
                if (gPrimeAtC.isFinite() && abs(gPrimeAtC) > 1e-9) {
                    symRoots += rawSymRoots[i]
                    numRoots += rawNumRoots[i]
                }
            }
        }

        return CauchyMvtResult(
            continuous = true,
            differentiable = true,
            a = a,
            b = b,
            fa = fa,
            fb = fb,
            ga = ga,
            gb = gb,
            ratio = ratio,
            ratioLatex = ratioLatex,
            rootsC = numRoots,
            symbolicRootsC = symRoots,
            isValid = numRoots.isNotEmpty(),
            summary = when {
                isIdenticalZero && numRoots.isNotEmpty() -> "Cauchy's MVT satisfied identically on ($a, $b); e.g. c = ${symRoots.first()}"
                numRoots.isNotEmpty() -> "Cauchy's MVT verified: found ${numRoots.size} point(s) in ($a, $b): c = ${symRoots.joinToString(", ")}"
                else -> "Cauchy's MVT: no real roots found in interior ($a, $b)"
            }
        )
    }

    private suspend fun evaluateNumeric(expr: String, variable: String, value: Double): Double {
        return try {
            val cmd = "N(ReplaceAll($expr, $variable -> (${value.toSymja()})))"
            val raw = cas.evalRaw(cmd)
            parseSymjaDouble(raw) ?: Double.NaN
        } catch (c: kotlinx.coroutines.CancellationException) {
            throw c
        } catch (_: Exception) {
            Double.NaN
        }
    }

    private suspend fun isIdenticallyZero(expr: String): Boolean = try {
        val raw = cas.evalRaw("Simplify($expr)").trim()
        raw == "0" || raw == "0.0" || raw == "-0.0"
    } catch (c: kotlinx.coroutines.CancellationException) {
        throw c
    } catch (_: Exception) {
        false
    }

    private suspend fun sampleRealDomainValid(expr: String, variable: String, a: Double, b: Double, includeEndpoints: Boolean): Boolean {
        return try {
            val steps = 16
            val dx = (b - a) / steps
            if (!dx.isFinite() || dx <= 0.0) return true
            val start = if (includeEndpoints) a else a + dx
            val end = if (includeEndpoints) b else b - dx
            if (start > end) return true
            val tableRaw = cas.evalRaw("N(Table($expr, {$variable, ${start.toSymja()}, ${end.toSymja()}, ${dx.toSymja()}}))").trim()
            if (!tableRaw.startsWith("{") || !tableRaw.endsWith("}")) return true
            val items = MatrixAnalyzer(cas).splitTopLevelCommas(tableRaw.substring(1, tableRaw.length - 1))
            if (items.isEmpty()) return true
            items.all { item ->
                val t = item.trim()
                if (t.contains("Indeterminate") || t.contains("Infinity")) return@all false
                if (COMPLEX_I_REGEX.containsMatchIn(t)) {
                    val re = parseSymjaDouble(cas.evalRaw("N(Re($t))"))
                    val im = parseSymjaDouble(cas.evalRaw("N(Im($t))"))
                    re != null && im != null && abs(im) < 1e-8 * maxOf(1.0, abs(re))
                } else {
                    parseSymjaDouble(t) != null
                }
            }
        } catch (c: kotlinx.coroutines.CancellationException) {
            throw c
        } catch (_: Exception) {
            true
        }
    }

    private suspend fun checkContinuityAndDifferentiability(
        expr: String,
        variable: String,
        a: Double,
        b: Double
    ): Pair<Boolean, Boolean> {
        return try {
            // Check denominator singularities after combining terms with Together
            val denomSolve = cas.evalRaw("N(Solve(Denominator(Together($expr)) == 0, $variable))")
            val denomRoots = extractRootsFromSymja(denomSolve, variable)
            val hasSingularity = denomRoots.any { it in a..b }
            if (hasSingularity) return false to false

            // Sample real-valued domain across [a, b] (catches Sqrt(x) on [-1,1], Log(x) on [0,1], etc.)
            if (!sampleRealDomainValid(expr, variable, a, b, includeEndpoints = true)) return false to false

            // Check derivative denominator singularities for differentiability on (a, b)
            // Evaluate D(expr, variable) first because Symja's Table holds its body before substituting variable.
            val derivExpr = cas.evalRaw("D($expr, $variable)")
            val derivDenomSolve = cas.evalRaw("N(Solve(Denominator(Together($derivExpr)) == 0, $variable))")
            val derivRoots = extractRootsFromSymja(derivDenomSolve, variable)
            val eps = minOf(1e-6, (b - a) * 1e-4)
            val hasDiffSingularity = derivRoots.any { it > (a + eps) && it < (b - eps) }
            if (hasDiffSingularity) return true to false

            // Check Abs(...) non-differentiable corner inside (a, b)
            val absArgRegex = Regex("""Abs\(([^()]+)\)""")
            for (m in absArgRegex.findAll(expr)) {
                val cornerRaw = cas.evalRaw("N(Solve((${m.groupValues[1]}) == 0, $variable))")
                val corners = extractRootsFromSymja(cornerRaw, variable)
                if (corners.any { it > (a + eps) && it < (b - eps) }) return true to false
            }

            // Sample derivative on interior points (catches non-real/undefined derivative values)
            if (!sampleRealDomainValid(derivExpr, variable, a, b, includeEndpoints = false)) return true to false

            true to true
        } catch (c: kotlinx.coroutines.CancellationException) {
            throw c
        } catch (_: Exception) {
            true to true
        }
    }

    private suspend fun solveAndFilterRoots(
        solveCommand: String,
        variable: String,
        a: Double,
        b: Double
    ): Pair<List<String>, List<Double>> {
        val symRaw = cas.evalRaw(solveCommand)
        val symList = extractSymbolicRootsFromSymja(symRaw, variable)

        val validSym = mutableListOf<String>()
        val validNum = mutableListOf<Double>()

        val eps = minOf(1e-6, (b - a) * 1e-4)
        for (symRoot in symList) {
            try {
                val numRaw = cas.evalRaw("N($symRoot)")
                if (numRaw.contains("Indeterminate") || numRaw.contains("Infinity")) continue
                val n = if (COMPLEX_I_REGEX.containsMatchIn(numRaw)) {
                    val re = parseSymjaDouble(cas.evalRaw("N(Re($numRaw))"))
                    val im = parseSymjaDouble(cas.evalRaw("N(Im($numRaw))"))
                    if (re != null && im != null && abs(im) < 1e-8 * maxOf(1.0, abs(re))) re else null
                } else {
                    parseSymjaDouble(numRaw)
                }
                if (n != null && n.isFinite() && n > (a + eps) && n < (b - eps)) {
                    validSym += symRoot
                    validNum += n
                }
            } catch (c: kotlinx.coroutines.CancellationException) {
                throw c
            } catch (_: Exception) {}
        }

        return validSym to validNum
    }

    private fun parseSymjaDouble(raw: String): Double? {
        val cleaned = raw.trim()
            .replace(Regex("""\*10\^(?:\(([+-]?\d+)\)|([+-]?\d+))""")) { m -> "e${m.groupValues[1]}${m.groupValues[2]}" }
            .replace(Regex("""\*10\*\*(?:\(([+-]?\d+)\)|([+-]?\d+))""")) { m -> "e${m.groupValues[1]}${m.groupValues[2]}" }
            .replace(Regex("""\*\^(?:\(([+-]?\d+)\)|([+-]?\d+))""")) { m -> "e${m.groupValues[1]}${m.groupValues[2]}" }
        return cleaned.toDoubleOrNull()?.takeIf { it.isFinite() }
    }

    private fun extractSymbolicRootsFromSymja(raw: String, variable: String): List<String> {
        val results = mutableListOf<String>()
        val arrowRegex = Regex("""\b${Regex.escape(variable)}\s*->\s*""")
        arrowRegex.findAll(raw).forEach { match ->
            var i = match.range.last + 1
            var depthParen = 0
            var depthBrace = 0
            var depthBracket = 0
            val start = i
            while (i < raw.length) {
                when (raw[i]) {
                    '(' -> depthParen++
                    ')' -> if (depthParen > 0) depthParen-- else break
                    '{' -> depthBrace++
                    '}' -> if (depthBrace > 0) depthBrace-- else break
                    '[' -> depthBracket++
                    ']' -> if (depthBracket > 0) depthBracket-- else break
                    ',' -> if (depthParen == 0 && depthBrace == 0 && depthBracket == 0) break
                }
                i++
            }
            val sym = raw.substring(start, i).trim()
            if (sym.isNotEmpty() && !COMPLEX_I_REGEX.containsMatchIn(sym) && !sym.contains("Indeterminate") && !sym.contains("Infinity")) {
                results += sym
            }
        }
        return results
    }

    private fun extractRootsFromSymja(raw: String, variable: String): List<Double> {
        return extractSymbolicRootsFromSymja(raw, variable).mapNotNull { parseSymjaDouble(it) }
    }

    private fun Double.toSymja(): String = this.toString().replace(Regex("[eE]([+-]?[0-9]+)"), "*^$1")

    private val COMPLEX_I_REGEX = Regex("""\bI\b""")
}
