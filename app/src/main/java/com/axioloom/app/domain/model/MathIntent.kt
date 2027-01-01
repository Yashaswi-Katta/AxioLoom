package com.axioloom.app.domain.model

/** Only these nodes may cross the recognition-to-CAS boundary. No raw CAS code is accepted. */
sealed interface MathExpr {
    data class Number(val value: String) : MathExpr {
        init { require(value.length <= 128 && value.matches(Regex("-?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)(?:[eE][+-]?[0-9]+)?"))) }
    }
    data class Symbol(val name: String) : MathExpr { init { require(isIdentifier(name)) } }
    enum class Constant : MathExpr { PI, E, INFINITY, I }
    data class Unary(val negative: Boolean, val value: MathExpr) : MathExpr
    data class Binary(val op: Op, val left: MathExpr, val right: MathExpr) : MathExpr
    data class Call(val function: String, val arguments: List<MathExpr>) : MathExpr {
        init { require(isIdentifier(function)); require(arguments.isNotEmpty()) }
    }
    data class Builtin(val function: Function, val arguments: List<MathExpr>) : MathExpr {
        init { require(arguments.size == function.arity) }
    }
    data class Integral(val body: MathExpr, val variable: String, val lower: MathExpr?, val upper: MathExpr?) : MathExpr {
        init { require(isIdentifier(variable)); require((lower == null) == (upper == null)) }
    }
    data class Derivative(val body: MathExpr, val variable: String, val order: Int = 1) : MathExpr {
        init { require(isIdentifier(variable)); require(order >= 1) }
    }
    data class Sum(val body: MathExpr, val variable: String, val lower: MathExpr, val upper: MathExpr) : MathExpr {
        init { require(isIdentifier(variable)) }
    }
    data class Limit(val body: MathExpr, val variable: String, val toward: MathExpr) : MathExpr { init { require(isIdentifier(variable)) } }
    data class Matrix(val rows: List<List<MathExpr>>) : MathExpr {
        init { require(rows.isNotEmpty() && rows.first().isNotEmpty()); require(rows.all { it.size == rows.first().size }) }
    }
    data class Phasor(val magnitude: MathExpr, val angleDegrees: MathExpr) : MathExpr
    data class LaplaceTransform(val expr: MathExpr, val timeVar: String = "t", val freqVar: String = "s") : MathExpr {
        init { require(isIdentifier(timeVar)); require(isIdentifier(freqVar)) }
    }
    data class InverseLaplaceTransform(val expr: MathExpr, val freqVar: String = "s", val timeVar: String = "t") : MathExpr {
        init { require(isIdentifier(freqVar)); require(isIdentifier(timeVar)) }
    }
    data class ZTransform(val expr: MathExpr, val discreteVar: String = "n", val zVar: String = "z") : MathExpr {
        init { require(isIdentifier(discreteVar)); require(isIdentifier(zVar)) }
    }
    data class InverseZTransform(val expr: MathExpr, val zVar: String = "z", val discreteVar: String = "n") : MathExpr {
        init { require(isIdentifier(zVar)); require(isIdentifier(discreteVar)) }
    }
    data class Gradient(val scalarField: MathExpr, val coords: List<String> = listOf("x", "y", "z")) : MathExpr {
        init { require(coords.isNotEmpty() && coords.all(::isIdentifier)) }
    }
    data class Divergence(val vectorField: MathExpr, val coords: List<String> = listOf("x", "y", "z")) : MathExpr {
        init { require(coords.isNotEmpty() && coords.all(::isIdentifier)) }
    }
    data class Curl(val vectorField: MathExpr, val coords: List<String> = listOf("x", "y", "z")) : MathExpr {
        init { require(coords.isNotEmpty() && coords.all(::isIdentifier)) }
    }
    data class TaylorSeries(val body: MathExpr, val variable: String = "x", val center: MathExpr = Number("0"), val order: Int = 5) : MathExpr {
        init { require(isIdentifier(variable)); require(order in 1..20) }
    }
    enum class RelOp(val syntax: String) { LT("<"), LE("<="), GT(">"), GE(">="), EQ("=="), NE("!="), AND("&&") }
    data class Relational(val op: RelOp, val left: MathExpr, val right: MathExpr) : MathExpr
    data class PiecewiseBranch(val value: MathExpr, val condition: MathExpr)
    data class Piecewise(val branches: List<PiecewiseBranch>, val defaultExpr: MathExpr = Number("0")) : MathExpr {
        init { require(branches.isNotEmpty()) }
    }
    data object Otherwise : MathExpr
    data class DiscreteSequence(val elements: List<MathExpr>) : MathExpr
    data class DiscreteConvolution(val left: MathExpr, val right: MathExpr) : MathExpr
    data class CircularConvolution(val left: MathExpr, val right: MathExpr, val length: MathExpr? = null) : MathExpr
    data class DiscreteFourierTransform(val expr: MathExpr, val inverse: Boolean = false) : MathExpr
    data class IndexedSequence(val name: String, val index: MathExpr) : MathExpr {
        init { require(isIdentifier(name)) }
    }
    enum class Op(val syntax: String) { ADD("+"), SUBTRACT("-"), MULTIPLY("*"), DIVIDE("/"), POWER("^"), PARALLEL("||") }
    enum class Function(val syntax: String, val arity: Int = 1) {
        SIN("Sin"), COS("Cos"), TAN("Tan"),
        ASIN("ArcSin"), ACOS("ArcCos"), ATAN("ArcTan"),
        SINH("Sinh"), COSH("Cosh"), TANH("Tanh"),
        LOG("Log"), EXP("Exp"), SQRT("Sqrt"), ABS("Abs"),
        FACTORIAL("Factorial"),
        DET("Det"), TRANSPOSE("Transpose"), INVERSE("Inverse"),
        EIGENVALUES("Eigenvalues"), EIGENVECTORS("Eigenvectors"),
        TRACE("Tr"), RANK("MatrixRank"), RREF("RowReduce"),
        RE("Re"), IM("Im"), CONJUGATE("Conjugate"), ARG("Arg"),
        UNIT_STEP("UnitStep"), DIRAC_DELTA("DiracDelta")
    }

