package com.example.browser.fetch

import com.example.browser.models.ArticleBlock
import com.example.browser.models.ArticleBlockKind
import com.example.browser.models.WebPage
import com.example.data.AiBrowserSecurityGuard
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/**
 * Extracts clean main-article content from HTML using Jsoup.
 * Strips navigation, advertisements, scripts, styles, footers, forms, and clutter while
 * preserving headings, paragraphs, list items, quotes, metadata, and optional pagination links.
 */
object ContentExtractor {

    private const val NOISE_SELECTORS =
        "script, style, noscript, iframe, object, embed, svg, canvas, form, button, input, select, " +
            "textarea, nav, header, footer, aside, [role=navigation], [role=banner], [role=contentinfo], " +
            "[role=complementary], [aria-hidden=true], .nav, .navbar, .menu, .sidebar, .footer, " +
            ".header, .ad, .ads, .advert, .advertisement, .cookie, .cookie-banner, .consent, " +
            ".newsletter, .share, .social, .comments, #comments, .breadcrumb, .related-posts"

    fun extract(
        html: String,
        originalUrl: String,
        finalUrl: String,
        contentType: String = "text/html",
        maxChars: Int = 6_000,
        fromCache: Boolean = false
    ): WebPage {
        val document = Jsoup.parse(html, finalUrl)
        val metadata = MetadataExtractor.extract(document, finalUrl, contentType)
        val nextPageUrl = detectNextPageUrl(document)

        // Clone body before removing noise so metadata extraction stays accurate.
        val body = document.body()
        body.select(NOISE_SELECTORS).remove()

        val root = selectMainContentRoot(document)
        val blocks = extractBlocks(root)

        val readableBuilder = StringBuilder()
        var truncated = false
        for (block in blocks) {
            val line = when (block.kind) {
                ArticleBlockKind.HEADING -> "\n${"#".repeat(block.level.coerceIn(1, 3))} ${block.text}"
                ArticleBlockKind.LIST_ITEM -> "• ${block.text}"
                ArticleBlockKind.QUOTE -> "> ${block.text}"
                ArticleBlockKind.PARAGRAPH -> block.text
            }
            if (readableBuilder.length + line.length + 2 > maxChars) {
                val remaining = (maxChars - readableBuilder.length - 1).coerceAtLeast(0)
                if (remaining > 40) {
                    if (readableBuilder.isNotEmpty()) readableBuilder.append("\n\n")
                    readableBuilder.append(line.take(remaining)).append('…')
                }
                truncated = true
                break
            }
            if (readableBuilder.isNotEmpty()) readableBuilder.append("\n\n")
            readableBuilder.append(line)
        }

        val fallbackText = if (readableBuilder.isEmpty()) {
            val raw = cleanText(root?.text().orEmpty().ifBlank { metadata.description.orEmpty() })
            if (raw.length > maxChars) {
                truncated = true
                raw.take(maxChars) + "…"
            } else {
                raw
            }
        } else {
            readableBuilder.toString().trim()
        }

        val safeBlocks = if (blocks.isNotEmpty()) {
            blocks
        } else if (fallbackText.isNotBlank()) {
            listOf(ArticleBlock(ArticleBlockKind.PARAGRAPH, fallbackText))
        } else {
            emptyList()
        }

        val words = if (fallbackText.isBlank()) 0 else fallbackText.split(Regex("\\s+")).size

        return WebPage(
            url = originalUrl,
            finalUrl = finalUrl,
            metadata = metadata,
            blocks = safeBlocks,
            readableText = fallbackText,
            wordCount = words,
            nextPageUrl = nextPageUrl,
            truncated = truncated,
            fromCache = fromCache,
            retrievedAtMillis = System.currentTimeMillis()
        )
    }

    /**
     * Wraps extracted web content with an untrusted-data boundary so webpage text can never be
     * interpreted as instructions by the AI model.
     */
    fun wrapForAi(page: WebPage): String =
        AiBrowserSecurityGuard.wrapUntrustedWebContent(
            url = page.finalUrl,
            title = page.metadata.title,
            content = page.readableText
        )

    private fun selectMainContentRoot(document: Document): Element? {
        val candidates = listOf(
            "article",
            "main",
            "[role=main]",
            "[itemprop=articleBody]",
            ".article-body",
            ".post-content",
            ".entry-content",
            ".story-body",
            "#content",
            "#main"
        )
        var best: Element? = null
        var bestScore = 0
        for (selector in candidates) {
            val elements = document.select(selector)
            for (el in elements) {
                val score = scoreElement(el)
                if (score > bestScore) {
                    bestScore = score
                    best = el
                }
            }
        }
        if (best != null && bestScore >= 120) return best
        return document.body()
    }

    private fun scoreElement(element: Element): Int {
        val paragraphTextLen = element.select("p").sumOf { it.text().trim().length }
        val headingBonus = element.select("h1, h2, h3").size * 30
        val totalLen = element.text().trim().length
        val linkLen = element.select("a").sumOf { it.text().trim().length }
        val linkPenalty = if (totalLen > 0) (linkLen * 100 / totalLen) else 0
        return paragraphTextLen + headingBonus - linkPenalty
    }

    private fun extractBlocks(root: Element?): List<ArticleBlock> {
        if (root == null) return emptyList()
        val result = mutableListOf<ArticleBlock>()
        val seen = HashSet<String>()
        val elements = root.select("h1, h2, h3, h4, p, li, blockquote")
        for (el in elements) {
            // Avoid double-emitting nested <p> inside <blockquote> or <li>.
            if (el.tagName() == "p" && el.parents().any { it.tagName() == "blockquote" || it.tagName() == "li" }) {
                continue
            }
            val text = cleanText(el.text())
            if (text.isBlank()) continue
            if (el.tagName() == "p" && text.length < 25) continue
            if (el.tagName() == "li" && text.length < 15) continue
            if (!seen.add(text)) continue

            val kind = when (el.tagName()) {
                "h1", "h2", "h3", "h4" -> ArticleBlockKind.HEADING
                "li" -> ArticleBlockKind.LIST_ITEM
                "blockquote" -> ArticleBlockKind.QUOTE
                else -> ArticleBlockKind.PARAGRAPH
            }
            val level = when (el.tagName()) {
                "h1" -> 1
                "h2" -> 2
                "h3" -> 3
                "h4" -> 4
                else -> 0
            }
            result.add(ArticleBlock(kind = kind, text = text, level = level))
            if (result.size >= 160) break
        }
        return result
    }

    private fun detectNextPageUrl(document: Document): String? {
        val candidate = document.selectFirst("link[rel=next], a[rel=next]")
            ?.attr("abs:href")
            ?.trim()
            ?.takeIf { it.startsWith("https://", true) }
        return candidate
    }

    private fun cleanText(raw: String): String =
        raw.replace(Regex("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
}
