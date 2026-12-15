package com.example.data

import android.content.Context
import com.example.model.ChatMessage
import com.example.model.HighlightTone
import com.example.model.PaperParagraph
import com.example.model.ReplyMode
import com.example.model.SciencePaperData
import com.example.model.StoryPaperData
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Result returned by [ChatReplyRepository].
 * Marked with [isPreviewPlaceholder] when running without a live AI backend.
 */
data class ReplyResult(
    val title: String,
    val text: String,
    val isPreviewPlaceholder: Boolean,
    val isArabic: Boolean,
    val detectedLanguages: List<String> = emptyList(),
    val replyMode: ReplyMode = ReplyMode.CHAT,
    val thinkingNotes: com.example.model.ThinkingNotes? = null,
    val sciencePaper: SciencePaperData? = null,
    val storyPaper: StoryPaperData? = null,
    val marketChart: com.example.model.MarketChartData? = null,
    val devProject: com.example.model.DevAgentProject? = null,
    val generatedImage: com.example.model.GeneratedImagePreview? = null,
    val generatedFiles: List<com.example.model.GeneratedFileAttachment> = emptyList(),
    val shoppingResults: com.example.model.ShoppingResultsData? = null,
    val sellerListing: com.example.model.SellerListingData? = null,
    val knowledgePanel: com.example.model.KnowledgePanelData? = null,
    val officeDocument: com.example.model.OfficeWorkspaceDocument? = null
)

/**
 * Single abstraction for chat reply generation.
 * Backed by [LocalPreviewReplyRepository] plus live public data sources
 * (Wikipedia for Science papers & Knowledge panels, Yahoo Finance for Market charts).
 */
interface ChatReplyRepository {
    suspend fun generateReply(
        userText: String,
        hasImage: Boolean,
        imageCount: Int = if (hasImage) 1 else 0,
        imageUris: List<String> = emptyList(),
        attachedFileNames: List<String> = emptyList(),
        attachedFiles: List<com.example.model.AttachedUserFile> = emptyList(),
        isThinkingEnabled: Boolean,
        replyMode: ReplyMode,
        activeConnectors: List<String> = emptyList(),
        isAgentModeEnabled: Boolean = false,
        isCreateImageMode: Boolean = false,
        isVoiceTurn: Boolean = false,
        voiceLanguageTag: String = "en-US",
        parental: com.example.model.ParentalControlsConfig = com.example.model.ParentalControlsConfig(),
        connectedStoreName: String = "",
        connectedStorePlatform: String = "Shopify",
        connectedStoreUrl: String = "",
        history: List<ChatMessage>,
        onStreamDelta: ((String) -> Unit)? = null
    ): ReplyResult

    suspend fun applyOfficeAiEdit(
        document: com.example.model.OfficeWorkspaceDocument,
        instruction: String
    ): Pair<com.example.model.OfficeWorkspaceDocument, String> =
        OfficeStudioBuilder.applyAiCommand(document, instruction)
}