    companion object {
        fun Variable(name: String): Symbol = Symbol(name)
        fun BinaryOp(op: Op, left: MathExpr, right: MathExpr): Binary = Binary(op, left, right)
        fun UnaryOp(negative: Boolean, value: MathExpr): Unary = Unary(negative, value)
        fun FunctionCall(name: String, argument: MathExpr): Call = Call(name, listOf(argument))
    }
}

typealias BinaryOperator = MathExpr.Op
enum class UnaryOperator { NEGATE, FACTORIAL }

fun isIdentifier(value: String): Boolean = value.matches(Regex("[a-zA-Z][a-zA-Z0-9]*(?:_[a-zA-Z0-9]+)?"))

data class SymbolKey(val name: String, val kind: Kind = Kind.VALUE) {
    init { require(isIdentifier(name)) }
    enum class Kind { VALUE, FUNCTION }
    val displayName: String get() = if (kind == Kind.VALUE) name else "$name()"
}

data class MathEquation(val lhs: MathExpr, val rhs: MathExpr)

data class OdeInitialCondition(val order: Int, val at: MathExpr, val value: MathExpr) {
    init { require(order >= 0) }
}

sealed interface MathIntent {
    val isApproximate: Boolean
    data class Assignment(val variableName: String, val rhs: MathExpr, override val isApproximate: Boolean = false) : MathIntent {
        init { require(isIdentifier(variableName)) }
        val rhsExpression: String get() = SymjaCompiler.expression(rhs).command
    }
    data class FunctionDef(val funcName: String, val params: List<String>, val body: MathExpr, override val isApproximate: Boolean = false) : MathIntent {
        init { require(isIdentifier(funcName)); require(params.isNotEmpty() && params.all(::isIdentifier) && params.distinct().size == params.size) }
        val bodyExpression: String get() = SymjaCompiler.expression(body).command
    }
    data class EvaluationQuery(val expression: MathExpr, override val isApproximate: Boolean = false) : MathIntent
    data class EquationSolve(val lhs: MathExpr, val rhs: MathExpr, val targetVar: String, override val isApproximate: Boolean = false) : MathIntent {
        init { require(isIdentifier(targetVar)) }
    }
    data class SystemOfEq(val equations: List<MathEquation>, val targetVars: List<String>, override val isApproximate: Boolean = false) : MathIntent {
        init { require(equations.isNotEmpty()); require(targetVars.isNotEmpty() && targetVars.all(::isIdentifier) && targetVars.distinct().size == targetVars.size) }
    }
    data class OdeSolve(
        val lhs: MathExpr,
        val rhs: MathExpr,
        val dependentVar: String,
        val independentVar: String,
        override val isApproximate: Boolean = false,
        val initialConditions: List<OdeInitialCondition> = emptyList()
    ) : MathIntent {
        init { require(isIdentifier(dependentVar)); require(isIdentifier(independentVar)) }
    }
}

val MathIntent.definedSymbol: SymbolKey?
    get() = when (this) {
        is MathIntent.Assignment -> SymbolKey(variableName)
        is MathIntent.FunctionDef -> SymbolKey(funcName, SymbolKey.Kind.FUNCTION)
        else -> null
    }

