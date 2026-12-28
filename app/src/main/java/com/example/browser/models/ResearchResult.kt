package com.example.browser.models

import androidx.compose.runtime.Immutable

/**
 * Configurable research depth controlling query count, sources read, and time budget.
 */
enum class ResearchDepth(
    val labelEn: String,
    val labelAr: String,
    val maxQueries: Int,
    val maxSearchResultsPerQuery: Int,
    val maxPagesToRead: Int,
    val maxExecutionMillis: Long,
    val maxCharsPerPage: Int
) {
    QUICK(
        labelEn = "Quick",
        labelAr = "سريع",
        maxQueries = 1,
        maxSearchResultsPerQuery = 5,
        maxPagesToRead = 2,
        maxExecutionMillis = 12_000L,
        maxCharsPerPage = 2_800
    ),
    STANDARD(
        labelEn = "Standard",
        labelAr = "قياسي",
        maxQueries = 2,
        maxSearchResultsPerQuery = 6,
        maxPagesToRead = 4,
        maxExecutionMillis = 22_000L,
        maxCharsPerPage = 4_000
    ),
    DEEP(
        labelEn = "Deep",
        labelAr = "عميق",
        maxQueries = 3,
        maxSearchResultsPerQuery = 8,
        maxPagesToRead = 6,
        maxExecutionMillis = 35_000L,
        maxCharsPerPage = 4_800
    );

    companion object {
        fun fromString(raw: String?): ResearchDepth = when (raw?.trim()?.lowercase()) {
            "quick", "fast", "light" -> QUICK
            "deep", "thorough", "detailed" -> DEEP
            else -> STANDARD
        }
    }
}

/**
 * Stages emitted during live browsing/research for lightweight Chat UI status indicators.
 */
enum class BrowserActivityStage(
    val labelEn: String,
    val labelAr: String
) {
    SEARCHING("Searching the web", "جاري البحث في الويب"),
    OPENING("Opening a source", "جاري فتح مصدر"),
    READING("Reading a page", "جاري قراءة الصفحة"),
    COMPARING("Comparing sources", "جاري مقارنة المصادر"),
    PREPARING("Preparing an answer", "جاري إعداد الإجابة");

    fun label(isArabic: Boolean): String = if (isArabic) labelAr else labelEn
}

@Immutable
data class BrowserActivityState(
    val stage: BrowserActivityStage,
    val detail: String = ""
) {
    fun displayLabel(isArabic: Boolean): String {
        val base = stage.label(isArabic)
        return if (detail.isBlank()) base else "$base · $detail"
    }
}

@Immutable
data class EvidenceItem(
    val sourceIndex: Int,
    val title: String,
    val url: String,
    val siteName: String,
    val publishedDate: String?,
    val retrievedAtMillis: Long,
    val keyPoints: List<String>,
    val excerpt: String,
    val yearHint: Int? = null
)

@Immutable
data class SourceComparisonNote(
    val kind: ComparisonNoteKind,
    val message: String,
    val sourceIndices: List<Int> = emptyList()
)

enum class ComparisonNoteKind {
    CONFLICTING_FIGURES,
    OUTDATED_SOURCE,
    LIMITED_EVIDENCE,
    MULTI_SOURCE_AGREEMENT
}

@Immutable
data class ResearchResult(
    val topic: String,
    val depth: ResearchDepth,
    val queriesUsed: List<String>,
    val sources: List<WebSource>,
    val evidence: List<EvidenceItem>,
    val comparisonNotes: List<SourceComparisonNote>,
    val providerFailures: List<String>,
    val hasSufficientEvidence: Boolean,
    val durationMs: Long
)
