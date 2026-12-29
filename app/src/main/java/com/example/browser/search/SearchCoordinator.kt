package com.example.browser.search

import com.example.browser.models.ProviderSearchOutcome
import com.example.browser.models.SearchResult
import com.example.data.TinyFishSearchService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import java.net.URI
import java.util.Locale

data class CoordinatedSearchResponse(
    val query: String,
    val results: List<SearchResult>,
    val providersUsed: List<String>,
    val failures: List<String>,
    val sitesUsed: List<String> = emptyList()
)

/**
 * Coordinates multiple independent public search providers in parallel with
 * per-provider timeouts, canonical URL deduplication, and round-robin
 * cross-provider / multi-domain interleaving so every search pulls diverse
 * real-internet sources instead of stopping after the first provider.
 */
class SearchCoordinator(
    private val providers: List<SearchProvider>,
    private val useConfiguredProxy: Boolean = true,
    private val providerTimeoutMs: Long = DEFAULT_PROVIDER_TIMEOUT_MS,
    private val maxResultsPerDomain: Int = DEFAULT_MAX_RESULTS_PER_DOMAIN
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
        val resolvedLang = SearchLanguage.normalizeCode(
            languageCode.ifBlank { if (isArabic) "ar" else null },
            cleanQuery
        )
        val perProviderLimit = maxOf(maxResults, minDesiredResults).coerceIn(1, 12)

        val buckets = mutableListOf<Pair<String, List<SearchResult>>>()
        val failures = mutableListOf<String>()

        coroutineScope {
            val proxyDeferred = if (useConfiguredProxy && TinyFishSearchService.isConfigured) {
                async {
                    try {
                        val hits = withTimeoutOrNull(providerTimeoutMs) {
                            TinyFishSearchService.search(
                                query = cleanQuery,
                                isArabic = resolvedLang == "ar",
                                limit = perProviderLimit
                            ).getOrNull()
                        }
                        when {
                            hits == null -> ProviderSearchOutcome(
                                "SearchProxy",
                                emptyList(),
                                error = "timed out after ${providerTimeoutMs / 1000}s"
                            )
                            hits.isEmpty() -> ProviderSearchOutcome(
                                "SearchProxy",
                                emptyList(),
                                error = "no results"
                            )
                            else -> ProviderSearchOutcome(
                                "SearchProxy",
                                hits.map {
                                    SearchResult(
                                        title = it.title,
                                        url = it.url,
                                        snippet = it.snippet,
                                        siteName = it.site,
                                        providerName = "SearchProxy"
                                    )
                                }
                            )
                        }
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (e: Exception) {
                        ProviderSearchOutcome(
                            "SearchProxy",
                            emptyList(),
                            error = e.message?.take(120) ?: "unavailable"
                        )
                    }
                }
            } else {
                null
            }

            val providerDeferreds = providers.map { provider ->
                async {
                    try {
                        withTimeoutOrNull(providerTimeoutMs) {
                            provider.search(
                                cleanQuery,
                                isArabic = resolvedLang == "ar",
                                maxResults = perProviderLimit,
                                languageCode = resolvedLang
                            )
                        } ?: ProviderSearchOutcome(
                            provider.name,
                            emptyList(),
                            error = "timed out after ${providerTimeoutMs / 1000}s"
                        )
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (e: Exception) {
                        ProviderSearchOutcome(
                            provider.name,
                            emptyList(),
                            error = e.message?.take(120) ?: "unexpected error"
                        )
                    }
                }
            }

            val outcomes = buildList {
                if (proxyDeferred != null) add(proxyDeferred.await())
                addAll(providerDeferreds.awaitAll())
            }

            for (outcome in outcomes) {
                if (outcome.isSuccess && outcome.results.isNotEmpty()) {
                    buckets.add(outcome.providerName to outcome.results)
                } else {
                    val tag = if (outcome.blocked) "blocked" else "failed"
                    val msg = outcome.error?.takeIf { it.isNotBlank() } ?: "no results"
                    failures.add("${outcome.providerName} ($tag): $msg")
                }
            }
        }

        val (diverseResults, providersUsed) = interleaveDiverseResults(
            buckets = buckets,
            maxResults = maxResults,
            maxPerDomain = maxResultsPerDomain.coerceAtLeast(1)
        )
        val sitesUsed = diverseResults
            .map { extractDomainKey(it) }
            .filter { it.isNotBlank() }
            .distinct()

        return CoordinatedSearchResponse(
            query = cleanQuery,
            results = diverseResults,
            providersUsed = providersUsed,
            failures = failures,
            sitesUsed = sitesUsed
        )
    }

    private fun interleaveDiverseResults(
        buckets: List<Pair<String, List<SearchResult>>>,
        maxResults: Int,
        maxPerDomain: Int
    ): Pair<List<SearchResult>, List<String>> {
        if (buckets.isEmpty() || maxResults <= 0) return emptyList<SearchResult>() to emptyList()

        val seenUrls = HashSet<String>()
        val domainCounts = mutableMapOf<String, Int>()
        val primary = mutableListOf<SearchResult>()
        val overflow = mutableListOf<SearchResult>()
        val usedProviders = LinkedHashSet<String>()

        val cursors = IntArray(buckets.size)
        var progressed = true
        while (progressed && (primary.size < maxResults || overflow.size < maxResults)) {
            progressed = false
            for (i in buckets.indices) {
                val (providerName, list) = buckets[i]
                var idx = cursors[i]
                while (idx < list.size) {
                    val candidate = list[idx++]
                    val key = normalizeUrlKey(candidate.url)
                    if (!seenUrls.add(key)) continue
                    progressed = true
                    val domain = extractDomainKey(candidate)
                    val count = domainCounts.getOrDefault(domain, 0)
                    if (count < maxPerDomain) {
                        if (primary.size < maxResults) {
                            primary.add(candidate)
                            domainCounts[domain] = count + 1
                            usedProviders.add(providerName)
                        }
                    } else if (overflow.size < maxResults) {
                        overflow.add(candidate)
                    }
                    break
                }
                cursors[i] = idx
                if (primary.size >= maxResults) break
            }
            if (primary.size >= maxResults) break
        }

        val finalList = if (primary.size >= maxResults) {
            primary.take(maxResults)
        } else {
            val combined = (primary + overflow).take(maxResults)
            combined.forEach { if (it.providerName.isNotBlank()) usedProviders.add(it.providerName) }
            combined
        }

        return finalList to usedProviders.toList()
    }

    companion object {
        const val DEFAULT_PROVIDER_TIMEOUT_MS = 8_500L
        const val DEFAULT_MAX_RESULTS_PER_DOMAIN = 2

        fun normalizeUrlKey(rawUrl: String): String {
            val lower = rawUrl.trim().lowercase(Locale.ROOT)
            return lower
                .substringBefore('#')
                .replace(Regex("([?&])(utm_[^=&]*|fbclid|gclid|ref)=[^&]*"), "$1")
                .replace("?&", "?")
                .replace(Regex("&{2,}"), "&")
                .trimEnd('?', '&', '/')
                .replace("://www.", "://")
        }

        fun extractDomainKey(result: SearchResult): String {
            val hostFromUrl = runCatching { URI(result.url).host }.getOrNull()
                ?.lowercase(Locale.ROOT)
                ?.removePrefix("www.")
                ?.removePrefix("m.")
                ?.trim()
            if (!hostFromUrl.isNullOrBlank()) return hostFromUrl
            return result.siteName
                .lowercase(Locale.ROOT)
                .removePrefix("www.")
                .trim()
        }
    }
}