fun MathExpr.references(bound: Set<String> = emptySet()): Set<SymbolKey> = when (this) {
    is MathExpr.Number, is MathExpr.Constant -> emptySet()
    is MathExpr.Symbol -> if (name in bound) emptySet() else setOf(SymbolKey(name))
    is MathExpr.Unary -> value.references(bound)
    is MathExpr.Binary -> left.references(bound) + right.references(bound)
    is MathExpr.Call -> when (function) {
        "Product" -> {
            val iterArg = arguments.getOrNull(1) as? MathExpr.Symbol
            if (arguments.size == 4 && iterArg != null) {
                arguments[0].references(bound + iterArg.name) + arguments[2].references(bound) + arguments[3].references(bound)
            } else arguments.flatMap { it.references(bound) }.toSet()
        }
        "fourier", "FourierTransform" -> {
            val tArg = arguments.getOrNull(1) as? MathExpr.Symbol
            val wArg = arguments.getOrNull(2) as? MathExpr.Symbol
            val tVar = tArg?.name ?: "t"
            val bodyRefs = arguments.firstOrNull()?.references(bound + tVar) ?: emptySet()
            val extraRefs = arguments.drop(2)
                .filterIndexed { idx, _ -> !(idx == 0 && wArg != null) }
                .flatMap { it.references(bound) }.toSet()
            bodyRefs + extraRefs
        }
        "mean", "stdev", "linreg", "polyreg" -> arguments.flatMap { it.references(bound) }.toSet()
        else -> setOf(SymbolKey(function, SymbolKey.Kind.FUNCTION)) + arguments.flatMap { it.references(bound) }
    }
    is MathExpr.Builtin -> arguments.flatMap { it.references(bound) }.toSet()
    is MathExpr.Integral -> body.references(bound + variable) + (lower?.references(bound) ?: emptySet()) + (upper?.references(bound) ?: emptySet())
    is MathExpr.Derivative -> body.references(bound + variable)
    is MathExpr.Sum -> body.references(bound + variable) + lower.references(bound) + upper.references(bound)
    is MathExpr.Limit -> body.references(bound + variable) + toward.references(bound)
    is MathExpr.Matrix -> rows.flatten().flatMap { it.references(bound) }.toSet()
    is MathExpr.Phasor -> magnitude.references(bound) + angleDegrees.references(bound)
    is MathExpr.LaplaceTransform -> expr.references(bound + timeVar)
    is MathExpr.InverseLaplaceTransform -> expr.references(bound + freqVar)
    is MathExpr.ZTransform -> expr.references(bound + discreteVar)
    is MathExpr.InverseZTransform -> expr.references(bound + zVar)
    is MathExpr.Gradient -> scalarField.references(bound + coords)
    is MathExpr.Divergence -> vectorField.references(bound + coords)
    is MathExpr.Curl -> vectorField.references(bound + coords)
    is MathExpr.TaylorSeries -> body.references(bound + variable) + center.references(bound)
    is MathExpr.Relational -> left.references(bound) + right.references(bound)
    is MathExpr.Piecewise -> branches.flatMap { it.value.references(bound) + it.condition.references(bound) }.toSet() + defaultExpr.references(bound)
    is MathExpr.Otherwise -> emptySet()
    is MathExpr.DiscreteSequence -> elements.flatMap { it.references(bound) }.toSet()
    is MathExpr.DiscreteConvolution -> left.references(bound) + right.references(bound)
    is MathExpr.CircularConvolution -> left.references(bound) + right.references(bound) + (length?.references(bound) ?: emptySet())
    is MathExpr.DiscreteFourierTransform -> expr.references(bound)
    is MathExpr.IndexedSequence -> (if (name in bound) emptySet() else setOf(SymbolKey(name))) + index.references(bound)
}

val MathIntent.referencedSymbols: Set<SymbolKey>
    get() = when (this) {
        is MathIntent.Assignment -> rhs.references()
        is MathIntent.FunctionDef -> body.references(params.toSet())
        is MathIntent.EvaluationQuery -> expression.references()
        is MathIntent.EquationSolve -> lhs.references(setOf(targetVar)) + rhs.references(setOf(targetVar))
        is MathIntent.SystemOfEq -> equations.flatMap { it.lhs.references(targetVars.toSet()) + it.rhs.references(targetVars.toSet()) }.toSet()
        is MathIntent.OdeSolve -> {
            val bound = setOf(dependentVar, independentVar)
            lhs.references(bound) + rhs.references(bound) +
                initialConditions.flatMap { it.at.references(bound) + it.value.references(bound) }
        }
    }

enum class CasMode { SYMBOLIC, NUMERIC }

data class CasResult(val expression: String, val latex: String, val approximate: Boolean)

sealed interface BlockStatus {
    data object Dirty : BlockStatus
    data object Ready : BlockStatus
    data class Error(val message: String) : BlockStatus
}

data class BindingSnapshot(
    val values: Map<String, MathExpr> = emptyMap(),
    val functions: Map<String, MathIntent.FunctionDef> = emptyMap()
)

/** Aliases keep subscripts and user function names separate from Symja's built-in namespace. */
@ConsistentCopyVisibility
data class CompiledExpression internal constructor(val command: String, val latexAliases: Map<String, String>)

/** Bounded, structural expansion avoids persistent Set/SetDelayed state and stale assignments. */
object SymjaCompiler {
    fun expression(expression: MathExpr, bindings: BindingSnapshot = BindingSnapshot()): CompiledExpression = Builder(bindings).run {
        CompiledExpression(render(expression), aliases.toMap())
    }

