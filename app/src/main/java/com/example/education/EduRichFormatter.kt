package com.example.education

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/**
 * Pure Kotlin educational math, physics, and chemistry formatter.
 *
 * Converts raw LaTeX (`\frac`, `\sqrt`, `\sum`, `\int`, Greek letters, `\ce{...}`),
 * inline `$...$` / `\(...\)`, superscripts (`x^2`, `e^{i\pi}`), subscripts (`H_2O`, `a_{n}`),
 * and bare chemical formulas (`H2O`, `CO2`, `H2SO4`, `C6H12O6`, `Ca(OH)2`, `Fe2O3`, `SO4^2-`)
 * into textbook-grade Unicode & Compose `AnnotatedString` output using true BaselineShift spans.
 */
object EduRichFormatter {

    enum class FormulaKind(val labelEn: String, val labelAr: String) {
        MATH("Math", "رياضيات"),
        CHEMISTRY("Chemistry", "كيمياء"),
        PHYSICS("Physics", "فيزياء")
    }

    sealed interface FormulaPart {
        data class Text(val value: String) : FormulaPart
        data class Fraction(val numerator: String, val denominator: String) : FormulaPart
    }

    private val LATEX_SYMBOLS: List<Pair<String, String>> = listOf(
        // Arrows & reactions (longer tokens first)
        "\\rightleftharpoons" to "⇌",
        "\\leftrightarrow" to "↔",
        "\\Leftrightarrow" to "⇔",
        "\\longrightarrow" to "⟶",
        "\\longleftarrow" to "⟵",
        "\\Rightarrow" to "⇒",
        "\\Leftarrow" to "⇐",
        "\\rightarrow" to "→",
        "\\leftarrow" to "←",
        "\\uparrow" to "↑",
        "\\downarrow" to "↓",
        "\\to" to "→",
        // Relations & operators
        "\\approx" to "≈",
        "\\equiv" to "≡",
        "\\propto" to "∝",
        "\\notin" to "∉",
        "\\subseteq" to "⊆",
        "\\supseteq" to "⊇",
        "\\subset" to "⊂",
        "\\supset" to "⊃",
        "\\times" to "×",
        "\\cdot" to "·",
        "\\div" to "÷",
        "\\neq" to "≠",
        "\\leq" to "≤",
        "\\geq" to "≥",
        "\\le" to "≤",
        "\\ge" to "≥",
        "\\pm" to "±",
        "\\mp" to "∓",
        "\\infty" to "∞",
        "\\partial" to "∂",
        "\\nabla" to "∇",
        "\\int" to "∫",
        "\\iint" to "∬",
        "\\oint" to "∮",
        "\\sum" to "∑",
        "\\prod" to "∏",
        "\\forall" to "∀",
        "\\exists" to "∃",
        "\\in" to "∈",
        "\\cup" to "∪",
        "\\cap" to "∩",
        "\\emptyset" to "∅",
        "\\perp" to "⊥",
        "\\parallel" to "∥",
        "\\angle" to "∠",
        "\\triangle" to "△",
        "\\degree" to "°",
        "\\circ" to "°",
        "\\hbar" to "ℏ",
        "\\cdots" to "⋯",
        "\\ldots" to "…",
        "\\therefore" to "∴",
        "\\because" to "∵",
        "\\sin" to "sin",
        "\\cos" to "cos",
        "\\tan" to "tan",
        "\\log" to "log",
        "\\ln" to "ln",
        "\\lim" to "lim",
        "\\max" to "max",
        "\\min" to "min",
        // Greek uppercase
        "\\Alpha" to "Α",
        "\\Beta" to "Β",
        "\\Gamma" to "Γ",
        "\\Delta" to "Δ",
        "\\Theta" to "Θ",
        "\\Lambda" to "Λ",
        "\\Xi" to "Ξ",
        "\\Pi" to "Π",
        "\\Sigma" to "Σ",
        "\\Phi" to "Φ",
        "\\Psi" to "Ψ",
        "\\Omega" to "Ω",
        // Greek lowercase
        "\\alpha" to "α",
        "\\beta" to "β",
        "\\gamma" to "γ",
        "\\delta" to "δ",
        "\\varepsilon" to "ε",
        "\\epsilon" to "ε",
        "\\zeta" to "ζ",
        "\\eta" to "η",
        "\\vartheta" to "θ",
        "\\theta" to "θ",
        "\\iota" to "ι",
        "\\kappa" to "κ",
        "\\lambda" to "λ",
        "\\mu" to "μ",
        "\\nu" to "ν",
        "\\xi" to "ξ",
        "\\pi" to "π",
        "\\rho" to "ρ",
        "\\sigma" to "σ",
        "\\tau" to "τ",
        "\\upsilon" to "υ",
        "\\varphi" to "φ",
        "\\phi" to "φ",
        "\\chi" to "χ",
        "\\psi" to "ψ",
        "\\omega" to "ω"
    )

