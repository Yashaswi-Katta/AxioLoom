package com.axioloom.app.domain.cas

import com.axioloom.app.domain.model.BindingSnapshot
import com.axioloom.app.domain.model.MathExpr
import com.axioloom.app.domain.model.SymjaCompiler

data class MatrixAnalysisResult(
    val matrixLatex: String,
    val dimension: Int,
    val isSquare: Boolean,
    val determinant: String,
    val trace: String,
    val characteristicPolynomial: String,
    val characteristicPolynomialRaw: String,
    val eigenvalues: List<String>,
    val numericEigenvalues: List<Double>,
    val eigenvectors: List<List<String>>,
    val modalMatrixP: String?,
    val diagonalMatrixD: String?,
    val inverseModalMatrixPInv: String?,
    val isDiagonalizable: Boolean,
    val cayleyHamiltonEquation: String,
    val cayleyHamiltonVerified: Boolean,
    val cayleyHamiltonInverseFormula: String,
    val stepsLatex: List<String>
)

/**
 * Symbolic matrix analyzer computing Characteristic Polynomial, Eigenvalues, Eigenvectors,
 * Diagonalization (A = P D P^-1), and Cayley-Hamilton theorem verification.
 */
class MatrixAnalyzer(private val cas: OfflineCasEngine) {

    suspend fun analyzeMatrix(
        matrixExpr: MathExpr.Matrix,
        bindings: BindingSnapshot = BindingSnapshot()
    ): MatrixAnalysisResult {
        val compiled = SymjaCompiler.compile(com.axioloom.app.domain.model.MathIntent.EvaluationQuery(matrixExpr), bindings)
        return analyzeSymjaMatrix(compiled.command, matrixExpr.rows.size, matrixExpr.rows.firstOrNull()?.size ?: 0, compiled.latexAliases)
    }

    suspend fun analyzeMatrix(rows: List<List<Double>>): MatrixAnalysisResult {
        require(rows.isNotEmpty() && rows.first().isNotEmpty()) { "Matrix cannot be empty" }
        val cols = rows.first().size
        require(rows.all { it.size == cols && it.all(Double::isFinite) }) { "Matrix must be rectangular with finite entries" }
        val symjaCmd = rows.joinToString(",", "{", "}") { row ->
            row.joinToString(",", "{", "}") { it.toString().replace(Regex("[eE]([+-]?[0-9]+)"), "*^$1") }
        }
        return analyzeSymjaMatrix(symjaCmd, rows.size, cols)
    }

