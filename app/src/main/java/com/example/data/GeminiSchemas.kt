package com.example.data

import com.example.model.DevAgentProject
import com.example.model.DevFileItem
import com.example.model.GeneratedFileAttachment
import com.example.model.HighlightTone
import com.example.model.KnowledgeFact
import com.example.model.KnowledgePanelData
import com.example.model.PaperParagraph
import com.example.model.SellerListingData
import com.example.model.StoryPaperData
import com.google.firebase.ai.type.Schema
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Strict Firebase AI Logic `Schema.obj(...)` schemas and direct `JSONObject` mappers
 * so Gemini seamlessly powers EVERY rich visual display mode in Dune.
 */
object GeminiSchemas {

    /** Output of the AI reply-mode router: which presentation (if any) best serves the user's message. */
    val replyRouteSchema: Schema = Schema.obj(
        properties = mapOf(
            "mode" to Schema.enumeration(
                listOf(
                    "CHAT", "PAPER", "MARKET", "DEV_AGENT", "IMAGE_GEN",
                    "SHOPPING", "SELLER_STUDIO", "KNOWLEDGE"
                ),
                "CHAT for ordinary conversation, questions, explanations, advice, translation, short writing. " +
                    "Any other value only when the user clearly asks for that kind of rich output."
            ),
            "web" to Schema.boolean(
                "true only if a correct answer needs live or recent web information (news, today's prices, " +
                    "latest versions, recent events, unfamiliar entities); false for timeless knowledge, writing, code, math."
            )
        )
    )