    private val SUBSCRIPT_MAP = mapOf(
        '0' to '₀', '1' to '₁', '2' to '₂', '3' to '₃', '4' to '₄',
        '5' to '₅', '6' to '₆', '7' to '₇', '8' to '₈', '9' to '₉',
        '+' to '₊', '-' to '₋', '=' to '₌', '(' to '₍', ')' to '₎',
        'a' to 'ₐ', 'e' to 'ₑ', 'h' to 'ₕ', 'i' to 'ᵢ', 'j' to 'ⱼ',
        'k' to 'ₖ', 'l' to 'ₗ', 'm' to 'ₘ', 'n' to 'ₙ', 'o' to 'ₒ',
        'p' to 'ₚ', 'r' to 'ᵣ', 's' to 'ₛ', 't' to 'ₜ', 'u' to 'ᵤ',
        'v' to 'ᵥ', 'x' to 'ₓ'
    )

    private val SUPERSCRIPT_MAP = mapOf(
        '0' to '⁰', '1' to '¹', '2' to '²', '3' to '³', '4' to '⁴',
        '5' to '⁵', '6' to '⁶', '7' to '⁷', '8' to '⁸', '9' to '⁹',
        '+' to '⁺', '-' to '⁻', '=' to '⁼', '(' to '⁽', ')' to '⁾',
        'n' to 'ⁿ', 'i' to 'ⁱ', 'x' to 'ˣ', 'y' to 'ʸ'
    )

    private val UNICODE_FRACTIONS = mapOf(
        ("1" to "2") to "½", ("1" to "3") to "⅓", ("2" to "3") to "⅔",
        ("1" to "4") to "¼", ("3" to "4") to "¾", ("1" to "5") to "⅕",
        ("2" to "5") to "⅖", ("3" to "5") to "⅗", ("4" to "5") to "⅘",
        ("1" to "6") to "⅙", ("5" to "6") to "⅚", ("1" to "8") to "⅛",
        ("3" to "8") to "⅜", ("5" to "8") to "⅝", ("7" to "8") to "⅞"
    )

    // Periodic element symbols (ordered longest first) for safe chemical formula recognition.
    private const val ELEMENTS_PATTERN =
        "(?:He|Li|Be|Ne|Na|Mg|Al|Si|Cl|Ar|Ca|Sc|Ti|Cr|Mn|Fe|Co|Ni|Cu|Zn|Ga|Ge|As|Se|Br|Kr|" +
            "Rb|Sr|Zr|Nb|Mo|Tc|Ru|Rh|Pd|Ag|Cd|In|Sn|Sb|Te|Xe|Cs|Ba|La|Ce|Pr|Nd|Pm|Sm|Eu|Gd|" +
            "Tb|Dy|Ho|Er|Tm|Yb|Lu|Hf|Ta|Re|Os|Ir|Pt|Au|Hg|Tl|Pb|Bi|Po|At|Rn|Fr|Ra|Ac|Th|Pa|" +
            "Np|Pu|Am|Cm|Bk|Cf|Es|Fm|Md|No|Lr|H|B|C|N|O|F|P|S|K|V|Y|I|W|U)"

    // Matches bare chemical formulas with at least one element + digit (or parenthesized group + digit),
    // e.g. H2O, CO2, H2SO4, C6H12O6, Ca(OH)2, Fe2O3, CH4, O2, N2, H2O2.
    private val CHEM_FORMULA_REGEX = Regex(
        """(?<![A-Za-z/\\])((?:$ELEMENTS_PATTERN\d*|\((?:$ELEMENTS_PATTERN\d*)+\)\d*)+)(?![A-Za-z])"""
    )

