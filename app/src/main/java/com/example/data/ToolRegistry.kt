package com.example.data

import com.example.browser.BrowserTool
import com.example.security.AppLog
import com.google.firebase.ai.type.FunctionDeclaration
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Collections
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Unified interface implemented by every tool source (search, Colab MCP, Website MCP,
 * and future connectors). The shared execution loop works solely against [ToolProvider]
 * instances registered in a [ToolRegistry].
 */
interface ToolProvider {
    val id: String
    val declarations: List<FunctionDeclaration>
    val toolNames: Set<String>

    fun systemPromptAddendum(isArabic: Boolean): String = ""

    suspend fun execute(name: String, args: JSONObject): String
}

/** Recorded trace of a single tool invocation inside a turn. */
data class ToolExecutionStep(
    val round: Int,
    val providerId: String,
    val toolName: String,
    val success: Boolean,
    val durationMs: Long,
    val blockedReason: String? = null
)

/** Outcome returned by [ToolLoopGuard.checkAndRecord] before running a tool. */
sealed interface ToolCallDecision {
    data object Allow : ToolCallDecision
    data class Block(val reason: String, val isLimit: Boolean) : ToolCallDecision
}

/**
 * Pure, stateful loop guard used by every tool-calling turn to prevent infinite loops:
 * - enforces a hard cap on total tool calls across all rounds ([maxTotalCalls]),
 * - blocks repeating the exact same `(toolName, canonicalArgs)` beyond [maxDuplicateCalls].
 */
class ToolLoopGuard(
    val maxTotalCalls: Int = DEFAULT_MAX_TOTAL_CALLS,
    val maxDuplicateCalls: Int = DEFAULT_MAX_DUPLICATE_CALLS
) {
    var totalCalls: Int = 0
        private set

    private val seenCounts = HashMap<String, Int>()

    fun checkAndRecord(toolName: String, args: JSONObject): ToolCallDecision {
        if (totalCalls >= maxTotalCalls) {
            return ToolCallDecision.Block(
                reason = "TOOL_LIMIT_REACHED: Step budget ($maxTotalCalls calls) reached. Answer now using the results already collected.",
                isLimit = true
            )
        }
        val sig = canonicalCallSignature(toolName, args)
        val count = seenCounts[sig] ?: 0
        if (count >= maxDuplicateCalls) {
            return ToolCallDecision.Block(
                reason = "DUPLICATE_CALL_BLOCKED: '$toolName' was already called $count time(s) with identical arguments. Use the previous result or change parameters.",
                isLimit = false
            )
        }
        seenCounts[sig] = count + 1
        totalCalls++
        return ToolCallDecision.Allow
    }

    companion object {
        const val DEFAULT_MAX_ROUNDS = 8
        const val DEFAULT_MAX_TOTAL_CALLS = 16
        const val DEFAULT_MAX_DUPLICATE_CALLS = 2

        /** Order-independent canonical key for `(toolName, args)` so reordered JSON keys match. */
        fun canonicalCallSignature(toolName: String, args: JSONObject): String =
            "${toolName.trim()}:${canonicalizeJson(args)}"

        private fun canonicalizeJson(value: Any?): String = when (value) {
            null, JSONObject.NULL -> "null"
            is JSONObject -> {
                val sortedKeys = mutableListOf<String>()
                val it = value.keys()
                while (it.hasNext()) sortedKeys.add(it.next())
                sortedKeys.sort()
                sortedKeys.joinToString(prefix = "{", postfix = "}", separator = ",") { key ->
                    "${JSONObject.quote(key)}:${canonicalizeJson(value.opt(key))}"
                }
            }
            is JSONArray -> buildString {
                append('[')
                for (i in 0 until value.length()) {
                    if (i > 0) append(',')
                    append(canonicalizeJson(value.opt(i)))
                }
                append(']')
            }
            is String -> JSONObject.quote(value)
            else -> value.toString()
        }
    }
}

/**
 * Single shared registry holding all active [ToolProvider]s for a request turn.
 * Handles deduplication, O(1) dispatch, error isolation, and execution tracing.
 */
