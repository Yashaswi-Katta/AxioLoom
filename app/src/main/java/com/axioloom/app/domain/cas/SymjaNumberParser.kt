package com.axioloom.app.domain.cas

/**
 * Shared parser/formatter for Symja numeric literals (including `*10^n`, `*10**n`, and `*^n`).
 */
internal object SymjaNumberParser {
    private val TEN_CARET_REGEX = Regex("""\*10\^(?:\(([+-]?\d+)\)|([+-]?\d+))""")
    private val TEN_POW_REGEX = Regex("""\*10\*\*(?:\(([+-]?\d+)\)|([+-]?\d+))""")
    private val STAR_CARET_REGEX = Regex("""\*\^(?:\(([+-]?\d+)\)|([+-]?\d+))""")
    private val SCI_NOTATION_REGEX = Regex("""[eE]([+-]?[0-9]+)""")

    fun parseDouble(raw: String): Double? {
        val cleaned = raw.trim()
            .replace(TEN_CARET_REGEX) { m -> "e${m.groupValues[1]}${m.groupValues[2]}" }
            .replace(TEN_POW_REGEX) { m -> "e${m.groupValues[1]}${m.groupValues[2]}" }
            .replace(STAR_CARET_REGEX) { m -> "e${m.groupValues[1]}${m.groupValues[2]}" }
        return cleaned.toDoubleOrNull()?.takeIf { it.isFinite() }
    }

    fun Double.toSymjaLiteral(): String = toString().replace(SCI_NOTATION_REGEX, "*^$1")
}
