package com.example.browser.fetch

import com.example.browser.models.PageMetadata
import org.jsoup.nodes.Document
import java.net.URI

/**
 * Extracts structured page metadata (title, canonical URL, site name, description, author,
 * publication/modified dates, and language) using Jsoup.
 * Never fabricates missing fields — absent values remain null.
 */
object MetadataExtractor {

    fun extract(
        document: Document,
        finalUrl: String,
        contentType: String = "text/html"
    ): PageMetadata {
        val canonical = document.selectFirst("link[rel=canonical]")
            ?.attr("abs:href")
            ?.takeIf { it.startsWith("https://", true) || it.startsWith("http://", true) }
            ?: finalUrl

        val hostFallback = runCatching {
            URI(finalUrl).host?.removePrefix("www.")
        }.getOrNull().orEmpty().ifBlank { finalUrl }

        val title = firstNonBlank(
            metaContent(document, "meta[property=og:title]"),
            metaContent(document, "meta[name=twitter:title]"),
            document.title(),
            document.selectFirst("article h1, main h1, h1")?.text()
        )?.take(220) ?: hostFallback

        val siteName = firstNonBlank(
            metaContent(document, "meta[property=og:site_name]"),
            metaContent(document, "meta[name=application-name]"),
            hostFallback
        )?.take(100) ?: hostFallback

        val description = firstNonBlank(
            metaContent(document, "meta[property=og:description]"),
            metaContent(document, "meta[name=description]"),
            metaContent(document, "meta[name=twitter:description]")
        )?.take(500)

        val author = firstNonBlank(
            metaContent(document, "meta[name=author]"),
            metaContent(document, "meta[property=article:author]"),
            document.selectFirst("[rel=author], .author-name, [itemprop=author] [itemprop=name]")?.text()
        )?.take(120)

        val publishedDate = firstNonBlank(
            metaContent(document, "meta[property=article:published_time]"),
            metaContent(document, "meta[name=pubdate]"),
            metaContent(document, "meta[name=publish-date]"),
            metaContent(document, "meta[name=date]"),
            metaContent(document, "meta[itemprop=datePublished]"),
            metaContent(document, "meta[name=DC.date.issued]"),
            document.selectFirst("time[itemprop=datePublished][datetime], article time[datetime], time[datetime]")
                ?.attr("datetime")
        )?.let(::normalizeDateString)

        val modifiedDate = firstNonBlank(
            metaContent(document, "meta[property=article:modified_time]"),
            metaContent(document, "meta[property=og:updated_time]"),
            metaContent(document, "meta[itemprop=dateModified]")
        )?.let(::normalizeDateString)

        val language = firstNonBlank(
            document.selectFirst("html")?.attr("lang"),
            metaContent(document, "meta[http-equiv=content-language]"),
            metaContent(document, "meta[property=og:locale]")
        )?.take(20)

        return PageMetadata(
            title = title,
            canonicalUrl = canonical,
            siteName = siteName,
            description = description,
            author = author,
            publishedDate = publishedDate,
            modifiedDate = modifiedDate,
            language = language,
            contentType = contentType
        )
    }

    private fun metaContent(document: Document, cssQuery: String): String? =
        document.selectFirst(cssQuery)?.attr("content")?.trim()?.takeIf { it.isNotEmpty() }

    private fun firstNonBlank(vararg values: String?): String? =
        values.firstOrNull { !it.isNullOrBlank() }?.trim()?.replace(Regex("\\s+"), " ")

    private fun normalizeDateString(raw: String): String? {
        val clean = raw.trim()
        if (clean.isEmpty()) return null
        // Preserve ISO date/datetime prefix cleanly without inventing missing components.
        val isoDate = Regex("""\d{4}-\d{2}-\d{2}""").find(clean)?.value
        return isoDate ?: clean.take(40)
    }
}
