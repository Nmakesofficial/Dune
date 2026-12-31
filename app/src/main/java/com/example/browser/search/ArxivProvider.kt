package com.example.browser.search

import com.example.browser.fetch.PageFetcher
import com.example.browser.fetch.RedirectValidator
import com.example.browser.models.ProviderSearchOutcome
import com.example.browser.models.SearchResult
import kotlinx.coroutines.CancellationException
import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import java.net.URLEncoder

/**
 * Public arXiv Atom API search provider (zero API key).
 * Retrieves recent scientific, AI, math, physics, and CS research papers with publication dates.
 */
class ArxivProvider(
    private val fetcher: PageFetcher,
    private val baseUrl: String = DEFAULT_ENDPOINT
) : SearchProvider {

    companion object {
        const val DEFAULT_ENDPOINT = "https://export.arxiv.org/api/query"
    }

    override val name: String = "arXiv"

    override suspend fun search(
        query: String,
        isArabic: Boolean,
        maxResults: Int,
        languageCode: String
    ): ProviderSearchOutcome {
        val clean = query.trim()
        if (clean.isEmpty()) return ProviderSearchOutcome(name, emptyList(), error = "Empty query")

        val encoded = URLEncoder.encode("all:$clean", "UTF-8")
        val limit = maxResults.coerceIn(1, 8)
        val url = "$baseUrl?search_query=$encoded&sortBy=submittedDate&sortOrder=descending&max_results=$limit"

        val payload = try {
            fetcher.fetchRaw(
                url = url,
                acceptHeader = "application/atom+xml,application/xml,text/xml;q=0.9",
                allowedContentTypes = setOf("application/atom+xml", "application/xml", "text/xml"),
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
                error = payload.exceptionOrNull()?.message ?: "arXiv lookup failed"
            )
        }

        val items = parseAtom(payload.getOrThrow().body, fetcher.redirectValidator, limit)
        return if (items.isEmpty()) {
            ProviderSearchOutcome(name, emptyList(), error = "No arXiv papers matched")
        } else {
            ProviderSearchOutcome(name, items)
        }
    }

    internal fun parseAtom(
        xml: String,
        validator: RedirectValidator,
        maxResults: Int
    ): List<SearchResult> {
        val doc = Jsoup.parse(xml, "", Parser.xmlParser())
        val now = System.currentTimeMillis()
        val out = mutableListOf<SearchResult>()
        for (entry in doc.select("entry")) {
            val title = entry.selectFirst("title")?.text()?.replace(Regex("\\s+"), " ")?.trim().orEmpty().take(180)
            val idUrl = entry.selectFirst("id")?.text()?.trim().orEmpty()
                .replace("http://arxiv.org/", "https://arxiv.org/")
            val valid = validator.validate(idUrl)
            if (valid !is RedirectValidator.ValidationResult.Allowed) continue
            if (title.isBlank()) continue
            val summary = entry.selectFirst("summary")?.text()?.replace(Regex("\\s+"), " ")?.trim().orEmpty().take(320)
            val published = entry.selectFirst("published")?.text()?.trim()?.takeIf { it.isNotEmpty() }
            val authors = entry.select("author > name").map { it.text().trim() }.filter { it.isNotEmpty() }.take(3)
            val snippet = if (authors.isNotEmpty()) "${authors.joinToString(", ")} — $summary".take(320) else summary
            out.add(
                SearchResult(
                    title = title,
                    url = valid.normalizedUrl,
                    snippet = snippet,
                    siteName = "arxiv.org",
                    providerName = name,
                    publishedDate = published,
                    retrievedAtMillis = now,
                    reliability = SourceReliability.HIGH_AUTHORITY.label
                )
            )
            if (out.size >= maxResults) break
        }
        return out
    }
}
