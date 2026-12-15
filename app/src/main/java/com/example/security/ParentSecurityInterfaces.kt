package com.example.security

import com.example.model.SafetyLevel
import kotlinx.coroutines.flow.Flow
import java.security.Signature

/**
 * Explicit module boundaries for the 10 independent Parent Security modules:
 * 1. Parent Authentication
 * 2. Single Trusted Device Registration
 * 3. Biometric Authorization
 * 4. Secure Key Management
 * 5. Family & Child Device Pairing
 * 6. Parental Policy Engine
 * 7. AI Security Gateway
 * 8. Sensitive Action Approval System
 * 9. Policy Synchronization & Offline Cache
 * 10. Security Audit Log
 */

// Module 1: Parent Authentication
interface ParentAuthProvider {
    fun currentUser(): AuthenticatedUserInfo?
    fun observeAuthUser(): Flow<AuthenticatedUserInfo?>
}

// Module 4: Secure Key Management
interface SecureKeyManager {
    fun hasParentSigningKey(): Boolean
    fun getOrCreateParentSigningKey(): KeyCreationResult
    fun deleteParentSigningKey()
    fun exportPublicKeyBase64(): String?
    fun isKeyHardwareBacked(): Boolean
    fun initBiometricSignature(): SignatureInitResult
    fun verifyEcdsaSignature(
        publicKeyBase64: String,
        data: ByteArray,
        signatureBase64: String
    ): Boolean
}

sealed interface KeyCreationResult {
    data class Ready(val publicKeyBase64: String, val hardwareBacked: Boolean) : KeyCreationResult
    data class Failed(val messageAr: String, val messageEn: String) : KeyCreationResult
}

sealed interface SignatureInitResult {
    data class Ready(val signature: Signature) : SignatureInitResult
    data object KeyMissing : SignatureInitResult
    data object KeyPermanentlyInvalidated : SignatureInitResult
    data class Error(val messageAr: String, val messageEn: String) : SignatureInitResult
}

// Module 3: Biometric Authorization
interface BiometricAuthorizer {
    fun checkStrongBiometricAvailability(): BiometricAvailability
}

// Module 6: Parental Policy Engine (operates strictly independently of AI model)
interface ParentalPolicyEngine {
    fun verifySignedPolicy(
        bundle: SignedPolicyBundle,
        pinnedParentPublicKeyBase64: String,
        lastTrustedVersion: Int
    ): PolicyVerificationStatus

    fun evaluateToolRequest(
        request: AiToolActionRequest,
        policy: SignedPolicyBundle?
    ): PolicyEvaluationResult

    fun evaluateUserPrompt(
        promptText: String,
        policy: SignedPolicyBundle?
    ): PolicyEvaluationResult
}

// Module 7: AI Security Gateway
// Pipeline: AI Model -> Tool Request -> Security Gateway -> Policy Engine -> Auth Check -> Parent Approval -> Execution
interface AiSecurityGateway {
    suspend fun <T> interceptAndExecute(
        request: AiToolActionRequest,
        policy: SignedPolicyBundle?,
        approvalToken: SignedApprovalToken? = null,
        pinnedParentPublicKeyBase64: String? = null,
        createPendingApproval: suspend (AiToolActionRequest, String) -> Result<SensitiveActionApproval>,
        consumeApproval: suspend (String) -> Result<Unit>,
        onAudit: suspend (eventType: String, summary: String, outcome: AuditOutcome) -> Unit,
        execute: suspend () -> T
    ): GatewayExecutionResult<T>
}

// Module 9: Local Offline Policy Cache & Anti-Rollback Store
interface PolicySyncStore {
    suspend fun getOrCreateDeviceId(): String
    suspend fun getLastTrustedPolicyVersion(): Int
    suspend fun getPinnedParentPublicKey(): String?
    suspend fun getPairedFamilyId(): String?
    suspend fun getSavedRole(): DeviceSecurityRole
    suspend fun saveRoleAndFamily(role: DeviceSecurityRole, familyId: String?, pinnedPublicKey: String?)
    suspend fun saveVerifiedPolicy(bundle: SignedPolicyBundle)
    suspend fun loadCachedPolicy(): SignedPolicyBundle?
    suspend fun isNonceConsumed(nonce: String): Boolean
    suspend fun markNonceConsumed(nonce: String)
    suspend fun getLastAuditHash(): String
    suspend fun saveLastAuditHash(hash: String)
    suspend fun clearLocalEnrollment()
}

