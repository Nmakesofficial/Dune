package com.example.browser.search

import com.example.browser.fetch.HttpAccessException
import com.example.browser.fetch.PageFetcher
import com.example.browser.fetch.RedirectValidator
import com.example.browser.models.ProviderSearchOutcome
import com.example.browser.models.SearchResult
import com.example.data.AiBrowserSecurityGuard
import kotlinx.coroutines.CancellationException
import org.jsoup.Jsoup
import java.net.URI
import java.net.URLEncoder
import java.util.Locale

/**
 * Public DuckDuckGo HTML / Lite search provider supporting English and Arabic queries.
 * Uses Jsoup DOM parsing with graceful fallback between HTML and Lite endpoints.
 * Reports failures clearly without attempting to bypass CAPTCHAs or bot challenges.
 */
class DuckDuckGoProvider(
    private val fetcher: PageFetcher,
    private val htmlBaseUrl: String = "https://html.duckduckgo.com/html/",
    private val liteBaseUrl: String = "https://lite.duckduckgo.com/lite/"
) : SearchProvider {

    override val name: String = "DuckDuckGo"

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
        val region = SearchLanguage.duckDuckGoRegion(resolvedLang)
        val acceptLang = SearchLanguage.acceptLanguageHeader(resolvedLang)

        val candidates = listOf(
            "$htmlBaseUrl?q=$encoded&kl=$region",
            "$liteBaseUrl?q=$encoded&kl=$region"
        )

        var lastError = "DuckDuckGo returned no results"
        var wasBlocked = false

        for (endpoint in candidates) {
            val payload = try {
                fetcher.fetchRaw(
                    url = endpoint,
                    acceptHeader = "text/html,application/xhtml+xml;q=0.9,*/*;q=0.5",
                    acceptLanguage = acceptLang,
                    allowedContentTypes = setOf("text/html", "application/xhtml+xml"),
                    checkRobots = false
                )
            } catch (ce: CancellationException) {
                throw ce
            }

            if (payload.isFailure) {
                val err = payload.exceptionOrNull()
                if (err is HttpAccessException && (err.statusCode == 403 || err.statusCode == 429)) {
                    wasBlocked = true
                }
                lastError = err?.message ?: "Request failed"
                continue
            }

            val html = payload.getOrThrow().body
            if (looksLikeChallengePage(html)) {
                wasBlocked = true
                lastError = "DuckDuckGo presented a bot check or CAPTCHA"
                continue
            }

            val parsed = parseHtmlResults(html, maxResults, fetcher.redirectValidator)
            if (parsed.isNotEmpty()) {
                return ProviderSearchOutcome(name, parsed)
            }
            lastError = "DuckDuckGo HTML structure returned no matching results"
        }

        return ProviderSearchOutcome(name, emptyList(), error = lastError, blocked = wasBlocked)
    }

    internal fun parseHtmlResults(
        html: String,
        maxResults: Int,
        validator: RedirectValidator
    ): List<SearchResult> {
        val doc = Jsoup.parse(html)
        val out = mutableListOf<SearchResult>()
        val seen = HashSet<String>()
        val now = System.currentTimeMillis()

        // 1) Standard DuckDuckGo HTML markup: .result -> a.result__a + .result__snippet
        val standardCards = doc.select("div.result, div.web-result")
        for (card in standardCards) {
            val link = card.selectFirst("a.result__a, h2.result__title a") ?: continue
            val rawHref = link.attr("href")
            val unwrapped = unwrapUrl(rawHref) ?: continue
            if (unwrapped.contains("duckduckgo.com", ignoreCase = true)) continue
            val valid = validator.validate(unwrapped)
            if (valid !is RedirectValidator.ValidationResult.Allowed) continue
            val url = valid.normalizedUrl
            if (!seen.add(url.lowercase(Locale.ROOT))) continue

            val title = link.text().trim().take(180)
            if (title.isBlank()) continue
            val snippet = card.selectFirst(".result__snippet, a.result__snippet")?.text()?.trim().orEmpty().take(360)
            val date = card.selectFirst(".result__timestamp, span.timestamp")?.text()?.trim()?.takeIf { it.isNotEmpty() }
            out.add(
                SearchResult(
                    title = title,
                    url = url,
                    snippet = snippet,
                    siteName = extractSite(url),
                    providerName = name,
                    publishedDate = date,
                    retrievedAtMillis = now
                )
            )
            if (out.size >= maxResults) return out
        }

        // 2) DuckDuckGo Lite table markup: a.result-link + following td.result-snippet
        val liteLinks = doc.select("a.result-link")
        for (link in liteLinks) {
            val rawHref = link.attr("href")
            val unwrapped = unwrapUrl(rawHref) ?: continue
            if (unwrapped.contains("duckduckgo.com", ignoreCase = true)) continue
            val valid = validator.validate(unwrapped)
            if (valid !is RedirectValidator.ValidationResult.Allowed) continue
            val url = valid.normalizedUrl
            if (!seen.add(url.lowercase(Locale.ROOT))) continue

            val title = link.text().trim().take(180)
            if (title.isBlank()) continue
            val row = link.closest("tr")
            val snippet = row?.nextElementSibling()?.selectFirst("td.result-snippet, .result-snippet")
                ?.text()?.trim().orEmpty().take(360)
            out.add(
                SearchResult(
                    title = title,
                    url = url,
                    snippet = snippet,
                    siteName = extractSite(url),
                    providerName = name,
                    retrievedAtMillis = now
                )
            )
            if (out.size >= maxResults) return out
        }

        return out
    }

    private fun unwrapUrl(rawHref: String): String? {
        val trimmed = rawHref.trim()
        if (trimmed.isEmpty()) return null
        val absolute = when {
            trimmed.startsWith("//") -> "https:$trimmed"
            trimmed.startsWith("/") -> "https://duckduckgo.com$trimmed"
            else -> trimmed
        }
        val unwrapped = AiBrowserSecurityGuard.unwrapSearchResultUrl(absolute)
        return unwrapped.takeIf { it.startsWith("https://", true) || it.startsWith("http://", true) }
    }

    private fun looksLikeChallengePage(html: String): Boolean {
        val lower = html.lowercase(Locale.ROOT)
        return lower.contains("anomaly-modal") ||
            lower.contains("bots use duckduckgo") ||
            lower.contains("please complete the following challenge") ||
            lower.contains("g-recaptcha")
    }

    private fun extractSite(url: String): String =
        runCatching { URI(url).host?.removePrefix("www.") }.getOrNull().orEmpty().ifBlank { url }
}