    // Matches standalone power/ion notation like x^2, mc^2, 10^-3, cm^3, e^{x+1}, SO₄^2-, Ca^2+.
    private val BARE_CARET_REGEX = Regex(
        """([A-Za-z0-9₀-₉)\]])\^(\{[^}]+\}|\d+[+-]|[+-]?\d+|[+-]|[A-Za-z])"""
    )

    // Matches bare ion formulas like SO42-, CO32-, PO43-, Ca2+, Fe3+, Mg2+ before subscripting.
    private val BARE_ION_REGEX = Regex(
        """(?<![A-Za-z/\\])((?:$ELEMENTS_PATTERN\d*)+?)(\d[+-])(?=$|[\s.,;:!?)،؛])"""
    )

    // Matches chemical reaction arrows in standalone lines.
    private val REACTION_LINE_REGEX = Regex(
        """^\s*\d*\s*$ELEMENTS_PATTERN.*(?:->|⟶|→|⇌|<->|<=>).*\d*\s*$ELEMENTS_PATTERN.*$"""
    )

    private val COMMON_ELEMENTS_ONLY_EXCLUDED = setOf("MP3", "MP4", "B12", "H264", "H265", "V2", "V3", "P2P", "C4", "A1", "A2", "A4", "B2")
    private val REAL_MULTI_ELEMENT_HINT = setOf(
        "H2O", "CO2", "CO", "O2", "O3", "N2", "H2", "Cl2", "Br2", "I2", "F2", "NH3", "NH4",
        "CH4", "C2H6", "C2H4", "C2H2", "C6H6", "C6H12O6", "H2SO4", "H2CO3", "HNO3", "H3PO4",
        "HCl", "NaOH", "KOH", "NaCl", "CaCO3", "CaO", "Fe2O3", "Fe3O4", "SO2", "SO3", "SO4",
        "NO2", "NO3", "N2O", "H2O2", "CaCl2", "MgCl2", "MgO", "SiO2", "Al2O3", "KMnO4"
    )

    /** Returns true when a raw line is a standalone chemical reaction suitable for a formula card. */
    fun isStandaloneReactionLine(trimmedLine: String): Boolean {
        if (trimmedLine.length > 140 || trimmedLine.length < 7) return false
        if (trimmedLine.contains("http://") || trimmedLine.contains("https://")) return false
        // Avoid matching prose sentences with Arabic or long English commentary.
        if (trimmedLine.any { it in '\u0600'..'\u06FF' }) return false
        val wordCount = trimmedLine.split(Regex("\\s+")).count { it.length > 5 && it.all(Char::isLetter) }
        if (wordCount >= 2) return false
        return REACTION_LINE_REGEX.matches(trimmedLine)
    }

    /** Classifies a display formula as Chemistry, Physics, or Math for its subtle card badge. */
    fun classifyFormula(raw: String): FormulaKind {
        val t = raw.trim()
        return when {
            t.contains("\\ce{") ||
                (t.contains("->") || t.contains("→") || t.contains("⇌") || t.contains("⟶")) &&
                CHEM_FORMULA_REGEX.findAll(t).any { looksLikeChemicalFormula(it.value) } -> FormulaKind.CHEMISTRY
            Regex("\\b(?:E\\s*=\\s*mc|F\\s*=\\s*ma|P\\s*=\\s*IV|V\\s*=\\s*IR|KE\\s*=|PE\\s*=|v_0)|\\\\lambda|ℏ|\\\\hbar").containsMatchIn(t) -> FormulaKind.PHYSICS
            else -> FormulaKind.MATH
        }
    }

