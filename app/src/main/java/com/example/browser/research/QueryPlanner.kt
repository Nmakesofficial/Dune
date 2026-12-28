package com.example.browser.research

import com.example.browser.models.ResearchDepth
import com.example.data.AiWebBrowserService
import java.util.Calendar
import java.util.Locale

data class SearchPlan(
    val originalTopic: String,
    val isArabic: Boolean,
    val depth: ResearchDepth,
    val queries: List<String>,
    val timeSensitive: Boolean
)

/**
 * Understands a user question (English or Arabic) and plans diverse public search queries
 * bounded by [ResearchDepth].
 */
object QueryPlanner {

    private val timeSensitiveRegex = Regex(
        """\b(latest|today|recent|new|news|current|update|updates|release|now|this\s+week|this\s+month|this\s+year|202\d)\b|(اليوم|أحدث|الأخيرة|جديد|أخبار|اخبار|الآن|حالياً|هذا\s+العام|تحديثات|إصدار)""",
        RegexOption.IGNORE_CASE
    )

    private val fillerPrefixRegex = Regex(
        """^(?:please\s+|can\s+you\s+|could\s+you\s+|search\s+(?:the\s+web\s+|online\s+)?for\s+|look\s+up\s+|research\s+|tell\s+me\s+about\s+|find\s+(?:out\s+)?|من\s+فضلك\s+|ابحث\s+عن\s+|أخبرني\s+عن\s+)""",
        RegexOption.IGNORE_CASE
    )

    fun plan(
        rawTopic: String,
        depth: ResearchDepth,
        isArabicHint: Boolean? = null,
        currentYear: Int = Calendar.getInstance().get(Calendar.YEAR)
    ): SearchPlan {
        val cleanedBase = AiWebBrowserService.cleanSearchQuery(rawTopic)
            .replace(fillerPrefixRegex, "")
            .trim()
            .trim('?', '؟', '.', '!')
            .ifBlank { rawTopic.trim() }

        val isArabic = isArabicHint ?: containsArabic(cleanedBase)
        val timeSensitive = timeSensitiveRegex.containsMatchIn(cleanedBase)
        val hasYear = Regex("""\b20\d{2}\b""").containsMatchIn(cleanedBase)

        val candidates = linkedSetOf<String>()
        if (cleanedBase.isNotBlank()) {
            candidates.add(cleanedBase)
        }

        if (depth.maxQueries >= 2 && cleanedBase.isNotBlank()) {
            val alt = when {
                timeSensitive && !hasYear -> "$cleanedBase $currentYear"
                isArabic -> "$cleanedBase معلومات حديثة"
                else -> "$cleanedBase overview official"
            }
            candidates.add(alt)
        }

        if (depth.maxQueries >= 3 && cleanedBase.isNotBlank()) {
            val keywords = extractKeyTerms(cleanedBase, isArabic)
            if (keywords.isNotBlank() && !keywords.equals(cleanedBase, ignoreCase = true)) {
                val extra = if (isArabic) "$keywords أحدث تطورات" else "$keywords latest developments"
                candidates.add(extra)
            } else if (!hasYear) {
                candidates.add("$cleanedBase $currentYear")
            }
        }

        return SearchPlan(
            originalTopic = cleanedBase,
            isArabic = isArabic,
            depth = depth,
            queries = candidates.take(depth.maxQueries),
            timeSensitive = timeSensitive
        )
    }

    private fun extractKeyTerms(text: String, isArabic: Boolean): String {
        val stopWordsEn = setOf(
            "the", "and", "for", "with", "about", "what", "are", "is", "how", "why", "who",
            "when", "where", "from", "that", "this", "into", "over", "tell", "give", "some"
        )
        val stopWordsAr = setOf("في", "من", "على", "عن", "إلى", "ما", "هي", "هو", "هل", "كيف", "لماذا", "أين")
        val stops = if (isArabic) stopWordsAr else stopWordsEn
        return text.split(Regex("\\s+"))
            .map { it.trim(',', '.', ';', ':', '?', '؟', '"', '\'') }
            .filter { it.length >= 3 && it.lowercase(Locale.ROOT) !in stops }
            .take(5)
            .joinToString(" ")
    }

    private fun containsArabic(text: String): Boolean =
        text.any { it in '\u0600'..'\u06FF' || it in '\u0750'..'\u077F' || it in '\u08A0'..'\u08FF' }
}
