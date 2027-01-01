package com.axioloom.app.domain.model

import kotlin.math.abs

/**
 * Normalized representation of a 1st- or 2nd-order constant-coefficient homogeneous linear ODE:
 * `a * y'' + b * y' + c * y = 0` (with optional numeric initial conditions `y(t0) = y0`, `y'(t0) = v0`).
 */
data class LinearHomogeneousOde(
    val depVar: String,
    val indepVar: String,
    val a: Double,
    val b: Double,
    val c: Double,
    val t0: Double,
    val y0: Double,
    val v0: Double,
    val hasIc0: Boolean,
    val hasIc1: Boolean,
    val hasIcPair: Boolean
) {
    val isSecondOrder: Boolean get() = abs(a) > 1e-12
    val isFirstOrder: Boolean get() = !isSecondOrder && abs(b) > 1e-12
}

object LinearOdeParser {
    fun evalConstant(expr: MathExpr): Double? = when (expr) {
        is MathExpr.Number -> expr.value.toDoubleOrNull()?.takeIf { it.isFinite() }
        is MathExpr.Unary -> evalConstant(expr.value)?.let { if (expr.negative) -it else it }
        is MathExpr.Binary -> {
            val l = evalConstant(expr.left)
            val r = evalConstant(expr.right)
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

    fun parse(
        ode: MathIntent.OdeSolve,
        fallbackY0: Double = 1.0,
        fallbackV0: Double = 0.0
    ): LinearHomogeneousOde? {
        val dep = ode.dependentVar
        val indep = ode.independentVar
        val coeffs = doubleArrayOf(0.0, 0.0, 0.0) // [c (order 0), b (order 1), a (order 2)]
        fun collect(expr: MathExpr, sign: Double): Boolean = when (expr) {
            is MathExpr.Number -> expr.value.toDoubleOrNull() == 0.0
            is MathExpr.Unary -> collect(expr.value, if (expr.negative) -sign else sign)
            is MathExpr.Binary -> when (expr.op) {
                MathExpr.Op.ADD -> collect(expr.left, sign) && collect(expr.right, sign)
                MathExpr.Op.SUBTRACT -> collect(expr.left, sign) && collect(expr.right, -sign)
                MathExpr.Op.MULTIPLY -> {
                    val lv = evalConstant(expr.left)
                    val rv = evalConstant(expr.right)
                    when {
                        lv != null -> collect(expr.right, sign * lv)
                        rv != null -> collect(expr.left, sign * rv)
                        else -> false
                    }
                }
                else -> false
            }
            is MathExpr.Symbol -> if (expr.name == dep) { coeffs[0] += sign; true } else false
            is MathExpr.Derivative -> {
                val bodySym = expr.body as? MathExpr.Symbol
                if (expr.variable == indep && bodySym?.name == dep && expr.order in 1..2) {
                    coeffs[expr.order] += sign
                    true
                } else false
            }
            else -> false
        }
        if (!collect(ode.lhs, 1.0) || !collect(ode.rhs, -1.0)) return null
        if (abs(coeffs[2]) <= 1e-12 && abs(coeffs[1]) <= 1e-12) return null

        val ic0 = ode.initialConditions.firstOrNull { it.order == 0 }
        val ic1 = ode.initialConditions.firstOrNull { it.order == 1 }
        val t0Val = ic0?.let { evalConstant(it.at) }
        val y0Val = ic0?.let { evalConstant(it.value) }
        val t1Val = ic1?.let { evalConstant(it.at) }
        val v0Val = ic1?.let { evalConstant(it.value) }
        val hasIc0 = t0Val != null && y0Val != null
        val hasIc1 = t1Val != null && v0Val != null
        val hasIcPair = ode.initialConditions.size == 2 && hasIc0 && hasIc1 && abs(t0Val!! - t1Val!!) < 1e-12

        val t0 = t0Val ?: 0.0
        val y0 = y0Val ?: fallbackY0
        val v0 = v0Val ?: fallbackV0
        if (!t0.isFinite() || !y0.isFinite() || !v0.isFinite()) return null

        return LinearHomogeneousOde(
            depVar = dep,
            indepVar = indep,
            a = coeffs[2],
            b = coeffs[1],
            c = coeffs[0],
            t0 = t0,
            y0 = y0,
            v0 = v0,
            hasIc0 = hasIc0,
            hasIc1 = hasIc1,
            hasIcPair = hasIcPair
        )
    }
}