    suspend fun analyzeSymjaMatrix(
        symjaMatrix: String,
        numRows: Int,
        numCols: Int,
        aliases: Map<String, String> = emptyMap()
    ): MatrixAnalysisResult {
        val matrixLatex = cas.evalCommandToLatex(symjaMatrix, aliases)
        val isSquare = numRows == numCols && numRows > 0
        val dimension = numRows

        if (!isSquare) {
            return MatrixAnalysisResult(
                matrixLatex = matrixLatex,
                dimension = dimension,
                isSquare = false,
                determinant = "\\text{N/A}",
                trace = "\\text{N/A}",
                characteristicPolynomial = "\\text{N/A}",
                characteristicPolynomialRaw = "N/A",
                eigenvalues = emptyList(),
                numericEigenvalues = emptyList(),
                eigenvectors = emptyList(),
                modalMatrixP = null,
                diagonalMatrixD = null,
                inverseModalMatrixPInv = null,
                isDiagonalizable = false,
                cayleyHamiltonEquation = "\\text{Only square matrices have a characteristic polynomial}",
                cayleyHamiltonVerified = false,
                cayleyHamiltonInverseFormula = "\\text{N/A}",
                stepsLatex = listOf("Matrix is rectangular ($numRows \\times $numCols); eigenvalue decomposition requires a square matrix.")
            )
        }

        val detLatex = cas.evalCommandToLatex("Det($symjaMatrix)", aliases)
        val trLatex = cas.evalCommandToLatex("Tr($symjaMatrix)", aliases)

        // 1. Characteristic Polynomial p(\lambda) = Det(A - \lambda * I)
        var lambdaSym = "inklambda"
        while (Regex("""\b${Regex.escape(lambdaSym)}\b""").containsMatchIn(symjaMatrix) || lambdaSym in aliases) {
            lambdaSym += "x"
        }
        val polyRaw = cas.evalRaw("Expand(CharacteristicPolynomial($symjaMatrix, $lambdaSym))")
        val coeffRaw = cas.evalRaw("CoefficientList($polyRaw, $lambdaSym)")
        val coeffs = parseSymjaList(coeffRaw)
        val polyLatex = formatCharacteristicPolynomialFromCoeffs(coeffs, aliases)

        // 2. Eigenvalues
        val eigRaw = cas.evalRaw("Eigenvalues($symjaMatrix)")
        val eigenvaluesList = parseSymjaList(eigRaw)
        val numEigRaw = cas.evalRaw("N(Eigenvalues($symjaMatrix))")
        val numEigenvaluesList = parseSymjaNumericList(numEigRaw)

        // 3. Eigenvectors
        val eigVecsRaw = cas.evalRaw("Eigenvectors($symjaMatrix)")
        val eigenvectorsList = parseSymja2DList(eigVecsRaw)

        // 4. Modal Matrix P and Diagonal Matrix D
        var modalP: String? = null
        var diagD: String? = null
        var invP: String? = null
        var isDiag = false

        if (eigenvectorsList.size == dimension && eigenvectorsList.all { it.size == dimension }) {
            // Check if vectors are linearly independent (det(P) != 0)
            // Symja Eigenvectors returns vectors as rows, so transpose to get modal matrix P
            val pCmd = "Transpose($eigVecsRaw)"
            val pDet = cas.evalRaw("Det($pCmd)")
            val pDetVal = parseSymjaDouble(cas.evalRaw("N($pDet)"))
            val isSingular = pDet == "0" || pDet == "0.0" || (pDetVal != null && kotlin.math.abs(pDetVal) < 1e-10)
            if (!isSingular) {
                isDiag = true
                modalP = cas.evalCommandToLatex(pCmd, aliases)
                diagD = cas.evalCommandToLatex("DiagonalMatrix($eigRaw)", aliases)
                invP = cas.evalCommandToLatex("Inverse($pCmd)", aliases)
            }
        }

        // 5. Cayley-Hamilton Verification: p(A) == 0
        val (chEquation, chVerified, chInverse) = verifyCayleyHamilton(symjaMatrix, coeffs, dimension, detLatex, aliases)

        val steps = mutableListOf<String>()
        steps += "1. Characteristic equation: p(\\lambda) = \\det(A - \\lambda I) = $polyLatex = 0"
        steps += "2. Eigenvalues: \\lambda \\in \\{${eigenvaluesList.joinToString(", ") { formatCoeffDisplay(it, aliases) }}\\}"
        steps += if (chVerified) "3. Cayley-Hamilton Theorem: $chEquation = \\mathbf{0}" else "3. Cayley-Hamilton Theorem: $chEquation (unverified numerically)"
        if (chVerified && chInverse.isNotEmpty()) {
            steps += "4. Matrix inverse via Cayley-Hamilton: $chInverse"
        }
        if (isDiag && modalP != null && diagD != null) {
            steps += "5. Diagonalization: A = P D P^{-1} where P = $modalP, D = $diagD"
        }

        return MatrixAnalysisResult(
            matrixLatex = matrixLatex,
            dimension = dimension,
            isSquare = true,
            determinant = detLatex,
            trace = trLatex,
            characteristicPolynomial = polyLatex,
            characteristicPolynomialRaw = polyRaw,
            eigenvalues = eigenvaluesList,
            numericEigenvalues = numEigenvaluesList,
            eigenvectors = eigenvectorsList,
            modalMatrixP = modalP,
            diagonalMatrixD = diagD,
            inverseModalMatrixPInv = invP,
            isDiagonalizable = isDiag,
            cayleyHamiltonEquation = chEquation,
            cayleyHamiltonVerified = chVerified,
            cayleyHamiltonInverseFormula = chInverse,
            stepsLatex = steps
        )
    }

    private fun hasTopLevelAddSub(s: String): Boolean {
        var depth = 0
        for (i in 1 until s.length) {
            when (s[i]) {
                '(', '[', '{' -> depth++
                ')', ']', '}' -> if (depth > 0) depth--
                '+', '-' -> if (depth == 0) return true
            }
        }
        return false
    }

    private fun parseSymjaDouble(raw: String): Double? {
        val cleaned = raw.trim()
            .replace(Regex("""\*10\^(?:\(([+-]?\d+)\)|([+-]?\d+))""")) { m -> "e${m.groupValues[1]}${m.groupValues[2]}" }
            .replace(Regex("""\*10\*\*(?:\(([+-]?\d+)\)|([+-]?\d+))""")) { m -> "e${m.groupValues[1]}${m.groupValues[2]}" }
            .replace(Regex("""\*\^(?:\(([+-]?\d+)\)|([+-]?\d+))""")) { m -> "e${m.groupValues[1]}${m.groupValues[2]}" }
        return cleaned.toDoubleOrNull()?.takeIf { it.isFinite() }
    }