    fun compile(intent: MathIntent, bindings: BindingSnapshot = BindingSnapshot()): CompiledExpression = Builder(bindings).run {
        val command = when (intent) {
            is MathIntent.Assignment -> render(intent.rhs)
            is MathIntent.FunctionDef -> render(intent.body, intent.params.associateWith { symbol(it) })
            is MathIntent.EvaluationQuery -> render(intent.expression)
            is MathIntent.EquationSolve -> {
                val locals = mapOf(intent.targetVar to symbol(intent.targetVar))
                "Solve((${render(intent.lhs, locals)})==(${render(intent.rhs, locals)}),${symbol(intent.targetVar)})"
            }
            is MathIntent.SystemOfEq -> {
                val locals = intent.targetVars.associateWith { symbol(it) }
                val equations = intent.equations.joinToString(",", "{", "}") { "(${render(it.lhs, locals)})==(${render(it.rhs, locals)})" }
                "Solve($equations,${intent.targetVars.joinToString(",", "{", "}") { symbol(it) }})"
            }
            is MathIntent.OdeSolve -> {
                val dep = symbol(intent.dependentVar)
                val indep = symbol(intent.independentVar)
                val depCall = "$dep[$indep]"
                val locals = mapOf(intent.dependentVar to depCall)
                val lhsRendered = renderOde(intent.lhs, intent.dependentVar, intent.independentVar, depCall, locals)
                val rhsRendered = renderOde(intent.rhs, intent.dependentVar, intent.independentVar, depCall, locals)
                if (intent.initialConditions.isEmpty()) {
                    "DSolve(($lhsRendered)==($rhsRendered),$depCall,$indep)"
                } else {
                    val icRendered = intent.initialConditions.map { ic ->
                        val atExpr = render(ic.at, emptyMap())
                        val valExpr = render(ic.value, emptyMap())
                        val lhsIc = if (ic.order == 0) "$dep[$atExpr]" else "Derivative[${ic.order}][$dep][$atExpr]"
                        "$lhsIc==$valExpr"
                    }
                    "DSolve({($lhsRendered)==($rhsRendered),${icRendered.joinToString(",")}},$depCall,$indep)"
                }
            }
        }
        CompiledExpression(command, aliases.toMap())
    }

    private val RESERVED_SYMJA_NAMES = setOf("E", "I", "Pi", "Gamma", "N", "D", "C")
    private val SCI_NOTATION_REGEX = Regex("[eE]([+-]?[0-9]+)")
    private val DECODE_REGEX = Regex("ink(?:sub|fun)([0-9a-fz]+)q")

    private fun needsEncoding(name: String): Boolean =
        '_' in name || name in RESERVED_SYMJA_NAMES || name.startsWith("inksub") || name.startsWith("inkfun") ||
            name in setOf("inkn", "inkk", "inklen", "inkm")

    fun encode(name: String): String {
        if (!needsEncoding(name)) return name
        return "inksub" + name.map { it.code.toString(16) }.joinToString("z") + "q"
    }

    fun decode(text: String): String {
        return DECODE_REGEX.replace(text) { match ->
            try {
                val hexList = match.groupValues[1].split('z')
                if (hexList.any { it.isEmpty() }) return@replace match.value
                val chars = hexList.map { it.toInt(16).toChar() }
                String(chars.toCharArray())
            } catch (_: Exception) {
                match.value
            }
        }
    }

    private fun formatNumber(value: String): String {
        val symjaNum = value.replace(SCI_NOTATION_REGEX, "*^$1")
        return if (value.startsWith("-") || symjaNum.contains("*^")) "($symjaNum)" else symjaNum
    }

    private class Builder(val bindings: BindingSnapshot) {
        val aliases = linkedMapOf<String, String>()
        private var budget = 16_384
        private val expanding = mutableSetOf<SymbolKey>()
        private val isMatrixMemo = mutableMapOf<String, Boolean>()
        fun symbol(name: String): String {
            if (!needsEncoding(name)) return name
            val encoded = "inksub" + name.map { it.code.toString(16) }.joinToString("z") + "q"
            aliases[encoded] = if ('_' in name) name.substringBefore('_') + "_{" + name.substringAfter('_') + "}" else name
            return encoded
        }
        private fun function(name: String): String {
            val encoded = "inkfun" + name.map { it.code.toString(16) }.joinToString("z") + "q"
            aliases[encoded] = name.substringBefore('_') + if ('_' in name) "_{${name.substringAfter('_')}}" else ""
            return encoded
        }
        private inline fun expand(key: SymbolKey, action: () -> String): String {
            check(expanding.add(key)) { "Circular variable dependency" }
            try { return action() } finally { expanding.remove(key) }
        }
        fun isMatrix(expr: MathExpr, locals: Map<String, String> = emptyMap(), visited: Set<String> = emptySet()): Boolean = when (expr) {
            is MathExpr.Matrix -> true
            is MathExpr.Symbol -> {
                if (expr.name in locals || expr.name in visited) false
                else isMatrixMemo[expr.name] ?: run {
                    val bound = bindings.values[expr.name]
                    val res = bound != null && isMatrix(bound, emptyMap(), visited + expr.name)
                    if (locals.isEmpty() && visited.isEmpty()) isMatrixMemo[expr.name] = res
                    res
                }
            }
            is MathExpr.Unary -> isMatrix(expr.value, locals, visited)
            is MathExpr.Binary -> when (expr.op) {
                MathExpr.Op.ADD, MathExpr.Op.SUBTRACT, MathExpr.Op.MULTIPLY ->
                    isMatrix(expr.left, locals, visited) || isMatrix(expr.right, locals, visited)
                MathExpr.Op.POWER -> isMatrix(expr.left, locals, visited)
                MathExpr.Op.DIVIDE -> isMatrix(expr.left, locals, visited) && !isMatrix(expr.right, locals, visited)
                else -> false
            }
            is MathExpr.Builtin -> expr.function in setOf(
                MathExpr.Function.TRANSPOSE,
                MathExpr.Function.INVERSE,
                MathExpr.Function.RREF,
                MathExpr.Function.EIGENVECTORS
            )
            else -> false
        }

