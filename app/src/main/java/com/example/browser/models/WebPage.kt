package com.example.browser.models

import androidx.compose.runtime.Immutable

/**
 * Extracted metadata from a publicly accessible webpage.
 */
@Immutable
data class PageMetadata(
    val title: String,
    val canonicalUrl: String,
    val siteName: String,
    val description: String? = null,
    val author: String? = null,
    val publishedDate: String? = null,
    val modifiedDate: String? = null,
    val language: String? = null,
    val contentType: String = "text/html"
)

/**
 * A clean, structured heading or paragraph block for article reading and AI evidence extraction.
 */
@Immutable
data class ArticleBlock(
    val kind: ArticleBlockKind,
    val text: String,
    val level: Int = 0
)

enum class ArticleBlockKind {
    HEADING,
    PARAGRAPH,
    LIST_ITEM,
    QUOTE
}

/**
 * Structured representation of a fetched and parsed webpage.
 * Contains extracted article blocks and plain readable text — never raw untrusted HTML.
 */
@Immutable
data class WebPage(
    val url: String,
    val finalUrl: String,
    val metadata: PageMetadata,
    val blocks: List<ArticleBlock>,
    val readableText: String,
    val wordCount: Int,
    val nextPageUrl: String? = null,
    val truncated: Boolean = false,
    val fromCache: Boolean = false,
    val retrievedAtMillis: Long = System.currentTimeMillis()
) {
    val domain: String get() = metadata.siteName.ifBlank { finalUrl }
}
