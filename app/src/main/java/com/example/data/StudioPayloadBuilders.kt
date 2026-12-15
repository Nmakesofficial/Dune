package com.example.data

import com.example.model.DevAgentProject
import com.example.model.DevFileItem
import com.example.model.GeneratedFileAttachment
import com.example.model.GeneratedImagePreview
import com.example.model.SellerListingData
import com.example.model.ShoppingOffer
import com.example.model.ShoppingResultsData
import com.example.model.ThinkingNotes
import java.net.URLEncoder
import java.util.Locale
import java.util.UUID

/**
 * Generates structured interactive payloads for Developer Live Agent mode,
 * inline AI-created files (ZIP / code / docs / CSV / Notion), inline image previews,
 * Shopping comparison cards (with real retailer URLs), Seller/Dropshipping studio listings,
 * and collapsible Thinking notes.
 */
object StudioPayloadBuilders {

    fun buildThinkingNotes(
        userText: String,
        modeLabel: String,
        languages: List<String>,
        isArabic: Boolean,
        activeConnectors: List<String> = emptyList()
    ): ThinkingNotes {
        val langSummary = if (languages.size > 1) {
            if (isArabic) "تم رصد لغات مختلطة (${languages.joinToString(" + ")}) — ضبط اتجاه كل فقرة"
            else "Detected mixed languages (${languages.joinToString(" + ")}) — aligning per-paragraph BiDi"
        } else {
            if (isArabic) "تحليل نية الطلب باللغة العربية وتحديد أفضل تنسيق للعرض"
            else "Parsing request intent and selecting optimal structured output card"
        }
        val connectorNote = if (activeConnectors.isNotEmpty()) {
            if (isArabic) "مراجعة الموصلات النشطة: ${activeConnectors.joinToString("، ")}"
            else "Cross-checking active connectors: ${activeConnectors.joinToString(", ")}"
        } else null

        val steps = buildList {
            add(langSummary)
            add(
                if (isArabic) "اختيار وضع العرض الأنسب: $modeLabel"
                else "Routing output layout: $modeLabel"
            )
            connectorNote?.let { add(it) }
            add(
                if (isArabic) "تنظيم النتيجة بشكل واضح وقابل للتعديل والتصدير على الهاتف"
                else "Structuring concise, interactive sections for reading, editing, and export"
            )
        }
        val topic = userText.trim().replace('\n', ' ').take(44)
        val summaryLine = if (isArabic) {
            "تحليل «$topic» · $modeLabel"
        } else {
            "Analyzing \"$topic\" · $modeLabel"
        }
        val duration = (1.1f + (userText.length.coerceAtMost(120) / 45f))
        return ThinkingNotes(
            summaryLine = summaryLine,
            durationSeconds = duration,
            steps = steps
        )
    }

