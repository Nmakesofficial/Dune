package com.example.browser.search

import com.example.browser.fetch.PageFetcher
import com.example.browser.models.ProviderSearchOutcome
import kotlinx.coroutines.CancellationException
import java.net.URLEncoder

/**
 * Public Bing Web Search RSS provider (zero API key).
 * Complements DuckDuckGo, Google News RSS, and Wikipedia so searches fan out
 * across independent web indexes and return diverse real-internet domains.
 * Never attempts to bypass CAPTCHAs or bot checks; reports failures cleanly.
 */
class BingRssProvider(
    private val fetcher: PageFetcher,
    private val searchFeedTemplate: String = DEFAULT_BING_RSS_TEMPLATE
) : SearchProvider {

    companion object {
        const val DEFAULT_BING_RSS_TEMPLATE = "https://www.bing.com/search?q=%s&format=rss&setlang=%s&mkt=%s"
        private val RSS_CONTENT_TYPES = setOf(
            "application/rss+xml",
            "application/atom+xml",
            "application/xml",
            "text/xml",
            "text/html"
        )
    }

    override val name: String = "BingRSS"

    private val rssParser = RssProvider(fetcher)

    override suspend fun search(
        query: String,
        isArabic: Boolean,
        maxResults: Int,
        languageCode: String
    ): ProviderSearchOutcome {
        val clean = query.trim()
        if (clean.isEmpty()) return ProviderSearchOutcome(name, emptyList(), error = "Empty query")

        val resolvedLang = SearchLanguage.normalizeCode(
            languageCode.ifBlank { if (isArabic) "ar" else null },
            clean
        )
        val encoded = URLEncoder.encode(clean, "UTF-8")
        val market = SearchLanguage.bingMarket(resolvedLang)
        val feedUrl = searchFeedTemplate.format(encoded, resolvedLang, market)

        val payload = try {
            fetcher.fetchRaw(
                url = feedUrl,
                acceptHeader = "application/rss+xml,application/xml,text/xml;q=0.9,*/*;q=0.2",
                acceptLanguage = SearchLanguage.acceptLanguageHeader(resolvedLang),
                allowedContentTypes = RSS_CONTENT_TYPES,
                checkRobots = false
            )
        } catch (ce: CancellationException) {
            throw ce
        }

        if (payload.isFailure) {
            return ProviderSearchOutcome(
                providerName = name,
                results = emptyList(),
                error = payload.exceptionOrNull()?.message ?: "Bing RSS fetch failed"
            )
        }

        val items = rssParser.parseFeedXml(
            xml = payload.getOrThrow().body,
            maxResults = maxResults,
            validator = fetcher.redirectValidator
        ).map { it.copy(providerName = name) }

        return if (items.isEmpty()) {
            ProviderSearchOutcome(name, emptyList(), error = "Bing RSS returned no usable entries")
        } else {
            ProviderSearchOutcome(name, items)
        }
    }
}
