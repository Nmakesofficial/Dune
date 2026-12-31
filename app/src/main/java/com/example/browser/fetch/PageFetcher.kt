package com.example.browser.fetch

import com.example.browser.cache.BrowserCacheStore
import com.example.browser.models.WebPage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okio.Buffer
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class HttpFetchPayload(
    val requestedUrl: String,
    val finalUrl: String,
    val statusCode: Int,
    val contentType: String,
    val body: String
)

/**
 * Secure, cancellation-aware OkHttp fetcher for public web pages, search HTML, and feeds.
 *
 * Security guarantees:
 * - Every initial URL and every redirect hop is validated by [RedirectValidator].
 * - OkHttp uses [RedirectValidator.asOkHttpDns] to mitigate DNS rebinding before socket connect.
 * - Cookies, app tokens, and Authorization headers are never sent.
 * - Response bodies are streamed and strictly capped to [maxResponseBytes].
 * - Optional `robots.txt` check with per-origin caching.
 * - Propagates coroutine cancellation directly to OkHttp [Call.cancel].
 */
class PageFetcher(
    val redirectValidator: RedirectValidator = RedirectValidator(),
    private val cacheStore: BrowserCacheStore? = null,
    private val connectTimeoutMs: Long = 7_000L,
    private val readTimeoutMs: Long = 9_000L,
    private val maxResponseBytes: Long = 1_200_000L,
    private val maxRedirects: Int = 5,
    private val respectRobotsTxt: Boolean = true,
    private val userAgent: String = DEFAULT_USER_AGENT
) {
    companion object {
        const val DEFAULT_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) DuneResearchBot/1.0"
        private const val ROBOTS_TTL_MS = 6L * 60L * 60L * 1000L // 6 hours
        private const val PAGE_CACHE_TTL_MS = 20L * 60L * 1000L // 20 minutes
    }

    private val client: OkHttpClient = OkHttpClient.Builder()
        .dns(redirectValidator.asOkHttpDns())
        .followRedirects(false)
        .followSslRedirects(false)
        .retryOnConnectionFailure(true)
        .connectTimeout(connectTimeoutMs, TimeUnit.MILLISECONDS)
        .readTimeout(readTimeoutMs, TimeUnit.MILLISECONDS)
        .callTimeout(connectTimeoutMs + readTimeoutMs + 4_000L, TimeUnit.MILLISECONDS)
        .build()

    /**
     * Fetches a raw text payload (HTML, XML/RSS, JSON, plain text) with full redirect/IP validation.
     */
    suspend fun fetchRaw(
        url: String,
        acceptHeader: String = "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.5",
        acceptLanguage: String = "en-US,en;q=0.9,ar;q=0.8",
        allowedContentTypes: Set<String> = DEFAULT_TEXT_CONTENT_TYPES,
        checkRobots: Boolean = respectRobotsTxt,
        maxBytes: Long = maxResponseBytes,
        userAgentOverride: String? = null
    ): Result<HttpFetchPayload> = withContext(Dispatchers.IO) {
        val initial = redirectValidator.validate(url)
        if (initial is RedirectValidator.ValidationResult.Blocked) {
            return@withContext Result.failure(SecurityException(initial.reason))
        }
        var current = (initial as RedirectValidator.ValidationResult.Allowed).httpUrl

        if (checkRobots && !isAllowedByRobots(current.scheme, current.host, current.port, current.encodedPath)) {
            return@withContext Result.failure(IllegalStateException("Blocked by site robots.txt policy"))
        }

        val effectiveUserAgent = userAgentOverride?.takeIf { it.isNotBlank() } ?: userAgent
        var hops = 0
        while (hops <= maxRedirects) {
            val request = Request.Builder()
                .url(current)
                .header("User-Agent", effectiveUserAgent)
                .header("Accept", acceptHeader)
                .header("Accept-Language", acceptLanguage)
                .header("Cache-Control", "no-cache")
                .build()

            val response = try {
                client.newCall(request).await()
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                return@withContext Result.failure(e)
            }

            response.use { resp ->
                if (resp.code in 300..399) {
                    val location = resp.header("Location")
                    if (location.isNullOrBlank()) {
                        return@withContext Result.failure(IOException("Redirect response missing Location header"))
                    }
                    hops++
                    if (hops > maxRedirects) {
                        return@withContext Result.failure(IOException("Too many redirects"))
                    }
                    val next = redirectValidator.resolveAndValidateRedirect(current, location)
                    if (next is RedirectValidator.ValidationResult.Blocked) {
                        return@withContext Result.failure(SecurityException(next.reason))
                    }
                    current = (next as RedirectValidator.ValidationResult.Allowed).httpUrl
                    return@use
                }

                if (resp.code == 403 || resp.code == 429) {
                    return@withContext Result.failure(
                        HttpAccessException(resp.code, "Access restricted by website (HTTP ${resp.code})")
                    )
                }
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(
                        HttpAccessException(resp.code, "Website returned HTTP ${resp.code}")
                    )
                }

                val rawType = resp.header("Content-Type").orEmpty().substringBefore(';').trim().lowercase(Locale.ROOT)
                if (rawType.isNotEmpty() && !isAllowedContentType(rawType, allowedContentTypes)) {
                    return@withContext Result.failure(
                        IllegalStateException("Unsupported content type: $rawType")
                    )
                }

                val body = resp.body ?: return@withContext Result.failure(IOException("Empty response body"))
                val declaredLength = body.contentLength()
                if (declaredLength > maxBytes) {
                    return@withContext Result.failure(
                        IllegalStateException("Response exceeds maximum allowed size")
                    )
                }
                val text = readCappedUtf8(body, maxBytes)
                    ?: return@withContext Result.failure(
                        IllegalStateException("Response exceeds maximum allowed size")
                    )
                return@withContext Result.success(
                    HttpFetchPayload(
                        requestedUrl = url,
                        finalUrl = current.toString(),
                        statusCode = resp.code,
                        contentType = rawType.ifBlank { "text/html" },
                        body = text
                    )
                )
            }
        }
        Result.failure(IOException("Too many redirects"))
    }

    /**
     * Fetches and parses a webpage into a structured [WebPage], using [cacheStore] when fresh.
     */
    suspend fun fetchPage(
        url: String,
        maxChars: Int = 6_000,
        useCache: Boolean = true
    ): Result<WebPage> {
        val validated = redirectValidator.validate(url)
        if (validated is RedirectValidator.ValidationResult.Blocked) {
            return Result.failure(SecurityException(validated.reason))
        }
        val normalizedUrl = (validated as RedirectValidator.ValidationResult.Allowed).normalizedUrl

        if (useCache) {
            val cached = runCatching { cacheStore?.getCachedPage(normalizedUrl, PAGE_CACHE_TTL_MS) }.getOrNull()
            if (cached != null) {
                return Result.success(cached)
            }
        }

        val rawResult = fetchRaw(
            url = normalizedUrl,
            allowedContentTypes = PAGE_CONTENT_TYPES,
            checkRobots = respectRobotsTxt
        )
        return rawResult.mapCatching { payload ->
            val page = if (payload.contentType == "text/plain") {
                val safeText = payload.body.trim().take(maxChars)
                val title = payload.finalUrl
                com.example.browser.models.WebPage(
                    url = normalizedUrl,
                    finalUrl = payload.finalUrl,
                    metadata = com.example.browser.models.PageMetadata(
                        title = title,
                        canonicalUrl = payload.finalUrl,
                        siteName = payload.finalUrl.substringAfter("://").substringBefore('/').removePrefix("www."),
                        contentType = payload.contentType
                    ),
                    blocks = listOf(
                        com.example.browser.models.ArticleBlock(
                            com.example.browser.models.ArticleBlockKind.PARAGRAPH,
                            safeText
                        )
                    ),
                    readableText = safeText,
                    wordCount = if (safeText.isBlank()) 0 else safeText.split(Regex("\\s+")).size,
                    truncated = payload.body.length > maxChars,
                    fromCache = false
                )
            } else {
                ContentExtractor.extract(
                    html = payload.body,
                    originalUrl = normalizedUrl,
                    finalUrl = payload.finalUrl,
                    contentType = payload.contentType,
                    maxChars = maxChars
                )
            }
            if (useCache) {
                runCatching { cacheStore?.putCachedPage(page) }
            }
            page
        }
    }

    private suspend fun isAllowedByRobots(scheme: String, host: String, port: Int, path: String): Boolean {
        val defaultPort = if (scheme == "https") 443 else 80
        val portPart = if (port == defaultPort) "" else ":$port"
        val origin = "$scheme://$host$portPart"
        val cached = runCatching { cacheStore?.getRobotsTxt(origin, ROBOTS_TTL_MS) }.getOrNull()
        val robotsBody = cached ?: run {
            val robotsUrl = "$origin/robots.txt"
            val fetched = fetchRaw(
                url = robotsUrl,
                acceptHeader = "text/plain,*/*",
                allowedContentTypes = setOf("text/plain"),
                checkRobots = false,
                maxBytes = 64_000L
            ).getOrNull()?.body.orEmpty()
            runCatching { cacheStore?.putRobotsTxt(origin, fetched) }
            fetched
        }
        if (robotsBody.isBlank()) return true
        return RobotsRules.isPathAllowed(robotsBody, path)
    }

    private fun isAllowedContentType(rawType: String, allowed: Set<String>): Boolean {
        if (rawType in allowed) return true
        return allowed.any { it.endsWith("/*") && rawType.startsWith(it.dropLast(1)) }
    }

    private fun readCappedUtf8(body: okhttp3.ResponseBody, maxBytes: Long): String? {
        val source = body.source()
        val buffer = Buffer()
        var total = 0L
        while (true) {
            val read = source.read(buffer, 8_192L)
            if (read == -1L) break
            total += read
            if (total > maxBytes) return null
        }
        val charset = body.contentType()?.charset(Charsets.UTF_8) ?: Charsets.UTF_8
        return buffer.readString(charset)
    }

    private suspend fun Call.await(): Response = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation { runCatching { cancel() } }
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) cont.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                if (cont.isActive) cont.resume(response) else response.close()
            }
        })
    }
}

