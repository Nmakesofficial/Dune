package com.example.data

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import com.example.security.AppLog
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.IOException
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** HTTP error from Google Drive or Google Colab MCP APIs, carrying the status code for 401 refresh. */
class GoogleWorkspaceHttpException(val status: Int, message: String) : IOException(message)

enum class WorkspaceAuthScope {
    DRIVE_AND_COLAB,
    DRIVE_ONLY,
    COLAB_ONLY,
    TASKS
}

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
 * Manages OAuth 2.0 access tokens for Google Drive, Google Colab MCP, and Gmail/Workspace tasks
 * using Play Services [Identity.getAuthorizationClient]. Tokens are kept strictly in process
 * memory with a conservative expiration window and are never persisted to disk or logged.
 *
 * Drive and Colab can be authorized independently so an unconfigured Colab API / scope never
 * blocks Google Drive syncing.
 */
object GoogleWorkspaceAuthManager {
    private const val TAG = "GoogleWorkspaceAuth"

    const val SCOPE_DRIVE_FILE = "https://www.googleapis.com/auth/drive.file"
    const val SCOPE_COLAB = "https://www.googleapis.com/auth/colaboratory"
    const val SCOPE_GMAIL_READONLY = "https://www.googleapis.com/auth/gmail.readonly"
    const val SCOPE_GMAIL_COMPOSE = "https://www.googleapis.com/auth/gmail.compose"

    private const val TOKEN_CACHE_TTL_MS = 50L * 60L * 1000L
    private const val VAULT_PREFIX = "gws:"
    private const val VAULT_COMBINED = "${VAULT_PREFIX}combined"
    private const val VAULT_DRIVE = "${VAULT_PREFIX}drive"
    private const val VAULT_COLAB = "${VAULT_PREFIX}colab"
    private const val VAULT_TASKS = "${VAULT_PREFIX}tasks"

    private val DRIVE_AND_COLAB_SCOPES = listOf(
        Scope(SCOPE_DRIVE_FILE),
        Scope(SCOPE_COLAB)
    )
    private val DRIVE_SCOPES = listOf(Scope(SCOPE_DRIVE_FILE))
    private val COLAB_SCOPES = listOf(Scope(SCOPE_COLAB))

    // Docs and Sheets use the narrow drive.file scope (files this app creates or the user opens with it),
    // never the all-documents / all-spreadsheets scopes.
    private val TASK_SCOPES = listOf(
        Scope(SCOPE_DRIVE_FILE),
        Scope(SCOPE_GMAIL_READONLY),
        Scope(SCOPE_GMAIL_COMPOSE)
    )

    private data class CachedToken(
        val token: String,
        val expiresAtMs: Long
    ) {
        fun isValid(nowMs: Long): Boolean = nowMs < expiresAtMs && token.isNotBlank()
    }

    private val tokenCache = AtomicReference<CachedToken?>(null)
    private val driveTokenCache = AtomicReference<CachedToken?>(null)
    private val colabTokenCache = AtomicReference<CachedToken?>(null)
    private val taskTokenCache = AtomicReference<CachedToken?>(null)

    private val _status = MutableStateFlow(GoogleWorkspaceAuthStatus.DISCONNECTED)
    val status: StateFlow<GoogleWorkspaceAuthStatus> = _status.asStateFlow()

    private val _taskStatus = MutableStateFlow(GoogleWorkspaceAuthStatus.DISCONNECTED)
    val taskStatus: StateFlow<GoogleWorkspaceAuthStatus> = _taskStatus.asStateFlow()

    fun getValidCachedToken(nowMs: Long = System.currentTimeMillis()): String? {
        tokenCache.get()?.takeIf { it.isValid(nowMs) }?.let { return it.token }
        return null
    }

    fun getValidCachedDriveToken(nowMs: Long = System.currentTimeMillis()): String? {
        driveTokenCache.get()?.takeIf { it.isValid(nowMs) }?.let { return it.token }
        tokenCache.get()?.takeIf { it.isValid(nowMs) }?.let { return it.token }
        taskTokenCache.get()?.takeIf { it.isValid(nowMs) }?.let { return it.token }
        return null
    }

    fun getValidCachedColabToken(nowMs: Long = System.currentTimeMillis()): String? {
        colabTokenCache.get()?.takeIf { it.isValid(nowMs) }?.let { return it.token }
        tokenCache.get()?.takeIf { it.isValid(nowMs) }?.let { return it.token }
        return null
    }

