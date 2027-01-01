package com.axioloom.app.domain.parser

import com.axioloom.app.domain.model.EngineeringConstants

/**
 * Normalizes raw/handwritten LaTeX into canonical tokens prior to lexing and recursive-descent parsing.
 */
internal object LatexNormalizer {
    fun normalize(rawLatex: String): String {
        var clean = rawLatex.trim()
        if (clean.startsWith("$$") && clean.endsWith("$$") && clean.length >= 4) clean = clean.substring(2, clean.length - 2)
        else if (clean.startsWith('$') && clean.endsWith('$') && clean.length >= 2) clean = clean.substring(1, clean.length - 1)
        clean = EngineeringConstants.expandSiSuffixes(clean)
        clean = clean.replace(LEFT_RIGHT_DOT_REGEX, "")
            .replace(LIMITS_SPACE_REGEX, " ")
            .replace(PRIME_GROUP_REGEX) { "'".repeat(PRIME_COUNT_REGEX.findAll(it.groupValues[1]).count()) }
            .replace(PRIME_REGEX, "'")
            .replace(TEX_QUAD_REGEX, " ")
            .replace(TEX_FORMATTING_REGEX, "")
            .replace(ESCAPED_LBRACE_REGEX, "{")
            .replace(ESCAPED_RBRACE_REGEX, "}")
            .replace("\\ast", " \\ast ")
            .replace("\\star", " \\ast ")
            .replace(PUNCTUATION_SPACING_REGEX, " ")
            .replace(BACKSLASH_SPACE_REGEX, " ")
            .replace(LE_REGEX, "<=")
            .replace(GE_REGEX, ">=")
            .replace(NEQ_REGEX, "!=")
            .replace(OTHERWISE_REGEX, "\\otherwise ")
            .replace(IF_REGEX, " ")
            .replace(PARALLEL_WORD_REGEX, " || ")
            .replace(PARALLEL_BARS_REGEX, " || ")
            .replace(PARTIAL_REGEX, "d")
            .replace(DELTA_DIFF_QUOTIENT_REGEX) { match ->
                "\\frac{d ${match.groupValues[1]}}{d ${match.groupValues[2]}}"
            }
            .replace(DELTA_DIFF_OPERATOR_REGEX) { match ->
                "\\frac{d}{d ${match.groupValues[1]}}"
            }
            .replace(PM_REGEX, "+")
            .replace(MP_REGEX, "-")
            .replace(EQUIV_REGEX, "==")
            .replace(PROPTO_REGEX, "==")
            .replace(LEFTARROW_REGEX, "->")
            .replace(IINT_REGEX, "\\int ")
            .replace(IIINT_REGEX, "\\int ")
            .replace(OINT_REGEX, "\\int ")
            .replace(FOURIER_REGEX, "\\fourier ")
        clean = replaceBalancedCall(clean, DEG_HEAD_REGEX) { "(($it) * \\pi / 180)" }
        clean = replaceBalancedCall(clean, RAD_HEAD_REGEX) { "($it)" }
        clean = clean.replace(MATHRM_D_REGEX, "d ")
        clean = clean.replace(FONT_WRAPPERS_REGEX) { m ->
            val inner = m.groupValues[1]
            val nextIdx = m.range.last + 1
            val nextChar = if (nextIdx < clean.length) clean[nextIdx] else null
            if (nextChar != null && (nextChar.isLetter() || nextChar == '\\')) "$inner " else inner
        }
        return clean
            .replace(ILAPLACE_REGEX) { "\\ilaplace " }
            .replace(IZTRANS_REGEX) { "\\iztrans " }
            .replace(LAPLACE_REGEX) { "\\laplace " }
            .replace(ZTRANS_REGEX) { "\\ztrans " }
            .replace(OPERATOR_NAME_REGEX) {
                "\\" + (if (it.groupValues[1] == "div") "divergence" else it.groupValues[1]) + " "
            }
            .trim()
    }

    private fun replaceBalancedCall(input: String, head: Regex, transform: (String) -> String): String {
        val sb = StringBuilder()
        var cursor = 0
        while (cursor < input.length) {
            val match = head.find(input, cursor) ?: break
            val openIdx = match.range.last
            var depth = 1
            var i = openIdx + 1
            while (i < input.length && depth > 0) {
                when (input[i]) {
                    '(' -> depth++
                    ')' -> depth--
                }
                i++
            }
            if (depth != 0) {
                sb.append(input, cursor, match.range.last + 1)
                cursor = match.range.last + 1
            } else {
                val inner = input.substring(openIdx + 1, i - 1)
                sb.append(input, cursor, match.range.first)
                sb.append(transform(inner))
                cursor = i
            }
        }
        sb.append(input, cursor, input.length)
        return sb.toString()
    }