        private fun renderBinary(
            op: MathExpr.Op,
            left: MathExpr,
            right: MathExpr,
            locals: Map<String, String>,
            leftRendered: String,
            rightRendered: String
        ): String = when (op) {
            MathExpr.Op.POWER -> {
                val isNegOne = (right is MathExpr.Unary && right.negative && right.value is MathExpr.Number && right.value.value == "1") ||
                    (right is MathExpr.Number && right.value == "-1")
                if (isMatrix(left, locals)) {
                    if (isNegOne) "Inverse($leftRendered)" else "MatrixPower($leftRendered,$rightRendered)"
                } else {
                    "($leftRendered^$rightRendered)"
                }
            }
            MathExpr.Op.MULTIPLY -> {
                if (isMatrix(left, locals) && isMatrix(right, locals)) "Dot($leftRendered,$rightRendered)"
                else "($leftRendered*$rightRendered)"
            }
            MathExpr.Op.PARALLEL -> {
                val res = "(($leftRendered*$rightRendered)/($leftRendered+$rightRendered))"
                require(res.length <= 65_536) { "Expression expansion limit exceeded" }
                res
            }
            else -> "($leftRendered${op.syntax}$rightRendered)"
        }

        fun renderOde(
            expr: MathExpr,
            depVar: String,
            indepVar: String,
            depCall: String,
            locals: Map<String, String>,
            depth: Int = 0
        ): String {
            require(--budget >= 0 && depth <= 128) { "Expression expansion limit exceeded" }
            val encodedIndep = symbol(indepVar)
            return when (expr) {
                is MathExpr.Derivative -> {
                    if (depVar !in locals && indepVar !in locals &&
                        expr.variable == indepVar && expr.body is MathExpr.Symbol && expr.body.name == depVar
                    ) {
                        if (expr.order == 1) "D($depCall,$encodedIndep)" else "D($depCall,{$encodedIndep,${expr.order}})"
                    } else {
                        val fallbackLocals = locals +
                            (if (indepVar in locals) emptyMap() else mapOf(indepVar to encodedIndep)) +
                            (if (depVar in locals) emptyMap() else mapOf(depVar to depCall))
                        render(expr, fallbackLocals, depth + 1)
                    }
                }
                is MathExpr.Symbol -> {
                    when {
                        expr.name in locals -> locals.getValue(expr.name)
                        expr.name == depVar -> depCall
                        expr.name == indepVar -> encodedIndep
                        bindings.values[expr.name] != null -> expand(SymbolKey(expr.name)) {
                            render(bindings.values.getValue(expr.name), emptyMap(), depth + 1)
                        }
                        else -> symbol(expr.name)
                    }
                }
                is MathExpr.Binary -> {
                    val l = renderOde(expr.left, depVar, indepVar, depCall, locals, depth + 1)
                    val r = renderOde(expr.right, depVar, indepVar, depCall, locals, depth + 1)
                    renderBinary(expr.op, expr.left, expr.right, locals, l, r)
                }
                is MathExpr.Unary -> {
                    if (expr.negative) "(-${renderOde(expr.value, depVar, indepVar, depCall, locals, depth + 1)})"
                    else "(+${renderOde(expr.value, depVar, indepVar, depCall, locals, depth + 1)})"
                }
                is MathExpr.Builtin -> {
                    val renderedArgs = expr.arguments.map { renderOde(it, depVar, indepVar, depCall, locals, depth + 1) }
                    "${expr.function.syntax}(${renderedArgs.joinToString(",")})"
                }
                is MathExpr.Call -> {
                    if (expr.function == depVar && expr.arguments.size == 1 &&
                        expr.arguments[0] is MathExpr.Symbol && (expr.arguments[0] as MathExpr.Symbol).name == indepVar
                    ) {
                        depCall
                    } else {
                        val renderedArgs = expr.arguments.map { renderOde(it, depVar, indepVar, depCall, locals, depth + 1) }
                        val definition = bindings.functions[expr.function]
                        if (definition != null && definition.params.size == renderedArgs.size) {
                            val inlinedLocals = definition.params.zip(renderedArgs).toMap()
                            val res = expand(SymbolKey(expr.function, SymbolKey.Kind.FUNCTION)) {
                                render(definition.body, inlinedLocals, depth + 1)
                            }
                            require(res.length <= 65_536) { "Expression expansion limit exceeded" }
                            res
                        } else {
                            when (expr.function) {
                                "Product" -> if (renderedArgs.size == 4 && expr.arguments[1] is MathExpr.Symbol) {
                                    val v = symbol((expr.arguments[1] as MathExpr.Symbol).name)
                                    val bodyRendered = renderOde(expr.arguments[0], depVar, indepVar, depCall, locals + ((expr.arguments[1] as MathExpr.Symbol).name to v), depth + 1)
                                    "Product($bodyRendered,{$v,${renderedArgs[2]},${renderedArgs[3]}})"
                                } else "Product(${renderedArgs.joinToString(",")})"
                                "mean" -> if (expr.arguments.size == 1 && (expr.arguments[0] is MathExpr.DiscreteSequence || expr.arguments[0] is MathExpr.Matrix)) {
                                    "N(Mean(${renderedArgs[0]}))"
                                } else {
                                    "N(Mean({${renderedArgs.joinToString(",")}}))"
                                }
                                "stdev" -> if (expr.arguments.size == 1 && (expr.arguments[0] is MathExpr.DiscreteSequence || expr.arguments[0] is MathExpr.Matrix)) {
                                    "N(StandardDeviation(${renderedArgs[0]}))"
                                } else {
                                    "N(StandardDeviation({${renderedArgs.joinToString(",")}}))"
                                }
                                "linreg" -> when (expr.arguments.size) {
                                    1 -> "Fit(${renderedArgs[0]},{1,x},x)"
                                    2 -> "Fit(Transpose({${renderedArgs[0]},${renderedArgs[1]}}),{1,x},x)"
                                    else -> "Fit({${renderedArgs.joinToString(",")}},{1,x},x)"
                                }
                                "polyreg" -> {
                                    val hasDeg = expr.arguments.size >= 2 && expr.arguments.last() is MathExpr.Number
                                    val deg = if (hasDeg) (expr.arguments.last() as MathExpr.Number).value.toIntOrNull() ?: 2 else 2
                                    require(deg in 0..20) { "Polynomial degree must be between 0 and 20" }
                                    val basis = (0..deg).joinToString(",", "{", "}") { if (it == 0) "1" else if (it == 1) "x" else "x^$it" }
                                    val dataArgs = if (hasDeg) renderedArgs.dropLast(1) else renderedArgs
                                    when (dataArgs.size) {
                                        1 -> "Fit(${dataArgs[0]},$basis,x)"
                                        2 -> "Fit(Transpose({${dataArgs[0]},${dataArgs[1]}}),$basis,x)"
                                        else -> "Fit({${dataArgs.joinToString(",")}},$basis,x)"
                                    }
                                }
                                else -> {
                                    val sym = function(expr.function)
                                    "$sym(${renderedArgs.joinToString(",")})"
                                }
                            }
                        }
                    }
                }
                else -> {
                    val fallbackLocals = locals +
                        (if (indepVar in locals) emptyMap() else mapOf(indepVar to encodedIndep)) +
                        (if (depVar in locals) emptyMap() else mapOf(depVar to depCall))
                    render(expr, fallbackLocals, depth + 1)
                }
            }
        }

