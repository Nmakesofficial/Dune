package com.example.data

import com.example.model.OfficeSheet
import com.example.model.SheetColumnFormat
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.round

/**
 * Lightweight Excel / Google Sheets formula evaluator supporting:
 * - Functions: `SUM`, `AVERAGE` / `AVG`, `MIN`, `MAX`, `COUNT`, `ROUND`, `ABS`, `IF`
 * - Cell references (`A2`, `B10`) using 1-based Excel rows where Row 1 = headers and Row 2 = `rows[0]`
 * - Rectangular ranges (`B2:B8`, `B2:D4`)
 * - Arithmetic expressions (`+`, `-`, `*`, `/`, parentheses, unary minus)
 * - Cycle guard so circular formulas never stack-overflow.
 */
object OfficeFormulaEngine {

    data class CellValue(
        val numeric: Double?,
        val display: String,
        val isFormula: Boolean,
        val isError: Boolean = false
    )

    fun columnIndexToLetter(colIndex: Int): String {
        var idx = colIndex
        val sb = StringBuilder()
        while (idx >= 0) {
            sb.append(('A'.code + (idx % 26)).toChar())
            idx = (idx / 26) - 1
        }
        return sb.reverse().toString()
    }

    fun columnLetterToIndex(letters: String): Int {
        var result = 0
        for (ch in letters.uppercase(Locale.US)) {
            if (ch !in 'A'..'Z') return -1
            result = result * 26 + (ch.code - 'A'.code + 1)
        }
        return result - 1
    }

    fun cellRef(colIndex: Int, dataRowIndex: Int): String =
        "${columnIndexToLetter(colIndex)}${dataRowIndex + 2}"

    fun parseCellRef(token: String): Pair<Int, Int>? {
        val m = Regex("^\\$?([A-Za-z]{1,3})\\$?([0-9]{1,4})$").matchEntire(token.trim()) ?: return null
        val col = columnLetterToIndex(m.groupValues[1])
        val excelRow = m.groupValues[2].toIntOrNull() ?: return null
        val dataRow = excelRow - 2 // Row 1 is headers; Row 2 is rows[0]
        if (col < 0 || dataRow < 0) return null
        return col to dataRow
    }

