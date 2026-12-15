package com.example.security

import android.app.Activity
import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import com.example.R
import com.example.data.PreferencesRepository
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

sealed interface AccountDeletionOutcome {
    data class Deleted(
        val cloudRecordDeleted: Boolean,
        val partialCloudCleanupNotice: Boolean
    ) : AccountDeletionOutcome

    data object Cancelled : AccountDeletionOutcome
    data object AdminAccountProtected : AccountDeletionOutcome
    data class ReauthFailed(val message: String) : AccountDeletionOutcome
    data class Error(val message: String) : AccountDeletionOutcome
}

sealed interface CloudAccountDeleteResult {
    data object Deleted : CloudAccountDeleteResult
    data object NotFound : CloudAccountDeleteResult
    data object AdminProtected : CloudAccountDeleteResult
    data object PermissionDenied : CloudAccountDeleteResult
    data class Failed(val error: Throwable) : CloudAccountDeleteResult
}

sealed interface AuthDeleteResult {
    data object Deleted : AuthDeleteResult
    data object RecentLoginRequired : AuthDeleteResult
    data class Failed(val error: Throwable) : AuthDeleteResult
}

interface AccountAuthGateway {
    fun currentUid(): String?
    fun isSignInRecent(maxAgeMs: Long, nowMs: Long = System.currentTimeMillis()): Boolean
    suspend fun reauthenticate(): GoogleSignInController.GoogleReauthResult
    suspend fun deleteCurrentUser(): AuthDeleteResult
    suspend fun clearSessionCredentials()
}

interface AccountCloudGateway {
    suspend fun deleteOwnUserAccount(uid: String): CloudAccountDeleteResult
}

interface AccountLocalDataWiper {
    suspend fun wipeAllLocalUserData()
}

/**
 * Pure, unit-testable coordinator for Play-compliant in-app account deletion.
 * Ordering guarantees:
 * 1) Re-authenticates proactively before touching cloud documents if the session is stale.
 * 2) Deletes the Firestore `/userAccounts/{uid}` record while `request.auth.uid == uid` is active.
 * 3) Detaches active Firestore snapshot listeners before deleting the Firebase Auth user.
 * 4) Deletes Firebase Auth user (re-authenticating + retrying once on RecentLoginRequiredException).
 * 5) Wipes local DataStore preferences, parental policy cache, and clears Credential Manager state.
 */
class AccountDeletionCoordinator(
    private val authGateway: AccountAuthGateway,
    private val cloudGateway: AccountCloudGateway,
    private val localDataWiper: AccountLocalDataWiper,
    private val recentSignInWindowMs: Long = DEFAULT_RECENT_SIGN_IN_WINDOW_MS
) {
    suspend fun deleteAccount(
        detachCloudListeners: suspend () -> Unit,
        onResetUiState: () -> Unit
    ): AccountDeletionOutcome {
        val uid = authGateway.currentUid()?.takeIf { it.isNotBlank() }
        if (uid == null) {
            // Local-only session (not signed into Firebase Auth)
            withContext(NonCancellable) {
                runCatching { detachCloudListeners() }
                localDataWiper.wipeAllLocalUserData()
                authGateway.clearSessionCredentials()
            }
            onResetUiState()
            return AccountDeletionOutcome.Deleted(
                cloudRecordDeleted = false,
                partialCloudCleanupNotice = false
            )
        }

        // Proactively refresh Google credentials if sign-in is older than the safe window,
        // so we never delete /userAccounts/{uid} only to fail Firebase Auth deletion afterwards.
        if (!authGateway.isSignInRecent(recentSignInWindowMs)) {
            when (val reauth = authGateway.reauthenticate()) {
                GoogleSignInController.GoogleReauthResult.Success -> Unit
                GoogleSignInController.GoogleReauthResult.Cancelled ->
                    return AccountDeletionOutcome.Cancelled
                GoogleSignInController.GoogleReauthResult.NoSignedInUser ->
                    return AccountDeletionOutcome.Error("No active Firebase user found.")
                is GoogleSignInController.GoogleReauthResult.Failed ->
                    return AccountDeletionOutcome.ReauthFailed(reauth.message)
            }
        }

        // Delete /userAccounts/{uid} while still authenticated and before FirebaseAuth.user.delete()
        val cloudRecordDeleted = when (val cloudRes = cloudGateway.deleteOwnUserAccount(uid)) {
            CloudAccountDeleteResult.Deleted -> true
            CloudAccountDeleteResult.NotFound -> false
            CloudAccountDeleteResult.AdminProtected ->
                return AccountDeletionOutcome.AdminAccountProtected
            CloudAccountDeleteResult.PermissionDenied ->
                return AccountDeletionOutcome.Error(
                    "Account record deletion was denied by Firestore security rules."
                )
            is CloudAccountDeleteResult.Failed ->
                return AccountDeletionOutcome.Error(
                    cloudRes.error.localizedMessage ?: "Failed to remove cloud account record."
                )
        }

        // Detach listeners cleanly before deleting auth user to prevent spurious PERMISSION_DENIED errors
        withContext(NonCancellable) {
            runCatching { detachCloudListeners() }
        }

        var authDelete = authGateway.deleteCurrentUser()
        if (authDelete is AuthDeleteResult.RecentLoginRequired) {
            when (val reauth = authGateway.reauthenticate()) {
                GoogleSignInController.GoogleReauthResult.Success -> {
                    authDelete = authGateway.deleteCurrentUser()
                }
                GoogleSignInController.GoogleReauthResult.Cancelled ->
                    return AccountDeletionOutcome.Cancelled
                GoogleSignInController.GoogleReauthResult.NoSignedInUser ->
                    authDelete = AuthDeleteResult.Deleted
                is GoogleSignInController.GoogleReauthResult.Failed ->
                    return AccountDeletionOutcome.ReauthFailed(reauth.message)
            }
        }

        when (authDelete) {
            AuthDeleteResult.Deleted -> Unit
            AuthDeleteResult.RecentLoginRequired ->
                return AccountDeletionOutcome.ReauthFailed(
                    "Please sign in with Google again before deleting your account."
                )
            is AuthDeleteResult.Failed ->
                return AccountDeletionOutcome.Error(
                    authDelete.error.localizedMessage ?: "Failed to delete Firebase Auth account."
                )
        }

        withContext(NonCancellable) {
            localDataWiper.wipeAllLocalUserData()
            authGateway.clearSessionCredentials()
        }
        onResetUiState()

        return AccountDeletionOutcome.Deleted(
            cloudRecordDeleted = cloudRecordDeleted,
            partialCloudCleanupNotice = true
        )
    }

    companion object {
        const val DEFAULT_RECENT_SIGN_IN_WINDOW_MS: Long = 4 * 60 * 1000L
    }
}

