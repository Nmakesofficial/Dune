package com.example.security

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.fragment.app.FragmentActivity
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Module 1: Firebase Authentication Provider (Google and Email/Password).
 * Never uses anonymous auth. Email/password flows live in [EmailAuthController].
 */
class FirebaseParentAuthProvider : ParentAuthProvider {
    private fun authOrNull(): FirebaseAuth? {
        if (runCatching { FirebaseApp.getInstance() }.isFailure) return null
        return runCatching { Firebase.auth }.getOrNull()
    }

    override fun currentUser(): AuthenticatedUserInfo? {
        val u = authOrNull()?.let { runCatching { it.currentUser }.getOrNull() } ?: return null
        val email = u.email?.trim().orEmpty()
        val rawPhoto = u.photoUrl?.toString()
            ?: u.providerData.firstOrNull {
                it.providerId == GoogleAuthProvider.PROVIDER_ID && it.photoUrl != null
            }?.photoUrl?.toString()
            ?: u.providerData.firstOrNull { it.photoUrl != null }?.photoUrl?.toString()
        val photoUrl = com.example.model.AccountProfile.normalizePhotoUrl(rawPhoto).ifBlank { null }
        return AuthenticatedUserInfo(
            uid = u.uid,
            email = email,
            emailVerified = u.isEmailVerified,
            displayName = u.displayName?.takeIf { it.isNotBlank() }
                ?: email.substringBefore('@').ifBlank { "Parent" },
            photoUrl = photoUrl
        )
    }

    override fun observeAuthUser(): Flow<AuthenticatedUserInfo?> = callbackFlow {
        val auth = authOrNull()
        if (auth == null) {
            trySend(null)
            close()
            return@callbackFlow
        }
        val listener = FirebaseAuth.AuthStateListener {
            trySend(currentUser())
        }
        trySend(currentUser())
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }
}

/**
 * Jetpack Credential Manager helper for Google Sign-In:
 * - Strictly ONE credential option per GetCredentialRequest (API 36 bottom-sheet safety).
 * - Separate catch for GetCredentialCancellationException with diagnostic Log.w.
 * - NonCancellable cleanup on sign-out.
 */
object GoogleSignInController {

