package com.example.browser.search

import java.net.URI
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/** High-level intent classification used to tune multi-provider routing and recency ranking. */
enum class SearchIntentKind(val label: String) {
    REAL_TIME("real_time"),
    RECENT_NEWS("recent_news"),
    GENERAL_RESEARCH("general_research"),
    TECHNICAL_DOCS("technical_docs"),
    ACADEMIC_RESEARCH("academic_research"),
    LOCAL_SEARCH("local_search"),
    CONVERSATIONAL("conversational")
}

/** Source reliability category attached to retrieved results so the AI distinguishes official/news/reference sources. */
enum class SourceReliability(val label: String, val scoreBonus: Int) {
    OFFICIAL("official", 10),
    HIGH_AUTHORITY("high_authority", 8),
    MAJOR_NEWS("major_news", 6),
    REFERENCE("reference", 6),
    GENERAL("general", 1),
    LOW_SIGNAL("low_signal", -10)
}

/**
 * Classifies queries, parses RFC-1123/ISO publication dates, and scores source reliability
 * without relying on hardcoded mock results or blocking conversational turns.
 */
object SearchClassifier {

    private val localRegex = Regex(
        """\b(near me|closest\s+(?:\w+\s+){0,3}to me|nearest\s+(?:\w+\s+){0,3}to me|closest to me|nearest|around me|around my location|how far am i|directions to|nearby)\b|(قريب مني|أقرب|اقرب|حولي|موقعي|الاتجاهات إلى|كم يبعد)""",
        RegexOption.IGNORE_CASE
    )
    private val academicRegex = Regex(
        """\b(arxiv|paper|research paper|study|journal|peer[- ]reviewed|scientific discovery|theorem|clinical trial|preprint|publication|doi)\b|(دراسة علمية|بحث علمي|ورقة بحثية|مجلة علمية|اكتشاف علمي|أبحاث)""",
        RegexOption.IGNORE_CASE
    )
    private val techDocsRegex = Regex(
        """\b(documentation|docs|api reference|sdk|release notes|changelog|github|compiler|kotlin|compose|android studio|python|react|next\.?js|version|deprecated|migration guide|hacker news)\b|(توثيق|ملاحظات الإصدار|إصدار جديد|برمجة|تحديث تقني)""",
        RegexOption.IGNORE_CASE
    )
    private val recentNewsRegex = Regex(
        """\b(latest|today|yesterday|this week|this month|couple days ago|just announced|breaking|news|trailer|screenplay|test screening|release date|box office|rumor|confirmed|update|score|match|price|stock)\b|(اليوم|أمس|الأسبوع|أحدث|آخر الأخبار|أخبار|اخبار|قبل أيام|تم الإعلان|عرض تجريبي|إعلان|موعد الإصدار|سعر|نتيجة مباراة|تحديثات)""",
        RegexOption.IGNORE_CASE
    )
    private val realTimeRegex = Regex(
        """\b(right now|live|current weather|currently|at the moment|tonight|live score|exchange rate)\b|(الآن|حالياً|مباشر|الليلة|الطقس الآن|سعر الصرف)""",
        RegexOption.IGNORE_CASE
    )
    private val conversationalRegex = Regex(
        """^(hi|hello|hey|thanks|thank you|ok|okay|good morning|good night|مرحبا|مرحباً|أهلا|أهلاً|شكرا|شكراً|تمام)[!.,؟?\s]*$""",
        RegexOption.IGNORE_CASE
    )
    private val researchRegex = Regex(
        """\b(who is|what is|explain|history of|compare|difference between|overview|how does|why did|guide|about)\b|(من هو|من هي|ما هو|ما هي|اشرح|تاريخ|قارن|الفرق بين|كيف|لماذا|عن)""",
        RegexOption.IGNORE_CASE
    )

