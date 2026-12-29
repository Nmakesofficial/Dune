package com.example.data

import com.example.model.ReplyMode
import java.util.Locale

/**
 * Pure reply-mode routing: deterministic keyword rules, parsing of the AI router answer and the
 * keyword fallback used whenever the AI router is unavailable. Kept free of Android/Firebase types.
 */
internal object ReplyRouter {
    const val MIN_ROUTER_CHARS = 12

    /** Instant deterministic routing with zero extra network latency or rate-limit cost. */
    fun routeFast(userText: String): Pair<ReplyMode, Boolean> =
        detectKeywordMode(userText) to isExplicitWebCommand(userText)

    private fun isExplicitWebCommand(raw: String): Boolean {
        val lower = raw.trim().lowercase(Locale.ROOT)
        return lower.startsWith("/web") || lower.startsWith("/search")
    }

    /**
     * Picks the presentation for a free-form message. Explicit `/commands` and very short messages use the
     * deterministic rules; everything else is routed by [classify], which defaults to plain chat.
     * Web search itself is decided dynamically by the model via `BrowserTool` (`SearchCoordinator`),
     * never by keyword heuristics.
     */
    suspend fun route(
        userText: String,
        classify: suspend (String) -> Pair<String, Boolean>?
    ): Pair<ReplyMode, Boolean> {
        val keywordMode = detectKeywordMode(userText)
        val explicitWeb = isExplicitWebCommand(userText)
        val trimmed = userText.trim()
        if (trimmed.startsWith("/") || trimmed.length < MIN_ROUTER_CHARS) return keywordMode to explicitWeb
        val routed = classify(trimmed) ?: return keywordMode to explicitWeb
        val mode = runCatching { ReplyMode.valueOf(routed.first.trim().uppercase(Locale.ROOT)) }.getOrNull() ?: keywordMode
        return mode to (routed.second || explicitWeb)
    }

    /** Parses the router's JSON answer (`{"mode": "...", "web": true}`); null when it has no usable mode. */
    fun parseRouteJson(json: String): Pair<String, Boolean>? =
        org.json.JSONObject(json).let { o ->
            o.optString("mode").takeIf { it.isNotBlank() }?.let { it to o.optBoolean("web", false) }
        }