class ToolRegistry(
    providers: List<ToolProvider> = emptyList()
) {
    private val providersById = LinkedHashMap<String, ToolProvider>()
    private val toolToProvider = LinkedHashMap<String, ToolProvider>()
    private val declarationList = mutableListOf<FunctionDeclaration>()
    private val _steps = Collections.synchronizedList(mutableListOf<ToolExecutionStep>())

    val steps: List<ToolExecutionStep>
        get() = _steps.toList()

    val declarations: List<FunctionDeclaration>
        get() = declarationList.toList()

    val isEmpty: Boolean
        get() = declarationList.isEmpty()

    val providerIds: Set<String>
        get() = providersById.keys.toSet()

    init {
        providers.forEach { register(it) }
    }

    fun register(provider: ToolProvider): ToolRegistry {
        val decls = provider.declarations
        if (decls.isEmpty()) return this
        if (providersById.containsKey(provider.id)) return this
        val names = provider.toolNames.toList()
        require(names.size == decls.size) {
            "ToolProvider '${provider.id}' has ${decls.size} declarations but ${names.size} toolNames"
        }
        providersById[provider.id] = provider
        for (i in decls.indices) {
            val toolName = names[i]
            val decl = decls[i]
            if (toolToProvider.containsKey(toolName)) {
                AppLog.w(TAG, "Skipping duplicate tool declaration '$toolName' from provider '${provider.id}'")
                continue
            }
            toolToProvider[toolName] = provider
            declarationList.add(decl)
        }
        return this
    }

    fun hasTool(name: String): Boolean = toolToProvider.containsKey(name)

    fun providerIdFor(name: String): String? = toolToProvider[name]?.id

    fun systemPromptAddendum(isArabic: Boolean): String = buildString {
        providersById.values.forEach { provider ->
            val extra = provider.systemPromptAddendum(isArabic)
            if (extra.isNotBlank()) {
                appendLine()
                appendLine(extra.trim())
            }
        }
    }.trim()

    suspend fun execute(
        name: String,
        args: JSONObject,
        round: Int = 0
    ): String {
        val provider = toolToProvider[name]
        if (provider == null) {
            _steps.add(
                ToolExecutionStep(
                    round = round,
                    providerId = "unknown",
                    toolName = name,
                    success = false,
                    durationMs = 0L,
                    blockedReason = "unknown_tool"
                )
            )
            return "ERROR: Unknown tool '$name'."
        }
        val started = System.currentTimeMillis()
        return try {
            val output = provider.execute(name, args)
            val elapsed = (System.currentTimeMillis() - started).coerceAtLeast(0L)
            val isError = output.startsWith("ERROR:") || output.startsWith("{\"error\":")
            _steps.add(
                ToolExecutionStep(
                    round = round,
                    providerId = provider.id,
                    toolName = name,
                    success = !isError,
                    durationMs = elapsed
                )
            )
            output
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            val elapsed = (System.currentTimeMillis() - started).coerceAtLeast(0L)
            AppLog.w(TAG, "Tool '$name' (provider=${provider.id}) threw ${e.javaClass.simpleName}")
            _steps.add(
                ToolExecutionStep(
                    round = round,
                    providerId = provider.id,
                    toolName = name,
                    success = false,
                    durationMs = elapsed,
                    blockedReason = e.javaClass.simpleName
                )
            )
            "ERROR: Tool '$name' failed: ${e.localizedMessage?.take(300) ?: e.javaClass.simpleName}"
        }
    }

    fun recordBlocked(name: String, round: Int, reason: String) {
        _steps.add(
            ToolExecutionStep(
                round = round,
                providerId = toolToProvider[name]?.id ?: "unknown",
                toolName = name,
                success = false,
                durationMs = 0L,
                blockedReason = reason
            )
        )
    }

    companion object {
        private const val TAG = "ToolRegistry"

        /**
         * Returns the current local date, time, day of week, UTC offset, and IANA timezone ID.
         * Uses [SimpleDateFormat] so it works cleanly across API 24+.
         */
        fun currentDateTimeContext(
            nowMillis: Long = System.currentTimeMillis(),
            timeZone: TimeZone = TimeZone.getDefault(),
            locale: Locale = Locale.US
        ): String {
            val date = Date(nowMillis)
            val dateFmt = SimpleDateFormat("EEEE, yyyy-MM-dd", locale).apply { this.timeZone = timeZone }
            val timeFmt = SimpleDateFormat("HH:mm:ss", locale).apply { this.timeZone = timeZone }
            val rawOffsetMin = timeZone.getOffset(nowMillis) / 60_000
            val sign = if (rawOffsetMin >= 0) "+" else "-"
            val absMin = kotlin.math.abs(rawOffsetMin)
            val offsetStr = String.format(Locale.US, "UTC%s%02d:%02d", sign, absMin / 60, absMin % 60)
            return "Current date & time: ${dateFmt.format(date)} ${timeFmt.format(date)} (${timeZone.id}, $offsetStr)."
        }

        /** Ensures [systemPrompt] carries the live date/time/timezone without duplicating it. */
        fun withDateTimeContext(
            systemPrompt: String,
            nowMillis: Long = System.currentTimeMillis(),
            timeZone: TimeZone = TimeZone.getDefault()
        ): String {
            if (systemPrompt.contains("Current date & time:")) return systemPrompt
            val dt = currentDateTimeContext(nowMillis, timeZone)
            return if (systemPrompt.isBlank()) dt else "$dt\n$systemPrompt"
        }

        /** Wraps legacy `(declarations, onToolCall)` callers into a [ToolProvider]. */
        fun fromLambda(
            id: String,
            declarations: List<FunctionDeclaration>,
            toolNames: Set<String>,
            systemPromptAddendum: String = "",
            executor: suspend (name: String, args: JSONObject) -> String
        ): ToolProvider = object : ToolProvider {
            override val id: String = id
            override val declarations: List<FunctionDeclaration> = declarations
            override val toolNames: Set<String> = toolNames
            override fun systemPromptAddendum(isArabic: Boolean): String = systemPromptAddendum
            override suspend fun execute(name: String, args: JSONObject): String = executor(name, args)
        }
    }
}