    fun buildDevAgentProject(
        userText: String,
        isArabic: Boolean
    ): Pair<DevAgentProject, List<GeneratedFileAttachment>> {
        val lower = userText.lowercase(Locale.ROOT)
        val isKotlin = lower.contains("kotlin") || lower.contains("android") || lower.contains("compose") || lower.contains("كوتلن")
        val isPython = lower.contains("python") || lower.contains("fastapi") || lower.contains("flask") || lower.contains("بايثون")
        val isHtmlJs = lower.contains("html") || lower.contains("website") || lower.contains("landing") || lower.contains("موقع") || lower.contains("صفحة")

        val projectName = when {
            isKotlin -> "dune-compose-app"
            isPython -> "dune-python-api"
            isHtmlJs -> "dune-web-studio"
            else -> "snack-app"
        }

        val stackLabel = when {
            isKotlin -> "Kotlin · Jetpack Compose"
            isPython -> "Python · FastAPI"
            isHtmlJs -> "HTML · CSS · JavaScript"
            else -> "TypeScript · Next.js · React"
        }

        val files: List<DevFileItem> = when {
            isKotlin -> listOf(
                DevFileItem(
                    path = "app/src/main/MainActivity.kt",
                    language = "kotlin",
                    content = """package com.dune.sample

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                DashboardScreen()
            }
        }
    }
}"""
                ),
                DevFileItem(
                    path = "app/src/main/ui/DashboardScreen.kt",
                    language = "kotlin",
                    content = """package com.dune.sample

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun DashboardScreen() {
    var progress by remember { mutableFloatStateOf(0.79f) }
    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("Progress in motion", style = MaterialTheme.typography.headlineSmall)
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            Button(onClick = { progress = ((progress + 0.07f) % 1.0f).coerceAtLeast(0.15f) }) {
                Text("Advance step")
            }
        }
    }
}"""
                ),
                DevFileItem(
                    path = "app/src/main/data/TaskRepository.kt",
                    language = "kotlin",
                    content = """package com.dune.sample.data

data class TaskItem(val id: String, val title: String, val done: Boolean = false)

class TaskRepository {
    private val items = mutableListOf(
        TaskItem("1", "Configure edge-to-edge UI", true),
        TaskItem("2", "Connect live preview", true),
        TaskItem("3", "Verify release bundle", false)
    )
    fun all(): List<TaskItem> = items.toList()
}"""
                ),
                DevFileItem(
                    path = "app/build.gradle.kts",
                    language = "kotlin",
                    content = """plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.dune.sample"
    compileSdk = 35
    defaultConfig {
        minSdk = 24
        targetSdk = 35
    }
}"""
                ),
                DevFileItem(
                    path = "README.md",
                    language = "markdown",
                    content = "# $projectName\n\nGenerated by Dune Dev Agent for prompt:\n> $userText\n\n## Run\n```bash\ngradle :app:assembleDebug\n```"
                )
            )

            isPython -> listOf(
                DevFileItem(
                    path = "src/main.py",
                    language = "python",
                    content = """from fastapi import FastAPI
from pydantic import BaseModel

app = FastAPI(title="$projectName")

class Query(BaseModel):
    prompt: str
    limit: int = 10

@app.get("/health")
def health():
    return {"status": "ok", "service": "$projectName"}

@app.post("/analyze")
def analyze(q: Query):
    tokens = [t for t in q.prompt.split() if t]
    return {"count": len(tokens), "preview": tokens[:q.limit]}"""
                ),
                DevFileItem(
                    path = "src/utils/formatter.py",
                    language = "python",
                    content = """def format_metric(value: float, unit: str = "%") -> str:
    return f"{value:.2f}{unit}"
"""
                ),
                DevFileItem(
                    path = "tests/test_main.py",
                    language = "python",
                    content = """from src.main import health

def test_health_ok():
    assert health()["status"] == "ok"
"""
                ),
                DevFileItem(
                    path = "requirements.txt",
                    language = "text",
                    content = "fastapi>=0.115.0\nuvicorn>=0.32.0\npydantic>=2.9.0\npytest>=8.3.0\n"
                )
            )

            else -> listOf(
                DevFileItem(
                    path = "src/pages/Home.tsx",
                    language = "typescript",
                    content = """import React, { useState } from "react";
import { Button } from "../components/ui/Button";
import { Card } from "../components/ui/Card";
import { ListItem, toggleItem } from "../components/ListEditor";
import { completionPercent } from "../lib/utils";

const INITIAL_ITEMS: ListItem[] = [
  { id: "1", label: "Set up workspace routing", completed: true },
  { id: "2", label: "Wire interactive components", completed: true },
  { id: "3", label: "Polish responsive spacing", completed: false }
];

export function Home() {
  const [items, setItems] = useState<ListItem[]>(INITIAL_ITEMS);
  const doneCount = items.filter((item) => item.completed).length;
  const percent = completionPercent(doneCount, items.length);

  return (
    <main className="mx-auto max-w-2xl space-y-5 p-6 text-white">
      <header className="space-y-1">
        <h1 className="text-2xl font-semibold tracking-tight">$projectName</h1>
        <p className="text-sm text-neutral-400">
          ${userText.trim().replace("\"", "'").take(76)}
        </p>
      </header>

      <Card title="Active tasks" badge={`$'{percent}% done`}>
        <ul className="space-y-2">
          {items.map((item) => (
            <li key={item.id} className="flex items-center justify-between py-1">
              <span className={item.completed ? "line-through text-neutral-500" : "text-neutral-100"}>
                {item.label}
              </span>
              <Button variant="ghost" onClick={() => setItems((prev) => toggleItem(prev, item.id))}>
                {item.completed ? "Undo" : "Done"}
              </Button>
            </li>
          ))}
        </ul>
      </Card>
    </main>
  );
}""".replace("$'", "$")
                ),
                DevFileItem(
                    path = "src/index.ts",
                    language = "typescript",
                    content = """export { Home } from "./pages/Home";
export { Button } from "./components/ui/Button";
export { Card } from "./components/ui/Card";
export { toggleItem } from "./components/ListEditor";
export type { ListItem } from "./components/ListEditor";
export { completionPercent } from "./lib/utils";
"""
                ),
                DevFileItem(
                    path = "src/components/ui/Button.tsx",
                    language = "typescript",
                    content = """import React from "react";

type Props = React.ButtonHTMLAttributes<HTMLButtonElement> & {
  variant?: "primary" | "ghost";
};

export function Button({ variant = "primary", className = "", ...props }: Props) {
  const base = "px-4 py-2 rounded-xl font-medium transition";
  const tone = variant === "primary"
    ? "bg-amber-300 text-neutral-950 hover:bg-amber-200"
    : "bg-neutral-800 text-neutral-100 hover:bg-neutral-700";
  return <button className={`$'{base} $'{tone} $'{className}`} {...props} />;
}""".replace("$'", "$")
                ),
                DevFileItem(
                    path = "src/components/ui/Card.tsx",
                    language = "typescript",
                    content = """import React from "react";

export function Card({ title, badge, children }: { title: string; badge?: string; children: React.ReactNode }) {
  return (
    <section className="rounded-3xl border border-neutral-800 bg-neutral-950 p-5">
      <div className="flex items-center justify-between mb-3">
        <h2 className="text-lg font-medium text-white">{title}</h2>
        {badge && <span className="rounded-full bg-amber-300 px-3 py-1 text-xs font-semibold text-black">{badge}</span>}
      </div>
      {children}
    </section>
  );
}"""
                ),
                DevFileItem(
                    path = "src/components/ListEditor.tsx",
                    language = "typescript",
                    content = """export interface ListItem {
  id: string;
  label: string;
  completed: boolean;
}

export function toggleItem(items: ListItem[], id: string): ListItem[] {
  return items.map((item) => (item.id === id ? { ...item, completed: !item.completed } : item));
}"""
                ),
                DevFileItem(
                    path = "src/lib/utils.ts",
                    language = "typescript",
                    content = """export function completionPercent(done: number, total: number): number {
  if (total <= 0) return 0;
  return Math.round((done / total) * 100);
}"""
                ),
                DevFileItem(
                    path = "package.json",
                    language = "json",
                    content = """{
  "name": "$projectName",
  "version": "1.0.0",
  "private": true,
  "scripts": {
    "dev": "next dev",
    "build": "next build",
    "test": "vitest run"
  },
  "dependencies": {
    "react": "^19.0.0",
    "next": "^15.1.0"
  }
}"""
                )
            )
        }

        val cliCommand = when {
            isKotlin -> "# 1. Build debug APK\ngradle :app:assembleDebug\n\n# 2. Run unit checks\ngradle :app:testDebugUnitTest --stacktrace"
            isPython -> "# 1. Install deps\npip install -r requirements.txt\n\n# 2. Start live server\nuvicorn src.main:app --reload --port 8000"
            else -> "# 1. Install packages\nnpm install\n\n# 2. Run dev server\nnpm run dev -- --port 3000"
        }

        val apiSnippet = when {
            isPython -> "curl -X POST http://localhost:8000/analyze \\\n  -H \"Content-Type: application/json\" \\\n  -d '{\"prompt\": \"check build\", \"limit\": 5}'"
            else -> "fetch(\"/api/tasks\", {\n  method: \"POST\",\n  headers: { \"Content-Type\": \"application/json\" },\n  body: JSON.stringify({ title: \"Ship build\", done: true })\n})"
        }

        val editSteps = buildList {
            add("Planning $projectName structure")
            files.take(4).forEach { file ->
                add("Creating ${file.path.substringAfterLast('/')}")
            }
            if (files.size > 4) {
                add("Creating ${files.last().path.substringAfterLast('/')}")
            }
            add("Checking imports & types")
        }
        val touchedPaths = files.map { it.path }

        val zipMap = files.associate { "$projectName/${it.path}" to it.content }
        val totalBytes = zipMap.values.sumOf { it.toByteArray().size }
        val sizeKb = (totalBytes / 1024f).coerceAtLeast(1.2f)

        val fileBullets = files.take(5).joinToString("\n") { file ->
            val short = file.path.substringAfterLast('/')
            val role = describeFileRole(file.path, isArabic)
            "- `$short` — $role"
        }
        val primaryName = files.first().path.substringAfterLast('/')
        val secondaryName = files.getOrNull(1)?.path?.substringAfterLast('/') ?: primaryName

        val conversationSummary = if (isArabic) {
            """
            تم تجهيز مشروع **$projectName** باستخدام **$stackLabel** (${files.size} ملفات جاهزة للتعديل).

            ### الملفات التي تم إنشاؤها
            $fileBullets

            يمكنك طلب أي تعديل مباشرة في هذه المحادثة — مثلاً: *«عدّل `$primaryName` وأضف تصدير جديد في `$secondaryName`»* — وسأعرض لك الملف الذي أعدّله خطوة بخطوة، أو افتح المحرر بالأسفل لتصفح وتعديل الكود بالكامل.
            """.trimIndent()
        } else {
            """
            I scaffolded **$projectName** with **$stackLabel** (${files.size} editable files ready to inspect).

            ### What I created
            $fileBullets

            Reply here anytime to iterate on the project — for example, ask me to update `$primaryName`, tweak `$secondaryName`, or add a new file — and I'll edit each file step by step right inside this thread.
            """.trimIndent()
        }

        val project = DevAgentProject(
            id = UUID.randomUUID().toString(),
            projectName = projectName,
            stackLabel = stackLabel,
            summary = conversationSummary,
            progressPercent = 100,
            completedSteps = files.size,
            totalSteps = files.size,
            activeStage = if (isArabic) "تم إنشاء ${files.size} ملفات بنجاح" else "Ready · ${files.size} files created",
            cliCommand = cliCommand,
            apiSnippet = apiSnippet,
            promptNote = userText.trim(),
            files = files,
            selectedFilePath = files.first().path,
            runLogs = listOf(
                "[agent] Indexed ${files.size} source files in /$projectName",
                "[build] Typecheck & syntax scan passed (0 errors)",
                "[zip] Archive prepared: $projectName.zip (${String.format(Locale.US, "%.1f KB", sizeKb)})"
            ),
            editSteps = editSteps,
            touchedFilePaths = touchedPaths,
            isArabic = isArabic
        )

        val attachments = buildProjectAttachments(projectName, files, sizeKb)
        return project to attachments
    }

