package com.example.browser

import android.content.Context
import com.example.browser.cache.BrowserCacheStore
import com.example.browser.fetch.PageFetcher
import com.example.browser.fetch.RedirectValidator
import com.example.browser.models.BrowserActivityState
import com.example.browser.research.ResearchAgent
import com.example.browser.search.ArxivProvider
import com.example.browser.search.BingRssProvider
import com.example.browser.search.DuckDuckGoProvider
import com.example.browser.search.HackerNewsProvider
import com.example.browser.search.RssProvider
import com.example.browser.search.SearchCoordinator
import com.example.browser.search.WikipediaProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Headless AI web-research engine with no browser UI or tabs.
 *
 * Owns:
 * - [RedirectValidator] + [PageFetcher] (OkHttp + Jsoup + SSRF/DNS-rebinding guard)
 * - [SearchCoordinator] (Google News RSS + Bing RSS + Wikipedia + Hacker News + arXiv + DuckDuckGo + optional proxy)
 * - [ResearchAgent] (Quick / Standard / Deep staged workflow)
 * - [BrowserCacheStore] (SQLite page & robots.txt cache)
 */
class BrowserController(
    context: Context,
    private val scope: CoroutineScope
) {
    val cacheStore = BrowserCacheStore(context.applicationContext)
    val redirectValidator = RedirectValidator()
    val pageFetcher = PageFetcher(
        redirectValidator = redirectValidator,
        cacheStore = cacheStore
    )
    val searchCoordinator = SearchCoordinator(
        providers = listOf(
            RssProvider(pageFetcher),
            BingRssProvider(pageFetcher),
            WikipediaProvider(pageFetcher),
            HackerNewsProvider(pageFetcher),
            ArxivProvider(pageFetcher),
            DuckDuckGoProvider(pageFetcher)
        )
    )
    val researchAgent = ResearchAgent(
        searchCoordinator = searchCoordinator,
        pageFetcher = pageFetcher
    )

    /** Creates a fresh per-turn [BrowserTool] for Gemini autonomous web research. */
    fun createTool(
        onActivity: ((BrowserActivityState) -> Unit)? = null
    ): BrowserTool = BrowserTool(
        searchCoordinator = searchCoordinator,
        pageFetcher = pageFetcher,
        researchAgent = researchAgent,
        onActivity = onActivity
    )

    fun clearAllSessionData() {
        scope.launch { cacheStore.clearAll() }
    }
}
