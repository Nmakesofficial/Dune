package com.example.browser.research

import com.example.browser.models.ArticleBlockKind
import com.example.browser.models.ComparisonNoteKind
import com.example.browser.models.EvidenceItem
import com.example.browser.models.SearchResult
import com.example.browser.models.SourceComparisonNote
import com.example.browser.models.WebPage
import java.util.Calendar
import java.util.Locale

/**
 * Extracts key factual points from fetched [WebPage]s and performs lightweight cross-source
 * comparison to surface outdated sources, conflicting numeric claims, or limited evidence.
 */
object EvidenceCollector {

    private val yearRegex = Regex("""\b(19|20)\d{2}\b""")
    private val numberClaimRegex = Regex(
        """\b\d+(?:[.,]\d+)?\s?(?:%|billion|million|thousand|GB|MB|TB|USD|\$|SAR|EUR|مليار|مليون)(?!\p{L})""",
        RegexOption.IGNORE_CASE
    )

    fun buildEvidence(
        topic: String,
        sourceIndex: Int,
        searchResult: SearchResult?,
        page: WebPage?
    ): EvidenceItem {
        val url = page?.finalUrl ?: searchResult?.url.orEmpty()
        val title = page?.metadata?.title?.takeIf { it.isNotBlank() }
            ?: searchResult?.title.orEmpty()
        val site = page?.metadata?.siteName?.takeIf { it.isNotBlank() }
            ?: searchResult?.siteName.orEmpty()
        val publishedDate = page?.metadata?.publishedDate ?: searchResult?.publishedDate
        val retrievedAt = page?.retrievedAtMillis ?: searchResult?.retrievedAtMillis ?: System.currentTimeMillis()
        val yearHint = publishedDate?.let { yearRegex.find(it)?.value?.toIntOrNull() }

        val keyPoints = if (page != null) {
            extractRelevantPoints(topic, page, maxPoints = 4)
        } else {
            listOfNotNull(searchResult?.snippet?.takeIf { it.isNotBlank() })
        }

        val excerpt = when {
            page != null && page.readableText.isNotBlank() -> page.readableText.take(650)
            else -> searchResult?.snippet.orEmpty().take(400)
        }

        return EvidenceItem(
            sourceIndex = sourceIndex,
            title = title,
            url = url,
            siteName = site,
            publishedDate = publishedDate,
            retrievedAtMillis = retrievedAt,
            keyPoints = keyPoints,
            excerpt = excerpt,
            yearHint = yearHint
        )
    }

    fun compareSources(
        evidence: List<EvidenceItem>,
        timeSensitive: Boolean,
        currentYear: Int = Calendar.getInstance().get(Calendar.YEAR)
    ): List<SourceComparisonNote> {
        val notes = mutableListOf<SourceComparisonNote>()
        if (evidence.isEmpty()) {
            notes.add(
                SourceComparisonNote(
                    kind = ComparisonNoteKind.LIMITED_EVIDENCE,
                    message = "No reliable web sources could be retrieved."
                )
            )
            return notes
        }
        if (evidence.size == 1) {
            notes.add(
                SourceComparisonNote(
                    kind = ComparisonNoteKind.LIMITED_EVIDENCE,
                    message = "Only 1 source was available; verify critical facts independently.",
                    sourceIndices = listOf(evidence.first().sourceIndex)
                )
            )
        } else {
            notes.add(
                SourceComparisonNote(
                    kind = ComparisonNoteKind.MULTI_SOURCE_AGREEMENT,
                    message = "Collected evidence across ${evidence.size} distinct source(s).",
                    sourceIndices = evidence.map { it.sourceIndex }
                )
            )
        }

        // Flag outdated sources when topic is time-sensitive.
        if (timeSensitive) {
            val outdated = evidence.filter { it.yearHint != null && it.yearHint < currentYear - 1 }
            if (outdated.isNotEmpty()) {
                val years = outdated.mapNotNull { it.yearHint }.distinct().sorted().joinToString(", ")
                notes.add(
                    SourceComparisonNote(
                        kind = ComparisonNoteKind.OUTDATED_SOURCE,
                        message = "Some sources appear older ($years) relative to $currentYear.",
                        sourceIndices = outdated.map { it.sourceIndex }
                    )
                )
            }
        }

        // Surface differing numeric claims (e.g., percentages or monetary figures) across sources.
        val sourceNumbers = evidence.map { item ->
            val combined = (item.keyPoints + item.excerpt).joinToString(" ")
            val nums = numberClaimRegex.findAll(combined)
                .map { it.value.trim().lowercase(Locale.ROOT) }
                .distinct()
                .take(4)
                .toList()
            item.sourceIndex to nums
        }.filter { it.second.isNotEmpty() }

        if (sourceNumbers.size >= 2) {
            val byUnit = mutableMapOf<String, MutableList<Pair<Int, String>>>()
            for ((idx, claims) in sourceNumbers) {
                for (claim in claims) {
                    val unit = claim.replace(Regex("[0-9.,\\s]"), "")
                    if (unit.isNotEmpty()) {
                        byUnit.getOrPut(unit) { mutableListOf() }.add(idx to claim)
                    }
                }
            }
            val conflicting = byUnit.entries.firstOrNull { (_, pairs) ->
                val distinctValues = pairs.map { it.second }.distinct()
                val distinctSources = pairs.map { it.first }.distinct()
                distinctValues.size >= 2 && distinctSources.size >= 2
            }
            if (conflicting != null) {
                val sample = conflicting.value.distinctBy { it.first }.take(3)
                    .joinToString(" vs ") { "[${it.first}] ${it.second}" }
                notes.add(
                    SourceComparisonNote(
                        kind = ComparisonNoteKind.CONFLICTING_FIGURES,
                        message = "Different figures appear across sources ($sample); check context and dates.",
                        sourceIndices = conflicting.value.map { it.first }.distinct()
                    )
                )
            }
        }

        return notes
    }

    private fun extractRelevantPoints(topic: String, page: WebPage, maxPoints: Int): List<String> {
        val terms = topic.lowercase(Locale.ROOT)
            .split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.length >= 3 }
            .distinct()

        val candidateBlocks = page.blocks.filter {
            it.kind == ArticleBlockKind.PARAGRAPH ||
                it.kind == ArticleBlockKind.LIST_ITEM ||
                it.kind == ArticleBlockKind.QUOTE
        }
        val ranked = candidateBlocks.map { block ->
            val lower = block.text.lowercase(Locale.ROOT)
            val hits = terms.count { lower.contains(it) }
            block.text.take(260) to hits
        }
        val matched = ranked.filter { it.second > 0 }
            .sortedByDescending { it.second }
            .map { it.first }
            .distinct()
            .take(maxPoints)

        return matched.ifEmpty {
            candidateBlocks.take(maxPoints).map { it.text.take(260) }
        }
    }
}