object FirebaseAccountDeletionExecutor {

    suspend fun deleteCurrentAccount(
        activity: Activity,
        detachCloudListeners: suspend () -> Unit,
        onResetUiState: () -> Unit
    ): AccountDeletionOutcome {
        val appContext = activity.applicationContext
        val coordinator = AccountDeletionCoordinator(
            authGateway = FirebaseAccountAuthGateway(activity, appContext),
            cloudGateway = FirestoreAccountCloudGateway(appContext),
            localDataWiper = AndroidLocalDataWiper(appContext)
        )
        return coordinator.deleteAccount(
            detachCloudListeners = detachCloudListeners,
            onResetUiState = onResetUiState
        )
    }

    private class FirebaseAccountAuthGateway(
        private val activity: Activity,
        private val appContext: Context
    ) : AccountAuthGateway {

        override fun currentUid(): String? =
            runCatching { Firebase.auth.currentUser?.uid }.getOrNull()?.takeIf { it.isNotBlank() }

        override fun isSignInRecent(maxAgeMs: Long, nowMs: Long): Boolean {
            val lastSignInMs = runCatching {
                Firebase.auth.currentUser?.metadata?.lastSignInTimestamp ?: 0L
            }.getOrDefault(0L)
            if (lastSignInMs <= 0L) return false
            val age = nowMs - lastSignInMs
            return age in 0L..maxAgeMs
        }

        override suspend fun reauthenticate(): GoogleSignInController.GoogleReauthResult =
            GoogleSignInController.reauthenticateCurrentUser(activity)

        override suspend fun deleteCurrentUser(): AuthDeleteResult {
            val user = runCatching { Firebase.auth.currentUser }.getOrNull()
                ?: return AuthDeleteResult.Deleted
            return try {
                user.delete().await()
                AuthDeleteResult.Deleted
            } catch (e: CancellationException) {
                throw e
            } catch (_: FirebaseAuthRecentLoginRequiredException) {
                AuthDeleteResult.RecentLoginRequired
            } catch (e: Exception) {
                AuthDeleteResult.Failed(e)
            }
        }

        override suspend fun clearSessionCredentials() {
            runCatching {
                CredentialManager.create(appContext)
                    .clearCredentialState(ClearCredentialStateRequest())
            }.onFailure { err ->
                AppLog.w("AccountDelete", "Failed to clear credential state: ${err.message}")
            }
            runCatching { Firebase.auth.signOut() }
        }
    }

    private class FirestoreAccountCloudGateway(
        context: Context
    ) : AccountCloudGateway {
        private val db: FirebaseFirestore? by lazy {
            runCatching {
                FirebaseFirestore.getInstance(
                    context.getString(R.string.firestore_database_id)
                )
            }.getOrNull()
        }

        override suspend fun deleteOwnUserAccount(uid: String): CloudAccountDeleteResult {
            val firestore = db ?: return CloudAccountDeleteResult.NotFound
            val docRef = firestore.collection("userAccounts").document(uid)
            val path = "userAccounts/$uid"
            return try {
                val snap = docRef.get().await()
                if (!snap.exists()) {
                    return CloudAccountDeleteResult.NotFound
                }
                val roleRaw = snap.getString("role")?.trim().orEmpty()
                if (roleRaw.equals(AccountRole.ADMIN.name, ignoreCase = true)) {
                    return CloudAccountDeleteResult.AdminProtected
                }
                docRef.delete().await()
                CloudAccountDeleteResult.Deleted
            } catch (e: CancellationException) {
                throw e
            } catch (e: FirebaseFirestoreException) {
                if (e.code == FirebaseFirestoreException.Code.NOT_FOUND) {
                    CloudAccountDeleteResult.NotFound
                } else {
                    handleFirestoreError(e, OperationType.DELETE, path)
                    if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        CloudAccountDeleteResult.PermissionDenied
                    } else {
                        CloudAccountDeleteResult.Failed(e)
                    }
                }
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.DELETE, path)
                CloudAccountDeleteResult.Failed(e)
            }
        }
    }

    private class AndroidLocalDataWiper(
        private val appContext: Context
    ) : AccountLocalDataWiper {
        override suspend fun wipeAllLocalUserData() {
            runCatching { PreferencesRepository(appContext).clearAllUserData() }
                .onFailure { AppLog.w("AccountDelete", "Failed clearing preferences: ${it.message}") }
            runCatching { DataStorePolicySyncStore(appContext).clearLocalEnrollment() }
                .onFailure { AppLog.w("AccountDelete", "Failed clearing policy cache: ${it.message}") }
            runCatching { appContext.cacheDir?.resolve("gemini_images")?.deleteRecursively() }
            runCatching { com.example.data.AppAnalytics.resetData() }
        }
    }
}