class HttpAccessException(val statusCode: Int, message: String) : IOException(message)

internal val DEFAULT_TEXT_CONTENT_TYPES = setOf(
    "text/html",
    "application/xhtml+xml",
    "text/plain",
    "text/xml",
    "application/xml",
    "application/rss+xml",
    "application/atom+xml",
    "application/json"
)

internal val PAGE_CONTENT_TYPES = setOf(
    "text/html",
    "application/xhtml+xml",
    "text/plain"
)

/**
 * Lightweight parser for `robots.txt` Disallow rules under `User-agent: *` or `DuneResearchBot`.
 */
object RobotsRules {
    fun isPathAllowed(robotsTxt: String, path: String): Boolean {
        val target = path.ifBlank { "/" }
        var applies = false
        val disallows = mutableListOf<String>()
        val allows = mutableListOf<String>()

        for (rawLine in robotsTxt.lineSequence()) {
            val line = rawLine.substringBefore('#').trim()
            if (line.isEmpty()) continue
            val colon = line.indexOf(':')
            if (colon <= 0) continue
            val key = line.substring(0, colon).trim().lowercase(Locale.ROOT)
            val value = line.substring(colon + 1).trim()
            when (key) {
                "user-agent" -> {
                    applies = value == "*" || value.contains("duneresearchbot", ignoreCase = true)
                }
                "disallow" -> if (applies && value.isNotEmpty()) disallows.add(value)
                "allow" -> if (applies && value.isNotEmpty()) allows.add(value)
            }
        }
        val bestAllow = allows.filter { target.startsWith(it) }.maxByOrNull { it.length }?.length ?: -1
        val bestDisallow = disallows.filter { target.startsWith(it) }.maxByOrNull { it.length }?.length ?: -1
        return bestDisallow < 0 || bestAllow >= bestDisallow
    }
}
