package com.example.browser.research

import com.example.browser.fetch.PageFetcher
import com.example.browser.models.BrowserActivityStage
import com.example.browser.models.BrowserActivityState
import com.example.browser.models.EvidenceItem
import com.example.browser.models.ResearchDepth
import com.example.browser.models.ResearchResult
import com.example.browser.models.SearchResult
import com.example.browser.models.WebPage
import com.example.browser.search.SearchCoordinator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Orchestrates the full multi-stage AI web research pipeline:
 * 1. Query Understanding
 * 2. Search Planning
 * 3. Multi-Provider Search (with fallback)
 * 4. Result Deduplication
 * 5. Source Selection
 * 6. Bounded Parallel Page Fetching
 * 7. Content Extraction
 * 8. Evidence Collection
 * 9. Source Comparison (dates / conflicting figures / limited evidence)
 *
 * Strictly honors [ResearchDepth] request, page, size, and timeout limits and coroutine cancellation.
 */
class ResearchAgent(
    private val searchCoordinator: SearchCoordinator,
    private val pageFetcher: PageFetcher,
    private val maxConcurrentFetches: Int = 3
) {

    suspend fun research(
        topic: String,
        depth: ResearchDepth = ResearchDepth.STANDARD,
        isArabicHint: Boolean? = null,
        languageCode: String? = null,
        onActivity: ((BrowserActivityState) -> Unit)? = null
    ): ResearchResult {
        val startedAt = System.currentTimeMillis()
        val plan = QueryPlanner.plan(topic, depth, isArabicHint)
        val resolvedLang = com.example.browser.search.SearchLanguage.normalizeCode(
            languageCode ?: if (plan.isArabic) "ar" else null,
            plan.originalTopic
        )

        val collectedHits = mutableListOf<SearchResult>()
        val providerFailures = mutableListOf<String>()
        val providerByUrl = mutableMapOf<String, String>()

        val completedWithinBudget = withTimeoutOrNull(depth.maxExecutionMillis) {
            // Stage 1-3: Parallel multi-provider search across all planned queries
            onActivity?.invoke(BrowserActivityState(BrowserActivityStage.SEARCHING, plan.queries.firstOrNull().orEmpty().take(48)))
            val searchResponses = coroutineScope {
                plan.queries.map { query ->
                    async {
                        searchCoordinator.search(
                            query = query,
                            isArabic = resolvedLang == "ar",
                            maxResults = depth.maxSearchResultsPerQuery,
                            languageCode = resolvedLang
                        )
                    }
                }.awaitAll()
            }
            for (resp in searchResponses) {
                collectedHits.addAll(resp.results)
                resp.results.forEach { providerByUrl.putIfAbsent(it.url, it.providerName) }
                providerFailures.addAll(resp.failures)
            }

            // Stage 4-5: Deduplication & source ranking/selection
            val selected = SourceRanker.rankAndSelect(
                query = plan.originalTopic,
                results = collectedHits,
                maxSelect = depth.maxPagesToRead,
                timeSensitive = plan.timeSensitive
            )

            // Stage 6-7: Bounded parallel page fetching + content extraction
            val semaphore = Semaphore(maxConcurrentFetches)
            val fetchedPairs: List<Pair<SearchResult, WebPage?>> = if (selected.isEmpty()) {
                emptyList()
            } else {
                coroutineScope {
                    selected.map { hit ->
                        async {
                            semaphore.withPermit {
                                onActivity?.invoke(BrowserActivityState(BrowserActivityStage.OPENING, hit.siteName))
                                val pageResult = try {
                                    pageFetcher.fetchPage(hit.url, maxChars = depth.maxCharsPerPage)
                                } catch (ce: CancellationException) {
                                    throw ce
                                }
                                val page = pageResult.getOrNull()
                                if (page != null) {
                                    onActivity?.invoke(BrowserActivityState(BrowserActivityStage.READING, page.metadata.siteName))
                                    providerByUrl.putIfAbsent(page.finalUrl, hit.providerName)
                                }
                                hit to page
                            }
                        }
                    }.awaitAll()
                }
            }

            // Stage 8: Evidence collection (never fabricate missing pages; fall back cleanly to real search snippet if page fetch was blocked)
            val evidenceItems = mutableListOf<EvidenceItem>()
            var nextIndex = 1
            for ((hit, page) in fetchedPairs) {
                if (page != null || hit.snippet.isNotBlank()) {
                    evidenceItems.add(
                        EvidenceCollector.buildEvidence(
                            topic = plan.originalTopic,
                            sourceIndex = nextIndex++,
                            searchResult = hit,
                            page = page
                        )
                    )
                }
            }

            // Stage 9: Source comparison
            onActivity?.invoke(BrowserActivityState(BrowserActivityStage.COMPARING, "${evidenceItems.size} sources"))
            val comparisonNotes = EvidenceCollector.compareSources(evidenceItems, plan.timeSensitive)
            val sources = CitationBuilder.buildSources(evidenceItems, providerByUrl)

            onActivity?.invoke(BrowserActivityState(BrowserActivityStage.PREPARING))

            ResearchResult(
                topic = plan.originalTopic,
                depth = depth,
                queriesUsed = plan.queries,
                sources = sources,
                evidence = evidenceItems,
                comparisonNotes = comparisonNotes,
                providerFailures = providerFailures.distinct(),
                hasSufficientEvidence = evidenceItems.isNotEmpty(),
                durationMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(0L)
            )
        }

        if (completedWithinBudget != null) return completedWithinBudget

        // Graceful timeout result using whatever search hits were already collected.
        val fallbackHits = SourceRanker.rankAndSelect(
            query = plan.originalTopic,
            results = collectedHits,
            maxSelect = depth.maxPagesToRead,
            timeSensitive = plan.timeSensitive
        )
        val fallbackEvidence = fallbackHits.mapIndexed { idx, hit ->
            EvidenceCollector.buildEvidence(plan.originalTopic, idx + 1, hit, null)
        }
        val notes = EvidenceCollector.compareSources(fallbackEvidence, plan.timeSensitive)
        return ResearchResult(
            topic = plan.originalTopic,
            depth = depth,
            queriesUsed = plan.queries,
            sources = CitationBuilder.buildSources(fallbackEvidence, providerByUrl),
            evidence = fallbackEvidence,
            comparisonNotes = notes,
            providerFailures = (providerFailures + "Research reached the ${depth.maxExecutionMillis / 1000}s time limit.").distinct(),
            hasSufficientEvidence = fallbackEvidence.isNotEmpty(),
            durationMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(0L)
        )
    }
}