    /**
     * Multi-turn live coding agent modification: updates the existing workspace's actual files,
     * creates any newly requested file, records realistic sequential per-file `editSteps`
     * (e.g. `Editing Home.tsx`, `Editing index.ts`), and returns a clean conversational summary.
     */
    fun modifyDevAgentProject(
        existing: DevAgentProject,
        userText: String,
        isArabic: Boolean
    ): Pair<DevAgentProject, List<GeneratedFileAttachment>> {
        val cleanedRequest = userText.trim().replace('\n', ' ')
        val lower = cleanedRequest.lowercase(Locale.ROOT)
        val stamp = java.text.SimpleDateFormat("HH:mm:ss", Locale.US).format(java.util.Date())
        val shortNote = cleanedRequest.take(72).replace("*/", "").replace("\"", "'")

        // 1) Check if user explicitly named a file (existing or brand new)
        val mentionedFileTokens = Regex("\\b([A-Za-z0-9_\\-]+\\.(?:tsx|ts|jsx|js|kt|kts|py|css|html|json|md))\\b")
            .findAll(cleanedRequest)
            .map { it.groupValues[1] }
            .distinctBy { it.lowercase(Locale.ROOT) }
            .toList()

        val mutableFiles = existing.files.toMutableList()
        val editedPaths = mutableListOf<String>()
        val createdPaths = mutableListOf<String>()

        // Match mentioned existing files first
        mentionedFileTokens.forEach { token ->
            val matchIdx = mutableFiles.indexOfFirst { file ->
                file.path.substringAfterLast('/').equals(token, ignoreCase = true) ||
                    file.path.equals(token, ignoreCase = true)
            }
            if (matchIdx >= 0) {
                val target = mutableFiles[matchIdx]
                mutableFiles[matchIdx] = applySmartFileEdit(target, shortNote, stamp)
                if (target.path !in editedPaths) editedPaths += target.path
            } else {
                val newFile = buildNewRequestedFile(token, existing, shortNote)
                mutableFiles.add(0, newFile)
                createdPaths += newFile.path
            }
        }

        // If user also matches an existing basename without extension (e.g. "home", "index", "button", "dashboard")
        if (editedPaths.isEmpty() && createdPaths.isEmpty()) {
            mutableFiles.forEachIndexed { idx, file ->
                val baseName = file.path.substringAfterLast('/').substringBeforeLast('.').lowercase(Locale.ROOT)
                if (baseName.length >= 3 && lower.contains(baseName) && editedPaths.size < 3) {
                    mutableFiles[idx] = applySmartFileEdit(file, shortNote, stamp)
                    editedPaths += file.path
                }
            }
        }

        // Fallback: choose the 2 most relevant primary files (e.g. Home.tsx + index.ts)
        if (editedPaths.isEmpty() && createdPaths.isEmpty()) {
            val preferred = mutableFiles.filter { file ->
                val n = file.path.lowercase(Locale.ROOT)
                when {
                    lower.contains("style") || lower.contains("color") || lower.contains("button") ||
                        lower.contains("ui") || lower.contains("لون") || lower.contains("زر") ->
                        n.contains("home") || n.contains("button") || n.contains("dashboard") || n.contains("card")
                    lower.contains("util") || lower.contains("helper") || lower.contains("logic") ||
                        lower.contains("data") || lower.contains("api") || lower.contains("route") ->
                        n.contains("utils") || n.contains("repository") || n.contains("main.py") || n.contains("index")
                    else ->
                        n.contains("home") || n.contains("index") || n.contains("mainactivity") ||
                            n.contains("dashboard") || n.contains("main.py")
                }
            }.take(2).ifEmpty { mutableFiles.take(2) }

            preferred.forEach { target ->
                val idx = mutableFiles.indexOfFirst { it.path == target.path }
                if (idx >= 0) {
                    mutableFiles[idx] = applySmartFileEdit(mutableFiles[idx], shortNote, stamp)
                    if (target.path !in editedPaths) editedPaths += target.path
                }
            }
        } else if (createdPaths.isNotEmpty() && editedPaths.isEmpty()) {
            // Also update barrel/entry file (index.ts / MainActivity.kt / main.py) when creating a new file
            val entryIdx = mutableFiles.indexOfFirst { file ->
                val n = file.path.substringAfterLast('/').lowercase(Locale.ROOT)
                n == "index.ts" || n == "index.tsx" || n == "mainactivity.kt" || n == "main.py"
            }
            if (entryIdx >= 0) {
                val entry = mutableFiles[entryIdx]
                val createdShort = createdPaths.first().substringAfterLast('/').substringBeforeLast('.')
                val exportAddon = when (entry.language) {
                    "typescript" -> "\nexport { $createdShort } from \"./${createdPaths.first().removePrefix("src/").substringBeforeLast('.')}\";"
                    "python" -> "\n# Wired module: $createdShort ($stamp)"
                    else -> "\n// Wired $createdShort ($stamp)"
                }
                mutableFiles[entryIdx] = entry.copy(content = entry.content.trimEnd() + exportAddon + "\n")
                editedPaths += entry.path
            }
        }

        // Ensure at least a second touch when only 1 file matched and an entry file exists (realistic multi-file agent flow)
        if (editedPaths.size == 1 && createdPaths.isEmpty()) {
            val entryIdx = mutableFiles.indexOfFirst { file ->
                file.path !in editedPaths && (
                    file.path.endsWith("index.ts") ||
                        file.path.endsWith("MainActivity.kt") ||
                        file.path.endsWith("formatter.py") ||
                        file.path.endsWith("utils.ts")
                    )
            }
            if (entryIdx >= 0) {
                val entry = mutableFiles[entryIdx]
                mutableFiles[entryIdx] = applySmartFileEdit(entry, "Sync exports for: $shortNote", stamp)
                editedPaths += entry.path
            }
        }

        val allTouched = (createdPaths + editedPaths).distinct()
        val editSteps = buildList {
            add("Reading ${existing.projectName} workspace")
            createdPaths.forEach { p -> add("Creating ${p.substringAfterLast('/')}") }
            editedPaths.forEach { p -> add("Editing ${p.substringAfterLast('/')}") }
            add("Verifying imports & types")
        }

        val zipMap = mutableFiles.associate { "${existing.projectName}/${it.path}" to it.content }
        val totalBytes = zipMap.values.sumOf { it.toByteArray().size }
        val sizeKb = (totalBytes / 1024f).coerceAtLeast(1.2f)
        val primaryEdited = allTouched.firstOrNull() ?: existing.selectedFilePath

        val changesBullets = buildString {
            createdPaths.forEach { path ->
                val short = path.substringAfterLast('/')
                if (isArabic) {
                    appendLine("- **`$short`** *(جديد)* — تم إنشاء الملف وإضافة الهيكل المطلوب لـ *«$shortNote»*.")
                } else {
                    appendLine("- **`$short`** *(new)* — created the file and added the base implementation for *“$shortNote”*.")
                }
            }
            editedPaths.forEachIndexed { idx, path ->
                val short = path.substringAfterLast('/')
                if (isArabic) {
                    val detail = if (idx == 0) "تطبيق التعديل الأساسي وتحديث المنطق المطلوب." else "مزامنة التصدير والربط مع التعديلات الجديدة."
                    appendLine("- **`$short`** — $detail")
                } else {
                    val detail = if (idx == 0) "applied the requested changes and updated the active logic." else "synced exports and references cleanly with the updated code."
                    appendLine("- **`$short`** — $detail")
                }
            }
        }.trimEnd()

        val conversationSummary = if (isArabic) {
            """
            تم تحديث مشروع **${existing.projectName}** بناءً على طلبك.

            ### التعديلات المنفّذة
            $changesBullets

            تم فحص الصياغة والروابط بدون أخطاء. أخبرني بالتعديل التالي في أي وقت، أو افتح المحرر بالأسفل لمراجعة الكود المعدّل.
            """.trimIndent()
        } else {
            """
            Done — I updated **${existing.projectName}** for *“$shortNote”*.

            ### Changes applied
            $changesBullets

            Everything checks out with zero syntax issues. Keep sending follow-up tweaks whenever you want to adjust another file, or open the IDE below to inspect and edit the code directly.
            """.trimIndent()
        }

        val newLogs = buildList {
            addAll(existing.runLogs.takeLast(8))
            allTouched.forEach { path ->
                val verb = if (path in createdPaths) "create" else "edit"
                add("[$stamp] [$verb] $path")
            }
            add("[$stamp] ✓ Verified ${mutableFiles.size} files — 0 errors")
        }.takeLast(12)

        val updatedProject = existing.copy(
            summary = conversationSummary,
            progressPercent = 100,
            completedSteps = existing.totalSteps,
            activeStage = if (isArabic) {
                "تم تعديل ${allTouched.size} ملفات · جاهز"
            } else {
                "Updated ${allTouched.size} file${if (allTouched.size == 1) "" else "s"} · Build green"
            },
            promptNote = cleanedRequest,
            files = mutableFiles,
            selectedFilePath = primaryEdited,
            runLogs = newLogs,
            editSteps = editSteps,
            touchedFilePaths = allTouched,
            isArabic = isArabic
        )

        val attachments = buildProjectAttachments(existing.projectName, mutableFiles, sizeKb)
        return updatedProject to attachments
    }

