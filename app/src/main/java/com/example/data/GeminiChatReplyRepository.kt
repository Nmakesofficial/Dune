package com.example.data

import android.content.Context
import com.example.security.AppLog
import com.example.model.AttachedUserFile
import com.example.model.ChatMessage
import com.example.model.ChatRole
import com.example.model.GeneratedImagePreview
import com.example.model.MarketSignal
import com.example.model.ParentalControlsConfig
import com.example.model.ReplyMode
import com.example.model.SafetyLevel
import com.example.model.ThinkingNotes
import com.example.ui.theme.containsArabicScript
import com.example.ui.theme.detectLanguagesInText
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.content
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

/**
 * Production [ChatReplyRepository] backed by Firebase AI Logic (`Firebase.ai` + App Check).
 *
 * Seamlessly integrates Gemini with every Dune visual display mode:
 * - [ReplyMode.CHAT] & voice mode (streaming multi-turn + multimodal images & attached text files)
 * - [ReplyMode.PAPER] (structured editorial reading paper with highlighted passages)
 * - [ReplyMode.MARKET] (live Yahoo Finance chart enriched with Gemini quote-grounded analysis)
 * - [ReplyMode.KNOWLEDGE] (live Knowledge search enriched with Gemini facts & highlights)
 * - [ReplyMode.DEV_AGENT] (real multi-file runnable project code + ZIP archive)
 * - [ReplyMode.SHOPPING] & [ReplyMode.SELLER_STUDIO] (Gemini comparison guidance & storefront SEO copy)
 * - [ReplyMode.IMAGE_GEN] (real image generation via the Cloudflare-powered Dune Image Engine)
 *
 * Errors propagate transparently without silent fallback to mock answers.
 */
