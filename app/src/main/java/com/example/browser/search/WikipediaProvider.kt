package com.example.browser.search

import com.example.browser.fetch.PageFetcher
import com.example.browser.fetch.RedirectValidator
import com.example.browser.models.ProviderSearchOutcome
import com.example.browser.models.SearchResult
import kotlinx.coroutines.CancellationException
import org.json.JSONObject
import org.jsoup.Jsoup
import java.net.URLEncoder

/**
 * Public Wikipedia MediaWiki API search provider supporting both English and Arabic encyclopedias.
 * Requires no API key and returns clean titles, URLs, excerpts, and revision timestamps.
 */
class WikipediaProvider(
    private val fetcher: PageFetcher,
    private val baseUrlOverride: String? = null
) : SearchProvider {

    companion object {
        const val WIKIMEDIA_USER_AGENT = "DuneApp/1.0 (https://github.com/Nmakesofficial/Dune; Android)"
    }

    override val name: String = "Wikipedia"

    override suspend fun search(
        query: String,
        isArabic: Boolean,
        maxResults: Int,
        languageCode: String
    ): ProviderSearchOutcome {
        val clean = query.trim()
        if (clean.isEmpty()) return ProviderSearchOutcome(name, emptyList(), error = "Empty query")

        val lang = SearchLanguage.normalizeCode(languageCode.ifBlank { if (isArabic) "ar" else null }, clean)
        val host = baseUrlOverride ?: "https://$lang.wikipedia.org"
        val encoded = URLEncoder.encode(clean, "UTF-8")
        val limit = maxResults.coerceIn(1, 10)
        val endpoint = "$host/w/api.php?action=query&list=search&srsearch=$encoded&srlimit=$limit&format=json&utf8=1"

        val payload = try {
            fetcher.fetchRaw(
                url = endpoint,
                acceptHeader = "application/json",
                acceptLanguage = SearchLanguage.acceptLanguageHeader(lang),
                allowedContentTypes = setOf("application/json", "text/plain"),
                checkRobots = false,
                userAgentOverride = WIKIMEDIA_USER_AGENT
            )
        } catch (ce: CancellationException) {
            throw ce
        }

        if (payload.isFailure) {
            return ProviderSearchOutcome(
                providerName = name,
                results = emptyList(),
                error = payload.exceptionOrNull()?.message ?: "Wikipedia lookup failed"
            )
        }

        val results = parseSearchJson(payload.getOrThrow().body, lang, host, fetcher.redirectValidator, maxResults)
        return if (results.isEmpty()) {
            ProviderSearchOutcome(name, emptyList(), error = "No Wikipedia entries matched the query")
        } else {
            ProviderSearchOutcome(name, results)
        }
    }

    internal fun parseSearchJson(
        jsonBody: String,
        lang: String,
        hostBase: String,
        validator: RedirectValidator,
        maxResults: Int
    ): List<SearchResult> = runCatching {
        val root = JSONObject(jsonBody)
        val arr = root.optJSONObject("query")?.optJSONArray("search") ?: return emptyList()
        val now = System.currentTimeMillis()
        buildList {
            for (i in 0 until minOf(arr.length(), maxResults)) {
                val item = arr.optJSONObject(i) ?: continue
                val title = item.optString("title").trim()
                if (title.isBlank()) continue
                val snippetHtml = item.optString("snippet")
                val snippet = Jsoup.parse(snippetHtml).text().trim().take(320)
                val timestamp = item.optString("timestamp").takeIf { it.isNotBlank() }?.take(10)
                val slug = URLEncoder.encode(title.replace(' ', '_'), "UTF-8").replace("+", "%20")
                val articleUrl = "$hostBase/wiki/$slug"
                val valid = validator.validate(articleUrl)
                val normalized = (valid as? RedirectValidator.ValidationResult.Allowed)?.normalizedUrl ?: continue
                add(
                    SearchResult(
                        title = title,
                        url = normalized,
                        snippet = snippet,
                        siteName = "$lang.wikipedia.org",
                        providerName = name,
                        publishedDate = timestamp,
                        retrievedAtMillis = now
                    )
                )
            }
        }
    }.getOrDefault(emptyList())
}
