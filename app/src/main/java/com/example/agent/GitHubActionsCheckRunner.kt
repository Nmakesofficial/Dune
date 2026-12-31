package com.example.agent

import com.example.data.ConnectorResult
import com.example.data.ExternalConnectorCredentials
import com.example.data.GitHubBranchPolicy
import com.example.data.GitHubConnectorService
import com.example.model.DevFileItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

data class GitHubActionsTarget(
    val owner: String,
    val repo: String,
    val branch: String = "",
    val defaultBranch: String = "main"
)

fun interface RemoteCheckRunner {
    suspend fun runCheck(
        workspace: ProjectWorkspace,
        target: GitHubActionsTarget?
    ): AgentCheckResult
}

/**
 * Real remote build/type check backed by GitHub Actions:
 * 1. Pushes current workspace files safely onto a non-main branch (`dune/agent-<project>`).
 * 2. Finds the triggered workflow run for that commit SHA (or polls briefly until registered).
 * 3. Waits for completion and extracts failed job/step names and real error lines from GitHub.
 * 4. Redacts tokens/secrets before returning output to the model or UI.
 *
 * NEVER fakes success when GitHub is disconnected, unconfigured, or lacks a workflow file.
 */
class GitHubActionsCheckRunner(
    private val apiBaseUrl: String = DEFAULT_API_BASE,
    private val tokenProvider: () -> String? = { ExternalConnectorCredentials.gitHubToken },
    private val pushFilesFn: (suspend (
        token: String,
        owner: String,
        repo: String,
        branch: String,
        files: List<DevFileItem>,
        commitMessage: String,
        defaultBranch: String
    ) -> ConnectorResult<PushedCommitRef>)? = null,
    private val maxPollAttempts: Int = 18,
    private val pollDelayMs: Long = 5_000L,
    private val httpClient: OkHttpClient = defaultHttpClient()
) : RemoteCheckRunner {

    data class PushedCommitRef(
        val branch: String,
        val commitSha: String,
        val repoUrl: String
    )

    private val defaultGitHubService = GitHubConnectorService()

    override suspend fun runCheck(
        workspace: ProjectWorkspace,
        target: GitHubActionsTarget?
    ): AgentCheckResult = withContext(Dispatchers.IO) {
        val token = tokenProvider()?.trim().orEmpty()
        if (token.isBlank()) {
            return@withContext AgentCheckResult(
                ok = false,
                status = "unconfigured",
                summary = "GitHub is not connected. Connect GitHub (with repo + workflow permissions) in Connectors to run real GitHub Actions checks.",
                errors = listOf("Missing GitHub token — remote build check was NOT executed.")
            )
        }
        val owner = target?.owner?.trim().orEmpty()
        val repo = target?.repo?.trim().orEmpty()
        if (!SAFE_SEGMENT.matches(owner) || !SAFE_SEGMENT.matches(repo)) {
            return@withContext AgentCheckResult(
                ok = false,
                status = "unconfigured",
                summary = "No GitHub repository configured for run_check. Set owner/repo in the Agent panel to execute real GitHub Actions checks.",
                errors = listOf("Unconfigured repository target — remote build check was NOT executed.")
            )
        }

        val files = workspace.exportAllDevFiles()
        if (files.isEmpty()) {
            return@withContext AgentCheckResult(
                ok = false,
                status = "error",
                summary = "Workspace has no files to verify.",
                errors = listOf("Empty workspace.")
            )
        }

        val defaultBranch = target?.defaultBranch?.ifBlank { "main" } ?: "main"
        val safeBranch = GitHubBranchPolicy.chooseTargetBranch(
            projectName = "agent-${workspace.safeProjectId}",
            defaultBranch = defaultBranch,
            requestedBranch = target?.branch.orEmpty(),
            allowMainBranch = false,
            reuseExistingPreferred = true
        )

        val pushResult = try {
            if (pushFilesFn != null) {
                pushFilesFn.invoke(
                    token,
                    owner,
                    repo,
                    safeBranch,
                    files,
                    "agent(check): verify ${workspace.safeProjectId}",
                    defaultBranch
                )
            } else {
                when (
                    val res = defaultGitHubService.pushFiles(
                        token = token,
                        owner = owner,
                        repo = repo,
                        branch = safeBranch,
                        files = files,
                        commitMessage = "agent(check): verify ${workspace.safeProjectId}",
                        defaultBranch = defaultBranch,
                        allowMainBranch = false
                    )
                ) {
                    is ConnectorResult.Success -> ConnectorResult.Success(
                        PushedCommitRef(
                            branch = res.data.branch,
                            commitSha = res.data.commitSha,
                            repoUrl = res.data.repoUrl
                        )
                    )
                    is ConnectorResult.Error -> res
                }
            }
        } catch (e: Exception) {
            return@withContext AgentCheckResult(
                ok = false,
                status = "error",
                summary = "Failed pushing files to GitHub for verification: ${redactSecrets(e.message.orEmpty(), token)}",
                errors = listOf(redactSecrets(e.javaClass.simpleName, token)),
                branch = safeBranch
            )
        }

        val pushed = when (pushResult) {
            is ConnectorResult.Success -> pushResult.data
            is ConnectorResult.Error -> return@withContext AgentCheckResult(
                ok = false,
                status = "error",
                summary = "GitHub push failed: ${redactSecrets(pushResult.message, token)}",
                errors = listOf(redactSecrets(pushResult.message, token)),
                branch = safeBranch
            )
        }

        // Poll workflow runs for the pushed commit SHA (or branch if SHA is unavailable).
        var runJson: JSONObject? = null
        for (attempt in 1..maxPollAttempts) {
            val found = fetchLatestWorkflowRun(token, owner, repo, pushed.branch, pushed.commitSha)
            if (found != null) {
                runJson = found
                val status = found.optString("status")
                if (status == "completed") break
            } else if (attempt >= 3) {
                return@withContext AgentCheckResult(
                    ok = false,
                    status = "unconfigured",
                    summary = "Files were pushed to branch '${pushed.branch}', but no GitHub Actions workflow run was triggered. Add a .github/workflows/*.yml check file to enable real remote builds.",
                    errors = listOf("No GitHub Actions workflow run started for commit ${pushed.commitSha.take(8)}."),
                    runUrl = pushed.repoUrl,
                    branch = pushed.branch
                )
            }
            if (attempt < maxPollAttempts) {
                delay(pollDelayMs)
            }
        }

        val run = runJson ?: return@withContext AgentCheckResult(
            ok = false,
            status = "error",
            summary = "Timed out waiting for GitHub Actions run on branch '${pushed.branch}'.",
            errors = listOf("Polling timed out before workflow completed."),
            runUrl = pushed.repoUrl,
            branch = pushed.branch
        )

        val runId = run.optLong("id")
        val status = run.optString("status")
        val conclusion = run.optString("conclusion")
        val runUrl = run.optString("html_url").ifBlank { pushed.repoUrl }
        val workflowName = run.optString("name").ifBlank { "GitHub Actions" }

        if (status != "completed") {
            return@withContext AgentCheckResult(
                ok = false,
                status = "error",
                summary = "Workflow '$workflowName' is still $status. Re-run check later or inspect on GitHub.",
                errors = listOf("Workflow did not complete within polling window (status=$status)."),
                runUrl = runUrl,
                branch = pushed.branch,
                workflowName = workflowName
            )
        }

        if (conclusion == "success") {
            return@withContext AgentCheckResult(
                ok = true,
                status = "passed",
                summary = "GitHub Actions '$workflowName' passed on branch '${pushed.branch}' (${pushed.commitSha.take(7)}).",
                runUrl = runUrl,
                branch = pushed.branch,
                workflowName = workflowName
            )
        }

        val failureDetails = fetchFailureDetails(token, owner, repo, runId)
            .map { redactSecrets(it, token) }
        val summary = "GitHub Actions '$workflowName' failed (conclusion=${conclusion.ifBlank { "unknown" }}) on branch '${pushed.branch}'."
        AgentCheckResult(
            ok = false,
            status = "failed",
            summary = summary,
            errors = failureDetails.ifEmpty { listOf("Check failed with conclusion '$conclusion'. Inspect $runUrl") },
            runUrl = runUrl,
            branch = pushed.branch,
            workflowName = workflowName
        )
    }

    private fun fetchLatestWorkflowRun(
        token: String,
        owner: String,
        repo: String,
        branch: String,
        commitSha: String
    ): JSONObject? {
        val query = if (commitSha.isNotBlank()) {
            "head_sha=$commitSha&per_page=5"
        } else {
            "branch=$branch&per_page=5"
        }
        val body = httpGet("$apiBaseUrl/repos/$owner/$repo/actions/runs?$query", token) ?: return null
        val runs = JSONObject(body).optJSONArray("workflow_runs") ?: return null
        if (runs.length() == 0) return null
        return runs.optJSONObject(0)
    }

    private fun fetchFailureDetails(
        token: String,
        owner: String,
        repo: String,
        runId: Long
    ): List<String> {
        if (runId <= 0L) return emptyList()
        val body = httpGet("$apiBaseUrl/repos/$owner/$repo/actions/runs/$runId/jobs?per_page=30", token)
            ?: return emptyList()
        val jobs = JSONObject(body).optJSONArray("jobs") ?: return emptyList()
        val errors = mutableListOf<String>()
        for (i in 0 until jobs.length()) {
            val job = jobs.optJSONObject(i) ?: continue
            val jobConclusion = job.optString("conclusion")
            if (jobConclusion != "failure" && jobConclusion != "cancelled" && jobConclusion != "timed_out") continue
            val jobName = job.optString("name", "job")
            val steps = job.optJSONArray("steps")
            var foundStep = false
            if (steps != null) {
                for (j in 0 until steps.length()) {
                    val step = steps.optJSONObject(j) ?: continue
                    if (step.optString("conclusion") == "failure") {
                        foundStep = true
                        errors.add("$jobName → step '${step.optString("name")}' failed")
                    }
                }
            }
            if (!foundStep) {
                errors.add("$jobName ($jobConclusion)")
            }
            // Fetch job annotations / check-run errors when available.
            val jobId = job.optLong("id")
            if (jobId > 0L) {
                val annBody = httpGet("$apiBaseUrl/repos/$owner/$repo/check-runs/$jobId/annotations?per_page=15", token)
                if (annBody != null) {
                    runCatching {
                        val arr = org.json.JSONArray(annBody)
                        for (k in 0 until minOf(arr.length(), 10)) {
                            val a = arr.optJSONObject(k) ?: continue
                            val path = a.optString("path")
                            val line = a.optInt("start_line")
                            val msg = a.optString("message").trim().take(220)
                            if (msg.isNotBlank()) {
                                errors.add(if (path.isNotBlank() && line > 0) "$path:$line: $msg" else msg)
                            }
                        }
                    }
                }
            }
        }
        return errors.take(20)
    }

    private fun httpGet(url: String, token: String): String? = try {
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", "DuneProjectAgent/1.0")
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) null else resp.body?.string()
        }
    } catch (_: IOException) {
        null
    }

    companion object {
        const val DEFAULT_API_BASE = "https://api.github.com"
        private val SAFE_SEGMENT = Regex("^[A-Za-z0-9._-]{1,100}$")
        private val TOKEN_PATTERN = Regex("(gh[pousr]_[A-Za-z0-9_]{12,}|github_pat_[A-Za-z0-9_]{16,}|Bearer\\s+[A-Za-z0-9._-]{12,})")

        fun redactSecrets(text: String, activeToken: String = ""): String {
            var out = text
            if (activeToken.length >= 6) {
                out = out.replace(activeToken, "[REDACTED]")
            }
            return out.replace(TOKEN_PATTERN, "[REDACTED]")
        }

        private fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }
}
