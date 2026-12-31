package com.example.browser.research

import com.example.browser.models.SearchResult
import com.example.browser.search.SearchCoordinator
import java.util.Locale

/**
 * Deduplicates and ranks search results by lexical relevance, domain diversity,
 * and presence of publication dates / high-signal informational sources.
 */
object SourceRanker {

    private val highAuthorityHints = listOf(
        ".gov", ".edu", "developer.android.com", "kotlinlang.org", "wikipedia.org",
        "docs.", "w3.org", "ietf.org", "arxiv.org", "reuters.com", "apnews.com", "bbc.com",
        "bbc.co.uk", "who.int", "un.org", "nature.com", "science.org", "github.com"
    )

    private val lowQualityHints = listOf(
        "pinterest.", "quora.com", "facebook.com", "instagram.com", "tiktok.com", "x.com/i/"
    )

    fun rankAndSelect(
        query: String,
        results: List<SearchResult>,
        maxSelect: Int,
        timeSensitive: Boolean = false
    ): List<SearchResult> {
        if (results.isEmpty()) return emptyList()

        val terms = tokenize(query)
        val seenUrl = HashSet<String>()
        val deduped = results.filter { seenUrl.add(SearchCoordinator.normalizeUrlKey(it.url)) }

        val nowMs = System.currentTimeMillis()
        val scored = deduped.map { item ->
            val hayTitle = item.title.lowercase(Locale.ROOT)
            val haySnippet = item.snippet.lowercase(Locale.ROOT)
            val haySite = item.siteName.lowercase(Locale.ROOT)
            val hayUrl = item.url.lowercase(Locale.ROOT)

            var score = 0
            for (term in terms) {
                if (hayTitle.contains(term)) score += 6
                if (haySnippet.contains(term)) score += 3
                if (haySite.contains(term)) score += 2
            }
            val reliability = com.example.browser.search.SearchClassifier.assessReliability(
                item.url,
                item.siteName,
                item.providerName
            )
            score += reliability.scoreBonus
            if (highAuthorityHints.any { hayUrl.contains(it) || haySite.contains(it) } && reliability.scoreBonus < 8) {
                score += 4
            }
            if (lowQualityHints.any { haySite.contains(it) || hayUrl.contains(it) } && reliability.scoreBonus >= 0) {
                score -= 10
            }
            val parsedEpoch = com.example.browser.search.SearchClassifier.parseDateEpochMillis(item.publishedDate)
            if (parsedEpoch != null) {
                val ageDays = ((nowMs - parsedEpoch) / (24L * 60L * 60L * 1000L)).coerceAtLeast(0L)
                score += when {
                    timeSensitive && ageDays <= 14 -> 14
                    timeSensitive && ageDays <= 60 -> 10
                    timeSensitive && ageDays <= 365 -> 5
                    timeSensitive && ageDays > 730 -> -6
                    ageDays <= 365 -> 3
                    else -> 1
                }
            } else if (!item.publishedDate.isNullOrBlank()) {
                score += if (timeSensitive) 4 else 2
            }
            if (item.snippet.length >= 60) score += 2
            item to score
        }.sortedByDescending { it.second }

        // Encourage source diversity (prefer at most 2 pages from the same host first).
        val domainCounts = mutableMapOf<String, Int>()
        val primary = mutableListOf<SearchResult>()
        val overflow = mutableListOf<SearchResult>()

        for ((item, _) in scored) {
            val host = item.siteName.lowercase(Locale.ROOT)
            val count = domainCounts.getOrDefault(host, 0)
            if (count < 2) {
                primary.add(item)
                domainCounts[host] = count + 1
            } else {
                overflow.add(item)
            }
        }

        return (primary + overflow).take(maxSelect)
    }

    private fun tokenize(raw: String): List<String> =
        raw.lowercase(Locale.ROOT)
            .split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.length >= 3 }
            .distinct()
            .take(10)
}
