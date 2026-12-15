package com.example.security

import android.content.Context
import androidx.compose.runtime.Immutable
import com.example.BuildConfig
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import com.google.firebase.functions.FirebaseFunctions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Locale

enum class AccountApprovalStatus {
    PENDING,
    APPROVED,
    REJECTED,
    SUSPENDED,
    BANNED;

    companion object {
        fun fromRaw(raw: String?): AccountApprovalStatus =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: PENDING
    }
}

enum class ImageSubscriptionPlan(val dailyLimit: Int) {
    FREE(20), PRO(20), MAX(45);

    companion object {
        fun fromRaw(raw: String?): ImageSubscriptionPlan =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: FREE
    }
}

enum class AccountRole {
    USER,
    ADMIN;

    companion object {
        fun fromRaw(raw: String?): AccountRole =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: USER
    }
}

@Immutable
data class UserAccountRecord(
    val uid: String,
    val email: String,
    val emailLower: String,
    val displayName: String,
    val status: AccountApprovalStatus,
    val role: AccountRole,
    val statusNote: String = "",
    val createdAtEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L,
    val lastSignInAtEpochMs: Long = 0L,
    val reviewedByEmail: String? = null,
    val reviewedAtEpochMs: Long? = null,
    val imagePlan: ImageSubscriptionPlan = ImageSubscriptionPlan.FREE,
    val dailyImageLimit: Int = ImageSubscriptionPlan.FREE.dailyLimit,
    val imageGenerationEnabled: Boolean = true
)

/**
 * Optional non-authoritative build-config lookup for ADMIN_EMAIL supplied via .env.
 * Authorization is enforced server-side via Firebase Auth custom claims (`admin: true`)
 * or server-provisioned `/admins/{uid}` documents in Firestore.
 */
object AdminAccessConfig {
    private const val PLACEHOLDER_EMAIL = "admin@example.com"

    fun configuredAdminEmail(): String? {
        val raw = BuildConfig.ADMIN_EMAIL.trim().lowercase(Locale.ROOT)
        if (raw.isEmpty() || raw == PLACEHOLDER_EMAIL || !raw.contains("@")) {
            return null
        }
        return raw
    }

    fun isVerifiedAdmin(user: AuthenticatedUserInfo?): Boolean = false

    fun isVerifiedAdmin(email: String?, isEmailVerified: Boolean): Boolean = false
}

/** Seam used by [AdminViewModel]; lets tests supply an in-memory implementation instead of Firestore. */
interface AdminRepository {
    suspend fun isServerVerifiedAdmin(uid: String): Boolean
    suspend fun syncSignedInUser(user: AuthenticatedUserInfo): Result<UserAccountRecord>
    fun observeOwnAccount(uid: String): Flow<UserAccountRecord?>
    fun observeAllAccounts(): Flow<List<UserAccountRecord>>
    suspend fun updateUserStatus(
        targetUid: String,
        newStatus: AccountApprovalStatus,
        note: String,
        adminEmail: String
    ): Result<Unit>
    suspend fun updateImagePlan(targetUid: String, plan: ImageSubscriptionPlan): Result<Unit>
    suspend fun setImageGenerationEnabled(targetUid: String, enabled: Boolean): Result<Unit>
    suspend fun deleteUserAccount(targetUid: String): Result<Unit>
}

/**
 * Firestore repository managing `/userAccounts/{uid}` for admin-gated user approvals.
 * - Uses the named Firestore database ID from `R.string.firestore_database_id`.
 * - Relies exclusively on verified Google Sign-In sessions.
 * - Uses server timestamps on write and `ServerTimestampBehavior.ESTIMATE` on read.
 * - Logs every Firestore error through `handleFirestoreError(...)`.
 */
