package com.example.data

import com.example.BuildConfig
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

data class WebSearchHit(val title: String, val snippet: String, val url: String, val site: String)

/** Web search via the Dune Search Proxy Worker (GET /search, Firebase ID token + App Check). No provider key in the APK. */
object TinyFishSearchService {
    private val triggers = listOf(
        "/web", "/search", "search for ", "search the web", "latest ", "news about ", "current ",
        "ابحث", "بحث عن", "آخر أخبار", "اخر اخبار", "اخبار ", "أخبار ", "ما هو سعر", "كم سعر"
    )

    internal class SearchCredentials(val idToken: String, val appCheckToken: String)

    // Seams for unit tests; production values come from BuildConfig and the Firebase session.
    internal var baseUrlProvider: () -> String = { BuildConfig.SEARCH_PROXY_URL }
    internal var connectTimeoutMs: Int = 7000
    internal var readTimeoutMs: Int = 12000
    internal var credentialsProvider: suspend () -> SearchCredentials = {
        val user = FirebaseAuth.getInstance().currentUser ?: throw AppHttpException(401)
        val idToken = user.getIdToken(false).await().token ?: error("No ID token")
        val appCheck = FirebaseAppCheck.getInstance().getAppCheckToken(false).await().token
        SearchCredentials(idToken, appCheck)
    }

    val isConfigured: Boolean get() = baseUrlProvider().isNotBlank()

    fun isWebSearchQuery(raw: String): Boolean {
        val t = raw.trim().lowercase(Locale.ROOT)
        return t.isNotEmpty() && triggers.any { t.startsWith(it) }
    }

    fun cleanQuery(raw: String): String =
        raw.trim().replace(Regex("^/(?:web|search)\\s*", RegexOption.IGNORE_CASE), "").ifBlank { raw.trim() }.take(400)

    /** Returns up to [limit] hits, or a failure carrying a readable message (HTTP code etc.). */
    suspend fun search(query: String, isArabic: Boolean, limit: Int = 6): Result<List<WebSearchHit>> =
        withContext(Dispatchers.IO) {
            if (!isConfigured) return@withContext Result.failure(IllegalStateException("SEARCH_PROXY_URL is not set"))
            var conn: HttpURLConnection? = null
            runCatching {
                val credentials = credentialsProvider()
                val q = URLEncoder.encode(query.take(400), "UTF-8")
                val lang = if (isArabic) "ar" else "en"
                conn = (URL("${baseUrlProvider().trimEnd('/')}/search?query=$q&language=$lang").openConnection() as HttpURLConnection).apply {
                    connectTimeout = connectTimeoutMs; readTimeout = readTimeoutMs
                    setRequestProperty("Authorization", "Bearer ${credentials.idToken}")
                    setRequestProperty("X-Firebase-AppCheck", credentials.appCheckToken)
                    setRequestProperty("Accept", "application/json")
                }
                val code = conn!!.responseCode
                if (code !in 200..299) throw AppHttpException(code)
                val arr = JSONObject(conn!!.inputStream.bufferedReader().use { it.readText() }).optJSONArray("results")
                buildList {
                    for (i in 0 until minOf(arr?.length() ?: 0, limit)) {
                        val o = arr!!.optJSONObject(i) ?: continue
                        val url = o.optString("url")
                        if (url.isBlank()) continue
                        add(WebSearchHit(o.optString("title"), o.optString("snippet"), url, o.optString("site_name")))
                    }
                }
            }.also { conn?.disconnect() }
                .onFailure { if (it is CancellationException) throw it }
        }

    fun toPromptContext(hits: List<WebSearchHit>): String = hits.mapIndexed { i, h ->
        "[${i + 1}] ${h.title} (${h.site})\n${h.snippet}\n${h.url}"
    }.joinToString("\n\n")

    fun toSourcesMarkdown(hits: List<WebSearchHit>, isArabic: Boolean): String =
        "\n\n**${if (isArabic) "المصادر" else "Sources"}**\n" +
            hits.mapIndexed { i, h -> "${i + 1}. [${h.title.ifBlank { h.site }}](${h.url})" }.joinToString("\n")
}
