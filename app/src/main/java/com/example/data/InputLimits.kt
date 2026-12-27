package com.example.data

/** Hard input limits for AI requests. Oversized input is rejected (never silently truncated). */
object InputLimits {
    const val MAX_USER_TEXT_CHARS = 8_000
    const val MAX_FILE_SNIPPET_CHARS = 150_000
    /** Gemini inline requests cap at ~20 MB after base64 (+33%), so keep raw video under 14 MB in total. */
    const val MAX_VIDEO_TOTAL_BYTES = 14L * 1024 * 1024
    const val MAX_VIDEO_COUNT = 2

    fun requireUserText(text: String) {
        if (text.length > MAX_USER_TEXT_CHARS) throw InputTooLargeException(InputTooLargeException.Kind.TEXT)
    }

    fun requireFileSnippets(snippets: String) {
        if (snippets.length > MAX_FILE_SNIPPET_CHARS) throw InputTooLargeException(InputTooLargeException.Kind.FILE)
    }
}

class InputTooLargeException(val kind: Kind) : Exception("input_too_large:${kind.name.lowercase()}") {
    enum class Kind { TEXT, FILE, VIDEO }
}

/** A video attachment sent to Gemini as inline data. */
class AttachedVideo(val bytes: ByteArray, val mimeType: String)