    private val LEFT_RIGHT_DOT_REGEX = Regex("""\\(?:left|right)\s*\.""")
    private val LIMITS_SPACE_REGEX = Regex("""\\(?:limits|space)(?![A-Za-z])""")
    private val PRIME_GROUP_REGEX = Regex("""\^\s*\{\s*((?:\\prime\s*)+)\}""")
    private val PRIME_COUNT_REGEX = Regex("""\\prime""")
    private val PRIME_REGEX = Regex("""(?:\^\s*)?\\prime\b""")
    private val BACKSLASH_SPACE_REGEX = Regex("""(?<!\\)\\ """)
    private val TEX_QUAD_REGEX = Regex("""(?<!\\)\\q?quad(?![A-Za-z])""")
    private val TEX_FORMATTING_REGEX = Regex("""(?<!\\)\\(?:left|right)(?![A-Za-z])""")
    private val ESCAPED_LBRACE_REGEX = Regex("""(?<!\\)\\\{""")
    private val ESCAPED_RBRACE_REGEX = Regex("""(?<!\\)\\\}""")
    private val PUNCTUATION_SPACING_REGEX = Regex("""(?<!\\)\\[,;:!]""")
    private val LE_REGEX = Regex("""(?<!\\)\\(?:le|leq)(?![a-zA-Z])""")
    private val GE_REGEX = Regex("""(?<!\\)\\(?:ge|geq)(?![a-zA-Z])""")
    private val NEQ_REGEX = Regex("""(?<!\\)\\neq(?![a-zA-Z])""")
    private val OTHERWISE_REGEX = Regex("""(?<!\\)\\text\s*\{\s*otherwise\s*\}|\botherwise\b""")
    private val IF_REGEX = Regex("""(?<!\\)\\text\s*\{\s*if\s*\}|\bif\b""")
    private val PARALLEL_WORD_REGEX = Regex("""(?<!\\)\\parallel(?![a-zA-Z])""")
    private val PARALLEL_BARS_REGEX = Regex("""\\\|""")
    private val PARTIAL_REGEX = Regex("""(?<!\\)\\partial\b""")
    private val DELTA_DIFF_QUOTIENT_REGEX = Regex("""(?<!\\)\\frac\s*\{\s*\\(?:delta|Delta)\s*([A-Za-z]+)\s*\}\s*\{\s*\\(?:delta|Delta)\s*([A-Za-z]+)\s*\}""")
    private val DELTA_DIFF_OPERATOR_REGEX = Regex("""(?<!\\)\\frac\s*\{\s*\\(?:delta|Delta)\s*\}\s*\{\s*\\(?:delta|Delta)\s*([A-Za-z]+)\s*\}""")
    private val PM_REGEX = Regex("""(?<!\\)\\pm\b""")
    private val MP_REGEX = Regex("""(?<!\\)\\mp\b""")
    private val EQUIV_REGEX = Regex("""(?<!\\)\\equiv\b""")
    private val PROPTO_REGEX = Regex("""(?<!\\)\\propto\b""")
    private val LEFTARROW_REGEX = Regex("""(?<!\\)\\leftarrow\b""")
    private val IINT_REGEX = Regex("""(?<!\\)\\iint\b""")
    private val IIINT_REGEX = Regex("""(?<!\\)\\iiint\b""")
    private val OINT_REGEX = Regex("""(?<!\\)\\oint\b""")
    private val FOURIER_REGEX = Regex("""(?<!\\)\\mathcal\s*(?:\{\s*F\s*\}|F\b)""")
    private val DEG_HEAD_REGEX = Regex("""(?<!\\)\\operatorname\s*\{\s*deg\s*\}\s*\(""")
    private val RAD_HEAD_REGEX = Regex("""(?<!\\)\\operatorname\s*\{\s*rad\s*\}\s*\(""")
    private val FONT_WRAPPERS_REGEX = Regex("""(?<!\\)\\(?:vec|mathbf|boldsymbol|mathrm|text)\s*\{([^\\\}]+)\}""")
    private val MATHRM_D_REGEX = Regex("""(?<!\\)\\mathrm\s*\{\s*d\s*\}""")
    private val ILAPLACE_REGEX = Regex("""(?<!\\)\\mathcal\s*(?:\{\s*L\s*\^\s*(?:\{\s*-1\s*\}|-1)\s*\}|(?:\{\s*L\s*\}|L\b)\s*\^\s*(?:\{\s*-1\s*\}|-1))""")
    private val IZTRANS_REGEX = Regex("""(?<!\\)\\mathcal\s*(?:\{\s*Z\s*\^\s*(?:\{\s*-1\s*\}|-1)\s*\}|(?:\{\s*Z\s*\}|Z\b)\s*\^\s*(?:\{\s*-1\s*\}|-1))""")
    private val LAPLACE_REGEX = Regex("""(?<!\\)\\mathcal\s*(?:\{\s*L\s*\}|L\b)(?!\s*\^)""")
    private val ZTRANS_REGEX = Regex("""(?<!\\)\\mathcal\s*(?:\{\s*Z\s*\}|Z\b)(?!\s*\^)""")
    private val OPERATOR_NAME_REGEX = Regex("""(?<!\\)\\operatorname\s*\{\s*(sin|cos|tan|arcsin|arccos|arctan|asin|acos|atan|sinh|cosh|tanh|ln|log|exp|sqrt|abs|factorial|det|transpose|inverse|eigenvalues|eig|eigenvectors|tr|trace|rank|rref|Re|re|Im|im|conj|conjugate|arg|laplace|ilaplace|ztrans|iztrans|fourier|prod|lim|sum|grad|div|curl|step|unitstep|delta|dirac|diracdelta|taylor|series|conv|cconv|dft|idft|linreg|polyreg|mean|stdev)\s*\}""")
}
