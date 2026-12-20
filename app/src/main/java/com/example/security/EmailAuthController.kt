package com.example.security

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

/** Typed failure reasons so the UI can show a localized message instead of raw Firebase text. */
enum class EmailAuthError {
    INVALID_EMAIL,
    WEAK_PASSWORD,
    EMAIL_IN_USE,
    WRONG_CREDENTIALS,
    USER_DISABLED,
    TOO_MANY_REQUESTS,
    NETWORK,
    UNKNOWN
}

sealed interface EmailAuthResult {
    data class Success(val user: AuthenticatedUserInfo) : EmailAuthResult
    data class Failure(val error: EmailAuthError) : EmailAuthResult
}

sealed interface PasswordResetResult {
    /** Also returned when the address is unknown, so the screen never reveals which emails have accounts. */
    data object Sent : PasswordResetResult
    data class Failure(val error: EmailAuthError) : PasswordResetResult
}

/**
 * Real Firebase Authentication Email/Password flows.
 * The signed-in state is owned by [FirebaseParentAuthProvider.observeAuthUser]; nothing is stored locally here.
 */
object EmailAuthController {
    private const val TAG = "EmailAuth"
    const val MIN_PASSWORD_LENGTH = 8

    suspend fun signUp(email: String, password: String, displayName: String?): EmailAuthResult =
        runAuth {
            val auth = Firebase.auth
            val user = auth.createUserWithEmailAndPassword(email.trim(), password).await().user
                ?: return@runAuth EmailAuthResult.Failure(EmailAuthError.UNKNOWN)
            val name = displayName?.trim().orEmpty()
            if (name.isNotEmpty()) {
                runCatching {
                    user.updateProfile(
                        UserProfileChangeRequest.Builder().setDisplayName(name).build()
                    ).await()
                    user.reload().await()
                }.onFailure { AppLog.w(TAG, "Display name update failed: ${it.message}") }
            }
            runCatching { user.sendEmailVerification().await() }
                .onFailure { AppLog.w(TAG, "Verification email failed: ${it.message}") }
            currentUserResult()
        }

    suspend fun signIn(email: String, password: String): EmailAuthResult =
        runAuth {
            val signedIn = Firebase.auth.signInWithEmailAndPassword(email.trim(), password).await().user
            // Refresh the cached profile so an e-mail verified on another device/session counts immediately.
            runCatching { signedIn?.reload()?.await() }
                .onFailure { AppLog.w(TAG, "Post-sign-in reload failed: ${it.message}") }
            currentUserResult()
        }

    suspend fun sendPasswordReset(email: String): PasswordResetResult =
        try {
            Firebase.auth.sendPasswordResetEmail(email.trim()).await()
            PasswordResetResult.Sent
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            when (val mapped = mapEmailAuthException(e)) {
                // Firebase may report an unknown address; answer the same way as for a known one.
                EmailAuthError.WRONG_CREDENTIALS -> PasswordResetResult.Sent
                else -> {
                    AppLog.w(TAG, "Password reset failed: ${e.message}")
                    PasswordResetResult.Failure(mapped)
                }
            }
        }

    /** Refreshes the cached Firebase user (e.g. after the person tapped the verification link). */
    suspend fun reloadCurrentUser() {
        val user = runCatching { Firebase.auth.currentUser }.getOrNull() ?: return
        try {
            user.reload().await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w(TAG, "User reload failed: ${e.message}")
        }
    }

    suspend fun resendVerificationEmail(): Boolean {
        val user = runCatching { Firebase.auth.currentUser }.getOrNull() ?: return false
        return try {
            user.sendEmailVerification().await()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w(TAG, "Resend verification failed: ${e.message}")
            false
        }
    }

    private fun currentUserResult(): EmailAuthResult {
        val user = FirebaseParentAuthProvider().currentUser()
        return if (user != null) EmailAuthResult.Success(user)
        else EmailAuthResult.Failure(EmailAuthError.UNKNOWN)
    }

    private suspend fun runAuth(block: suspend () -> EmailAuthResult): EmailAuthResult =
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w(TAG, "Email auth failed: ${e.javaClass.simpleName}: ${e.message}")
            EmailAuthResult.Failure(mapEmailAuthException(e))
        }
}

/** Pure mapping, kept top-level so it can be unit tested without a Firebase instance. */
fun mapEmailAuthException(e: Throwable): EmailAuthError = when (e) {
    is FirebaseAuthWeakPasswordException -> EmailAuthError.WEAK_PASSWORD
    is FirebaseAuthUserCollisionException -> EmailAuthError.EMAIL_IN_USE
    is FirebaseAuthInvalidUserException -> when (e.errorCode) {
        "ERROR_USER_DISABLED" -> EmailAuthError.USER_DISABLED
        else -> EmailAuthError.WRONG_CREDENTIALS
    }
    is FirebaseAuthInvalidCredentialsException -> when (e.errorCode) {
        "ERROR_INVALID_EMAIL" -> EmailAuthError.INVALID_EMAIL
        else -> EmailAuthError.WRONG_CREDENTIALS
    }
    is FirebaseTooManyRequestsException -> EmailAuthError.TOO_MANY_REQUESTS
    is FirebaseNetworkException -> EmailAuthError.NETWORK
    else -> EmailAuthError.UNKNOWN
}
