package com.example.security

import com.google.firebase.appcheck.FirebaseAppCheck
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

/** Client-side gate: AI calls only proceed when a valid App Check token can be obtained. */
object AiAppCheckGuard {
    suspend fun require() {
        try {
            FirebaseAppCheck.getInstance().getAppCheckToken(false).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw IllegalStateException("App Check token unavailable", e)
        }
    }
}