    fun attemptSilentAutoSignIn(
        context: Context,
        scope: CoroutineScope,
        onAuthSuccess: (AuthenticatedUserInfo) -> Unit,
        onUnauthenticated: () -> Unit
    ) {
        val existing = FirebaseParentAuthProvider().currentUser()
        if (existing != null) {
            onAuthSuccess(existing)
            return
        }
        val clientId = resolveDefaultWebClientId(context)
        if (clientId == null) {
            onUnauthenticated()
            return
        }
        val credentialManager = CredentialManager.create(context)
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(true)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        scope.launch {
            try {
                val result = credentialManager.getCredential(context, request)
                val cred = result.credential
                if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val googleCred = GoogleIdTokenCredential.createFrom(cred.data)
                    val token = googleCred.idToken
                    val credPhoto = com.example.model.AccountProfile
                        .normalizePhotoUrl(googleCred.profilePictureUri?.toString())
                        .ifBlank { null }
                    Firebase.auth.signInWithCredential(
                        GoogleAuthProvider.getCredential(token, null)
                    ).await()
                    val user = FirebaseParentAuthProvider().currentUser()?.let { info ->
                        if (info.photoUrl.isNullOrBlank() && credPhoto != null) info.copy(photoUrl = credPhoto) else info
                    }
                    if (user != null) onAuthSuccess(user) else onUnauthenticated()
                } else {
                    onUnauthenticated()
                }
            } catch (_: Exception) {
                onUnauthenticated()
            }
        }
    }

    fun launchInteractiveGoogleSignIn(
        context: Context,
        scope: CoroutineScope,
        onAuthSuccess: (AuthenticatedUserInfo) -> Unit,
        onAuthCancelled: () -> Unit,
        onAuthError: (String) -> Unit
    ) {
        val activity = context.findActivity()
        if (activity == null) {
            onAuthError("Unable to locate foreground activity for Google Sign-In.")
            return
        }
        val clientId = resolveDefaultWebClientId(context)
        if (clientId == null) {
            onAuthError("Google Sign-In configuration missing: default_web_client_id not found.")
            return
        }
        val credentialManager = CredentialManager.create(activity)
        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()

        scope.launch {
            try {
                val result = credentialManager.getCredential(activity, request)
                val cred = result.credential
                if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val googleCred = GoogleIdTokenCredential.createFrom(cred.data)
                    val token = googleCred.idToken
                    val credPhoto = com.example.model.AccountProfile
                        .normalizePhotoUrl(googleCred.profilePictureUri?.toString())
                        .ifBlank { null }
                    Firebase.auth.signInWithCredential(
                        GoogleAuthProvider.getCredential(token, null)
                    ).await()
                    val user = FirebaseParentAuthProvider().currentUser()?.let { info ->
                        if (info.photoUrl.isNullOrBlank() && credPhoto != null) info.copy(photoUrl = credPhoto) else info
                    }
                    if (user != null) {
                        onAuthSuccess(user)
                    } else {
                        onAuthError("Sign-in finished without an active Firebase user.")
                    }
                } else {
                    onAuthError("Unexpected credential type returned by Google Sign-In.")
                }
            } catch (e: GetCredentialCancellationException) {
                AppLog.w("Auth", "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
                onAuthCancelled()
            } catch (e: Exception) {
                AppLog.e("Auth", "Google Sign-In failed", e)
                onAuthError(e.localizedMessage ?: "Google Sign-In failed.")
            }
        }
    }

    sealed interface GoogleReauthResult {
        data object Success : GoogleReauthResult
        data object Cancelled : GoogleReauthResult
        data object NoSignedInUser : GoogleReauthResult
        data class Failed(val message: String) : GoogleReauthResult
    }

    /**
     * Re-authenticates the currently signed-in Firebase user using Google Credential Manager
     * so sensitive operations like account deletion satisfy Firebase's recent-login requirement.
     */
    suspend fun reauthenticateCurrentUser(activity: Activity): GoogleReauthResult {
        val firebaseUser = runCatching { Firebase.auth.currentUser }.getOrNull()
            ?: return GoogleReauthResult.NoSignedInUser
        val usesGoogle = firebaseUser.providerData.any { it.providerId == GoogleAuthProvider.PROVIDER_ID }
        val usesPassword = firebaseUser.providerData.any { it.providerId == EmailAuthProvider.PROVIDER_ID }
        if (usesPassword && !usesGoogle) {
            // Email/password accounts cannot be re-verified through Google; a fresh sign-in resets the
            // recent-login window, after which deletion can be retried.
            return GoogleReauthResult.Failed(
                "Please sign out and sign in again with your email and password, then retry."
            )
        }
        val clientId = resolveDefaultWebClientId(activity)
            ?: return GoogleReauthResult.Failed(
                "Google Sign-In configuration missing: default_web_client_id not found."
            )
        val credentialManager = CredentialManager.create(activity)
        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()

        return try {
            val result = credentialManager.getCredential(activity, request)
            val cred = result.credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                val firebaseCred = GoogleAuthProvider.getCredential(token, null)
                firebaseUser.reauthenticate(firebaseCred).await()
                GoogleReauthResult.Success
            } else {
                GoogleReauthResult.Failed("Unexpected credential type returned during Google verification.")
            }
        } catch (e: GetCredentialCancellationException) {
            AppLog.w("Auth", "Google re-authentication cancelled by user: ${e.message}", e)
            GoogleReauthResult.Cancelled
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.e("Auth", "Google re-authentication failed", e)
            GoogleReauthResult.Failed(e.localizedMessage ?: "Google verification failed.")
        }
    }

    fun signOut(
        context: Context,
        scope: CoroutineScope,
        beforeFirebaseSignOut: suspend () -> Unit = {},
        onComplete: () -> Unit = {}
    ) {
        val credentialManager = CredentialManager.create(context.applicationContext)
        scope.launch {
            withContext(NonCancellable) {
                try {
                    beforeFirebaseSignOut()
                    credentialManager.clearCredentialState(ClearCredentialStateRequest())
                } catch (e: Exception) {
                    AppLog.w("Auth", "Failed to clear credential state: ${e.message}")
                } finally {
                    runCatching { Firebase.auth.signOut() }
                    onComplete()
                }
            }
        }
    }

    @Suppress("DiscouragedApi")
    private fun resolveDefaultWebClientId(context: Context): String? {
        val resId = context.resources.getIdentifier(
            "default_web_client_id",
            "string",
            context.packageName
        )
        if (resId == 0) return null
        return runCatching { context.getString(resId) }.getOrNull()?.takeIf { it.isNotBlank() }
    }
}

