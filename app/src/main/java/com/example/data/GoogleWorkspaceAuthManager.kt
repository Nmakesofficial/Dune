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
    const val SCOPE_GMAIL_READONLY = "https://www.googleapis.com/auth/gmail.readonly"
    const val SCOPE_GMAIL_COMPOSE = "https://www.googleapis.com/auth/gmail.compose"
<<<<<<< HEAD
    const val SCOPE_DOCS = "https://www.googleapis.com/auth/documents"
    const val SCOPE_SHEETS = "https://www.googleapis.com/auth/spreadsheets"
=======
>>>>>>> 953ed56 (Update project with latest changes)

    private const val TOKEN_CACHE_TTL_MS = 50L * 60L * 1000L

    private val REQUESTED_SCOPES = listOf(
        Scope(SCOPE_DRIVE_FILE),
        Scope(SCOPE_COLAB)
    )

<<<<<<< HEAD
    private val TASK_SCOPES = listOf(
        Scope(SCOPE_DRIVE_FILE),
        Scope(SCOPE_GMAIL_READONLY),
        Scope(SCOPE_GMAIL_COMPOSE),
        Scope(SCOPE_DOCS),
        Scope(SCOPE_SHEETS)
=======
    // Docs and Sheets use the narrow drive.file scope (files this app creates or the user opens with it),
    // never the all-documents / all-spreadsheets scopes.
    private val TASK_SCOPES = listOf(
        Scope(SCOPE_DRIVE_FILE),
        Scope(SCOPE_GMAIL_READONLY),
        Scope(SCOPE_GMAIL_COMPOSE)
>>>>>>> 953ed56 (Update project with latest changes)
    )

    private data class CachedToken(
        val token: String,
        val expiresAtMs: Long
    )

    private val tokenCache = AtomicReference<CachedToken?>(null)
    private val taskTokenCache = AtomicReference<CachedToken?>(null)

    private val _status = MutableStateFlow(GoogleWorkspaceAuthStatus.DISCONNECTED)
    val status: StateFlow<GoogleWorkspaceAuthStatus> = _status.asStateFlow()

    private val _taskStatus = MutableStateFlow(GoogleWorkspaceAuthStatus.DISCONNECTED)
    val taskStatus: StateFlow<GoogleWorkspaceAuthStatus> = _taskStatus.asStateFlow()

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

    fun getValidCachedTaskToken(nowMs: Long = System.currentTimeMillis()): String? {
        val current = taskTokenCache.get() ?: return null
        return if (nowMs < current.expiresAtMs && current.token.isNotBlank()) {
            current.token
        } else {
            taskTokenCache.compareAndSet(current, null)
            _taskStatus.value = GoogleWorkspaceAuthStatus.DISCONNECTED
            null
        }
    }

    fun clearCachedToken() {
        tokenCache.set(null)
        taskTokenCache.set(null)
        _status.value = GoogleWorkspaceAuthStatus.DISCONNECTED
        _taskStatus.value = GoogleWorkspaceAuthStatus.DISCONNECTED
    }

    suspend fun requestAuthorization(
        context: Context,
        forceRefresh: Boolean = false
    ): WorkspaceAuthOutcome = requestScopesInternal(
        context = context,
        scopes = REQUESTED_SCOPES,
        cache = tokenCache,
        statusFlow = _status,
        forceRefresh = forceRefresh
    )

    suspend fun requestTaskAuthorization(
        context: Context,
        forceRefresh: Boolean = false
    ): WorkspaceAuthOutcome = requestScopesInternal(
        context = context,
        scopes = TASK_SCOPES,
        cache = taskTokenCache,
        statusFlow = _taskStatus,
        forceRefresh = forceRefresh
    )

    private suspend fun requestScopesInternal(
        context: Context,
        scopes: List<Scope>,
        cache: AtomicReference<CachedToken?>,
        statusFlow: MutableStateFlow<GoogleWorkspaceAuthStatus>,
        forceRefresh: Boolean
    ): WorkspaceAuthOutcome {
        if (!forceRefresh) {
            cache.get()?.takeIf { System.currentTimeMillis() < it.expiresAtMs && it.token.isNotBlank() }?.let { cached ->
                statusFlow.value = GoogleWorkspaceAuthStatus.CONNECTED
                return WorkspaceAuthOutcome.Authorized(cached.token)
            }
        } else {
            cache.set(null)
        }

        val appContext = context.applicationContext ?: context
        val request = AuthorizationRequest.builder()
            .setRequestedScopes(scopes)
            .build()

        return try {
            val result = Identity.getAuthorizationClient(appContext)
                .authorize(request)
                .awaitTask()

            val pendingIntent = result.pendingIntent
            if (result.hasResolution() && pendingIntent != null) {
                statusFlow.value = GoogleWorkspaceAuthStatus.NEEDS_CONSENT
                WorkspaceAuthOutcome.NeedsConsent(pendingIntent.intentSender)
            } else {
                val token = result.accessToken?.trim().orEmpty()
                if (token.isNotEmpty()) {
                    val expiry = System.currentTimeMillis() + TOKEN_CACHE_TTL_MS
                    cache.set(CachedToken(token = token, expiresAtMs = expiry))
                    statusFlow.value = GoogleWorkspaceAuthStatus.CONNECTED
                    WorkspaceAuthOutcome.Authorized(token)
                } else {
                    statusFlow.value = GoogleWorkspaceAuthStatus.DISCONNECTED
                    WorkspaceAuthOutcome.Unavailable(
                        "Google authorization finished without an access token."
                    )
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w(TAG, "Google Workspace authorization unavailable: ${e.javaClass.simpleName}")
            statusFlow.value = GoogleWorkspaceAuthStatus.DISCONNECTED
            WorkspaceAuthOutcome.Unavailable(
                e.localizedMessage ?: "Google Workspace authorization is unavailable on this device."
            )
        }
    }

    fun handleAuthorizationActivityResult(
        context: Context,
        data: Intent?,
        forTasks: Boolean = false
    ): WorkspaceAuthOutcome {
        val cache = if (forTasks) taskTokenCache else tokenCache
        val statusFlow = if (forTasks) _taskStatus else _status
        if (data == null) {
            statusFlow.value = GoogleWorkspaceAuthStatus.DISCONNECTED
            return WorkspaceAuthOutcome.Unavailable("Google authorization was cancelled.")
        }
        val appContext = context.applicationContext ?: context
        return try {
            val result = Identity.getAuthorizationClient(appContext)
                .getAuthorizationResultFromIntent(data)
            val token = result.accessToken?.trim().orEmpty()
            if (token.isNotEmpty()) {
                cache.set(
                    CachedToken(
                        token = token,
                        expiresAtMs = System.currentTimeMillis() + TOKEN_CACHE_TTL_MS
                    )
                )
                statusFlow.value = GoogleWorkspaceAuthStatus.CONNECTED
                WorkspaceAuthOutcome.Authorized(token)
            } else {
                statusFlow.value = GoogleWorkspaceAuthStatus.DISCONNECTED
                WorkspaceAuthOutcome.Unavailable("Google authorization did not grant workspace access.")
            }
        } catch (e: Exception) {
            AppLog.w(TAG, "Failed to parse authorization intent result: ${e.javaClass.simpleName}")
            statusFlow.value = GoogleWorkspaceAuthStatus.DISCONNECTED
            WorkspaceAuthOutcome.Unavailable(
                e.localizedMessage ?: "Google authorization failed."
            )
        }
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
