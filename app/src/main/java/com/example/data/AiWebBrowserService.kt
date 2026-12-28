package com.example.data

import com.example.security.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

data class BrowserPageDigest(
    val url: String,
    val title: String,
    val readableText: String,
    val domain: String
)

/**
 * Live protected internet search and readable-page fetcher used by both Dune's in-app AI Browser
 * and Gemini chat replies.
 *
 * - Uses [TinyFishSearchService] if configured, otherwise performs real HTTPS search via
 *   DuckDuckGo Lite and Wikipedia OpenSearch (no API key required).
 * - Every outbound request and redirect hop is validated with [AiBrowserSecurityGuard] and
 *   [OutboundUrlGuard.assertPublicHost], with strict timeouts, content-type checks, and a 512 KB cap.
 * - Never sends cookies, Firebase tokens, or app credentials to third-party sites.
 */
object AiWebBrowserService {

    private const val TAG = "AiWebBrowserService"
    private const val MAX_BODY_BYTES = 512 * 1024
    private const val MAX_REDIRECTS = 4
    private const val CONNECT_TIMEOUT_MS = 8_000
    private const val READ_TIMEOUT_MS = 12_000
    private const val USER_AGENT = "DuneProtectedBrowser/1.0 (+https://example.invalid)"

    private val ddgResultRegex = Regex(
        """<a[^>]*class=["'][^"']*result-link[^"']*["'][^>]*href=["']([^"']+)["'][^>]*>([\s\S]*?)</a>""",
        setOf(RegexOption.IGNORE_CASE)
    )
    private val ddgSnippetRegex = Regex(
        """<td[^>]*class=["'][^"']*result-snippet[^"']*["'][^>]*>([\s\S]*?)</td>""",
        setOf(RegexOption.IGNORE_CASE)
    )
    private val anyTagRegex = Regex("<[^>]+>")

    private val explicitSearchRegex = Regex(
        """^\s*/(?:web|search)\b|\b(search\s+(the\s+web|online|for|about)|look\s+up|find\s+online|google\s+(it|this|for)|check\s+online|browse\s+for|what\s+does\s+the\s+internet\s+say)\b|(ابحث|بحث\s+عن|دور\s+على|دور\s+عن|فتش\s+عن|ابحث\s+في\s+النت|ابحث\s+في\s+الإنترنت|ابحث\s+في\s+الانترنت|شوف\s+على\s+النت)""",
        setOf(RegexOption.IGNORE_CASE)
    )

    private val realtimeNeedRegex = Regex(
        """\b(latest|today|yesterday|this\s+week|this\s+month|right\s+now|currently|current\s+|breaking|news|weather|forecast|price\s+of|prices|stock\s+price|exchange\s+rate|crypto|bitcoin|score|match\s+result|standings|release\s+date|released|who\s+won|what\s+happened|recent\s+|up\s+to\s+date|update\s+on|2025|2026|2027|2028)\b|(اليوم|أمس|امس|آخر\s+أخبار|اخر\s+اخبار|أخبار|اخبار|الطقس|طقس|سعر|أسعار|اسعار|سعر\s+الصرف|الآن|الان|حاليا|حالياً|نتيجة\s+مباراة|مباراة|موعد\s+إصدار|أحدث|احدث|مؤخرا|مؤخراً|جديد\s+عن|2025|2026|2027|2028)""",
        setOf(RegexOption.IGNORE_CASE)
    )

    private val httpsUrlRegex = Regex("""https://[^\s<>"')\]،؛]+""", RegexOption.IGNORE_CASE)

    private val leadingCommandPrefixRegex = Regex(
        """^\s*(?:/(?:web|search)\s+|(?:please\s+)?(?:can\s+you\s+)?(?:search|look\s+up|find|google|check)\s+(?:the\s+web\s+|online\s+|on\s+the\s+internet\s+)?(?:for|about)?\s*|(?:لو\s+سمحت\s+)?(?:ابحث(?:\s+لي)?\s+(?:في\s+النت\s+|في\s+الإنترنت\s+|في\s+الانترنت\s+)?(?:عن)?|دور(?:\s+لي)?\s+(?:على|عن)|بحث\s+عن)\s*)""",
        setOf(RegexOption.IGNORE_CASE)
    )

