package com.example.browser.search

import com.example.browser.models.SearchResult
import com.example.data.TinyFishSearchService
import kotlinx.coroutines.CancellationException
import java.util.Locale

data class CoordinatedSearchResponse(
    val query: String,
    val results: List<SearchResult>,
    val providersUsed: List<String>,
    val failures: List<String>
)

/**
 * Coordinates multiple independent public search providers with graceful fallback
 * and cross-provider URL deduplication.
 *
 * Never depends on a single provider and never requires paid search APIs or keys.
 * If [TinyFishSearchService] proxy is explicitly configured in the host app, it is
 * optionally queried as an additional source.
 */
class SearchCoordinator(
    private val providers: List<SearchProvider>,
    private val useConfiguredProxy: Boolean = true
) {

    suspend fun search(
        query: String,
        isArabic: Boolean,
        maxResults: Int = 8,
        minDesiredResults: Int = 3,
        languageCode: String = if (isArabic) "ar" else "en"
    ): CoordinatedSearchResponse {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) {
            return CoordinatedSearchResponse(cleanQuery, emptyList(), emptyList(), listOf("Empty query"))
        }
        val resolvedLang = SearchLanguage.normalizeCode(languageCode.ifBlank { if (isArabic) "ar" else null }, cleanQuery)

        val collected = mutableListOf<SearchResult>()
        val seenUrls = HashSet<String>()
        val providersUsed = mutableListOf<String>()
        val failures = mutableListOf<String>()

        fun merge(items: List<SearchResult>, providerName: String) {
            var addedAny = false
            for (item in items) {
                val canonicalKey = normalizeUrlKey(item.url)
                if (seenUrls.add(canonicalKey)) {
                    collected.add(item)
                    addedAny = true
                }
            }
            if (addedAny && providerName !in providersUsed) {
                providersUsed.add(providerName)
            }
        }

        // Optional existing proxy (only when host app explicitly sets SEARCH_PROXY_URL).
        if (useConfiguredProxy && TinyFishSearchService.isConfigured) {
            try {
                val hits = TinyFishSearchService.search(
                    query = cleanQuery,
                    isArabic = isArabic,
                    limit = maxResults
                ).getOrNull().orEmpty()
                if (hits.isNotEmpty()) {
                    merge(
                        hits.map {
                            SearchResult(
                                title = it.title,
                                url = it.url,
                                snippet = it.snippet,
                                siteName = it.site,
                                providerName = "SearchProxy"
                            )
                        },
                        "SearchProxy"
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                failures.add("SearchProxy: unavailable")
            }
        }

        for (provider in providers) {
            if (collected.size >= maxResults && providersUsed.isNotEmpty()) break
            val outcome = try {
                provider.search(cleanQuery, isArabic = resolvedLang == "ar", maxResults = maxResults, languageCode = resolvedLang)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                failures.add("${provider.name}: ${e.message ?: "unexpected error"}")
                continue
            }

            if (outcome.isSuccess) {
                merge(outcome.results, outcome.providerName)
                // Keep querying fallback providers if we still have too few results.
                if (collected.size >= maxResults && collected.size >= minDesiredResults) break
            } else {
                val tag = if (outcome.blocked) "blocked" else "failed"
                failures.add("${outcome.providerName} ($tag): ${outcome.error}")
            }
        }

        return CoordinatedSearchResponse(
            query = cleanQuery,
            results = collected.take(maxResults),
            providersUsed = providersUsed,
            failures = failures
        )
    }

    companion object {
        fun normalizeUrlKey(rawUrl: String): String {
            val lower = rawUrl.trim().lowercase(Locale.ROOT)
            return lower
                .substringBefore('#')
                .replace(Regex("([?&])(utm_[^=&]*|fbclid|gclid|ref)=[^&]*"), "$1")
                .trimEnd('?', '&', '/')
                .replace("://www.", "://")
        }
    }
}
