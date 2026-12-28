package com.example.voice

/**
 * Splits a growing streaming LLM transcript into natural spoken chunks in real time.
 * Emits the first sentence (or an early clause at ~60+ chars on a comma) as soon as it
 * completes so TTS playback begins immediately while the AI is still generating.
 */
class VoiceSentenceStreamer(
    private val minFirstClauseChars: Int = 56,
    private val minChunkChars: Int = 14
) {
    private var consumedLength: Int = 0
    private var emittedCount: Int = 0

    fun reset() {
        consumedLength = 0
        emittedCount = 0
    }

    /**
     * Feeds the latest accumulated reply text and returns any newly completed spoken sentences.
     */
    fun push(accumulated: String): List<String> {
        if (accumulated.length <= consumedLength) return emptyList()
        val emitted = mutableListOf<String>()

        while (consumedLength < accumulated.length) {
            val remaining = accumulated.substring(consumedLength)
            val splitIndex = findBoundaryIndex(remaining, isOpeningChunk = emittedCount == 0)
            if (splitIndex < 0) break

            val rawChunk = remaining.substring(0, splitIndex + 1)
            consumedLength += rawChunk.length
            val cleaned = cleanForQueue(rawChunk)
            if (cleaned.isNotEmpty()) {
                emitted.add(cleaned)
                emittedCount++
            }
        }
        return emitted
    }

    /**
     * Flushes any trailing unfinished sentence once streaming completes.
     */
    fun flush(finalText: String): List<String> {
        val out = push(finalText).toMutableList()
        if (consumedLength < finalText.length) {
            val tail = cleanForQueue(finalText.substring(consumedLength))
            consumedLength = finalText.length
            if (tail.isNotEmpty()) {
                out.add(tail)
                emittedCount++
            }
        }
        return out
    }

    private fun findBoundaryIndex(text: String, isOpeningChunk: Boolean): Int {
        for (i in text.indices) {
            val ch = text[i]
            val lengthSoFar = i + 1

            // Hard sentence endings (Arabic & Latin + newline)
            val isSentenceEnd = ch == '\n' || ch == '؟' || ch == '!' || ch == '?' || ch == '؛' || ch == ';'
            if (isSentenceEnd && lengthSoFar >= minChunkChars) {
                return i
            }

            if (ch == '.' && lengthSoFar >= minChunkChars) {
                val prev = text.getOrNull(i - 1)
                val next = text.getOrNull(i + 1)
                val isDecimal = prev?.isDigit() == true && next?.isDigit() == true
                val isEndFollowedBySpace = next == ' ' || next == '\n' || next == '\t'
                // Wait until we see whitespace after '.' so we don't split on URLs, versions, or "3.14".
                if (!isDecimal && isEndFollowedBySpace && !looksLikeAbbreviation(text, i)) {
                    return i
                }
            }

            // Early clause flush on the very first spoken chunk for ultra-fast time-to-first-audio
            if (isOpeningChunk && lengthSoFar >= minFirstClauseChars) {
                val isSoftClause = ch == '،' || ch == ',' || ch == ':' || ch == '—'
                val next = text.getOrNull(i + 1)
                if (isSoftClause && (next == ' ' || next == '\n')) {
                    return i
                }
            }
        }
        return -1
    }

    private fun looksLikeAbbreviation(text: String, dotIndex: Int): Boolean {
        val before = text.substring(0, dotIndex).trimEnd()
        val lastToken = before.substringAfterLast(' ').lowercase()
        return lastToken.length == 1 || lastToken in ABBREVIATIONS
    }

    private fun cleanForQueue(raw: String): String = raw
        .replace(Regex("[*_~`|]+"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    companion object {
        private val ABBREVIATIONS = setOf("dr", "mr", "mrs", "ms", "prof", "sr", "jr", "vs", "etc", "e.g", "i.e")
    }
}
