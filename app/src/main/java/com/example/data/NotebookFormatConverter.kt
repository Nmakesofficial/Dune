package com.example.data

import com.example.model.DevAgentProject
import com.example.model.DevFileItem
import org.json.JSONArray
import org.json.JSONObject

/**
 * Converts between Dune [DevAgentProject] / Python files and standard Jupyter nbformat 4.5
 * `.ipynb` JSON notebooks compatible with Google Colab.
 */
object NotebookFormatConverter {

    fun isPythonOrNotebookProject(project: DevAgentProject): Boolean {
        val stack = project.stackLabel.lowercase()
        if (stack.contains("python") || stack.contains("colab") || stack.contains("jupyter") ||
            stack.contains("pytorch") || stack.contains("tensorflow") || stack.contains("pandas") ||
            stack.contains("scikit") || stack.contains("langchain") || stack.contains("fastapi")
        ) {
            return true
        }
        return project.files.any { f ->
            f.path.endsWith(".py", ignoreCase = true) ||
                f.path.endsWith(".ipynb", ignoreCase = true) ||
                f.language.equals("python", ignoreCase = true)
        }
    }

    fun fromDevProject(project: DevAgentProject): String {
        val existingIpynb = project.files.firstOrNull {
            it.path.endsWith(".ipynb", ignoreCase = true) && isValidNotebookJson(it.content)
        }
        if (existingIpynb != null) return existingIpynb.content

        val cells = JSONArray()

        // Title & summary markdown cell
        val intro = buildString {
            appendLine("# ${project.projectName}")
            if (project.summary.isNotBlank()) {
                appendLine()
                appendLine(project.summary.trim())
            }
            if (project.stackLabel.isNotBlank()) {
                appendLine()
                appendLine("**Stack:** `${project.stackLabel}` · Synced from Dune")
            }
        }.trim()
        cells.put(markdownCell(intro))

        // Install requirements cell if requirements.txt exists
        val reqFile = project.files.firstOrNull {
            it.path.substringAfterLast('/').equals("requirements.txt", ignoreCase = true)
        }
        if (reqFile != null) {
            val packages = reqFile.content.lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith("#") }
                .toList()
            if (packages.isNotEmpty()) {
                val pipSource = buildString {
                    append("%%writefile requirements.txt\n")
                    append(reqFile.content.trimEnd())
                    append("\n")
                }
                cells.put(codeCell(pipSource))
                cells.put(codeCell("!pip install -q -r requirements.txt"))
            }
        }

        // Write auxiliary non-main files via %%writefile so imports resolve inside Colab
        val entryPy = selectEntryPythonFile(project.files)
        project.files.forEach { file ->
            val fileName = file.path.substringAfterLast('/')
            when {
                file === reqFile -> Unit
                file === entryPy -> Unit
                file.path.endsWith(".md", ignoreCase = true) -> {
                    cells.put(markdownCell("## ${file.path}\n\n${file.content.trim()}"))
                }
                else -> {
                    val safeRelative = file.path.trimStart('/').replace("..", "_")
                    val cellSource = "%%writefile $safeRelative\n${file.content.trimEnd()}"
                    cells.put(codeCell(cellSource))
                }
            }
        }

        if (entryPy != null) {
            cells.put(codeCell("# ${entryPy.path}\n${entryPy.content.trimEnd()}"))
        }

        return wrapNotebookRoot(cells).toString(2)
    }

    fun fromPythonScript(title: String, sourceCode: String): String {
        val cells = JSONArray()
        if (title.isNotBlank()) {
            cells.put(markdownCell("# $title\n\nCreated in Dune & synced for Google Colab."))
        }
        cells.put(codeCell(sourceCode.trimEnd()))
        return wrapNotebookRoot(cells).toString(2)
    }

    /**
     * Extracts runnable Python code from either a `.py` file or an `.ipynb` notebook JSON payload.
     */
    fun extractRunnablePython(filePath: String, content: String): String {
        if (!filePath.endsWith(".ipynb", ignoreCase = true)) {
            return content
        }
        val parsed = runCatching { JSONObject(content) }.getOrNull() ?: return content
        val cells = parsed.optJSONArray("cells") ?: return content
        val chunks = mutableListOf<String>()
        for (i in 0 until cells.length()) {
            val cell = cells.optJSONObject(i) ?: continue
            if (cell.optString("cell_type") != "code") continue
            val rawSource = readCellSource(cell)
            val cleaned = rawSource.trim()
            if (cleaned.isNotEmpty()) {
                chunks += "# Cell ${i + 1}\n$cleaned"
            }
        }
        return if (chunks.isEmpty()) content else chunks.joinToString("\n\n")
    }

    fun isValidNotebookJson(raw: String): Boolean = runCatching {
        val obj = JSONObject(raw)
        obj.has("cells") && obj.optInt("nbformat", 0) >= 4
    }.getOrDefault(false)

    fun buildColabUrl(driveFileId: String): String =
        "https://colab.research.google.com/drive/$driveFileId"

    private fun selectEntryPythonFile(files: List<DevFileItem>): DevFileItem? {
        val pyFiles = files.filter {
            it.path.endsWith(".py", ignoreCase = true) || it.language.equals("python", ignoreCase = true)
        }
        if (pyFiles.isEmpty()) return null
        return pyFiles.firstOrNull {
            val name = it.path.substringAfterLast('/').lowercase()
            name == "main.py" || name == "app.py" || name == "run.py" || name == "train.py" || name == "notebook.py"
        } ?: pyFiles.last()
    }

    private fun readCellSource(cell: JSONObject): String {
        val arr = cell.optJSONArray("source")
        if (arr != null) {
            return buildString {
                for (i in 0 until arr.length()) {
                    append(arr.optString(i))
                }
            }
        }
        return cell.optString("source", "")
    }

    private fun wrapNotebookRoot(cells: JSONArray): JSONObject = JSONObject().apply {
        put("nbformat", 4)
        put("nbformat_minor", 5)
        put(
            "metadata",
            JSONObject().apply {
                put(
                    "colab",
                    JSONObject().apply {
                        put("provenance", JSONArray())
                    }
                )
                put(
                    "kernelspec",
                    JSONObject().apply {
                        put("name", "python3")
                        put("display_name", "Python 3")
                    }
                )
                put(
                    "language_info",
                    JSONObject().apply {
                        put("name", "python")
                    }
                )
            }
        )
        put("cells", cells)
    }

    private fun markdownCell(text: String): JSONObject = JSONObject().apply {
        put("cell_type", "markdown")
        put("metadata", JSONObject())
        put("source", splitLinesForNbformat(text))
    }

    private fun codeCell(code: String): JSONObject = JSONObject().apply {
        put("cell_type", "code")
        put("execution_count", JSONObject.NULL)
        put("metadata", JSONObject())
        put("outputs", JSONArray())
        put("source", splitLinesForNbformat(code))
    }

    private fun splitLinesForNbformat(text: String): JSONArray {
        val arr = JSONArray()
        val lines = text.lines()
        lines.forEachIndexed { idx, line ->
            val withNewline = if (idx < lines.lastIndex) "$line\n" else line
            arr.put(withNewline)
        }
        return arr
    }
}