    /**
     * Returns true when the AI should automatically search the real internet:
     * - User explicitly asks to search/look up anything (EN/AR), OR
     * - The question asks for live, recent, or current factual information.
     */
    fun shouldSearchInternet(rawText: String): Boolean {
        val text = rawText.trim()
        if (text.length < 3) return false
        if (explicitSearchRegex.containsMatchIn(text)) return true
        if (realtimeNeedRegex.containsMatchIn(text)) return true
        return false
    }

    /** Strips natural-language search command prefixes so search engines receive a clean query. */
    fun cleanSearchQuery(rawText: String): String {
        val base = TinyFishSearchService.cleanQuery(rawText)
        val stripped = base.replace(leadingCommandPrefixRegex, "").trim()
        return stripped.ifBlank { base }.take(300)
    }

    /** Extracts up to [limit] validated public HTTPS URLs explicitly pasted by the user. */
    fun extractHttpsUrls(rawText: String, limit: Int = 2): List<String> =
        httpsUrlRegex.findAll(rawText)
            .map { it.value.trimEnd('.', ',', ';', ':', ')', ']', '،', '؟', '!') }
            .mapNotNull { candidate ->
                val decision = AiBrowserSecurityGuard.validateNavigationUrl(candidate)
                if (decision is UrlGuardDecision.Allow && !AiBrowserSecurityGuard.isTrackerDomain(decision.host)) {
                    decision.normalizedUrl
                } else null
            }
            .distinct()
            .take(limit.coerceIn(1, 3))
            .toList()

    /**
     * Runs a live protected web search and reads up to [maxPagesToRead] top safe result pages
     * so the AI can answer using real page content instead of short snippets alone.
     */
    suspend fun searchAndReadForAi(
        rawQuery: String,
        isArabic: Boolean,
        maxResults: Int = 6,
        maxPagesToRead: Int = 2
    ): Pair<List<WebSearchHit>, List<BrowserPageDigest>> = coroutineScope {
        val cleanQuery = cleanSearchQuery(rawQuery)
        val hits = searchInternet(cleanQuery, isArabic = isArabic, limit = maxResults)
            .getOrNull()
            .orEmpty()
        if (hits.isEmpty() || maxPagesToRead <= 0) return@coroutineScope hits to emptyList()

        val digests = hits.take(maxPagesToRead).map { hit ->
            async(Dispatchers.IO) {
                fetchReadablePage(hit.url, maxChars = 2200).getOrNull()
            }
        }.awaitAll().filterNotNull()

        hits to digests
    }

    /** Searches the live internet safely. Every returned URL is HTTPS and checked by [AiBrowserSecurityGuard]. */
    suspend fun searchInternet(
        query: String,
        isArabic: Boolean,
        limit: Int = 8
    ): Result<List<WebSearchHit>> = withContext(Dispatchers.IO) {
        val cleanQuery = TinyFishSearchService.cleanQuery(query).trim()
        if (cleanQuery.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Enter something to search."))
        }
        val maxHits = limit.coerceIn(1, 12)

        // 1. Prefer configured backend proxy when available.
        if (TinyFishSearchService.isConfigured) {
            val proxyHits = TinyFishSearchService.search(cleanQuery, isArabic, maxHits).getOrNull()
            if (!proxyHits.isNullOrEmpty()) {
                val safe = sanitizeHits(proxyHits, maxHits)
                if (safe.isNotEmpty()) return@withContext Result.success(safe)
            }
        }

        // 2. Direct live HTTPS search via DuckDuckGo Lite (no key required).
        val ddgHits = searchDuckDuckGoLite(cleanQuery, maxHits)
        if (ddgHits.isNotEmpty()) {
            return@withContext Result.success(ddgHits)
        }

        // 3. Fallback live HTTPS search via Wikipedia OpenSearch (English or Arabic).
        val wikiHits = searchWikipediaOpenSearch(cleanQuery, isArabic, maxHits)
        if (wikiHits.isNotEmpty()) {
            return@withContext Result.success(wikiHits)
        }

        Result.failure(Exception(if (isArabic) "تعذر جلب نتائج البحث الآن. تحقق من الاتصال." else "Could not load live search results. Check your connection."))
    }

