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
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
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
        websiteMcp: WebsiteMcpAgentContext?,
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
        // The user is asking the AI to manage an already-connected website: answer in chat and let the
        // model call that site's MCP tools (even when Agent mode is on, unless it is a brand-new build).
        val manageSiteViaMcp = websiteMcp != null && websiteMcp.hasTools &&
            isWebsiteManagementRequest(userText, websiteMcp.siteNames)
        val effectiveMode = when {
            isCreateImageMode -> ReplyMode.IMAGE_GEN
            manageSiteViaMcp -> ReplyMode.CHAT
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
                val requestedStack = detectRequestedStack(userText)
                val switchStack = previousDevProject != null &&
                    requestedStack != null &&
                    !previousDevProject.stackLabel.contains(requestedStack.first, ignoreCase = true)
                val startFresh = previousDevProject == null || switchStack || isNewProjectRequest(userText)
                val existingContext = if (!startFresh && previousDevProject != null) {
                    buildString {
                        appendLine("Existing project: ${previousDevProject.projectName} (${previousDevProject.stackLabel})")
                        previousDevProject.files.take(6).forEach { f ->
                            appendLine("--- ${f.path} (${f.language}) ---")
                            appendLine(f.content.take(2500))
                        }
                        appendLine("\nApply the user's change request cleanly and return complete updated files in the SAME stack (${previousDevProject.stackLabel}).")
                    }
                } else ""
<<<<<<< HEAD
                val websiteMcpHint = if (
=======
                val aiManagedSite = wantsAiManagedWebsite(userText)
                val websiteMcpHint = if (
                    aiManagedSite ||
>>>>>>> 953ed56 (Update project with latest changes)
                    activeConnectors.any { it.contains("Website MCP", ignoreCase = true) } ||
                    (userText.contains("mcp", ignoreCase = true) && (userText.contains("website", ignoreCase = true) || userText.contains("site", ignoreCase = true) || userText.contains("موقع", ignoreCase = true)))
                ) {
                    " WEBSITE + MCP REQUIREMENT: Include a built-in Streamable HTTP MCP endpoint (`/mcp`) in a Cloudflare Worker (`src/worker.js` + `wrangler.toml`) alongside the static site (`public/index.html`, `public/styles.css`, `public/app.js`). Protect `/mcp` with constant-time SHA-256 Bearer token verification (`env.MCP_AUTH_TOKEN`), expose tools to read and update site content (`get_site_content`, `update_hero`, `upsert_section`, `delete_section`, `create_page`, `list_pages`), escape HTML and render user content safely via `textContent` (never `innerHTML`), and include clear deploy steps in `README.md` so the user can connect it inside Dune's AI Task Hub."
                } else {
                    ""
                }
                val stackRule = when {
                    websiteMcpHint.isNotEmpty() -> websiteMcpHint
                    requestedStack != null -> " STRICT STACK FIDELITY: The user explicitly requested **${requestedStack.first}**. ${requestedStack.second} Do NOT substitute plain standalone HTML/CSS/JS when a different framework or language was requested. Put the main source entry file FIRST in the `files` array."
                    activeConnectors.any { it.contains("Colab", ignoreCase = true) } -> " Prefer Python (main.py + optional requirements.txt) structured cleanly so it runs directly on Google Colab MCP and converts cleanly into a Google Drive .ipynb notebook."
                    else -> " Match the exact programming language and framework implied by the user's request (React, Python, C++, Rust, Go, Kotlin, Swift, HTML/CSS/JS, etc.) with idiomatic project files, and put the primary entry source file FIRST in `files`."
                }
                val prompt = buildMultimodalPrompt(
                    instruction = "$existingContext\nUser coding request: $userText\nWrite complete, clean, idiomatic, runnable project files.$stackRule Summarize clearly in ${if (isArabic) "Arabic" else "English"}.",
                    bitmaps = bitmaps,
                    fileSnippets = fileSnippets,
                    videos = videos
                )
                val json = ai.generateStructuredJson(
                    systemPrompt = "$systemBase ROLE: senior polyglot software engineer. You ALWAYS build in the exact language and framework requested by the user (React/TSX, Next.js, Vue, Python, C++, C, Rust, Go, Kotlin, Java, Swift, Flutter, C#, SQL, etc.) and NEVER silently fall back to plain HTML. Always order `files` with the main source entry file first.",
                    promptContent = prompt,
                    schema = GeminiSchemas.devAgentSchema,
                    maxTokens = 8192,
                    thinkingLevel = ThinkingLevel.MEDIUM,
                    primaryTimeoutMs = 65_000L
                )
                val (project, files) = GeminiSchemas.parseDevAgentProject(json, userText, isArabic)
                val realSteps = buildList {
                    if (isArabic) {
                        add("تحديد التقنية المطلوبة: ${project.stackLabel}")
                        project.files.take(6).forEach { f -> add("إنشاء الملف ${f.path} (${f.language})") }
                        add("تجهيز أمر التشغيل: ${project.cliCommand}")
                    } else {
                        add("Locked stack to ${project.stackLabel}")
                        project.files.take(6).forEach { f -> add("Created ${f.path} (${f.language})") }
                        add("Configured run command: ${project.cliCommand}")
                    }
                }
<<<<<<< HEAD
=======
                val replyBody = if (websiteMcpHint.isNotEmpty()) {
                    project.summary + websiteMcpNextSteps(isArabic)
                } else project.summary
>>>>>>> 953ed56 (Update project with latest changes)
                ReplyResult(
                    title = project.projectName,
                    text = replyBody,
                    isPreviewPlaceholder = false,
                    isArabic = isArabic,
                    detectedLanguages = detectLanguagesInText(project.summary).ifEmpty { detectedLangs },
                    replyMode = ReplyMode.DEV_AGENT,
                    thinkingNotes = buildThinkingSummary(
                        startedAtMs = startedAt,
                        enabled = true,
                        isArabic = isArabic,
                        labelAr = "بناء مشروع ${project.stackLabel}",
                        labelEn = "Built ${project.stackLabel}",
                        modelUsed = GeminiAiService.MODEL_PRIMARY_TEXT,
                        customSteps = realSteps
                    ),
                    devProject = project,
                    generatedFiles = files,
                    completedEditSteps = project.files.map { "Creating ${it.path}" }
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
                var websiteToolCalls = 0
                val (rawReply, modelUsed) = if (websiteMcp != null && websiteMcp.hasTools) {
                    retryOnce { isRetry ->
                        if (isRetry && websiteToolCalls > 0) {
                            // Never replay website changes: a retry could apply the same edit twice.
                            throw IllegalStateException(
                                if (isArabic) "تم تنفيذ بعض التعديلات على الموقع قبل انقطاع الرد، لذلك لم أُعد المحاولة تلقائياً لتجنب تكرارها. تحقق من الموقع ثم أعد الطلب."
                                else "Some website changes were already applied before the reply was interrupted, so I did not retry automatically (to avoid applying them twice). Check the site, then ask again."
                            )
                        }
                        ai.toolChatReply(
                            systemPrompt = systemBase + websiteMcp.systemPromptAddendum(isArabic),
                            history = aiHistory,
                            userContent = userContent,
                            declarations = websiteMcp.declarations,
                            deepThinking = isThinkingEnabled,
                            executeTool = { name, args ->
                                websiteToolCalls++
                                websiteMcp.execute(name, args)
                            },
                            maxTokens = 4096,
                            onProgress = onStreamDelta,
                            isRetry = isRetry
                        )
                    }
                } else {
                    retryOnce { isRetry ->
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
                }
                if (rawReply.isBlank()) {
                    throw IllegalStateException(
                        if (isArabic) "أعاد Symphony رداً فارغاً." else "Symphony returned an empty response."
                    )
                }
                val replyText = if (webHits.isEmpty()) rawReply else rawReply + TinyFishSearchService.toSourcesMarkdown(webHits, isArabic)
                val replyArabic = containsArabicScript(replyText) || isArabic
                val derivedTitle = deriveReplyTitle(replyText, userText, replyArabic)
                val chatSteps = buildList {
                    if (isArabic) {
                        add(if (isThinkingEnabled) "تفعيل وضع التفكير العميق" else "معالجة الطلب مباشرة")
                        if (webHits.isNotEmpty()) add("توثيق الإجابة من ${webHits.size} نتائج ويب")
<<<<<<< HEAD
=======
                        if (websiteToolCalls > 0) add("إدارة الموقع عبر MCP ($websiteToolCalls استدعاء)")
>>>>>>> 953ed56 (Update project with latest changes)
                        if (activeConnectors.isNotEmpty()) add("مراعاة الروابط النشطة: ${activeConnectors.joinToString("، ")}")
                        if (bitmaps.isNotEmpty() || videos.isNotEmpty() || fileSnippets.isNotBlank()) add("تحليل المرفقات والملفات المرسلة")
                    } else {
                        add(if (isThinkingEnabled) "Applied deeper reasoning pass" else "Processed request directly")
                        if (webHits.isNotEmpty()) add("Grounded with ${webHits.size} live web result(s)")
<<<<<<< HEAD
=======
                        if (websiteToolCalls > 0) add("Managed the website via MCP ($websiteToolCalls call(s))")
>>>>>>> 953ed56 (Update project with latest changes)
                        if (activeConnectors.isNotEmpty()) add("Aware of active connectors: ${activeConnectors.joinToString(", ")}")
                        if (bitmaps.isNotEmpty() || videos.isNotEmpty() || fileSnippets.isNotBlank()) add("Analyzed attached media/files")
                    }
                }
                ReplyResult(
                    title = derivedTitle,
                    text = replyText,
                    isPreviewPlaceholder = false,
                    isArabic = replyArabic,
                    detectedLanguages = detectLanguagesInText(replyText).ifEmpty { detectedLangs },
                    replyMode = ReplyMode.CHAT,
                    thinkingNotes = buildThinkingSummary(
                        startedAtMs = startedAt,
<<<<<<< HEAD
                        enabled = isThinkingEnabled || webHits.isNotEmpty(),
=======
                        enabled = isThinkingEnabled || webHits.isNotEmpty() || websiteToolCalls > 0,
>>>>>>> 953ed56 (Update project with latest changes)
                        isArabic = replyArabic,
                        labelAr = "تفكير متقدم",
                        labelEn = "Deep reasoning",
                        modelUsed = modelUsed,
                        customSteps = chatSteps
                    )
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
                    "When GitHub is active, mention that generated projects can be pushed to a connected GitHub repository directly from the Code Viewer or Connectors Hub. " +
                    "When Firebase is active, help design Firestore collections/rules/documents that fit the user's connected Firebase project. " +
                    "When Google Maps is active, help plan routes, places, and itineraries cleanly. " +
                    "When Gmail, Google Docs, or Google Sheets are active, help the user plan emails, document content, or spreadsheet structures clearly so they can execute them in Dune's AI Task Hub (bread icon). " +
                    "When Website MCP is active, help the user inspect, edit, or design tools for their connected `/mcp` website endpoint. " +
                    "Never fabricate private emails, Google Docs, Google Sheets, Drive files, GitHub repos, Firebase documents, Colab outputs, or live Website MCP tool results that were not provided in the prompt. "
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
        modelUsed: String,
        customSteps: List<String> = emptyList()
    ): ThinkingNotes? {
        if (!enabled) return null
        val elapsedSec = ((System.currentTimeMillis() - startedAtMs).coerceAtLeast(300L) / 1000f)
        val steps = customSteps.ifEmpty {
            if (isArabic) {
                listOf("تحليل سياق الطلب واللغة", "اختيار العرض المناسب ($labelAr)")
            } else {
                listOf("Analyzed prompt intent and language", "Selected matching view ($labelEn)")
            }
        }
        return ThinkingNotes(
            summaryLine = if (isArabic) "$labelAr · ${SymphonyPrompt.NAME}" else "$labelEn · ${SymphonyPrompt.NAME}",
            durationSeconds = elapsedSec,
            steps = steps
        )
    }

    private fun detectRequestedStack(raw: String): Pair<String, String>? {
        val lower = raw.lowercase(Locale.ROOT)
        return when {
            Regex("\\bnext\\.?js\\b|\\bnextjs\\b").containsMatchIn(lower) ->
                "Next.js + React + TypeScript" to "Generate App Router React files (`app/page.tsx`, `app/layout.tsx`, `package.json`, `app/globals.css`)."
            Regex("\\breact\\b").containsMatchIn(lower) ->
                "React + Vite" to "Generate real React component files (`src/App.tsx` or `src/App.jsx`, `src/main.tsx`/`src/main.jsx`, `src/index.css`, `package.json`, `vite.config.ts`/`vite.config.js`, and minimal `index.html` last)."
            Regex("\\bvue\\b").containsMatchIn(lower) ->
                "Vue 3 + Vite" to "Generate real Vue SFC files (`src/App.vue`, `src/main.ts`, `package.json`, `vite.config.ts`)."
            Regex("\\bsvelte\\b").containsMatchIn(lower) ->
                "Svelte + Vite" to "Generate real Svelte files (`src/App.svelte`, `src/main.js`, `package.json`)."
            Regex("\\bc\\+\\+\\b|\\bcpp\\b").containsMatchIn(lower) ->
                "C++20" to "Generate real C++ files (`src/main.cpp` or `main.cpp`, optional headers `.hpp`, and `CMakeLists.txt`). Do NOT generate HTML or JS."
            Regex("\\brust\\b|\\bcargo\\b").containsMatchIn(lower) ->
                "Rust" to "Generate real Rust files (`src/main.rs`, optional modules, and `Cargo.toml`). Do NOT generate HTML or JS."
            Regex("\\bgolang\\b|\\bgo\\s+(app|api|cli|server|program|script|service|bot)\\b").containsMatchIn(lower) ->
                "Go" to "Generate real Go files (`main.go`, `go.mod`, optional packages). Do NOT generate HTML or JS."
            Regex("\\bpython\\b|\\bfastapi\\b|\\bdjango\\b|\\bflask\\b|\\bpandas\\b|\\bpytorch\\b|\\btensorflow\\b|\\bcolab\\b|\\bnotebook\\b").containsMatchIn(lower) ->
                "Python" to "Generate real Python files (`main.py` or `app.py`, optional modules, and `requirements.txt`). Do NOT generate HTML unless the user specifically asks for templates."
            Regex("\\bflutter\\b|\\bdart\\b").containsMatchIn(lower) ->
                "Flutter / Dart" to "Generate real Dart/Flutter files (`lib/main.dart`, optional widgets, and `pubspec.yaml`)."
            Regex("\\bswiftui\\b|\\bswift\\b").containsMatchIn(lower) ->
                "Swift / SwiftUI" to "Generate real Swift files (`App.swift`, `ContentView.swift`, optional `Package.swift`)."
            Regex("\\bkotlin\\b|\\bjetpack compose\\b|\\bandroid\\b").containsMatchIn(lower) ->
                "Kotlin" to "Generate real Kotlin files (`Main.kt` or `MainActivity.kt`, optional models/screens)."
            Regex("\\bjava\\b|\\bspring\\b").containsMatchIn(lower) ->
                "Java" to "Generate real Java files (`Main.java` / Spring controllers and `pom.xml` or `build.gradle`)."
            Regex("\\bc#\\b|\\bcsharp\\b|\\.net\\b").containsMatchIn(lower) ->
                "C# / .NET" to "Generate real C# files (`Program.cs`, optional classes, and `.csproj`)."
            Regex("\\btypescript\\b").containsMatchIn(lower) ->
                "TypeScript" to "Generate real TypeScript files (`src/index.ts`, `tsconfig.json`, `package.json`)."
            Regex("\\bnode\\.?js\\b|\\bexpress\\b").containsMatchIn(lower) ->
                "Node.js + Express" to "Generate real backend files (`src/index.js`, `package.json`)."
            Regex("\\bsql\\b|\\bpostgres\\b|\\bmysql\\b|\\bsqlite\\b").containsMatchIn(lower) ->
                "SQL" to "Generate real SQL schema/query files (`schema.sql`, `queries.sql`)."
            else -> null
        }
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

    /** True when the user wants a website AND wants the AI to be able to manage/update it afterwards. */
    private fun wantsAiManagedWebsite(raw: String): Boolean {
        val l = raw.lowercase(Locale.ROOT)
        val mentionsSite = listOf("website", "web site", "landing page", " site", "موقع", "صفحة هبوط").any { it in " $l" }
        if (!mentionsSite) return false
        return listOf(
            "manage it with ai", "manage it by ai", "manage it using ai", "manage with ai", "managed by ai",
            "ai-managed", "ai managed", "control it with ai", "edit it with ai", "update it with ai",
            "update it by ai", "ai to manage", "ai can manage", "ai to update", "ai to edit", "let ai manage",
            "through ai", "via ai", "talk to ai to", "ask ai to update", "ask ai to edit",
            "ادارته بالذكاء", "إدارته بالذكاء", "اديره بالذكاء", "أديره بالذكاء", "ادير الموقع بالذكاء",
            "تحديثه بالذكاء", "تعديله بالذكاء", "أتحكم فيه بالذكاء", "اتحكم فيه بالذكاء", "يديره الذكاء",
            "ادارته بواسطة", "إدارته بواسطة", "بواسطة الذكاء", "عن طريق الذكاء", "عبر الذكاء",
            "ادارته بال ai", "إدارته بال ai", "أديره بال ai", "اديره بال ai", "ادارته بـ ai", "إدارته بـ ai"
        ).any { it in l }
    }

    /** True when the user is asking to read/change content of an already-connected website. */
    private fun isWebsiteManagementRequest(raw: String, siteNames: List<String>): Boolean {
        if (isNewProjectRequest(raw)) return false
        val l = raw.lowercase(Locale.ROOT)
        if (siteNames.any { it.length >= 3 && it.lowercase(Locale.ROOT) in l }) return true
        val genericSite = listOf("my site", "my website", "the website", "موقعي", "موقعنا", "الموقع").any { it in l }
        if (!genericSite) return false
        val verbs = listOf(
            "change", "edit", "update", "add", "rename", "replace", "show", "read", "list", "publish", "rewrite",
            "غيّر", "غير ", "عدّل", "عدل", "حدّث", "حدث", "أضف", "اضف", "اعرض", "أظهر", "اقرأ", "اكتب", "بدّل", "بدل"
        ).any { it in l }
        val nouns = listOf(
            "hero", "headline", "title", "heading", "section", "page", "text", "content", "copy", "subtitle",
            "description", "banner", "العنوان", "عنوان", "القسم", "قسم", "الصفحة", "صفحة", "المحتوى", "محتوى",
            "النص", "نص", "الوصف", "البانر", "الرئيسية"
        ).any { it in l }
        return verbs && nouns
    }

    private fun websiteMcpNextSteps(isArabic: Boolean): String = if (isArabic) {
        "\n\n---\n**لإدارة الموقع بالذكاء الاصطناعي:**\n" +
            "1. انشر المشروع على Cloudflare Workers واضبط `MCP_AUTH_TOKEN` كما في README.\n" +
            "2. افتح **مهمة AI ← Website MCP** وأدخل رابط `/mcp` والتوكن.\n" +
            "3. بعد الربط اطلب مني هنا مثل: «غيّر عنوان موقعي الرئيسي» وسأنفّذه عبر أدوات MCP."
    } else {
        "\n\n---\n**To manage this site with AI:**\n" +
            "1. Deploy the project to Cloudflare Workers and set `MCP_AUTH_TOKEN` as described in the README.\n" +
            "2. Open **AI Task → Website MCP** and enter your `/mcp` URL and token.\n" +
            "3. Then just ask me here, e.g. \"change my site's hero title\", and I'll apply it through the MCP tools."
    }

    private fun isNewProjectRequest(raw: String): Boolean {
        val lower = raw.lowercase(Locale.ROOT)
        return listOf(
            "new project", "from scratch", "start over", "build a ", "build an ", "build me ",
            "create a ", "create an ", "make me ", "make a ", "write a ", "generate a ", "scaffold ",
            "مشروع جديد", "من الصفر", "أنشئ تطبيق", "انشئ تطبيق", "ابني تطبيق", "ابن تطبيق",
            "ابني موقع", "ابن موقع", "اصنع لي", "اعمل لي"
        ).any { it in lower }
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
