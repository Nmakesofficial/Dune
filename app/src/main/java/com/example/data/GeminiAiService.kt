package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.example.security.AppLog
import com.example.model.AttachedUserFile
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.FunctionDeclaration
import com.google.firebase.ai.type.FunctionResponsePart
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingConfig
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/** Thrown when a streaming AI reply stops emitting chunks for longer than the idle watchdog. */
class StreamIdleTimeoutException(message: String) : IOException(message)

/** Thrown when a long streaming reply fails after already producing useful partial output. */
class PartialStreamException(val partialText: String, cause: Throwable) : IOException(cause.message, cause)

/**
 * Core Firebase AI Logic gateway for Dune.
 *
 * Model routing (via Firebase AI Logic + App Check):
 * - Text chat / multimodal / structured JSON: [MODEL_PRIMARY_TEXT] (`gemini-helium`, ThinkingLevel.LOW/MEDIUM)
 * - Voice chat: [MODEL_VOICE_CHAT] (`gemini-helium`, low-latency voice replies)
 * - Automatic failover & fast-only JSON: [MODEL_FAST_TEXT] (`gemini-3.5-flash-lite`)
 * - Runtime image generation: Dune Image Engine on Cloudflare ([CloudflareImageService], FLUX.2 klein)
 * - Neural text-to-speech: [MODEL_TTS] (`gemini-3.8-flash-lite-tts`)
 *
 * No API key is used; attestation is handled by Firebase App Check configured in MainActivity.
 */
