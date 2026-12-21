package com.example.data

import android.content.Context
import com.example.model.AiTaskCategory
import com.example.model.AiTaskRunRecord
import com.example.model.AiTaskRunStatus
import com.example.model.WebsiteMcpSite
import com.example.model.WebsiteMcpTool
import com.example.security.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

data class SavedAiTaskData(
    val websites: List<WebsiteMcpSite> = emptyList(),
    val runs: List<AiTaskRunRecord> = emptyList()
)

/**
 * Per-account durable store for Website MCP endpoint metadata and AI Task run history.
 *
 * Security: MCP bearer tokens are intentionally NEVER written to disk here; they live strictly
 * in process memory inside [WebsiteMcpTokenRegistry] for the active session.
 */
class AiTaskStore(context: Context) {

    private val dir = File(context.applicationContext.filesDir, DIR_NAME)

    suspend fun load(uid: String?): SavedAiTaskData = withContext(Dispatchers.IO) {
        val file = fileFor(uid ?: LOCAL_SCOPE_KEY)
        if (!file.exists()) return@withContext SavedAiTaskData()
        try {
            val root = JSONObject(file.readText(Charsets.UTF_8))
            val sitesArr = root.optJSONArray("websites") ?: JSONArray()
            val runsArr = root.optJSONArray("runs") ?: JSONArray()

            val websites = buildList {
                for (i in 0 until sitesArr.length()) {
                    val obj = sitesArr.optJSONObject(i) ?: continue
                    runCatching { siteFromJson(obj) }.getOrNull()?.let(::add)
                }
            }
            val runs = buildList {
                for (i in 0 until runsArr.length()) {
                    val obj = runsArr.optJSONObject(i) ?: continue
                    runCatching { runFromJson(obj) }.getOrNull()?.let(::add)
                }
            }.sortedByDescending { it.timestampMillis }.take(MAX_RUNS)

            SavedAiTaskData(websites = websites, runs = runs)
        } catch (e: Exception) {
            AppLog.w(TAG, "Could not load AI task store: ${e.javaClass.simpleName}")
            SavedAiTaskData()
        }
    }

    suspend fun save(uid: String?, data: SavedAiTaskData) = withContext(Dispatchers.IO) {
        try {
            dir.mkdirs()
            val root = JSONObject()
                .put("version", 1)
                .put("websites", JSONArray().also { arr ->
                    data.websites.take(MAX_WEBSITES).forEach { arr.put(siteToJson(it)) }
                })
                .put("runs", JSONArray().also { arr ->
                    data.runs.take(MAX_RUNS).forEach { arr.put(runToJson(it)) }
                })
            val target = fileFor(uid ?: LOCAL_SCOPE_KEY)
            val tmp = File(dir, target.name + ".tmp")
            tmp.writeText(root.toString(), Charsets.UTF_8)
            if (!tmp.renameTo(target)) {
                target.delete()
                tmp.renameTo(target)
            }
        } catch (e: Exception) {
            AppLog.w(TAG, "Could not save AI task store: ${e.javaClass.simpleName}")
        }
    }

    suspend fun clear(uid: String?) = withContext(Dispatchers.IO) {
        runCatching { fileFor(uid ?: LOCAL_SCOPE_KEY).delete() }
        Unit
    }

    private fun fileFor(scopeKey: String): File {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(scopeKey.toByteArray(Charsets.UTF_8))
        val name = digest.joinToString("") { "%02x".format(it) }.take(40)
        return File(dir, "$name.json")
    }

    private fun siteToJson(site: WebsiteMcpSite): JSONObject = JSONObject()
        .put("id", site.id)
        .put("name", site.name)
        .put("siteUrl", site.siteUrl)
        .put("mcpEndpointUrl", site.mcpEndpointUrl)
        .put("isBuiltByDune", site.isBuiltByDune)
        .put("lastConnectedAt", site.lastConnectedAtMillis ?: 0L)
        .put("lastStatus", site.lastStatus.orEmpty())
        .put("tools", JSONArray().also { arr ->
            site.tools.take(40).forEach { tool ->
                arr.put(
                    JSONObject()
                        .put("name", tool.name)
                        .put("desc", tool.description)
                        .put("params", JSONArray(tool.parameterNames))
<<<<<<< HEAD
=======
                        .put("schema", tool.inputSchemaJson)
                        .put("destructive", tool.isDestructive)
>>>>>>> 953ed56 (Update project with latest changes)
                )
            }
        })

    private fun siteFromJson(o: JSONObject): WebsiteMcpSite {
        val toolsArr = o.optJSONArray("tools") ?: JSONArray()
        val tools = buildList {
            for (i in 0 until toolsArr.length()) {
                val t = toolsArr.optJSONObject(i) ?: continue
                val name = t.optString("name").trim()
                if (name.isEmpty()) continue
                val paramsArr = t.optJSONArray("params") ?: JSONArray()
                val params = buildList {
                    for (j in 0 until paramsArr.length()) {
                        paramsArr.optString(j).takeIf { it.isNotBlank() }?.let(::add)
                    }
                }
<<<<<<< HEAD
                add(WebsiteMcpTool(name = name, description = t.optString("desc"), parameterNames = params))
=======
                add(
                    WebsiteMcpTool(
                        name = name,
                        description = t.optString("desc"),
                        parameterNames = params,
                        inputSchemaJson = t.optString("schema"),
                        isDestructive = t.optBoolean("destructive", false)
                    )
                )
>>>>>>> 953ed56 (Update project with latest changes)
            }
        }
        val ts = o.optLong("lastConnectedAt", 0L).takeIf { it > 0L }
        val id = o.getString("id")
        return WebsiteMcpSite(
            id = id,
            name = o.optString("name").ifBlank { "Website MCP" },
            siteUrl = o.optString("siteUrl"),
            mcpEndpointUrl = o.getString("mcpEndpointUrl"),
            hasTokenInSession = WebsiteMcpTokenRegistry.hasToken(id),
            isBuiltByDune = o.optBoolean("isBuiltByDune", false),
            tools = tools,
            lastConnectedAtMillis = ts,
            lastStatus = o.optString("lastStatus").takeIf { it.isNotBlank() }
        )
    }

    private fun runToJson(run: AiTaskRunRecord): JSONObject = JSONObject()
        .put("id", run.id)
        .put("category", run.category.name)
        .put("title", run.title)
        .put("summary", run.resultSummary)
        .put("status", run.status.name)
        .put("targetUrl", run.targetUrl.orEmpty())
        .put("ts", run.timestampMillis)

    private fun runFromJson(o: JSONObject): AiTaskRunRecord = AiTaskRunRecord(
        id = o.getString("id"),
        category = AiTaskCategory.entries.firstOrNull { it.name == o.optString("category") }
            ?: AiTaskCategory.EMAIL,
        title = o.optString("title"),
        resultSummary = o.optString("summary"),
        status = AiTaskRunStatus.entries.firstOrNull { it.name == o.optString("status") }
            ?: AiTaskRunStatus.DONE,
        targetUrl = o.optString("targetUrl").takeIf { it.isNotBlank() },
        timestampMillis = o.optLong("ts", System.currentTimeMillis())
    )

    companion object {
        private const val TAG = "AiTaskStore"
        private const val DIR_NAME = "ai_tasks"
        private const val LOCAL_SCOPE_KEY = "local_default"
        private const val MAX_WEBSITES = 20
        private const val MAX_RUNS = 40
    }
}
