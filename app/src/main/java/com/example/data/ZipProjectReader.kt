package com.example.data

import java.io.InputStream
import java.util.zip.ZipInputStream

/** Reads a ZIP in memory (nothing is written to disk) and returns its file tree and source contents. */
object ZipProjectReader {
    private const val MAX_ENTRIES = 2000
    private const val MAX_FILE_CHARS = 20_000
    private val textExt = setOf(
        "kt", "kts", "java", "xml", "gradle", "toml", "properties", "pro", "py", "js", "jsx", "ts", "tsx",
        "html", "css", "scss", "json", "md", "txt", "yaml", "yml", "sql", "swift", "dart", "rs", "go",
        "c", "h", "cpp", "hpp", "cs", "php", "rb", "vue", "svelte", "sh"
    )
    private val skipped = listOf("node_modules/", ".git/", "build/", ".gradle/", "dist/", "target/")

    fun read(input: InputStream, budget: Int): String {
        val tree = StringBuilder()
        val body = StringBuilder()
        var omitted = 0
        ZipInputStream(input).use { zip ->
            var count = 0
            while (count < MAX_ENTRIES) {
                val entry = zip.nextEntry ?: break
                count++
                val name = entry.name
                if (entry.isDirectory || skipped.any { name.startsWith(it) || "/$it" in name }) continue
                if (tree.length < budget / 5) tree.appendLine(name)
                if (name.substringAfterLast('.', "").lowercase() !in textExt) continue
                val room = minOf(MAX_FILE_CHARS, budget - tree.length - body.length - name.length - 20)
                if (room <= 0) { omitted++; continue }
                val reader = zip.bufferedReader()
                val buffer = CharArray(room)
                var total = 0
                while (total < room) {
                    val n = reader.read(buffer, total, room - total)
                    if (n < 0) break
                    total += n
                }
                body.appendLine("=== $name ===").appendLine(String(buffer, 0, total))
                if (total == room) body.appendLine("[truncated]")
            }
        }
        val note = if (omitted > 0) "\n[$omitted source files omitted: size limit]" else ""
        return ("FILES:\n$tree\n$body$note").take(budget)
    }
}