    fun parsePlainNumber(raw: String): Double? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val isPercent = trimmed.endsWith("%")
        val cleaned = trimmed
            .replace("$", "")
            .replace("€", "")
            .replace("£", "")
            .replace("SAR", "", ignoreCase = true)
            .replace("AED", "", ignoreCase = true)
            .replace("ر.س", "")
            .replace(",", "")
            .replace("%", "")
            .replace(" ", "")
            .trim()
        val parsed = cleaned.toDoubleOrNull() ?: return null
        return if (isPercent) parsed / 100.0 else parsed
    }

    fun evaluateCell(
        sheet: OfficeSheet,
        dataRow: Int,
        col: Int,
        visited: MutableSet<Pair<Int, Int>> = mutableSetOf()
    ): CellValue {
        val raw = sheet.rows.getOrNull(dataRow)?.getOrNull(col)?.trim().orEmpty()
        val format = sheet.columnFormats.getOrNull(col) ?: SheetColumnFormat.TEXT
        if (raw.isEmpty()) {
            return CellValue(numeric = null, display = "", isFormula = false)
        }
        if (!raw.startsWith("=")) {
            val num = parsePlainNumber(raw)
            if (num != null && format != SheetColumnFormat.TEXT) {
                return CellValue(
                    numeric = num,
                    display = formatNumber(num, format, raw),
                    isFormula = false
                )
            }
            return CellValue(numeric = num, display = raw, isFormula = false)
        }

        val key = dataRow to col
        if (!visited.add(key)) {
            return CellValue(numeric = null, display = "#REF!", isFormula = true, isError = true)
        }
        return try {
            val expr = raw.substring(1).trim()
            val num = evalFormulaExpression(expr, sheet, visited)
            if (num == null || num.isNaN() || num.isInfinite()) {
                CellValue(numeric = null, display = "#ERR", isFormula = true, isError = true)
            } else {
                val inferredFmt = inferFormulaFormat(expr, format)
                CellValue(
                    numeric = num,
                    display = formatNumber(num, inferredFmt, raw),
                    isFormula = true
                )
            }
        } finally {
            visited.remove(key)
        }
    }

    private fun inferFormulaFormat(expr: String, columnFormat: SheetColumnFormat): SheetColumnFormat {
        if (columnFormat != SheetColumnFormat.TEXT) return columnFormat
        val upper = expr.uppercase(Locale.US)
        return when {
            upper.contains("/") && !upper.startsWith("SUM") && !upper.startsWith("AVERAGE") ->
                SheetColumnFormat.NUMBER
            else -> SheetColumnFormat.NUMBER
        }
    }

    fun formatNumber(value: Double, format: SheetColumnFormat, originalRaw: String = ""): String {
        val isWhole = abs(value - round(value)) < 0.0005
        return when (format) {
            SheetColumnFormat.CURRENCY_USD -> {
                val nf = NumberFormat.getNumberInstance(Locale.US).apply {
                    minimumFractionDigits = if (isWhole) 0 else 2
                    maximumFractionDigits = 2
                }
                val sign = if (value < 0) "-" else ""
                "$sign$${nf.format(abs(value))}"
            }
            SheetColumnFormat.PERCENT -> {
                val pct = value * 100.0
                val pctWhole = abs(pct - round(pct)) < 0.05
                if (pctWhole) "${round(pct).toInt()}%" else String.format(Locale.US, "%.1f%%", pct)
            }
            SheetColumnFormat.NUMBER -> {
                val nf = NumberFormat.getNumberInstance(Locale.US).apply {
                    minimumFractionDigits = 0
                    maximumFractionDigits = if (isWhole) 0 else 2
                }
                nf.format(value)
            }
            SheetColumnFormat.TEXT -> originalRaw.ifBlank {
                if (isWhole) round(value).toLong().toString() else String.format(Locale.US, "%.2f", value)
            }
        }
    }

    private fun evalFormulaExpression(
        rawExpr: String,
        sheet: OfficeSheet,
        visited: MutableSet<Pair<Int, Int>>
    ): Double? {
        val expr = rawExpr.trim()
        if (expr.isEmpty()) return null

        // Handle top-level IF(cond, trueExpr, falseExpr)
        if (expr.uppercase(Locale.US).startsWith("IF(") && expr.endsWith(")")) {
            val args = splitTopLevelArgs(expr.substring(3, expr.length - 1))
            if (args.size == 3) {
                val cond = evalCondition(args[0], sheet, visited) ?: return null
                return evalFormulaExpression(if (cond) args[1] else args[2], sheet, visited)
            }
        }

        // Replace function calls (innermost-safe single pass via recursive parser)
        val parser = ExprParser(expr, sheet, visited)
        val value = parser.parseExpression()
        parser.skipSpaces()
        return if (parser.pos == expr.length) value else null
    }

    private fun evalCondition(
        rawCond: String,
        sheet: OfficeSheet,
        visited: MutableSet<Pair<Int, Int>>
    ): Boolean? {
        val ops = listOf(">=", "<=", "!=", "<>", ">", "<", "=")
        for (op in ops) {
            val idx = rawCond.indexOf(op)
            if (idx > 0) {
                val left = evalFormulaExpression(rawCond.substring(0, idx), sheet, visited) ?: return null
                val right = evalFormulaExpression(rawCond.substring(idx + op.length), sheet, visited) ?: return null
                return when (op) {
                    ">=" -> left >= right
                    "<=" -> left <= right
                    "!=", "<>" -> abs(left - right) > 1e-9
                    ">" -> left > right
                    "<" -> left < right
                    "=" -> abs(left - right) <= 1e-9
                    else -> false
                }
            }
        }
        return null
    }

    private fun splitTopLevelArgs(body: String): List<String> {
        val result = mutableListOf<String>()
        var depth = 0
        var start = 0
        for (i in body.indices) {
            when (body[i]) {
                '(' -> depth++
                ')' -> if (depth > 0) depth--
                ',' -> if (depth == 0) {
                    result += body.substring(start, i).trim()
                    start = i + 1
                }
            }
        }
        if (start <= body.length) {
            val tail = body.substring(start).trim()
            if (tail.isNotEmpty()) result += tail
        }
        return result
    }

    private fun collectArgNumbers(
        args: List<String>,
        sheet: OfficeSheet,
        visited: MutableSet<Pair<Int, Int>>
    ): List<Double> {
        val nums = mutableListOf<Double>()
        for (arg in args) {
            val colonIdx = arg.indexOf(':')
            if (colonIdx > 0 && !arg.contains('(')) {
                val startRef = parseCellRef(arg.substring(0, colonIdx))
                val endRef = parseCellRef(arg.substring(colonIdx + 1))
                if (startRef != null && endRef != null) {
                    val cMin = minOf(startRef.first, endRef.first)
                    val cMax = maxOf(startRef.first, endRef.first)
                    val rMin = minOf(startRef.second, endRef.second)
                    val rMax = maxOf(startRef.second, endRef.second)
                    for (r in rMin..rMax) {
                        for (c in cMin..cMax) {
                            evaluateCell(sheet, r, c, visited).numeric?.let { nums += it }
                        }
                    }
                    continue
                }
            }
            evalFormulaExpression(arg, sheet, visited)?.let { nums += it }
        }
        return nums
    }

    private class ExprParser(
        private val input: String,
        private val sheet: OfficeSheet,
        private val visited: MutableSet<Pair<Int, Int>>
    ) {
        var pos: Int = 0

        fun skipSpaces() {
            while (pos < input.length && input[pos].isWhitespace()) pos++
        }

        fun parseExpression(): Double? {
            var left = parseTerm() ?: return null
            while (true) {
                skipSpaces()
                if (pos >= input.length) break
                when (input[pos]) {
                    '+' -> {
                        pos++
                        val right = parseTerm() ?: return null
                        left += right
                    }
                    '-' -> {
                        pos++
                        val right = parseTerm() ?: return null
                        left -= right
                    }
                    else -> break
                }
            }
            return left
        }

        private fun parseTerm(): Double? {
            var left = parseUnary() ?: return null
            while (true) {
                skipSpaces()
                if (pos >= input.length) break
                when (input[pos]) {
                    '*' -> {
                        pos++
                        val right = parseUnary() ?: return null
                        left *= right
                    }
                    '/' -> {
                        pos++
                        val right = parseUnary() ?: return null
                        if (abs(right) < 1e-12) return null
                        left /= right
                    }
                    else -> break
                }
            }
            return left
        }

        private fun parseUnary(): Double? {
            skipSpaces()
            if (pos >= input.length) return null
            return when (input[pos]) {
                '+' -> {
                    pos++
                    parseUnary()
                }
                '-' -> {
                    pos++
                    parseUnary()?.let { -it }
                }
                else -> parsePrimary()
            }
        }

        private fun parsePrimary(): Double? {
            skipSpaces()
            if (pos >= input.length) return null
            if (input[pos] == '(') {
                pos++
                val v = parseExpression() ?: return null
                skipSpaces()
                if (pos < input.length && input[pos] == ')') {
                    pos++
                    return v
                }
                return null
            }

            // Number literal
            if (input[pos].isDigit() || input[pos] == '.') {
                val start = pos
                while (pos < input.length && (input[pos].isDigit() || input[pos] == '.')) pos++
                val num = input.substring(start, pos).toDoubleOrNull() ?: return null
                return if (pos < input.length && input[pos] == '%') {
                    pos++
                    num / 100.0
                } else {
                    num
                }
            }

            // Identifier: function call or cell reference (optional $)
            if (input[pos].isLetter() || input[pos] == '$') {
                val start = pos
                while (pos < input.length && (input[pos].isLetterOrDigit() || input[pos] == '$' || input[pos] == '_')) {
                    pos++
                }
                val ident = input.substring(start, pos)
                skipSpaces()
                if (pos < input.length && input[pos] == '(') {
                    // Function call
                    pos++
                    val argStart = pos
                    var depth = 1
                    while (pos < input.length && depth > 0) {
                        when (input[pos]) {
                            '(' -> depth++
                            ')' -> depth--
                        }
                        if (depth > 0) pos++
                    }
                    if (depth != 0) return null
                    val body = input.substring(argStart, pos)
                    pos++ // consume ')'
                    return evalFunction(ident.uppercase(Locale.US), body)
                } else {
                    val ref = parseCellRef(ident) ?: return null
                    return evaluateCell(sheet, ref.second, ref.first, visited).numeric ?: 0.0
                }
            }

            return null
        }

        private fun evalFunction(name: String, body: String): Double? {
            val args = splitTopLevelArgs(body)
            return when (name) {
                "SUM" -> collectArgNumbers(args, sheet, visited).sum()
                "AVERAGE", "AVG" -> {
                    val vals = collectArgNumbers(args, sheet, visited)
                    if (vals.isEmpty()) 0.0 else vals.sum() / vals.size
                }
                "MIN" -> collectArgNumbers(args, sheet, visited).minOrNull() ?: 0.0
                "MAX" -> collectArgNumbers(args, sheet, visited).maxOrNull() ?: 0.0
                "COUNT" -> collectArgNumbers(args, sheet, visited).size.toDouble()
                "ABS" -> args.firstOrNull()?.let { evalFormulaExpression(it, sheet, visited) }?.let(::abs)
                "ROUND" -> {
                    val v = args.getOrNull(0)?.let { evalFormulaExpression(it, sheet, visited) } ?: return null
                    val digits = args.getOrNull(1)?.let { evalFormulaExpression(it, sheet, visited)?.toInt() } ?: 0
                    val factor = Math.pow(10.0, digits.coerceIn(0, 6).toDouble())
                    round(v * factor) / factor
                }
                "IF" -> {
                    if (args.size != 3) return null
                    val cond = evalCondition(args[0], sheet, visited) ?: return null
                    evalFormulaExpression(if (cond) args[1] else args[2], sheet, visited)
                }
                else -> null
            }
        }
    }

    /**
     * Counts all formula cells across a workbook for workspace metrics.
     */
    fun countFormulas(sheets: List<OfficeSheet>): Int =
        sheets.sumOf { sheet ->
            sheet.rows.sumOf { row -> row.count { it.trim().startsWith("=") } }
        }
}