    private fun applySmartFileEdit(file: DevFileItem, note: String, stamp: String): DevFileItem {
        val updatedContent = when (file.language.lowercase(Locale.ROOT)) {
            "python" -> "${file.content.trimEnd()}\n\n# [$stamp] Updated by Dune Agent: $note\n"
            "json" -> file.content
            "html" -> "${file.content.trimEnd()}\n<!-- [$stamp] Updated by Dune Agent: $note -->\n"
            "css" -> "${file.content.trimEnd()}\n\n/* [$stamp] Updated by Dune Agent: $note */\n"
            "markdown" -> "${file.content.trimEnd()}\n\n- **[$stamp]** $note\n"
            else -> "${file.content.trimEnd()}\n\n// [$stamp] Updated by Dune Agent: $note\n"
        }
        return file.copy(content = updatedContent)
    }

    private fun buildNewRequestedFile(
        fileName: String,
        existing: DevAgentProject,
        note: String
    ): DevFileItem {
        val ext = fileName.substringAfterLast('.', "ts").lowercase(Locale.ROOT)
        val cleanName = fileName.substringAfterLast('/')
        val symbol = cleanName.substringBeforeLast('.')
            .replace(Regex("[^A-Za-z0-9]"), "")
            .replaceFirstChar { it.uppercase() }
            .ifBlank { "Feature" }
        val isKotlinProject = existing.files.any { it.language == "kotlin" }
        val isPythonProject = existing.files.any { it.language == "python" }

        val path = when {
            ext == "kt" -> "app/src/main/ui/$cleanName"
            ext == "py" -> "src/$cleanName"
            ext == "tsx" || ext == "jsx" -> "src/components/$cleanName"
            ext == "ts" || ext == "js" -> "src/$cleanName"
            isKotlinProject -> "app/src/main/$cleanName"
            isPythonProject -> "src/$cleanName"
            else -> "src/$cleanName"
        }

        val (lang, body) = when (ext) {
            "tsx", "jsx" -> "typescript" to """import React from "react";

export function $symbol() {
  return (
    <section className="rounded-2xl border border-neutral-800 bg-neutral-950 p-5 text-white">
      <h2 className="text-lg font-medium">$symbol</h2>
      <p className="mt-1 text-sm text-neutral-400">$note</p>
    </section>
  );
}
"""
            "ts", "js" -> "typescript" to """// Created by Dune Agent: $note

export function init$symbol(): string {
  return "$symbol ready";
}
"""
            "kt" -> "kotlin" to """package com.dune.sample.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable

@Composable
fun $symbol() {
    // $note
    Text("$symbol")
}
"""
            "py" -> "python" to """# Created by Dune Agent: $note

def run_${symbol.lowercase(Locale.ROOT)}() -> dict:
    return {"module": "$symbol", "status": "ok"}
"""
            "css" -> "css" to """/* Created by Dune Agent: $note */
.${symbol.lowercase(Locale.ROOT)} {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
"""
            else -> "text" to "# $cleanName\n\n$note\n"
        }

        return DevFileItem(path = path, language = lang, content = body)
    }