    fun getValidCachedTaskToken(nowMs: Long = System.currentTimeMillis()): String? {
        val current = taskTokenCache.get() ?: return null
        return if (current.isValid(nowMs)) {
            current.token
        } else {
            taskTokenCache.compareAndSet(current, null)
            _taskStatus.value = GoogleWorkspaceAuthStatus.DISCONNECTED
            null
        }
    }

    /** Reloads any unexpired OAuth tokens for the active account from [ConnectorTokenVault]. */
    fun hydrateFromVault(nowMs: Long = System.currentTimeMillis()) {
        fun restore(key: String): CachedToken? =
            ConnectorTokenVault.getEntry(key, nowMs)?.let { CachedToken(it.value, it.expiresAtMs) }
        tokenCache.set(restore(VAULT_COMBINED))
        driveTokenCache.set(restore(VAULT_DRIVE))
        colabTokenCache.set(restore(VAULT_COLAB))
        taskTokenCache.set(restore(VAULT_TASKS))
        _taskStatus.value = if (taskTokenCache.get()?.isValid(nowMs) == true) {
            GoogleWorkspaceAuthStatus.CONNECTED
        } else {
            GoogleWorkspaceAuthStatus.DISCONNECTED
        }
        refreshCombinedStatus()
    }

    fun isScopeExpired(scope: WorkspaceAuthScope, nowMs: Long = System.currentTimeMillis()): Boolean = when (scope) {
        WorkspaceAuthScope.DRIVE_AND_COLAB -> ConnectorTokenVault.isExpired(VAULT_COMBINED, nowMs)
        WorkspaceAuthScope.DRIVE_ONLY -> ConnectorTokenVault.isExpired(VAULT_DRIVE, nowMs) || ConnectorTokenVault.isExpired(VAULT_COMBINED, nowMs)
        WorkspaceAuthScope.COLAB_ONLY -> ConnectorTokenVault.isExpired(VAULT_COLAB, nowMs) || ConnectorTokenVault.isExpired(VAULT_COMBINED, nowMs)
        WorkspaceAuthScope.TASKS -> ConnectorTokenVault.isExpired(VAULT_TASKS, nowMs)
    }

    fun invalidateScope(scope: WorkspaceAuthScope) {
        when (scope) {
            WorkspaceAuthScope.DRIVE_AND_COLAB -> {
                tokenCache.set(null)
                driveTokenCache.set(null)
                colabTokenCache.set(null)
                ConnectorTokenVault.markExpired(VAULT_COMBINED)
                ConnectorTokenVault.markExpired(VAULT_DRIVE)
                ConnectorTokenVault.markExpired(VAULT_COLAB)
            }
            WorkspaceAuthScope.DRIVE_ONLY -> {
                driveTokenCache.set(null)
                tokenCache.set(null)
                ConnectorTokenVault.markExpired(VAULT_DRIVE)
            }
            WorkspaceAuthScope.COLAB_ONLY -> {
                colabTokenCache.set(null)
                tokenCache.set(null)
                ConnectorTokenVault.markExpired(VAULT_COLAB)
            }
            WorkspaceAuthScope.TASKS -> {
                taskTokenCache.set(null)
                ConnectorTokenVault.markExpired(VAULT_TASKS)
                _taskStatus.value = GoogleWorkspaceAuthStatus.DISCONNECTED
            }
        }
        refreshCombinedStatus()
    }

    fun clearCachedToken(clearVault: Boolean = true) {
        tokenCache.set(null)
        driveTokenCache.set(null)
        colabTokenCache.set(null)
        taskTokenCache.set(null)
        if (clearVault) {
            ConnectorTokenVault.removeByPrefix(VAULT_PREFIX)
        }
        _status.value = GoogleWorkspaceAuthStatus.DISCONNECTED
        _taskStatus.value = GoogleWorkspaceAuthStatus.DISCONNECTED
    }

    suspend fun requestAuthorization(
        context: Context,
        forceRefresh: Boolean = false
    ): WorkspaceAuthOutcome = requestForScope(
        context = context,
        scope = WorkspaceAuthScope.DRIVE_AND_COLAB,
        forceRefresh = forceRefresh
    )