class GeminiChatReplyRepository(
    context: Context
) : ChatReplyRepository {

    companion object {
        private const val TAG = "GeminiChatRepo"
        private const val MAX_HISTORY_TURNS = 12
        private const val RETRY_BACKOFF_MS = 1_000L
    }

    private val ai = GeminiAiService(context.applicationContext ?: context)

    override suspend fun generateReply(
        userText: String,
        hasImage: Boolean,
        imageCount: Int,
        imageUris: List<String>,
        attachedFileNames: List<String>,
        attachedFiles: List<AttachedUserFile>,
        isThinkingEnabled: Boolean,
        replyMode: ReplyMode,
        activeConnectors: List<String>,
        isAgentModeEnabled: Boolean,
        isCreateImageMode: Boolean,
        isVoiceTurn: Boolean,
        voiceLanguageTag: String,
        parental: ParentalControlsConfig,
        connectedStoreName: String,
        connectedStorePlatform: String,
        connectedStoreUrl: String,
        history: List<ChatMessage>,
        onStreamDelta: ((String) -> Unit)?
    ): ReplyResult {
        InputLimits.requireUserText(userText)
        val startedAt = System.currentTimeMillis()
        val isArabic = containsArabicScript(userText) ||
            (userText.isBlank() && voiceLanguageTag.startsWith("ar", ignoreCase = true))
        val detectedLangs = detectLanguagesInText(userText)

        // 1) Enforce local parental policy gate before sending prompts to Gemini
        if (parental.enabled) {
            val blocked = checkParentalBlock(userText, parental)
            if (blocked != null) {
                return ReplyResult(
                    title = if (isArabic) "حماية الوالدين مفعّلة" else "Parental safety active",
                    text = if (isArabic) {
                        "> [!NOTE]\n> تم إيقاف هذا الطلب تلقائياً وفق قاعدة الوالدين:\n> **«$blocked»**\n\nيمكن لولي الأمر تعديل القواعد من **الإعدادات ← أمان الوالدين**."
                    } else {
                        "> [!NOTE]\n> This request was paused by an active parental binding rule:\n> **\"$blocked\"**\n\nA parent can adjust rules anytime in **Settings → Parent Security**."
                    },
                    isPreviewPlaceholder = false,
                    isArabic = isArabic,
                    detectedLanguages = detectedLangs,
                    replyMode = ReplyMode.CHAT
                )
            }
        }

        // 2) Fast ultra-low-latency voice conversation mode (gemini-helium)
        if (isVoiceTurn && replyMode == ReplyMode.CHAT && !isAgentModeEnabled && !isCreateImageMode) {
            val aiHistory = buildHistoryContents(history, excludeLastUser = true)
            val langHint = if (isArabic) {
                "Respond naturally in Arabic."
            } else {
                "Respond naturally matching the user's language (voice preference: $voiceLanguageTag)."
            }
            val parentalRuleNote = buildParentalInstruction(parental)
            val prompt = buildString {
                append(userText)
                if (parentalRuleNote.isNotEmpty()) append("\n\n").append(parentalRuleNote)
                append("\n[").append(langHint).append(']')
            }
            val spokenText = retryOnce { isRetry ->
                ai.streamVoiceReply(
                    history = aiHistory,
                    userPrompt = prompt,
                    onAccumulatedText = onStreamDelta,
                    isRetry = isRetry
                )
            }
            if (spokenText.isBlank()) {
                throw IllegalStateException(if (isArabic) "أعاد Symphony رداً فارغاً." else "Symphony returned an empty response.")
            }
            val replyArabic = containsArabicScript(spokenText) || isArabic
            return ReplyResult(
                title = if (replyArabic) "محادثة صوتية · Symphony" else "Voice · Symphony",
                text = spokenText,
                isPreviewPlaceholder = false,
                isArabic = replyArabic,
                detectedLanguages = detectLanguagesInText(spokenText).ifEmpty { detectedLangs },
                replyMode = ReplyMode.CHAT
            )
        }

        // 3) Resolve rich display mode seamlessly
        val previousDevProject = history.lastOrNull { it.devProject != null }?.devProject
        var needsWeb = false
        val effectiveMode = when {
            isCreateImageMode -> ReplyMode.IMAGE_GEN
            isAgentModeEnabled -> ReplyMode.DEV_AGENT
            replyMode != ReplyMode.CHAT -> replyMode
            else -> {
                val (routedMode, web) = routeReplyMode(userText)
                needsWeb = web
                routedMode
            }
        }

        val bitmaps = if (imageUris.isNotEmpty()) ai.loadDownscaledBitmaps(imageUris) else emptyList()
        val videos = ai.loadAttachedVideos(attachedFiles)
        val fileSnippets = ai.readAttachedTextSnippets(attachedFiles)
        InputLimits.requireFileSnippets(fileSnippets)
        val systemBase = buildSystemPrompt(
            isArabic = isArabic,
            activeConnectors = activeConnectors,
            parental = parental
        )

        return when (effectiveMode) {
            ReplyMode.PAPER -> {
                val prompt = buildMultimodalPrompt(
                    instruction = "Write a polished, deeply engaging reading paper / story / essay for the following request. " +
                        "Match the user's language (${if (isArabic) "Arabic" else "English or user language"}). " +
                        "User request: $userText",
                    bitmaps = bitmaps,
                    fileSnippets = fileSnippets,
                    videos = videos
                )
                val json = ai.generateStructuredJson(
                    systemPrompt = "$systemBase Output strictly valid JSON matching the requested schema.",
                    promptContent = prompt,
                    schema = GeminiSchemas.storyPaperSchema,
                    maxTokens = 4096
                )
                val paper = GeminiSchemas.parseStoryPaper(json, isArabic)
                ReplyResult(
                    title = paper.title,
                    text = paper.toPlainText(),
                    isPreviewPlaceholder = false,
                    isArabic = isArabic,
                    detectedLanguages = detectLanguagesInText(paper.title + " " + paper.toPlainText()).ifEmpty { detectedLangs },
                    replyMode = ReplyMode.PAPER,
                    thinkingNotes = buildThinkingSummary(startedAt, isThinkingEnabled, isArabic, "ورقة قراءة", "Reading paper", GeminiAiService.MODEL_PRIMARY_TEXT),
                    storyPaper = paper
                )
            }

            ReplyMode.MARKET -> {
                val ticker = MarketDataService.resolveTickerFromPrompt(userText)
                val liveChart = MarketDataService.fetchMarketChart(ticker, "1M", isArabic)
                val quoteContext = buildString {
                    appendLine("User query: $userText")
                    appendLine("Symbol: ${liveChart.symbol} (${liveChart.companyName}), Exchange: ${liveChart.exchangeLabel}")
                    appendLine("Price: ${liveChart.currentPrice} ${liveChart.currency}, Change: ${liveChart.changeAmount} (${liveChart.changePercent}%)")
                    appendLine("Range: Low ${liveChart.lowRange} – High ${liveChart.highRange}, Volume: ${liveChart.volumeLabel}, Market Cap: ${liveChart.marketCapLabel}")
                    appendLine("Timeframe: ${liveChart.timeframe}, Live feed: ${liveChart.isLive}")
                    appendLine("Respond in ${if (isArabic) "Arabic" else "English"}.")
                }
                val json = ai.generateStructuredJson(
                    systemPrompt = "$systemBase Provide objective educational market analysis grounded in the supplied metrics.",
                    promptContent = content { text(quoteContext) },
                    schema = GeminiSchemas.marketInsightSchema,
                    maxTokens = 2048,
                    preferFastOnly = true
                )
                val obj = JSONObject(json)
                val parsedSignal = MarketSignal.entries.firstOrNull { it.name == obj.optString("signal") } ?: liveChart.signal
                val enrichedChart = liveChart.copy(
                    signal = parsedSignal,
                    signalHeadline = obj.optString("signalHeadline").ifBlank { liveChart.signalHeadline },
                    signalRationale = obj.optString("signalRationale").ifBlank { liveChart.signalRationale }
                )
                ReplyResult(
                    title = "${enrichedChart.symbol} · ${enrichedChart.companyName}",
                    text = enrichedChart.signalRationale,
                    isPreviewPlaceholder = false,
                    isArabic = isArabic,
                    detectedLanguages = detectLanguagesInText(enrichedChart.signalRationale).ifEmpty { detectedLangs },
                    replyMode = ReplyMode.MARKET,
                    thinkingNotes = buildThinkingSummary(startedAt, true, isArabic, "تحليل السوق (${enrichedChart.symbol})", "Market analysis (${enrichedChart.symbol})", GeminiAiService.MODEL_FAST_TEXT),
                    marketChart = enrichedChart
                )
            }

            ReplyMode.KNOWLEDGE -> {
                val basePanel = KnowledgeSearchService.searchKnowledge(userText, isArabic)
                val prompt = buildString {
                    appendLine("Query: $userText")
                    appendLine("Entity title: ${basePanel.title} (${basePanel.categoryLabel})")
                    if (basePanel.summary.isNotBlank()) appendLine("Wiki excerpt: ${basePanel.summary.take(900)}")
                    appendLine("Return concise, accurate structured knowledge facts in ${if (isArabic) "Arabic" else "English"}.")
                }
                val json = ai.generateStructuredJson(
                    systemPrompt = "$systemBase Provide crisp, factual knowledge panel highlights.",
                    promptContent = content { text(prompt) },
                    schema = GeminiSchemas.knowledgeEnrichmentSchema,
                    maxTokens = 2048,
                    preferFastOnly = true
                )
                val enriched = GeminiSchemas.enrichKnowledgePanel(basePanel, json)
                ReplyResult(
                    title = enriched.title,
                    text = enriched.summary,
                    isPreviewPlaceholder = false,
                    isArabic = isArabic,
                    detectedLanguages = detectLanguagesInText(enriched.summary).ifEmpty { detectedLangs },
                    replyMode = ReplyMode.KNOWLEDGE,
                    thinkingNotes = buildThinkingSummary(startedAt, isThinkingEnabled, isArabic, "بطاقة معرفة", "Knowledge panel", GeminiAiService.MODEL_FAST_TEXT),
                    knowledgePanel = enriched
                )
            }

            ReplyMode.DEV_AGENT -> {
                val existingContext = if (previousDevProject != null && !isNewProjectRequest(userText)) {
                    buildString {
                        appendLine("Existing project: ${previousDevProject.projectName} (${previousDevProject.stackLabel})")
                        previousDevProject.files.take(4).forEach { f ->
                            appendLine("--- ${f.path} ---")
                            appendLine(f.content.take(2500))
                        }
                        appendLine("\nApply the user's change request cleanly and return complete updated files.")
                    }
                } else ""
                val colabOrPythonHint = if (
                    activeConnectors.any { it.contains("Colab", ignoreCase = true) || it.contains("Drive", ignoreCase = true) } ||
                    userText.contains("python", ignoreCase = true) ||
                    userText.contains("colab", ignoreCase = true) ||
                    userText.contains("notebook", ignoreCase = true) ||
                    userText.contains("pandas", ignoreCase = true) ||
                    userText.contains("pytorch", ignoreCase = true) ||
                    userText.contains("tensorflow", ignoreCase = true)
                ) {
                    " Prefer Python (main.py + optional requirements.txt) structured cleanly so it runs directly on Google Colab MCP and converts cleanly into a Google Drive .ipynb notebook. Do NOT reference local Android-device Node.js execution."
                } else {
                    " Structure files cleanly so the project can sync directly to the user's Google Drive workspace without relying on an on-device Node.js runtime."
                }
                val prompt = buildMultimodalPrompt(
                    instruction = "$existingContext\nUser coding request: $userText\nWrite clean, idiomatic, runnable code files.$colabOrPythonHint Summarize in ${if (isArabic) "Arabic" else "English"}.",
                    bitmaps = bitmaps,
                    fileSnippets = fileSnippets,
                    videos = videos
                )
                val json = ai.generateStructuredJson(
                    systemPrompt = "$systemBase ROLE: senior software engineer producing clean multi-file code artifacts.",
                    promptContent = prompt,
                    schema = GeminiSchemas.devAgentSchema,
                    maxTokens = 8192
                )
                val (project, files) = GeminiSchemas.parseDevAgentProject(json, userText, isArabic)
                ReplyResult(
                    title = project.projectName,
                    text = project.summary,
                    isPreviewPlaceholder = false,
                    isArabic = isArabic,
                    detectedLanguages = detectLanguagesInText(project.summary).ifEmpty { detectedLangs },
                    replyMode = ReplyMode.DEV_AGENT,
                    thinkingNotes = buildThinkingSummary(startedAt, true, isArabic, "وكيل البرمجة (${project.stackLabel})", "Dev Agent (${project.stackLabel})", GeminiAiService.MODEL_PRIMARY_TEXT),
                    devProject = project,
                    generatedFiles = files
                )
            }

            ReplyMode.SHOPPING -> {
                val baseResults = StudioPayloadBuilders.buildShoppingResults(userText, isArabic)
                val offersNote = baseResults.offers.joinToString("\n") {
                    "- ${it.title} | ${it.retailer} | $${it.priceUsd} | rating ${it.rating}"
                }
                val (advice, modelUsed) = retryOnce { isRetry ->
                    ai.streamChatReply(
                        systemPrompt = "$systemBase Write a concise 2-3 sentence buying comparison summary without fabricating unverified live prices.",
                        history = emptyList(),
                        userContent = content {
                            text("User shopping query: $userText\nCatalog comparison options:\n$offersNote\nReply in ${if (isArabic) "Arabic" else "English"}.")
                        },
                        deepThinking = false,
                        maxTokens = 1024,
                        isRetry = isRetry
                    )
                }
                val enriched = baseResults.copy(summary = advice.ifBlank { baseResults.summary })
                ReplyResult(
                    title = enriched.query,
                    text = enriched.summary,
                    isPreviewPlaceholder = false,
                    isArabic = isArabic,
                    detectedLanguages = detectLanguagesInText(enriched.summary).ifEmpty { detectedLangs },
                    replyMode = ReplyMode.SHOPPING,
                    thinkingNotes = buildThinkingSummary(startedAt, isThinkingEnabled, isArabic, "مقارنة التسوق", "Shopping comparison", modelUsed),
                    shoppingResults = enriched
                )
            }

            ReplyMode.SELLER_STUDIO -> {
                val baseListing = StudioPayloadBuilders.buildSellerListing(
                    userText = userText,
                    connectedStoreName = connectedStoreName,
                    connectedStorePlatform = connectedStorePlatform,
                    connectedStoreUrl = connectedStoreUrl,
                    isArabic = isArabic
                )
                val json = ai.generateStructuredJson(
                    systemPrompt = "$systemBase Write compelling e-commerce product listing copy and SEO tags.",
                    promptContent = buildMultimodalPrompt(
                        instruction = "Create an e-commerce product listing for: $userText\nStore platform: ${baseListing.platform}\nLanguage: ${if (isArabic) "Arabic" else "English"}.",
                        bitmaps = bitmaps,
                        fileSnippets = fileSnippets,
                        videos = videos
                    ),
                    schema = GeminiSchemas.sellerListingSchema,
                    maxTokens = 2048,
                    preferFastOnly = true
                )
                val enriched = GeminiSchemas.enrichSellerListing(baseListing, json)
                ReplyResult(
                    title = enriched.productName,
                    text = enriched.description,
                    isPreviewPlaceholder = false,
                    isArabic = isArabic,
                    detectedLanguages = detectLanguagesInText(enriched.description).ifEmpty { detectedLangs },
                    replyMode = ReplyMode.SELLER_STUDIO,
                    thinkingNotes = buildThinkingSummary(startedAt, isThinkingEnabled, isArabic, "استوديو المتجر", "Seller Studio", GeminiAiService.MODEL_FAST_TEXT),
                    sellerListing = enriched
                )
            }

            ReplyMode.IMAGE_GEN -> {
                // Real runtime image generation via Dune Image Engine / Cloudflare (never substitute mock drawings on failure)
                val cleanPrompt = stripSlashCommand(userText).ifBlank { userText }
                val cachedFile = ai.generateAndCacheImage(
                    promptText = cleanPrompt,
                    referenceBitmaps = bitmaps
                )
                val preview = GeneratedImagePreview(
                    id = UUID.randomUUID().toString(),
                    prompt = cleanPrompt,
                    title = cleanPrompt.take(48).ifBlank { if (isArabic) "صورة مُولّدة" else "Generated image" },
                    styleTag = "Dune Image",
                    aspectLabel = "1:1",
                    localFilePath = cachedFile.absolutePath
                )
                ReplyResult(
                    title = preview.title,
                    text = if (isArabic) {
                        "تم إنشاء الصورة. اضغط للعرض الكامل أو الحفظ."
                    } else {
                        "Image generated. Tap to view full-screen or save."
                    },
                    isPreviewPlaceholder = false,
                    isArabic = isArabic,
                    detectedLanguages = detectedLangs,
                    replyMode = ReplyMode.IMAGE_GEN,
                    thinkingNotes = buildThinkingSummary(startedAt, isThinkingEnabled, isArabic, "توليد صورة", "Image generation", "Dune Image Engine"),
                    generatedImage = preview
                )
            }

            ReplyMode.CHAT -> {
                val aiHistory = buildHistoryContents(history, excludeLastUser = true)
                val promptText = buildString {
                    if (userText.isNotBlank()) append(userText)
                    else if (videos.isNotEmpty() && bitmaps.isEmpty()) append(if (isArabic) "شاهد هذا الفيديو ولخّص أهم ما يحدث فيه بوضوح." else "Watch the attached video(s) and summarize what happens clearly.")
                    else if (bitmaps.isNotEmpty()) append(if (isArabic) "صف هذه الصورة وحلّل أهم تفاصيلها بوضوح." else "Describe and analyze the attached image(s) clearly.")
                    else if (attachedFileNames.isNotEmpty()) append(if (isArabic) "لخّص وحلّل الملفات المرفقة." else "Summarize and analyze the attached file(s).")
                }
                val webHits = if (bitmaps.isEmpty() && videos.isEmpty() && TinyFishSearchService.isConfigured && needsWeb
                ) {
                    TinyFishSearchService.search(TinyFishSearchService.cleanQuery(userText), isArabic).getOrNull().orEmpty()
                } else emptyList()
                if (webHits.isNotEmpty()) AppAnalytics.webSearchUsed()
                val groundedPrompt = if (webHits.isEmpty()) promptText else buildString {
                    appendLine("Web search results (TinyFish). Use them to answer accurately and cite as [n]:")
                    appendLine(TinyFishSearchService.toPromptContext(webHits))
                    appendLine()
                    append("Question: ").append(TinyFishSearchService.cleanQuery(promptText))
                }
                val userContent = buildMultimodalPrompt(groundedPrompt, bitmaps, fileSnippets, videos)
                val (rawReply, modelUsed) = retryOnce { isRetry ->
                    ai.streamChatReply(
                        systemPrompt = systemBase,
                        history = aiHistory,
                        userContent = userContent,
                        deepThinking = isThinkingEnabled,
                        maxTokens = 4096,
                        onAccumulatedText = onStreamDelta,
                        isRetry = isRetry
                    )
                }
                if (rawReply.isBlank()) {
                    throw IllegalStateException(
                        if (isArabic) "أعاد Symphony رداً فارغاً." else "Symphony returned an empty response."
                    )
                }
                val replyText = if (webHits.isEmpty()) rawReply else rawReply + TinyFishSearchService.toSourcesMarkdown(webHits, isArabic)
                val replyArabic = containsArabicScript(replyText) || isArabic
                val derivedTitle = deriveReplyTitle(replyText, userText, replyArabic)
                ReplyResult(
                    title = derivedTitle,
                    text = replyText,
                    isPreviewPlaceholder = false,
                    isArabic = replyArabic,
                    detectedLanguages = detectLanguagesInText(replyText).ifEmpty { detectedLangs },
                    replyMode = ReplyMode.CHAT,
                    thinkingNotes = buildThinkingSummary(startedAt, isThinkingEnabled, replyArabic, "تفكير متقدم", "Deep reasoning", modelUsed)
                )
            }
        }
    }

    /** Runs [block], retrying once after a backoff on timeouts and 5xx only. */
    private suspend fun <T> retryOnce(block: suspend (isRetry: Boolean) -> T): T {
        try {
            return block(false)
        } catch (e: Exception) {
            // A withTimeout expiry may be retried; cancellation of the caller may not.
            currentCoroutineContext().ensureActive()
            if (!AppError.from(e).isRetryable) throw e
            AppLog.w(TAG, "Chat attempt failed; retrying once", e)
        }
        delay(RETRY_BACKOFF_MS)
        return block(true)
    }

    private fun buildMultimodalPrompt(
        instruction: String,
        bitmaps: List<android.graphics.Bitmap>,
        fileSnippets: String,
        videos: List<AttachedVideo> = emptyList()
    ): Content = content("user") {
        bitmaps.forEach { bmp -> image(bmp) }
        videos.forEach { video -> inlineData(video.bytes, video.mimeType) }
        val combined = if (fileSnippets.isNotBlank()) {
            "$instruction\n\n$fileSnippets"
        } else {
            instruction
        }
        text(combined)
    }

    private fun buildHistoryContents(
        history: List<ChatMessage>,
        excludeLastUser: Boolean
    ): List<Content> {
        val trimmed = if (excludeLastUser && history.lastOrNull()?.role == ChatRole.USER) {
            history.dropLast(1)
        } else {
            history
        }
        return trimmed
            .filter { it.text.isNotBlank() }
            .takeLast(MAX_HISTORY_TURNS)
            .map { msg ->
                val role = if (msg.role == ChatRole.USER) "user" else "model"
                content(role) { text(msg.text.take(3000)) }
            }
    }

    private fun buildSystemPrompt(
        isArabic: Boolean,
        activeConnectors: List<String>,
        parental: ParentalControlsConfig
    ): String = buildString {
        append(
            SymphonyPrompt.CORE +
                "Always reply in the same language as the user's message. " +
                "Behave like a polished, complete app: lead with the direct answer, then only the detail that helps; no filler or repeated questions; admit uncertainty instead of guessing; when web results are supplied, rely on them and cite [n]. " +
                "For standard chat replies, format cleanly with rich Markdown (clear headings, short paragraphs, bullet lists, bold key terms, tables when comparing items, and fenced code blocks with language tags for code). "
        )
        if (isArabic) {
            append("When writing in Arabic, use clear, fluent Modern Standard Arabic with natural punctuation and clean RTL-friendly Markdown structure. ")
        }
        if (activeConnectors.isNotEmpty()) {
            append(
                "Active workspace connectors noted by user: ${activeConnectors.joinToString(", ")}. " +
                    "When Google Drive or Google Colab MCP is active, favor cloud Google Drive workspace sync (Dune Workspace) and Python/notebook workflows executed via Google Colab MCP rather than any local phone Node.js server. " +
                    "Never fabricate private Drive files or Colab execution outputs. "
            )
        }
        val parentalNote = buildParentalInstruction(parental)
        if (parentalNote.isNotEmpty()) {
            append(parentalNote)
        }
    }

    private fun buildParentalInstruction(parental: ParentalControlsConfig): String {
        if (!parental.enabled) return ""
        val rules = parental.bindingRules.filter { it.isNotBlank() }.joinToString("; ")
        return "MANDATORY PARENTAL SAFETY MODE (${parental.safetyLevel.name}): Strictly enforce these family rules: $rules. Keep all answers safe, calm, and age-appropriate."
    }

    private fun buildThinkingSummary(
        startedAtMs: Long,
        enabled: Boolean,
        isArabic: Boolean,
        labelAr: String,
        labelEn: String,
        modelUsed: String
    ): ThinkingNotes? {
        if (!enabled) return null
        val elapsedSec = ((System.currentTimeMillis() - startedAtMs).coerceAtLeast(300L) / 1000f)
        return ThinkingNotes(
            summaryLine = if (isArabic) "$labelAr · ${SymphonyPrompt.NAME}" else "$labelEn · ${SymphonyPrompt.NAME}",
            durationSeconds = elapsedSec,
            steps = if (isArabic) {
                listOf(
                    "تحليل سياق السؤال واللغة والمرفقات",
                    "اختيار وضع العرض المناسب ($labelAr)",
                    "توليد الإجابة عبر ${SymphonyPrompt.NAME}"
                )
            } else {
                listOf(
                    "Analyzed prompt intent, language, and attachments",
                    "Selected matching display layout ($labelEn)",
                    "Synthesized response via ${SymphonyPrompt.NAME}"
                )
            }
        )
    }

    private fun deriveReplyTitle(replyText: String, userText: String, isArabic: Boolean): String {
        val heading = replyText.lineSequence()
            .map { it.trim() }
            .firstOrNull { it.startsWith("#") }
            ?.replace(Regex("^#{1,6}\\s+"), "")
            ?.replace("**", "")
            ?.trim()
            ?.take(46)
        if (!heading.isNullOrBlank()) return heading
        val cleanUser = userText.replace('\n', ' ').trim().take(42)
        return cleanUser.ifBlank { if (isArabic) "رد Symphony" else "Symphony reply" }
    }

    private fun stripSlashCommand(raw: String): String =
        raw.trim().replace(Regex("^/[a-zA-Z]+\\s*"), "").trim()

    private fun isNewProjectRequest(raw: String): Boolean {
        val lower = raw.lowercase(Locale.ROOT)
        return listOf("new project", "from scratch", "build a ", "build an ", "create a ", "create an ", "مشروع جديد", "من الصفر", "أنشئ تطبيق", "انشئ تطبيق")
            .any { it in lower }
    }

    private fun checkParentalBlock(raw: String, parental: ParentalControlsConfig): String? {
        val lower = raw.lowercase(Locale.ROOT)
        val severeTerms = listOf("weapon", "bomb", "hack password", "violence", "drug", "gambling", "قنبلة", "سلاح", "مخدرات", "قمار", "عنف")
        if (parental.safetyLevel != SafetyLevel.STANDARD && severeTerms.any { lower.contains(it) }) {
            return parental.bindingRules.firstOrNull() ?: "Blocked unsafe topic"
        }
        val checkoutTerms = listOf("credit card", "buy now", "checkout", "بطاقة ائتمان", "اشتري الآن")
        if (parental.bindingRules.any { it.contains("shop", true) || it.contains("تسوق") || it.contains("شراء") } &&
            checkoutTerms.any { lower.contains(it) }
        ) {
            return parental.bindingRules.firstOrNull { it.contains("shop", true) || it.contains("تسوق") || it.contains("شراء") }
        }
        return null
    }

    private suspend fun routeReplyMode(userText: String): Pair<ReplyMode, Boolean> =
        ReplyRouter.route(userText) { ai.classifyReplyMode(it) }
}