    /** Replaces inline chemical formulas and simple powers in plain prose without touching URLs/code. */
    fun beautifyInlineProse(text: String): String {
        if (text.isEmpty()) return text
        var out = text
        // Convert $...$ and \(...\) inline math segments.
        out = convertInlineLatexSpans(out)
        // Convert bare ion formulas like SO42- -> SO₄²⁻, Ca2+ -> Ca²⁺ before general formula subscripting.
        out = BARE_ION_REGEX.replace(out) { m ->
            val base = m.groupValues[1]
            val charge = m.groupValues[2]
            val isElement = Regex("^$ELEMENTS_PATTERN$").matches(base)
            if (isElement || looksLikeChemicalFormula(base)) {
                toChemicalSubscripts(base) + (toSuperscriptUnicode(charge) ?: charge)
            } else m.value
        }
        // Convert bare chemical formulas like H2O -> H₂O, H2SO4 -> H₂SO₄, Ca(OH)2 -> Ca(OH)₂.
        out = CHEM_FORMULA_REGEX.replace(out) { m ->
            val token = m.groupValues[1]
            if (looksLikeChemicalFormula(token)) toChemicalSubscripts(token) else m.value
        }
        // Convert simple caret exponents like x^2 -> x², 10^-3 -> 10⁻³, m/s^2 -> m/s².
        out = BARE_CARET_REGEX.replace(out) { m ->
            val base = m.groupValues[1]
            val expRaw = m.groupValues[2].removeSurrounding("{", "}")
            val converted = toSuperscriptUnicode(expRaw)
            if (converted != null) base + converted else m.value
        }
        // Replace standalone reaction arrows between symbols.
        out = out.replace(" <-> ", " ⇌ ").replace(" <=> ", " ⇌ ").replace(" -> ", " → ")
        return out
    }

    /** Splits a display formula into text and stacked [FormulaPart.Fraction] blocks for card rendering. */
    fun parseDisplayFormulaParts(rawFormula: String): List<FormulaPart> {
        val cleaned = unwrapLatexWrappers(rawFormula.trim())
        val parts = mutableListOf<FormulaPart>()
        var i = 0
        val buf = StringBuilder()

        fun flushBuf() {
            if (buf.isNotEmpty()) {
                parts += FormulaPart.Text(buf.toString())
                buf.clear()
            }
        }

        while (i < cleaned.length) {
            if (cleaned.startsWith("\\frac", i) || cleaned.startsWith("\\dfrac", i)) {
                val cmdLen = if (cleaned.startsWith("\\dfrac", i)) 6 else 5
                val num = extractBracedArg(cleaned, i + cmdLen)
                if (num != null) {
                    val den = extractBracedArg(cleaned, num.second)
                    if (den != null) {
                        flushBuf()
                        parts += FormulaPart.Fraction(
                            numerator = formatExpressionUnicode(num.first),
                            denominator = formatExpressionUnicode(den.first)
                        )
                        i = den.second
                        continue
                    }
                }
            }
            buf.append(cleaned[i])
            i++
        }
        flushBuf()
        return if (parts.isEmpty()) listOf(FormulaPart.Text(cleaned)) else parts
    }

    /** Builds a crisp Compose [AnnotatedString] with real superscript/subscript baseline shifts for formula cards. */
    fun buildRichMathAnnotatedString(
        rawExpr: String,
        scriptFontSize: TextUnit = 11.5.sp
    ): AnnotatedString {
        val pre = formatExpressionUnicode(rawExpr, keepCaretsAndUnderscores = true)
        return buildAnnotatedString {
            var i = 0
            while (i < pre.length) {
                val ch = pre[i]
                if ((ch == '^' || ch == '_') && i + 1 < pre.length) {
                    val isSuper = ch == '^'
                    val (content, nextIdx) = if (pre[i + 1] == '{') {
                        extractBracedArg(pre, i + 1) ?: (pre[i + 1].toString() to i + 2)
                    } else if (i + 2 < pre.length && (pre[i + 1] == '-' || pre[i + 1] == '+') && pre[i + 2].isDigit()) {
                        pre.substring(i + 1, i + 3) to i + 3
                    } else {
                        pre[i + 1].toString() to i + 2
                    }
                    pushStyle(
                        SpanStyle(
                            baselineShift = if (isSuper) BaselineShift.Superscript else BaselineShift.Subscript,
                            fontSize = scriptFontSize
                        )
                    )
                    append(content)
                    pop()
                    i = nextIdx
                } else {
                    // Subtle italic math variables (single Latin letters excluding common words/chem symbols)
                    val isSingleMathVar = ch in 'a'..'z' &&
                        (i == 0 || !pre[i - 1].isLetter()) &&
                        (i + 1 >= pre.length || !pre[i + 1].isLetter())
                    if (isSingleMathVar) {
                        pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                        append(ch)
                        pop()
                    } else {
                        append(ch)
                    }
                    i++
                }
            }
        }
    }

