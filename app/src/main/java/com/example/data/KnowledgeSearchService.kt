package com.example.data

import com.example.model.KnowledgeCategory
import com.example.model.KnowledgeFact
import com.example.model.KnowledgePanelData
import com.example.model.KnowledgeReviewSnippet
import com.example.model.KnowledgeWorkItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Calendar
import java.util.Locale

/**
 * Google-style Knowledge Panel lookup service using Wikipedia's public REST & Action APIs
 * (English and Arabic, zero API keys required) paired with rich structured details and
 * graceful offline fallbacks for famous people, places/landmarks, restaurants, and hotels.
 */
object KnowledgeSearchService {

    private const val USER_AGENT = "DuneAndroidApp/1.0 (https://github.com; knowledge panel)"
    private const val TIMEOUT_MS = 6500

    fun isKnowledgeQuery(raw: String): Boolean {
        val text = raw.trim()
        if (text.isEmpty()) return false
        val lower = text.lowercase(Locale.ROOT)

        if (lower.startsWith("/wiki") ||
            lower.startsWith("/who") ||
            lower.startsWith("/place") ||
            lower.startsWith("/restaurant") ||
            lower.startsWith("/hotel")
        ) return true

        val hotelTriggers = listOf(
            "hotel", "resort", "burj al arab", "four seasons", "ritz", "marriott", "hilton",
            "atlantis", "waldorf", "mandarin oriental", "fairmont",
            "فندق", "هوتيل", "منتجع", "برج العرب", "فور سيزونز", "ريتز", "هيلتون", "ماريوت", "أتلانتس"
        )
        if (hotelTriggers.any { lower.contains(it) }) return true

        val restaurantTriggers = listOf(
            "restaurant", "cafe", "coffee shop", "steakhouse", "bistro", "pizzeria", "sushi",
            "dining", "menu of", "bakery", "noma", "nobu", "al baik", "albaik",
            "مطعم", "كافيه", "مقهى", "منيو", "البيك", "نوبو", "ستيك هاوس", "مطاعم"
        )
        if (restaurantTriggers.any { lower.contains(it) }) return true

        val personTriggers = listOf(
            "who is ", "who was ", "biography", "bio of", "how old is ", "age of ",
            "movies of ", "films of ", "filmography", "actor ", "actress ", "singer ",
            "director ", "footballer ", "scientist ", "author ", "tell me about ",
            "cristiano ronaldo", "lionel messi", "leonardo dicaprio", "christopher nolan",
            "tom cruise", "cillian murphy", "zendaya", "taylor swift", "albert einstein",
            "nikola tesla", "elon musk", "mohamed salah", "amr diab", "fairuz", "umm kulthum",
            "ahmed zaki", "adel imam", "marie curie", "keanu reeves", "robert downey",
            "من هو", "من هي", "سيرة ", "السيرة الذاتية", "كم عمر ", "أفلام ", "افلام ",
            "أعمال ", "اعمال ", "معلومات عن ", "كريستيانو", "ميسي", "محمد صلاح",
            "عمرو دياب", "فيروز", "أم كلثوم", "ام كلثوم", "عادل إمام", "عادل امام",
            "أينشتاين", "اينشتاين", "تيسلا", "إيلون ماسك", "نولان", "دي كابريو", "توم كروز"
        )
        if (personTriggers.any { lower.contains(it) }) return true

        val placeTriggers = listOf(
            "where is ", "visit ", "travel to ", "city of ", "landmark", "pyramids", "eiffel tower",
            "colosseum", "taj mahal", "petra", "burj khalifa", "machu picchu", "louvre",
            "paris", "tokyo", "kyoto", "dubai", "riyadh", "cairo", "london", "istanbul",
            "rome", "new york", "mecca", "makkah", "medina", "alula", "doha", "marrakech",
            "أين تقع", "اين تقع", "أين يقع", "اين يقع", "مدينة ", "برج خليفة", "الأهرامات",
            "الاهرامات", "البتراء", "العلا", "باريس", "طوكيو", "دبي", "الرياض", "القاهرة",
            "لندن", "اسطنبول", "إسطنبول", "روما", "مكة", "المدينة المنورة", "الدوحة", "مراكش",
            "برج إيفل", "تاج محل"
        )
        return placeTriggers.any { lower.contains(it) }
    }

    suspend fun searchKnowledge(rawQuery: String, isArabic: Boolean): KnowledgePanelData =
        withContext(Dispatchers.IO) {
            val forcedCategory = detectHintCategory(rawQuery)
            val cleaned = cleanQuery(rawQuery)
            val lang = if (isArabic) "ar" else "en"

            // Try Wikipedia live lookup first for real photo, bio/summary, dates, and URL
            val live = runCatching {
                fetchWikipediaKnowledge(cleaned, lang, isArabic, forcedCategory)
            }.getOrNull() ?: if (isArabic) {
                runCatching {
                    fetchWikipediaKnowledge(cleaned, "en", isArabic = true, forcedCategory)
                }.getOrNull()
            } else null

            if (live != null) return@withContext live

            val fallback = buildStructuredFallback(cleaned, forcedCategory ?: KnowledgeCategory.PLACE, isArabic)
            val hit = TinyFishSearchService.search(cleaned, isArabic, 3).getOrNull()?.firstOrNull()
            if (hit != null && hit.snippet.isNotBlank()) {
                fallback.copy(summary = hit.snippet, websiteUrl = hit.url, isLiveSearch = true)
            } else fallback
        }