class FirestoreAdminRepository(
    private val dbProvider: () -> FirebaseFirestore
) : AdminRepository {
    constructor(db: FirebaseFirestore) : this({ db })

    constructor(context: Context) : this({
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    })

    private val db: FirebaseFirestore
        get() = dbProvider()

    private fun currentUidOrNull(): String? =
        runCatching { Firebase.auth.currentUser?.uid }.getOrNull()?.takeIf { it.isNotBlank() }

    private fun requireVerifiedUid(): String =
        Firebase.auth.currentUser
            ?.takeIf { it.uid.isNotBlank() && it.isEmailVerified }
            ?.uid
            ?: throw IllegalStateException("Verified Google Sign-In is required.")

    /**
     * Checks server-authoritative admin privileges matching `firestore.rules`:
     * 1) Verified Firebase ID token custom claim `admin == true`, OR
     * 2) Server-provisioned `/admins/{uid}` document with `enabled == true`.
     */
    override suspend fun isServerVerifiedAdmin(uid: String): Boolean {
        val firebaseUser = Firebase.auth.currentUser ?: return false
        if (firebaseUser.uid != uid) return false

        return try {
            // Refresh the user's verified-email state and ID token before checking the allowlist.
            firebaseUser.reload().await()
            val refreshedUser = Firebase.auth.currentUser ?: return false
            if (refreshedUser.uid != uid || !refreshedUser.isEmailVerified) {
                AppLog.w("AdminAccess", "Admin verification stopped: account email is not verified.")
                return false
            }
            val token = refreshedUser.getIdToken(true).await()
            if (token.claims["admin"] == true) return true

            val doc = db.collection(ADMINS_COLLECTION).document(uid).get().await()
            val enabled = doc.exists() && doc.getBoolean("enabled") == true
            if (!enabled) AppLog.w("AdminAccess", "Admin allowlist document is missing or disabled.")
            enabled
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.e("AdminAccess", "Could not verify admin allowlist document.", e)
            false
        }
    }

    /**
     * Ensures the signed-in user has a `/userAccounts/{uid}` document.
     * - New non-admin users are always created as `PENDING` / `USER` (also enforced in `firestore.rules`).
     * - Only server-verified admins (`admin` custom claim or `/admins/{uid}`) are created as `APPROVED` / `ADMIN`.
     * - Existing accounts only refresh `displayName`, `lastSignInAt`, and `updatedAt`.
     */
    override suspend fun syncSignedInUser(user: AuthenticatedUserInfo): Result<UserAccountRecord> {
        val uid = user.uid.trim()
        val email = user.email.trim()
        val emailLower = email.lowercase(Locale.ROOT)
        val safeName = user.displayName.trim().ifEmpty { email.substringBefore('@') }.take(120)
        val path = "$COLLECTION/$uid"

        return try {
            requireVerifiedUid()
            val docRef = db.collection(COLLECTION).document(uid)
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val isAdmin = isServerVerifiedAdmin(uid)
                val payload = mutableMapOf<String, Any?>(
                    "uid" to uid,
                    "email" to email,
                    "emailLower" to emailLower,
                    "displayName" to safeName,
                    "status" to if (isAdmin) AccountApprovalStatus.APPROVED.name else AccountApprovalStatus.PENDING.name,
                    "role" to if (isAdmin) AccountRole.ADMIN.name else AccountRole.USER.name,
                    "imagePlan" to ImageSubscriptionPlan.FREE.name,
                    "dailyImageLimit" to ImageSubscriptionPlan.FREE.dailyLimit,
                    "imageGenerationEnabled" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                    "lastSignInAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
                val created = docRef.get().await()
                Result.success(
                    created.toUserAccountRecord() ?: UserAccountRecord(
                        uid = uid,
                        email = email,
                        emailLower = emailLower,
                        displayName = safeName,
                        status = if (isAdmin) AccountApprovalStatus.APPROVED else AccountApprovalStatus.PENDING,
                        role = if (isAdmin) AccountRole.ADMIN else AccountRole.USER,
                        createdAtEpochMs = System.currentTimeMillis(),
                        updatedAtEpochMs = System.currentTimeMillis(),
                        lastSignInAtEpochMs = System.currentTimeMillis()
                    )
                )
            } else {
                val heartbeat = mapOf<String, Any>(
                    "displayName" to safeName,
                    "lastSignInAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                runCatching { docRef.update(heartbeat).await() }
                    .onFailure { err ->
                        if (err is CancellationException) throw err
                        handleFirestoreError(err, OperationType.UPDATE, path)
                    }
                val record = existing.toUserAccountRecord()?.copy(displayName = safeName)
                    ?: throw IllegalStateException("Malformed user account record.")
                Result.success(record)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override fun observeOwnAccount(uid: String): Flow<UserAccountRecord?> = flow {
        val activeUid = requireVerifiedUid()
        val path = "$COLLECTION/$uid"
        emitAll(
            db.collection(COLLECTION)
                .document(uid)
                .snapshots()
                .map { snap -> if (snap.exists()) snap.toUserAccountRecord() else null }
                .catch { error ->
                    val fsErr = unwrapFsError(error)
                    if (fsErr == null && error is CancellationException) throw error
                    if (currentUidOrNull() == activeUid) {
                        handleFirestoreError(fsErr ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    override fun observeAllAccounts(): Flow<List<UserAccountRecord>> = flow {
        val activeUid = requireVerifiedUid()
        emitAll(
            db.collection(COLLECTION)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { it.toUserAccountRecord() }
                }
                .catch { error ->
                    val fsErr = unwrapFsError(error)
                    if (fsErr == null && error is CancellationException) throw error
                    if (currentUidOrNull() == activeUid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, COLLECTION)
                    }
                    throw error
                }
        )
    }

    override suspend fun updateUserStatus(
        targetUid: String,
        newStatus: AccountApprovalStatus,
        note: String,
        adminEmail: String
    ): Result<Unit> {
        val path = "$COLLECTION/$targetUid"
        return try {
            val activeUid = requireVerifiedUid()
            if (activeUid == targetUid) {
                return Result.failure(IllegalArgumentException("Admin cannot moderate own account."))
            }
            val cleanNote = note.trim().take(300)
            val reviewerLower = adminEmail.trim().lowercase(Locale.ROOT)
            val updates = mapOf<String, Any>(
                "status" to newStatus.name,
                "statusNote" to cleanNote,
                "reviewedByEmail" to reviewerLower,
                "reviewedAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection(COLLECTION).document(targetUid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /** Admin-only plan assignment. The Cloudflare Worker must read these server-owned fields
     * from Firestore using Admin credentials; never trust a quota sent by the Android client. */
    override suspend fun updateImagePlan(
        targetUid: String,
        plan: ImageSubscriptionPlan
    ): Result<Unit> {
        val path = "$COLLECTION/$targetUid"
        return try {
            val activeUid = requireVerifiedUid()
            if (activeUid == targetUid) {
                return Result.failure(IllegalArgumentException("Admin cannot change own subscription plan."))
            }
            if (!isServerVerifiedAdmin(activeUid)) {
                return Result.failure(SecurityException("Verified administrator required."))
            }
            db.collection(COLLECTION).document(targetUid).update(
                mapOf(
                    "imagePlan" to plan.name,
                    "dailyImageLimit" to plan.dailyLimit,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun setImageGenerationEnabled(targetUid: String, enabled: Boolean): Result<Unit> {
        val path = "$COLLECTION/$targetUid"
        return try {
            val activeUid = requireVerifiedUid()
            if (activeUid == targetUid) return Result.failure(IllegalArgumentException("Cannot change own image access."))
            if (!isServerVerifiedAdmin(activeUid)) return Result.failure(SecurityException("Verified administrator required."))
            db.collection(COLLECTION).document(targetUid).update(
                mapOf("imageGenerationEnabled" to enabled, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteUserAccount(targetUid: String): Result<Unit> {
        val path = "$COLLECTION/$targetUid"
        return try {
            val activeUid = requireVerifiedUid()
            if (activeUid == targetUid) {
                return Result.failure(IllegalArgumentException("Admin cannot delete own account."))
            }
            FirebaseFunctions.getInstance()
                .getHttpsCallable(DELETE_USER_FUNCTION)
                .call(mapOf("uid" to targetUid))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun DocumentSnapshot.toUserAccountRecord(): UserAccountRecord? {
        val uidVal = getString("uid")?.takeIf { it.isNotBlank() } ?: id
        val emailVal = getString("email")?.takeIf { it.isNotBlank() } ?: return null
        val emailLowerVal = getString("emailLower")?.takeIf { it.isNotBlank() }
            ?: emailVal.lowercase(Locale.ROOT)
        val displayNameVal = getString("displayName").orEmpty()
        val statusVal = AccountApprovalStatus.fromRaw(getString("status"))
        val roleVal = AccountRole.fromRaw(getString("role"))
        val noteVal = getString("statusNote").orEmpty()
        val createdMs = estimateTimestampMs("createdAt")
        val updatedMs = estimateTimestampMs("updatedAt")
        val lastSignInMs = estimateTimestampMs("lastSignInAt")
        val reviewedBy = getString("reviewedByEmail")?.takeIf { it.isNotBlank() }
        val reviewedAtMs = getTimestamp("reviewedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?.toDate()?.time
        return UserAccountRecord(
            uid = uidVal,
            email = emailVal,
            emailLower = emailLowerVal,
            displayName = displayNameVal,
            status = statusVal,
            role = roleVal,
            statusNote = noteVal,
            createdAtEpochMs = createdMs,
            updatedAtEpochMs = updatedMs,
            lastSignInAtEpochMs = lastSignInMs,
            reviewedByEmail = reviewedBy,
            reviewedAtEpochMs = reviewedAtMs,
            imagePlan = ImageSubscriptionPlan.fromRaw(getString("imagePlan")),
            dailyImageLimit = getLong("dailyImageLimit")?.toInt()?.coerceIn(1, 100_000)
                ?: ImageSubscriptionPlan.fromRaw(getString("imagePlan")).dailyLimit,
            imageGenerationEnabled = getBoolean("imageGenerationEnabled") ?: true
        )
    }

    private fun DocumentSnapshot.estimateTimestampMs(field: String): Long {
        val ts: Timestamp? = getTimestamp(field, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        return ts?.toDate()?.time ?: 0L
    }

    private fun unwrapFsError(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .firstOrNull { it is FirebaseFirestoreException } as? FirebaseFirestoreException

    companion object {
        const val COLLECTION = "userAccounts"
        const val ADMINS_COLLECTION = "admins"
        private const val DELETE_USER_FUNCTION = "deleteUserAccount"
    }
}