    /** Formats a LaTeX or chemistry string into readable Unicode symbols. */
    fun formatExpressionUnicode(raw: String, keepCaretsAndUnderscores: Boolean = false): String {
        var s = unwrapLatexWrappers(raw)
        // Expand \ce{...} chemistry wrapper cleanly.
        s = expandCommand(s, "\\ce") { inner -> toChemicalExpression(inner) }
        // Expand \text{...}, \mathrm{...}, \mathbf{...}
        s = expandCommand(s, "\\text") { it }
        s = expandCommand(s, "\\mathrm") { it }
        s = expandCommand(s, "\\mathbf") { it }
        // Expand \sqrt{...}
        s = expandCommand(s, "\\sqrt") { inner ->
            val t = inner.trim()
            if (t.length <= 2) "√$t" else "√($t)"
        }
        // Expand \frac{a}{b} when rendered inline.
        var fracSafety = 0
        while (s.contains("\\frac") && fracSafety++ < 8) {
            val idx = s.indexOf("\\frac")
            val num = extractBracedArg(s, idx + 5) ?: break
            val den = extractBracedArg(s, num.second) ?: break
            val n = formatExpressionUnicode(num.first, keepCaretsAndUnderscores = true).trim()
            val d = formatExpressionUnicode(den.first, keepCaretsAndUnderscores = true).trim()
            val replacement = UNICODE_FRACTIONS[n to d] ?: buildString {
                if (n.length > 1) append("($n)") else append(n)
                append('/')
                if (d.length > 1) append("($d)") else append(d)
            }
            s = s.substring(0, idx) + replacement + s.substring(den.second)
        }
        // Replace LaTeX commands with Unicode symbols.
        for ((cmd, sym) in LATEX_SYMBOLS) {
            s = Regex("${Regex.escape(cmd)}(?![A-Za-z])").replace(s, Regex.escapeReplacement(sym))
        }
        // Convert chemical formulas inside reaction lines when not already subscripted.
        s = CHEM_FORMULA_REGEX.replace(s) { m ->
            val tok = m.groupValues[1]
            if (looksLikeChemicalFormula(tok)) toChemicalSubscripts(tok) else m.value
        }
        s = s.replace("\\left", "").replace("\\right", "")
            .replace("\\,", " ").replace("\\;", " ").replace("\\ ", " ")
            .replace("<->", "⇌").replace("<=>", "⇌").replace("->", "→")

        if (!keepCaretsAndUnderscores) {
            s = Regex("""\^(\{[^}]+\}|[+-]?\d+|[A-Za-z+-])""").replace(s) { m ->
                val inner = m.groupValues[1].removeSurrounding("{", "}")
                toSuperscriptUnicode(inner) ?: m.value
            }
            s = Regex("""_(\{[^}]+\}|[+-]?\d+|[A-Za-z+-])""").replace(s) { m ->
                val inner = m.groupValues[1].removeSurrounding("{", "}")
                toSubscriptUnicode(inner) ?: m.value
            }
        }
        return s.replace(Regex("[ \\t]{2,}"), " ").trim()
    }

    private fun convertInlineLatexSpans(text: String): String {
        var out = text
        // Inline \( ... \)
        out = Regex("""\\\((.+?)\\\)""").replace(out) { m ->
            formatExpressionUnicode(m.groupValues[1])
        }
        // Inline $ ... $ (require non-space inside edges to avoid matching currency like "$5 and $10").
        out = Regex("""\$(?!\s)([^$\n]{1,120}?)(?<!\s)\$""").replace(out) { m ->
            val inner = m.groupValues[1]
            // Skip plain prices like $19.99
            if (inner.all { it.isDigit() || it == '.' || it == ',' }) m.value
            else formatExpressionUnicode(inner)
        }
        // Bare \ce{...} even outside $...$
        out = expandCommand(out, "\\ce") { inner -> toChemicalExpression(inner) }
        return out
    }