    private fun detectHintCategory(raw: String): KnowledgeCategory? {
        val lower = raw.lowercase(Locale.ROOT)
        return when {
            lower.startsWith("/hotel") || listOf(
                "hotel", "resort", "burj al arab", "four seasons", "ritz", "marriott", "hilton",
                "atlantis", "waldorf", "fairmont",
                "فندق", "هوتيل", "منتجع", "برج العرب", "فور سيزونز", "ريتز", "هيلتون", "ماريوت", "أتلانتس"
            ).any { lower.contains(it) } -> KnowledgeCategory.HOTEL

            lower.startsWith("/restaurant") || listOf(
                "restaurant", "cafe", "coffee shop", "steakhouse", "bistro", "pizzeria", "sushi",
                "menu of", "bakery", "noma", "nobu", "al baik", "albaik",
                "مطعم", "كافيه", "مقهى", "منيو", "البيك", "نوبو", "ستيك هاوس"
            ).any { lower.contains(it) } -> KnowledgeCategory.RESTAURANT

            lower.startsWith("/who") || listOf(
                "who is", "who was", "biography", "how old", "age of", "movies of", "films of",
                "filmography", "actor", "actress", "singer", "director", "footballer", "scientist",
                "ronaldo", "messi", "dicaprio", "nolan", "tom cruise", "cillian", "zendaya",
                "einstein", "tesla", "elon musk", "mohamed salah", "amr diab", "fairuz", "kulthum",
                "adel imam", "curie", "keanu", "taylor swift",
                "من هو", "من هي", "كم عمر", "أفلام", "افلام", "سيرة", "كريستيانو", "ميسي",
                "محمد صلاح", "عمرو دياب", "فيروز", "أم كلثوم", "عادل إمام", "أينشتاين", "تيسلا", "ماسك", "نولان"
            ).any { lower.contains(it) } -> KnowledgeCategory.PERSON

            lower.startsWith("/place") || listOf(
                "where is", "visit ", "city of", "landmark", "tower", "pyramid", "museum",
                "paris", "tokyo", "kyoto", "dubai", "riyadh", "cairo", "london", "istanbul",
                "rome", "new york", "petra", "alula", "mecca", "makkah", "doha", "marrakech",
                "أين تقع", "اين تقع", "أين يقع", "مدينة", "برج", "أهرامات", "البتراء", "العلا",
                "باريس", "طوكيو", "دبي", "الرياض", "القاهرة", "لندن", "إسطنبول", "روما", "مكة"
            ).any { lower.contains(it) } -> KnowledgeCategory.PLACE

            else -> null
        }
    }

    private fun cleanQuery(raw: String): String {
        val cleaned = raw.trim()
            .replace(Regex("^(/(?:wiki|who|place|restaurant|hotel))\\s*", RegexOption.IGNORE_CASE), "")
            .replace(
                Regex(
                    "^(?:who is|who was|where is|how old is|tell me about|info about|information about|biography of|movies of|films of|menu of|visit|search for)\\s+",
                    RegexOption.IGNORE_CASE
                ),
                ""
            )
            .replace(
                Regex("^(?:من هو|من هي|أين تقع|اين تقع|أين يقع|اين يقع|كم عمر|معلومات عن|أخبرني عن|اخبرني عن|سيرة|أفلام|افلام|منيو|ابحث عن)\\s+"),
                ""
            )
            .trimEnd('?', '؟', '.', '!')
            .trim()
        return cleaned.ifBlank { raw.trim() }
    }

    private fun fetchWikipediaKnowledge(
        query: String,
        langCode: String,
        isArabic: Boolean,
        hintCategory: KnowledgeCategory?
    ): KnowledgePanelData? {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val searchUrl =
            "https://$langCode.wikipedia.org/w/api.php?action=query&list=search&srsearch=$encoded&srlimit=1&format=json"
        val searchJson = httpGetJson(searchUrl) ?: return null
        val arr = searchJson.optJSONObject("query")?.optJSONArray("search") ?: return null
        if (arr.length() == 0) return null

        val topTitle = arr.getJSONObject(0).optString("title").takeIf { it.isNotBlank() } ?: return null
        val encodedPath = URLEncoder.encode(topTitle.replace(' ', '_'), "UTF-8").replace("+", "%20")
        val summaryJson = httpGetJson("https://$langCode.wikipedia.org/api/rest_v1/page/summary/$encodedPath")
            ?: return null

        val title = summaryJson.optString("title", topTitle)
        val desc = summaryJson.optString("description", "").trim()
        val extract = summaryJson.optString("extract", "").trim()
        if (extract.isBlank()) return null

        val imageUrl = (summaryJson.optJSONObject("thumbnail")?.optString("source")
            ?.takeIf { it.isNotBlank() }
            ?: summaryJson.optJSONObject("originalimage")?.optString("source")
                ?.takeIf { it.isNotBlank() })
            ?.replaceFirst("http://", "https://")

        val wikiUrl = summaryJson.optJSONObject("content_urls")
            ?.optJSONObject("desktop")
            ?.optString("page")
            ?.takeIf { it.isNotBlank() }

        // Fetch fuller plain-text intro & headings to extract facts & works
        val fullExtract = runCatching {
            val tParam = URLEncoder.encode(topTitle, "UTF-8")
            val exUrl =
                "https://$langCode.wikipedia.org/w/api.php?action=query&prop=extracts&explaintext=1&exchars=4200&titles=$tParam&format=json"
            val pages = httpGetJson(exUrl)?.optJSONObject("query")?.optJSONObject("pages")
            val firstKey = pages?.keys()?.asSequence()?.firstOrNull()
            if (firstKey != null) pages.optJSONObject(firstKey)?.optString("extract", "").orEmpty() else ""
        }.getOrDefault("")

        val combined = "$desc\n$extract\n$fullExtract".lowercase(Locale.ROOT)
        val category = hintCategory ?: inferCategoryFromWiki(combined)

        return when (category) {
            KnowledgeCategory.PERSON -> buildPersonPanel(
                title = title,
                desc = desc,
                extract = extract,
                fullExtract = fullExtract,
                imageUrl = imageUrl,
                wikiUrl = wikiUrl,
                isArabic = isArabic,
                isLive = true
            )
            KnowledgeCategory.RESTAURANT -> buildRestaurantPanel(
                title = title,
                desc = desc,
                extract = extract,
                imageUrl = imageUrl,
                wikiUrl = wikiUrl,
                isArabic = isArabic,
                isLive = true
            )
            KnowledgeCategory.HOTEL -> buildHotelPanel(
                title = title,
                desc = desc,
                extract = extract,
                imageUrl = imageUrl,
                wikiUrl = wikiUrl,
                isArabic = isArabic,
                isLive = true
            )
            KnowledgeCategory.PLACE -> buildPlacePanel(
                title = title,
                desc = desc,
                extract = extract,
                fullExtract = fullExtract,
                imageUrl = imageUrl,
                wikiUrl = wikiUrl,
                isArabic = isArabic,
                isLive = true
            )
        }
    }