    /** Fetches a public HTTPS page safely and returns clean plain text (no scripts, no cookies, DNS-checked). */
    suspend fun fetchReadablePage(
        rawUrl: String,
        maxChars: Int = 6000
    ): Result<BrowserPageDigest> = withContext(Dispatchers.IO) {
        val check = AiBrowserSecurityGuard.validateNavigationUrl(rawUrl)
        if (check is UrlGuardDecision.Block) {
            return@withContext Result.failure(OutboundUrlGuard.BlockedHostException(check.reason))
        }
        val startUrl = (check as UrlGuardDecision.Allow).normalizedUrl
        runCatching {
            val (finalUrl, html) = fetchTextWithSafeRedirects(startUrl, expectHtmlOrText = true)
            val domain = runCatching { URI(finalUrl).host.orEmpty().removePrefix("www.") }.getOrDefault("")
            val (title, readable) = AiBrowserSecurityGuard.stripUnsafeHtmlToText(html, maxChars)
            if (readable.isBlank()) {
                error("This page returned no readable text.")
            }
            BrowserPageDigest(
                url = finalUrl,
                title = title.ifBlank { domain.ifBlank { finalUrl } },
                readableText = readable,
                domain = domain
            )
        }.onFailure { if (it is CancellationException) throw it }
    }

    private fun searchDuckDuckGoLite(query: String, limit: Int): List<WebSearchHit> {
        return runCatching {
            val url = AiBrowserSecurityGuard.buildDuckDuckGoLiteUrl(query)
            val (_, html) = fetchTextWithSafeRedirects(url, expectHtmlOrText = true)
            val links = ddgResultRegex.findAll(html).toList()
            val snippets = ddgSnippetRegex.findAll(html).map { m ->
                AiBrowserSecurityGuard.decodeHtmlEntities(anyTagRegex.replace(m.groupValues[1], " "))
                    .replace(Regex("\\s+"), " ")
                    .trim()
            }.toList()

            val hits = ArrayList<WebSearchHit>(minOf(links.size, limit))
            for ((index, match) in links.withIndex()) {
                if (hits.size >= limit) break
                val rawHref = match.groupValues[1]
                val unwrapped = AiBrowserSecurityGuard.unwrapSearchResultUrl(rawHref)
                val check = AiBrowserSecurityGuard.validateNavigationUrl(unwrapped)
                if (check !is UrlGuardDecision.Allow) continue
                if (AiBrowserSecurityGuard.isTrackerDomain(check.host)) continue

                val title = AiBrowserSecurityGuard.decodeHtmlEntities(
                    anyTagRegex.replace(match.groupValues[2], " ")
                ).replace(Regex("\\s+"), " ").trim()
                if (title.isBlank()) continue
                val snippet = snippets.getOrNull(index).orEmpty().take(320)
                val site = check.host.removePrefix("www.")
                hits.add(WebSearchHit(title = title, snippet = snippet, url = check.normalizedUrl, site = site))
            }
            hits
        }.onFailure {
            AppLog.w(TAG, "DDG Lite search failed: ${it.javaClass.simpleName}")
        }.getOrDefault(emptyList())
    }

    private fun searchWikipediaOpenSearch(query: String, isArabic: Boolean, limit: Int): List<WebSearchHit> {
        return runCatching {
            val langHost = if (isArabic) "ar.wikipedia.org" else "en.wikipedia.org"
            val enc = URLEncoder.encode(query.take(200), "UTF-8")
            val apiUrl = "https://$langHost/w/api.php?action=opensearch&search=$enc&limit=$limit&namespace=0&format=json"
            val (_, body) = fetchTextWithSafeRedirects(apiUrl, expectHtmlOrText = false)
            val root = JSONArray(body)
            val titles = root.optJSONArray(1) ?: return emptyList()
            val descriptions = root.optJSONArray(2) ?: JSONArray()
            val urls = root.optJSONArray(3) ?: JSONArray()
            buildList {
                for (i in 0 until minOf(titles.length(), limit)) {
                    val url = urls.optString(i)
                    val check = AiBrowserSecurityGuard.validateNavigationUrl(url)
                    if (check !is UrlGuardDecision.Allow) continue
                    val title = titles.optString(i).trim()
                    if (title.isBlank()) continue
                    add(
                        WebSearchHit(
                            title = title,
                            snippet = descriptions.optString(i).trim(),
                            url = check.normalizedUrl,
                            site = langHost
                        )
                    )
                }
            }
        }.onFailure {
            AppLog.w(TAG, "Wikipedia search failed: ${it.javaClass.simpleName}")
        }.getOrDefault(emptyList())
    }