    suspend fun requestTaskAuthorization(
        context: Context,
        forceRefresh: Boolean = false
    ): WorkspaceAuthOutcome = requestForScope(
        context = context,
        scope = WorkspaceAuthScope.TASKS,
        forceRefresh = forceRefresh
    )

    suspend fun requestForScope(
        context: Context,
        scope: WorkspaceAuthScope,
        forceRefresh: Boolean = false
    ): WorkspaceAuthOutcome {
        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            val cached = when (scope) {
                WorkspaceAuthScope.DRIVE_AND_COLAB -> getValidCachedToken(now)
                WorkspaceAuthScope.DRIVE_ONLY -> getValidCachedDriveToken(now)
                WorkspaceAuthScope.COLAB_ONLY -> getValidCachedColabToken(now)
                WorkspaceAuthScope.TASKS -> getValidCachedTaskToken(now)
            }
            if (!cached.isNullOrBlank()) {
                if (scope == WorkspaceAuthScope.TASKS) {
                    _taskStatus.value = GoogleWorkspaceAuthStatus.CONNECTED
                } else {
                    _status.value = GoogleWorkspaceAuthStatus.CONNECTED
                }
                return WorkspaceAuthOutcome.Authorized(cached)
            }
        } else {
            invalidateScope(scope)
        }