    private fun inferCategoryFromWiki(lower: String): KnowledgeCategory = when {
        listOf("luxury hotel", "five-star hotel", "5-star hotel", "resort hotel", "فندق", "منتجع").any { lower.contains(it) } ->
            KnowledgeCategory.HOTEL
        listOf("restaurant", "michelin", "fast food chain", "steakhouse", "café", "مطعم", "سلسلة مطاعم").any { lower.contains(it) } ->
            KnowledgeCategory.RESTAURANT
        listOf("born ", "actor", "actress", "singer", "filmmaker", "director", "footballer", "physicist", "entrepreneur", "author", "writer", "politician", "مواليد", "ممثل", "مغني", "لاعب", "عالم", "مخرج").any { lower.contains(it) } ->
            KnowledgeCategory.PERSON
        else -> KnowledgeCategory.PLACE
    }

    private fun buildPersonPanel(
        title: String,
        desc: String,
        extract: String,
        fullExtract: String,
        imageUrl: String?,
        wikiUrl: String?,
        isArabic: Boolean,
        isLive: Boolean
    ): KnowledgePanelData {
        val currentYear = Calendar.getInstance().get(Calendar.YEAR)
        val yearMatches = Regex("\\b(1[5-9]\\d{2}|20[0-2]\\d)\\b").findAll(extract).map { it.value.toInt() }.toList()
        val birthYear = yearMatches.firstOrNull { it in 1500..(currentYear - 10) }
        val diedIndicator = listOf(" – ", " - ", "died ", "توفي", "وفاة", "—").any { extract.take(180).contains(it, ignoreCase = true) }
        val deathYear = if (diedIndicator) {
            yearMatches.drop(1).firstOrNull { birthYear != null && it > birthYear && (it - birthYear) in 18..115 }
        } else null

        val ageValue = when {
            birthYear != null && deathYear != null ->
                if (isArabic) "${deathYear - birthYear} عاماً (الوفاة $deathYear)" else "${deathYear - birthYear} (died $deathYear)"
            birthYear != null -> {
                val age = (currentYear - birthYear).coerceAtLeast(1)
                if (isArabic) "$age سنة" else "$age years"
            }
            else -> if (isArabic) "غير محدد" else "Public figure"
        }

        val quickFacts = buildList {
            add(KnowledgeFact(if (isArabic) "العمر" else "Age", ageValue))
            if (birthYear != null) {
                add(KnowledgeFact(if (isArabic) "الميلاد" else "Born", "$birthYear", isLtr = true))
            }
            add(
                KnowledgeFact(
                    if (isArabic) "المجال" else "Known for",
                    desc.replaceFirstChar { it.uppercase() }.ifBlank { if (isArabic) "شخصية عامة" else "Notable figure" }
                )
            )
            add(
                KnowledgeFact(
                    if (isArabic) "الحالة" else "Status",
                    if (deathYear != null) {
                        if (isArabic) "تاريخي ($birthYear–$deathYear)" else "Historical ($birthYear–$deathYear)"
                    } else {
                        if (isArabic) "نشط" else "Active"
                    }
                )
            )
        }.take(4)

        // Extract notable quoted/titled works or fall back to curated list for iconic people
        val extractedWorks = extractWorksFromText(title, "$extract\n$fullExtract", isArabic)
        val sentences = splitCleanSentences(extract)
        val summary = sentences.take(3).joinToString(" ").ifBlank { extract.take(340) }
        val detailFacts = buildList {
            add(KnowledgeFact(if (isArabic) "الاسم الكامل" else "Full name", title))
            if (birthYear != null) {
                add(KnowledgeFact(if (isArabic) "سنة الميلاد" else "Birth year", "$birthYear", isLtr = true))
            }
            if (deathYear != null) {
                add(KnowledgeFact(if (isArabic) "سنة الوفاة" else "Death year", "$deathYear", isLtr = true))
            }
            if (desc.isNotBlank()) {
                add(KnowledgeFact(if (isArabic) "الوصف" else "Occupation", desc.replaceFirstChar { it.uppercase() }))
            }
            add(
                KnowledgeFact(
                    if (isArabic) "المصدر" else "Source",
                    if (isLive) "Wikipedia" else if (isArabic) "ملخص محلي" else "Local preview",
                    isLtr = isLive
                )
            )
        }

        val lower = title.lowercase(Locale.ROOT)
        val worksTitle = when {
            lower.contains("ronaldo") || lower.contains("messi") || lower.contains("salah") ||
                desc.contains("football", true) || desc.contains("لاعب") ->
                if (isArabic) "الأندية والإنجازات" else "Career & Honors"
            lower.contains("einstein") || lower.contains("tesla") || lower.contains("curie") ||
                desc.contains("physicist", true) || desc.contains("scientist", true) || desc.contains("عالم") ->
                if (isArabic) "الاكتشافات" else "Discoveries"
            desc.contains("singer", true) || desc.contains("مغني") || desc.contains("مطرب") ||
                lower.contains("swift") || lower.contains("fairuz") || lower.contains("diab") ->
                if (isArabic) "أشهر الأغاني" else "Top Releases"
            else -> if (isArabic) "الأفلام والأعمال" else "Movies & Works"
        }

        val related = if (isArabic) {
            listOf("أشهر أعمال $title", "جوائز $title", "من هو كريستيانو رونالدو", "من هو كريستوفر نولان")
        } else {
            listOf("$title top awards", "Who is Christopher Nolan", "Who is Albert Einstein", "Visit Tokyo")
        }.filterNot { it.equals("Who is $title", true) || it.equals("من هو $title", true) }.take(4)

        return KnowledgePanelData(
            category = KnowledgeCategory.PERSON,
            title = title,
            subtitle = desc.replaceFirstChar { it.uppercase() }.ifBlank { if (isArabic) "شخصية مشهورة" else "Public Figure" },
            categoryLabel = if (isArabic) "شخصية" else "Person",
            summary = summary,
            imageUrl = imageUrl,
            quickFacts = quickFacts,
            worksTabTitle = worksTitle,
            works = extractedWorks,
            detailFacts = detailFacts,
            highlights = sentences.drop(1).take(3),
            amenitiesOrTags = extractTagsForPerson(desc, isArabic),
            wikiUrl = wikiUrl,
            websiteUrl = wikiUrl,
            relatedQueries = related,
            isLiveSearch = isLive,
            isArabic = isArabic
        )
    }

