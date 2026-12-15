package com.example.data

import com.example.model.SciencePaperData
import com.example.model.SpecimenPin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.atomic.AtomicInteger

/**
 * Fetches real scientific article summaries, photography, and structured passages from
 * Wikipedia's public REST & Action APIs (both English and Arabic) with zero API keys required.
 * Falls back gracefully to a museum-grade offline specimen card if the device has no network.
 */
object ScienceSearchService {

    private val specimenCounter = AtomicInteger(0)
    private const val USER_AGENT = "DuneAndroidApp/1.0 (https://github.com; research preview)"
    private const val TIMEOUT_MS = 6500

    suspend fun searchSpecimen(query: String, isArabic: Boolean): SciencePaperData =
        withContext(Dispatchers.IO) {
            val number = specimenCounter.incrementAndGet()
            val numFormatted = number.toString().padStart(2, '0')
            val indexLabel = "($numFormatted)"
            val specimenCode = if (isArabic) {
                "SPECIMEN NO. $numFormatted"
            } else {
                "SPECIMEN NO. $numFormatted"
            }

            val cleanedQuery = query.trim().ifEmpty {
                if (isArabic) "خنفساء طويلة القرون" else "Longhorn beetle"
            }

            val langCode = if (isArabic) "ar" else "en"
            val liveResult = runCatching {
                fetchFromWikipedia(
                    query = cleanedQuery,
                    langCode = langCode,
                    isArabic = isArabic,
                    indexLabel = indexLabel,
                    specimenCode = specimenCode
                )
            }.getOrNull()

            if (liveResult != null) {
                return@withContext liveResult
            }

            // Secondary fallback: if Arabic search yielded nothing, try English Wikipedia too
            if (isArabic) {
                val enFallback = runCatching {
                    fetchFromWikipedia(
                        query = cleanedQuery,
                        langCode = "en",
                        isArabic = true,
                        indexLabel = indexLabel,
                        specimenCode = specimenCode
                    )
                }.getOrNull()
                if (enFallback != null) return@withContext enFallback
            }

            buildOfflineSpecimen(
                query = cleanedQuery,
                isArabic = isArabic,
                indexLabel = indexLabel,
                specimenCode = specimenCode
            )
        }