    private fun formatCoeffDisplay(raw: String, aliases: Map<String, String>): String {
        var out = raw
        aliases.entries.sortedByDescending { it.key.length }.forEach { (k, v) ->
            out = out.replace(k, v)
        }
        return SymjaCompiler.decode(out)
    }

    private fun formatCharacteristicPolynomialFromCoeffs(coeffs: List<String>, aliases: Map<String, String>): String {
        if (coeffs.isEmpty()) return "\\lambda"
        val parts = mutableListOf<String>()
        for (k in coeffs.indices.reversed()) {
            val c = coeffs[k].trim()
            val cVal = parseSymjaDouble(c)
            if (c == "0" || c == "0.0" || c == "-0.0" || cVal == 0.0) continue
            val varTerm = when (k) {
                0 -> ""
                1 -> "\\lambda"
                else -> "\\lambda^$k"
            }
            val cClean = c.removeSuffix(".0")
            val compound = hasTopLevelAddSub(cClean)
            val isNegative = !compound && ((cVal != null && cVal < 0) || cClean.startsWith("-"))
            val absC = if (isNegative && cClean.startsWith("-")) cClean.substring(1).trim() else cClean
            val dispC = formatCoeffDisplay(cClean, aliases)
            val dispAbsC = formatCoeffDisplay(absC, aliases)
            val wrapped = if (compound) "($dispC)" else dispC
            if (parts.isEmpty()) {
                if (varTerm.isEmpty()) parts += wrapped
                else if (cClean == "1") parts += varTerm
                else if (cClean == "-1") parts += "-$varTerm"
                else parts += "$wrapped$varTerm"
            } else {
                if (!isNegative) {
                    val coeffStr = if (varTerm.isEmpty()) wrapped else if (cClean == "1") "" else wrapped
                    parts += "+ $coeffStr$varTerm".trim()
                } else {
                    val coeffStr = if (varTerm.isEmpty()) dispAbsC else if (absC == "1") "" else dispAbsC
                    parts += "- $coeffStr$varTerm".trim()
                }
            }
        }
        return if (parts.isNotEmpty()) parts.joinToString(" ") else "0"
    }

