package com.example.data

import com.example.model.ReplyMode
import java.util.Locale

/**
 * Pure reply-mode routing: deterministic keyword rules, parsing of the AI router answer and the
 * keyword fallback used whenever the AI router is unavailable. Kept free of Android/Firebase types.
 */
internal object ReplyRouter {
    const val MIN_ROUTER_CHARS = 12

    /**
     * Picks the presentation for a free-form message. Explicit `/commands` and very short messages use the
     * deterministic keyword rules; everything else is routed by [classify], which defaults to plain chat.
     * If the router is unavailable the keyword rules are used so the user is never blocked.
     */
    suspend fun route(
        userText: String,
        classify: suspend (String) -> Pair<String, Boolean>?
    ): Pair<ReplyMode, Boolean> {
        val keywordMode = detectKeywordMode(userText)
        val keywordWeb = TinyFishSearchService.isWebSearchQuery(userText)
        val trimmed = userText.trim()
        if (trimmed.startsWith("/") || trimmed.length < MIN_ROUTER_CHARS) return keywordMode to keywordWeb
        val routed = classify(trimmed) ?: return keywordMode to keywordWeb
        val mode = runCatching { ReplyMode.valueOf(routed.first.trim().uppercase(Locale.ROOT)) }.getOrNull() ?: keywordMode
        return mode to (routed.second || keywordWeb)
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
            lower.startsWith("/science") || lower.startsWith("/research") -> return ReplyMode.SCIENCE
            lower.startsWith("/paper") || lower.startsWith("/story") || lower.startsWith("/book") -> return ReplyMode.PAPER
            lower.startsWith("/stock") || lower.startsWith("/market") || lower.startsWith("/chart") -> return ReplyMode.MARKET
            lower.startsWith("/code") || lower.startsWith("/dev") || lower.startsWith("/agent") ||
                lower.startsWith("/build") || lower.startsWith("/colab") || lower.startsWith("/notebook") -> return ReplyMode.DEV_AGENT
            lower.startsWith("/image") || lower.startsWith("/draw") -> return ReplyMode.IMAGE_GEN
            lower.startsWith("/shop") || lower.startsWith("/buy") -> return ReplyMode.SHOPPING
            lower.startsWith("/sell") || lower.startsWith("/store") || lower.startsWith("/dropship") -> return ReplyMode.SELLER_STUDIO
            lower.startsWith("/doc") || lower.startsWith("/word") || lower.startsWith("/excel") ||
                lower.startsWith("/sheet") || lower.startsWith("/slides") || lower.startsWith("/ppt") ||
                lower.startsWith("/office") || lower.startsWith("/pdf") -> return ReplyMode.OFFICE_STUDIO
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

        if (OfficeStudioBuilder.isOfficePrompt(text)) return ReplyMode.OFFICE_STUDIO

        val marketTriggers = listOf(
            "stock price", "live chart", "market analysis", "wall street", "nasdaq", "tadawul", "aramco",
            "nvda", "aapl", "msft", "tsla", "btc-usd", "crypto chart", "share price",
            "سعر سهم", "تحليل السوق", "سهم أرامكو", "سهم ارامكو", "الراجحي", "وول ستريت", "شارت"
        )
        if (marketTriggers.any { lower.contains(it) }) return ReplyMode.MARKET

        val devTriggers = listOf(
            "build an app", "build app", "create an app", "zip code project", "give me zip", "scaffold",
            "colab notebook", "jupyter notebook", "in google colab", "on google colab", "colab mcp",
            "ابن تطبيق", "ابني تطبيق", "أنشئ تطبيق", "انشئ تطبيق", "ملف zip", "دفتر colab", "جوجل كولاب"
        )
        if (devTriggers.any { lower.contains(it) }) return ReplyMode.DEV_AGENT

        val imageTriggers = listOf(
            "create image", "create an image", "generate image", "generate an image",
            "draw a ", "draw me", "make an image", "design a picture",
            "ارسم", "أنشئ صورة", "انشئ صورة", "صمم صورة", "صمم لي صورة", "ولّد صورة", "ولد صورة"
        )
        if (imageTriggers.any { lower.contains(it) }) return ReplyMode.IMAGE_GEN

        val scienceTriggers = listOf(
            "science paper", "scientific paper", "deep research", "research paper", "specimen",
            "ورقة علمية", "بحث علمي", "دراسة علمية", "عينة علمية"
        )
        if (scienceTriggers.any { lower.contains(it) }) return ReplyMode.SCIENCE

        val paperTriggers = listOf(
            "write a story", "short story", "story paper", "reading paper", "open paper", "create a paper",
            "اكتب قصة", "أكتب قصة", "قصة قصيرة", "ورقة قراءة", "اكتب ورقة", "أكتب ورقة"
        )
        if (paperTriggers.any { lower.contains(it) }) return ReplyMode.PAPER

        if (KnowledgeSearchService.isKnowledgeQuery(text)) return ReplyMode.KNOWLEDGE
        return ReplyMode.CHAT
    }
}