    private val officialDomains = listOf(
        ".gov", ".edu", "who.int", "un.org", "nasa.gov", "europa.eu",
        "developer.android.com", "kotlinlang.org", "w3.org", "ietf.org",
        "marvel.com", "disney.com", "apple.com", "microsoft.com", "cloud.google.com",
        "developers.google.com", "github.com", "docs.", "arxiv.org", "nature.com", "science.org"
    )
    private val majorNewsDomains = listOf(
        "reuters", "apnews", "bbc.", "variety", "hollywoodreporter", "deadline",
        "theverge", "techcrunch", "arstechnica", "nytimes", "theguardian",
        "washingtonpost", "bloomberg", "cnbc", "ign", "yahoo", "aljazeera",
        "alarabiya", "skynews", "motionpictures.org", "forbes", "wired", "engadget", "cnn"
    )
    private val lowSignalDomains = listOf(
        "pinterest.", "quora.com", "facebook.com", "instagram.com", "tiktok.com", "x.com/i/"
    )

    fun classify(rawQuery: String): SearchIntentKind {
        val q = rawQuery.trim()
        if (q.isEmpty() || conversationalRegex.matches(q)) return SearchIntentKind.CONVERSATIONAL
        return when {
            localRegex.containsMatchIn(q) -> SearchIntentKind.LOCAL_SEARCH
            realTimeRegex.containsMatchIn(q) -> SearchIntentKind.REAL_TIME
            academicRegex.containsMatchIn(q) -> SearchIntentKind.ACADEMIC_RESEARCH
            techDocsRegex.containsMatchIn(q) -> SearchIntentKind.TECHNICAL_DOCS
            recentNewsRegex.containsMatchIn(q) -> SearchIntentKind.RECENT_NEWS
            researchRegex.containsMatchIn(q) || q.split(Regex("\\s+")).size >= 3 -> SearchIntentKind.GENERAL_RESEARCH
            else -> SearchIntentKind.GENERAL_RESEARCH
        }
    }

    fun isTimeSensitive(intent: SearchIntentKind): Boolean =
        intent == SearchIntentKind.REAL_TIME ||
            intent == SearchIntentKind.RECENT_NEWS ||
            intent == SearchIntentKind.TECHNICAL_DOCS ||
            intent == SearchIntentKind.ACADEMIC_RESEARCH

    fun assessReliability(url: String, siteName: String, providerName: String): SourceReliability {
        val host = runCatching { URI(url).host.orEmpty() }.getOrDefault("").lowercase(Locale.ROOT)
        val site = siteName.lowercase(Locale.ROOT)
        val combined = "$host $site ${url.lowercase(Locale.ROOT)}"
        return when {
            lowSignalDomains.any { combined.contains(it) } -> SourceReliability.LOW_SIGNAL
            providerName.equals("arXiv", ignoreCase = true) || host.endsWith("arxiv.org") -> SourceReliability.HIGH_AUTHORITY
            officialDomains.any { host.contains(it) || site.contains(it) } -> SourceReliability.OFFICIAL
            providerName.equals("Wikipedia", ignoreCase = true) || host.contains("wikipedia.org") -> SourceReliability.REFERENCE
            majorNewsDomains.any { combined.contains(it) } -> SourceReliability.MAJOR_NEWS
            providerName.equals("RSS", ignoreCase = true) -> SourceReliability.MAJOR_NEWS
            providerName.equals("HackerNews", ignoreCase = true) -> SourceReliability.REFERENCE
            else -> SourceReliability.GENERAL
        }
    }

    /** Parses common RSS RFC-1123 and ISO-8601 date strings into UTC epoch millis; returns null when invalid. */
    fun parseDateEpochMillis(rawDate: String?): Long? {
        val text = rawDate?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val patterns = listOf(
            "EEE, dd MMM yyyy HH:mm:ss Z",
            "EEE, dd MMM yyyy HH:mm:ss z",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd"
        )
        for (pattern in patterns) {
            val parsed = runCatching {
                SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                    isLenient = false
                }.parse(text)?.time
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }
}
