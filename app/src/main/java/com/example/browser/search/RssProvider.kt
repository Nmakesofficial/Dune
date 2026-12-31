package com.example.browser.search

import com.example.browser.fetch.PageFetcher
import com.example.browser.fetch.RedirectValidator
import com.example.browser.models.ProviderSearchOutcome
import com.example.browser.models.SearchResult
import kotlinx.coroutines.CancellationException
import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import java.net.URI
import java.net.URLEncoder
import java.util.Locale

/**
 * RSS / Atom public feed search provider.
 * Supports news/search RSS feeds (defaulting to public Google News RSS search for EN & AR)
 * without requiring any API key, and can also parse arbitrary public RSS/Atom feed URLs.
 */
class RssProvider(
    private val fetcher: PageFetcher,
    private val searchFeedTemplate: String = DEFAULT_NEWS_RSS_TEMPLATE
) : SearchProvider {

    companion object {
        const val DEFAULT_NEWS_RSS_TEMPLATE = "https://news.google.com/rss/search?q=%s&hl=%s&gl=%s&ceid=%s"
        private val RSS_CONTENT_TYPES = setOf(
            "application/rss+xml",
            "application/atom+xml",
            "application/xml",
            "text/xml",
            "text/html"
        )
    }

    override val name: String = "RSS"

    override suspend fun search(
        query: String,
        isArabic: Boolean,
        maxResults: Int,
        languageCode: String
    ): ProviderSearchOutcome {
        val clean = query.trim()
        if (clean.isEmpty()) return ProviderSearchOutcome(name, emptyList(), error = "Empty query")

        val resolvedLang = SearchLanguage.normalizeCode(languageCode.ifBlank { if (isArabic) "ar" else null }, clean)
        val encoded = URLEncoder.encode(clean, "UTF-8")
        val (hl, gl, ceid) = SearchLanguage.googleNewsLocale(resolvedLang)
        val feedUrl = searchFeedTemplate.format(encoded, hl, gl, ceid)
        return fetchFeed(feedUrl, maxResults, acceptLanguage = SearchLanguage.acceptLanguageHeader(resolvedLang))
    }

    suspend fun fetchFeed(
        feedUrl: String,
        maxResults: Int,
        acceptLanguage: String = "en-US,en;q=0.9,ar;q=0.8"
    ): ProviderSearchOutcome {
        val payload = try {
            fetcher.fetchRaw(
                url = feedUrl,
                acceptHeader = "application/rss+xml,application/atom+xml,application/xml,text/xml;q=0.9,*/*;q=0.2",
                acceptLanguage = acceptLanguage,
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
                error = payload.exceptionOrNull()?.message ?: "RSS fetch failed"
            )
        }

        val items = parseFeedXml(payload.getOrThrow().body, maxResults, fetcher.redirectValidator)
        return if (items.isEmpty()) {
            ProviderSearchOutcome(name, emptyList(), error = "RSS feed contained no usable entries")
        } else {
            ProviderSearchOutcome(name, items)
        }
    }

    internal fun parseFeedXml(
        xml: String,
        maxResults: Int,
        validator: RedirectValidator
    ): List<SearchResult> {
        val doc = Jsoup.parse(xml, "", Parser.xmlParser())
        val out = mutableListOf<SearchResult>()
        val seen = HashSet<String>()
        val now = System.currentTimeMillis()

        // RSS 2.0 <item>
        for (item in doc.select("item")) {
            val rawTitle = item.selectFirst("title")?.text()?.trim().orEmpty()
            val link = item.selectFirst("link")?.text()?.trim().orEmpty()
            val valid = validator.validate(link)
            if (valid !is RedirectValidator.ValidationResult.Allowed) continue
            val url = valid.normalizedUrl
            if (rawTitle.isBlank() || !seen.add(url.lowercase(Locale.ROOT))) continue

            val sourceEl = item.selectFirst("source")
            val sourceTag = sourceEl?.text()?.trim()?.takeIf { it.isNotEmpty() }
            val sourceUrl = sourceEl?.attr("url")?.trim()?.takeIf { it.startsWith("http") }
            val title = if (sourceTag != null && rawTitle.endsWith(" - $sourceTag")) {
                rawTitle.removeSuffix(" - $sourceTag").trim().ifBlank { rawTitle }
            } else {
                rawTitle
            }.take(180)
            val pubDate = item.selectFirst("pubDate")?.text()?.trim()?.takeIf { it.isNotEmpty() }
            val rawDesc = item.selectFirst("description")?.text().orEmpty()
            val parsedDesc = Jsoup.parse(rawDesc).text().trim()
            val descWithoutSource = if (sourceTag != null) {
                parsedDesc.replace(sourceTag, "", ignoreCase = true).trim(' ', '-', '—', '–', '·', '\u00A0')
            } else {
                parsedDesc
            }
            val isRedundantDesc = parsedDesc.isBlank() ||
                parsedDesc.equals(rawTitle, ignoreCase = true) ||
                descWithoutSource.equals(title, ignoreCase = true) ||
                descWithoutSource.length < 20
            val snippet = if (isRedundantDesc && (sourceTag != null || pubDate != null)) {
                buildString {
                    if (sourceTag != null) append("Reported by ").append(sourceTag)
                    if (sourceUrl != null) append(" (").append(extractSite(sourceUrl)).append(')')
                    if (pubDate != null) {
                        if (isNotEmpty()) append(" · ")
                        append(pubDate)
                    }
                    if (parsedDesc.isNotBlank() && !parsedDesc.equals(rawTitle, ignoreCase = true)) {
                        append(" — ").append(parsedDesc)
                    }
                }.take(320)
            } else {
                parsedDesc.take(320)
            }
            val siteLabel = sourceTag
                ?: sourceUrl?.let { extractSite(it) }
                ?: extractSite(url)
            out.add(
                SearchResult(
                    title = title,
                    url = url,
                    snippet = snippet,
                    siteName = siteLabel,
                    providerName = name,
                    publishedDate = pubDate,
                    retrievedAtMillis = now
                )
            )
            if (out.size >= maxResults) return out
        }

        // Atom <entry>
        for (entry in doc.select("entry")) {
            val title = entry.selectFirst("title")?.text()?.trim().orEmpty().take(180)
            val link = entry.selectFirst("link[href]")?.attr("href")?.trim().orEmpty()
            val valid = validator.validate(link)
            if (valid !is RedirectValidator.ValidationResult.Allowed) continue
            val url = valid.normalizedUrl
            if (title.isBlank() || !seen.add(url.lowercase(Locale.ROOT))) continue

            val rawSummary = entry.selectFirst("summary, content")?.text().orEmpty()
            val snippet = Jsoup.parse(rawSummary).text().trim().take(320)
            val updated = (entry.selectFirst("published") ?: entry.selectFirst("updated"))
                ?.text()?.trim()?.takeIf { it.isNotEmpty() }
            out.add(
                SearchResult(
                    title = title,
                    url = url,
                    snippet = snippet,
                    siteName = extractSite(url),
                    providerName = name,
                    publishedDate = updated,
                    retrievedAtMillis = now
                )
            )
            if (out.size >= maxResults) return out
        }

        return out
    }

    private fun extractSite(url: String): String =
        runCatching { URI(url).host?.removePrefix("www.") }.getOrNull().orEmpty().ifBlank { url }
}