        fun render(expr: MathExpr, locals: Map<String, String> = emptyMap(), depth: Int = 0): String {
            require(--budget >= 0 && depth <= 128) { "Expression expansion limit exceeded" }
            fun r(value: MathExpr, scope: Map<String, String> = locals): String = render(value, scope, depth + 1)
            return when (expr) {
                is MathExpr.Number -> formatNumber(expr.value)
                is MathExpr.Symbol -> locals[expr.name] ?: bindings.values[expr.name]?.let { value ->
                    expand(SymbolKey(expr.name)) { r(value, emptyMap()) }
                } ?: symbol(expr.name)
                is MathExpr.Constant -> when (expr) {
                    MathExpr.Constant.PI -> "Pi"; MathExpr.Constant.E -> "E"; MathExpr.Constant.INFINITY -> "Infinity"; MathExpr.Constant.I -> "I"
                }
                is MathExpr.Unary -> if (expr.negative) "(-${r(expr.value)})" else "(+${r(expr.value)})"
                is MathExpr.Binary -> renderBinary(expr.op, expr.left, expr.right, locals, r(expr.left), r(expr.right))
                is MathExpr.Phasor -> "(${r(expr.magnitude)}*Exp(I*(${r(expr.angleDegrees)})*Pi/180))"
                is MathExpr.Builtin -> expr.function.syntax + expr.arguments.joinToString(",", "(", ")") { r(it) }
                is MathExpr.Call -> {
                    val definition = bindings.functions[expr.function]
                    if (definition == null) {
                        when (expr.function) {
                            "Product" -> {
                                if (expr.arguments.size == 4 && expr.arguments[1] is MathExpr.Symbol) {
                                    val vName = (expr.arguments[1] as MathExpr.Symbol).name
                                    val v = symbol(vName)
                                    "Product(${r(expr.arguments[0], locals + (vName to v))}, {$v, ${r(expr.arguments[2])}, ${r(expr.arguments[3])}})"
                                } else {
                                    "Product(${expr.arguments.joinToString(",") { r(it) }})"
                                }
                            }
                            "fourier", "FourierTransform" -> {
                                val tName = if (expr.arguments.size >= 2 && expr.arguments[1] is MathExpr.Symbol) (expr.arguments[1] as MathExpr.Symbol).name else "t"
                                val wName = if (expr.arguments.size >= 3 && expr.arguments[2] is MathExpr.Symbol) (expr.arguments[2] as MathExpr.Symbol).name else "w"
                                val tVar = symbol(tName)
                                val wVar = symbol(wName)
                                "FourierTransform(${r(expr.arguments[0], locals + (tName to tVar))}, $tVar, $wVar)"
                            }
                            "mean" -> {
                                val args = expr.arguments.map { r(it) }
                                if (expr.arguments.size == 1 && (expr.arguments[0] is MathExpr.DiscreteSequence || expr.arguments[0] is MathExpr.Matrix)) {
                                    "N(Mean(${args[0]}))"
                                } else {
                                    "N(Mean({${args.joinToString(",")}}))"
                                }
                            }
                            "stdev" -> {
                                val args = expr.arguments.map { r(it) }
                                if (expr.arguments.size == 1 && (expr.arguments[0] is MathExpr.DiscreteSequence || expr.arguments[0] is MathExpr.Matrix)) {
                                    "N(StandardDeviation(${args[0]}))"
                                } else {
                                    "N(StandardDeviation({${args.joinToString(",")}}))"
                                }
                            }
                            "linreg" -> {
                                val args = expr.arguments.map { r(it) }
                                if (expr.arguments.size == 1) {
                                    "Fit(${args[0]},{1,x},x)"
                                } else if (expr.arguments.size == 2) {
                                    "Fit(Transpose({${args[0]},${args[1]}}),{1,x},x)"
                                } else {
                                    "Fit({${args.joinToString(",")}},{1,x},x)"
                                }
                            }
                            "polyreg" -> {
                                val hasDeg = expr.arguments.size >= 2 && expr.arguments.last() is MathExpr.Number
                                val deg = if (hasDeg) (expr.arguments.last() as MathExpr.Number).value.toIntOrNull() ?: 2 else 2
                                require(deg in 0..20) { "Polynomial degree must be between 0 and 20" }
                                val basis = (0..deg).joinToString(",", "{", "}") { if (it == 0) "1" else if (it == 1) "x" else "x^$it" }
                                val dataArgs = (if (hasDeg) expr.arguments.dropLast(1) else expr.arguments).map { r(it) }
                                if (dataArgs.size == 1) {
                                    "Fit(${dataArgs[0]},$basis,x)"
                                } else if (dataArgs.size == 2) {
                                    "Fit(Transpose({${dataArgs[0]},${dataArgs[1]}}),$basis,x)"
                                } else {
                                    "Fit({${dataArgs.joinToString(",")}},$basis,x)"
                                }
                            }
                            else -> function(expr.function) + expr.arguments.joinToString(",", "(", ")") { r(it) }
                        }
                    } else {
                        val args = expr.arguments.map { r(it) }
                        require(args.size == definition.params.size) { "${expr.function} expects ${definition.params.size} arguments" }
                        expand(SymbolKey(expr.function, SymbolKey.Kind.FUNCTION)) {
                            r(definition.body, definition.params.zip(args).toMap())
                        }
                    }
                }
                is MathExpr.Integral -> {
                    val v = symbol(expr.variable)
                    val body = r(expr.body, locals + (expr.variable to v))
                    if (expr.lower == null) "Integrate($body,$v)" else "Integrate($body,{$v,${r(expr.lower)},${r(requireNotNull(expr.upper))}})"
                }
                is MathExpr.Derivative -> {
                    val v = symbol(expr.variable)
                    val body = r(expr.body, locals + (expr.variable to v))
                    if (expr.order == 1) "D($body,$v)" else "D($body,{$v,${expr.order}})"
                }
                is MathExpr.Sum -> {
                    val v = symbol(expr.variable)
                    "Sum(${r(expr.body, locals + (expr.variable to v))},{$v,${r(expr.lower)},${r(expr.upper)}})"
                }
                is MathExpr.Limit -> {
                    val v = symbol(expr.variable)
                    "Limit(${r(expr.body, locals + (expr.variable to v))},$v->${r(expr.toward)})"
                }
                is MathExpr.Matrix -> expr.rows.joinToString(",", "{", "}") { row -> row.joinToString(",", "{", "}") { r(it) } }
                is MathExpr.LaplaceTransform -> {
                    val t = symbol(expr.timeVar)
                    val s = symbol(expr.freqVar)
                    "LaplaceTransform(${r(expr.expr, locals + (expr.timeVar to t))},$t,$s)"
                }
                is MathExpr.InverseLaplaceTransform -> {
                    val s = symbol(expr.freqVar)
                    val t = symbol(expr.timeVar)
                    "InverseLaplaceTransform(${r(expr.expr, locals + (expr.freqVar to s))},$s,$t)"
                }
                is MathExpr.ZTransform -> {
                    val n = symbol(expr.discreteVar)
                    val z = symbol(expr.zVar)
                    "ZTransform(${r(expr.expr, locals + (expr.discreteVar to n))},$n,$z)"
                }
                is MathExpr.InverseZTransform -> {
                    val z = symbol(expr.zVar)
                    val n = symbol(expr.discreteVar)
                    "InverseZTransform(${r(expr.expr, locals + (expr.zVar to z))},$z,$n)"
                }
                is MathExpr.Gradient -> {
                    val scope = locals + expr.coords.associateWith(::symbol)
                    val coordsList = expr.coords.joinToString(",", "{", "}") { symbol(it) }
                    "Grad(${r(expr.scalarField, scope)},$coordsList)"
                }
                is MathExpr.Divergence -> {
                    val scope = locals + expr.coords.associateWith(::symbol)
                    val coordsList = expr.coords.joinToString(",", "{", "}") { symbol(it) }
                    "Div(Flatten(${r(expr.vectorField, scope)}),$coordsList)"
                }
                is MathExpr.Curl -> {
                    val scope = locals + expr.coords.associateWith(::symbol)
                    val coordsList = expr.coords.joinToString(",", "{", "}") { symbol(it) }
                    "Curl(Flatten(${r(expr.vectorField, scope)}),$coordsList)"
                }
                is MathExpr.TaylorSeries -> {
                    val v = symbol(expr.variable)
                    "Normal(Series(${r(expr.body, locals + (expr.variable to v))},{$v,${r(expr.center)},${expr.order}}))"
                }
                is MathExpr.Relational -> "(${r(expr.left)}${expr.op.syntax}${r(expr.right)})"
                is MathExpr.Otherwise -> "True"
                is MathExpr.Piecewise -> {
                    val branchList = expr.branches.joinToString(",", "{", "}") { "{${r(it.value)},${r(it.condition)}}" }
                    "Piecewise($branchList,${r(expr.defaultExpr)})"
                }
                is MathExpr.DiscreteSequence -> expr.elements.joinToString(",", "{", "}") { r(it) }
                is MathExpr.IndexedSequence -> {
                    val target = locals[expr.name] ?: bindings.values[expr.name]?.let { expand(SymbolKey(expr.name)) { r(it, emptyMap()) } } ?: symbol(expr.name)
                    "($target)[[${r(expr.index)}]]"
                }
                is MathExpr.DiscreteConvolution -> {
                    val x = r(expr.left)
                    val h = r(expr.right)
                    "Table(Sum(If(inkn-inkk+1>=1 && inkn-inkk+1<=Length($h) && inkk>=1 && inkk<=Length($x), ($x)[[inkk]]*($h)[[inkn-inkk+1]], 0), {inkk, 1, Length($x)}), {inkn, 1, Length($x)+Length($h)-1})"
                }
                is MathExpr.CircularConvolution -> {
                    val x = r(expr.left)
                    val h = r(expr.right)
                    val out = if (expr.length != null) {
                        val nLen = r(expr.length)
                        "With({inklen=$nLen}, Table(Sum(Sum(($x)[[inkm]], {inkm, Mod(inkk-1, inklen)+1, Length($x), inklen}) * Sum(($h)[[inkm]], {inkm, Mod(inkn-inkk, inklen)+1, Length($h), inklen}), {inkk, 1, inklen}), {inkn, 1, inklen}))"
                    } else {
                        "With({inklen=Max(Length($x), Length($h))}, Table(Sum(If(Mod(inkk-1, inklen)+1 <= Length($x), ($x)[[Mod(inkk-1, inklen)+1]], 0) * If(Mod(inkn-inkk, inklen)+1 <= Length($h), ($h)[[Mod(inkn-inkk, inklen)+1]], 0), {inkk, 1, inklen}), {inkn, 1, inklen}))"
                    }
                    require(out.length <= 65_536) { "Expression expansion limit exceeded" }
                    out
                }
                is MathExpr.DiscreteFourierTransform -> {
                    val x = r(expr.expr)
                    if (expr.inverse) {
                        "Table((1/Length($x)) * Sum(($x)[[inkk]] * Exp(I*2*Pi*(inkk-1)*(inkn-1)/Length($x)), {inkk, 1, Length($x)}), {inkn, 1, Length($x)})"
                    } else {
                        "Table(Sum(($x)[[inkn]] * Exp(-I*2*Pi*(inkk-1)*(inkn-1)/Length($x)), {inkn, 1, Length($x)}), {inkk, 1, Length($x)})"
                    }
                }
            }
        }
    }
}