    private fun fetchFromWikipedia(
        query: String,
        langCode: String,
        isArabic: Boolean,
        indexLabel: String,
        specimenCode: String
    ): SciencePaperData? {
        val encodedSearch = URLEncoder.encode(query, "UTF-8")
        val searchUrl =
            "https://$langCode.wikipedia.org/w/api.php?action=query&list=search&srsearch=$encodedSearch&srlimit=1&format=json"
        val searchJson = httpGetJson(searchUrl) ?: return null
        val searchArray = searchJson.optJSONObject("query")?.optJSONArray("search") ?: return null
        if (searchArray.length() == 0) return null

        val topTitle = searchArray.getJSONObject(0).optString("title").takeIf { it.isNotBlank() }
            ?: return null

        val encodedTitlePath = URLEncoder.encode(topTitle.replace(' ', '_'), "UTF-8")
            .replace("+", "%20")
        val summaryUrl = "https://$langCode.wikipedia.org/api/rest_v1/page/summary/$encodedTitlePath"
        val summaryJson = httpGetJson(summaryUrl) ?: return null

        val displayTitle = summaryJson.optString("title", topTitle)
        val description = summaryJson.optString("description", "")
        val extract = summaryJson.optString("extract", "").trim()
        if (extract.isBlank()) return null

        val originalImg = summaryJson.optJSONObject("originalimage")?.optString("source")
        val thumbImg = summaryJson.optJSONObject("thumbnail")?.optString("source")
        val imageUrl = (thumbImg?.takeIf { it.isNotBlank() } ?: originalImg?.takeIf { it.isNotBlank() })
            ?.replaceFirst("http://", "https://")

        val pageUrl = summaryJson.optJSONObject("content_urls")
            ?.optJSONObject("desktop")
            ?.optString("page")
            ?.takeIf { it.isNotBlank() }

        // Fetch fuller plain-text intro & section snippets for our 4 interactive callout pins
        val encodedTitleParam = URLEncoder.encode(topTitle, "UTF-8")
        val extractUrl =
            "https://$langCode.wikipedia.org/w/api.php?action=query&titles=$encodedTitleParam&prop=extracts&explaintext=1&exchars=2400&format=json"
        val fullExtract = runCatching {
            val pages = httpGetJson(extractUrl)?.optJSONObject("query")?.optJSONObject("pages")
            val firstKey = pages?.keys()?.asSequence()?.firstOrNull()
            firstKey?.let { pages.optJSONObject(it)?.optString("extract") }.orEmpty()
        }.getOrDefault("")

        val sentences = splitIntoMeaningfulChunks(
            primary = extract,
            extended = fullExtract
        )

        val (headPrimary, headSecondary) = splitHeadline(displayTitle, description, isArabic)
        val abstractText = sentences.firstOrNull() ?: extract

        val pinCoords = listOf(
            0.34f to 0.34f,
            0.49f to 0.62f,
            0.66f to 0.44f,
            0.31f to 0.76f
        )

        val defaultLabels = if (isArabic) {
            listOf(
                "01 نظرة عامة" to "التعريف والخصائص",
                "02 البنية" to "التكوين والسلوك",
                "03 التصنيف" to "السياق العلمي",
                "04 الأهمية" to "ملاحظات بحثية"
            )
        } else {
            listOf(
                "01 OVERVIEW" to "Primary structure & identity",
                "02 MORPHOLOGY" to "Key observed traits",
                "03 CONTEXT" to "Ecological & scientific role",
                "04 FINDINGS" to "Extended field notes"
            )
        }

        val sections = parseNamedSections(fullExtract)
        val pins = (0 until 4).map { idx ->
            val code = (idx + 1).toString().padStart(2, '0')
            val (fx, fy) = pinCoords[idx]
            val parsedSection = sections.getOrNull(idx)
            val fallbackLabel = defaultLabels[idx].first
            val fallbackHeading = defaultLabels[idx].second
            val labelText = if (parsedSection != null) {
                "$code ${parsedSection.first.uppercase()}"
            } else {
                fallbackLabel
            }
            val detailText = parsedSection?.second
                ?: sentences.getOrNull(idx + 1)
                ?: description.ifBlank { abstractText }
            val headingText = if (idx == 0 && description.isNotBlank()) {
                description.replaceFirstChar { it.uppercase() }
            } else if (parsedSection != null) {
                parsedSection.first
            } else {
                fallbackHeading
            }

            SpecimenPin(
                index = idx,
                code = code,
                xFraction = fx,
                yFraction = fy,
                label = labelText,
                heading = headingText,
                detail = detailText.take(280).trimEnd()
            )
        }

        val refs = buildList {
            add("Wikipedia ($langCode) — $displayTitle")
            if (pageUrl != null) add(pageUrl)
        }

        return SciencePaperData(
            indexLabel = indexLabel,
            specimenCode = specimenCode,
            headlinePrimary = headPrimary,
            headlineSecondary = headSecondary,
            abstractText = abstractText.take(340).trimEnd(),
            imageUrl = imageUrl,
            imageCaption = description.ifBlank { displayTitle },
            sourceTitle = displayTitle,
            sourceUrl = pageUrl,
            isLiveSearch = true,
            isArabic = isArabic,
            pins = pins,
            references = refs
        )
    }

    private fun parseNamedSections(fullText: String): List<Pair<String, String>> {
        if (fullText.isBlank()) return emptyList()
        val regex = Regex("(?m)^==\\s*([^=\\n]{2,36})\\s*==\\s*$")
        val matches = regex.findAll(fullText).toList()
        val results = mutableListOf<Pair<String, String>>()
        for (i in matches.indices) {
            val heading = matches[i].groupValues[1].trim()
            val lower = heading.lowercase()
            if (lower in setOf("references", "external links", "see also", "notes", "المراجع", "انظر أيضاً", "وصلات خارجية")) {
                continue
            }
            val start = matches[i].range.last + 1
            val end = if (i + 1 < matches.size) matches[i + 1].range.first else fullText.length
            val body = fullText.substring(start, end)
                .replace(Regex("===.*?==="), "")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (body.length >= 40) {
                results += heading to body
            }
            if (results.size >= 4) break
        }
        return results
    }