    private fun toChemicalExpression(inner: String): String {
        var s = inner.trim()
            .replace("<->", "⇌").replace("<=>", "⇌").replace("->", "→")
        s = CHEM_FORMULA_REGEX.replace(s) { m -> toChemicalSubscripts(m.groupValues[1]) }
        s = Regex("""\^(\{[^}]+\}|\d?[+-])""").replace(s) { m ->
            toSuperscriptUnicode(m.groupValues[1].removeSurrounding("{", "}")) ?: m.value
        }
        return s
    }

    private fun toChemicalSubscripts(token: String): String = buildString(token.length) {
        for (i in token.indices) {
            val ch = token[i]
            val prev = if (i > 0) token[i - 1] else ' '
            if (ch.isDigit() && (prev.isLetter() || prev == ')' || prev in '₀'..'₉')) {
                append(SUBSCRIPT_MAP[ch] ?: ch)
            } else {
                append(ch)
            }
        }
    }

    private fun looksLikeChemicalFormula(token: String): Boolean {
        if (token in REAL_MULTI_ELEMENT_HINT) return true
        if (token.uppercase() in COMMON_ELEMENTS_ONLY_EXCLUDED) return false
        if (!token.any { it.isDigit() }) return false
        // Exclude pure labels like "A1", "Q2", "T3", "S4", "V1", "U2"
        if (token.length <= 2 && token[0] !in setOf('O', 'N', 'H', 'F', 'P', 'S', 'I', 'C', 'B')) return false
        // Must contain at least one element followed by a digit (and no lowercase-leading token).
        if (!token[0].isUpperCase()) return false
        // Strong match if it has 2+ uppercase symbols (e.g. NaCl, CaCO3, H2SO4, Fe2O3, CH4) or parenthesized group.
        val upperCount = token.count { it.isUpperCase() }
        if (upperCount >= 2 || token.contains('(')) return true
        // Single-element diatomic/molecular gases like O2, N2, H2, Cl2, O3
        return Regex("""^(?:O|N|H|F|Cl|Br|I|P|S)[2348]$""").matches(token)
    }

    private fun toSuperscriptUnicode(text: String): String? {
        if (text.isEmpty()) return null
        val sb = StringBuilder(text.length)
        for (ch in text) {
            sb.append(SUPERSCRIPT_MAP[ch] ?: return null)
        }
        return sb.toString()
    }

    private fun toSubscriptUnicode(text: String): String? {
        if (text.isEmpty()) return null
        val sb = StringBuilder(text.length)
        for (ch in text) {
            sb.append(SUBSCRIPT_MAP[ch] ?: return null)
        }
        return sb.toString()
    }

    private fun unwrapLatexWrappers(raw: String): String {
        var s = raw.trim()
        if (s.startsWith("$$") && s.endsWith("$$") && s.length >= 4) {
            s = s.substring(2, s.length - 2).trim()
        } else if (s.startsWith("\\[") && s.endsWith("\\]") && s.length >= 4) {
            s = s.substring(2, s.length - 2).trim()
        } else if (s.startsWith("$") && s.endsWith("$") && s.length >= 2) {
            s = s.substring(1, s.length - 1).trim()
        }
        return s
    }

    private fun expandCommand(input: String, command: String, transform: (String) -> String): String {
        var s = input
        var safety = 0
        while (s.contains("$command{") && safety++ < 12) {
            val idx = s.indexOf("$command{")
            val arg = extractBracedArg(s, idx + command.length) ?: break
            s = s.substring(0, idx) + transform(arg.first) + s.substring(arg.second)
        }
        return s
    }

    private fun extractBracedArg(s: String, startIndex: Int): Pair<String, Int>? {
        var i = startIndex
        while (i < s.length && s[i].isWhitespace()) i++
        if (i >= s.length || s[i] != '{') return null
        var depth = 0
        val begin = i + 1
        while (i < s.length) {
            when (s[i]) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) {
                        return s.substring(begin, i) to (i + 1)
                    }
                }
            }
            i++
        }
        return null
    }
}