class LocalPreviewReplyRepository(
    @Suppress("unused") private val context: Context
) : ChatReplyRepository {

    override suspend fun generateReply(
        userText: String,
        hasImage: Boolean,
        imageCount: Int,
        imageUris: List<String>,
        attachedFileNames: List<String>,
        attachedFiles: List<com.example.model.AttachedUserFile>,
        isThinkingEnabled: Boolean,
        replyMode: ReplyMode,
        activeConnectors: List<String>,
        isAgentModeEnabled: Boolean,
        isCreateImageMode: Boolean,
        isVoiceTurn: Boolean,
        voiceLanguageTag: String,
        parental: com.example.model.ParentalControlsConfig,
        connectedStoreName: String,
        connectedStorePlatform: String,
        connectedStoreUrl: String,
        history: List<ChatMessage>,
        onStreamDelta: ((String) -> Unit)?
    ): ReplyResult {
        val isArabic = containsArabic(userText)
        val detectedLangs = com.example.ui.theme.detectLanguagesInText(userText)

        // Enforce Parental Security binding rules before generating content
        if (parental.enabled) {
            val blocked = checkParentalBlock(userText, parental)
            if (blocked != null) {
                delay(240L)
                return ReplyResult(
                    title = if (isArabic) "حماية الوالدين مفعّلة" else "Parental safety active",
                    text = if (isArabic) {
                        "> [!NOTE]\n> تم إيقاف هذا الطلب تلقائياً وفق قاعدة الوالدين:\n> **«$blocked»**\n\nيمكن للوالدين تعديل القواعد من **الإعدادات ← أمان الوالدين**."
                    } else {
                        "> [!NOTE]\n> This request was paused by an active parental binding rule:\n> **\"$blocked\"**\n\nA parent can adjust rules anytime in **Settings → Parental Security**."
                    },
                    isPreviewPlaceholder = false,
                    isArabic = isArabic,
                    detectedLanguages = detectedLangs,
                    replyMode = ReplyMode.CHAT
                )
            }
        }

        val previousDevProject = history.lastOrNull { it.devProject != null }?.devProject
        val previousOfficeDoc = history.lastOrNull { it.officeDocument != null }?.officeDocument
        val detectedMode = detectPromptReplyMode(userText)
        val effectiveMode = when {
            isCreateImageMode -> ReplyMode.IMAGE_GEN
            isAgentModeEnabled -> ReplyMode.DEV_AGENT
            replyMode != ReplyMode.CHAT -> replyMode
            detectedMode != ReplyMode.CHAT -> detectedMode
            previousOfficeDoc != null && OfficeStudioBuilder.isOfficeFollowUp(userText, previousOfficeDoc) ->
                ReplyMode.OFFICE_STUDIO
            previousDevProject != null && isDevModificationFollowUp(userText, previousDevProject) ->
                ReplyMode.DEV_AGENT
            else -> ReplyMode.CHAT
        }

        val showThinking = isThinkingEnabled ||
            effectiveMode in setOf(ReplyMode.DEV_AGENT, ReplyMode.MARKET, ReplyMode.SCIENCE)

        when (effectiveMode) {
            ReplyMode.SCIENCE -> {
                val cleanQuery = extractScienceQuery(userText)
                val paper = ScienceSearchService.searchSpecimen(cleanQuery, isArabic)
                return ReplyResult(
                    title = paper.sourceTitle.ifBlank { paper.headlinePrimary },
                    text = paper.abstractText,
                    isPreviewPlaceholder = !paper.isLiveSearch,
                    isArabic = isArabic,
                    detectedLanguages = detectedLangs,
                    replyMode = ReplyMode.SCIENCE,
                    thinkingNotes = if (showThinking) {
                        StudioPayloadBuilders.buildThinkingNotes(
                            userText,
                            if (isArabic) "ورقة بحث علمي" else "Science paper search",
                            detectedLangs,
                            isArabic,
                            activeConnectors
                        )
                    } else null,
                    sciencePaper = paper
                )
            }

            ReplyMode.MARKET -> {
                val ticker = MarketDataService.resolveTickerFromPrompt(userText)
                val chart = MarketDataService.fetchMarketChart(ticker, "1M", isArabic)
                return ReplyResult(
                    title = "${chart.symbol} · ${chart.companyName}",
                    text = chart.signalRationale,
                    isPreviewPlaceholder = !chart.isLive,
                    isArabic = isArabic,
                    detectedLanguages = detectedLangs,
                    replyMode = ReplyMode.MARKET,
                    thinkingNotes = StudioPayloadBuilders.buildThinkingNotes(
                        userText,
                        if (isArabic) "تحليل السوق المباشر (${chart.symbol})" else "Live market analysis (${chart.symbol})",
                        detectedLangs,
                        isArabic,
                        activeConnectors
                    ),
                    marketChart = chart
                )
            }

            ReplyMode.DEV_AGENT -> {
                delay(if (isThinkingEnabled) 260L else 180L)
                val wantsBrandNew = previousDevProject == null || isNewProjectRequest(userText)
                val (project, files) = if (!wantsBrandNew && previousDevProject != null) {
                    StudioPayloadBuilders.modifyDevAgentProject(previousDevProject, userText, isArabic)
                } else {
                    StudioPayloadBuilders.buildDevAgentProject(userText, isArabic)
                }
                val title = if (!wantsBrandNew && previousDevProject != null) {
                    if (isArabic) "تحديث ${project.projectName}" else "Updated ${project.projectName}"
                } else {
                    project.projectName
                }
                return ReplyResult(
                    title = title,
                    text = project.summary,
                    isPreviewPlaceholder = true,
                    isArabic = isArabic,
                    detectedLanguages = detectedLangs,
                    replyMode = ReplyMode.DEV_AGENT,
                    thinkingNotes = if (isThinkingEnabled) {
                        StudioPayloadBuilders.buildThinkingNotes(
                            userText,
                            if (isArabic) "وكيل البرمجة المباشر (${project.stackLabel})" else "Live Dev Agent (${project.stackLabel})",
                            detectedLangs,
                            isArabic,
                            activeConnectors
                        )
                    } else null,
                    devProject = project,
                    generatedFiles = files
                )
            }

            ReplyMode.IMAGE_GEN -> {
                delay(120L)
                val img = StudioPayloadBuilders.buildGeneratedImage(userText, isArabic)
                return ReplyResult(
                    title = img.title,
                    text = if (isArabic) {
                        "تم إنشاء معاينة مرئية لطلبك ويمكنك حفظها بصيغة PNG أو فتحها بملء الشاشة."
                    } else {
                        "Rendered a local visual preview for your prompt. Tap to view full-screen or save as PNG."
                    },
                    isPreviewPlaceholder = true,
                    isArabic = isArabic,
                    detectedLanguages = detectedLangs,
                    replyMode = ReplyMode.IMAGE_GEN,
                    thinkingNotes = if (isThinkingEnabled) {
                        StudioPayloadBuilders.buildThinkingNotes(
                            userText,
                            if (isArabic) "إنشاء صورة" else "Image studio",
                            detectedLangs,
                            isArabic,
                            activeConnectors
                        )
                    } else null,
                    generatedImage = img
                )
            }

            ReplyMode.SHOPPING -> {
                delay(380L)
                val results = StudioPayloadBuilders.buildShoppingResults(userText, isArabic)
                return ReplyResult(
                    title = results.query,
                    text = results.summary,
                    isPreviewPlaceholder = true,
                    isArabic = isArabic,
                    detectedLanguages = detectedLangs,
                    replyMode = ReplyMode.SHOPPING,
                    thinkingNotes = if (isThinkingEnabled) {
                        StudioPayloadBuilders.buildThinkingNotes(
                            userText,
                            if (isArabic) "بحث ومقارنة التسوق" else "Shopping comparison",
                            detectedLangs,
                            isArabic,
                            activeConnectors
                        )
                    } else null,
                    shoppingResults = results
                )
            }

            ReplyMode.SELLER_STUDIO -> {
                delay(380L)
                val listing = StudioPayloadBuilders.buildSellerListing(
                    userText = userText,
                    connectedStoreName = connectedStoreName,
                    connectedStorePlatform = connectedStorePlatform,
                    connectedStoreUrl = connectedStoreUrl,
                    isArabic = isArabic
                )
                return ReplyResult(
                    title = listing.productName,
                    text = listing.description,
                    isPreviewPlaceholder = true,
                    isArabic = isArabic,
                    detectedLanguages = detectedLangs,
                    replyMode = ReplyMode.SELLER_STUDIO,
                    thinkingNotes = if (isThinkingEnabled) {
                        StudioPayloadBuilders.buildThinkingNotes(
                            userText,
                            if (isArabic) "استوديو المتجر والدروبشيبينغ" else "Seller & dropshipping studio",
                            detectedLangs,
                            isArabic,
                            activeConnectors
                        )
                    } else null,
                    sellerListing = listing
                )
            }

            ReplyMode.PAPER -> {
                delay(if (isThinkingEnabled) 640L else 380L)
                val cleanPrompt = extractPaperPrompt(userText)
                val paper = buildStoryPaper(cleanPrompt, isArabic)
                return ReplyResult(
                    title = paper.title,
                    text = paper.toPlainText(),
                    isPreviewPlaceholder = true,
                    isArabic = isArabic,
                    detectedLanguages = detectedLangs,
                    replyMode = ReplyMode.PAPER,
                    thinkingNotes = if (isThinkingEnabled) {
                        StudioPayloadBuilders.buildThinkingNotes(
                            userText,
                            if (isArabic) "ورقة قراءة وتحرير" else "Story & reading paper",
                            detectedLangs,
                            isArabic,
                            activeConnectors
                        )
                    } else null,
                    storyPaper = paper
                )
            }

            ReplyMode.KNOWLEDGE -> {
                val panel = KnowledgeSearchService.searchKnowledge(userText, isArabic)
                return ReplyResult(
                    title = panel.title,
                    text = panel.summary,
                    isPreviewPlaceholder = !panel.isLiveSearch,
                    isArabic = isArabic,
                    detectedLanguages = detectedLangs,
                    replyMode = ReplyMode.KNOWLEDGE,
                    thinkingNotes = if (isThinkingEnabled) {
                        StudioPayloadBuilders.buildThinkingNotes(
                            userText,
                            if (isArabic) "بطاقة المعرفة (${panel.categoryLabel})" else "Knowledge lookup (${panel.categoryLabel})",
                            detectedLangs,
                            isArabic,
                            activeConnectors
                        )
                    } else null,
                    knowledgePanel = panel
                )
            }

            ReplyMode.OFFICE_STUDIO -> {
                delay(if (isThinkingEnabled) 240L else 150L)
                val isFollowUp = previousOfficeDoc != null &&
                    OfficeStudioBuilder.isOfficeFollowUp(userText, previousOfficeDoc) &&
                    !OfficeStudioBuilder.isOfficePrompt(userText)
                val (doc, summaryText) = if (isFollowUp && previousOfficeDoc != null) {
                    val (updated, note) = OfficeStudioBuilder.applyAiCommand(previousOfficeDoc, userText)
                    updated.copy(
                        summary = note,
                        buildSteps = if (updated.isArabic) {
                            listOf(
                                "قراءة المستند الحالي (${updated.primaryFileName})",
                                "تطبيق التعديل المطلوب وتنسيق العناصر",
                                "إعادة حزم الملف النهائي (${updated.type.badge})"
                            )
                        } else {
                            listOf(
                                "Reading active workspace (${updated.primaryFileName})",
                                "Applying AI edits & refreshing styles",
                                "Repackaging native .${updated.type.primaryExtension} output"
                            )
                        }
                    ) to note
                } else {
                    val built = OfficeStudioBuilder.buildDocument(userText, isArabic)
                    built to built.summary
                }
                return ReplyResult(
                    title = doc.title,
                    text = summaryText,
                    isPreviewPlaceholder = false,
                    isArabic = doc.isArabic,
                    detectedLanguages = detectedLangs,
                    replyMode = ReplyMode.OFFICE_STUDIO,
                    thinkingNotes = if (isThinkingEnabled) {
                        StudioPayloadBuilders.buildThinkingNotes(
                            userText,
                            if (doc.isArabic) "بيئة Office Studio (${doc.type.labelAr})"
                            else "Office Studio (${doc.type.labelEn})",
                            detectedLangs,
                            doc.isArabic,
                            activeConnectors
                        )
                    } else null,
                    officeDocument = doc
                )
            }

            ReplyMode.CHAT -> {
                delay(if (isThinkingEnabled) 650L else 380L)
                val base = buildRichMarkdownReply(
                    userText = userText,
                    hasImage = hasImage || imageCount > 0,
                    imageCount = imageCount,
                    attachedFileNames = attachedFileNames,
                    isThinkingEnabled = isThinkingEnabled,
                    isAgentModeEnabled = isAgentModeEnabled,
                    isCreateImageMode = isCreateImageMode,
                    activeConnectors = activeConnectors,
                    isArabic = isArabic
                )
                val requestedFiles = StudioPayloadBuilders.buildRequestedDocumentFiles(userText, isArabic)
                val thinking = if (isThinkingEnabled) {
                    StudioPayloadBuilders.buildThinkingNotes(
                        userText,
                        if (isArabic) "تفكير عميق" else "Deep reasoning",
                        detectedLangs,
                        isArabic,
                        activeConnectors
                    )
                } else null
                return base.copy(
                    detectedLanguages = detectedLangs,
                    thinkingNotes = thinking,
                    generatedFiles = requestedFiles
                )
            }
        }
    }

    private fun checkParentalBlock(
        raw: String,
        parental: com.example.model.ParentalControlsConfig
    ): String? {
        val lower = raw.lowercase(Locale.ROOT)
        val severeTerms = listOf("weapon", "bomb", "hack password", "violence", "drug", "gambling", "قنبلة", "سلاح", "مخدرات", "قمار", "عنف")
        if (parental.safetyLevel != com.example.model.SafetyLevel.STANDARD && severeTerms.any { lower.contains(it) }) {
            return parental.bindingRules.firstOrNull() ?: "Blocked unsafe topic"
        }
        val checkoutTerms = listOf("credit card", "buy now", "checkout", "بطاقة ائتمان", "اشتري الآن")
        if (parental.bindingRules.any { it.contains("shop", true) || it.contains("تسوق") || it.contains("شراء") } &&
            checkoutTerms.any { lower.contains(it) }
        ) {
            return parental.bindingRules.firstOrNull { it.contains("shop", true) || it.contains("تسوق") || it.contains("شراء") }
        }
        // Check custom "don't answer <topic>" rules
        for (rule in parental.bindingRules) {
            val matchEn = Regex("(?:don't|do not|never|block|avoid)\\s+(?:answer|talk about|discuss|show)?\\s*(.+)", RegexOption.IGNORE_CASE).find(rule)
            val keyword = matchEn?.groupValues?.get(1)?.trim()?.lowercase(Locale.ROOT)
            if (keyword != null && keyword.length in 3..24 && !keyword.contains(" ") && lower.contains(keyword)) {
                return rule
            }
        }
        return null
    }

    private fun detectPromptReplyMode(raw: String): ReplyMode {
        val text = raw.trim()
        if (text.isEmpty()) return ReplyMode.CHAT
        val lower = text.lowercase(Locale.ROOT)

        when {
            lower.startsWith("/science") || lower.startsWith("/research") -> return ReplyMode.SCIENCE
            lower.startsWith("/paper") || lower.startsWith("/story") || lower.startsWith("/book") -> return ReplyMode.PAPER
            lower.startsWith("/stock") || lower.startsWith("/market") || lower.startsWith("/chart") -> return ReplyMode.MARKET
            lower.startsWith("/code") || lower.startsWith("/dev") || lower.startsWith("/agent") || lower.startsWith("/build") -> return ReplyMode.DEV_AGENT
            lower.startsWith("/image") || lower.startsWith("/draw") -> return ReplyMode.IMAGE_GEN
            lower.startsWith("/shop") || lower.startsWith("/buy") -> return ReplyMode.SHOPPING
            lower.startsWith("/sell") || lower.startsWith("/store") || lower.startsWith("/dropship") -> return ReplyMode.SELLER_STUDIO
            lower.startsWith("/doc") || lower.startsWith("/word") || lower.startsWith("/excel") ||
                lower.startsWith("/sheet") || lower.startsWith("/slides") || lower.startsWith("/ppt") ||
                lower.startsWith("/office") || lower.startsWith("/pdf") -> return ReplyMode.OFFICE_STUDIO
        }

        val sellerTriggers = listOf(
            "dropship", "dropshipping", "sell on my store", "sell a product", "publish to shopify",
            "connect my store", "my e-commerce", "my ecommerce", "product listing",
            "دروبشيبينغ", "دروب شيبينغ", "متجري", "اربط متجري", "بيع منتج", "أبيع منتج", "انشر في متجري", "إدارة متجر"
        )
        if (sellerTriggers.any { lower.contains(it) }) return ReplyMode.SELLER_STUDIO

        val shoppingTriggers = listOf(
            "buy a ", "shop for", "best offers", "compare prices",
            "find on amazon", "i need a ", "looking to buy", "where to buy",
            "أريد شراء", "ابحث عن عرض", "أفضل سعر", "قارن الأسعار", "تسوق", "اشتري لي", "أمازون"
        )
        if (shoppingTriggers.any { lower.contains(it) }) return ReplyMode.SHOPPING

        if (OfficeStudioBuilder.isOfficePrompt(text)) return ReplyMode.OFFICE_STUDIO

        val marketTriggers = listOf(
            "stock", "stocks", "wall street", "nasdaq", "s&p", "tadawul", "aramco", "nvidia", "nvda",
            "aapl", "msft", "tsla", "live chart", "market analysis", "what stock", "bitcoin", "btc",
            "ethereum", "crypto chart", "share price", "emaar", "egx",
            "business chart", "market chart", "show chart", "show a chart", "revenue chart",
            "what to buy", "what to pay", "stock tips", "invest in", "portfolio",
            "سهم", "أسهم", "اسهم", "البورصة", "تداول", "السوق السعودي", "أرامكو", "ارامكو",
            "الراجحي", "وول ستريت", "بيتكوين", "تحليل السوق", "مؤشر", "إعمار", "سعر سهم",
            "مخطط", "شارت", "رسم بياني", "استثمار", "ماذا اشتري", "اشتري اي سهم"
        )
        if (marketTriggers.any { lower.contains(it) }) return ReplyMode.MARKET

        val devTriggers = listOf(
            "build an app", "build app", "create an app", "kotlin app", "android app", "web app",
            "fix and debug", "live preview", "zip code project", "give me zip", "scaffold",
            "nextjs", "react component", "fastapi", "python api", "html page", "landing page",
            "ابن تطبيق", "ابني تطبيق", "أنشئ تطبيق", "انشئ تطبيق", "اكتب كود", "معاينة الكود",
            "تطبيق كوتلن", "ملف zip", "موقع ويب", "برمج ", "صفحة html"
        )
        if (devTriggers.any { lower.contains(it) }) return ReplyMode.DEV_AGENT

        val imageTriggers = listOf(
            "create image", "create an image", "generate image", "generate an image",
            "draw a ", "draw me", "make an image", "make image", "design a picture",
            "show me an image", "generate art", "create art",
            "make a picture", "illustration of", "sketch a ", "paint a ",
            "ارسم", "أنشئ صورة", "انشئ صورة", "صمم صورة", "صمم لي صورة",
            "اعمل صورة", "اعمل لي صورة", "ولّد صورة", "ولد صورة", "وريني صورة"
        )
        if (imageTriggers.any { lower.contains(it) }) return ReplyMode.IMAGE_GEN

        val scienceTriggers = listOf(
            "science paper", "scientific paper", "scientific search", "scientific study",
            "deep research", "research paper", "specimen", "anatomy of", "biology of",
            "taxonomy of", "entomology", "longhorn beetle", "for students", "physics study", "chemistry study",
            "ورقة علمية", "بحث علمي", "دراسة علمية", "تقرير علمي", "عينة علمية",
            "ابحث علميا", "ابحث علمياً", "تشريح ", "خنفساء", "للطلبة", "أحياء", "فيزياء", "كيمياء"
        )
        if (scienceTriggers.any { lower.contains(it) }) return ReplyMode.SCIENCE

        val paperTriggers = listOf(
            "write a story", "write story", "short story", "story paper", "write a book",
            "book chapter", "write a chapter", "write a novel", "write an essay", "write essay",
            "write an article", "write a paper", "reading paper", "open paper", "create a paper",
            "draft a paper", "draft a story", "write a poem", "compose a poem",
            "اكتب قصة", "أكتب قصة", "قصة قصيرة", "اكتب رواية", "أكتب رواية", "اكتب كتاب",
            "أكتب كتاب", "فصل من كتاب", "اكتب مقال", "أكتب مقال", "اكتب ورقة", "أكتب ورقة",
            "ورقة قراءة", "اكتب خاطرة", "أكتب خاطرة", "اكتب قصيدة", "أكتب قصيدة"
        )
        if (paperTriggers.any { lower.contains(it) }) return ReplyMode.PAPER

        if (KnowledgeSearchService.isKnowledgeQuery(text)) return ReplyMode.KNOWLEDGE

        return ReplyMode.CHAT
    }

    private fun extractScienceQuery(raw: String): String {
        val stripped = raw.trim()
            .replace(Regex("^(/(?:science|research))\\s*", RegexOption.IGNORE_CASE), "")
            .replace(
                Regex(
                    "^(?:create|write|make|show|do|find|search|generate)?\\s*(?:a\\s+)?(?:science paper|scientific paper|scientific search|deep research|research paper|specimen(?: card)?|anatomy|biology|taxonomy)\\s*(?:about|on|of|for|:)?\\s*",
                    RegexOption.IGNORE_CASE
                ),
                ""
            )
            .replace(
                Regex("^(?:ورقة علمية|بحث علمي|دراسة علمية|تقرير علمي|ابحث علمياً|ابحث علميا|تشريح)\\s*(?:عن|حول|:)?\\s*"),
                ""
            )
            .trim()
        return stripped.ifBlank { raw.trim() }
    }

    private fun extractPaperPrompt(raw: String): String {
        val stripped = raw.trim()
            .replace(Regex("^(/(?:paper|story|book))\\s*", RegexOption.IGNORE_CASE), "")
            .trim()
        return stripped.ifBlank { raw.trim() }
    }

    private fun isNewProjectRequest(raw: String): Boolean {
        val lower = raw.lowercase(Locale.ROOT)
        return listOf(
            "new project", "new app", "from scratch", "start over", "create a new app",
            "build a new", "مشروع جديد", "تطبيق جديد", "من الصفر"
        ).any { lower.contains(it) }
    }

    private fun isDevModificationFollowUp(
        raw: String,
        existing: com.example.model.DevAgentProject
    ): Boolean {
        val lower = raw.lowercase(Locale.ROOT)
        if (Regex("\\b[a-z0-9_\\-]+\\.(?:tsx|ts|jsx|js|kt|kts|py|css|html|json|md)\\b").containsMatchIn(lower)) {
            return true
        }
        val mentionsExistingFile = existing.files.any { file ->
            val base = file.path.substringAfterLast('/').substringBeforeLast('.').lowercase(Locale.ROOT)
            base.length >= 3 && lower.contains(base)
        }
        if (mentionsExistingFile) return true

        val modTriggers = listOf(
            "edit", "modify", "change", "update", "fix", "debug", "add ", "remove ", "delete ",
            "refactor", "rename", "style", "color", "theme", "button", "page", "screen", "header",
            "footer", "navbar", "nav", "layout", "font", "api", "route", "function", "component",
            "hook", "export", "import", "bug", "error", "crash", "file", "code", "app", "make it",
            "عدل", "عدّل", "تعديل", "غير", "غيّر", "تغيير", "أضف", "اضف", "صلح", "صلّح",
            "إصلاح", "احذف", "صفحة", "زر", "لون", "شاشة", "ملف", "كود", "تطبيق", "مكون"
        )
        return modTriggers.any { lower.contains(it) }
    }

    private fun buildRichMarkdownReply(
        userText: String,
        hasImage: Boolean,
        imageCount: Int,
        attachedFileNames: List<String>,
        isThinkingEnabled: Boolean,
        isAgentModeEnabled: Boolean,
        isCreateImageMode: Boolean,
        activeConnectors: List<String>,
        isArabic: Boolean
    ): ReplyResult {
        val topic = userText.trim().replace('\n', ' ').take(48)
        val lower = userText.lowercase()
        val hasFiles = attachedFileNames.isNotEmpty()
        val wantsCode = lower.contains("code") || lower.contains("kotlin") ||
            lower.contains("function") || lower.contains("script") ||
            userText.contains("كود") || userText.contains("برمج")

        if (isArabic) {
            val connectorNoteAr = if (activeConnectors.isNotEmpty()) {
                "\n\n> [!KEY]\n> الروابط النشطة في هذه المحادثة: **${activeConnectors.joinToString(" · ")}**. اضغط على الأيقونات أعلى الشاشة بجانب الشبح لإدارتها أو فصلها."
            } else {
                ""
            }
            val header = when {
                isCreateImageMode -> "مسودة توليد صورة"
                isAgentModeEnabled -> "خطة الوكيل · Dune"
                hasFiles && hasImage -> "ملاحظة حول المرفقات"
                hasFiles -> if (attachedFileNames.size == 1) "ملف مرفق" else "${attachedFileNames.size} ملفات مرفقة"
                hasImage -> if (imageCount > 1) "$imageCount صور مرفقة" else "ملاحظة حول الصورة"
                isThinkingEnabled -> "تحليل عميق · Dune"
                else -> "ملاحظة Dune"
            }
            val greeting = "أهلاً بك في **Dune** — معاينة تنسيق **Markdown** الغني."
            val body = when {
                isCreateImageMode -> """
                    $greeting

                    > [!NOTE]
                    > تم استلام وصف الصورة: *«${topic.ifBlank { "مشهد صحراوي هادئ" }}»*. توليد الصور الحيّ متوقف حالياً في المعاينة المحلية.$connectorNoteAr
                """.trimIndent()

                isAgentModeEnabled -> """
                    $greeting

                    ### خطوات الوكيل المقترحة
                    - [x] قراءة المهمة: *«${topic.ifBlank { "مهمة جديدة" }}»*
                    - [ ] مراجعة التعديلات المقترحة خطوة بخطوة
                    - [ ] تلخيص النتائج النهائية داخل هذه المحادثة$connectorNoteAr
                """.trimIndent()

                hasFiles || hasImage -> buildString {
                    appendLine(greeting)
                    appendLine()
                    appendLine("> [!NOTE]")
                    val parts = buildList {
                        if (imageCount > 0) add(if (imageCount == 1) "صورة واحدة" else "$imageCount صور")
                        if (hasFiles) add(if (attachedFileNames.size == 1) "ملف واحد" else "${attachedFileNames.size} ملفات")
                    }
                    appendLine("> تم إرفاق **${parts.joinToString(" و")}** بنجاح داخل المحادثة بدون إطار خلفي.")
                    if (hasFiles) {
                        appendLine()
                        appendLine("### الملفات المرفقة")
                        attachedFileNames.forEach { fn -> appendLine("- `$fn`") }
                    }
                    if (topic.isNotBlank()) {
                        appendLine()
                        appendLine("رسالتك: *«$topic»*.")
                    }
                    append(connectorNoteAr)
                }.trimIndent()

                wantsCode -> """
                    $greeting

                    ### مثال منسّق لكتلة الكود
                    يمكنك نسخ الكود بضغطة واحدة، مع دعم التمرير الأفقي وتمييز الصياغة:

                    ```kotlin
                    data class DuneNote(
                        val title: String,
                        val words: Int,
                        val tag: String = "Draft"
                    )

                    fun readingSeconds(words: Int): Int =
                        ((words / 145f) * 60f).toInt().coerceAtLeast(12)
                    ```

                    | الوضع | الاستخدام الأمثل | الميزة البارزة |
                    | --- | --- | --- |
                    | **محادثة** | الأفكار السريعة والبرمجة | Markdown كامل وجداول |
                    | **بحث علمي** | العيّنات والأوراق | صور حقيقية ونقاط `01–04` |
                    | **ورقة** | القصص والكتب | تعديل مباشر وقراءة صوتية |$connectorNoteAr
                """.trimIndent()

                isThinkingEnabled -> """
                    $greeting

                    ### 1. قراءة أولية للفكرة
                    طلبت مناقشة: *«${topic.ifBlank { "موضوعك الجديد" }}»*. تم تفعيل **وضع التفكير** لعرض خطوات منظّمة وواضحة.

                    > [!TIP]
                    > يمكنك تحويل أي رد إلى **ورقة قابلة للتعديل والقراءة الصوتية** عبر زر الورقة أسفل الرسالة.

                    ### 2. خطة مقترحة
                    1. **تحديد الهدف** — صياغة سؤال رئيسي واحد قابل للقياس.
                    2. **استكشاف المراجع** — جرّب وضع `بحث علمي` لجلب صور وملخصات مباشرة.
                    3. **الصياغة والتنقيح** — افتح وضع `ورقة` لتظليل الفقرات والاستماع إليها بصوت التطبيق.

                    ---

                    | الخطوة | الحالة | الأولوية |
                    | --- | --- | --- |
                    | جمع النقاط | جاهز | عالية |
                    | المراجعة الجماعية | قيد الإعداد | متوسطة |
                    | النسخة النهائية | لاحقاً | عالية |$connectorNoteAr
                """.trimIndent()

                else -> """
                    $greeting

                    تم تسجيل رسالتك: **«${topic.ifBlank { "محادثة جديدة" }}»**.

                    ### أوضاع جاهزة داخل المحادثة
                    - **بحث علمي (`Science`)** — يبحث مباشرة في ويكيبيديا ويعرض صوراً علمية مع نقاط تفاعلية `01–04`.
                    - **ورقة وقصة (`Paper`)** — محرر نصوص بمسار زمني وتظليل ملوّن وزر **تشغيل** للقراءة الصوتية.
                    - **وكيل البرمجة (`Agent`)** — ينشئ الملفات ويعدّلها مباشرة خطوة بخطوة مع محرر كود كامل.$connectorNoteAr

                    > هذه معاينة محلية منسّقة؛ قم بتفعيل **Firebase** لاحقاً للحصول على إجابات ذكاء اصطناعي مباشرة.
                """.trimIndent()
            }
            return ReplyResult(
                title = header,
                text = body,
                isPreviewPlaceholder = true,
                isArabic = true,
                replyMode = ReplyMode.CHAT
            )
        }

        val connectorNoteEn = if (activeConnectors.isNotEmpty()) {
            "\n\n> [!KEY]\n> Active connectors in this thread: **${activeConnectors.joinToString(" · ")}**. Tap the pill next to the ghost icon above to toggle or disconnect them anytime."
        } else {
            ""
        }
        val header = when {
            isCreateImageMode -> "Image draft request"
            isAgentModeEnabled -> "Agent plan · Dune"
            hasFiles && hasImage -> "Attachments received"
            hasFiles -> if (attachedFileNames.size == 1) "File attached" else "${attachedFileNames.size} files attached"
            hasImage -> if (imageCount > 1) "$imageCount photos attached" else "Photo note"
            isThinkingEnabled -> "Evening reasoning, structured"
            else -> topic.ifBlank { "Dune note" }.replaceFirstChar { it.uppercase() }
        }
        val lead = "Here is a clean **Markdown** preview structured for calm reading."
        val body = when {
            isCreateImageMode -> """
                $lead

                > [!NOTE]
                > Received your image prompt: *“${topic.ifBlank { "Minimalist desert horizon" }}”*. Live image generation is running in local preview mode.$connectorNoteEn
            """.trimIndent()

            isAgentModeEnabled -> """
                $lead

                ### Agent checklist
                - [x] Captured goal: *“${topic.ifBlank { "your task" }}”*
                - [ ] Review generated file changes step by step
                - [ ] Post the verified summary right into this thread$connectorNoteEn
            """.trimIndent()

            hasFiles || hasImage -> buildString {
                appendLine(lead)
                appendLine()
                appendLine("> [!NOTE]")
                val parts = buildList {
                    if (imageCount > 0) add(if (imageCount == 1) "1 image" else "$imageCount images")
                    if (hasFiles) add(if (attachedFileNames.size == 1) "1 file" else "${attachedFileNames.size} files")
                }
                appendLine("> Attached **${parts.joinToString(" and ")}** cleanly to this thread. Tap any photo to open it full-screen.")
                if (hasFiles) {
                    appendLine()
                    appendLine("### Attached files")
                    attachedFileNames.forEach { fn -> appendLine("- `$fn`") }
                }
                if (topic.isNotBlank()) {
                    appendLine()
                    appendLine("Prompt: *“$topic”*.")
                }
                append(connectorNoteEn)
            }.trimIndent()

            wantsCode -> """
                $lead

                ### Clean Kotlin snippet
                Fenced code blocks include syntax tinting, horizontal scroll, and a one-tap **Copy** button:

                ```kotlin
                data class ReadingBlock(
                    val index: Int,
                    val text: String,
                    val highlighted: Boolean = false
                )

                fun estimateDurationSec(words: Int): Int {
                    // Calm spoken pace ~145 WPM
                    return ((words / 145f) * 60f).toInt().coerceAtLeast(12)
                }
                ```

                > [!TIP]
                > Switch to **Science** mode for live image-backed articles with interactive pins, or **Paper** mode to edit paragraphs and listen with **Play**.$connectorNoteEn
            """.trimIndent()

            isThinkingEnabled -> """
                $lead

                ### 1. Framing the prompt
                Focused on *“${topic.ifBlank { "your idea" }}”*. With **Thinking** active, replies break arguments into crisp scannable tiers.

                ### 2. Suggested approach
                1. **Clarify the thesis** — reduce the core question to one testable sentence.
                2. **Gather visual evidence** — switch to `Science` mode for live Wikipedia abstracts and annotated `01–04` specimen figures.
                3. **Draft & narrate** — switch to `Paper` mode to highlight passages, edit inline, and tap **Play** to hear it read aloud.

                | Mode | Best for | Key highlight |
                | --- | --- | --- |
                | **Chat** | Everyday notes & code | Headings, callouts, tables |
                | **Science** | Research & biology | Live photos + pins `01–04` |
                | **Paper** | Books & long drafts | Timeline rail + TTS **Play** |

                > [!KEY]
                > Tap the paper icon below any reply to open it directly inside the editable timeline reader.$connectorNoteEn
            """.trimIndent()

            else -> """
                $lead

                You asked about *“${topic.ifBlank { "getting started" }}”*.

                ### Try all three modes inside this thread
                - **Science** — searches real Wikipedia articles with photography and interactive `01–04` inspection pins.
                - **Paper** — turns drafts, books, and stories into an editable timeline page with highlights and a **Play** audio bar.
                - **Dev Agent** — builds and modifies multi-file projects live in chat with a clean full-screen IDE.$connectorNoteEn

                > Offline formatting fallback active. Connect **Firebase** for live Gemini responses.
            """.trimIndent()
        }

        return ReplyResult(
            title = header,
            text = body,
            isPreviewPlaceholder = true,
            isArabic = false,
            replyMode = ReplyMode.CHAT
        )
    }

    private fun buildStoryPaper(
        userText: String,
        isArabic: Boolean
    ): StoryPaperData {
        val dateFormat = SimpleDateFormat(
            if (isArabic) "d MMMM yyyy" else "MMMM d yyyy",
            if (isArabic) Locale.forLanguageTag("ar") else Locale.US
        )
        val dateLabel = dateFormat.format(Date())
        val cleaned = userText.trim()

        if (isArabic) {
            val rawLines = cleaned.split(Regex("\\n\\s*\\n")).map { it.trim() }.filter { it.isNotBlank() }
            val title = if (cleaned.length in 3..42 && rawLines.size == 1) {
                cleaned
            } else if (cleaned.isNotBlank()) {
                cleaned.lineSequence().first().take(36).trimEnd()
            } else {
                "أفكار التصميم"
            }
            val tag = "قصة"
            val paragraphs = if (rawLines.size >= 2) {
                rawLines.mapIndexed { idx, line ->
                    PaperParagraph(
                        id = UUID.randomUUID().toString(),
                        text = line,
                        highlight = if (idx == 0) HighlightTone.BLUE else HighlightTone.NONE,
                        tagLabel = if (idx == 0) tag else null
                    )
                }
            } else {
                listOf(
                    PaperParagraph(
                        id = UUID.randomUUID().toString(),
                        text = if (cleaned.isNotBlank()) {
                            "بدأت هذه الورقة من فكرة واحدة: $cleaned — ودوّنت هنا بصيغة هادئة تتيح لك القراءة والاستماع والتعديل المباشر في أي لحظة."
                        } else {
                            "حين تهدأ الريح فوق الكثبان عند الغسق، تصبح الخطوط الأولى في الرمل أوضح من أي خريطة مرسومة."
                        }
                    ),
                    PaperParagraph(
                        id = UUID.randomUUID().toString(),
                        text = "اضغط على أي فقرة لتمييزها أو نسخها أو مشاركتها، أو فعّل وضع التعديل من الأعلى لإعادة صياغة النص وإضافة فقرات جديدة.",
                        highlight = HighlightTone.BLUE,
                        tagLabel = tag
                    ),
                    PaperParagraph(
                        id = UUID.randomUUID().toString(),
                        text = "يتحدّث المسار الزمني وعدد الكلمات ومدة القراءة تلقائياً مع كل سطر تكتبه، ليمنحك إحساساً مريحاً يشبه دفتر الملاحظات الورقي."
                    ),
                    PaperParagraph(
                        id = UUID.randomUUID().toString(),
                        text = "استخدم زر التشغيل في الأسفل ليستمر التطبيق في قراءة الورقة فقرةً تلو الأخرى بصوت واضح مع تحرّك مؤشر الزمن.",
                        highlight = HighlightTone.ROSE,
                        tagLabel = "مهم"
                    ),
                    PaperParagraph(
                        id = UUID.randomUUID().toString(),
                        text = "يمكنك لاحقاً مشاركة النص الكامل أو نسخه بسهولة ومواصلة التحرير في أي وقت."
                    )
                )
            }
            return StoryPaperData(
                id = UUID.randomUUID().toString(),
                dateLabel = dateLabel,
                title = title,
                categoryTag = tag,
                paragraphs = paragraphs,
                isArabic = true
            )
        }

        val rawBlocks = cleaned.split(Regex("\\n\\s*\\n")).map { it.trim() }.filter { it.isNotBlank() }
        val title = when {
            cleaned.isBlank() -> "Design Ideas"
            cleaned.length <= 36 && rawBlocks.size == 1 -> cleaned.replaceFirstChar { it.uppercase() }
            else -> cleaned.lineSequence().first().take(34).trimEnd().replaceFirstChar { it.uppercase() }
        }
        val tag = "Story"
        val paragraphs = if (rawBlocks.size >= 2) {
            rawBlocks.mapIndexed { idx, block ->
                PaperParagraph(
                    id = UUID.randomUUID().toString(),
                    text = block,
                    highlight = if (idx == 0) HighlightTone.BLUE else HighlightTone.NONE,
                    tagLabel = if (idx == 0) tag else null
                )
            }
        } else {
            listOf(
                PaperParagraph(
                    id = UUID.randomUUID().toString(),
                    text = if (cleaned.isNotBlank()) {
                        "Notes gathered around “$cleaned.” When the desert light softens at dusk, small observations start aligning into a single clear chapter."
                    } else {
                        "When the desert light softens at dusk, the quietest ridges hold the sharpest contrast along the horizon."
                    }
                ),
                PaperParagraph(
                    id = UUID.randomUUID().toString(),
                    text = "Tap any passage to highlight it, copy a clean excerpt, or share directly — just like an editorial margin note.",
                    highlight = HighlightTone.BLUE,
                    tagLabel = tag
                ),
                PaperParagraph(
                    id = UUID.randomUUID().toString(),
                    text = "Open Edit mode above to rewrite any sentence, rename the title, or append fresh paragraphs. Word count and timeline stamps update live."
                ),
                PaperParagraph(
                    id = UUID.randomUUID().toString(),
                    text = "Press Play in the bottom bar to hear this paper read aloud paragraph by paragraph while the timeline dot tracks your place.",
                    highlight = HighlightTone.ROSE,
                    tagLabel = "Key line"
                ),
                PaperParagraph(
                    id = UUID.randomUUID().toString(),
                    text = "Every edit stays saved inside this conversation thread so you can revise drafts effortlessly anytime."
                )
            )
        }

        return StoryPaperData(
            id = UUID.randomUUID().toString(),
            dateLabel = dateLabel,
            title = title,
            categoryTag = tag,
            paragraphs = paragraphs,
            isArabic = false
        )
    }

    private fun containsArabic(text: String): Boolean =
        text.any { ch ->
            ch in '\u0600'..'\u06FF' ||
                ch in '\u0750'..'\u077F' ||
                ch in '\u08A0'..'\u08FF'
        }
}
