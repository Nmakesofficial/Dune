package com.example.data

import com.example.model.GeneratedFileAttachment
import java.io.InputStream
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipInputStream

data class ExtractedZipSummary(
    val archiveName: String,
    val fileTree: List<String>,
    val readableContents: String,
    val fileCount: Int,
    val skippedCount: Int,
    val wasTruncated: Boolean
)

/**
 * Safe ZIP archive helper for Dune:
 *  - Unzips user-attached `.zip` files safely for AI inspection (zip-slip & zip-bomb hardened).
 *  - Guarantees real downloadable `.zip` packaging from DevAgent projects or fenced code blocks.
 *  - Extracts live `"path"` filenames from streaming DevAgent JSON so the UI updates in real time.
 */
object ZipArchiveHelper {

    private const val MAX_ENTRIES = 120
    private const val MAX_ENTRY_BYTES = 2 * 1024 * 1024 // 2 MB per file
    private const val MAX_TOTAL_BYTES = 8 * 1024 * 1024 // 8 MB total uncompressed
    private const val MAX_AI_TEXT_CHARS = 120_000
    private const val MAX_SINGLE_FILE_CHARS = 12_000

    private val skippedDirSegments = setOf(
        "__macosx", ".git", ".svn", ".hg", "node_modules", "build", ".gradle",
        ".idea", "dist", "target", ".next", "__pycache__", ".venv", "venv"
    )

    private val binaryExtensions = setOf(
        "png", "jpg", "jpeg", "gif", "webp", "bmp", "ico", "svgz",
        "mp3", "mp4", "wav", "ogg", "m4a", "mov", "avi", "mkv", "webm",
        "pdf", "zip", "gz", "tar", "rar", "7z", "bz2", "xz",
        "apk", "aab", "dex", "jar", "war", "class", "so", "dll", "exe", "dylib",
        "ttf", "otf", "woff", "woff2", "eot", "keystore", "jks", "sqlite", "db", "bin"
    )

    private val zipExportRegex = Regex(
        """(?<![a-zA-Z0-9])\.zip\b|\b(zip\s+file|create\s+a?\s*zip|make\s+a?\s*zip|give\s+me\s+(a\s+|the\s+)?zip|export\s+(as\s+|to\s+)?zip|download\s+(as\s+|the\s+)?zip|downloadable\s+zip|zip\s+(the|this|my)\s+code|zip\s+bundle|zip\s+archive|package\s+(it\s+)?as\s+zip|as\s+a\s+zip)\b|(ملف\s+zip|ملف\s+مضغوط|اعطني\s+zip|أعطني\s+zip|هات\s+zip|اضغط\s+(الكود|الملفات)|بصيغة\s+zip|حزمة\s+zip)""",
        setOf(RegexOption.IGNORE_CASE)
    )

    private val waitForZipRegex = Regex(
        """\b(wait\s+(for|a\s+sec\s+for)\s+(a\s+|the\s+|my\s+)?zip|i('m|\s+am|\s+will|\s*'ll)\s+(send|upload|attach)(ing)?\s+(a\s+|the\s+|my\s+)?zip|going\s+to\s+(send|upload)\s+(a\s+|the\s+)?zip|about\s+to\s+upload\s+a\s+zip)\b|(استنى\s+ملف\s+zip|انتظر\s+ملف\s+zip|سأرسل\s+ملف\s+zip|هبعث\s+ملف\s+zip|حرسل\s+ملف\s+zip|سأرفع\s+ملف\s+zip|استنى\s+الملف\s+المضغوط)""",
        setOf(RegexOption.IGNORE_CASE)
    )