    fun detectKeywordMode(raw: String): ReplyMode {
        val text = raw.trim()
        if (text.isEmpty()) return ReplyMode.CHAT
        val lower = text.lowercase(Locale.ROOT)

        when {
            lower.startsWith("/paper") || lower.startsWith("/story") || lower.startsWith("/book") -> return ReplyMode.PAPER
            lower.startsWith("/stock") || lower.startsWith("/market") || lower.startsWith("/chart") -> return ReplyMode.MARKET
            lower.startsWith("/code") || lower.startsWith("/dev") || lower.startsWith("/agent") ||
                lower.startsWith("/build") || lower.startsWith("/colab") || lower.startsWith("/notebook") -> return ReplyMode.DEV_AGENT
            lower.startsWith("/image") || lower.startsWith("/draw") -> return ReplyMode.IMAGE_GEN
            lower.startsWith("/shop") || lower.startsWith("/buy") -> return ReplyMode.SHOPPING
            lower.startsWith("/sell") || lower.startsWith("/store") || lower.startsWith("/dropship") -> return ReplyMode.SELLER_STUDIO
        }

        val sellerTriggers = listOf(
            "dropship", "dropshipping", "sell on my store", "publish to shopify", "product listing",
            "دروبشيبينغ", "دروب شيبينغ", "متجري", "بيع منتج", "أبيع منتج", "انشر في متجري"
        )
        if (sellerTriggers.any { lower.contains(it) }) return ReplyMode.SELLER_STUDIO

        val shoppingTriggers = listOf(
            "compare prices", "best offers", "find on amazon", "shop for",
            "أريد شراء", "ابحث عن عرض", "أفضل سعر", "قارن الأسعار", "اشتري لي"
        )
        if (shoppingTriggers.any { lower.contains(it) }) return ReplyMode.SHOPPING

        val marketTriggers = listOf(
            "stock price", "live chart", "market analysis", "wall street", "nasdaq", "tadawul", "aramco",
            "nvda", "aapl", "msft", "tsla", "btc-usd", "crypto chart", "share price",
            "سعر سهم", "تحليل السوق", "سهم أرامكو", "سهم ارامكو", "الراجحي", "وول ستريت", "شارت"
        )
        if (marketTriggers.any { lower.contains(it) }) return ReplyMode.MARKET

        if (ZipArchiveHelper.isWaitingForZipRequest(text)) return ReplyMode.CHAT

        val devTriggers = listOf(
            "build an app", "build app", "build me", "create an app", "create app", "zip code project",
            "give me zip", "zip file", ".zip", "create a zip", "make a zip", "export zip", "as a zip",
            "downloadable zip", "zip archive", "zip bundle", "scaffold", "colab notebook", "jupyter notebook",
            "in google colab", "on google colab", "colab mcp", "full project", "complete project", "source files",
            "ابن تطبيق", "ابني تطبيق", "أنشئ تطبيق", "انشئ تطبيق", "ابنِ موقع", "ابني موقع",
            "ابن مشروع", "ابني مشروع", "ملف zip", "ملف مضغوط", "اعطني zip", "أعطني zip", "هات zip",
            "اضغط الملفات", "دفتر colab", "جوجل كولاب", "برنامج بلغة", "تطبيق بلغة"
        )
        if (devTriggers.any { lower.contains(it) }) return ReplyMode.DEV_AGENT

        val buildVerbRegex = Regex(
            "\\b(build|create|make|write|generate|develop|code|implement)\\b|ابن|ابني|أنشئ|انشئ|اصنع|صمم|اكتب|برمج|طوّر|طور"
        )
        val stackTargetRegex = Regex(
            "\\b(react|next\\.?js|nextjs|vue|svelte|angular|vite|typescript|javascript|node\\.?js|express|python|fastapi|django|flask|pandas|pytorch|c\\+\\+|cpp|rust|cargo|golang|kotlin|compose|android|java|spring|swift|swiftui|flutter|dart|c#|csharp|dotnet|sql|html|website|web app|cli|api|game|dashboard|calculator|todo|app|program|script|server|bot)\\b|موقع|تطبيق|برنامج|سكريبت|واجهة|خادم|لعبة"
        )
        val isQuestionOnly = lower.startsWith("what is ") || lower.startsWith("what are ") ||
            lower.startsWith("why ") || lower.startsWith("explain ") || lower.startsWith("difference between") ||
            lower.startsWith("ما هو ") || lower.startsWith("ما هي ") || lower.startsWith("اشرح ")
        if (!isQuestionOnly && buildVerbRegex.containsMatchIn(lower) && stackTargetRegex.containsMatchIn(lower)) {
            return ReplyMode.DEV_AGENT
        }

        val imageTriggers = listOf(
            "create image", "create an image", "generate image", "generate an image",
            "draw a ", "draw me", "make an image", "design a picture",
            "ارسم", "أنشئ صورة", "انشئ صورة", "صمم صورة", "صمم لي صورة", "ولّد صورة", "ولد صورة"
        )
        if (imageTriggers.any { lower.contains(it) }) return ReplyMode.IMAGE_GEN

        val paperTriggers = listOf(
            "write a story", "short story", "story paper", "reading paper", "open paper", "create a paper",
            "اكتب قصة", "أكتب قصة", "قصة قصيرة", "ورقة قراءة", "اكتب ورقة", "أكتب ورقة"
        )
        if (paperTriggers.any { lower.contains(it) }) return ReplyMode.PAPER

        if (lower.startsWith("/wiki") ||
            lower.startsWith("/who") ||
            lower.startsWith("/place") ||
            lower.startsWith("/restaurant") ||
            lower.startsWith("/hotel")
        ) return ReplyMode.KNOWLEDGE
        return ReplyMode.CHAT
    }
}