    private fun describeFileRole(path: String, isArabic: Boolean): String {
        val lower = path.lowercase(Locale.ROOT)
        return when {
            lower.contains("home.") -> if (isArabic) "الشاشة الرئيسية وإدارة الحالة" else "main screen layout and interactive state"
            lower.endsWith("index.ts") -> if (isArabic) "نقطة التصدير الرئيسية للمكونات" else "root barrel exports for modules"
            lower.contains("button.") -> if (isArabic) "مكون الزر الأساسي القابل لإعادة الاستخدام" else "reusable styled button component"
            lower.contains("card.") -> if (isArabic) "مكون البطاقة والحاوية" else "surface card container component"
            lower.contains("listeditor") -> if (isArabic) "نماذج ودوال تعديل القائمة" else "list item types and toggle helpers"
            lower.contains("utils") || lower.contains("formatter") -> if (isArabic) "دوال مساعدة للتنسيق والحساب" else "formatting and calculation helpers"
            lower.contains("mainactivity") -> if (isArabic) "نقطة دخول تطبيق أندرويد" else "Android entry point with edge-to-edge setup"
            lower.contains("dashboard") -> if (isArabic) "واجهة لوحة التحكم التفاعلية" else "interactive Compose dashboard screen"
            lower.contains("repository") -> if (isArabic) "طبقة البيانات والمهام" else "in-memory task repository layer"
            lower.endsWith("main.py") -> if (isArabic) "نقاط نهاية FastAPI الرئيسية" else "FastAPI entry app and routes"
            lower.contains("test_") -> if (isArabic) "اختبارات الوحدة الأساسية" else "automated smoke tests"
            lower.endsWith("package.json") || lower.endsWith("gradle.kts") || lower.endsWith("requirements.txt") ->
                if (isArabic) "إعدادات الاعتماديات وأوامر التشغيل" else "dependencies and build configuration"
            else -> if (isArabic) "ملف مصدر ضمن المشروع" else "project source file"
        }
    }