// Backend boundary spanning Modules 2, 5, 8, 9, 10
interface ParentSecurityBackend {
    // Module 2: Single Trusted Device Registration
    suspend fun getFamily(familyId: String): Result<FamilyAuthorityRecord?>
    fun observeFamily(familyId: String): Flow<FamilyAuthorityRecord?>
    suspend fun registerInitialParentFamily(record: FamilyAuthorityRecord): Result<Unit>
    suspend fun updateFamilySettings(
        familyId: String,
        protectionEnabled: Boolean,
        securityLevel: SafetyLevel,
        activePolicyVersion: Int,
        summaryEnabled: Boolean,
        summaryShareEmail: String
    ): Result<Unit>
    suspend fun revokeParentDevice(familyId: String, nextRevokedCount: Int): Result<Unit>
    suspend fun replaceRevokedParentDevice(
        familyId: String,
        newDeviceId: String,
        newDeviceName: String,
        newPublicKeyBase64: String,
        hardwareBacked: Boolean,
        newRecoveryCodeHash: String
    ): Result<Unit>

    // Module 9: Policy Synchronization
    suspend fun publishSignedPolicy(bundle: SignedPolicyBundle, memberUids: List<String>): Result<Unit>
    fun observePolicies(familyId: String, callerUid: String): Flow<List<SignedPolicyBundle>>

    // Module 5: Family & Child Device Pairing
    suspend fun createPairingTicket(ticket: PairingTicket): Result<Unit>
    suspend fun lookupPairingTicket(codeHash: String): Result<PairingTicket?>
    suspend fun claimPairingTicket(
        codeHash: String,
        childUid: String,
        childDeviceId: String,
        childDeviceName: String,
        childProfileLabel: String
    ): Result<Unit>
    suspend fun resolvePairingTicket(
        codeHash: String,
        newStatus: PairingTicketStatus
    ): Result<Unit>
    fun observeParentPairingTickets(parentUid: String): Flow<List<PairingTicket>>
    suspend fun enrollApprovedChild(
        familyId: String,
        updatedMemberUids: List<String>,
        childDevice: ChildDeviceRecord,
        parentPublicKeyBase64: String
    ): Result<Unit>
    suspend fun revokeChildDevice(
        familyId: String,
        childDeviceId: String,
        childUid: String,
        updatedMemberUids: List<String>
    ): Result<Unit>
    suspend fun updateChildSyncVersion(
        familyId: String,
        childDeviceId: String,
        appliedVersion: Int,
        syncedAtEpochMs: Long
    ): Result<Unit>
    fun observeChildDevices(familyId: String, callerUid: String, isParent: Boolean): Flow<List<ChildDeviceRecord>>
    suspend fun getChildMembership(childUid: String): Result<ChildMembershipRecord?>
    fun observeChildMembership(childUid: String): Flow<ChildMembershipRecord?>

    // Module 8: Sensitive Action Approval System
    suspend fun submitApprovalRequest(request: SensitiveActionApproval, memberUids: List<String>): Result<Unit>
    suspend fun recordApprovalDecision(
        familyId: String,
        requestId: String,
        approved: Boolean,
        decisionSignatureBase64: String,
        signerDeviceId: String,
        decidedAtEpochMs: Long,
        decisionExpiresAtEpochMs: Long?
    ): Result<Unit>
    suspend fun consumeApprovalRequest(familyId: String, requestId: String, consumedAtEpochMs: Long): Result<Unit>
    suspend fun expireApprovalRequest(familyId: String, requestId: String): Result<Unit>
    fun observeApprovalRequests(familyId: String, callerUid: String): Flow<List<SensitiveActionApproval>>

    // Module 10: Security Audit Log (append-only)
    suspend fun appendAuditEntry(entry: SecurityAuditEntry, memberUids: List<String>): Result<Unit>
    fun observeAuditLogs(familyId: String, parentUid: String): Flow<List<SecurityAuditEntry>>
}
