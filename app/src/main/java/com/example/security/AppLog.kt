package com.example.security

import android.util.Log
import com.example.BuildConfig

/**
 * Drop-in replacement for [android.util.Log]. Debug builds log everything; release builds drop
 * verbose/debug/info output and log warnings/errors only after [LogSanitizer] removed e-mails,
 * tokens and local URIs, with the exception class instead of the exception message or stack trace.
 */
object AppLog {
    fun v(tag: String, msg: String) {
        if (BuildConfig.DEBUG) Log.v(tag, msg)
    }

    fun d(tag: String, msg: String) {
        if (BuildConfig.DEBUG) Log.d(tag, msg)
    }

    fun i(tag: String, msg: String) {
        if (BuildConfig.DEBUG) Log.i(tag, msg)
    }

    fun w(tag: String, msg: String, tr: Throwable? = null) {
        if (BuildConfig.DEBUG) {
            if (tr != null) Log.w(tag, msg, tr) else Log.w(tag, msg)
        } else {
            Log.w(tag, LogSanitizer.releaseMessage(msg, tr))
        }
    }

    fun e(tag: String, msg: String, tr: Throwable? = null) {
        if (BuildConfig.DEBUG) {
            if (tr != null) Log.e(tag, msg, tr) else Log.e(tag, msg)
        } else {
            Log.e(tag, LogSanitizer.releaseMessage(msg, tr))
        }
    }
}
