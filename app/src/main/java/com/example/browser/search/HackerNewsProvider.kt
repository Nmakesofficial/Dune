package com.example.browser.search

import com.example.browser.fetch.PageFetcher
import com.example.browser.fetch.RedirectValidator
import com.example.browser.models.ProviderSearchOutcome
import com.example.browser.models.SearchResult
import kotlinx.coroutines.CancellationException
import org.json.JSONObject
import java.net.URI
import java.net.URLEncoder

/**
 * Public Hacker News Algolia story search provider (zero API key).
 * Strong for recent tech, AI, software releases, engineering posts, and product announcements.
 */
class HackerNewsProvider(
    private val fetcher: PageFetcher,
    private val baseUrl: String = DEFAULT_ENDPOINT
) : SearchProvider {

    companion object {
        const val DEFAULT_ENDPOINT = "https://hn.algolia.com/api/v1/search_by_date"
    }

    override val name: String = "HackerNews"

    override suspend fun search(
        query: String,
        isArabic: Boolean,
        maxResults: Int,
        languageCode: String
    ): ProviderSearchOutcome {
        val clean = query.trim()
        if (clean.isEmpty()) return ProviderSearchOutcome(name, emptyList(), error = "Empty query")

        val encoded = URLEncoder.encode(clean, "UTF-8")
        val limit = maxResults.coerceIn(1, 10)
        val url = "$baseUrl?query=$encoded&tags=story&hitsPerPage=$limit"

        val payload = try {
            fetcher.fetchRaw(
                url = url,
                acceptHeader = "application/json",
                allowedContentTypes = setOf("application/json", "text/plain"),
                checkRobots = false,
                userAgentOverride = WikipediaProvider.WIKIMEDIA_USER_AGENT
            )
        } catch (ce: CancellationException) {
            throw ce
        }

        if (payload.isFailure) {
            return ProviderSearchOutcome(
                providerName = name,
                results = emptyList(),
                error = payload.exceptionOrNull()?.message ?: "Hacker News lookup failed"
            )
        }

        val items = parseJson(payload.getOrThrow().body, fetcher.redirectValidator, limit)
        return if (items.isEmpty()) {
            ProviderSearchOutcome(name, emptyList(), error = "No Hacker News stories matched")
        } else {
            ProviderSearchOutcome(name, items)
        }
    }

    internal fun parseJson(
        body: String,
        validator: RedirectValidator,
        maxResults: Int
    ): List<SearchResult> = runCatching {
        val hits = JSONObject(body).optJSONArray("hits") ?: return emptyList()
        val now = System.currentTimeMillis()
        buildList {
            for (i in 0 until hits.length()) {
                val h = hits.optJSONObject(i) ?: continue
                val title = if (h.isNull("title")) null else h.optString("title").trim().takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
                if (title == null) continue
                val objectId = if (h.isNull("objectID")) "" else h.optString("objectID").trim()
                val rawUrl = (if (h.isNull("url")) "" else h.optString("url").trim()).ifBlank {
                    if (objectId.isNotEmpty()) "https://news.ycombinator.com/item?id=$objectId" else ""
                }
                val valid = validator.validate(rawUrl)
                if (valid !is RedirectValidator.ValidationResult.Allowed) continue
                val finalUrl = valid.normalizedUrl
                val createdAt = if (h.isNull("created_at")) null else h.optString("created_at").takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
                val points = h.optInt("points", 0)
                val comments = h.optInt("num_comments", 0)
                val storyText = if (h.isNull("story_text")) null else h.optString("story_text").takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
                val site = runCatching { URI(finalUrl).host?.removePrefix("www.") }.getOrNull()
                    ?.takeIf { it.isNotBlank() } ?: "news.ycombinator.com"
                val snippet = (storyText ?: "Hacker News discussion ($points pts, $comments comments) linking to $site").take(320)
                add(
                    SearchResult(
                        title = title.take(180),
                        url = finalUrl,
                        snippet = snippet,
                        siteName = site,
                        providerName = name,
                        publishedDate = createdAt,
                        retrievedAtMillis = now,
                        reliability = SearchClassifier.assessReliability(finalUrl, site, name).label
                    )
                )
                if (size >= maxResults) break
            }
        }
    }.getOrDefault(emptyList())
}
