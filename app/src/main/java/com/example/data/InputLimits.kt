package com.example.data

/** Hard input limits for AI requests. Oversized input is rejected (never silently truncated). */
object InputLimits {
    const val MAX_USER_TEXT_CHARS = 8_000
    const val MAX_FILE_SNIPPET_CHARS = 20_000

    fun requireUserText(text: String) {
        if (text.length > MAX_USER_TEXT_CHARS) throw InputTooLargeException(InputTooLargeException.Kind.TEXT)
    }

    fun requireFileSnippets(snippets: String) {
        if (snippets.length > MAX_FILE_SNIPPET_CHARS) throw InputTooLargeException(InputTooLargeException.Kind.FILE)
    }
}

class InputTooLargeException(val kind: Kind) : Exception("input_too_large:${kind.name.lowercase()}") {
    enum class Kind { TEXT, FILE }
}