    private fun sanitizeHits(hits: List<WebSearchHit>, limit: Int): List<WebSearchHit> =
        hits.mapNotNull { hit ->
            val check = AiBrowserSecurityGuard.validateNavigationUrl(hit.url)
            if (check !is UrlGuardDecision.Allow) return@mapNotNull null
            if (AiBrowserSecurityGuard.isTrackerDomain(check.host)) return@mapNotNull null
            hit.copy(
                url = check.normalizedUrl,
                site = hit.site.ifBlank { check.host.removePrefix("www.") }
            )
        }.take(limit)

    private fun fetchTextWithSafeRedirects(startUrl: String, expectHtmlOrText: Boolean): Pair<String, String> {
        var currentUrl = startUrl
        repeat(MAX_REDIRECTS + 1) { hop ->
            val decision = AiBrowserSecurityGuard.validateNavigationUrl(currentUrl)
            if (decision is UrlGuardDecision.Block) {
                throw OutboundUrlGuard.BlockedHostException(decision.reason)
            }
            val allow = decision as UrlGuardDecision.Allow
            // Verify DNS resolution stops any private/reserved/metadata IP (anti-DNS-rebinding).
            OutboundUrlGuard.assertPublicHost(allow.host)

            val conn = (URL(allow.normalizedUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", if (expectHtmlOrText) "text/html,text/plain;q=0.9" else "application/json,text/plain;q=0.9")
                setRequestProperty("Accept-Language", "en-US,en;q=0.9,ar;q=0.8")
            }
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    if (hop == MAX_REDIRECTS) {
                        throw IllegalStateException("Too many redirects.")
                    }
                    val location = conn.getHeaderField("Location")?.trim().orEmpty()
                    if (location.isBlank()) throw IllegalStateException("Redirect missing Location header.")
                    val resolved = URI(allow.normalizedUrl).resolve(location).toString()
                    currentUrl = resolved
                    return@repeat
                }
                if (code !in 200..299) {
                    throw AppHttpException(code)
                }
                val contentType = conn.contentType.orEmpty().lowercase(Locale.ROOT)
                if (expectHtmlOrText && contentType.isNotBlank() &&
                    !contentType.contains("text/") &&
                    !contentType.contains("xhtml") &&
                    !contentType.contains("xml")
                ) {
                    throw IllegalStateException("Blocked non-text content type ($contentType).")
                }
                val body = readCappedUtf8(conn)
                return allow.normalizedUrl to body
            } finally {
                conn.disconnect()
            }
        }
        throw IllegalStateException("Exceeded maximum redirects.")
    }

    private fun readCappedUtf8(conn: HttpURLConnection): String {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        conn.inputStream.use { input ->
            var total = 0
            while (true) {
                val read = input.read(buf)
                if (read == -1) break
                val allowed = minOf(read, MAX_BODY_BYTES - total)
                if (allowed <= 0) break
                out.write(buf, 0, allowed)
                total += allowed
                if (total >= MAX_BODY_BYTES) break
            }
        }
        return out.toString(Charsets.UTF_8.name())
    }

    fun toSafePromptContext(hits: List<WebSearchHit>): String =
        hits.mapIndexed { i, h ->
            "[${i + 1}] ${h.title} (${h.site})\n${h.snippet}\n${h.url}"
        }.joinToString("\n\n").let { body ->
            AiBrowserSecurityGuard.wrapUntrustedWebContent("live-web-search", "Search Results", body)
        }

    fun toGroundedAiContext(
        hits: List<WebSearchHit>,
        digests: List<BrowserPageDigest>
    ): String = buildString {
        if (hits.isNotEmpty()) {
            appendLine(toSafePromptContext(hits))
        }
        digests.forEach { digest ->
            appendLine()
            appendLine(
                AiBrowserSecurityGuard.wrapUntrustedWebContent(
                    url = digest.url,
                    title = digest.title,
                    content = digest.readableText
                )
            )
        }
    }.trim()
}