/** Adapter exposing [BrowserTool] through the shared [ToolRegistry]. */
class BrowserToolProvider(
    private val browserTool: BrowserTool
) : ToolProvider {
    override val id: String = "web_browser"
    override val declarations: List<FunctionDeclaration> = browserTool.declarations
    override val toolNames: Set<String> = browserTool.declaredToolNames
    override fun systemPromptAddendum(isArabic: Boolean): String = browserTool.systemPromptAddendum(isArabic)
    override suspend fun execute(name: String, args: JSONObject): String = browserTool.execute(name, args)
}

/** Adapter exposing [ColabMcpAgentContext] through the shared [ToolRegistry]. */
class ColabMcpToolProvider(
    private val colabMcp: ColabMcpAgentContext
) : ToolProvider {
    override val id: String = "colab_mcp"
    override val declarations: List<FunctionDeclaration> = colabMcp.declarations
    override val toolNames: Set<String> = colabMcp.declaredToolNames
    override fun systemPromptAddendum(isArabic: Boolean): String = colabMcp.systemPromptAddendum(isArabic)
    override suspend fun execute(name: String, args: JSONObject): String = colabMcp.execute(name, args)
}

/** Adapter exposing [WebsiteMcpAgentContext] through the shared [ToolRegistry]. */
class WebsiteMcpToolProvider(
    private val websiteMcp: WebsiteMcpAgentContext
) : ToolProvider {
    override val id: String = "website_mcp"
    override val declarations: List<FunctionDeclaration> = websiteMcp.declarations
    override val toolNames: Set<String> = websiteMcp.declaredToolNames
    override fun systemPromptAddendum(isArabic: Boolean): String = websiteMcp.systemPromptAddendum(isArabic)
    override suspend fun execute(name: String, args: JSONObject): String = websiteMcp.execute(name, args)
}
