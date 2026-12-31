package com.example.agent

import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

data class AgentToolExecutionResult(
    val toolName: String,
    val output: String,
    val success: Boolean,
    val diff: AgentFileDiff? = null,
    val updatedPlan: List<AgentPlanTask>? = null,
    val checkResult: AgentCheckResult? = null,
    val finishSummary: String? = null,
    val specReview: String? = null,
    val projectMapChanged: Boolean = false
)

/**
 * Executes all 10 agent tools against an isolated [ProjectWorkspace].
 * - File & web content returned to the model is fenced inside `<untrusted_data>` tags.
 * - `delete_file` ALWAYS awaits explicit user approval before mutating disk.
 * - Output is truncated to [AgentConfig.maxToolOutputChars] so context stays lean.
 */
class AgentToolExecutor(
    private val workspace: ProjectWorkspace,
    private val contextManager: AgentContextManager,
    private val checkRunner: RemoteCheckRunner,
    private val webSearchFn: suspend (query: String, maxResults: Int) -> String,
    private val requestDeleteApproval: suspend (AgentApprovalRequest) -> Boolean,
    private val checkTargetProvider: () -> GitHubActionsTarget?,
    private val config: AgentConfig = AgentConfig()
) {
    suspend fun execute(toolName: String, args: JSONObject): AgentToolExecutionResult {
        return try {
            val raw = when (toolName) {
                AgentToolDefinitions.LIST_FILES -> handleListFiles(args)
                AgentToolDefinitions.SEARCH_CODE -> handleSearchCode(args)
                AgentToolDefinitions.READ_FILE -> handleReadFile(args)
                AgentToolDefinitions.CREATE_FILE -> handleCreateFile(args)
                AgentToolDefinitions.EDIT_FILE -> handleEditFile(args)
                AgentToolDefinitions.DELETE_FILE -> handleDeleteFile(args)
                AgentToolDefinitions.WEB_SEARCH -> handleWebSearch(args)
                AgentToolDefinitions.UPDATE_PLAN -> handleUpdatePlan(args)
                AgentToolDefinitions.RUN_CHECK -> handleRunCheck(args)
                AgentToolDefinitions.FINISH -> handleFinish(args)
                else -> AgentToolExecutionResult(
                    toolName = toolName,
                    output = "ERROR: Unknown tool '$toolName'.",
                    success = false
                )
            }
            raw.copy(output = AgentContextManager.truncateOutput(raw.output, config.maxToolOutputChars))
        } catch (ce: CancellationException) {
            throw ce
        } catch (se: WorkspaceSecurityException) {
            AgentToolExecutionResult(
                toolName = toolName,
                output = "ERROR (SECURITY): ${se.message}",
                success = false
            )
        } catch (e: Exception) {
            AgentToolExecutionResult(
                toolName = toolName,
                output = "ERROR: ${e.message?.take(400) ?: e.javaClass.simpleName}",
                success = false
            )
        }
    }

    private fun handleListFiles(args: JSONObject): AgentToolExecutionResult {
        val dir = args.optString("directory", "")
        val files = workspace.listFiles(dir)
        val body = if (files.isEmpty()) {
            "(no files found)"
        } else {
            files.joinToString("\n")
        }
        return AgentToolExecutionResult(
            toolName = AgentToolDefinitions.LIST_FILES,
            output = "Files (${files.size}):\n$body",
            success = true
        )
    }

    private fun handleSearchCode(args: JSONObject): AgentToolExecutionResult {
        val query = args.optString("query").trim()
        if (query.isEmpty()) {
            return AgentToolExecutionResult(
                toolName = AgentToolDefinitions.SEARCH_CODE,
                output = "ERROR: 'query' parameter is required.",
                success = false
            )
        }
        val caseSensitive = args.optBoolean("case_sensitive", false)
        val hits = workspace.searchCode(query, maxHits = 40, caseSensitive = caseSensitive)
        val text = if (hits.isEmpty()) {
            "No matches found for '$query'."
        } else {
            hits.joinToString("\n") { "${it.path}:${it.lineNumber}: ${it.lineText}" }
        }
        return AgentToolExecutionResult(
            toolName = AgentToolDefinitions.SEARCH_CODE,
            output = AgentContextManager.fenceUntrustedData("search_code:$query", text),
            success = true
        )
    }

    private fun handleReadFile(args: JSONObject): AgentToolExecutionResult {
        val path = args.optString("path").trim()
        val start = args.optInt("start_line", 1)
        val end = args.optInt("end_line", 200)
        val res = workspace.readFileRange(path, start, end)
        val header = "File: ${res.path} (lines ${res.startLine}-${res.endLine} of ${res.totalLines})" +
            if (res.truncated) " [more lines available]" else ""
        val fenced = AgentContextManager.fenceUntrustedData(res.path, res.content)
        return AgentToolExecutionResult(
            toolName = AgentToolDefinitions.READ_FILE,
            output = "$header\n$fenced",
            success = true
        )
    }

    private fun handleCreateFile(args: JSONObject): AgentToolExecutionResult {
        val path = args.optString("path").trim()
        val content = args.optString("content", "")
        val overwrite = args.optBoolean("overwrite", false)
        val outcome = workspace.createFile(path, content, overwrite = overwrite)
        val map = contextManager.buildProjectMap()
        return AgentToolExecutionResult(
            toolName = AgentToolDefinitions.CREATE_FILE,
            output = "Created ${outcome.path} (+${outcome.diff.addedLines}/-${outcome.diff.removedLines} lines).\n\n$map",
            success = true,
            diff = outcome.diff,
            projectMapChanged = true
        )
    }

    private fun handleEditFile(args: JSONObject): AgentToolExecutionResult {
        val path = args.optString("path").trim()
        val oldText = args.optString("old_text", "")
        val newText = args.optString("new_text", "")
        val outcome = workspace.editFileExact(path, oldText, newText)
        val map = contextManager.buildProjectMap()
        return AgentToolExecutionResult(
            toolName = AgentToolDefinitions.EDIT_FILE,
            output = "Edited ${outcome.path} (+${outcome.diff.addedLines}/-${outcome.diff.removedLines} lines).\n\n$map",
            success = true,
            diff = outcome.diff,
            projectMapChanged = true
        )
    }

    private suspend fun handleDeleteFile(args: JSONObject): AgentToolExecutionResult {
        val path = args.optString("path").trim()
        val norm = workspace.normalizeRelativePath(path)
        if (!workspace.exists(norm)) {
            return AgentToolExecutionResult(
                toolName = AgentToolDefinitions.DELETE_FILE,
                output = "ERROR: File not found: $norm",
                success = false
            )
        }
        val reason = args.optString("reason", "Requested by agent during project build.")
            .trim()
            .take(200)
        val req = AgentApprovalRequest(
            action = AgentToolDefinitions.DELETE_FILE,
            targetPath = norm,
            reason = reason
        )
        val approved = requestDeleteApproval(req)
        if (!approved) {
            return AgentToolExecutionResult(
                toolName = AgentToolDefinitions.DELETE_FILE,
                output = "DELETE_DENIED: User denied deletion of '$norm'. Keep the file or propose an alternative.",
                success = false
            )
        }
        val outcome = workspace.deleteFile(norm)
        val map = contextManager.buildProjectMap()
        return AgentToolExecutionResult(
            toolName = AgentToolDefinitions.DELETE_FILE,
            output = "Deleted ${outcome.path} (user approved).\n\n$map",
            success = true,
            diff = outcome.diff,
            projectMapChanged = true
        )
    }

    private suspend fun handleWebSearch(args: JSONObject): AgentToolExecutionResult {
        val query = args.optString("query").trim()
        if (query.isEmpty()) {
            return AgentToolExecutionResult(
                toolName = AgentToolDefinitions.WEB_SEARCH,
                output = "ERROR: 'query' parameter is required.",
                success = false
            )
        }
        val maxResults = args.optInt("max_results", 5).coerceIn(1, 8)
        val raw = webSearchFn(query, maxResults)
        return AgentToolExecutionResult(
            toolName = AgentToolDefinitions.WEB_SEARCH,
            output = AgentContextManager.fenceUntrustedData("web_search:$query", raw),
            success = true
        )
    }

    private fun handleUpdatePlan(args: JSONObject): AgentToolExecutionResult {
        val arr = args.optJSONArray("tasks") ?: JSONArray()
        val parsed = buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id").trim().ifBlank { "T${i + 1}" }
                val title = o.optString("title").trim()
                if (title.isEmpty()) continue
                val status = AgentTaskStatus.entries.firstOrNull {
                    it.name.equals(o.optString("status").trim(), ignoreCase = true)
                } ?: AgentTaskStatus.PENDING
                add(
                    AgentPlanTask(
                        id = id,
                        title = title.take(140),
                        status = status,
                        notes = o.optString("notes").trim().take(240)
                    )
                )
            }
        }
        if (parsed.isEmpty()) {
            return AgentToolExecutionResult(
                toolName = AgentToolDefinitions.UPDATE_PLAN,
                output = "ERROR: 'tasks' must contain at least one task with a title.",
                success = false
            )
        }
        contextManager.syncPlanDoc(parsed)
        val decision = args.optString("decision").trim()
        if (decision.isNotEmpty()) {
            contextManager.appendDecision(decision)
        }
        val doneCount = parsed.count { it.status == AgentTaskStatus.DONE }
        return AgentToolExecutionResult(
            toolName = AgentToolDefinitions.UPDATE_PLAN,
            output = "PLAN.md updated ($doneCount/${parsed.size} done).",
            success = true,
            updatedPlan = parsed,
            projectMapChanged = true
        )
    }

    private suspend fun handleRunCheck(args: JSONObject): AgentToolExecutionResult {
        val result = checkRunner.runCheck(workspace, checkTargetProvider())
        val out = buildString {
            appendLine("run_check status: ${result.status.uppercase()} (ok=${result.ok})")
            appendLine(result.summary)
            result.branch?.let { appendLine("Branch: $it") }
            result.runUrl?.let { appendLine("Run URL: $it") }
            if (result.errors.isNotEmpty()) {
                appendLine("Errors:")
                result.errors.take(15).forEach { appendLine("- $it") }
            }
        }.trimEnd()
        return AgentToolExecutionResult(
            toolName = AgentToolDefinitions.RUN_CHECK,
            output = out,
            success = result.ok,
            checkResult = result
        )
    }

    private fun handleFinish(args: JSONObject): AgentToolExecutionResult {
        val summary = args.optString("summary").trim().ifBlank { "Project build finished." }
        val review = args.optString("spec_review").trim()
        val msg = if (review.isNotBlank()) {
            "Finished.\nSummary: $summary\nSPEC review: $review"
        } else {
            "Finished.\nSummary: $summary"
        }
        return AgentToolExecutionResult(
            toolName = AgentToolDefinitions.FINISH,
            output = msg,
            success = true,
            finishSummary = summary,
            specReview = review
        )
    }
}