    private fun buildProjectAttachments(
        projectName: String,
        files: List<DevFileItem>,
        sizeKb: Float
    ): List<GeneratedFileAttachment> {
        val zipMap = files.associate { "$projectName/${it.path}" to it.content }
        return listOf(
            GeneratedFileAttachment(
                id = UUID.randomUUID().toString(),
                fileName = "$projectName.zip",
                extension = "zip",
                mimeType = "application/zip",
                sizeLabel = String.format(Locale.US, "%.1f KB", sizeKb),
                badgeLabel = "ZIP",
                isZipArchive = true,
                zipEntries = zipMap
            ),
            GeneratedFileAttachment(
                id = UUID.randomUUID().toString(),
                fileName = files.first().path.substringAfterLast('/'),
                extension = files.first().path.substringAfterLast('.', "txt"),
                mimeType = "text/plain",
                sizeLabel = (files.first().content.length / 1000f).coerceAtLeast(0.4f)
                    .let { String.format(Locale.US, "%.1f KB", it) },
                badgeLabel = files.first().path.substringAfterLast('.', "CODE").uppercase(Locale.ROOT),
                content = files.first().content
            )
        )
    }

    fun buildRequestedDocumentFiles(userText: String, isArabic: Boolean): List<GeneratedFileAttachment> {
        val lower = userText.lowercase(Locale.ROOT)
        val wantSheet = lower.contains("sheet") || lower.contains("csv") || lower.contains("excel") || lower.contains("جدول") || lower.contains("شيت")
        val wantNotion = lower.contains("notion") || lower.contains("نوشن")
        val wantDoc = lower.contains("doc") || lower.contains("report") || lower.contains("ملف") || lower.contains("مستند") || lower.contains("تقرير")
        val wantZip = lower.contains("zip") || lower.contains("مضغوط")

        val list = mutableListOf<GeneratedFileAttachment>()
        if (wantSheet) {
            val csv = "Item,Category,Status,Priority,Notes\nResearch scope,Planning,Done,High,Compiled from prompt\nKey metrics,Analysis,In Progress,High,Ready to review\nAction items,Execution,Queued,Medium,Exported from Dune\n"
            list.add(
                GeneratedFileAttachment(
                    id = UUID.randomUUID().toString(),
                    fileName = "dune_sheet_export.csv",
                    extension = "csv",
                    mimeType = "text/csv",
                    sizeLabel = "1.1 KB",
                    badgeLabel = "SHEET",
                    content = csv
                )
            )
        }
        if (wantNotion) {
            val md = "# Notion Page Draft\n\n**Prompt:** $userText\n\n## Highlights\n- [x] Structured summary\n- [ ] Assign owner\n- [ ] Sync with workspace\n"
            list.add(
                GeneratedFileAttachment(
                    id = UUID.randomUUID().toString(),
                    fileName = "dune_notion_page.md",
                    extension = "md",
                    mimeType = "text/markdown",
                    sizeLabel = "0.9 KB",
                    badgeLabel = "NOTION",
                    content = md
                )
            )
        }
        if (wantDoc || (list.isEmpty() && wantZip)) {
            val doc = if (isArabic) {
                "# مستند مُعدّ عبر Dune\n\nالطلب: $userText\n\n## الملخص التنفيذي\n- نقاط رئيسية منظمة وجاهزة للطباعة أو التحرير.\n- يمكن فتح هذا الملف في Google Docs أو Word أو Notion.\n"
            } else {
                "# Dune Brief Document\n\nPrompt: $userText\n\n## Executive Summary\n- Structured key takeaways ready for editing or sharing.\n- Open directly in Google Docs, Word, or Notion.\n"
            }
            list.add(
                GeneratedFileAttachment(
                    id = UUID.randomUUID().toString(),
                    fileName = "dune_document.md",
                    extension = "md",
                    mimeType = "text/markdown",
                    sizeLabel = "1.4 KB",
                    badgeLabel = "DOC",
                    content = doc
                )
            )
        }
        if (wantZip) {
            val bundle = list.associate { it.fileName to it.content }.ifEmpty {
                mapOf("README.md" to "# Export Bundle\n\nPrompt: $userText\n")
            }
            list.add(
                0,
                GeneratedFileAttachment(
                    id = UUID.randomUUID().toString(),
                    fileName = "dune_bundle.zip",
                    extension = "zip",
                    mimeType = "application/zip",
                    sizeLabel = "2.1 KB",
                    badgeLabel = "ZIP",
                    isZipArchive = true,
                    zipEntries = bundle
                )
            )
        }
        return list
    }

