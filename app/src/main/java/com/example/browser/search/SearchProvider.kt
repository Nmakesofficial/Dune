package com.example.browser.search

import com.example.browser.models.ProviderSearchOutcome

/**
 * Independent public search provider adapter.
 * Providers never bypass CAPTCHAs, authentication, paywalls, or rate limits;
 * when blocked or failing, they return a structured error so [SearchCoordinator] can fall back.
 */
interface SearchProvider {
    val name: String
    suspend fun search(
        query: String,
        isArabic: Boolean,
        maxResults: Int,
        languageCode: String = if (isArabic) "ar" else "en"
    ): ProviderSearchOutcome
}
