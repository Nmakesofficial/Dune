package com.example.data

import android.content.Context
import android.content.Intent
import android.content.IntentSender
import com.example.security.AppLog
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

sealed interface WorkspaceAuthOutcome {
    data class Authorized(val accessToken: String) : WorkspaceAuthOutcome
    data class NeedsConsent(val intentSender: IntentSender) : WorkspaceAuthOutcome
    data class Unavailable(val message: String) : WorkspaceAuthOutcome
}

enum class GoogleWorkspaceAuthStatus {
    DISCONNECTED,
    NEEDS_CONSENT,
    CONNECTED
}

/**
 * Manages OAuth 2.0 access tokens for Google Drive and Google Colab MCP using Play Services
 * [Identity.getAuthorizationClient]. Tokens are kept strictly in process memory with a
 * conservative expiration window and are never persisted to disk or logged.
 */
object GoogleWorkspaceAuthManager {
    private const val TAG = "GoogleWorkspaceAuth"

    const val SCOPE_DRIVE_FILE = "https://www.googleapis.com/auth/drive.file"
    const val SCOPE_COLAB = "https://www.googleapis.com/auth/colaboratory"

    private const val TOKEN_CACHE_TTL_MS = 50L * 60L * 1000L

    private val REQUESTED_SCOPES = listOf(
        Scope(SCOPE_DRIVE_FILE),
        Scope(SCOPE_COLAB)
    )

    private data class CachedToken(
        val token: String,
        val expiresAtMs: Long
    )

    private val tokenCache = AtomicReference<CachedToken?>(null)

    private val _status = MutableStateFlow(GoogleWorkspaceAuthStatus.DISCONNECTED)
    val status: StateFlow<GoogleWorkspaceAuthStatus> = _status.asStateFlow()

    fun getValidCachedToken(nowMs: Long = System.currentTimeMillis()): String? {
        val current = tokenCache.get() ?: return null
        return if (nowMs < current.expiresAtMs && current.token.isNotBlank()) {
            current.token
        } else {
            tokenCache.compareAndSet(current, null)
            _status.value = GoogleWorkspaceAuthStatus.DISCONNECTED
            null
        }
    }

    fun clearCachedToken() {
        tokenCache.set(null)
        _status.value = GoogleWorkspaceAuthStatus.DISCONNECTED
    }

    suspend fun requestAuthorization(
        context: Context,
        forceRefresh: Boolean = false
    ): WorkspaceAuthOutcome {
        if (!forceRefresh) {
            getValidCachedToken()?.let { cached ->
                _status.value = GoogleWorkspaceAuthStatus.CONNECTED
                return WorkspaceAuthOutcome.Authorized(cached)
            }
        } else {
            tokenCache.set(null)
        }

        val appContext = context.applicationContext ?: context
        val request = AuthorizationRequest.builder()
            .setRequestedScopes(REQUESTED_SCOPES)
            .build()

        return try {
            val result = Identity.getAuthorizationClient(appContext)
                .authorize(request)
                .awaitTask()

            val pendingIntent = result.pendingIntent
            if (result.hasResolution() && pendingIntent != null) {
                _status.value = GoogleWorkspaceAuthStatus.NEEDS_CONSENT
                WorkspaceAuthOutcome.NeedsConsent(pendingIntent.intentSender)
            } else {
                val token = result.accessToken?.trim().orEmpty()
                if (token.isNotEmpty()) {
                    cacheToken(token)
                    WorkspaceAuthOutcome.Authorized(token)
                } else {
                    _status.value = GoogleWorkspaceAuthStatus.DISCONNECTED
                    WorkspaceAuthOutcome.Unavailable(
                        "Google authorization finished without an access token."
                    )
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w(TAG, "Google Workspace authorization unavailable: ${e.javaClass.simpleName}")
            _status.value = GoogleWorkspaceAuthStatus.DISCONNECTED
            WorkspaceAuthOutcome.Unavailable(
                e.localizedMessage ?: "Google Drive & Colab authorization is unavailable on this device."
            )
        }
    }

    fun handleAuthorizationActivityResult(
        context: Context,
        data: Intent?
    ): WorkspaceAuthOutcome {
        if (data == null) {
            _status.value = GoogleWorkspaceAuthStatus.DISCONNECTED
            return WorkspaceAuthOutcome.Unavailable("Google authorization was cancelled.")
        }
        val appContext = context.applicationContext ?: context
        return try {
            val result = Identity.getAuthorizationClient(appContext)
                .getAuthorizationResultFromIntent(data)
            val token = result.accessToken?.trim().orEmpty()
            if (token.isNotEmpty()) {
                cacheToken(token)
                WorkspaceAuthOutcome.Authorized(token)
            } else {
                _status.value = GoogleWorkspaceAuthStatus.DISCONNECTED
                WorkspaceAuthOutcome.Unavailable("Google authorization did not grant workspace access.")
            }
        } catch (e: Exception) {
            AppLog.w(TAG, "Failed to parse authorization intent result: ${e.javaClass.simpleName}")
            _status.value = GoogleWorkspaceAuthStatus.DISCONNECTED
            WorkspaceAuthOutcome.Unavailable(
                e.localizedMessage ?: "Google authorization failed."
            )
        }
    }

    private fun cacheToken(token: String) {
        tokenCache.set(
            CachedToken(
                token = token,
                expiresAtMs = System.currentTimeMillis() + TOKEN_CACHE_TTL_MS
            )
        )
        _status.value = GoogleWorkspaceAuthStatus.CONNECTED
    }

    private suspend fun <T> Task<T>.awaitTask(): T = suspendCancellableCoroutine { cont ->
        addOnSuccessListener { result ->
            if (cont.isActive) cont.resume(result)
        }
        addOnFailureListener { exc ->
            if (cont.isActive) cont.resumeWithException(exc)
        }
        addOnCanceledListener {
            if (cont.isActive) cont.cancel()
        }
    }
}