    private val streamingPathRegex = Regex(""""path"\s*:\s*"((?:\\.|[^"\\]){1,180})"""")
    private val fencedCodeBlockRegex = Regex("""```([a-zA-Z0-9_+#.-]*)\s*\n([\s\S]*?)```""")
    private val filenameHintRegex = Regex(
        """^\s*(?://|#|<!--|/\*|--)\s*(?:file(?:name)?\s*[:=]\s*)?([A-Za-z0-9_./-]+\.[A-Za-z0-9]{1,10})\s*(?:-->|\*/)?\s*$""",
        setOf(RegexOption.IGNORE_CASE)
    )

    fun isZipExportRequest(rawText: String): Boolean =
        zipExportRegex.containsMatchIn(rawText.trim())

    fun isWaitingForZipRequest(rawText: String): Boolean =
        waitForZipRegex.containsMatchIn(rawText.trim())

    /** Validates and normalizes a ZIP entry path to stop path traversal (`..`, absolute paths, etc.). */
    fun sanitizeZipPath(rawPath: String): String? {
        val normalized = rawPath.replace('\\', '/').trim()
        if (normalized.isEmpty() || normalized.contains('\u0000')) return null
        if (normalized.startsWith("/") || normalized.matches(Regex("^[a-zA-Z]:.*"))) return null
        val segments = normalized.split('/').filter { it.isNotEmpty() && it != "." }
        if (segments.isEmpty()) return null
        if (segments.any { it == ".." }) return null
        return segments.joinToString("/")
    }

    /** Safely extracts readable text/code files and full file tree from a user-uploaded `.zip`. */
    fun extractZipForAi(
        inputStream: InputStream,
        archiveName: String,
        maxTextChars: Int = MAX_AI_TEXT_CHARS,
        onProgress: ((String) -> Unit)? = null
    ): ExtractedZipSummary {
        val fileTree = mutableListOf<String>()
        val contentBuilder = StringBuilder()
        val textBudget = maxTextChars.coerceIn(4_000, MAX_AI_TEXT_CHARS)
        var totalReadBytes = 0L
        var entryCount = 0
        var skippedCount = 0
        var wasTruncated = false

        onProgress?.invoke("Unzipping $archiveName")

        ZipInputStream(inputStream).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                if (entry.isDirectory) {
                    zis.closeEntry()
                    continue
                }
                if (entryCount >= MAX_ENTRIES) {
                    wasTruncated = true
                    skippedCount++
                    zis.closeEntry()
                    continue
                }
                val safePath = sanitizeZipPath(entry.name)
                if (safePath == null) {
                    skippedCount++
                    zis.closeEntry()
                    continue
                }
                val segmentsLower = safePath.lowercase(Locale.ROOT).split('/')
                if (segmentsLower.any { it in skippedDirSegments }) {
                    skippedCount++
                    zis.closeEntry()
                    continue
                }
                val ext = safePath.substringAfterLast('.', "").lowercase(Locale.ROOT)
                entryCount++
                fileTree += safePath

                if (ext in binaryExtensions || contentBuilder.length >= textBudget) {
                    skippedCount++
                    if (contentBuilder.length >= textBudget) wasTruncated = true
                    zis.closeEntry()
                    continue
                }

                onProgress?.invoke("Reading $safePath")

                val bytesOut = java.io.ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var entryBytes = 0L
                var exceeded = false
                while (true) {
                    val read = zis.read(buf)
                    if (read < 0) break
                    entryBytes += read
                    totalReadBytes += read
                    if (entryBytes > MAX_ENTRY_BYTES || totalReadBytes > MAX_TOTAL_BYTES) {
                        exceeded = true
                        wasTruncated = true
                        break
                    }
                    bytesOut.write(buf, 0, read)
                }
                zis.closeEntry()

                if (exceeded) {
                    skippedCount++
                    continue
                }

                val rawBytes = bytesOut.toByteArray()
                // Quick binary check: skip files containing NUL bytes
                if (rawBytes.take(512).any { it == 0.toByte() }) {
                    skippedCount++
                    continue
                }
                val remainingBudget = (textBudget - contentBuilder.length).coerceAtMost(MAX_SINGLE_FILE_CHARS)
                if (remainingBudget <= 64) {
                    wasTruncated = true
                    continue
                }
                val text = String(rawBytes, Charsets.UTF_8).trimEnd()
                if (text.isNotEmpty()) {
                    val clipped = if (text.length > remainingBudget) {
                        wasTruncated = true
                        text.take(remainingBudget) + "\n... [truncated]"
                    } else text
                    contentBuilder.appendLine("--- $safePath ---")
                    contentBuilder.appendLine(clipped)
                    contentBuilder.appendLine()
                }
            }
        }