    val storyPaperSchema: Schema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string("Compelling title for the reading paper / story / essay"),
            "categoryTag" to Schema.string("Short 1-2 word category label such as Essay, Story, Reflection, or مقال"),
            "paragraphs" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "text" to Schema.string("Well-written paragraph text without markdown symbols"),
                        "highlight" to Schema.enumeration(
                            listOf("NONE", "BLUE", "ROSE", "SAND", "MINT"),
                            "Use BLUE/SAND/MINT/ROSE sparingly on 1-2 standout passages, otherwise NONE"
                        ),
                        "tagLabel" to Schema.string("Optional short highlight tag", nullable = true)
                    ),
                    optionalProperties = listOf("tagLabel")
                ),
                description = "4 to 8 cohesive, rich reading paragraphs"
            )
        )
    )

    val knowledgeEnrichmentSchema: Schema = Schema.obj(
        properties = mapOf(
            "subtitle" to Schema.string("Concise descriptor line"),
            "summary" to Schema.string("Accurate, clear 3-4 sentence overview"),
            "highlights" to Schema.array(Schema.string(), "3 to 5 key takeaways or highlights"),
            "quickFacts" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "label" to Schema.string("Fact label"),
                        "value" to Schema.string("Fact value")
                    )
                ),
                description = "3 to 5 concise facts"
            ),
            "relatedQueries" to Schema.array(Schema.string(), "3 natural follow-up search topics")
        )
    )

    val marketInsightSchema: Schema = Schema.obj(
        properties = mapOf(
            "signal" to Schema.enumeration(listOf("BUY", "ACCUMULATE", "HOLD", "WATCH")),
            "signalHeadline" to Schema.string("Short objective market posture headline"),
            "signalRationale" to Schema.string("Concise 3-4 sentence analytical commentary grounded strictly in the provided quote metrics, including a brief educational non-financial-advice reminder")
        )
    )

    val devAgentSchema: Schema = Schema.obj(
        properties = mapOf(
            "projectName" to Schema.string("Short project name"),
            "stackLabel" to Schema.string("EXACT tech stack requested by the user, e.g. React + Vite + TypeScript, Python FastAPI, C++20 CMake, Rust Cargo, Go, Kotlin Compose, SwiftUI, Flutter"),
            "summary" to Schema.string("Clear 2-3 sentence summary explaining the exact stack and files created"),
            "cliCommand" to Schema.string("Accurate command to install/build/run this specific stack (e.g. npm install && npm run dev, cargo run, cmake -B build && cmake --build build, python main.py, go run .)"),
            "files" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "path" to Schema.string("Relative file path matching the requested stack (e.g. src/App.tsx, src/main.rs, src/main.cpp, main.py, main.go, package.json, Cargo.toml, CMakeLists.txt)"),
                        "language" to Schema.string("Exact language id matching file extension: tsx, jsx, typescript, javascript, python, cpp, c, rust, go, kotlin, java, swift, dart, csharp, sql, html, css, json, toml, yaml, cmake, bash, markdown"),
                        "content" to Schema.string("Complete, idiomatic, runnable source file content in the requested language")
                    )
                ),
                description = "All complete project files requested in this pass in the EXACT language/framework the user asked for. Put the main source entry file FIRST (e.g. src/App.tsx before index.html)."
            ),
            "editSteps" to Schema.array(Schema.string(), "Brief step labels, or bare file paths when asked for a plan")
        )
    )

    val sellerListingSchema: Schema = Schema.obj(
        properties = mapOf(
            "productName" to Schema.string("High-converting SEO product title"),
            "description" to Schema.string("Polished persuasive e-commerce product description (3-5 sentences)"),
            "tags" to Schema.array(Schema.string(), "5 to 7 relevant storefront SEO tags")
        )
    )

    fun parseStoryPaper(jsonString: String, isArabic: Boolean): StoryPaperData {
        val obj = JSONObject(jsonString)
        val dateFormat = SimpleDateFormat(
            if (isArabic) "d MMMM yyyy" else "MMMM d yyyy",
            if (isArabic) Locale.forLanguageTag("ar") else Locale.US
        )
        val rawParagraphs = obj.optJSONArray("paragraphs") ?: JSONArray()
        val paragraphs = buildList {
            for (i in 0 until rawParagraphs.length()) {
                val p = rawParagraphs.optJSONObject(i) ?: continue
                val text = p.optString("text").trim()
                if (text.isEmpty()) continue
                val tone = HighlightTone.entries.firstOrNull { it.name == p.optString("highlight") }
                    ?: HighlightTone.NONE
                val tag = p.optString("tagLabel").takeIf { it.isNotBlank() && it != "null" }
                add(PaperParagraph(id = UUID.randomUUID().toString(), text = text, highlight = tone, tagLabel = tag))
            }
        }.ifEmpty {
            listOf(PaperParagraph(id = UUID.randomUUID().toString(), text = obj.optString("title", "Dune Paper")))
        }
        return StoryPaperData(
            id = UUID.randomUUID().toString(),
            dateLabel = dateFormat.format(Date()),
            title = obj.optString("title").ifBlank { if (isArabic) "ورقة قراءة" else "Reading Paper" },
            categoryTag = obj.optString("categoryTag").ifBlank { if (isArabic) "مقال" else "Paper" },
            paragraphs = paragraphs,
            isArabic = isArabic
        )
    }

    fun enrichKnowledgePanel(base: KnowledgePanelData, jsonString: String): KnowledgePanelData {
        val obj = JSONObject(jsonString)
        val factsArr = obj.optJSONArray("quickFacts")
        val parsedFacts = buildList {
            if (factsArr != null) {
                for (i in 0 until factsArr.length()) {
                    val f = factsArr.optJSONObject(i) ?: continue
                    val label = f.optString("label").trim()
                    val value = f.optString("value").trim()
                    if (label.isNotEmpty() && value.isNotEmpty()) {
                        add(KnowledgeFact(label = label, value = value))
                    }
                }
            }
        }
        val highlights = obj.optJSONArray("highlights")?.toStringList().orEmpty()
        val related = obj.optJSONArray("relatedQueries")?.toStringList().orEmpty()
        return base.copy(
            subtitle = obj.optString("subtitle").ifBlank { base.subtitle },
            summary = obj.optString("summary").ifBlank { base.summary },
            quickFacts = parsedFacts.ifEmpty { base.quickFacts },
            highlights = highlights.ifEmpty { base.highlights },
            relatedQueries = related.ifEmpty { base.relatedQueries },
            isLiveSearch = true
        )
    }

    fun parseDevAgentProject(
        jsonString: String,
        promptNote: String,
        isArabic: Boolean
    ): Pair<DevAgentProject, List<GeneratedFileAttachment>> {
        val obj = JSONObject(jsonString)
        val projectName = obj.optString("projectName").ifBlank { "DuneProject" }
        val rawStackLabel = obj.optString("stackLabel").trim()
        val summary = obj.optString("summary").trim()
        val filesArr = obj.optJSONArray("files") ?: JSONArray()
        val files = buildList {
            for (i in 0 until filesArr.length()) {
                val f = filesArr.optJSONObject(i) ?: continue
                val path = f.optString("path").trim()
                val content = f.optString("content")
                if (path.isNotEmpty() && content.isNotBlank()) {
                    val lang = inferLanguageFromPath(path, f.optString("language", ""))
                    add(DevFileItem(path = path, language = lang, content = content))
                }
            }
        }
        val stackLabel = rawStackLabel.ifBlank { inferStackLabel(files) }
        val entryFilePath = pickEntryFilePath(files, stackLabel)
        val entryFile = files.firstOrNull { it.path == entryFilePath } ?: files.firstOrNull()
        val hasPython = files.any {
            it.path.endsWith(".py", ignoreCase = true) ||
                it.path.endsWith(".ipynb", ignoreCase = true) ||
                it.language.equals("python", ignoreCase = true)
        }
        val cliCommand = obj.optString("cliCommand").ifBlank {
            inferCliCommand(files, stackLabel, hasPython)
        }
        val editSteps = obj.optJSONArray("editSteps")?.toStringList().orEmpty()
            .ifEmpty { files.map { "Creating ${it.path}" } }
        val project = DevAgentProject(
            id = UUID.randomUUID().toString(),
            projectName = projectName,
            stackLabel = stackLabel,
            summary = summary,
            progressPercent = 100,
            completedSteps = editSteps.size,
            totalSteps = editSteps.size,
            activeStage = if (isArabic) "جاهز للعرض والتصدير" else "Ready",
            cliCommand = cliCommand,
            apiSnippet = entryFile?.content?.lines()?.take(14)?.joinToString("\n").orEmpty(),
            promptNote = promptNote,
            files = files,
            selectedFilePath = entryFilePath,
            runLogs = buildList {
                add("[symphony] Built ${files.size} file(s) · Stack: $stackLabel")
                if (entryFilePath.isNotBlank()) add("[viewer] Opening entry file: $entryFilePath")
                if (hasPython) add("[colab-mcp] Ready to sync to Drive & run on Colab MCP")
                else add("[export] Ready to copy, push to GitHub, save to Drive, or export ZIP")
            },
            editSteps = editSteps,
            touchedFilePaths = files.map { it.path },
            isArabic = isArabic
        )
        val slug = sanitizeSlug(projectName, "dune_project")
        val zipAttachment = GeneratedFileAttachment(
            id = UUID.randomUUID().toString(),
            fileName = "$slug.zip",
            extension = "zip",
            mimeType = "application/zip",
            sizeLabel = "${(files.sumOf { it.content.length } / 1024).coerceAtLeast(1)} KB",
            badgeLabel = "ZIP",
            isZipArchive = true,
            zipEntries = files.associate { it.path to it.content }
        )
        return project to listOf(zipAttachment)
    }

    /** Infers canonical syntax/badge language id from file extension first, falling back to model label. */
    fun inferLanguageFromPath(path: String, declared: String = ""): String {
        val fileName = path.substringAfterLast('/').lowercase(Locale.ROOT)
        val ext = fileName.substringAfterLast('.', missingDelimiterValue = "")
        val byFile = when (fileName) {
            "cmakelists.txt" -> "cmake"
            "dockerfile" -> "dockerfile"
            "makefile" -> "makefile"
            "cargo.toml", "pyproject.toml", "wrangler.toml" -> "toml"
            else -> null
        }
        if (byFile != null) return byFile
        val byExt = when (ext) {
            "tsx" -> "tsx"
            "jsx" -> "jsx"
            "ts", "mts", "cts" -> "typescript"
            "js", "mjs", "cjs" -> "javascript"
            "py", "pyw" -> "python"
            "ipynb" -> "json"
            "cpp", "cc", "cxx", "hpp", "hh", "hxx" -> "cpp"
            "c", "h" -> "c"
            "rs" -> "rust"
            "go" -> "go"
            "kt", "kts" -> "kotlin"
            "java" -> "java"
            "swift" -> "swift"
            "dart" -> "dart"
            "cs" -> "csharp"
            "rb" -> "ruby"
            "php" -> "php"
            "sql" -> "sql"
            "sh", "bash", "zsh" -> "bash"
            "html", "htm" -> "html"
            "css", "scss", "sass" -> "css"
            "json" -> "json"
            "toml" -> "toml"
            "yaml", "yml" -> "yaml"
            "xml" -> "xml"
            "md", "markdown" -> "markdown"
            "vue" -> "vue"
            "svelte" -> "svelte"
            else -> null
        }
        if (byExt != null) return byExt
        return declared.trim().lowercase(Locale.ROOT).ifBlank { "text" }
    }

    /** Chooses the real primary source entry file instead of blindly opening index.html or README.md. */
    fun pickEntryFilePath(files: List<DevFileItem>, stackLabel: String): String {
        if (files.isEmpty()) return ""
        val preferredNames = listOf(
            "src/app.tsx", "src/app.jsx", "app.tsx", "app.jsx", "src/page.tsx", "app/page.tsx",
            "src/app.vue", "src/app.svelte", "src/main.tsx", "src/main.jsx", "src/index.tsx",
            "src/main.rs", "src/lib.rs", "main.rs",
            "src/main.cpp", "main.cpp", "src/main.cc", "main.cc", "src/main.c", "main.c",
            "main.py", "src/main.py", "app.py", "server.py", "main.go", "cmd/main.go",
            "src/main.kt", "main.kt", "mainactivity.kt", "src/main.java", "main.java",
            "main.swift", "contentview.swift", "lib/main.dart", "program.cs",
            "src/index.ts", "index.ts", "src/server.ts", "src/worker.js", "src/index.js", "index.js", "server.js"
        )
        for (target in preferredNames) {
            files.firstOrNull { it.path.equals(target, ignoreCase = true) }?.let { return it.path }
        }
        val sourceFile = files.firstOrNull { f ->
            val l = f.language.lowercase(Locale.ROOT)
            l in setOf("tsx", "jsx", "typescript", "javascript", "python", "cpp", "c", "rust", "go", "kotlin", "java", "swift", "dart", "csharp", "vue", "svelte") &&
                !f.path.endsWith("config.js", ignoreCase = true) &&
                !f.path.endsWith("config.ts", ignoreCase = true) &&
                !f.path.endsWith("config.mjs", ignoreCase = true)
        }
        if (sourceFile != null) return sourceFile.path

        val nonReadme = files.firstOrNull {
            !it.path.endsWith(".md", ignoreCase = true) && !it.path.endsWith(".html", ignoreCase = true)
        }
        if (nonReadme != null && !stackLabel.contains("html", ignoreCase = true)) return nonReadme.path
        return files.first().path
    }

    private fun inferStackLabel(files: List<DevFileItem>): String {
        val langs = files.map { it.language.lowercase(Locale.ROOT) }.toSet()
        return when {
            "tsx" in langs -> "React + TypeScript"
            "jsx" in langs -> "React + Vite"
            "rust" in langs -> "Rust"
            "cpp" in langs -> "C++"
            "c" in langs -> "C"
            "go" in langs -> "Go"
            "python" in langs -> "Python"
            "kotlin" in langs -> "Kotlin"
            "swift" in langs -> "Swift"
            "dart" in langs -> "Flutter / Dart"
            "csharp" in langs -> "C#"
            "java" in langs -> "Java"
            "vue" in langs -> "Vue"
            "svelte" in langs -> "Svelte"
            "typescript" in langs -> "TypeScript"
            "javascript" in langs -> "JavaScript"
            else -> "HTML / CSS / JS"
        }
    }

    private fun inferCliCommand(files: List<DevFileItem>, stackLabel: String, hasPython: Boolean): String {
        val paths = files.map { it.path.lowercase(Locale.ROOT) }
        return when {
            paths.any { it.endsWith("cargo.toml") } -> "cargo run"
            paths.any { it.endsWith("cmakelists.txt") } -> "cmake -B build && cmake --build build"
            paths.any { it.endsWith(".cpp") || it.endsWith(".cc") } -> "g++ -std=c++20 -O2 main.cpp -o app && ./app"
            paths.any { it.endsWith("go.mod") } || stackLabel.contains("Go", ignoreCase = true) -> "go run ."
            paths.any { it.endsWith("package.json") } -> "npm install && npm run dev"
            paths.any { it.endsWith("pubspec.yaml") } -> "flutter run"
            hasPython -> "python main.py"
            else -> "open index.html"
        }
    }

    fun enrichSellerListing(base: SellerListingData, jsonString: String): SellerListingData {
        val obj = JSONObject(jsonString)
        return base.copy(
            productName = obj.optString("productName").ifBlank { base.productName },
            description = obj.optString("description").ifBlank { base.description },
            tags = obj.optJSONArray("tags")?.toStringList().orEmpty().ifEmpty { base.tags }
        )
    }

    private fun JSONArray.toStringList(): List<String> = buildList {
        for (i in 0 until length()) {
            val v = optString(i).cleanNull()
            if (v.isNotEmpty()) add(v)
        }
    }

    private fun String.cleanNull(): String = if (this == "null") "" else trim()

    private fun sanitizeSlug(raw: String, fallback: String): String =
        raw.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(28)
            .ifBlank { fallback }
}