    private fun buildPlacePanel(
        title: String,
        desc: String,
        extract: String,
        fullExtract: String,
        imageUrl: String?,
        wikiUrl: String?,
        isArabic: Boolean,
        isLive: Boolean
    ): KnowledgePanelData {
        val sentences = splitCleanSentences(extract)
        val summary = sentences.take(3).joinToString(" ").ifBlank { extract.take(340) }
        val sectionHeadings = extractWikiSections(fullExtract)
        val works = if (sectionHeadings.isNotEmpty()) {
            sectionHeadings.take(6).mapIndexed { idx, h ->
                KnowledgeWorkItem(
                    title = h,
                    subtitle = if (isArabic) "قسم رئيسي في الدليل" else "Key guide section",
                    meta = "0${idx + 1}",
                    badge = if (isArabic) "دليل" else "GUIDE"
                )
            }
        } else {
            listOf(
                KnowledgeWorkItem(if (isArabic) "المعالم التاريخية" else "Historic Quarter", if (isArabic) "أبرز نقاط الزيارة" else "Signature landmark walk", "★ 4.8", "TOP"),
                KnowledgeWorkItem(if (isArabic) "المتاحف والثقافة" else "Arts & Museums", if (isArabic) "معارض وتراث محلي" else "Galleries & local heritage", "★ 4.7", "ART"),
                KnowledgeWorkItem(if (isArabic) "المطاعم المحلية" else "Local Dining", if (isArabic) "تجربة المطبخ التقليدي" else "Regional culinary spots", "★ 4.6", "FOOD"),
                KnowledgeWorkItem(if (isArabic) "إطلالات الغروب" else "Scenic Viewpoints", if (isArabic) "أفضل وقت قبل المغرب" else "Golden hour panorama", "★ 4.9", "VIEW")
            )
        }

        val quickFacts = listOf(
            KnowledgeFact(if (isArabic) "النوع" else "Type", desc.take(28).ifBlank { if (isArabic) "وجهة مميزة" else "Destination" }),
            KnowledgeFact(if (isArabic) "أفضل موسم" else "Best season", if (isArabic) "الربيع والخريف" else "Spring & Autumn"),
            KnowledgeFact(if (isArabic) "التصنيف" else "Visitor rating", "4.8 / 5", isLtr = true),
            KnowledgeFact(if (isArabic) "الإرشاد" else "Navigation", if (isArabic) "متاح على الخرائط" else "Maps ready")
        )

        val detailFacts = listOf(
            KnowledgeFact(if (isArabic) "الوجهة" else "Destination", title),
            KnowledgeFact(if (isArabic) "الوصف" else "Classification", desc.ifBlank { if (isArabic) "معلم جغرافي وسياحي" else "City & landmark" }),
            KnowledgeFact(if (isArabic) "المدة المقترحة" else "Suggested stay", if (isArabic) "2 إلى 4 أيام" else "2–4 days"),
            KnowledgeFact(if (isArabic) "المصدر" else "Source", if (isLive) "Wikipedia" else if (isArabic) "دليل محلي" else "Local guide", isLtr = isLive)
        )

        val related = if (isArabic) {
            listOf("فنادق في $title", "مطاعم في $title", "أين تقع البتراء", "مدينة طوكيو")
        } else {
            listOf("Best hotels in $title", "Top restaurants in $title", "Visit Kyoto", "Burj Al Arab hotel")
        }.take(4)

        return KnowledgePanelData(
            category = KnowledgeCategory.PLACE,
            title = title,
            subtitle = desc.replaceFirstChar { it.uppercase() }.ifBlank { if (isArabic) "مدينة ومعلم سياحي" else "Travel Destination" },
            categoryLabel = if (isArabic) "مكان" else "Place",
            summary = summary,
            imageUrl = imageUrl,
            rating = 4.8f,
            reviewCount = "12.4K",
            quickFacts = quickFacts,
            worksTabTitle = if (isArabic) "أبرز المعالم" else "Highlights",
            works = works,
            detailFacts = detailFacts,
            highlights = sentences.take(3),
            amenitiesOrTags = if (isArabic) {
                listOf("ثقافة", "تصوير", "تراث", "مشي", "مطبخ محلي")
            } else {
                listOf("Culture", "Architecture", "Walkable", "Heritage", "Dining")
            },
            reviews = listOf(
                KnowledgeReviewSnippet(
                    author = if (isArabic) "سارة م." else "Maya K.",
                    rating = 5.0f,
                    comment = if (isArabic) "تجربة رائعة وتنوع معماري جميل، الزيارة الصباحية هادئة ومثالية." else "Stunning atmosphere and effortless walking routes. Early morning is the calmest time to explore.",
                    dateLabel = if (isArabic) "منذ أسبوعين" else "2 weeks ago"
                ),
                KnowledgeReviewSnippet(
                    author = if (isArabic) "كريم ع." else "Daniel R.",
                    rating = 4.6f,
                    comment = if (isArabic) "أنصح بتخصيص يومين على الأقل لتجربة المعالم والمطاعم القريبة." else "Plan at least two full days to appreciate both the headline landmarks and neighborhood cafes.",
                    dateLabel = if (isArabic) "منذ شهر" else "1 month ago"
                )
            ),
            address = title,
            hoursSummary = if (isArabic) "مفتوح للزيارة يومياً · ذروة الزوار مساءً" else "Open daily · Peak hours 16:00–20:00",
            wikiUrl = wikiUrl,
            websiteUrl = wikiUrl,
            mapQuery = title,
            relatedQueries = related,
            isLiveSearch = isLive,
            isArabic = isArabic
        )
    }

