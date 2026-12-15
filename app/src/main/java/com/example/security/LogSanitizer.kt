package com.example.security

/**
 * Pure helpers that strip personal data from anything that can leave the device through logcat or
 * Crashlytics: e-mail addresses, bearer/ID tokens, key=value secrets, content/file URIs and long
 * opaque identifiers.
 */
object LogSanitizer {
    private val jwt = Regex("\\beyJ[A-Za-z0-9_\\-]{5,}\\.[A-Za-z0-9_\\-]{5,}\\.[A-Za-z0-9_\\-]*")
    private val secretPair = Regex(
        "(?i)\\b(bearer|authorization|access_token|id_token|refresh_token|token|api[_-]?key|key|secret|password|passwd|pin)\\b\\s*[:=]?\\s*(?:bearer\\s+)?[A-Za-z0-9._~+/=\\-]{6,}"
    )
    private val email = Regex("[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}")
    private val localUri = Regex("(?i)\\b(content|file)://\\S+")
    private val opaqueId = Regex("\\b[A-Za-z0-9_\\-]{32,}\\b")
    private val docPath = Regex("([A-Za-z][A-Za-z0-9_]*)/[^/\\s&]+")

    fun sanitize(text: String?, maxLength: Int = 300): String {
        if (text.isNullOrEmpty()) return ""
        return text
            .replace(jwt, "[token]")
            .replace(secretPair) { "[secret]" }
            .replace(email, "[email]")
            .replace(localUri, "[uri]")
            .replace(opaqueId, "[id]")
            .take(maxLength)
    }

    /** Keeps collection names but masks document ids: `userAccounts/abc123` -> `userAccounts/{id}`. */
    fun maskDocumentIds(path: String?): String? = path?.replace(docPath) { "${it.groupValues[1]}/{id}" }

    /** Message safe for release logs: sanitized text plus only the exception class (never its message). */
    fun releaseMessage(message: String, throwable: Throwable? = null): String {
        val clean = sanitize(message)
        return if (throwable == null) clean else "$clean [${throwable.javaClass.simpleName}]"
    }

    /** Copy of [throwable] whose message is sanitized; keeps the original stack trace for grouping. */
    fun sanitizedCopy(throwable: Throwable): Throwable =
        RuntimeException("${throwable.javaClass.name}: ${sanitize(throwable.message)}").also {
            it.stackTrace = throwable.stackTrace
        }
}
