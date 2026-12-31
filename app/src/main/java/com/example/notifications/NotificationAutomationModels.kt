package com.example.notifications

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.util.Locale
import java.util.UUID
import javax.xml.parsers.DocumentBuilderFactory

enum class AutomationType(val id: String) {
    GMAIL_DAILY_SUMMARY("gmail_daily_summary"),
    STORE_WEBSITE_UPDATES("store_website_updates"),
    CUSTOM_WEB_BRIEFING("custom_web_briefing");

    fun label(isArabic: Boolean): String = when (this) {
        GMAIL_DAILY_SUMMARY -> if (isArabic) "ملخص البريد (Gmail)" else "Gmail summary"
        STORE_WEBSITE_UPDATES -> if (isArabic) "تحديثات المتجر/الموقع" else "Store & website updates"
        CUSTOM_WEB_BRIEFING -> if (isArabic) "موجز ويب مخصّص" else "Custom web briefing"
    }

    companion object {
        fun fromId(raw: String?): AutomationType =
            entries.firstOrNull { it.id == raw } ?: CUSTOM_WEB_BRIEFING
    }
}

enum class AutomationFrequency(val id: String, val intervalHours: Long) {
    EVERY_6_HOURS("every_6h", 6L),
    DAILY("daily", 24L),
    WEEKLY("weekly", 24L * 7L);

    fun label(isArabic: Boolean): String = when (this) {
        EVERY_6_HOURS -> if (isArabic) "كل 6 ساعات" else "Every 6 hours"
        DAILY -> if (isArabic) "يومياً" else "Daily"
        WEEKLY -> if (isArabic) "أسبوعياً" else "Weekly"
    }

    companion object {
        fun fromId(raw: String?): AutomationFrequency =
            entries.firstOrNull { it.id == raw } ?: DAILY
    }
}

data class NotificationPreferences(
    val answerReadyEnabled: Boolean = true,
    val storeUpdatesEnabled: Boolean = false,
    val storeFeedUrl: String = "",
    val storeFeedName: String = ""
)

data class NotificationAutomation(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val type: AutomationType,
    val promptOrUrl: String = "",
    val hourOfDay: Int = 8,
    val minute: Int = 0,
    val frequency: AutomationFrequency = AutomationFrequency.DAILY,
    val enabled: Boolean = true,
    val lastRunAtMillis: Long = 0L,
    val lastResultSummary: String = "",
    val lastSeenItemId: String = ""
) {
    fun formattedTime(): String = String.format(Locale.US, "%02d:%02d", hourOfDay.coerceIn(0, 23), minute.coerceIn(0, 59))
}

data class FeedAnnouncementItem(
    val id: String,
    val title: String,
    val summary: String,
    val link: String?
)

/**
 * Durable local store for notification preferences and user-scheduled automations.
 * Never stores OAuth tokens or secrets — background workers read tokens securely from the
 * existing encrypted vault/auth manager at runtime.
 */