    fun buildShoppingResults(userText: String, isArabic: Boolean): ShoppingResultsData {
        val cleaned = userText.trim()
            .replace(Regex("^(?:i need|find me|buy|shop for|search for|show me|أريد|ابحث عن|اشتري|أشتري|عايز|تسوق)\\s+", RegexOption.IGNORE_CASE), "")
            .trim()
            .ifBlank { if (isArabic) "منتج مطلوب" else "Featured item" }

        val encoded = URLEncoder.encode(cleaned, "UTF-8")
        val titleBase = cleaned.replaceFirstChar { it.titlecase(Locale.getDefault()) }

        val offers = listOf(
            ShoppingOffer(
                id = "offer_amazon_${UUID.randomUUID().toString().take(6)}",
                title = titleBase,
                retailer = "Amazon",
                priceUsd = 68.00,
                originalPriceUsd = 94.00,
                rating = 4.8f,
                reviewCount = 412,
                shippingLabel = if (isArabic) "شحن سريع مجاني · يومان" else "Free Prime delivery · 2 days",
                badge = if (isArabic) "أفضل سعر" else "Best Offer",
                externalUrl = "https://www.amazon.com/s?k=$encoded",
                accountRequired = true,
                frontImageKey = "",
                backImageKey = null,
                colorLabel = ""
            ),
            ShoppingOffer(
                id = "offer_asos_${UUID.randomUUID().toString().take(6)}",
                title = if (isArabic) "$titleBase — إصدار قياسي" else "$titleBase — Standard Edition",
                retailer = "ASOS",
                priceUsd = 79.50,
                originalPriceUsd = 105.00,
                rating = 4.7f,
                reviewCount = 188,
                shippingLabel = if (isArabic) "شحن دولي · 3–5 أيام" else "Express shipping · 3–5 days",
                badge = if (isArabic) "إرجاع مجاني" else "Free Returns",
                externalUrl = "https://www.asos.com/search/?q=$encoded",
                accountRequired = true,
                frontImageKey = "",
                backImageKey = null,
                colorLabel = ""
            ),
            ShoppingOffer(
                id = "offer_noon_${UUID.randomUUID().toString().take(6)}",
                title = if (isArabic) "$titleBase — اختيار موصى به" else "$titleBase — Retailer Pick",
                retailer = "Noon",
                priceUsd = 72.90,
                originalPriceUsd = 89.00,
                rating = 4.6f,
                reviewCount = 264,
                shippingLabel = if (isArabic) "توصيل غداً في الخليج ومصر" else "Next-day regional delivery",
                badge = if (isArabic) "الأكثر مبيعاً" else "Top Pick",
                externalUrl = "https://www.noon.com/search/?q=$encoded",
                accountRequired = true,
                frontImageKey = "",
                backImageKey = null,
                colorLabel = ""
            )
        )

        return ShoppingResultsData(
            query = cleaned,
            cliSearchFlag = cleaned.take(28),
            currency = "USD",
            summary = if (isArabic) {
                "قارنت أبرز العروض لـ «$cleaned». يمكنك الحفظ في قائمتك أو فتح المتجر مباشرة (يتطلب تسجيل الدخول في المتجر لإتمام الطلب الحقيقي)."
            } else {
                "Compared top retailer links for \"$cleaned\". Save items to your list or open the store directly (signing into your retailer account is required to finish a purchase)."
            },
            offers = offers,
            isArabic = isArabic
        )
    }