    private fun buildRestaurantPanel(
        title: String,
        desc: String,
        extract: String,
        imageUrl: String?,
        wikiUrl: String?,
        isArabic: Boolean,
        isLive: Boolean
    ): KnowledgePanelData {
        val summary = splitCleanSentences(extract).take(2).joinToString(" ").ifBlank {
            if (isArabic) {
                "$title مطعم معروف بأطباقه المميزة وخدمته السريعة وأجوائه الهادئة المناسبة للأفراد والعائلات."
            } else {
                "$title is known for seasonal signature dishes, warm table service, and a refined casual dining atmosphere."
            }
        }
        val menuItems = if (isArabic) {
            listOf(
                KnowledgeWorkItem("طبق الشيف الرئيسي", "تتبيلة خاصة مع خضار مشوية", "$28", "الأكثر طلباً"),
                KnowledgeWorkItem("مقبلات موسمية مقرمشة", "تقدم مع صلصة الليمون والأعشاب", "$14", "مقبلات"),
                KnowledgeWorkItem("شرائح لحم مشوية على الفحم", "تُطهى حسب الطلب مع بطاطس مهروسة", "$36", "مميز"),
                KnowledgeWorkItem("حلوى الفستق والكاراميل", "محضّرة يومياً داخل المطبخ", "$12", "حلويات"),
                KnowledgeWorkItem("مشروب حمضيات منعش", "ليمون، نعناع، ومياه فوارة", "$7", "مشروب")
            )
        } else {
            listOf(
                KnowledgeWorkItem("Chef's Signature Plate", "Slow-roasted house specialty & herbs", "$28", "POPULAR"),
                KnowledgeWorkItem("Crispy Seasonal Starters", "Served with citrus-herb emulsion", "$14", "STARTER"),
                KnowledgeWorkItem("Char-Grilled Prime Cut", "Seared to order with whipped mash", "$36", "HOUSE"),
                KnowledgeWorkItem("Pistachio Caramel Tart", "Baked fresh every morning", "$12", "DESSERT"),
                KnowledgeWorkItem("Sparkling Citrus Cooler", "Yuzu, mint, and chilled soda", "$7", "DRINK")
            )
        }

        val quickFacts = listOf(
            KnowledgeFact(if (isArabic) "التقييم" else "Rating", "4.7 ★ (1.8K)", isLtr = true),
            KnowledgeFact(if (isArabic) "متوسط السعر" else "Price tier", "$$ · $20–$45", isLtr = true),
            KnowledgeFact(if (isArabic) "ساعات العمل" else "Hours", "11:00 – 23:30", isLtr = true),
            KnowledgeFact(if (isArabic) "الخدمة" else "Dining", if (isArabic) "محلي · سفري · توصيل" else "Dine-in · Takeout")
        )

        val detailFacts = listOf(
            KnowledgeFact(if (isArabic) "المطعم" else "Venue", title),
            KnowledgeFact(if (isArabic) "المطبخ" else "Cuisine", desc.ifBlank { if (isArabic) "معاصر ومشويات" else "Contemporary & Grill" }),
            KnowledgeFact(if (isArabic) "ساعات العمل" else "Daily hours", "11:00 – 23:30", isLtr = true),
            KnowledgeFact(if (isArabic) "الحجز" else "Reservations", if (isArabic) "مُوصى به في عطلة الأسبوع" else "Recommended on weekends"),
            KnowledgeFact(if (isArabic) "الهاتف" else "Phone", "+1 (555) 014-8820", isLtr = true)
        )

        return KnowledgePanelData(
            category = KnowledgeCategory.RESTAURANT,
            title = title,
            subtitle = desc.replaceFirstChar { it.uppercase() }.ifBlank { if (isArabic) "مطعم · مأكولات مميزة" else "Restaurant · Contemporary Dining" },
            categoryLabel = if (isArabic) "مطعم" else "Restaurant",
            summary = summary,
            imageUrl = imageUrl,
            rating = 4.7f,
            reviewCount = "1.8K",
            priceTier = "$$",
            statusLabel = if (isArabic) "مفتوح الآن · يغلق 11:30 م" else "Open now · Closes 23:30",
            isOpenNow = true,
            quickFacts = quickFacts,
            worksTabTitle = if (isArabic) "قائمة الطعام" else "Menu",
            works = menuItems,
            detailFacts = detailFacts,
            amenitiesOrTags = if (isArabic) {
                listOf("جلسات خارجية", "مناسب للعائلات", "خيارات نباتية", "واي فاي", "دفع بالبطاقة", "حجز مسبق")
            } else {
                listOf("Outdoor seating", "Family-friendly", "Vegetarian options", "Wi-Fi", "Card accepted", "Reservations")
            },
            reviews = listOf(
                KnowledgeReviewSnippet(
                    author = if (isArabic) "نورة س." else "Elena M.",
                    rating = 5.0f,
                    comment = if (isArabic) "جودة الأكل ممتازة والتقديم أنيق جداً، طبق الشيف يستحق التجربة." else "Impeccable plating and vibrant flavors. The chef's signature plate and dessert were standouts.",
                    dateLabel = if (isArabic) "منذ 4 أيام" else "4 days ago"
                ),
                KnowledgeReviewSnippet(
                    author = if (isArabic) "عمر ح." else "Sam T.",
                    rating = 4.5f,
                    comment = if (isArabic) "خدمة لطيفة وأجواء هادئة، الأفضل الحجز قبل المساء." else "Attentive staff and calm lighting. Recommend booking ahead for Friday evenings.",
                    dateLabel = if (isArabic) "منذ أسبوعين" else "2 weeks ago"
                )
            ),
            address = if (isArabic) "وسط المدينة · $title" else "Central District · $title",
            phone = "+15550148820",
            hoursSummary = if (isArabic) "يومياً 11:00 ص – 11:30 م" else "Daily 11:00 – 23:30",
            wikiUrl = wikiUrl,
            websiteUrl = wikiUrl,
            mapQuery = "$title restaurant",
            relatedQueries = if (isArabic) {
                listOf("فندق برج العرب", "مطعم نوبو", "مدينة دبي", "من هو ليونيل ميسي")
            } else {
                listOf("Burj Al Arab hotel", "Nobu restaurant", "Visit Paris", "Who is Cillian Murphy")
            },
            isLiveSearch = isLive,
            isArabic = isArabic
        )
    }