class NotificationAutomationStore(
    private val prefs: SharedPreferences
) {
    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    )

    fun loadPreferences(): NotificationPreferences = NotificationPreferences(
        answerReadyEnabled = prefs.getBoolean(KEY_ANSWER_READY, true),
        storeUpdatesEnabled = prefs.getBoolean(KEY_STORE_UPDATES, false),
        storeFeedUrl = prefs.getString(KEY_STORE_FEED_URL, "").orEmpty(),
        storeFeedName = prefs.getString(KEY_STORE_FEED_NAME, "").orEmpty()
    )

    fun savePreferences(value: NotificationPreferences) {
        prefs.edit()
            .putBoolean(KEY_ANSWER_READY, value.answerReadyEnabled)
            .putBoolean(KEY_STORE_UPDATES, value.storeUpdatesEnabled)
            .putString(KEY_STORE_FEED_URL, value.storeFeedUrl.trim())
            .putString(KEY_STORE_FEED_NAME, value.storeFeedName.trim())
            .apply()
    }

    fun loadAutomations(): List<NotificationAutomation> {
        val raw = prefs.getString(KEY_AUTOMATIONS, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        NotificationAutomation(
                            id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                            title = o.optString("title"),
                            type = AutomationType.fromId(o.optString("type")),
                            promptOrUrl = o.optString("promptOrUrl"),
                            hourOfDay = o.optInt("hourOfDay", 8).coerceIn(0, 23),
                            minute = o.optInt("minute", 0).coerceIn(0, 59),
                            frequency = AutomationFrequency.fromId(o.optString("frequency")),
                            enabled = o.optBoolean("enabled", true),
                            lastRunAtMillis = o.optLong("lastRunAtMillis", 0L),
                            lastResultSummary = o.optString("lastResultSummary"),
                            lastSeenItemId = o.optString("lastSeenItemId")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveAutomations(items: List<NotificationAutomation>) {
        val arr = JSONArray()
        items.forEach { a ->
            arr.put(
                JSONObject()
                    .put("id", a.id)
                    .put("title", a.title.take(120))
                    .put("type", a.type.id)
                    .put("promptOrUrl", a.promptOrUrl.take(500))
                    .put("hourOfDay", a.hourOfDay.coerceIn(0, 23))
                    .put("minute", a.minute.coerceIn(0, 59))
                    .put("frequency", a.frequency.id)
                    .put("enabled", a.enabled)
                    .put("lastRunAtMillis", a.lastRunAtMillis)
                    .put("lastResultSummary", a.lastResultSummary.take(400))
                    .put("lastSeenItemId", a.lastSeenItemId.take(200))
            )
        }
        prefs.edit().putString(KEY_AUTOMATIONS, arr.toString()).apply()
    }

    fun upsert(automation: NotificationAutomation): List<NotificationAutomation> {
        val current = loadAutomations().toMutableList()
        val idx = current.indexOfFirst { it.id == automation.id }
        if (idx >= 0) current[idx] = automation else current.add(0, automation)
        saveAutomations(current)
        return current
    }

    fun delete(automationId: String): List<NotificationAutomation> {
        val next = loadAutomations().filterNot { it.id == automationId }
        saveAutomations(next)
        return next
    }

    fun recordRunResult(
        automationId: String,
        summary: String,
        lastSeenItemId: String? = null,
        ranAtMillis: Long = System.currentTimeMillis()
    ) {
        val current = loadAutomations()
        val updated = current.map { a ->
            if (a.id == automationId) {
                a.copy(
                    lastRunAtMillis = ranAtMillis,
                    lastResultSummary = summary.take(400),
                    lastSeenItemId = lastSeenItemId ?: a.lastSeenItemId
                )
            } else a
        }
        saveAutomations(updated)
    }

    companion object {
        const val PREFS_NAME = "dune_notifications_automations"
        private const val KEY_ANSWER_READY = "answer_ready_enabled"
        private const val KEY_STORE_UPDATES = "store_updates_enabled"
        private const val KEY_STORE_FEED_URL = "store_feed_url"
        private const val KEY_STORE_FEED_NAME = "store_feed_name"
        private const val KEY_AUTOMATIONS = "automations_json"
    }
}

/**
 * Parses real RSS 2.0, Atom, or JSON Feed announcement payloads from a user-provided store
 * or official website URL. Never fabricates items.
 */
object FeedAnnouncementParser {
    fun parse(rawBody: String, contentType: String = ""): List<FeedAnnouncementItem> {
        val trimmed = rawBody.trim()
        if (trimmed.isEmpty()) return emptyList()
        if (trimmed.startsWith("{") || trimmed.startsWith("[") || contentType.contains("json", ignoreCase = true)) {
            return parseJsonFeed(trimmed)
        }
        return parseXmlFeed(trimmed)
    }

    private fun parseJsonFeed(raw: String): List<FeedAnnouncementItem> = runCatching {
        val arr = if (raw.startsWith("[")) {
            JSONArray(raw)
        } else {
            val obj = JSONObject(raw)
            obj.optJSONArray("items") ?: obj.optJSONArray("announcements") ?: obj.optJSONArray("products") ?: JSONArray()
        }
        buildList {
            for (i in 0 until minOf(arr.length(), 10)) {
                val item = arr.optJSONObject(i) ?: continue
                val title = item.optString("title").ifBlank { item.optString("name") }.trim()
                if (title.isEmpty()) continue
                val url = item.optString("url").ifBlank { item.optString("link") }.trim()
                    .takeIf { it.startsWith("https://") }
                val summary = item.optString("summary")
                    .ifBlank { item.optString("content_text") }
                    .ifBlank { item.optString("description") }
                    .trim()
                val id = item.optString("id").ifBlank { url ?: title }
                add(FeedAnnouncementItem(id = id, title = title, summary = stripHtml(summary), link = url))
            }
        }
    }.getOrDefault(emptyList())

    private fun parseXmlFeed(raw: String): List<FeedAnnouncementItem> = runCatching {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        }
        val doc = factory.newDocumentBuilder().parse(ByteArrayInputStream(raw.toByteArray(Charsets.UTF_8)))
        val out = mutableListOf<FeedAnnouncementItem>()

        // RSS <item>
        val items = doc.getElementsByTagName("item")
        for (i in 0 until minOf(items.length, 10)) {
            val node = items.item(i)
            val children = node.childNodes
            var title = ""
            var link = ""
            var desc = ""
            var guid = ""
            for (j in 0 until children.length) {
                val c = children.item(j)
                when (c.nodeName.lowercase(Locale.ROOT)) {
                    "title" -> title = c.textContent.orEmpty().trim()
                    "link" -> link = c.textContent.orEmpty().trim()
                    "description", "content:encoded" -> if (desc.isBlank()) desc = c.textContent.orEmpty().trim()
                    "guid" -> guid = c.textContent.orEmpty().trim()
                }
            }
            if (title.isNotBlank()) {
                val safeLink = link.takeIf { it.startsWith("https://") }
                out.add(
                    FeedAnnouncementItem(
                        id = guid.ifBlank { safeLink ?: title },
                        title = title,
                        summary = stripHtml(desc),
                        link = safeLink
                    )
                )
            }
        }
        if (out.isNotEmpty()) return@runCatching out

        // Atom <entry>
        val entries = doc.getElementsByTagName("entry")
        for (i in 0 until minOf(entries.length, 10)) {
            val node = entries.item(i)
            val children = node.childNodes
            var title = ""
            var link = ""
            var summary = ""
            var id = ""
            for (j in 0 until children.length) {
                val c = children.item(j)
                when (c.nodeName.lowercase(Locale.ROOT)) {
                    "title" -> title = c.textContent.orEmpty().trim()
                    "link" -> {
                        val href = c.attributes?.getNamedItem("href")?.nodeValue?.trim().orEmpty()
                        if (link.isBlank()) link = href.ifBlank { c.textContent.orEmpty().trim() }
                    }
                    "summary", "content" -> if (summary.isBlank()) summary = c.textContent.orEmpty().trim()
                    "id" -> id = c.textContent.orEmpty().trim()
                }
            }
            if (title.isNotBlank()) {
                val safeLink = link.takeIf { it.startsWith("https://") }
                out.add(
                    FeedAnnouncementItem(
                        id = id.ifBlank { safeLink ?: title },
                        title = title,
                        summary = stripHtml(summary),
                        link = safeLink
                    )
                )
            }
        }
        out
    }.getOrDefault(emptyList())

    private fun stripHtml(raw: String): String = raw
        .replace(Regex("<[^>]+>"), " ")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace(Regex("\\s+"), " ")
        .trim()
        .take(300)
}

/**
 * Detects natural-language automation requests in English and Arabic so users can simply ask
 * "send me every morning the last update on my email" or "notify me every day at 9am with AI news".
 */
object AutomationIntentParser {
    private val SCHEDULE_REGEX = Regex(
        """\b(every\s+morning|every\s+day|daily|every\s+week|weekly|every\s+evening|every\s+night|automate|schedule\s+.*notif|notify\s+me\s+every|send\s+me\s+every)\b|(كل\s+صباح|كل\s+يوم|يومياً|يوميا|كل\s+أسبوع|أسبوعياً|كل\s+مساء|أرسل\s+لي\s+كل|ذكرني\s+كل|نبّهني\s+كل|نبهني\s+كل|أتمتة)""",
        RegexOption.IGNORE_CASE
    )
    private val EMAIL_REGEX = Regex(
        """\b(email|emails|gmail|inbox|mail)\b|(بريد|إيميل|ايميل|رسائل|البريد)""",
        RegexOption.IGNORE_CASE
    )
    private val STORE_REGEX = Regex(
        """\b(store|shop|official\s+website|website\s+offer|offers?|deals?)\b|(متجر|موقع\s+رسمي|عروض|تخفيضات)""",
        RegexOption.IGNORE_CASE
    )
    private val TIME_REGEX = Regex(
        """\b(\d{1,2})(?::(\d{2}))?\s*(am|pm|صباحاً|صباحا|مساءً|مساء|م|ص)?\b""",
        RegexOption.IGNORE_CASE
    )

    fun parse(rawInput: String): NotificationAutomation? {
        val text = rawInput.trim()
        if (text.length < 8) return null
        if (!SCHEDULE_REGEX.containsMatchIn(text)) return null

        val isArabic = text.any { it in '\u0600'..'\u06FF' }
        val frequency = when {
            Regex("""\b(weekly|every\s+week)\b|(أسبوعياً|كل\s+أسبوع)""", RegexOption.IGNORE_CASE).containsMatchIn(text) ->
                AutomationFrequency.WEEKLY
            Regex("""\b(every\s+6\s*h|every\s+6\s+hours)\b|(كل\s+6\s+ساعات)""", RegexOption.IGNORE_CASE).containsMatchIn(text) ->
                AutomationFrequency.EVERY_6_HOURS
            else -> AutomationFrequency.DAILY
        }

        val (hour, minute) = parseTime(text)
        val type = when {
            EMAIL_REGEX.containsMatchIn(text) -> AutomationType.GMAIL_DAILY_SUMMARY
            STORE_REGEX.containsMatchIn(text) -> AutomationType.STORE_WEBSITE_UPDATES
            else -> AutomationType.CUSTOM_WEB_BRIEFING
        }

        val title = when (type) {
            AutomationType.GMAIL_DAILY_SUMMARY ->
                if (isArabic) "ملخص البريد الصباحي" else "Morning email summary"
            AutomationType.STORE_WEBSITE_UPDATES ->
                if (isArabic) "تحديثات المتجر والموقع" else "Store & website updates"
            AutomationType.CUSTOM_WEB_BRIEFING ->
                if (isArabic) "موجز يومي مخصّص" else text.take(48).trim()
        }

        val urlMatch = Regex("""https://[^\s]+""").find(text)?.value.orEmpty()
        val promptOrUrl = if (type == AutomationType.STORE_WEBSITE_UPDATES) urlMatch else text

        return NotificationAutomation(
            title = title,
            type = type,
            promptOrUrl = promptOrUrl,
            hourOfDay = hour,
            minute = minute,
            frequency = frequency,
            enabled = true
        )
    }

    private fun parseTime(text: String): Pair<Int, Int> {
        val defaultHour = when {
            Regex("""\b(evening|night)\b|(مساء|ليل)""", RegexOption.IGNORE_CASE).containsMatchIn(text) -> 20
            Regex("""\bafternoon\b|(ظهر|عصر)""", RegexOption.IGNORE_CASE).containsMatchIn(text) -> 14
            else -> 8
        }
        val match = TIME_REGEX.findAll(text).firstOrNull { m ->
            val rawHour = m.groupValues[1].toIntOrNull() ?: return@firstOrNull false
            val hasMarker = m.groupValues[2].isNotEmpty() || m.groupValues[3].isNotEmpty()
            rawHour in 1..23 && hasMarker
        } ?: return defaultHour to 0

        var hour = match.groupValues[1].toIntOrNull() ?: defaultHour
        val minute = match.groupValues[2].toIntOrNull()?.coerceIn(0, 59) ?: 0
        val mer = match.groupValues[3].lowercase(Locale.ROOT)
        if (mer == "pm" || mer == "مساءً" || mer == "مساء" || mer == "م") {
            if (hour in 1..11) hour += 12
        } else if (mer == "am" || mer == "صباحاً" || mer == "صباحا" || mer == "ص") {
            if (hour == 12) hour = 0
        }
        return hour.coerceIn(0, 23) to minute
    }
}