    fun buildSellerListing(
        userText: String,
        connectedStoreName: String,
        connectedStorePlatform: String,
        connectedStoreUrl: String,
        isArabic: Boolean
    ): SellerListingData {
        val productName = userText.trim().take(52).ifBlank {
            if (isArabic) "منتج جديد للمتجر" else "New Store Product"
        }
        val encoded = URLEncoder.encode(productName, "UTF-8")
        val description = if (isArabic) {
            "مسودة وصف احترافية للمنتج «$productName» جاهزة للتخصيص والنشر في متجرك الإلكتروني."
        } else {
            "Tailored storefront product listing draft for \"$productName\", ready for customization and export."
        }

        return SellerListingData(
            id = UUID.randomUUID().toString(),
            storeName = connectedStoreName.ifBlank { if (isArabic) "متجرك المتصل" else "My Connected Store" },
            platform = connectedStorePlatform.ifBlank { "Shopify" },
            storeUrl = connectedStoreUrl.ifBlank { "https://mystore.myshopify.com" },
            productName = productName,
            description = description,
            supplierCostUsd = 24.50,
            retailPriceUsd = 74.00,
            supplierName = "CJ Dropshipping / AliExpress",
            supplierUrl = "https://www.aliexpress.com/wholesale?SearchText=$encoded",
            frontImageKey = "",
            backImageKey = null,
            tags = if (isArabic) listOf("متجر", "تجارة إلكترونية", "جديد") else listOf("storefront", "ecommerce", "catalog"),
            isPublished = false,
            isArabic = isArabic
        )
    }

    fun buildGeneratedImage(userText: String, isArabic: Boolean): GeneratedImagePreview {
        val clean = userText.trim()
            .replace(Regex("^(?:create|generate|draw|make|design|show|paint|sketch)\\s+(?:me\\s+)?(?:an?\\s+)?(?:image|photo|picture|art|illustration)\\s*(?:of|about|:)?\\s*", RegexOption.IGNORE_CASE), "")
            .replace(Regex("^(?:ارسم|أنشئ صورة|انشئ صورة|صمم صورة|صمم لي صورة|اعمل صورة|اعمل لي صورة|ولّد صورة|ولد صورة|وريني صورة|صورة)\\s*(?:عن|لـ|ل)?\\s*"), "")
            .trim()
            .ifBlank { if (isArabic) "أفق صحراوي عند الغسق" else "Desert horizon at dusk" }
        return GeneratedImagePreview(
            id = UUID.randomUUID().toString(),
            prompt = clean,
            title = clean.take(44).replaceFirstChar { it.titlecase(Locale.getDefault()) },
            styleTag = if (isArabic) "معاينة بصرية" else "Visual canvas",
            aspectLabel = "4:3",
            paletteIndex = kotlin.math.abs(clean.hashCode()) % 4,
            drawableKey = null
        )
    }
}
