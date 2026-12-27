package com.example.data

/** Turns the still-incomplete project JSON stream into a readable live view of what is being written. */
object LiveBuildProgress {
    private class LiveFile(var path: String = "", var content: String = "", var done: Boolean = false)

    fun render(partial: String, isArabic: Boolean): String {
        val files = ArrayList<LiveFile>()
        var current: LiveFile? = null
        var key = ""
        var i = 0
        while (i < partial.length) {
            val c = partial[i]
            if (c == '}') { current?.done = true; current = null }
            if (c != '"') { i++; continue }
            val value = StringBuilder()
            i++
            while (i < partial.length && partial[i] != '"') {
                if (partial[i] == '\\' && i + 1 < partial.length) {
                    i++
                    value.append(when (partial[i]) { 'n' -> '\n'; 't' -> '\t'; 'r' -> ' '; else -> partial[i] })
                } else value.append(partial[i])
                i++
            }
            i++
            var next = i
            while (next < partial.length && partial[next].isWhitespace()) next++
            if (next < partial.length && partial[next] == ':') { key = value.toString(); continue }
            if (key == "path" || key == "content") {
                val file = current ?: LiveFile().also { current = it; files.add(it) }
                if (key == "path") file.path = value.toString() else file.content = value.toString()
            }
            key = ""
        }
        if (files.isEmpty()) return if (isArabic) "🧠 يفكر في بنية المشروع…" else "🧠 Designing the architecture…"
        return buildString {
            appendLine(if (isArabic) "**يبني المشروع الآن** · ${files.size} ملف" else "**Building now** · ${files.size} file(s)")
            appendLine()
            files.forEachIndexed { n, f ->
                val name = f.path.ifBlank { if (isArabic) "ملف ${n + 1}" else "file ${n + 1}" }
                appendLine("- ${if (f.done) "✅" else "✍️"} `$name` · ${f.content.count { it == '\n' } + 1}")
            }
            files.lastOrNull { !it.done }?.content?.takeIf { it.isNotBlank() }?.let { code ->
                appendLine()
                appendLine("```")
                appendLine(code.takeLast(600).lines().takeLast(8).joinToString("\n"))
                appendLine("```")
            }
        }
    }
}
