package com.example.browser.models

import androidx.compose.runtime.Immutable

/**
 * A single structured search result returned by a public search provider.
 * Preserves original source URL, title, description, optional publication date, and provider name.
 */
@Immutable
data class SearchResult(
    val title: String,
    val url: String,
    val snippet: String,
    val siteName: String,
    val providerName: String,
    val publishedDate: String? = null,
    val retrievedAtMillis: Long = System.currentTimeMillis(),
    val reliability: String = ""
)

/**
 * Outcome of a single search provider call, preserving failure reasons for graceful fallback.
 */
data class ProviderSearchOutcome(
    val providerName: String,
    val results: List<SearchResult>,
    val error: String? = null,
    val blocked: Boolean = false
) {
    val isSuccess: Boolean get() = error == null
}
