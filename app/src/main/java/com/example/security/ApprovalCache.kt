package com.example.security

import android.content.Context

/**
 * Remembers, per Firebase uid, that the account was already approved and e-mail verified on this device.
 *
 * It is only a UX hint: it lets the app open straight away instead of showing the "checking status /
 * verify your email" screen on every launch while Firestore is still being queried. Authorization itself
 * stays server-side (Firestore rules), and the live account observer still locks the app immediately if
 * the account is later suspended, rejected or deleted.
 */
object ApprovalCache {
    private const val PREFS = "dune_approval_cache"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isKnownApproved(context: Context, uid: String?): Boolean =
        !uid.isNullOrBlank() && runCatching { prefs(context).getBoolean(key(uid), false) }.getOrDefault(false)

    fun remember(context: Context, uid: String?, approved: Boolean) {
        if (uid.isNullOrBlank()) return
        runCatching { prefs(context).edit().putBoolean(key(uid), approved).apply() }
    }

    private fun key(uid: String) = "approved_$uid"
}
