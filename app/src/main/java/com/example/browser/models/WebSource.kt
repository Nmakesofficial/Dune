package com.example.browser.models

import androidx.compose.runtime.Immutable

/**
 * Grounded citation preserved across research, AI replies, chat UI, and history persistence.
 * Never fabricate URLs, publication dates, or excerpts.
 */
@Immutable
data class WebSource(
    val index: Int,
    val title: String,
    val url: String,
    val siteName: String,
    val excerpt: String = "",
    val publishedDate: String? = null,
    val retrievedAtMillis: Long = System.currentTimeMillis(),
    val providerName: String = ""
)
