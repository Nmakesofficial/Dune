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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.json.JSONObject
import java.io.File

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

        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private const val VOICE_TIMEOUT_MS = 25_000L
        private const val IMAGE_TIMEOUT_MS = 120_000L
        private const val ROUTER_TIMEOUT_MS = 5_000L

        private const val MAX_IMAGE_DIM_PX = 1536
        private const val TOOL_CHAT_TIMEOUT_MS = 150_000L
        private const val MAX_TEXT_FILE_CHARS = InputLimits.MAX_FILE_SNIPPET_CHARS

        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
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
            "deadline exceeded"
        )
    }

    private val appContext = context.applicationContext ?: context

    private val fastVoiceModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_VOICE_CHAT,
            generationConfig = generationConfig {
                maxOutputTokens = 1024
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.LOW
                }
            },
            systemInstruction = content {
                text(
                    SymphonyPrompt.CORE + "You are speaking aloud: be warm, calm and brief, no Markdown. " +
                        "Reply in the exact language of the user (Arabic or English or the requested spoken language). " +
                        "Keep voice replies natural, concise (2 to 4 clear sentences), conversational, and free of raw markdown symbols, tables, or code fences unless explicitly asked."
                )
            }
        )
    }

    private val imageEngine: CloudflareImageService by lazy { CloudflareImageService(appContext) }

    /** Gemini 3.x models are tuned with [ThinkingLevel]. */
    private fun levelThinking(level: ThinkingLevel): ThinkingConfig =
        thinkingConfig { thinkingLevel = level }

    /** Gemini 2.5 models are tuned with a token budget; 0 turns thinking off. */
    private fun budgetThinking(budget: Int): ThinkingConfig =
        thinkingConfig { thinkingBudget = budget }

    private fun buildTextModel(
        modelName: String,
        thinking: ThinkingConfig,
        systemPrompt: String,
        maxTokens: Int
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            maxOutputTokens = maxTokens
            thinkingConfig = thinking
        },
        systemInstruction = content { text(systemPrompt) }
    )

    private fun buildToolModel(
        modelName: String,
        thinking: ThinkingConfig,
        systemPrompt: String,
        maxTokens: Int,
        declarations: List<FunctionDeclaration>
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            maxOutputTokens = maxTokens
            thinkingConfig = thinking
        },
        tools = listOf(Tool.functionDeclarations(declarations)),
        systemInstruction = content { text(systemPrompt) }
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
        systemInstruction = content { text(systemPrompt) }
    )

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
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

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        primaryTimeoutMs: Long = PRIMARY_TIMEOUT_MS,
        block: suspend (GenerativeModel) -> T
    ): Pair<T, String> {
        try {
            val result = withTimeout(primaryTimeoutMs) { block(primary) }
            return result to MODEL_PRIMARY_TEXT
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            AppLog.w(TAG, "Primary model ($MODEL_PRIMARY_TEXT) timed out after ${primaryTimeoutMs}ms; failing over to $MODEL_FAST_TEXT", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            AppLog.w(TAG, "Primary model ($MODEL_PRIMARY_TEXT) transient error; failing over to $MODEL_FAST_TEXT", e)
        }
        val fallbackResult = withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
        return fallbackResult to MODEL_FAST_TEXT
    }

    /**
     * Streams a multi-turn (optionally multimodal) chat reply using `gemini-helium`
     * One attempt per call; the caller decides whether to retry (the retry uses the fast model).
     */
    suspend fun streamChatReply(
        systemPrompt: String,
        history: List<Content>,
        userContent: Content,
        deepThinking: Boolean,
        maxTokens: Int = 4096,
        onAccumulatedText: ((String) -> Unit)? = null,
        isRetry: Boolean = false
    ): Pair<String, String> {
        // A retry belongs to the same user request, so it does not use a second rate-limit slot.
        if (!isRetry) rateLimiter.acquireOrThrow(userKeyProvider())
        // LOW by default, MEDIUM when the user toggles deep thinking.
        val primaryLevel = if (deepThinking) ThinkingLevel.MEDIUM else ThinkingLevel.LOW
        val primary = buildTextModel(MODEL_PRIMARY_TEXT, levelThinking(primaryLevel), systemPrompt, maxTokens)
        val fallback = buildTextModel(MODEL_FAST_TEXT, budgetThinking(0), systemPrompt, maxTokens)

        val model = if (isRetry) fallback else primary
        val reply = withTimeout(if (isRetry) FALLBACK_TIMEOUT_MS else PRIMARY_TIMEOUT_MS) {
            val chat = model.startChat(history = history)
            val buffer = StringBuilder()
            chat.sendMessageStream(userContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onAccumulatedText?.invoke(buffer.toString())
                }
            }
            buffer.toString().trim()
        }
        return reply to if (isRetry) MODEL_FAST_TEXT else MODEL_PRIMARY_TEXT
    }

    /**
     * Multi-turn chat reply where the model may call functions (Website MCP tools).
     * Each requested call is executed through [executeTool] and its result is sent back to the
     * model, up to [maxToolRounds] rounds; then the model must give its final answer.
     * Returns the final text and the model that produced it. One attempt per call.
     */
    suspend fun toolChatReply(
        systemPrompt: String,
        history: List<Content>,
        userContent: Content,
        declarations: List<FunctionDeclaration>,
        deepThinking: Boolean,
        executeTool: suspend (name: String, args: JSONObject) -> String,
        maxTokens: Int = 4096,
        maxToolRounds: Int = 6,
        onProgress: ((String) -> Unit)? = null,
        isRetry: Boolean = false
    ): Pair<String, String> {
        if (!isRetry) rateLimiter.acquireOrThrow(userKeyProvider())
        val modelName = if (isRetry) MODEL_FAST_TEXT else MODEL_PRIMARY_TEXT
        val thinking = if (isRetry) {
            budgetThinking(0)
        } else {
            levelThinking(if (deepThinking) ThinkingLevel.MEDIUM else ThinkingLevel.LOW)
        }
        val model = buildToolModel(modelName, thinking, systemPrompt, maxTokens, declarations)
        val text = withTimeout(TOOL_CHAT_TIMEOUT_MS) {
            val chat = model.startChat(history = history)
            var response = chat.sendMessage(userContent)
            var rounds = 0
            while (response.functionCalls.isNotEmpty()) {
                if (rounds >= maxToolRounds) {
                    response = chat.sendMessage(
                        "Tool-call limit reached. Answer now using only what you already have, without calling more functions."
                    )
                    break
                }
                rounds++
                val parts = response.functionCalls.map { call ->
                    onProgress?.invoke("⏳ ${call.name}…")
                    val args = runCatching { JSONObject(JsonObject(call.args).toString()) }.getOrDefault(JSONObject())
                    val output = executeTool(call.name, args)
                    FunctionResponsePart(call.name, JsonObject(mapOf("result" to JsonPrimitive(output))))
                }
                response = chat.sendMessage(content("function") { parts.forEach { part(it) } })
            }
            response.text.orEmpty().trim()
        }
        return text to modelName
    }

    /**
     * Low-latency voice conversation reply using `gemini-helium` (thinking disabled).
     */
    suspend fun streamVoiceReply(
        history: List<Content>,
        userPrompt: String,
        onAccumulatedText: ((String) -> Unit)? = null,
        isRetry: Boolean = false
    ): String {
        if (!isRetry) rateLimiter.acquireOrThrow(userKeyProvider())
        return withTimeout(VOICE_TIMEOUT_MS) {
            val chat = fastVoiceModel.startChat(history = history)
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
        primaryTimeoutMs: Long = PRIMARY_TIMEOUT_MS
    ): String {
        rateLimiter.acquireOrThrow(userKeyProvider())
        if (preferFastOnly) {
            val fast = buildJsonModel(MODEL_FAST_TEXT, budgetThinking(0), systemPrompt, schema, maxTokens)
            return withTimeout(FALLBACK_TIMEOUT_MS) {
                val buffer = StringBuilder()
                fast.generateContentStream(promptContent).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString().trim()
            }
        }
        val primary = buildJsonModel(MODEL_PRIMARY_TEXT, levelThinking(thinkingLevel), systemPrompt, schema, maxTokens)
        val fallback = buildJsonModel(MODEL_FAST_TEXT, budgetThinking(0), systemPrompt, schema, maxTokens)
        val (json, _) = runWithFallback(primary, fallback, primaryTimeoutMs = primaryTimeoutMs) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(promptContent).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString().trim()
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
            "DEV_AGENT = build, create, make, write, or scaffold an app, website, program, CLI, API, or multi-file project in ANY language (React, Next.js, Vue, Python, C++, C, Rust, Go, Kotlin, Java, Swift, Flutter, C#, HTML, etc.); " +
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
     * Reads UTF-8 text snippets from attached text/code/CSV/JSON/Markdown files for grounding Gemini prompts.
     */
    suspend fun readAttachedTextSnippets(files: List<AttachedUserFile>): String =
        withContext(Dispatchers.IO) {
            if (files.isEmpty()) return@withContext ""
            val sb = StringBuilder()
            var budget = MAX_TEXT_FILE_CHARS
            for (file in files.take(5)) {
                val ext = file.extensionLabel.lowercase()
                val isTextLike = file.mimeType.startsWith("text/") ||
                    file.mimeType.contains("json") ||
                    file.mimeType.contains("xml") ||
                    ext in setOf("txt", "md", "csv", "json", "xml", "kt", "java", "py", "js", "ts", "html", "css", "sql", "yaml", "yml", "gradle")
                if (isTextLike) {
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
                        sb.appendLine("--- Attached file: ${file.displayName} ---")
                        sb.appendLine(snippet)
                        budget -= snippet.length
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