class GeminiAiService(
    context: Context,
    private val rateLimiter: GeminiRateLimiter = GeminiRateLimiterRegistry.getInstance(context),
    private val userKeyProvider: () -> String = GeminiRateLimiterRegistry::currentUserKey
) {

    companion object {
        private const val TAG = "GeminiAiService"

        // Keep the runtime model IDs aligned with FIREBASE_SETUP.md and the enabled Firebase AI models.
        val MODEL_PRIMARY_TEXT = "gemini-helium"
        val MODEL_VOICE_CHAT = "gemini-helium"
        val MODEL_FAST_TEXT = "gemini-3.5-flash-lite"
        const val MODEL_TTS = "gemini-3.8-flash-lite-tts"

        private const val FAST_TIMEOUT_MS = 60_000L
        private const val PRIMARY_TIMEOUT_MS = 90_000L
        private const val FALLBACK_TIMEOUT_MS = 120_000L
        private const val LONG_BUILD_IDLE_TIMEOUT_MS = 150_000L
        private const val MAX_STREAM_TOTAL_MS = 20L * 60L * 1000L // 20 minutes for long builds
        private const val VOICE_FAST_TIMEOUT_MS = 9_000L
        private const val VOICE_FALLBACK_TIMEOUT_MS = 18_000L
        private const val IMAGE_TIMEOUT_MS = 120_000L
        private const val ROUTER_TIMEOUT_MS = 5_000L
        private const val TRANSIENT_RETRY_DELAY_MS = 1_500L
        private const val MIN_PARTIAL_PRESERVE_CHARS = 120

        private const val MAX_IMAGE_DIM_PX = 1536
        private const val MAX_TEXT_FILE_CHARS = InputLimits.MAX_FILE_SNIPPET_CHARS

        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|500|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded",
            "internal error"
        )
    }

    private val appContext = context.applicationContext ?: context

    private val voiceSystemPrompt =
        SymphonyPrompt.CORE + "You are in a live, real-time voice call: be warm, natural, crisp, and immediate. " +
            "Start right away with a brief, direct opening sentence (under 14 words) so audio starts instantly. " +
            "No Markdown, no emojis, no bullet symbols, no tables, no code fences. " +
            "Reply in the exact language the user spoke (Arabic, English, or any other language) in 1 to 3 natural spoken sentences."

    private val imageEngine: CloudflareImageService by lazy { CloudflareImageService(appContext) }

    /**
     * Gemini 3.x models are tuned with [ThinkingLevel].
     * - `gemini-helium` supports LOW/MEDIUM/HIGH (never MINIMAL).
     * - `gemini-3.5-flash-lite` supports MINIMAL/LOW/MEDIUM/HIGH (default MINIMAL).
     */
    private fun levelThinking(level: ThinkingLevel): ThinkingConfig =
        thinkingConfig { thinkingLevel = level }

    private fun buildTextModel(
        modelName: String,
        thinking: ThinkingConfig,
        systemPrompt: String,
        maxTokens: Int,
        tools: List<Tool>? = null
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            maxOutputTokens = maxTokens
            thinkingConfig = thinking
        },
        systemInstruction = content { text(ToolRegistry.withDateTimeContext(systemPrompt)) },
        tools = tools
    )

    private fun buildJsonModel(
        modelName: String,
        thinking: ThinkingConfig,
        systemPrompt: String,
        schema: Schema,
        maxTokens: Int
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            responseMimeType = "application/json"
            responseSchema = schema
            maxOutputTokens = maxTokens
            thinkingConfig = thinking
        },
        systemInstruction = content { text(ToolRegistry.withDateTimeContext(systemPrompt)) }
    )

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException ||
            e is QuotaExceededException ||
            e is StreamIdleTimeoutException ||
            e is IOException
        ) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    /**
     * Collects a streaming response with an idle-chunk watchdog instead of a short total timeout.
     * As long as chunks keep arriving, the stream may run up to [maxTotalMs] (default 20 minutes).
     */
    private suspend fun <T> collectWithIdleWatchdog(
        flow: Flow<T>,
        idleTimeoutMs: Long,
        maxTotalMs: Long = MAX_STREAM_TOTAL_MS,
        onChunk: suspend (T) -> Unit
    ) {
        val startedMs = System.currentTimeMillis()
        val lastChunkMs = AtomicLong(startedMs)
        val timeoutError = AtomicReference<StreamIdleTimeoutException?>(null)

        coroutineScope {
            val collectorJob = launch {
                flow.collect { chunk ->
                    lastChunkMs.set(System.currentTimeMillis())
                    onChunk(chunk)
                }
            }
            val watchdogJob = launch {
                val pollMs = (idleTimeoutMs / 4L).coerceIn(1_000L, 5_000L)
                while (isActive && collectorJob.isActive) {
                    delay(pollMs)
                    val now = System.currentTimeMillis()
                    if (now - lastChunkMs.get() >= idleTimeoutMs) {
                        timeoutError.set(
                            StreamIdleTimeoutException("Stream stalled with no data for ${idleTimeoutMs / 1000}s")
                        )
                        collectorJob.cancel()
                        break
                    }
                    if (now - startedMs >= maxTotalMs) {
                        timeoutError.set(
                            StreamIdleTimeoutException("Stream reached the ${maxTotalMs / 60_000} minute limit")
                        )
                        collectorJob.cancel()
                        break
                    }
                }
            }
            collectorJob.join()
            watchdogJob.cancel()
        }
        timeoutError.get()?.let { throw it }
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        primaryModelName: String,
        fallback: GenerativeModel,
        fallbackModelName: String,
        primaryTimeoutMs: Long = PRIMARY_TIMEOUT_MS,
        fallbackTimeoutMs: Long = FALLBACK_TIMEOUT_MS,
        enforceWallClockTimeout: Boolean = true,
        block: suspend (GenerativeModel) -> T
    ): Pair<T, String> {
        suspend fun invokeModel(model: GenerativeModel, timeoutMs: Long): T {
            return if (enforceWallClockTimeout) {
                withTimeout(timeoutMs) { block(model) }
            } else {
                block(model)
            }
        }

        // First attempt on primary model (+ one brief transient retry before failover)
        for (attempt in 0..1) {
            try {
                val result = invokeModel(primary, primaryTimeoutMs)
                return result to primaryModelName
            } catch (e: PartialStreamException) {
                throw e
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                AppLog.w(TAG, "Primary model ($primaryModelName) timed out after ${primaryTimeoutMs}ms (attempt ${attempt + 1})", e)
                if (attempt == 1) break
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isTransientAiFailure(e)) {
                    throw e
                }
                AppLog.w(TAG, "Primary model ($primaryModelName) transient error (attempt ${attempt + 1})", e)
                if (attempt == 0) {
                    delay(TRANSIENT_RETRY_DELAY_MS)
                }
            }
        }

        val fallbackResult = invokeModel(fallback, fallbackTimeoutMs)
        return fallbackResult to fallbackModelName
    }

    /**
     * Streams a multi-turn (optionally multimodal) chat reply with an idle-chunk watchdog
     * (allowing long code/app builds up to 20 minutes as long as chunks keep flowing),
     * automatic transient retry, failover, and partial-output preservation.
     */
    suspend fun streamChatReply(
        systemPrompt: String,
        history: List<Content>,
        userContent: Content,
        deepThinking: Boolean,
        maxTokens: Int = 8192,
        onAccumulatedText: ((String) -> Unit)? = null,
        isRetry: Boolean = false,
        highEffort: Boolean = false
    ): Pair<String, String> {
        if (!isRetry) rateLimiter.acquireOrThrow(userKeyProvider())

        val primaryName = if (deepThinking) MODEL_PRIMARY_TEXT else MODEL_FAST_TEXT
        val primaryThinking = if (deepThinking) levelThinking(if (highEffort) ThinkingLevel.HIGH else ThinkingLevel.MEDIUM) else levelThinking(ThinkingLevel.MINIMAL)
        val primaryIdleMs = if (deepThinking) LONG_BUILD_IDLE_TIMEOUT_MS else FAST_TIMEOUT_MS

        val fallbackName = if (deepThinking) MODEL_FAST_TEXT else MODEL_PRIMARY_TEXT
        val fallbackThinking = levelThinking(if (deepThinking) ThinkingLevel.MEDIUM else ThinkingLevel.LOW)
        val fallbackIdleMs = if (deepThinking) FALLBACK_TIMEOUT_MS else PRIMARY_TIMEOUT_MS

        val primary = buildTextModel(primaryName, primaryThinking, systemPrompt, maxTokens)
        val fallback = buildTextModel(fallbackName, fallbackThinking, systemPrompt, maxTokens)

        return runWithFallback(
            primary = primary,
            primaryModelName = primaryName,
            fallback = fallback,
            fallbackModelName = fallbackName,
            primaryTimeoutMs = primaryIdleMs,
            fallbackTimeoutMs = fallbackIdleMs,
            enforceWallClockTimeout = false
        ) { model ->
            val chat = model.startChat(history = history)
            val buffer = StringBuilder()
            try {
                collectWithIdleWatchdog(
                    flow = chat.sendMessageStream(userContent),
                    idleTimeoutMs = if (model === primary) primaryIdleMs else fallbackIdleMs,
                    maxTotalMs = MAX_STREAM_TOTAL_MS
                ) { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                        onAccumulatedText?.invoke(buffer.toString())
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                val partial = buffer.toString().trim()
                if (partial.length >= MIN_PARTIAL_PRESERVE_CHARS) {
                    throw PartialStreamException(partial, e)
                }
                throw e
            }
            buffer.toString().trim()
        }
    }

    /**
     * Single shared tool-calling execution loop backed by [ToolRegistry].
     * Executes multiple tool calls per round sequentially, enforces [maxToolRounds],
     * [maxTotalToolCalls], and duplicate-call loop blocking via [ToolLoopGuard],
     * answers any pending calls before closing, and emits final text via [onAccumulatedText].
     */
    suspend fun runWithToolRegistry(
        systemPrompt: String,
        history: List<Content>,
        userContent: Content,
        registry: ToolRegistry,
        deepThinking: Boolean,
        maxTokens: Int = 8192,
        maxToolRounds: Int = ToolLoopGuard.DEFAULT_MAX_ROUNDS,
        maxTotalToolCalls: Int = ToolLoopGuard.DEFAULT_MAX_TOTAL_CALLS,
        maxDuplicateCalls: Int = ToolLoopGuard.DEFAULT_MAX_DUPLICATE_CALLS,
        preferFastOnly: Boolean = false,
        onToolStepStart: ((toolName: String, providerId: String?) -> Unit)? = null,
        onAccumulatedText: ((String) -> Unit)? = null,
        isRetry: Boolean = false,
        highEffort: Boolean = false
    ): Pair<String, String> {
        if (registry.isEmpty) {
            return streamChatReply(
                systemPrompt = systemPrompt,
                history = history,
                userContent = userContent,
                deepThinking = deepThinking,
                maxTokens = maxTokens,
                onAccumulatedText = onAccumulatedText,
                isRetry = isRetry,
                highEffort = highEffort
            )
        }
        if (!isRetry) rateLimiter.acquireOrThrow(userKeyProvider())

        val primaryName = if (deepThinking && !preferFastOnly) MODEL_PRIMARY_TEXT else MODEL_FAST_TEXT
        val primaryThinking = when {
            preferFastOnly -> levelThinking(ThinkingLevel.MINIMAL)
            deepThinking -> levelThinking(if (highEffort) ThinkingLevel.HIGH else ThinkingLevel.MEDIUM)
            else -> levelThinking(ThinkingLevel.LOW)
        }
        val fallbackName = if (primaryName == MODEL_PRIMARY_TEXT) MODEL_FAST_TEXT else MODEL_PRIMARY_TEXT
        val fallbackThinking = levelThinking(if (deepThinking) ThinkingLevel.MEDIUM else ThinkingLevel.LOW)
        val toolList = listOf(Tool.functionDeclarations(registry.declarations))

        val primary = buildTextModel(primaryName, primaryThinking, systemPrompt, maxTokens, toolList)
        val fallback = buildTextModel(fallbackName, fallbackThinking, systemPrompt, maxTokens, toolList)

        return runWithFallback(
            primary = primary,
            primaryModelName = primaryName,
            fallback = fallback,
            fallbackModelName = fallbackName,
            primaryTimeoutMs = if (preferFastOnly) VOICE_FALLBACK_TIMEOUT_MS else PRIMARY_TIMEOUT_MS,
            fallbackTimeoutMs = if (preferFastOnly) VOICE_FALLBACK_TIMEOUT_MS * 2 else FALLBACK_TIMEOUT_MS,
            enforceWallClockTimeout = false
        ) { model ->
            val chat = model.startChat(history = history)
            val loopGuard = ToolLoopGuard(
                maxTotalCalls = maxTotalToolCalls.coerceAtLeast(1),
                maxDuplicateCalls = maxDuplicateCalls.coerceAtLeast(1)
            )
            var response = chat.sendMessage(userContent)
            var rounds = 0
            while (response.functionCalls.isNotEmpty() && rounds < maxToolRounds) {
                rounds++
                val calls = response.functionCalls
                var executedAny = false
                val responseParts = ArrayList<FunctionResponsePart>(calls.size)
                for (call in calls) {
                    val argsJson = jsonElementMapToOrgJson(call.args)
                    val decision = loopGuard.checkAndRecord(call.name, argsJson)
                    val toolOutput = when (decision) {
                        is ToolCallDecision.Block -> {
                            registry.recordBlocked(
                                name = call.name,
                                round = rounds,
                                reason = if (decision.isLimit) "limit_reached" else "duplicate_blocked"
                            )
                            decision.reason
                        }
                        ToolCallDecision.Allow -> {
                            executedAny = true
                            onToolStepStart?.invoke(call.name, registry.providerIdFor(call.name))
                            try {
                                withTimeout(50_000L) {
                                    registry.execute(call.name, argsJson, round = rounds)
                                }
                            } catch (tce: TimeoutCancellationException) {
                                currentCoroutineContext().ensureActive()
                                AppLog.w(TAG, "Tool '${call.name}' timed out", tce)
                                registry.recordBlocked(call.name, rounds, "timeout")
                                "ERROR: Tool '${call.name}' timed out after 50s. Answer the user using available data and explain the timeout."
                            } catch (ce: CancellationException) {
                                throw ce
                            } catch (e: Exception) {
                                AppLog.w(TAG, "Tool '${call.name}' failed: ${e.javaClass.simpleName}", e)
                                "ERROR: Tool '${call.name}' failed: ${e.localizedMessage?.take(300) ?: e.javaClass.simpleName}."
                            }
                        }
                    }
                    responseParts.add(
                        FunctionResponsePart(
                            name = call.name,
                            response = JsonObject(mapOf("result" to JsonPrimitive(toolOutput)))
                        )
                    )
                }
                response = chat.sendMessage(
                    content(role = "function") {
                        responseParts.forEach { part(it) }
                    }
                )
                if (!executedAny) {
                    break
                }
            }
            // Any pending function call must be answered before a closing plain-text turn.
            if (response.functionCalls.isNotEmpty()) {
                val closing = response.functionCalls.map { call ->
                    registry.recordBlocked(call.name, rounds, "max_rounds_reached")
                    FunctionResponsePart(
                        name = call.name,
                        response = JsonObject(mapOf("result" to JsonPrimitive("Tool limit reached. Answer now with the information you have.")))
                    )
                }
                response = chat.sendMessage(content(role = "function") { closing.forEach { part(it) } })
            }
            var finalText = response.text.orEmpty().trim()
            if (finalText.isEmpty() && rounds > 0) {
                val summaryResp = try {
                    chat.sendMessage(
                        "Do not call any more tools. Reply clearly to the user right now based on the tool outputs above. " +
                            "If a tool failed or timed out, explain the error honestly and still include any requested code."
                    )
                } catch (ce: CancellationException) {
                    throw ce
                } catch (e: Exception) {
                    AppLog.w(TAG, "Final tool summary turn failed", e)
                    null
                }
                finalText = summaryResp?.text.orEmpty().trim()
            }
            if (finalText.isNotEmpty()) {
                onAccumulatedText?.invoke(finalText)
            }
            finalText
        }
    }

    /** Backward-compatible wrapper delegating to [runWithToolRegistry]. */
    suspend fun runChatWithTools(
        systemPrompt: String,
        history: List<Content>,
        userContent: Content,
        deepThinking: Boolean,
        maxTokens: Int = 8192,
        toolDeclarations: List<FunctionDeclaration>,
        toolNames: Set<String>,
        maxToolRounds: Int = 4,
        onToolCall: suspend (name: String, args: JSONObject) -> String,
        onAccumulatedText: ((String) -> Unit)? = null,
        isRetry: Boolean = false,
        highEffort: Boolean = false
    ): Pair<String, String> {
        val registry = ToolRegistry(
            listOf(
                ToolRegistry.fromLambda(
                    id = "legacy",
                    declarations = toolDeclarations,
                    toolNames = toolNames,
                    executor = onToolCall
                )
            )
        )
        return runWithToolRegistry(
            systemPrompt = systemPrompt,
            history = history,
            userContent = userContent,
            registry = registry,
            deepThinking = deepThinking,
            maxTokens = maxTokens,
            maxToolRounds = maxToolRounds,
            onAccumulatedText = onAccumulatedText,
            isRetry = isRetry,
            highEffort = highEffort
        )
    }

    private fun jsonElementMapToOrgJson(map: Map<String, JsonElement>): JSONObject {
        val obj = JSONObject()
        for ((k, v) in map) {
            obj.put(k, jsonElementToOrgValue(v))
        }
        return obj
    }

    private fun jsonElementToOrgValue(el: JsonElement): Any = when (el) {
        is JsonNull -> JSONObject.NULL
        is JsonPrimitive -> when {
            el.isString -> el.content
            el.content.equals("true", ignoreCase = true) -> true
            el.content.equals("false", ignoreCase = true) -> false
            el.content.toLongOrNull() != null -> el.content.toLong()
            el.content.toDoubleOrNull() != null -> el.content.toDouble()
            else -> el.content
        }
        is JsonArray -> JSONArray().also { arr -> el.forEach { arr.put(jsonElementToOrgValue(it)) } }
        is JsonObject -> jsonElementMapToOrgJson(el)
    }

    /**
     * Low-latency voice conversation reply using `gemini-3.5-flash-lite` (MINIMAL)
     * with automatic failover to `gemini-helium` (LOW). Always injects fresh date/time/timezone.
     */
    suspend fun streamVoiceReply(
        history: List<Content>,
        userPrompt: String,
        toolRegistry: ToolRegistry? = null,
        isArabic: Boolean = false,
        onAccumulatedText: ((String) -> Unit)? = null,
        isRetry: Boolean = false
    ): String {
        val dynamicPrompt = ToolRegistry.withDateTimeContext(voiceSystemPrompt)
        if (toolRegistry != null && !toolRegistry.isEmpty) {
            val addendum = toolRegistry.systemPromptAddendum(isArabic)
            val fullPrompt = if (addendum.isNotBlank()) "$dynamicPrompt\n\n$addendum" else dynamicPrompt
            val (toolReply, _) = runWithToolRegistry(
                systemPrompt = fullPrompt,
                history = history,
                userContent = content("user") { text(userPrompt) },
                registry = toolRegistry,
                deepThinking = false,
                maxTokens = 768,
                maxToolRounds = 4,
                maxTotalToolCalls = 6,
                preferFastOnly = true,
                onAccumulatedText = onAccumulatedText,
                isRetry = isRetry
            )
            if (toolReply.isNotBlank()) return toolReply
        }
        if (!isRetry) rateLimiter.acquireOrThrow(userKeyProvider())
        val primaryVoice = buildTextModel(
            modelName = MODEL_FAST_TEXT,
            thinking = levelThinking(ThinkingLevel.MINIMAL),
            systemPrompt = dynamicPrompt,
            maxTokens = 512
        )
        val fallbackVoice = buildTextModel(
            modelName = MODEL_VOICE_CHAT,
            thinking = levelThinking(ThinkingLevel.LOW),
            systemPrompt = dynamicPrompt,
            maxTokens = 512
        )
        val (reply, _) = runWithFallback(
            primary = primaryVoice,
            primaryModelName = MODEL_FAST_TEXT,
            fallback = fallbackVoice,
            fallbackModelName = MODEL_VOICE_CHAT,
            primaryTimeoutMs = VOICE_FAST_TIMEOUT_MS,
            fallbackTimeoutMs = VOICE_FALLBACK_TIMEOUT_MS
        ) { model ->
            val chat = model.startChat(history = history)
            val buffer = StringBuilder()
            chat.sendMessageStream(userPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onAccumulatedText?.invoke(buffer.toString())
                }
            }
            buffer.toString().trim()
        }
        return reply
    }

    /**
     * Streams a strict structured JSON response (`responseMimeType = "application/json"`, `Schema.obj`)
     * directly into a `StringBuilder` with automatic failover and zero markdown fence stripping.
     */
    suspend fun generateStructuredJson(
        systemPrompt: String,
        promptContent: Content,
        schema: Schema,
        maxTokens: Int = 4096,
        preferFastOnly: Boolean = false,
        thinkingLevel: ThinkingLevel = ThinkingLevel.LOW,
        primaryTimeoutMs: Long = PRIMARY_TIMEOUT_MS,
        onRawJsonProgress: ((String) -> Unit)? = null
    ): String {
        rateLimiter.acquireOrThrow(userKeyProvider())
        val fast = buildJsonModel(MODEL_FAST_TEXT, levelThinking(ThinkingLevel.MINIMAL), systemPrompt, schema, maxTokens)
        val primary = buildJsonModel(MODEL_PRIMARY_TEXT, levelThinking(thinkingLevel), systemPrompt, schema, maxTokens)

        val (json, _) = if (preferFastOnly) {
            runWithFallback(
                primary = fast,
                primaryModelName = MODEL_FAST_TEXT,
                fallback = primary,
                fallbackModelName = MODEL_PRIMARY_TEXT,
                primaryTimeoutMs = FAST_TIMEOUT_MS,
                fallbackTimeoutMs = PRIMARY_TIMEOUT_MS,
                enforceWallClockTimeout = false
            ) { model ->
                val buffer = StringBuilder()
                collectWithIdleWatchdog(
                    flow = model.generateContentStream(promptContent),
                    idleTimeoutMs = if (model === fast) FAST_TIMEOUT_MS else PRIMARY_TIMEOUT_MS,
                    maxTotalMs = MAX_STREAM_TOTAL_MS
                ) { chunk ->
                    val piece = chunk.text.orEmpty()
                    if (piece.isNotEmpty()) {
                        buffer.append(piece)
                        onRawJsonProgress?.invoke(buffer.toString())
                    }
                }
                buffer.toString().trim()
            }
        } else {
            runWithFallback(
                primary = primary,
                primaryModelName = MODEL_PRIMARY_TEXT,
                fallback = fast,
                fallbackModelName = MODEL_FAST_TEXT,
                primaryTimeoutMs = primaryTimeoutMs,
                fallbackTimeoutMs = FALLBACK_TIMEOUT_MS,
                enforceWallClockTimeout = false
            ) { model ->
                val buffer = StringBuilder()
                collectWithIdleWatchdog(
                    flow = model.generateContentStream(promptContent),
                    idleTimeoutMs = if (model === primary) primaryTimeoutMs else FALLBACK_TIMEOUT_MS,
                    maxTotalMs = MAX_STREAM_TOTAL_MS
                ) { chunk ->
                    val piece = chunk.text.orEmpty()
                    if (piece.isNotEmpty()) {
                        buffer.append(piece)
                        onRawJsonProgress?.invoke(buffer.toString())
                    }
                }
                buffer.toString().trim()
            }
        }
        return json
    }

    /**
     * Asks the fast model which reply presentation fits the message. Returns the raw mode name
     * (e.g. "CHAT", "MARKET") or null when the router is unavailable, so callers can fall back.
     */
    suspend fun classifyReplyMode(userText: String): Pair<String, Boolean>? {
        val system = "You are the reply router of Symphony. Decide how the answer should be presented. " +
            "Default to CHAT: most messages (questions, explanations, advice, opinions, translation, casual talk, " +
            "short conceptual answers, tiny inline snippets) must be answered directly in chat. " +
            "Choose another mode ONLY when the user clearly asks for that deliverable: " +
            "PAPER = long story/essay/reading paper; " +
            "MARKET = live stock/crypto quote or chart; " +
            "DEV_AGENT = build, create, make, write, scaffold, or package into a downloadable .zip archive an app, website, program, CLI, API, 3D/WebGL scene, or multi-file project in ANY language (React, Next.js, Vue, Python, C++, C, Rust, Go, Kotlin, Java, Swift, Flutter, C#, HTML, etc.); " +
            "IMAGE_GEN = generate or draw an image; SHOPPING = compare products or prices to buy; " +
            "SELLER_STUDIO = create a store product listing; KNOWLEDGE = fact card about a specific person, place, restaurant or hotel. " +
            "When unsure, answer CHAT. Also set web=true when a live web lookup is needed."

        return try {
            withTimeout(ROUTER_TIMEOUT_MS) {
                val json = generateStructuredJson(
                    systemPrompt = system,
                    promptContent = content { text(userText.take(1200)) },
                    schema = GeminiSchemas.replyRouteSchema,
                    maxTokens = 64,
                    preferFastOnly = true
                )
                ReplyRouter.parseRouteJson(json)
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            AppLog.w(TAG, "Reply router timed out; using keyword detection", e)
            null
        } catch (e: GeminiRateLimitException) {
            throw e
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w(TAG, "Reply router failed; using keyword detection", e)
            null
        }
    }

    /**
     * Generates (or edits, when [referenceBitmaps] are given) an image through the Dune Image Engine
     * (Cloudflare Worker + Workers AI FLUX.2 klein). Auth is Firebase ID token + App Check; the daily
     * quota is enforced server-side. Fails visibly (no mock drawings) and failed jobs are never charged.
     */
    suspend fun generateAndCacheImage(
        promptText: String,
        referenceBitmaps: List<Bitmap> = emptyList(),
        highQuality: Boolean = false
    ): File {
        rateLimiter.acquireOrThrow(userKeyProvider())
        return withTimeout(IMAGE_TIMEOUT_MS) {
            imageEngine.generate(promptText, referenceBitmaps, highQuality)
        }
    }

    val lastImageQuota: ImageQuotaInfo? get() = imageEngine.lastQuota

    /**
     * Safely decodes and downscales user-picked image URIs so inline multimodal payloads stay well below 20 MB.
     */
    suspend fun loadDownscaledBitmaps(uris: List<String>, maxCount: Int = 4): List<Bitmap> =
        withContext(Dispatchers.IO) {
            uris.take(maxCount).mapNotNull { raw ->
                runCatching {
                    val uri = Uri.parse(raw)
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    appContext.contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream, null, bounds)
                    }
                    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@mapNotNull null
                    var sample = 1
                    while (bounds.outWidth / sample > MAX_IMAGE_DIM_PX || bounds.outHeight / sample > MAX_IMAGE_DIM_PX) {
                        sample *= 2
                    }
                    val opts = BitmapFactory.Options().apply {
                        inSampleSize = sample
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                    appContext.contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream, null, opts)
                    }
                }.onFailure {
                    AppLog.w(TAG, "Skipping unreadable attached image", it)
                }.getOrNull()
            }
        }

    /**
     * Reads attached video files so Gemini can watch them as inline data. Videos are sent in full
     * (never truncated): if they exceed [InputLimits.MAX_VIDEO_TOTAL_BYTES] together the request is rejected
     * with [InputTooLargeException.Kind.VIDEO] so the user can pick a shorter clip.
     */
    suspend fun loadAttachedVideos(files: List<AttachedUserFile>): List<AttachedVideo> =
        withContext(Dispatchers.IO) {
            val videoFiles = files.filter { it.mimeType.startsWith("video/", ignoreCase = true) }
            if (videoFiles.isEmpty()) return@withContext emptyList()
            if (videoFiles.size > InputLimits.MAX_VIDEO_COUNT) throw InputTooLargeException(InputTooLargeException.Kind.VIDEO)
            var remaining = InputLimits.MAX_VIDEO_TOTAL_BYTES
            val result = ArrayList<AttachedVideo>(videoFiles.size)
            for (file in videoFiles) {
                if (file.sizeBytes > remaining) throw InputTooLargeException(InputTooLargeException.Kind.VIDEO)
                val bytes = runCatching {
                    appContext.contentResolver.openInputStream(Uri.parse(file.uri))?.use { stream ->
                        readBytesUpTo(stream, remaining)
                    }
                }.onFailure {
                    if (it is InputTooLargeException || it is CancellationException) throw it
                    AppLog.w(TAG, "Skipping unreadable attached video", it)
                }.getOrNull() ?: continue
                if (bytes.isEmpty()) continue
                remaining -= bytes.size
                result += AttachedVideo(bytes = bytes, mimeType = file.mimeType)
            }
            result
        }

    private fun readBytesUpTo(stream: java.io.InputStream, limit: Long): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val n = stream.read(buffer)
            if (n < 0) break
            total += n
            if (total > limit) throw InputTooLargeException(InputTooLargeException.Kind.VIDEO)
            out.write(buffer, 0, n)
        }
        return out.toByteArray()
    }

    /**
     * Reads UTF-8 text snippets from attached text/code/CSV/JSON/Markdown files and safely
     * unzips `.zip` archives so Gemini can inspect project trees and source files directly.
     */
    suspend fun readAttachedTextSnippets(
        files: List<AttachedUserFile>,
        onProgress: ((String) -> Unit)? = null
    ): String =
        withContext(Dispatchers.IO) {
            if (files.isEmpty()) return@withContext ""
            val sb = StringBuilder()
            var budget = MAX_TEXT_FILE_CHARS
            for (file in files.take(5)) {
                if (budget <= 120) break
                val ext = file.extensionLabel.lowercase()
                val mimeLower = file.mimeType.lowercase()
                val isZip = ext == "zip" ||
                    file.displayName.endsWith(".zip", ignoreCase = true) ||
                    mimeLower.contains("zip")
                val isTextLike = mimeLower.startsWith("text/") ||
                    mimeLower.contains("json") ||
                    mimeLower.contains("xml") ||
                    ext in setOf(
                        "txt", "md", "csv", "json", "xml", "kt", "kts", "java", "py", "js", "jsx",
                        "ts", "tsx", "html", "css", "sql", "yaml", "yml", "gradle", "toml", "sh",
                        "c", "cpp", "h", "hpp", "rs", "go", "swift", "dart", "cs", "php", "rb"
                    )
                if (isZip) {
                    val zipBudget = (budget - 800).coerceAtLeast(2_000)
                    val extracted = runCatching {
                        val uri = Uri.parse(file.uri)
                        appContext.contentResolver.openInputStream(uri)?.use { stream ->
                            ZipArchiveHelper.extractZipForAi(
                                inputStream = stream,
                                archiveName = file.displayName,
                                maxTextChars = zipBudget,
                                onProgress = onProgress
                            )
                        }
                    }.getOrNull()
                    if (extracted != null && extracted.fileCount > 0) {
                        val header = buildString {
                            appendLine("--- Unzipped ZIP archive: ${extracted.archiveName} (${extracted.fileCount} files) ---")
                            appendLine("File tree:")
                            extracted.fileTree.take(80).forEach { path -> appendLine("  - $path") }
                            if (extracted.fileTree.size > 80) {
                                appendLine("  - ... (+${extracted.fileTree.size - 80} more files)")
                            }
                            if (extracted.skippedCount > 0) {
                                appendLine("Skipped ${extracted.skippedCount} binary/ignored/oversized entries.")
                            }
                            appendLine()
                        }
                        val remainingForBody = (budget - header.length - 120).coerceAtLeast(0)
                        val body = if (extracted.readableContents.length > remainingForBody) {
                            extracted.readableContents.take(remainingForBody) + "\n... [truncated]"
                        } else {
                            extracted.readableContents
                        }
                        val block = (header + body).trimEnd()
                        val safeBlock = if (block.length > budget) block.take(budget - 16) + "\n... [truncated]" else block
                        sb.appendLine(safeBlock)
                        budget -= (safeBlock.length + 1)
                    } else if (extracted != null) {
                        sb.appendLine("- Attached ZIP archive: ${file.displayName} (empty or no readable text files)")
                    } else {
                        sb.appendLine("- Attached ZIP archive: ${file.displayName} (could not open archive stream)")
                    }
                } else if (isTextLike) {
                    onProgress?.invoke("Reading ${file.displayName}")
                    val limit = budget + 1
                    val snippet = runCatching {
                        val uri = Uri.parse(file.uri)
                        appContext.contentResolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
                            val buf = CharArray(limit)
                            var total = 0
                            while (total < limit) {
                                val n = reader.read(buf, total, limit - total)
                                if (n < 0) break
                                total += n
                            }
                            String(buf, 0, total)
                        }.orEmpty()
                    }.getOrDefault("")
                    if (snippet.length > budget) throw InputTooLargeException(InputTooLargeException.Kind.FILE)
                    if (snippet.isNotBlank()) {
                        val block = "--- Attached file: ${file.displayName} ---\n$snippet"
                        val clipped = if (block.length > budget) block.take(budget) else block
                        sb.appendLine(clipped)
                        budget -= (clipped.length + 1)
                    } else {
                        sb.appendLine("- Attached file: ${file.displayName} (${file.extensionLabel})")
                    }
                } else {
                    sb.appendLine("- Attached file: ${file.displayName} (${file.extensionLabel}, ${file.mimeType})")
                }
            }
            sb.toString().trim()
        }
}