    private suspend fun verifyCayleyHamilton(
        symjaMatrix: String,
        coeffs: List<String>,
        dimension: Int,
        detLatex: String,
        aliases: Map<String, String> = emptyMap()
    ): Triple<String, Boolean, String> {
        return try {
            if (coeffs.isEmpty()) return Triple("p(A) = 0", false, "")

            val terms = mutableListOf<String>()
            coeffs.forEachIndexed { k, cStr ->
                val term = when (k) {
                    0 -> "($cStr) * IdentityMatrix($dimension)"
                    1 -> "($cStr) * ($symjaMatrix)"
                    else -> "($cStr) * MatrixPower($symjaMatrix, $k)"
                }
                terms += term
            }
            val sumExpr = terms.joinToString(" + ")
            val evalZero = cas.evalRaw("Simplify(Total(Flatten(Abs($sumExpr))))")
            val evalZeroNum = parseSymjaDouble(cas.evalRaw("N($evalZero)"))
            val isZero = evalZero == "0" || evalZero == "0.0" || (evalZeroNum != null && kotlin.math.abs(evalZeroNum) < 1e-9)

            val eqParts = mutableListOf<String>()
            for (k in coeffs.indices.reversed()) {
                val c = coeffs[k].trim()
                val cVal = parseSymjaDouble(c)
                if (c == "0" || c == "0.0" || c == "-0.0" || cVal == 0.0) continue
                val compound = hasTopLevelAddSub(c)
                val isNegative = !compound && ((cVal != null && cVal < 0) || c.startsWith("-"))
                val absC = if (isNegative && c.startsWith("-")) c.substring(1).trim() else c
                val dispC = formatCoeffDisplay(c, aliases)
                val dispAbsC = formatCoeffDisplay(absC, aliases)
                val wrapped = if (compound) "($dispC)" else dispC
                val matSymbol = when (k) {
                    0 -> "I"
                    1 -> "A"
                    else -> "A^$k"
                }
                if (eqParts.isEmpty()) {
                    if (c == "1" || c == "1.0") eqParts += matSymbol
                    else if (c == "-1" || c == "-1.0") eqParts += "-$matSymbol"
                    else eqParts += "$wrapped $matSymbol"
                } else {
                    if (!isNegative) {
                        val coeffStr = if (c == "1" || c == "1.0") "" else "$wrapped "
                        eqParts += "+ $coeffStr$matSymbol"
                    } else {
                        val coeffStr = if (absC == "1" || absC == "1.0") "" else "$dispAbsC "
                        eqParts += "- $coeffStr$matSymbol"
                    }
                }
            }
            val chEq = if (eqParts.isNotEmpty()) eqParts.joinToString(" ") else "p(A)"

            val c0Str = coeffs.firstOrNull()?.trim() ?: "0"
            val dispC0 = formatCoeffDisplay(c0Str, aliases)
            val c0Val = parseSymjaDouble(cas.evalRaw("N($c0Str)"))
            val detIsZero = detLatex == "0" || detLatex == "0.0"
            val chInv = if (c0Val != null && kotlin.math.abs(c0Val) > 1e-12 && !detIsZero) {
                val invParts = mutableListOf<String>()
                for (k in (1 until coeffs.size).reversed()) {
                    val c = coeffs[k].trim()
                    val cVal = parseSymjaDouble(c)
                    if (c == "0" || c == "0.0" || c == "-0.0" || cVal == 0.0) continue
                    val compound = hasTopLevelAddSub(c)
                    val isNegative = !compound && ((cVal != null && cVal < 0) || c.startsWith("-"))
                    val absC = if (isNegative && c.startsWith("-")) c.substring(1).trim() else c
                    val dispC = formatCoeffDisplay(c, aliases)
                    val dispAbsC = formatCoeffDisplay(absC, aliases)
                    val wrapped = if (compound) "($dispC)" else dispC
                    val matSymbol = when (k - 1) {
                        0 -> "I"
                        1 -> "A"
                        else -> "A^{${k - 1}}"
                    }
                    if (invParts.isEmpty()) {
                        if (c == "1" || c == "1.0") invParts += matSymbol
                        else if (c == "-1" || c == "-1.0") invParts += "-$matSymbol"
                        else invParts += "$wrapped $matSymbol"
                    } else {
                        if (!isNegative) {
                            val coeffStr = if (c == "1" || c == "1.0") "" else "$wrapped "
                            invParts += "+ $coeffStr$matSymbol"
                        } else {
                            val coeffStr = if (absC == "1" || absC == "1.0") "" else "$dispAbsC "
                            invParts += "- $coeffStr$matSymbol"
                        }
                    }
                }
                val inner = invParts.joinToString(" ")
                when {
                    c0Str == "1" || c0Str == "1.0" -> "A^{-1} = -($inner)"
                    c0Str == "-1" || c0Str == "-1.0" -> "A^{-1} = $inner"
                    c0Val < 0 -> {
                        val absC0 = if (c0Str.startsWith("-")) c0Str.substring(1) else c0Str
                        "A^{-1} = \\frac{1}{${formatCoeffDisplay(absC0, aliases)}}($inner)"
                    }
                    else -> "A^{-1} = -\\frac{1}{$dispC0}($inner)"
                }
            } else ""

            Triple(chEq, isZero, chInv)
        } catch (c: kotlinx.coroutines.CancellationException) {
            throw c
        } catch (_: Exception) {
            Triple("p(A) = 0", false, "")
        }
    }

    fun splitTopLevelCommas(input: String): List<String> {
        val result = mutableListOf<String>()
        var depthParen = 0
        var depthBrace = 0
        var depthBracket = 0
        val current = StringBuilder()
        for (ch in input) {
            when (ch) {
                '(' -> depthParen++
                ')' -> if (depthParen > 0) depthParen--
                '{' -> depthBrace++
                '}' -> if (depthBrace > 0) depthBrace--
                '[' -> depthBracket++
                ']' -> if (depthBracket > 0) depthBracket--
                ',' -> {
                    if (depthParen == 0 && depthBrace == 0 && depthBracket == 0) {
                        val s = current.toString().trim()
                        if (s.isNotEmpty()) result.add(s)
                        current.clear()
                        continue
                    }
                }
            }
            current.append(ch)
        }
        val remaining = current.toString().trim()
        if (remaining.isNotEmpty()) {
            result.add(remaining)
        }
        return result
    }

    private fun parseSymjaList(raw: String): List<String> {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) return emptyList()
        val inner = trimmed.substring(1, trimmed.length - 1)
        if (inner.isBlank()) return emptyList()
        return splitTopLevelCommas(inner)
    }

    private fun parseSymjaNumericList(raw: String): List<Double> {
        return parseSymjaList(raw).mapNotNull { parseSymjaDouble(it) }
    }

    private fun parseSymja2DList(raw: String): List<List<String>> {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) return emptyList()
        val inner = trimmed.substring(1, trimmed.length - 1)
        val rowStrings = splitTopLevelCommas(inner)
        return rowStrings.mapNotNull { rowStr ->
            val rowTrimmed = rowStr.trim()
            if (rowTrimmed.startsWith("{") && rowTrimmed.endsWith("}")) {
                parseSymjaList(rowTrimmed)
            } else null
        }
    }
}
