package com.example.security

import android.content.Context
import com.example.R
import com.example.model.SafetyLevel
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * Production Firestore implementation of [ParentSecurityBackend].
 * - Always resolves named database via R.string.firestore_database_id (never default).
 * - Never self-authenticates; relies strictly on verified Google Sign-In via Credential Manager.
 * - Uses FieldValue.serverTimestamp() for timestamps and ServerTimestampBehavior.ESTIMATE on reads.
 * - Filters out null keys before writes (.filterValues { it != null }).
 * - Logs every Firestore exception via handleFirestoreError(...) as structured JSON.
 * - Exact 1:1 collection path, keyset, and query-filter parity with firestore.rules.
 */
class FirestoreParentSecurityBackend(
    private val dbProvider: () -> FirebaseFirestore
) : ParentSecurityBackend {

    constructor(db: FirebaseFirestore) : this({ db })

    constructor(context: Context) : this({
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    })

    private val db: FirebaseFirestore
        get() = dbProvider()

    private fun requireUserId(): String =
        Firebase.auth.currentUser?.uid
            ?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Google Sign-In required before accessing Parent Security backend.")

    private fun currentUidOrNull(): String? =
        runCatching { Firebase.auth.currentUser?.uid }.getOrNull()?.takeIf { it.isNotBlank() }

    // -------------------------------------------------------------------------
    // Module 2: Single Trusted Parent Device Registration
    // -------------------------------------------------------------------------

    override suspend fun getFamily(familyId: String): Result<FamilyAuthorityRecord?> {
        val path = "families/$familyId"
        return try {
            requireUserId()
            val snap = db.collection("families").document(familyId).get().await()
            if (!snap.exists()) Result.success(null) else Result.success(snap.toFamilyRecord())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    override fun observeFamily(familyId: String): Flow<FamilyAuthorityRecord?> = flow {
        val uid = requireUserId()
        val path = "families/$familyId"
        emitAll(
            db.collection("families").document(familyId)
                .snapshots()
                .map { snap -> if (snap.exists()) snap.toFamilyRecord() else null }
                .catch { error ->
                    val fsErr = unwrapFirestoreException(error)
                    if (fsErr == null && error is CancellationException) throw error
                    if (currentUidOrNull() == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    override suspend fun registerInitialParentFamily(record: FamilyAuthorityRecord): Result<Unit> {
        val familyPath = "families/${record.familyId}"
        val lockPath = "parentEmailLocks/${record.parentEmailHash}"
        return try {
            val uid = requireUserId()
            require(record.familyId == uid && record.parentUid == uid) {
                "Family ID must equal the authenticated parent UID."
            }

            // Fail-fast check: lock parent email hash first (rejects duplicate parent email across accounts)
            val batch = db.batch()
            val lockRef = db.collection("parentEmailLocks").document(record.parentEmailHash)
            batch.set(
                lockRef,
                mapOf(
                    "parentUid" to uid,
                    "familyId" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            val familyRef = db.collection("families").document(uid)
            val payload = linkedMapOf<String, Any?>(
                "parentUid" to uid,
                "parentEmail" to CanonicalSecurityCodec.normalizeEmail(record.parentEmail),
                "parentEmailHash" to record.parentEmailHash,
                "activeParentDeviceId" to record.activeParentDeviceId,
                "parentDeviceName" to record.parentDeviceName.take(120),
                "parentPublicKeyBase64" to record.parentPublicKeyBase64,
                "parentKeyHardwareBacked" to record.parentKeyHardwareBacked,
                "parentKeyAlgorithm" to "EC_P256_SHA256",
                "parentDeviceStatus" to ParentDeviceStatus.ACTIVE.name,
                "recoveryCodeHash" to record.recoveryCodeHash,
                "revokedDeviceCount" to 0,
                "protectionEnabled" to record.protectionEnabled,
                "securityLevel" to record.securityLevel.name,
                "activePolicyVersion" to record.activePolicyVersion,
                "summaryEnabled" to record.summaryEnabled,
                "summaryShareEmail" to record.summaryShareEmail.take(254),
                "memberUids" to listOf(uid),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            batch.set(familyRef, payload)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "$familyPath & $lockPath")
            Result.failure(e)
        }
    }

    override suspend fun updateFamilySettings(
        familyId: String,
        protectionEnabled: Boolean,
        securityLevel: SafetyLevel,
        activePolicyVersion: Int,
        summaryEnabled: Boolean,
        summaryShareEmail: String
    ): Result<Unit> {
        val path = "families/$familyId"
        return try {
            requireUserId()
            db.collection("families").document(familyId).update(
                mapOf(
                    "protectionEnabled" to protectionEnabled,
                    "securityLevel" to securityLevel.name,
                    "activePolicyVersion" to activePolicyVersion,
                    "summaryEnabled" to summaryEnabled,
                    "summaryShareEmail" to summaryShareEmail.take(254),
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

    override suspend fun revokeParentDevice(familyId: String, nextRevokedCount: Int): Result<Unit> {
        val path = "families/$familyId"
        return try {
            requireUserId()
            db.collection("families").document(familyId).update(
                mapOf(
                    "parentDeviceStatus" to ParentDeviceStatus.REVOKED.name,
                    "revokedDeviceCount" to nextRevokedCount,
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

    override suspend fun replaceRevokedParentDevice(
        familyId: String,
        newDeviceId: String,
        newDeviceName: String,
        newPublicKeyBase64: String,
        hardwareBacked: Boolean,
        newRecoveryCodeHash: String
    ): Result<Unit> {
        val path = "families/$familyId"
        return try {
            requireUserId()
            db.collection("families").document(familyId).update(
                mapOf(
                    "activeParentDeviceId" to newDeviceId,
                    "parentDeviceName" to newDeviceName.take(120),
                    "parentPublicKeyBase64" to newPublicKeyBase64,
                    "parentKeyHardwareBacked" to hardwareBacked,
                    "parentDeviceStatus" to ParentDeviceStatus.ACTIVE.name,
                    "recoveryCodeHash" to newRecoveryCodeHash,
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

    // -------------------------------------------------------------------------
    // Module 9: Policy Synchronization
    // -------------------------------------------------------------------------

    override suspend fun publishSignedPolicy(
        bundle: SignedPolicyBundle,
        memberUids: List<String>
    ): Result<Unit> {
        val docId = "v${bundle.version}"
        val path = "families/${bundle.familyId}/policies/$docId"
        return try {
            val uid = requireUserId()
            val members = (listOf(uid) + memberUids).distinct().take(12)
            val rulesMaps = bundle.rules.take(60).map { r ->
                linkedMapOf<String, Any?>(
                    "ruleId" to r.ruleId,
                    "titleAr" to r.titleAr,
                    "titleEn" to r.titleEn,
                    "descriptionAr" to r.descriptionAr,
                    "descriptionEn" to r.descriptionEn,
                    "category" to r.category.name,
                    "enforcement" to r.enforcement.name,
                    "mandatory" to r.mandatory,
                    "enabled" to r.enabled,
                    "targetOperation" to (r.targetOperation?.name ?: ""),
                    "keywordPatterns" to r.keywordPatterns.take(12)
                ).filterValues { it != null }
            }
            val payload = mapOf(
                "familyId" to bundle.familyId,
                "parentUid" to bundle.parentUid,
                "memberUids" to members,
                "version" to bundle.version,
                "protectionEnabled" to bundle.protectionEnabled,
                "securityLevel" to bundle.securityLevel.name,
                "summaryEnabled" to bundle.summaryEnabled,
                "requireApprovalActions" to bundle.requireApprovalActions.map { it.name }.distinct().take(16),
                "rules" to rulesMaps,
                "canonicalPayload" to bundle.canonicalPayload,
                "payloadSha256" to bundle.payloadSha256,
                "signatureBase64" to bundle.signatureBase64,
                "signerDeviceId" to bundle.signerDeviceId,
                "signerPublicKeyBase64" to bundle.signerPublicKeyBase64,
                "issuedAtEpochMs" to bundle.issuedAtEpochMs,
                "createdAt" to FieldValue.serverTimestamp()
            )
            db.collection("families")
                .document(bundle.familyId)
                .collection("policies")
                .document(docId)
                .set(payload)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override fun observePolicies(familyId: String, callerUid: String): Flow<List<SignedPolicyBundle>> = flow {
        val uid = requireUserId()
        val path = "families/$familyId/policies"
        val query = if (uid == familyId) {
            db.collection("families").document(familyId).collection("policies")
        } else {
            db.collection("families").document(familyId).collection("policies")
                .whereArrayContains("memberUids", callerUid)
        }
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.documents.mapNotNull { it.toSignedPolicyBundle() }
                        .sortedByDescending { it.version }
                }
                .catch { error ->
                    val fsErr = unwrapFirestoreException(error)
                    if (fsErr == null && error is CancellationException) throw error
                    if (currentUidOrNull() == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    // -------------------------------------------------------------------------
    // Module 5: Family & Child Device Pairing
    // -------------------------------------------------------------------------

    override suspend fun createPairingTicket(ticket: PairingTicket): Result<Unit> {
        val path = "pairingCodes/${ticket.codeHash}"
        return try {
            requireUserId()
            val payload = mapOf(
                "familyId" to ticket.familyId,
                "parentUid" to ticket.parentUid,
                "parentDeviceId" to ticket.parentDeviceId,
                "parentPublicKeyBase64" to ticket.parentPublicKeyBase64,
                "nonce" to ticket.nonce,
                "signatureBase64" to ticket.signatureBase64,
                "status" to PairingTicketStatus.OPEN.name,
                "expiresAtEpochMs" to ticket.expiresAtEpochMs,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("pairingCodes").document(ticket.codeHash).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override suspend fun lookupPairingTicket(codeHash: String): Result<PairingTicket?> {
        val path = "pairingCodes/$codeHash"
        return try {
            requireUserId()
            val snap = db.collection("pairingCodes").document(codeHash).get().await()
            Result.success(if (snap.exists()) snap.toPairingTicket() else null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    override suspend fun claimPairingTicket(
        codeHash: String,
        childUid: String,
        childDeviceId: String,
        childDeviceName: String,
        childProfileLabel: String
    ): Result<Unit> {
        val path = "pairingCodes/$codeHash"
        return try {
            requireUserId()
            db.collection("pairingCodes").document(codeHash).update(
                mapOf(
                    "status" to PairingTicketStatus.CLAIMED.name,
                    "childUid" to childUid,
                    "childDeviceId" to childDeviceId,
                    "childDeviceName" to childDeviceName.take(120),
                    "childProfileLabel" to childProfileLabel.take(80),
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

    override suspend fun resolvePairingTicket(
        codeHash: String,
        newStatus: PairingTicketStatus
    ): Result<Unit> {
        val path = "pairingCodes/$codeHash"
        return try {
            requireUserId()
            db.collection("pairingCodes").document(codeHash).update(
                mapOf(
                    "status" to newStatus.name,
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

    override fun observeParentPairingTickets(parentUid: String): Flow<List<PairingTicket>> = flow {
        val uid = requireUserId()
        val path = "pairingCodes"
        emitAll(
            db.collection("pairingCodes")
                .whereEqualTo("parentUid", parentUid)
                .snapshots()
                .map { snap ->
                    snap.documents.mapNotNull { it.toPairingTicket() }
                        .sortedByDescending { it.expiresAtEpochMs }
                }
                .catch { error ->
                    val fsErr = unwrapFirestoreException(error)
                    if (fsErr == null && error is CancellationException) throw error
                    if (currentUidOrNull() == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    override suspend fun enrollApprovedChild(
        familyId: String,
        updatedMemberUids: List<String>,
        childDevice: ChildDeviceRecord,
        parentPublicKeyBase64: String
    ): Result<Unit> {
        val path = "families/$familyId/children/${childDevice.childDeviceId}"
        return try {
            val uid = requireUserId()
            val members = (listOf(uid) + updatedMemberUids + childDevice.childUid).distinct().take(12)
            val batch = db.batch()

            // 1. Add childUid to family memberUids
            batch.update(
                db.collection("families").document(familyId),
                mapOf(
                    "memberUids" to members,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            // 2. Create child device record
            batch.set(
                db.collection("families").document(familyId)
                    .collection("children").document(childDevice.childDeviceId),
                mapOf(
                    "familyId" to familyId,
                    "parentUid" to uid,
                    "childUid" to childDevice.childUid,
                    "childDeviceId" to childDevice.childDeviceId,
                    "deviceName" to childDevice.deviceName.take(120),
                    "profileLabel" to childDevice.profileLabel.take(80),
                    "status" to ChildDeviceStatus.ACTIVE.name,
                    "pairingCodeHash" to childDevice.pairingCodeHash,
                    "appliedPolicyVersion" to childDevice.appliedPolicyVersion,
                    "memberUids" to listOf(uid, childDevice.childUid).distinct(),
                    "lastSyncedEpochMs" to childDevice.lastSyncedEpochMs,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            // 3. Create/update child discovery pointer
            val membershipRef = db.collection("childMemberships").document(childDevice.childUid)
            val existingMembership = runCatching { membershipRef.get().await() }.getOrNull()
            if (existingMembership != null && existingMembership.exists()) {
                batch.update(
                    membershipRef,
                    mapOf(
                        "status" to ChildDeviceStatus.ACTIVE.name,
                        "childDeviceId" to childDevice.childDeviceId,
                        "parentPublicKeyBase64" to parentPublicKeyBase64,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.set(
                    membershipRef,
                    mapOf(
                        "childUid" to childDevice.childUid,
                        "familyId" to familyId,
                        "parentUid" to uid,
                        "childDeviceId" to childDevice.childDeviceId,
                        "parentPublicKeyBase64" to parentPublicKeyBase64,
                        "status" to ChildDeviceStatus.ACTIVE.name,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            // 4. Mark pairing ticket APPROVED (terminal single-use lock)
            batch.update(
                db.collection("pairingCodes").document(childDevice.pairingCodeHash),
                mapOf(
                    "status" to PairingTicketStatus.APPROVED.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun revokeChildDevice(
        familyId: String,
        childDeviceId: String,
        childUid: String,
        updatedMemberUids: List<String>
    ): Result<Unit> {
        val path = "families/$familyId/children/$childDeviceId"
        return try {
            val uid = requireUserId()
            val members = (listOf(uid) + updatedMemberUids.filter { it != childUid }).distinct().take(12)
            val batch = db.batch()
            batch.update(
                db.collection("families").document(familyId)
                    .collection("children").document(childDeviceId),
                mapOf(
                    "status" to ChildDeviceStatus.REVOKED.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("families").document(familyId),
                mapOf(
                    "memberUids" to members,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val membershipRef = db.collection("childMemberships").document(childUid)
            val mSnap = runCatching { membershipRef.get().await() }.getOrNull()
            if (mSnap != null && mSnap.exists()) {
                batch.update(
                    membershipRef,
                    mapOf(
                        "status" to ChildDeviceStatus.REVOKED.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun updateChildSyncVersion(
        familyId: String,
        childDeviceId: String,
        appliedVersion: Int,
        syncedAtEpochMs: Long
    ): Result<Unit> {
        val path = "families/$familyId/children/$childDeviceId"
        return try {
            requireUserId()
            db.collection("families").document(familyId)
                .collection("children").document(childDeviceId)
                .update(
                    mapOf(
                        "appliedPolicyVersion" to appliedVersion,
                        "lastSyncedEpochMs" to syncedAtEpochMs,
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

    override fun observeChildDevices(
        familyId: String,
        callerUid: String,
        isParent: Boolean
    ): Flow<List<ChildDeviceRecord>> = flow {
        val uid = requireUserId()
        val path = "families/$familyId/children"
        val col = db.collection("families").document(familyId).collection("children")
        val query = if (isParent) col.whereEqualTo("parentUid", callerUid)
        else col.whereEqualTo("childUid", callerUid)
        emitAll(
            query.snapshots()
                .map { snap -> snap.documents.mapNotNull { it.toChildDeviceRecord() } }
                .catch { error ->
                    val fsErr = unwrapFirestoreException(error)
                    if (fsErr == null && error is CancellationException) throw error
                    if (currentUidOrNull() == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    override suspend fun getChildMembership(childUid: String): Result<ChildMembershipRecord?> {
        val path = "childMemberships/$childUid"
        return try {
            requireUserId()
            val snap = db.collection("childMemberships").document(childUid).get().await()
            Result.success(if (snap.exists()) snap.toChildMembership() else null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    override fun observeChildMembership(childUid: String): Flow<ChildMembershipRecord?> = flow {
        val uid = requireUserId()
        val path = "childMemberships/$childUid"
        emitAll(
            db.collection("childMemberships").document(childUid)
                .snapshots()
                .map { snap -> if (snap.exists()) snap.toChildMembership() else null }
                .catch { error ->
                    val fsErr = unwrapFirestoreException(error)
                    if (fsErr == null && error is CancellationException) throw error
                    if (currentUidOrNull() == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    // -------------------------------------------------------------------------
    // Module 8: Sensitive Action Approval System
    // -------------------------------------------------------------------------

    override suspend fun submitApprovalRequest(
        request: SensitiveActionApproval,
        memberUids: List<String>
    ): Result<Unit> {
        val path = "families/${request.familyId}/approvals/${request.requestId}"
        return try {
            requireUserId()
            val members = (listOf(request.parentUid, request.childUid) + memberUids).distinct().take(12)
            val payload = mapOf(
                "familyId" to request.familyId,
                "parentUid" to request.parentUid,
                "childUid" to request.childUid,
                "childDeviceId" to request.childDeviceId,
                "childProfileLabel" to request.childProfileLabel.take(80),
                "memberUids" to members,
                "operationType" to request.operationType.name,
                "operationTitle" to request.operationTitle.take(160),
                "destination" to request.destination.take(240),
                "affectedResources" to request.affectedResources.take(500),
                "consequences" to request.consequences.take(500),
                "payloadSha256" to request.payloadSha256,
                "challengeNonce" to request.challengeNonce,
                "challengeExpiresAtEpochMs" to request.challengeExpiresAtEpochMs,
                "status" to ApprovalStatus.PENDING.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("families").document(request.familyId)
                .collection("approvals").document(request.requestId)
                .set(payload)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override suspend fun recordApprovalDecision(
        familyId: String,
        requestId: String,
        approved: Boolean,
        decisionSignatureBase64: String,
        signerDeviceId: String,
        decidedAtEpochMs: Long,
        decisionExpiresAtEpochMs: Long?
    ): Result<Unit> {
        val path = "families/$familyId/approvals/$requestId"
        return try {
            requireUserId()
            val update = linkedMapOf<String, Any?>(
                "status" to if (approved) ApprovalStatus.APPROVED.name else ApprovalStatus.REJECTED.name,
                "decisionSignatureBase64" to decisionSignatureBase64,
                "decisionSignerDeviceId" to signerDeviceId,
                "decisionExpiresAtEpochMs" to decisionExpiresAtEpochMs,
                "decidedAtEpochMs" to decidedAtEpochMs,
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.collection("families").document(familyId)
                .collection("approvals").document(requestId)
                .update(update)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun consumeApprovalRequest(
        familyId: String,
        requestId: String,
        consumedAtEpochMs: Long
    ): Result<Unit> {
        val path = "families/$familyId/approvals/$requestId"
        return try {
            requireUserId()
            db.collection("families").document(familyId)
                .collection("approvals").document(requestId)
                .update(
                    mapOf(
                        "status" to ApprovalStatus.CONSUMED.name,
                        "consumedAtEpochMs" to consumedAtEpochMs,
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

    override suspend fun expireApprovalRequest(familyId: String, requestId: String): Result<Unit> {
        val path = "families/$familyId/approvals/$requestId"
        return try {
            requireUserId()
            db.collection("families").document(familyId)
                .collection("approvals").document(requestId)
                .update(
                    mapOf(
                        "status" to ApprovalStatus.EXPIRED.name,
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

    override fun observeApprovalRequests(
        familyId: String,
        callerUid: String
    ): Flow<List<SensitiveActionApproval>> = flow {
        val uid = requireUserId()
        val path = "families/$familyId/approvals"
        val col = db.collection("families").document(familyId).collection("approvals")
        val query = if (uid == familyId) col else col.whereArrayContains("memberUids", callerUid)
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.documents.mapNotNull { it.toApprovalRequest() }
                        .sortedByDescending { it.createdAtEpochMs }
                }
                .catch { error ->
                    val fsErr = unwrapFirestoreException(error)
                    if (fsErr == null && error is CancellationException) throw error
                    if (currentUidOrNull() == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    // -------------------------------------------------------------------------
    // Module 10: Security Audit Log (Append-Only)
    // -------------------------------------------------------------------------

    override suspend fun appendAuditEntry(
        entry: SecurityAuditEntry,
        memberUids: List<String>
    ): Result<Unit> {
        val path = "families/${entry.familyId}/auditLogs/${entry.logId}"
        return try {
            requireUserId()
            val members = (listOf(entry.parentUid, entry.actorUid) + memberUids).distinct().take(12)
            val payload = mapOf(
                "familyId" to entry.familyId,
                "parentUid" to entry.parentUid,
                "actorUid" to entry.actorUid,
                "actorRole" to entry.actorRole,
                "actorDeviceId" to entry.actorDeviceId,
                "memberUids" to members,
                "eventType" to entry.eventType.take(80),
                "summary" to entry.summary.take(400),
                "outcome" to entry.outcome.name,
                "policyVersion" to entry.policyVersion,
                "prevHash" to entry.prevHash,
                "entryHash" to entry.entryHash,
                "occurredAtEpochMs" to entry.occurredAtEpochMs,
                "createdAt" to FieldValue.serverTimestamp()
            )
            db.collection("families").document(entry.familyId)
                .collection("auditLogs").document(entry.logId)
                .set(payload)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override fun observeAuditLogs(
        familyId: String,
        parentUid: String
    ): Flow<List<SecurityAuditEntry>> = flow {
        val uid = requireUserId()
        val path = "families/$familyId/auditLogs"
        emitAll(
            db.collection("families").document(familyId)
                .collection("auditLogs")
                .whereEqualTo("parentUid", parentUid)
                .snapshots()
                .map { snap ->
                    snap.documents.mapNotNull { it.toAuditEntry() }
                        .sortedByDescending { it.occurredAtEpochMs }
                }
                .catch { error ->
                    val fsErr = unwrapFirestoreException(error)
                    if (fsErr == null && error is CancellationException) throw error
                    if (currentUidOrNull() == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    // -------------------------------------------------------------------------
    // Safe Snapshot Mappers (ESTIMATE timestamps + safe Number coercion)
    // -------------------------------------------------------------------------

    private fun unwrapFirestoreException(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    private fun DocumentSnapshot.tsMillis(field: String): Long {
        val ts = getTimestamp(field, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?: (data?.get(field) as? Timestamp)
        return ts?.toDate()?.time ?: 0L
    }

    private fun DocumentSnapshot.stringList(field: String): List<String> =
        (data?.get(field) as? List<*>)?.mapNotNull { it as? String } ?: emptyList()

    private fun DocumentSnapshot.toFamilyRecord(): FamilyAuthorityRecord? {
        val d = data ?: return null
        val parentUid = d["parentUid"] as? String ?: return null
        val level = SafetyLevel.entries.firstOrNull { it.name == (d["securityLevel"] as? String) }
            ?: SafetyLevel.BALANCED
        return FamilyAuthorityRecord(
            familyId = id,
            parentUid = parentUid,
            parentEmail = d["parentEmail"] as? String ?: "",
            parentEmailHash = d["parentEmailHash"] as? String ?: "",
            activeParentDeviceId = d["activeParentDeviceId"] as? String ?: "",
            parentDeviceName = d["parentDeviceName"] as? String ?: "",
            parentPublicKeyBase64 = d["parentPublicKeyBase64"] as? String ?: "",
            parentKeyHardwareBacked = d["parentKeyHardwareBacked"] as? Boolean ?: false,
            parentKeyAlgorithm = d["parentKeyAlgorithm"] as? String ?: "EC_P256_SHA256",
            parentDeviceStatus = ParentDeviceStatus.fromRaw(d["parentDeviceStatus"] as? String),
            recoveryCodeHash = d["recoveryCodeHash"] as? String,
            revokedDeviceCount = (d["revokedDeviceCount"] as? Number)?.toInt() ?: 0,
            protectionEnabled = d["protectionEnabled"] as? Boolean ?: false,
            securityLevel = level,
            activePolicyVersion = (d["activePolicyVersion"] as? Number)?.toInt() ?: 0,
            summaryEnabled = d["summaryEnabled"] as? Boolean ?: false,
            summaryShareEmail = d["summaryShareEmail"] as? String ?: "",
            memberUids = stringList("memberUids"),
            updatedAtEpochMs = tsMillis("updatedAt")
        )
    }

    private fun DocumentSnapshot.toSignedPolicyBundle(): SignedPolicyBundle? {
        val d = data ?: return null
        val familyId = d["familyId"] as? String ?: return null
        val level = SafetyLevel.entries.firstOrNull { it.name == (d["securityLevel"] as? String) }
            ?: SafetyLevel.BALANCED
        val actions = stringList("requireApprovalActions").mapNotNull { SensitiveOperationType.fromRaw(it) }
        val rawRules = d["rules"] as? List<*> ?: emptyList<Any>()
        val rules = rawRules.mapNotNull { item ->
            val m = item as? Map<*, *> ?: return@mapNotNull null
            val rid = m["ruleId"] as? String ?: return@mapNotNull null
            val kws = (m["keywordPatterns"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
            StructuredAiRule(
                ruleId = rid,
                titleAr = m["titleAr"] as? String ?: (m["title"] as? String ?: ""),
                titleEn = m["titleEn"] as? String ?: (m["title"] as? String ?: ""),
                descriptionAr = m["descriptionAr"] as? String ?: "",
                descriptionEn = m["descriptionEn"] as? String ?: "",
                category = RuleCategory.fromRaw(m["category"] as? String),
                enforcement = RuleEnforcement.fromRaw(m["enforcement"] as? String),
                mandatory = m["mandatory"] as? Boolean ?: false,
                enabled = m["enabled"] as? Boolean ?: true,
                targetOperation = SensitiveOperationType.fromRaw(m["targetOperation"] as? String),
                keywordPatterns = kws
            )
        }
        return SignedPolicyBundle(
            familyId = familyId,
            parentUid = d["parentUid"] as? String ?: familyId,
            version = (d["version"] as? Number)?.toInt() ?: 0,
            protectionEnabled = d["protectionEnabled"] as? Boolean ?: false,
            securityLevel = level,
            summaryEnabled = d["summaryEnabled"] as? Boolean ?: false,
            requireApprovalActions = actions,
            rules = rules,
            canonicalPayload = d["canonicalPayload"] as? String ?: "",
            payloadSha256 = d["payloadSha256"] as? String ?: "",
            signatureBase64 = d["signatureBase64"] as? String ?: "",
            signerDeviceId = d["signerDeviceId"] as? String ?: "",
            signerPublicKeyBase64 = d["signerPublicKeyBase64"] as? String ?: "",
            issuedAtEpochMs = (d["issuedAtEpochMs"] as? Number)?.toLong() ?: 0L
        )
    }

    private fun DocumentSnapshot.toPairingTicket(): PairingTicket? {
        val d = data ?: return null
        return PairingTicket(
            codeHash = id,
            familyId = d["familyId"] as? String ?: return null,
            parentUid = d["parentUid"] as? String ?: return null,
            parentDeviceId = d["parentDeviceId"] as? String ?: "",
            parentPublicKeyBase64 = d["parentPublicKeyBase64"] as? String ?: "",
            nonce = d["nonce"] as? String ?: "",
            signatureBase64 = d["signatureBase64"] as? String ?: "",
            status = PairingTicketStatus.fromRaw(d["status"] as? String),
            expiresAtEpochMs = (d["expiresAtEpochMs"] as? Number)?.toLong() ?: 0L,
            childUid = d["childUid"] as? String,
            childDeviceId = d["childDeviceId"] as? String,
            childDeviceName = d["childDeviceName"] as? String,
            childProfileLabel = d["childProfileLabel"] as? String
        )
    }

    private fun DocumentSnapshot.toChildDeviceRecord(): ChildDeviceRecord? {
        val d = data ?: return null
        return ChildDeviceRecord(
            familyId = d["familyId"] as? String ?: return null,
            parentUid = d["parentUid"] as? String ?: return null,
            childUid = d["childUid"] as? String ?: return null,
            childDeviceId = d["childDeviceId"] as? String ?: id,
            deviceName = d["deviceName"] as? String ?: "",
            profileLabel = d["profileLabel"] as? String ?: "",
            status = ChildDeviceStatus.fromRaw(d["status"] as? String),
            pairingCodeHash = d["pairingCodeHash"] as? String ?: "",
            appliedPolicyVersion = (d["appliedPolicyVersion"] as? Number)?.toInt() ?: 0,
            lastSyncedEpochMs = (d["lastSyncedEpochMs"] as? Number)?.toLong() ?: 0L
        )
    }

    private fun DocumentSnapshot.toChildMembership(): ChildMembershipRecord? {
        val d = data ?: return null
        return ChildMembershipRecord(
            childUid = d["childUid"] as? String ?: id,
            familyId = d["familyId"] as? String ?: return null,
            parentUid = d["parentUid"] as? String ?: return null,
            childDeviceId = d["childDeviceId"] as? String ?: "",
            parentPublicKeyBase64 = d["parentPublicKeyBase64"] as? String ?: "",
            status = ChildDeviceStatus.fromRaw(d["status"] as? String)
        )
    }

    private fun DocumentSnapshot.toApprovalRequest(): SensitiveActionApproval? {
        val d = data ?: return null
        val op = SensitiveOperationType.fromRaw(d["operationType"] as? String) ?: return null
        return SensitiveActionApproval(
            requestId = id,
            familyId = d["familyId"] as? String ?: return null,
            parentUid = d["parentUid"] as? String ?: return null,
            childUid = d["childUid"] as? String ?: return null,
            childDeviceId = d["childDeviceId"] as? String ?: "",
            childProfileLabel = d["childProfileLabel"] as? String ?: "",
            operationType = op,
            operationTitle = d["operationTitle"] as? String ?: "",
            destination = d["destination"] as? String ?: "",
            affectedResources = d["affectedResources"] as? String ?: "",
            consequences = d["consequences"] as? String ?: "",
            payloadSha256 = d["payloadSha256"] as? String ?: "",
            challengeNonce = d["challengeNonce"] as? String ?: "",
            challengeExpiresAtEpochMs = (d["challengeExpiresAtEpochMs"] as? Number)?.toLong() ?: 0L,
            status = ApprovalStatus.fromRaw(d["status"] as? String),
            decisionSignatureBase64 = d["decisionSignatureBase64"] as? String,
            decisionSignerDeviceId = d["decisionSignerDeviceId"] as? String,
            decisionExpiresAtEpochMs = (d["decisionExpiresAtEpochMs"] as? Number)?.toLong(),
            decidedAtEpochMs = (d["decidedAtEpochMs"] as? Number)?.toLong(),
            consumedAtEpochMs = (d["consumedAtEpochMs"] as? Number)?.toLong(),
            createdAtEpochMs = tsMillis("createdAt")
        )
    }

    private fun DocumentSnapshot.toAuditEntry(): SecurityAuditEntry? {
        val d = data ?: return null
        return SecurityAuditEntry(
            logId = id,
            familyId = d["familyId"] as? String ?: return null,
            parentUid = d["parentUid"] as? String ?: return null,
            actorUid = d["actorUid"] as? String ?: "",
            actorRole = d["actorRole"] as? String ?: "SYSTEM",
            actorDeviceId = d["actorDeviceId"] as? String ?: "",
            eventType = d["eventType"] as? String ?: "",
            summary = d["summary"] as? String ?: "",
            outcome = AuditOutcome.fromRaw(d["outcome"] as? String),
            policyVersion = (d["policyVersion"] as? Number)?.toInt() ?: 0,
            prevHash = d["prevHash"] as? String ?: CanonicalSecurityCodec.GENESIS_HASH,
            entryHash = d["entryHash"] as? String ?: "",
            occurredAtEpochMs = (d["occurredAtEpochMs"] as? Number)?.toLong() ?: tsMillis("createdAt")
        )
    }
}