    private fun splitIntoMeaningfulChunks(primary: String, extended: String): List<String> {
        val combined = if (extended.length > primary.length) {
            extended.substringBefore("==").ifBlank { primary }
        } else {
            primary
        }
        val clean = combined.replace(Regex("\\s+"), " ").trim()
        val rawSentences = clean.split(Regex("(?<=[.!?؟])\\s+"))
            .map { it.trim() }
            .filter { it.length > 20 }
        if (rawSentences.isEmpty()) return listOf(primary)
        val grouped = mutableListOf<String>()
        var idx = 0
        while (idx < rawSentences.size && grouped.size < 5) {
            val first = rawSentences[idx]
            val second = rawSentences.getOrNull(idx + 1)
            if (first.length < 110 && second != null) {
                grouped += "$first $second"
                idx += 2
            } else {
                grouped += first
                idx += 1
            }
        }
        return grouped
    }

    private fun splitHeadline(
        title: String,
        description: String,
        isArabic: Boolean
    ): Pair<String, String> {
        val words = title.trim().split(Regex("\\s+"))
        return when {
            words.size >= 3 -> {
                val mid = (words.size + 1) / 2
                words.take(mid).joinToString(" ") to (words.drop(mid).joinToString(" ") + ".")
            }
            description.isNotBlank() && description.length <= 42 -> {
                title to (description.replaceFirstChar { it.lowercase() }.trimEnd('.') + ".")
            }
            isArabic -> title to "دراسة علمية مصوّرة."
            else -> title to "looked at closely."
        }
    }