/**
 * Module 3: Real Native Android BiometricPrompt Authorization.
 * - Requires BIOMETRIC_STRONG ONLY — never silently falls back to weak biometrics, PIN, or email.
 * - Binds every cryptographic signature directly to a CryptoObject unlocked by the OS prompt.
 * - Never reads, stores, or transmits fingerprint images or biometric templates.
 */
class AndroidBiometricAuthorizer(
    private val context: Context,
    private val keyManager: SecureKeyManager
) : BiometricAuthorizer {

    override fun checkStrongBiometricAvailability(): BiometricAvailability {
        val bm = BiometricManager.from(context.applicationContext)
        val status = bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG)
        return when (status) {
            BiometricManager.BIOMETRIC_SUCCESS -> BiometricAvailability(
                strongAvailable = true,
                enrolled = true,
                statusCode = "BIOMETRIC_SUCCESS",
                messageAr = "المصادقة الحيوية القوية جاهزة ومُفعَّلة على هذا الجهاز.",
                messageEn = "Strong biometric authentication is available and ready."
            )
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BiometricAvailability(
                strongAvailable = false,
                enrolled = false,
                statusCode = "NONE_ENROLLED",
                messageAr = "لم يتم تسجيل بصمة قوية في إعدادات أندرويد. سجّل بصمة قوية أولاً — لن يتم التراجع تلقائياً لطريقة أضعف.",
                messageEn = "No strong biometric is enrolled in Android Settings. Enroll a strong biometric first — weaker fallback is blocked."
            )
            BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> BiometricAvailability(
                strongAvailable = false,
                enrolled = false,
                statusCode = "NO_HARDWARE",
                messageAr = "هذا الجهاز لا يحتوي على مستشعر حيوي قوي يدعم Android Keystore.",
                messageEn = "This device does not have strong biometric hardware required for parent key protection."
            )
            BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> BiometricAvailability(
                strongAvailable = false,
                enrolled = false,
                statusCode = "HW_UNAVAILABLE",
                messageAr = "المستشعر الحيوي غير متاح حالياً. حاول مرة أخرى لاحقاً.",
                messageEn = "Biometric hardware is currently unavailable. Try again shortly."
            )
            BiometricManager.BIOMETRIC_ERROR_SECURITY_UPDATE_REQUIRED -> BiometricAvailability(
                strongAvailable = false,
                enrolled = false,
                statusCode = "SECURITY_UPDATE_REQUIRED",
                messageAr = "يلزم تحديث أمني للنظام قبل استخدام المصادقة الحيوية القوية.",
                messageEn = "A system security update is required before strong biometrics can be used."
            )
            else -> BiometricAvailability(
                strongAvailable = false,
                enrolled = false,
                statusCode = "UNAVAILABLE_$status",
                messageAr = "المصادقة الحيوية القوية غير مدعومة على هذا الجهاز.",
                messageEn = "Strong biometric authentication is not supported on this device."
            )
        }
    }

    /**
     * Launches the native OS [BiometricPrompt] bound to a real Android Keystore ECDSA P-256
     * [BiometricPrompt.CryptoObject] so the user's fresh biometric authentication signs [dataToSign].
     */
    fun authenticateAndSign(
        hostContext: Context,
        title: String,
        subtitle: String,
        negativeButtonText: String,
        dataToSign: ByteArray,
        createKeyIfMissing: Boolean,
        onResult: (BiometricSignResult) -> Unit
    ) {
        val availability = checkStrongBiometricAvailability()
        if (!availability.strongAvailable) {
            onResult(BiometricSignResult.Unavailable(availability.messageAr, availability.messageEn))
            return
        }

        val fragmentActivity = hostContext.findFragmentActivity()
        if (fragmentActivity == null) {
            onResult(
                BiometricSignResult.Failed(
                    "تعذّر فتح نافذة المصادقة الحيوية للنظام من هذه الشاشة.",
                    "Could not open Android BiometricPrompt from the current Activity host."
                )
            )
            return
        }

        if (createKeyIfMissing && !keyManager.hasParentSigningKey()) {
            when (val created = keyManager.getOrCreateParentSigningKey()) {
                is KeyCreationResult.Failed -> {
                    onResult(BiometricSignResult.Failed(created.messageAr, created.messageEn))
                    return
                }
                is KeyCreationResult.Ready -> Unit
            }
        }

        val signature = when (val init = keyManager.initBiometricSignature()) {
            is SignatureInitResult.Ready -> init.signature
            SignatureInitResult.KeyMissing -> {
                onResult(
                    BiometricSignResult.Failed(
                        "مفتاح ولي الأمر غير موجود على هذا الجهاز. أعد التهيئة عبر إجراء الاسترداد الموثّق.",
                        "Parent signing key is missing on this device. Use high-assurance recovery if replacing a device."
                    )
                )
                return
            }
            SignatureInitResult.KeyPermanentlyInvalidated -> {
                onResult(
                    BiometricSignResult.KeyInvalidated(
                        "تغيّرت البصمات المسجّلة في الجهاز وتم إبطال مفتاح التوقيع تلقائياً لحمايتك. أعد التوثيق عبر إجراء الاسترداد.",
                        "Device biometric enrollment changed and Android invalidated the signing key for your protection. Complete recovery to re-key."
                    )
                )
                return
            }
            is SignatureInitResult.Error -> {
                onResult(BiometricSignResult.Failed(init.messageAr, init.messageEn))
                return
            }
        }

        val pubKey = keyManager.exportPublicKeyBase64()
        if (pubKey.isNullOrBlank()) {
            onResult(
                BiometricSignResult.Failed(
                    "تعذّر التحقق من المفتاح العام المرتبط بالجهاز.",
                    "Could not verify the device public key."
                )
            )
            return
        }
        val hwBacked = keyManager.isKeyHardwareBacked()
        val executor = ContextCompat.getMainExecutor(fragmentActivity)

        val prompt = BiometricPrompt(
            fragmentActivity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    val unlockedSig = result.cryptoObject?.signature
                    if (unlockedSig == null) {
                        onResult(
                            BiometricSignResult.Failed(
                                "لم يتم إرفاق عنصر التوقيع المشفّر من النظام.",
                                "System did not return the unlocked cryptographic signature object."
                            )
                        )
                        return
                    }
                    runCatching {
                        unlockedSig.update(dataToSign)
                        val sigBytes = unlockedSig.sign()
                        CanonicalSecurityCodec.encodeBase64(sigBytes)
                    }.fold(
                        onSuccess = { b64 ->
                            onResult(
                                BiometricSignResult.Signed(
                                    signatureBase64 = b64,
                                    publicKeyBase64 = pubKey,
                                    hardwareBacked = hwBacked
                                )
                            )
                        },
                        onFailure = { err ->
                            onResult(
                                BiometricSignResult.Failed(
                                    "فشل توقيع العملية: ${err.localizedMessage ?: "خطأ تشفير"}",
                                    "Failed to sign operation payload: ${err.localizedMessage ?: "Crypto error"}"
                                )
                            )
                        }
                    )
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    when (errorCode) {
                        BiometricPrompt.ERROR_USER_CANCELED,
                        BiometricPrompt.ERROR_NEGATIVE_BUTTON,
                        BiometricPrompt.ERROR_CANCELED -> onResult(BiometricSignResult.Cancelled)
                        BiometricPrompt.ERROR_NO_BIOMETRICS,
                        BiometricPrompt.ERROR_HW_NOT_PRESENT,
                        BiometricPrompt.ERROR_HW_UNAVAILABLE -> onResult(
                            BiometricSignResult.Unavailable(
                                "المصادقة الحيوية القوية غير متاحة: $errString",
                                "Strong biometric unavailable: $errString"
                            )
                        )
                        else -> onResult(
                            BiometricSignResult.Failed(
                                "تعذّر التحقق الحيوي: $errString",
                                "Biometric verification failed: $errString"
                            )
                        )
                    }
                }
            }
        )

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .setNegativeButtonText(negativeButtonText)
            .setConfirmationRequired(true)
            .build()

        prompt.authenticate(promptInfo, BiometricPrompt.CryptoObject(signature))
    }
}

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

tailrec fun Context.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
}