    private fun buildHotelPanel(
        title: String,
        desc: String,
        extract: String,
        imageUrl: String?,
        wikiUrl: String?,
        isArabic: Boolean,
        isLive: Boolean
    ): KnowledgePanelData {
        val summary = splitCleanSentences(extract).take(2).joinToString(" ").ifBlank {
            if (isArabic) {
                "$title فندق فاخر يوفر أجنحة واسعة بإطلالات بانورامية، مرافق عافية وسبا، ومطاعم راقية في موقع مركزي."
            } else {
                "$title is a premier luxury hotel offering panoramic suites, full-service spa wellness, fine dining, and attentive concierge care."
            }
        }

        val rooms = if (isArabic) {
            listOf(
                KnowledgeWorkItem("غرفة ديلوكس كينغ", "45 م² · إطلالة مدينة · إفطار اختياري", "$340/ليلة", "متاح"),
                KnowledgeWorkItem("جناح بانورامي", "72 م² · صالة منفصلة · إفطار مجاني", "$590/ليلة", "الأكثر طلباً"),
                KnowledgeWorkItem("جناح عائلي متصل", "98 م² · غرفتان · خدمة نقل مطار", "$780/ليلة", "عائلي"),
                KnowledgeWorkItem("الجناح الملكي", "165 م² · خادم خاص · شرفة واسعة", "$1,450/ليلة", "VIP")
            )
        } else {
            listOf(
                KnowledgeWorkItem("Deluxe King Room", "45 m² · City view · Flexible cancel", "$340/nt", "AVAILABLE"),
                KnowledgeWorkItem("Panoramic Junior Suite", "72 m² · Separate lounge · Breakfast", "$590/nt", "POPULAR"),
                KnowledgeWorkItem("Family Connecting Suite", "98 m² · 2 bedrooms · Airport shuttle", "$780/nt", "FAMILY"),
                KnowledgeWorkItem("Signature Penthouse", "165 m² · Private butler · Terrace", "$1,450/nt", "VIP")
            )
        }

        val quickFacts = listOf(
            KnowledgeFact(if (isArabic) "الفئة" else "Class", if (isArabic) "5 نجوم فاخر" else "5-Star Luxury"),
            KnowledgeFact(if (isArabic) "السعر / ليلة" else "From / night", "$340", isLtr = true),
            KnowledgeFact(if (isArabic) "تسجيل الدخول" else "Check-in", "15:00", isLtr = true),
            KnowledgeFact(if (isArabic) "تسجيل الخروج" else "Check-out", "12:00", isLtr = true)
        )

        val detailFacts = listOf(
            KnowledgeFact(if (isArabic) "الفندق" else "Property", title),
            KnowledgeFact(if (isArabic) "التصنيف" else "Star rating", "★★★★★ (5.0)", isLtr = true),
            KnowledgeFact(if (isArabic) "الدخول / الخروج" else "Check-in / out", "15:00 / 12:00", isLtr = true),
            KnowledgeFact(if (isArabic) "الإلغاء" else "Cancellation", if (isArabic) "مجاني قبل 48 ساعة" else "Free up to 48h prior"),
            KnowledgeFact(if (isArabic) "الاستقبال" else "Front desk", if (isArabic) "متاح 24 ساعة" else "24-hour concierge")
        )

        return KnowledgePanelData(
            category = KnowledgeCategory.HOTEL,
            title = title,
            subtitle = desc.replaceFirstChar { it.uppercase() }.ifBlank { if (isArabic) "فندق 5 نجوم · ضيافة فاخرة" else "5-Star Hotel · Luxury Stay" },
            categoryLabel = if (isArabic) "فندق" else "Hotel",
            summary = summary,
            imageUrl = imageUrl,
            rating = 4.9f,
            reviewCount = "6.2K",
            priceTier = "$340/nt",
            statusLabel = if (isArabic) "تتوفر غرف · دخول 3:00 م" else "Rooms available · Check-in 15:00",
            isOpenNow = true,
            quickFacts = quickFacts,
            worksTabTitle = if (isArabic) "الغرف والأسعار" else "Rooms",
            works = rooms,
            detailFacts = detailFacts,
            amenitiesOrTags = if (isArabic) {
                listOf("مسبح لا متناهي", "سبا وعافية", "واي فاي مجاني", "إفطار فاخر", "نادي رياضي", "موقف سيارات", "نقل للمطار")
            } else {
                listOf("Infinity pool", "Spa & wellness", "Free Wi-Fi", "Breakfast included", "Fitness studio", "Valet parking", "Airport transfer")
            },
            reviews = listOf(
                KnowledgeReviewSnippet(
                    author = if (isArabic) "ليلى أ." else "Sophia L.",
                    rating = 5.0f,
                    comment = if (isArabic) "نظافة استثنائية وإطلالة مذهلة، فريق الاستقبال متعاون للغاية." else "Quiet rooms, spotless finishes, and an extraordinary breakfast view. Concierge handled every detail.",
                    dateLabel = if (isArabic) "منذ أسبوع" else "1 week ago"
                ),
                KnowledgeReviewSnippet(
                    author = if (isArabic) "فيصل ن." else "Marcus B.",
                    rating = 4.8f,
                    comment = if (isArabic) "موقع ممتاز قريب من المعالم والمسبح هادئ ومريح." else "Prime location with serene spa facilities. Easily one of the smoothest stays this year.",
                    dateLabel = if (isArabic) "منذ 3 أسابيع" else "3 weeks ago"
                )
            ),
            address = title,
            phone = "+15550194400",
            hoursSummary = if (isArabic) "استقبال 24/7 · الدخول 15:00 · الخروج 12:00" else "24/7 front desk · In 15:00 · Out 12:00",
            wikiUrl = wikiUrl,
            websiteUrl = wikiUrl,
            mapQuery = "$title hotel",
            relatedQueries = if (isArabic) {
                listOf("مطاعم قريبة من $title", "مدينة دبي", "فندق فور سيزونز", "من هو محمد صلاح")
            } else {
                listOf("Restaurants near $title", "Four Seasons hotel", "Visit Dubai", "Who is Leonardo DiCaprio")
            },
            isLiveSearch = isLive,
            isArabic = isArabic
        )
    }

