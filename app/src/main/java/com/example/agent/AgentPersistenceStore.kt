package com.example.agent

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Atomic JSON persistence for agent runs so interrupted/killed tasks resume cleanly.
 * Never writes OAuth tokens, PATs, or secrets to disk.
 */
class AgentPersistenceStore(
    private val rootBaseDir: File
) {
    private val activePointerFile: File
        get() = File(rootBaseDir, ACTIVE_PROJECT_FILE).also { it.parentFile?.mkdirs() }

    fun saveActiveProjectId(projectId: String) {
        val safe = ProjectWorkspace.sanitizeProjectId(projectId)
        writeAtomically(activePointerFile, safe)
    }

    fun loadActiveProjectId(): String? = runCatching {
        if (!activePointerFile.exists()) return null
        activePointerFile.readText(Charsets.UTF_8).trim().takeIf { it.isNotBlank() }
    }.getOrNull()

    fun save(workspace: ProjectWorkspace, state: AgentPersistedState) {
        val json = serialize(state)
        writeAtomically(workspace.internalStateFile(), json.toString())
        saveActiveProjectId(workspace.safeProjectId)
    }

    fun load(workspace: ProjectWorkspace): AgentPersistedState? {
        val file = workspace.internalStateFile()
        if (!file.exists()) return null
        return runCatching {
            deserialize(JSONObject(file.readText(Charsets.UTF_8)))
        }.getOrNull()
    }

    fun listSavedProjectIds(): List<String> {
        val dirs = rootBaseDir.listFiles()?.filter { it.isDirectory } ?: return emptyList()
        return dirs.filter { File(it, ".agent_state.json").exists() }
            .sortedByDescending { File(it, ".agent_state.json").lastModified() }
            .map { it.name }
    }

    private fun serialize(s: AgentPersistedState): JSONObject = JSONObject()
        .put("projectId", s.projectId)
        .put("projectName", s.projectName)
        .put("prompt", s.prompt)
        .put("phase", s.phase.name)
        .put("stepCount", s.stepCount)
        .put("estimatedTokensUsed", s.estimatedTokensUsed)
        .put("rolledUpSummary", s.rolledUpSummary)
        .put("finalSummary", s.finalSummary ?: JSONObject.NULL)
        .put("lastError", s.lastError ?: JSONObject.NULL)
        .put("lastSnapshotId", s.lastSnapshotId ?: JSONObject.NULL)
        .put("gitHubOwner", s.gitHubOwner)
        .put("gitHubRepo", s.gitHubRepo)
        .put("gitHubBranch", s.gitHubBranch)
        .put("updatedAtMillis", s.updatedAtMillis)
        .put(
            "plan",
            JSONArray().apply {
                s.plan.forEach { t ->
                    put(
                        JSONObject()
                            .put("id", t.id)
                            .put("title", t.title)
                            .put("status", t.status.name)
                            .put("notes", t.notes)
                    )
                }
            }
        )
        .put(
            "steps",
            JSONArray().apply {
                s.steps.takeLast(60).forEach { st ->
                    put(
                        JSONObject()
                            .put("index", st.index)
                            .put("kind", st.kind.name)
                            .put("title", st.title.take(160))
                            .put("detail", st.detail.take(800))
                            .put("toolName", st.toolName ?: JSONObject.NULL)
                            .put("success", st.success)
                            .put("durationMs", st.durationMs)
                            .put("timestampMillis", st.timestampMillis)
                    )
                }
            }
        )
        .put(
            "diffs",
            JSONArray().apply {
                s.diffs.takeLast(40).forEach { d ->
                    put(
                        JSONObject()
                            .put("id", d.id)
                            .put("path", d.path)
                            .put("changeType", d.changeType)
                            .put("addedLines", d.addedLines)
                            .put("removedLines", d.removedLines)
                            .put("unifiedDiff", d.unifiedDiff.take(4_000))
                            .put("timestampMillis", d.timestampMillis)
                    )
                }
            }
        )
        .put(
            "recentTranscript",
            JSONArray().apply {
                s.recentTranscript.takeLast(24).forEach { tr ->
                    put(
                        JSONObject()
                            .put("role", tr.role)
                            .put("text", tr.text.take(3_000))
                            .put("toolName", tr.toolName ?: JSONObject.NULL)
                    )
                }
            }
        )
        .put(
            "lastCheckResult",
            s.lastCheckResult?.let { c ->
                JSONObject()
                    .put("ok", c.ok)
                    .put("status", c.status)
                    .put("summary", c.summary)
                    .put("runUrl", c.runUrl ?: JSONObject.NULL)
                    .put("branch", c.branch ?: JSONObject.NULL)
                    .put("workflowName", c.workflowName ?: JSONObject.NULL)
                    .put("errors", JSONArray().apply { c.errors.take(20).forEach { put(it) } })
            } ?: JSONObject.NULL
        )

    private fun deserialize(o: JSONObject): AgentPersistedState {
        val plan = buildList {
            val arr = o.optJSONArray("plan") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val p = arr.optJSONObject(i) ?: continue
                add(
                    AgentPlanTask(
                        id = p.optString("id"),
                        title = p.optString("title"),
                        status = AgentTaskStatus.entries.firstOrNull { it.name == p.optString("status") }
                            ?: AgentTaskStatus.PENDING,
                        notes = p.optString("notes")
                    )
                )
            }
        }
        val steps = buildList {
            val arr = o.optJSONArray("steps") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val st = arr.optJSONObject(i) ?: continue
                add(
                    AgentStepRecord(
                        index = st.optInt("index"),
                        kind = AgentStepKind.entries.firstOrNull { it.name == st.optString("kind") }
                            ?: AgentStepKind.TOOL,
                        title = st.optString("title"),
                        detail = st.optString("detail"),
                        toolName = st.optStringOrNull("toolName"),
                        success = st.optBoolean("success", true),
                        durationMs = st.optLong("durationMs", 0L),
                        timestampMillis = st.optLong("timestampMillis", 0L)
                    )
                )
            }
        }
        val diffs = buildList {
            val arr = o.optJSONArray("diffs") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val d = arr.optJSONObject(i) ?: continue
                add(
                    AgentFileDiff(
                        id = d.optString("id"),
                        path = d.optString("path"),
                        changeType = d.optString("changeType", "EDITED"),
                        addedLines = d.optInt("addedLines"),
                        removedLines = d.optInt("removedLines"),
                        unifiedDiff = d.optString("unifiedDiff"),
                        timestampMillis = d.optLong("timestampMillis", 0L)
                    )
                )
            }
        }
        val transcript = buildList {
            val arr = o.optJSONArray("recentTranscript") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val tr = arr.optJSONObject(i) ?: continue
                add(
                    AgentTranscriptEntry(
                        role = tr.optString("role"),
                        text = tr.optString("text"),
                        toolName = tr.optStringOrNull("toolName")
                    )
                )
            }
        }
        val checkObj = o.optJSONObject("lastCheckResult")
        val check = checkObj?.let { c ->
            val errs = buildList {
                val arr = c.optJSONArray("errors") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val e = arr.optString(i)
                    if (e.isNotBlank()) add(e)
                }
            }
            AgentCheckResult(
                ok = c.optBoolean("ok", false),
                status = c.optString("status", "error"),
                summary = c.optString("summary"),
                errors = errs,
                runUrl = c.optStringOrNull("runUrl"),
                branch = c.optStringOrNull("branch"),
                workflowName = c.optStringOrNull("workflowName")
            )
        }
        return AgentPersistedState(
            projectId = o.optString("projectId"),
            projectName = o.optString("projectName"),
            prompt = o.optString("prompt"),
            phase = AgentRunPhase.entries.firstOrNull { it.name == o.optString("phase") }
                ?: AgentRunPhase.IDLE,
            stepCount = o.optInt("stepCount", 0),
            estimatedTokensUsed = o.optInt("estimatedTokensUsed", 0),
            plan = plan,
            steps = steps,
            diffs = diffs,
            rolledUpSummary = o.optString("rolledUpSummary"),
            recentTranscript = transcript,
            finalSummary = o.optStringOrNull("finalSummary"),
            lastError = o.optStringOrNull("lastError"),
            lastCheckResult = check,
            lastSnapshotId = o.optStringOrNull("lastSnapshotId"),
            gitHubOwner = o.optString("gitHubOwner"),
            gitHubRepo = o.optString("gitHubRepo"),
            gitHubBranch = o.optString("gitHubBranch"),
            updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis())
        )
    }

    private fun JSONObject.optStringOrNull(key: String): String? {
        if (!has(key) || isNull(key)) return null
        return optString(key).takeIf { it.isNotBlank() && it != "null" }
    }

    private fun writeAtomically(dest: File, content: String) {
        dest.parentFile?.mkdirs()
        val tmp = File(dest.parentFile, ".${dest.name}.tmp")
        tmp.writeText(content, Charsets.UTF_8)
        if (dest.exists()) dest.delete()
        if (!tmp.renameTo(dest)) {
            tmp.copyTo(dest, overwrite = true)
            tmp.delete()
        }
    }

    companion object {
        private const val ACTIVE_PROJECT_FILE = ".active_project_id"
    }
}
