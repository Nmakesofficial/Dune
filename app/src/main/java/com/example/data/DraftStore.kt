package com.example.data

import android.content.Context

/** Unsent text kept per conversation; it expires one hour after the last edit. */
class DraftStore(context: Context) {
    private val prefs = context.getSharedPreferences("chat_drafts", Context.MODE_PRIVATE)

    fun save(sessionId: String?, text: String) {
        val key = sessionId ?: NEW
        if (text.isBlank()) prefs.edit().remove(key).apply()
        else prefs.edit().putString(key, "${System.currentTimeMillis()}|$text").apply()
    }

    fun load(sessionId: String?): String {
        val key = sessionId ?: NEW
        val raw = prefs.getString(key, null) ?: return ""
        val savedAt = raw.substringBefore('|').toLongOrNull() ?: 0L
        if (System.currentTimeMillis() - savedAt > TTL_MS) {
            prefs.edit().remove(key).apply()
            return ""
        }
        return raw.substringAfter('|')
    }

    fun clear() = prefs.edit().clear().apply()

    private companion object {
        const val NEW = "new_chat"
        const val TTL_MS = 60 * 60 * 1000L
    }
}