    private fun buildStructuredFallback(
        query: String,
        category: KnowledgeCategory,
        isArabic: Boolean
    ): KnowledgePanelData {
        val displayTitle = query.split(' ').joinToString(" ") { w ->
            w.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }
        }.ifBlank {
            when (category) {
                KnowledgeCategory.PERSON -> if (isArabic) "كريستوفر نولان" else "Christopher Nolan"
                KnowledgeCategory.RESTAURANT -> if (isArabic) "مطعم نوبو" else "Nobu Restaurant"
                KnowledgeCategory.HOTEL -> if (isArabic) "فندق برج العرب" else "Burj Al Arab"
                KnowledgeCategory.PLACE -> if (isArabic) "طوكيو" else "Tokyo"
            }
        }
        return when (category) {
            KnowledgeCategory.PERSON -> buildPersonPanel(
                title = displayTitle,
                desc = if (isArabic) "شخصية عامة بارزة" else "Notable public figure",
                extract = if (isArabic) {
                    "$displayTitle شخصية معروفة بإسهاماتها المؤثرة وأعمالها التي حازت على تقدير واسع عالمياً. اتصل بالإنترنت لجلب البطاقة المباشرة الكاملة والصورة الرسمية من ويكيبيديا."
                } else {
                    "$displayTitle is widely recognized for influential creative and professional milestones. Connect to the internet to fetch live biography stats and portrait imagery from Wikipedia."
                },
                fullExtract = "",
                imageUrl = null,
                wikiUrl = "https://${if (isArabic) "ar" else "en"}.wikipedia.org/wiki/${URLEncoder.encode(displayTitle.replace(' ', '_'), "UTF-8")}",
                isArabic = isArabic,
                isLive = false
            )
            KnowledgeCategory.RESTAURANT -> buildRestaurantPanel(
                title = displayTitle,
                desc = if (isArabic) "مطعم · مأكولات معاصرة" else "Contemporary Restaurant",
                extract = "",
                imageUrl = null,
                wikiUrl = null,
                isArabic = isArabic,
                isLive = false
            )
            KnowledgeCategory.HOTEL -> buildHotelPanel(
                title = displayTitle,
                desc = if (isArabic) "فندق 5 نجوم · إقامة فاخرة" else "5-Star Luxury Hotel",
                extract = "",
                imageUrl = null,
                wikiUrl = null,
                isArabic = isArabic,
                isLive = false
            )
            KnowledgeCategory.PLACE -> buildPlacePanel(
                title = displayTitle,
                desc = if (isArabic) "وجهة ومعلم بارز" else "City & Landmark",
                extract = if (isArabic) {
                    "$displayTitle وجهة شهيرة تجمع بين العمارة المميزة، الثقافة الحية، والمأكولات المحلية الأصيلة. اتصل بالإنترنت لجلب الصور والملخص المباشر من ويكيبيديا."
                } else {
                    "$displayTitle is a celebrated destination blending distinctive architecture, rich heritage, and vibrant local culture. Connect to the internet for live photography and Wikipedia facts."
                },
                fullExtract = "",
                imageUrl = null,
                wikiUrl = "https://${if (isArabic) "ar" else "en"}.wikipedia.org/wiki/${URLEncoder.encode(displayTitle.replace(' ', '_'), "UTF-8")}",
                isArabic = isArabic,
                isLive = false
            )
        }
    }

    private fun extractWorksFromText(
        title: String,
        text: String,
        isArabic: Boolean
    ): List<KnowledgeWorkItem> {
        val lower = title.lowercase(Locale.ROOT)
        // High-accuracy curated works for frequently searched iconic names
        when {
            lower.contains("nolan") || title.contains("نولان") -> return listOf(
                KnowledgeWorkItem("Oppenheimer", if (isArabic) "سيرة ودراما" else "Biographical drama", "2023", "★ 8.3"),
                KnowledgeWorkItem("Interstellar", if (isArabic) "خيال علمي" else "Sci-fi epic", "2014", "★ 8.7"),
                KnowledgeWorkItem("Inception", if (isArabic) "إثارة وخيال علمي" else "Sci-fi thriller", "2010", "★ 8.8"),
                KnowledgeWorkItem("The Dark Knight", if (isArabic) "أكشن وجريمة" else "Action crime", "2008", "★ 9.0"),
                KnowledgeWorkItem("Dunkirk", if (isArabic) "تاريخي حربي" else "War thriller", "2017", "★ 7.8")
            )
            lower.contains("dicaprio") || title.contains("دي كابريو") -> return listOf(
                KnowledgeWorkItem("Killers of the Flower Moon", if (isArabic) "دراما تاريخية" else "Historical drama", "2023", "★ 7.6"),
                KnowledgeWorkItem("The Revenant", if (isArabic) "أوسكار أفضل ممثل" else "Oscar Best Actor", "2015", "★ 8.0"),
                KnowledgeWorkItem("The Wolf of Wall Street", if (isArabic) "دراما وسيرة" else "Biographical drama", "2013", "★ 8.2"),
                KnowledgeWorkItem("Inception", if (isArabic) "خيال علمي" else "Sci-fi thriller", "2010", "★ 8.8"),
                KnowledgeWorkItem("Titanic", if (isArabic) "رومانسي درامي" else "Epic romance", "1997", "★ 7.9")
            )
            lower.contains("ronaldo") || title.contains("رونالدو") -> return listOf(
                KnowledgeWorkItem("UEFA Champions League", if (isArabic) "5 ألقاب" else "5× Winner", "2008–2018", "5×"),
                KnowledgeWorkItem("Ballon d'Or", if (isArabic) "الكرة الذهبية" else "World's best player", "2008–2017", "5×"),
                KnowledgeWorkItem("UEFA Euro 2016", if (isArabic) "المنتخب البرتغالي" else "Portugal captain", "2016", "GOLD"),
                KnowledgeWorkItem("Real Madrid", if (isArabic) "الهداف التاريخي" else "All-time top scorer", "2009–2018", "450 G")
            )
            lower.contains("messi") || title.contains("ميسي") -> return listOf(
                KnowledgeWorkItem("FIFA World Cup", if (isArabic) "بطل العالم · الأرجنتين" else "Champion · Argentina", "2022", "GOLD"),
                KnowledgeWorkItem("Ballon d'Or", if (isArabic) "رقم قياسي عالمي" else "All-time record", "2009–2023", "8×"),
                KnowledgeWorkItem("Copa América", if (isArabic) "بطل أمريكا الجنوبية" else "Champion", "2021, 2024", "2×"),
                KnowledgeWorkItem("UEFA Champions League", if (isArabic) "مع برشلونة" else "FC Barcelona", "2006–2015", "4×")
            )
            lower.contains("einstein") || title.contains("أينشتاين") || title.contains("اينشتاين") -> return listOf(
                KnowledgeWorkItem(if (isArabic) "النسبية الخاصة" else "Special Relativity", "E = mc²", "1905", "PAPER"),
                KnowledgeWorkItem(if (isArabic) "النسبية العامة" else "General Relativity", if (isArabic) "نظرية الجاذبية" else "Theory of gravity", "1915", "THEORY"),
                KnowledgeWorkItem(if (isArabic) "التأثير الكهروضوئي" else "Photoelectric Effect", if (isArabic) "جائزة نوبل للفيزياء" else "Nobel Prize in Physics", "1921", "NOBEL")
            )
        }

        // Parse titled works with (YEAR) from live Wikipedia text, e.g. "Title (2019)"
        val yearTitled = Regex("([A-Z][A-Za-z0-9'':&\\- ]{2,34})\\s*\\(((?:19|20)\\d{2})\\)")
            .findAll(text)
            .map { it.groupValues[1].trim() to it.groupValues[2] }
            .filter { (name, _) ->
                name.length in 3..34 &&
                    !name.contains("born", true) &&
                    !name.contains("January", true) &&
                    !name.contains("February", true) &&
                    !name.contains("April", true) &&
                    !name.contains("University", true) &&
                    !name.equals(title, true)
            }
            .distinctBy { it.first.lowercase(Locale.ROOT) }
            .take(6)
            .map { (name, yr) ->
                KnowledgeWorkItem(
                    title = name,
                    subtitle = if (isArabic) "عمل موثّق في ويكيبيديا" else "Credited work",
                    meta = yr,
                    badge = yr
                )
            }
            .toList()

        if (yearTitled.isNotEmpty()) return yearTitled

        // Fallback to Wikipedia section headings
        val sections = extractWikiSections(text)
        if (sections.isNotEmpty()) {
            return sections.take(5).mapIndexed { i, sec ->
                KnowledgeWorkItem(
                    title = sec,
                    subtitle = if (isArabic) "محطة في المسيرة" else "Biography highlight",
                    meta = "0${i + 1}",
                    badge = if (isArabic) "مسيرة" else "ERA"
                )
            }
        }

        return listOf(
            KnowledgeWorkItem(if (isArabic) "البدايات والمسيرة" else "Early Career", if (isArabic) "محطة التأسيس" else "Breakthrough period", "01", "BIO"),
            KnowledgeWorkItem(if (isArabic) "الأعمال البارزة" else "Signature Works", if (isArabic) "أبرز الإنجازات" else "Notable milestones", "02", "TOP"),
            KnowledgeWorkItem(if (isArabic) "التكريم والجوائز" else "Awards & Legacy", if (isArabic) "التقدير العالمي" else "Recognition", "03", "HONOR")
        )
    }

    private fun extractWikiSections(fullExtract: String): List<String> {
        val ignored = setOf(
            "references", "external links", "see also", "notes", "bibliography", "further reading",
            "المراجع", "وصلات خارجية", "انظر أيضاً", "انظر أيضا", "مصادر", "ملاحظات", "الهوامش"
        )
        return Regex("^==\\s*([^=]+?)\\s*==$", RegexOption.MULTILINE)
            .findAll(fullExtract)
            .map { it.groupValues[1].trim() }
            .filter { it.length in 2..36 && it.lowercase(Locale.ROOT) !in ignored }
            .distinct()
            .toList()
    }

    private fun extractTagsForPerson(desc: String, isArabic: Boolean): List<String> {
        val parts = desc.split(",", " and ", " و", "،")
            .map { it.trim() }
            .filter { it.length in 3..26 }
            .take(5)
        if (parts.isNotEmpty()) return parts.map { it.replaceFirstChar { c -> c.uppercase() } }
        return if (isArabic) listOf("سيرة ذاتية", "أعمال مختارة", "معلومات موثقة")
        else listOf("Biography", "Notable works", "Quick facts")
    }

    private fun splitCleanSentences(text: String): List<String> =
        text.replace(Regex("\\s+"), " ")
            .split(Regex("(?<=[.!?؟])\\s+"))
            .map { it.trim() }
            .filter { it.length >= 18 }

    private fun httpGetJson(urlString: String): JSONObject? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/json")
            }
            if (conn.responseCode in 200..299) {
                val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                JSONObject(body)
            } else {
                null
            }
        } catch (_: Throwable) {
            null
        } finally {
            conn?.disconnect()
        }
    }
}
