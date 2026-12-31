package com.example.memory

import com.example.model.ChatRole
import com.example.model.ChatSession
import java.util.Locale
import kotlin.math.min

/**
 * Fast local similarity search over saved (non-ghost) conversations.
 * Finds past threads related to a user's query (English or Arabic), returns a concise
 * summary plus the tail of that conversation so the AI can continue along the same path.
 */
object ConversationHistorySearch {

    private val STOP_WORDS = setOf(
        "the", "a", "an", "and", "or", "but", "in", "on", "at", "to", "for", "of", "with", "by",
        "is", "are", "was", "were", "be", "been", "being", "do", "does", "did", "have", "has", "had",
        "we", "i", "you", "my", "our", "your", "this", "that", "it", "about", "talk", "talked",
        "discuss", "discussed", "remember", "before", "previous", "old", "chat", "conversation",
        "what", "when", "where", "how", "why", "can", "could", "would", "should", "me", "us", "from",
        "من", "في", "على", "عن", "هل", "ما", "ماذا", "نحن", "انا", "أنت", "انت", "كان", "كنا",
        "تكلمنا", "تحدثنا", "محادثة", "دردشة", "السابقة", "القديمة", "هذا", "هذه", "التي", "الذي", "مع", "إلى", "الى"
    )

    fun search(
        query: String,
        sessions: List<ChatSession>,
        excludeSessionId: String? = null,
        maxResults: Int = 4,
        nowMillis: Long = System.currentTimeMillis()
    ): List<ConversationSearchMatch> {
        val rawQuery = query.trim()
        val normQuery = normalize(rawQuery)
        val queryTerms = tokenize(normQuery)
        if (queryTerms.isEmpty() && normQuery.length < 3) return emptyList()

        val matches = mutableListOf<ConversationSearchMatch>()
        for (session in sessions) {
            if (session.isGhost) continue
            if (excludeSessionId != null && session.id == excludeSessionId) continue
            if (session.messages.isEmpty()) continue

            val titleNorm = normalize(session.title)
            val titleTokens = tokenize(titleNorm).toSet()

            val userTexts = session.messages
                .filter { it.role == ChatRole.USER && it.text.isNotBlank() }
                .joinToString("\n") { it.text }
            val assistantTexts = session.messages
                .filter { it.role == ChatRole.ASSISTANT && it.text.isNotBlank() }
                .joinToString("\n") { it.text }

            val userNorm = normalize(userTexts)
            val assistantNorm = normalize(assistantTexts)
            val userTokens = tokenize(userNorm).toSet()
            val assistantTokens = tokenize(assistantNorm).toSet()

            var score = 0.0
            val matchedTerms = mutableListOf<String>()

            for (term in queryTerms) {
                var matched = false
                if (titleTokens.contains(term) || (term.length >= 4 && titleNorm.contains(term))) {
                    score += 3.5
                    matched = true
                }
                if (userTokens.contains(term) || (term.length >= 4 && userNorm.contains(term))) {
                    score += 2.2
                    matched = true
                }
                if (assistantTokens.contains(term) || (term.length >= 4 && assistantNorm.contains(term))) {
                    score += 1.4
                    matched = true
                }
                if (matched) matchedTerms.add(term)
            }

            // Exact phrase boost.
            if (normQuery.length >= 4) {
                if (titleNorm.contains(normQuery)) score += 4.0
                else if (userNorm.contains(normQuery)) score += 2.8
                else if (assistantNorm.contains(normQuery)) score += 1.8
            }

            if (score <= 0.0 || (queryTerms.isNotEmpty() && matchedTerms.isEmpty())) continue

            // Coverage factor favors conversations matching more of the query concepts.
            val coverage = if (queryTerms.isNotEmpty()) {
                matchedTerms.size.toDouble() / queryTerms.size.toDouble()
            } else 1.0
            val ageDays = ((nowMillis - session.updatedAtMillis).coerceAtLeast(0L)) / 86_400_000.0
            val recencyBoost = 0.5 / (1.0 + ageDays / 14.0)
            val finalScore = (score * (0.6 + 0.4 * coverage)) + recencyBoost

            matches.add(
                ConversationSearchMatch(
                    sessionId = session.id,
                    title = session.title.ifBlank { "Untitled chat" },
                    updatedAtMillis = session.updatedAtMillis,
                    score = finalScore,
                    matchedTerms = matchedTerms.distinct().take(6),
                    summary = buildSummary(session),
                    continuationExcerpt = buildContinuationExcerpt(session)
                )
            )
        }

        return matches
            .sortedWith(compareByDescending<ConversationSearchMatch> { it.score }.thenByDescending { it.updatedAtMillis })
            .take(maxResults.coerceIn(1, 6))
    }

    /** Formats a matched thread for seamless continuation by the model. */
    fun formatThreadForModel(session: ChatSession, maxChars: Int = 2_800): String {
        val sb = StringBuilder()
        sb.appendLine("Title: ${session.title}")
        sb.appendLine("Session ID: ${session.id}")
        sb.appendLine("Messages (${session.messages.size} total, showing key exchanges):")
        val picked = if (session.messages.size <= 10) {
            session.messages
        } else {
            session.messages.take(2) + session.messages.takeLast(8)
        }
        for (msg in picked) {
            val role = if (msg.role == ChatRole.USER) "User" else "Assistant"
            val snippet = msg.text.replace(Regex("\\s+"), " ").trim().take(340)
            if (snippet.isEmpty()) continue
            val line = "$role: $snippet\n"
            if (sb.length + line.length > maxChars) break
            sb.append(line)
        }
        return sb.toString().trimEnd()
    }

    private fun buildSummary(session: ChatSession): String {
        val firstUser = session.messages.firstOrNull { it.role == ChatRole.USER && it.text.isNotBlank() }?.text
            ?.replace(Regex("\\s+"), " ")?.trim()?.take(160).orEmpty()
        val lastAssistant = session.messages.lastOrNull { it.role == ChatRole.ASSISTANT && it.text.isNotBlank() }?.text
            ?.replace(Regex("\\s+"), " ")?.trim()?.take(200).orEmpty()
        return buildString {
            if (firstUser.isNotEmpty()) append("Started with: \"$firstUser\"")
            if (lastAssistant.isNotEmpty()) {
                if (isNotEmpty()) append(" · ")
                append("Last outcome: $lastAssistant")
            }
        }.ifBlank { "Conversation with ${session.messages.size} messages." }
    }

    private fun buildContinuationExcerpt(session: ChatSession): String {
        val tail = session.messages.filter { it.text.isNotBlank() }.takeLast(3)
        return tail.joinToString("\n") { m ->
            val who = if (m.role == ChatRole.USER) "User" else "Assistant"
            "$who: ${m.text.replace(Regex("\\s+"), " ").trim().take(180)}"
        }
    }

    internal fun normalize(input: String): String = input
        .lowercase(Locale.ROOT)
        .replace(Regex("[\\u064B-\\u0652\\u0640]"), "") // strip Arabic tashkeel/tatweel
        .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا')
        .replace('ى', 'ي').replace('ة', 'ه')
        .replace(Regex("[^\\p{L}\\p{N}\\s]+"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    internal fun tokenize(normalized: String): List<String> = normalized
        .split(' ')
        .filter { it.length >= 2 && it !in STOP_WORDS }
        .let { list -> list.subList(0, min(list.size, 18)) }
        .distinct()
}