        val scopes = scopesFor(scope)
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
                if (scope == WorkspaceAuthScope.TASKS) {
                    _taskStatus.value = GoogleWorkspaceAuthStatus.NEEDS_CONSENT
                } else {
                    _status.value = GoogleWorkspaceAuthStatus.NEEDS_CONSENT
                }
                WorkspaceAuthOutcome.NeedsConsent(pendingIntent.intentSender)
            } else {
                val token = result.accessToken?.trim().orEmpty()
                if (token.isNotEmpty()) {
                    storeTokenForScope(scope, token, result.grantedScopes)
                    WorkspaceAuthOutcome.Authorized(token)
                } else {
                    refreshStatusAfterFailure(scope)
                    WorkspaceAuthOutcome.Unavailable(
                        "Google authorization finished without an access token."
                    )
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w(TAG, "Google Workspace authorization unavailable (${scope.name}): ${e.javaClass.simpleName}")
            refreshStatusAfterFailure(scope)
            WorkspaceAuthOutcome.Unavailable(formatAuthError(e, scope))
        }
    }

    fun handleAuthorizationActivityResult(
        context: Context,
        data: Intent?,
        forTasks: Boolean = false,
        scope: WorkspaceAuthScope = if (forTasks) WorkspaceAuthScope.TASKS else WorkspaceAuthScope.DRIVE_AND_COLAB,
        resultCode: Int = Activity.RESULT_OK
    ): WorkspaceAuthOutcome {
        if (resultCode == Activity.RESULT_CANCELED || data == null) {
            refreshStatusAfterFailure(scope)
            return WorkspaceAuthOutcome.Unavailable("Google authorization was cancelled.")
        }
        val appContext = context.applicationContext ?: context
        return try {
            val result = Identity.getAuthorizationClient(appContext)
                .getAuthorizationResultFromIntent(data)
            val token = result.accessToken?.trim().orEmpty()
            if (token.isNotEmpty()) {
                storeTokenForScope(scope, token, result.grantedScopes)
                WorkspaceAuthOutcome.Authorized(token)
            } else {
                refreshStatusAfterFailure(scope)
                WorkspaceAuthOutcome.Unavailable("Google authorization did not grant workspace access.")
            }
        } catch (e: Exception) {
            AppLog.w(TAG, "Failed to parse authorization intent result (${scope.name}): ${e.javaClass.simpleName}")
            refreshStatusAfterFailure(scope)
            WorkspaceAuthOutcome.Unavailable(formatAuthError(e, scope))
        }
    }

    private fun scopesFor(scope: WorkspaceAuthScope): List<Scope> = when (scope) {
        WorkspaceAuthScope.DRIVE_AND_COLAB -> DRIVE_AND_COLAB_SCOPES
        WorkspaceAuthScope.DRIVE_ONLY -> DRIVE_SCOPES
        WorkspaceAuthScope.COLAB_ONLY -> COLAB_SCOPES
        WorkspaceAuthScope.TASKS -> TASK_SCOPES
    }

    private fun storeTokenForScope(
        scope: WorkspaceAuthScope,
        token: String,
        grantedScopes: List<String>? = null
    ) {
        val entry = CachedToken(
            token = token,
            expiresAtMs = System.currentTimeMillis() + TOKEN_CACHE_TTL_MS
        )
        when (scope) {
            WorkspaceAuthScope.DRIVE_AND_COLAB -> {
                val hasDrive = grantedScopes.isNullOrEmpty() || SCOPE_DRIVE_FILE in grantedScopes
                val hasColab = grantedScopes.isNullOrEmpty() || SCOPE_COLAB in grantedScopes
                if (hasDrive && hasColab) {
                    tokenCache.set(entry)
                    ConnectorTokenVault.put(VAULT_COMBINED, entry.token, entry.expiresAtMs)
                }
                if (hasDrive) {
                    driveTokenCache.set(entry)
                    ConnectorTokenVault.put(VAULT_DRIVE, entry.token, entry.expiresAtMs)
                }
                if (hasColab) {
                    colabTokenCache.set(entry)
                    ConnectorTokenVault.put(VAULT_COLAB, entry.token, entry.expiresAtMs)
                }
                refreshCombinedStatus()
            }
            WorkspaceAuthScope.DRIVE_ONLY -> {
                driveTokenCache.set(entry)
                ConnectorTokenVault.put(VAULT_DRIVE, entry.token, entry.expiresAtMs)
                _status.value = GoogleWorkspaceAuthStatus.CONNECTED
            }
            WorkspaceAuthScope.COLAB_ONLY -> {
                colabTokenCache.set(entry)
                ConnectorTokenVault.put(VAULT_COLAB, entry.token, entry.expiresAtMs)
                _status.value = GoogleWorkspaceAuthStatus.CONNECTED
            }
            WorkspaceAuthScope.TASKS -> {
                taskTokenCache.set(entry)
                ConnectorTokenVault.put(VAULT_TASKS, entry.token, entry.expiresAtMs)
                if (grantedScopes.isNullOrEmpty() || SCOPE_DRIVE_FILE in grantedScopes) {
                    driveTokenCache.set(entry)
                    ConnectorTokenVault.put(VAULT_DRIVE, entry.token, entry.expiresAtMs)
                }
                _taskStatus.value = GoogleWorkspaceAuthStatus.CONNECTED
                refreshCombinedStatus()
            }
        }
    }

    private fun refreshCombinedStatus() {
        val now = System.currentTimeMillis()
        val hasAny = listOf(tokenCache.get(), driveTokenCache.get(), colabTokenCache.get())
            .any { it?.isValid(now) == true }
        _status.value = if (hasAny) GoogleWorkspaceAuthStatus.CONNECTED else GoogleWorkspaceAuthStatus.DISCONNECTED
    }

    private fun refreshStatusAfterFailure(scope: WorkspaceAuthScope) {
        if (scope == WorkspaceAuthScope.TASKS) {
            val valid = taskTokenCache.get()?.isValid(System.currentTimeMillis()) == true
            _taskStatus.value = if (valid) GoogleWorkspaceAuthStatus.CONNECTED else GoogleWorkspaceAuthStatus.DISCONNECTED
        } else {
            refreshCombinedStatus()
        }
    }

    private fun formatAuthError(e: Exception, scope: WorkspaceAuthScope): String {
        val apiCode = (e as? ApiException)?.statusCode
        return when (apiCode) {
            CommonStatusCodes.DEVELOPER_ERROR ->
                "Google OAuth isn't configured for this app signature/package (code 10). Check SHA-1/SHA-256 and OAuth client settings in Google Cloud Console."
            CommonStatusCodes.NETWORK_ERROR ->
                "Network error while connecting to Google. Check your connection and try again."
            CommonStatusCodes.SIGN_IN_REQUIRED ->
                "Please sign in with your Google account first."
            CommonStatusCodes.CANCELED ->
                "Google authorization was cancelled."
            else -> {
                val hint = if (scope == WorkspaceAuthScope.COLAB_ONLY) {
                    "Make sure the Colaboratory API and scope are enabled in Google Cloud Console."
                } else {
                    "Google Workspace authorization is unavailable on this device."
                }
                e.localizedMessage?.takeIf { it.isNotBlank() } ?: hint
            }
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