    private fun httpGetJson(urlString: String): JSONObject? {
        val conn = (URL(urlString).openConnection() as? HttpURLConnection) ?: return null
        return try {
            conn.requestMethod = "GET"
            conn.connectTimeout = TIMEOUT_MS
            conn.readTimeout = TIMEOUT_MS
            conn.setRequestProperty("User-Agent", USER_AGENT)
            conn.setRequestProperty("Accept", "application/json")
            if (conn.responseCode in 200..299) {
                val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                JSONObject(body)
            } else {
                null
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun buildOfflineSpecimen(
        query: String,
        isArabic: Boolean,
        indexLabel: String,
        specimenCode: String
    ): SciencePaperData {
        return if (isArabic) {
            SciencePaperData(
                indexLabel = indexLabel,
                specimenCode = specimenCode,
                headlinePrimary = "صُمّمت لتُرى",
                headlineSecondary = "عن قرب ودقة.",
                abstractText = "معاينة علمية للبحث: «$query». تعذّر الاتصال بويكيبيديا الآن، لذا نعرض عيّنة مرجعية لخنفساء طويلة القرون (Cerambycidae) مع نقاط تفاعلية قابلة للاستكشاف.",
                imageUrl = null,
                imageCaption = "Cerambycidae — مخطط تشريحي",
                sourceTitle = "Cerambycidae",
                sourceUrl = "https://ar.wikipedia.org/wiki/%D8%AE%D9%86%D8%A7%D9%81%D8%B3_%D8%B7%D9%88%D9%8A%D9%84%D8%A9_%D8%A7%D9%84%D9%82%D8%B1%D9%88%D9%86",
                isLiveSearch = false,
                isArabic = true,
                pins = listOf(
                    SpecimenPin(
                        index = 0,
                        code = "01",
                        xFraction = 0.36f,
                        yFraction = 0.33f,
                        label = "01 قرون الاستشعار",
                        heading = "استشعار دقيق للحركة والرائحة",
                        detail = "تمتد القرون المفصلية أطول من الجسم في كثير من الأنواع، وتلتقط الإشارات الكيميائية والاهتزازات الدقيقة في لحاء الأشجار."
                    ),
                    SpecimenPin(
                        index = 1,
                        code = "02",
                        xFraction = 0.48f,
                        yFraction = 0.62f,
                        label = "02 الرأس والفكوك",
                        heading = "بنية قارضة عالية الصلابة",
                        detail = "تحيط العيون المركّبة الكلوية الشكل بقاعدة القرون، بينما تساعد الفكوك القوية على نحت الأخشاب والتغذي على الأنسجة النباتية."
                    ),
                    SpecimenPin(
                        index = 2,
                        code = "03",
                        xFraction = 0.60f,
                        yFraction = 0.48f,
                        label = "03 الأغماد الكيتينية",
                        heading = "درع خفيف متناظر للتمويه",
                        detail = "تحمي الأجنحة الأمامية الصلبة الأجنحة الغشائية المطوية أسفلها وتمنح الحشرة نقوشاً دقيقة تحاكي الصخور واللحاء."
                    ),
                    SpecimenPin(
                        index = 3,
                        code = "04",
                        xFraction = 0.31f,
                        yFraction = 0.77f,
                        label = "04 الرسغ والمخالب",
                        heading = "ثبات فائق على الأسطح الملساء",
                        detail = "تغطي وسائد الرسغ شعيرات مجهرية دقيقة تعزز الالتصاق أثناء التسلق العمودي في البيئات الحرجية والصحراوية."
                    )
                ),
                references = listOf(
                    "Cerambycidae Morphology — Field Reference 01",
                    "اتصل بالإنترنت للبحث المباشر المصوّر في ويكيبيديا"
                )
            )
        } else {
            SciencePaperData(
                indexLabel = indexLabel,
                specimenCode = specimenCode,
                headlinePrimary = "Made to be",
                headlineSecondary = "looked at closely.",
                abstractText = "Offline specimen preview for \"$query\". Connect to the internet to pull live Wikipedia photography and abstracts — meanwhile, tap pins 01–04 to inspect Cerambycidae morphology.",
                imageUrl = null,
                imageCaption = "Cerambycidae — Monochamus schematic",
                sourceTitle = "Longhorn beetle",
                sourceUrl = "https://en.wikipedia.org/wiki/Longhorn_beetle",
                isLiveSearch = false,
                isArabic = false,
                pins = listOf(
                    SpecimenPin(
                        index = 0,
                        code = "01",
                        xFraction = 0.36f,
                        yFraction = 0.33f,
                        label = "01 ANTENNAE",
                        heading = "Sensory sweep that leads the path",
                        detail = "Segmented filiform antennae often exceed the full body length, detecting volatile plant terpenes and minute substrate vibrations."
                    ),
                    SpecimenPin(
                        index = 1,
                        code = "02",
                        xFraction = 0.48f,
                        yFraction = 0.62f,
                        label = "02 HEAD & MANDIBLES",
                        heading = "High-torque wood-boring leverage",
                        detail = "Kidney-shaped compound eyes wrap around the antennal sockets, paired with sclerotized mandibles tuned for chewing fibrous bark."
                    ),
                    SpecimenPin(
                        index = 2,
                        code = "03",
                        xFraction = 0.60f,
                        yFraction = 0.48f,
                        label = "03 ELYTRA",
                        heading = "Lightweight chitinous camouflage",
                        detail = "Mottled forewings lock cleanly over folded flight wings, combining aerodynamic protection with lichen-like micro-textures."
                    ),
                    SpecimenPin(
                        index = 3,
                        code = "04",
                        xFraction = 0.31f,
                        yFraction = 0.77f,
                        label = "04 TARSI & CLAWS",
                        heading = "Micro-setae vertical grip",
                        detail = "Adhesive tarsal pads coated in microscopic setae distribute contact forces across vertical stems and rough timber."
                    )
                ),
                references = listOf(
                    "Cerambycidae (Latreille, 1802) — Comparative Anatomy Sheet",
                    "Reconnect to network for live Wikimedia scientific articles"
                )
            )
        }
    }
}