        return ExtractedZipSummary(
            archiveName = archiveName,
            fileTree = fileTree,
            readableContents = contentBuilder.toString().trim(),
            fileCount = fileTree.size,
            skippedCount = skippedCount,
            wasTruncated = wasTruncated
        )
    }

    /** Extracts `"path"` values in order from partial streaming JSON (`devAgentSchema`). */
    fun extractStreamingDevPaths(partialJson: String): List<String> =
        streamingPathRegex.findAll(partialJson)
            .mapNotNull { match ->
                val unescaped = match.groupValues[1]
                    .replace("\\/", "/")
                    .replace("\\\\", "\\")
                sanitizeZipPath(unescaped)
            }
            .distinct()
            .toList()

    /**
     * Converts fenced code blocks in an AI markdown reply into clean file entries so
     * "give me a zip file for the code" always produces a real downloadable `.zip`.
     */
    fun extractCodeBlocksToZipEntries(
        markdown: String,
        fallbackProjectName: String = "dune-code"
    ): Map<String, String> {
        val entries = linkedMapOf<String, String>()
        val usedCounts = mutableMapOf<String, Int>()
        fencedCodeBlockRegex.findAll(markdown).forEach { match ->
            val lang = match.groupValues[1].trim().lowercase(Locale.ROOT)
            val body = match.groupValues[2].trimEnd()
            if (body.isBlank()) return@forEach

            val firstLine = body.lineSequence().firstOrNull().orEmpty()
            val hintedPath = filenameHintRegex.find(firstLine)?.groupValues?.getOrNull(1)
                ?.let { sanitizeZipPath(it) }
            val ext = extensionForLanguage(lang)
            val basePath = hintedPath ?: if (lang == "html") {
                "index.html"
            } else {
                val baseName = if (entries.isEmpty()) "main" else "file_${entries.size + 1}"
                "$baseName.$ext"
            }
            val uniquePath = if (basePath !in entries) {
                basePath
            } else {
                val count = (usedCounts[basePath] ?: 1) + 1
                usedCounts[basePath] = count
                val stem = basePath.substringBeforeLast('.')
                val suffix = basePath.substringAfterLast('.', "")
                if (suffix.isNotEmpty()) "${stem}_$count.$suffix" else "${basePath}_$count"
            }
            entries[uniquePath] = body
        }
        if (entries.isNotEmpty() && "README.md" !in entries) {
            entries["README.md"] = "# $fallbackProjectName\n\nGenerated by Dune (Symphony). Extract and run the included source files.\n"
        }
        return entries
    }

    fun createZipAttachment(
        baseName: String,
        entries: Map<String, String>
    ): GeneratedFileAttachment {
        val slug = baseName.lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9_-]+"), "-")
            .trim('-')
            .ifBlank { "dune-project" }
            .take(40)
        val safeEntries = linkedMapOf<String, String>()
        entries.forEach { (rawPath, content) ->
            sanitizeZipPath(rawPath)?.let { safePath -> safeEntries[safePath] = content }
        }
        val totalBytes = safeEntries.values.sumOf { it.toByteArray(Charsets.UTF_8).size }
        return GeneratedFileAttachment(
            id = "zip_${UUID.randomUUID()}",
            fileName = "$slug.zip",
            extension = "zip",
            mimeType = "application/zip",
            sizeLabel = formatSize(totalBytes),
            badgeLabel = "ZIP",
            content = "",
            isZipArchive = true,
            zipEntries = safeEntries
        )
    }

    private fun extensionForLanguage(lang: String): String = when (lang) {
        "python", "py" -> "py"
        "kotlin", "kt" -> "kt"
        "java" -> "java"
        "javascript", "js" -> "js"
        "typescript", "ts" -> "ts"
        "tsx" -> "tsx"
        "jsx" -> "jsx"
        "html", "htm" -> "html"
        "css" -> "css"
        "json" -> "json"
        "xml" -> "xml"
        "yaml", "yml" -> "yaml"
        "toml" -> "toml"
        "sql" -> "sql"
        "cpp", "c++", "cc" -> "cpp"
        "c" -> "c"
        "rust", "rs" -> "rs"
        "go", "golang" -> "go"
        "swift" -> "swift"
        "dart" -> "dart"
        "csharp", "cs", "c#" -> "cs"
        "bash", "sh", "shell" -> "sh"
        "markdown", "md" -> "md"
        else -> "txt"
    }

    private fun formatSize(bytes: Int): String = when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    }
}
