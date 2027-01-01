package com.axioloom.app.domain.model

/**
 * Engineering SI multipliers and standard physical constants library.
 * Allows electronics & signals calculations using standard engineering prefixes
 * (e.g., 4.7k, 10u, 2.4G) without manual scientific notation.
 */
object EngineeringConstants {

    /**
     * Replaces engineering SI prefixes attached to numbers with their mathematical power-of-10 multipliers.
     * Handles both raw text and LaTeX notation (e.g., 4.7\text{k}\Omega, 10\mu\text{F}, 2.4\text{G}\text{Hz}).
     */
    fun expandSiSuffixes(latex: String): String {
        var clean = latex
        val guard = """(?<![0-9a-zA-Z_\^\.])(?<![eE]\+)(?<![eE]-)(?<!_\{)(?<!\^\{)"""
        // 1. Expand compound wrapped prefix+unit tokens first (e.g., 10\text{kHz}, 100\text{nF}, 4.7\text{k}\Omega)
        val unitGroup = """(?:Hz|hz|F|H|s|sec|V|v|A|a|W|w|m|Ohm|ohm|\\Omega)"""
        clean = clean.replace(Regex("""$guard([0-9]+(?:\.[0-9]+)?)\s*\\(?:text|mathrm)\s*\{\s*G\s*$unitGroup\s*\}""")) { "(${it.groupValues[1]} * 10^9)" }
            .replace(Regex("""$guard([0-9]+(?:\.[0-9]+)?)\s*\\(?:text|mathrm)\s*\{\s*M\s*$unitGroup\s*\}""")) { "(${it.groupValues[1]} * 10^6)" }
            .replace(Regex("""$guard([0-9]+(?:\.[0-9]+)?)\s*\\(?:text|mathrm)\s*\{\s*k\s*$unitGroup\s*\}""")) { "(${it.groupValues[1]} * 10^3)" }
            .replace(Regex("""$guard([0-9]+(?:\.[0-9]+)?)\s*\\(?:text|mathrm)\s*\{\s*m\s*$unitGroup\s*\}""")) { "(${it.groupValues[1]} * 10^-3)" }
            .replace(Regex("""$guard([0-9]+(?:\.[0-9]+)?)\s*\\(?:text|mathrm)\s*\{\s*u\s*$unitGroup\s*\}""")) { "(${it.groupValues[1]} * 10^-6)" }
            .replace(Regex("""$guard([0-9]+(?:\.[0-9]+)?)\s*\\(?:text|mathrm)\s*\{\s*n\s*$unitGroup\s*\}""")) { "(${it.groupValues[1]} * 10^-9)" }
            .replace(Regex("""$guard([0-9]+(?:\.[0-9]+)?)\s*\\(?:text|mathrm)\s*\{\s*p\s*$unitGroup\s*\}""")) { "(${it.groupValues[1]} * 10^-12)" }

        // 1b. Expand bare prefix+unit tokens (e.g., 4.7k\Omega, 10kHz, 100nF, 2.4GHz, 5mV)
        val bareUnit = """(?:Hz|hz|F|H|V|A|W|Ohm|ohm|\\Omega)(?![a-zA-Z])"""
        clean = clean.replace(Regex("""$guard([0-9]+(?:\.[0-9]+)?)G$bareUnit""")) { "(${it.groupValues[1]} * 10^9)" }
            .replace(Regex("""$guard([0-9]+(?:\.[0-9]+)?)M$bareUnit""")) { "(${it.groupValues[1]} * 10^6)" }
            .replace(Regex("""$guard([0-9]+(?:\.[0-9]+)?)k$bareUnit""")) { "(${it.groupValues[1]} * 10^3)" }
            .replace(Regex("""$guard([0-9]+(?:\.[0-9]+)?)m$bareUnit""")) { "(${it.groupValues[1]} * 10^-3)" }
            .replace(Regex("""$guard([0-9]+(?:\.[0-9]+)?)u$bareUnit""")) { "(${it.groupValues[1]} * 10^-6)" }
            .replace(Regex("""$guard([0-9]+(?:\.[0-9]+)?)n$bareUnit""")) { "(${it.groupValues[1]} * 10^-9)" }
            .replace(Regex("""$guard([0-9]+(?:\.[0-9]+)?)p$bareUnit""")) { "(${it.groupValues[1]} * 10^-12)" }

        // 2. Expand \mu BEFORE stripping \text{m} / units
        clean = clean.replace(Regex("""$guard([0-9]+(?:\.[0-9]+)?)\s*\\mu\b""")) { "(${it.groupValues[1]} * 10^-6)" }

        // 3. Expand \text{...} or \mathrm{...} wrapped prefixes
        clean = clean.replace(Regex("""$guard([0-9]+(?:\.[0-9]+)?)\s*\\(?:text|mathrm)\s*\{\s*G\s*\}""")) { "(${it.groupValues[1]} * 10^9)" }
            .replace(Regex("""$guard([0-9]+(?:\.[0-9]+)?)\s*\\(?:text|mathrm)\s*\{\s*M\s*\}""")) { "(${it.groupValues[1]} * 10^6)" }
            .replace(Regex("""$guard([0-9]+(?:\.[0-9]+)?)\s*\\(?:text|mathrm)\s*\{\s*k\s*\}""")) { "(${it.groupValues[1]} * 10^3)" }
            .replace(Regex("""$guard([0-9]+(?:\.[0-9]+)?)\s*\\(?:text|mathrm)\s*\{\s*m\s*\}""")) { "(${it.groupValues[1]} * 10^-3)" }
            .replace(Regex("""$guard([0-9]+(?:\.[0-9]+)?)\s*\\(?:text|mathrm)\s*\{\s*u\s*\}""")) { "(${it.groupValues[1]} * 10^-6)" }
            .replace(Regex("""$guard([0-9]+(?:\.[0-9]+)?)\s*\\(?:text|mathrm)\s*\{\s*n\s*\}""")) { "(${it.groupValues[1]} * 10^-9)" }
            .replace(Regex("""$guard([0-9]+(?:\.[0-9]+)?)\s*\\(?:text|mathrm)\s*\{\s*p\s*\}""")) { "(${it.groupValues[1]} * 10^-12)" }
            // 4. Bare SI characters immediately adjacent to standalone numbers (preserving -10k, 10k-5k, \frac{10k}{2}, avoiding e-3m, x^2m, 2k\pi, x_{2k})
            .replace(Regex("""$guard([0-9]+(?:\.[0-9]+)?)G(?![a-zA-Z0-9_\(\^\\!])""")) { "(${it.groupValues[1]} * 10^9)" }
            .replace(Regex("""$guard([0-9]+(?:\.[0-9]+)?)M(?![a-zA-Z0-9_\(\^\\!])""")) { "(${it.groupValues[1]} * 10^6)" }
            .replace(Regex("""$guard([0-9]+(?:\.[0-9]+)?)k(?![a-zA-Z0-9_\(\^\\!])""")) { "(${it.groupValues[1]} * 10^3)" }
            .replace(Regex("""$guard([0-9]+(?:\.[0-9]+)?)m(?![a-zA-Z0-9_\(\^\\!])""")) { "(${it.groupValues[1]} * 10^-3)" }
            .replace(Regex("""$guard([0-9]+(?:\.[0-9]+)?)u(?![a-zA-Z0-9_\(\^\\!])""")) { "(${it.groupValues[1]} * 10^-6)" }
            .replace(Regex("""$guard([0-9]+(?:\.[0-9]+)?)n(?![a-zA-Z0-9_\(\^\\!])""")) { "(${it.groupValues[1]} * 10^-9)" }
            .replace(Regex("""$guard([0-9]+(?:\.[0-9]+)?)p(?![a-zA-Z0-9_\(\^\\!])""")) { "(${it.groupValues[1]} * 10^-12)" }

        // 5. Strip trailing unit tokens only when preceded by a number or expanded multiplier closing ')'
        clean = clean.replace(Regex("""(?<=[0-9\)])\s*\\(?:text|mathrm)\s*\{\s*(?:Hz|hz|F|H|s|sec|V|v|A|a|W|w|m|Ohm|ohm|\\Omega)\s*\}"""), "")
            .replace(Regex("""(?<=[0-9\)])\s*(?:Hz|hz|\\Omega)(?![a-zA-Z])"""), "")

        return clean
    }

    /**
     * Standard physics and electronics constants formatted as typed AST nodes.
     * Can be injected directly into ReactiveSymbolGraph and BindingSnapshot.
     */
    fun getPhysicalConstantsBindings(): Map<String, MathExpr> = mapOf(
        "k_B" to MathExpr.Number("1.380649e-23"),        // Boltzmann constant (J/K)
        "q_e" to MathExpr.Number("1.602176634e-19"),      // Elementary charge (C)
        "c_0" to MathExpr.Number("299792458"),            // Speed of light in vacuum (m/s)
        "eps_0" to MathExpr.Number("8.8541878128e-12"),   // Vacuum permittivity (F/m)
        "mu_0" to MathExpr.Number("1.25663706212e-6"),    // Vacuum permeability (H/m)
        "h_0" to MathExpr.Number("6.62607015e-34"),       // Planck constant (J*s)
        "hbar" to MathExpr.Number("1.054571817e-34"),     // Reduced Planck constant (J*s)
        "g_0" to MathExpr.Number("9.80665")              // Standard gravity (m/s^2)
    )
}
