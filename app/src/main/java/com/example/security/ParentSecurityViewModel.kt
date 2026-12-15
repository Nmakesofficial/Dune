package com.example.security

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.model.SafetyLevel
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.nio.charset.StandardCharsets
import java.util.UUID

enum class ParentSecurityRoute {
    OVERVIEW,
    SETUP_WIZARD,
    PAIRING,
    JOIN_FAMILY,
    RULES_MANAGER,
    APPROVAL_DETAIL,
    AUDIT_LOG,
    DEVICE_RECOVERY
}

@Immutable
data class SetupWizardDraft(
    val stepIndex: Int = 0, // 0..6 (7 progressive steps)
    val biometricKeyReady: Boolean = false,
    val publicKeyBase64: String = "",
    val hardwareBacked: Boolean = false,
    val deviceRegistered: Boolean = false,
    val generatedRecoveryCodeOnce: String = "",
    val recoveryCodeAcknowledged: Boolean = false,
    val securityLevel: SafetyLevel = SafetyLevel.BALANCED,
    val requireApprovalActions: Set<SensitiveOperationType> =
        MandatorySecurityBaseline.defaultApprovalActionsFor(SafetyLevel.BALANCED).toSet(),
    val summaryEnabled: Boolean = true,
    val customRules: List<StructuredAiRule> = emptyList()
)

@Immutable
data class ParentSecurityUiState(
    val route: ParentSecurityRoute = ParentSecurityRoute.OVERVIEW,
    val isLoading: Boolean = false,
    val isOffline: Boolean = false,
    val authUser: AuthenticatedUserInfo? = null,
    val localDeviceId: String = "",
    val localDeviceName: String = "",
    val role: DeviceSecurityRole = DeviceSecurityRole.UNCONFIGURED,
    val biometricAvailability: BiometricAvailability = BiometricAvailability(
        strongAvailable = false,
        enrolled = false,
        statusCode = "UNKNOWN",
        messageAr = "جارٍ فحص جاهزية المصادقة الحيوية…",
        messageEn = "Checking biometric hardware…"
    ),
    val hasLocalKey: Boolean = false,
    val localKeyHardwareBacked: Boolean = false,
    val keyInvalidatedNotice: Boolean = false,
    val family: FamilyAuthorityRecord? = null,
    val activePolicy: SignedPolicyBundle? = null,
    val policyVerification: PolicyVerificationStatus = PolicyVerificationStatus.NONE,
    val lastTrustedPolicyVersion: Int = 0,
    val childDevices: List<ChildDeviceRecord> = emptyList(),
    val activePairingTicket: PairingTicket? = null,
    val pendingPairingClaims: List<PairingTicket> = emptyList(),
    val approvalRequests: List<SensitiveActionApproval> = emptyList(),
    val selectedApprovalId: String? = null,
    val auditEntries: List<SecurityAuditEntry> = emptyList(),
    val auditChainValid: Boolean = true,
    val setupDraft: SetupWizardDraft = SetupWizardDraft(),
    val pendingBiometricPrompt: PendingBiometricPrompt? = null,
    val statusBanner: String? = null,
    val errorBanner: String? = null,
    val newRecoveryCodeAfterReplace: String? = null
) {
    val effectiveRules: List<StructuredAiRule>
        get() = MandatorySecurityBaseline.mergeWithMandatory(
            activePolicy?.rules ?: setupDraft.customRules
        )

    val pendingApprovalsCount: Int
        get() = approvalRequests.count { it.status == ApprovalStatus.PENDING }

    val selectedApproval: SensitiveActionApproval?
        get() = approvalRequests.firstOrNull { it.requestId == selectedApprovalId }

    val activeChildCount: Int
        get() = childDevices.count { it.status == ChildDeviceStatus.ACTIVE }
}

private const val PAIRING_TTL_MS = 5 * 60 * 1000L // 5 minutes single-use ticket
private const val APPROVAL_CHALLENGE_TTL_MS = 10 * 60 * 1000L // 10 minutes pending request
private const val APPROVAL_TOKEN_TTL_MS = 3 * 60 * 1000L // 3 minutes short-lived signed token

class ParentSecurityViewModel(
    private val appContext: Context,
    private val authProvider: ParentAuthProvider,
    private val keyManager: SecureKeyManager,
    private val biometricAuthorizer: AndroidBiometricAuthorizer,
    private val syncStore: PolicySyncStore,
    private val backend: ParentSecurityBackend,
    private val policyEngine: ParentalPolicyEngine = ParentalPolicyEngineImpl()
) : ViewModel() {

    val gateway: AiSecurityGateway = AiSecurityGatewayImpl(policyEngine, syncStore)

    private val _uiState = MutableStateFlow(
        ParentSecurityUiState(
            localDeviceName = buildFriendlyDeviceName()
        )
    )
    val uiState: StateFlow<ParentSecurityUiState> = _uiState.asStateFlow()

    private var activeListenersJob: Job? = null
    private var pendingBiometricCallback: (suspend (BiometricSignResult.Signed) -> Unit)? = null

    // Keep plaintext display codes strictly in memory keyed by codeHash (never written to Firestore)
    private val inMemoryDisplayCodes = mutableMapOf<String, Pair<String, String>>()

    init {
        viewModelScope.launch {
            val deviceId = syncStore.getOrCreateDeviceId()
            val savedRole = syncStore.getSavedRole()
            val lastVer = syncStore.getLastTrustedPolicyVersion()
            val pinnedPub = syncStore.getPinnedParentPublicKey()
            val cachedPolicy = syncStore.loadCachedPolicy()

            var verifiedCached: SignedPolicyBundle? = null
            var verStatus = PolicyVerificationStatus.NONE
            if (cachedPolicy != null && !pinnedPub.isNullOrBlank()) {
                val check = policyEngine.verifySignedPolicy(cachedPolicy, pinnedPub, lastVer)
                if (check == PolicyVerificationStatus.VERIFIED_ONLINE) {
                    verifiedCached = cachedPolicy
                    verStatus = PolicyVerificationStatus.VERIFIED_OFFLINE_CACHE
                } else {
                    verStatus = check
                }
            }

            _uiState.update {
                it.copy(
                    localDeviceId = deviceId,
                    role = savedRole,
                    lastTrustedPolicyVersion = lastVer,
                    activePolicy = verifiedCached,
                    policyVerification = verStatus,
                    isOffline = !isNetworkConnected(),
                    biometricAvailability = biometricAuthorizer.checkStrongBiometricAvailability(),
                    hasLocalKey = keyManager.hasParentSigningKey(),
                    localKeyHardwareBacked = keyManager.isKeyHardwareBacked()
                )
            }

            observeAuthentication()
        }
    }

    private fun observeAuthentication() {
        viewModelScope.launch {
            authProvider.observeAuthUser().collect { user ->
                _uiState.update {
                    it.copy(
                        authUser = user,
                        isOffline = !isNetworkConnected(),
                        biometricAvailability = biometricAuthorizer.checkStrongBiometricAvailability(),
                        hasLocalKey = keyManager.hasParentSigningKey(),
                        localKeyHardwareBacked = keyManager.isKeyHardwareBacked()
                    )
                }
                if (user == null) {
                    detachCloudListeners()
                } else {
                    refreshAndBindForUser(user)
                }
            }
        }
    }

    fun detachCloudListeners() {
        activeListenersJob?.cancel()
        activeListenersJob = null
    }

    fun refreshBiometricStatus() {
        val avail = biometricAuthorizer.checkStrongBiometricAvailability()
        val invalidated = if (keyManager.hasParentSigningKey()) {
            keyManager.initBiometricSignature() is SignatureInitResult.KeyPermanentlyInvalidated
        } else false
        _uiState.update {
            it.copy(
                biometricAvailability = avail,
                hasLocalKey = keyManager.hasParentSigningKey(),
                localKeyHardwareBacked = keyManager.isKeyHardwareBacked(),
                keyInvalidatedNotice = invalidated,
                isOffline = !isNetworkConnected()
            )
        }
    }

    fun refreshNow() {
        refreshBiometricStatus()
        val user = authProvider.currentUser() ?: return
        viewModelScope.launch { refreshAndBindForUser(user) }
    }

    private suspend fun refreshAndBindForUser(user: AuthenticatedUserInfo) {
        detachCloudListeners()
        if (!isNetworkConnected()) {
            _uiState.update { it.copy(isOffline = true, isLoading = false) }
            return
        }
        _uiState.update { it.copy(isLoading = true, isOffline = false, errorBanner = null) }

        val deviceId = _uiState.value.localDeviceId.ifBlank { syncStore.getOrCreateDeviceId() }

        // 1. Check if this UID owns a parent family record
        val parentFamily = backend.getFamily(user.uid).getOrNull()
        if (parentFamily != null) {
            val localPub = keyManager.exportPublicKeyBase64()
            val resolvedRole = resolveRoleForParentAccount(parentFamily, deviceId, localPub)
            syncStore.saveRoleAndFamily(resolvedRole, parentFamily.familyId, parentFamily.parentPublicKeyBase64)
            _uiState.update {
                it.copy(
                    isLoading = false,
                    family = parentFamily,
                    role = resolvedRole,
                    route = if (it.route == ParentSecurityRoute.SETUP_WIZARD &&
                        resolvedRole == DeviceSecurityRole.TRUSTED_PARENT &&
                        parentFamily.activePolicyVersion == 0
                    ) ParentSecurityRoute.SETUP_WIZARD else it.route
                )
            }
            startFamilyListeners(
                familyId = parentFamily.familyId,
                callerUid = user.uid,
                isParent = true
            )
            return
        }

        // 2. Otherwise check if this UID is enrolled as a paired child device
        val membership = backend.getChildMembership(user.uid).getOrNull()
        if (membership != null && membership.status == ChildDeviceStatus.ACTIVE) {
            syncStore.saveRoleAndFamily(
                DeviceSecurityRole.PAIRED_CHILD,
                membership.familyId,
                membership.parentPublicKeyBase64
            )
            _uiState.update {
                it.copy(
                    isLoading = false,
                    role = DeviceSecurityRole.PAIRED_CHILD
                )
            }
            startFamilyListeners(
                familyId = membership.familyId,
                callerUid = user.uid,
                isParent = false
            )
            return
        }

        // 3. Unconfigured (neither parent nor active child)
        val cachedRole = syncStore.getSavedRole()
        val finalRole = if (cachedRole == DeviceSecurityRole.PENDING_CHILD_PAIRING) {
            DeviceSecurityRole.PENDING_CHILD_PAIRING
        } else {
            DeviceSecurityRole.UNCONFIGURED
        }
        _uiState.update {
            it.copy(
                isLoading = false,
                family = null,
                role = finalRole,
                childDevices = emptyList(),
                approvalRequests = emptyList(),
                auditEntries = emptyList()
            )
        }
        // Watch childMemberships in case a pending pairing request gets approved by the parent!
        activeListenersJob = viewModelScope.launch {
            backend.observeChildMembership(user.uid)
                .catch { e -> handleStreamError(e) }
                .collect { updated ->
                    if (updated != null && updated.status == ChildDeviceStatus.ACTIVE) {
                        syncStore.saveRoleAndFamily(
                            DeviceSecurityRole.PAIRED_CHILD,
                            updated.familyId,
                            updated.parentPublicKeyBase64
                        )
                        _uiState.update {
                            it.copy(
                                role = DeviceSecurityRole.PAIRED_CHILD,
                                route = ParentSecurityRoute.OVERVIEW,
                                statusBanner = "تم ربط جهاز الطفل وتفعيل مزامنة السياسات الموقّعة."
                            )
                        }
                        refreshAndBindForUser(user)
                    }
                }
        }
    }

    private fun resolveRoleForParentAccount(
        family: FamilyAuthorityRecord,
        localDeviceId: String,
        localPubKey: String?
    ): DeviceSecurityRole = when {
        family.parentDeviceStatus == ParentDeviceStatus.REVOKED ->
            DeviceSecurityRole.REVOKED_PARENT_DEVICE
        family.activeParentDeviceId == localDeviceId &&
            !localPubKey.isNullOrBlank() &&
            localPubKey.trim() == family.parentPublicKeyBase64.trim() ->
            DeviceSecurityRole.TRUSTED_PARENT
        else ->
            // CRITICAL SECURITY INVARIANT: Same email/Google account on a DIFFERENT phone
            // NEVER receives trusted parent authority!
            DeviceSecurityRole.UNTRUSTED_PARENT_SESSION
    }

    private fun startFamilyListeners(familyId: String, callerUid: String, isParent: Boolean) {
        detachCloudListeners()
        activeListenersJob = viewModelScope.launch {
            // Observe family document
            launch {
                backend.observeFamily(familyId)
                    .catch { handleStreamError(it) }
                    .collect { fam ->
                        if (fam != null) {
                            val role = if (isParent) {
                                resolveRoleForParentAccount(
                                    fam,
                                    _uiState.value.localDeviceId,
                                    keyManager.exportPublicKeyBase64()
                                )
                            } else {
                                if (callerUid in fam.memberUids) DeviceSecurityRole.PAIRED_CHILD
                                else DeviceSecurityRole.UNCONFIGURED
                            }
                            syncStore.saveRoleAndFamily(role, fam.familyId, fam.parentPublicKeyBase64)
                            _uiState.update { it.copy(family = fam, role = role) }
                        }
                    }
            }

            // Observe signed policies & cryptographically verify BEFORE applying!
            launch {
                backend.observePolicies(familyId, callerUid)
                    .catch { handleStreamError(it) }
                    .collect { policies ->
                        val latest = policies.maxByOrNull { it.version } ?: return@collect
                        val pinnedKey = _uiState.value.family?.parentPublicKeyBase64
                            ?.takeIf { it.isNotBlank() }
                            ?: syncStore.getPinnedParentPublicKey()
                            ?: return@collect
                        val lastTrusted = syncStore.getLastTrustedPolicyVersion()
                        val verification = policyEngine.verifySignedPolicy(latest, pinnedKey, lastTrusted)
                        if (verification == PolicyVerificationStatus.VERIFIED_ONLINE) {
                            syncStore.saveVerifiedPolicy(latest)
                            _uiState.update {
                                it.copy(
                                    activePolicy = latest,
                                    policyVerification = PolicyVerificationStatus.VERIFIED_ONLINE,
                                    lastTrustedPolicyVersion = latest.version
                                )
                            }
                            if (!isParent) {
                                val childDevId = _uiState.value.localDeviceId
                                if (childDevId.isNotBlank()) {
                                    backend.updateChildSyncVersion(
                                        familyId = familyId,
                                        childDeviceId = childDevId,
                                        appliedVersion = latest.version,
                                        syncedAtEpochMs = System.currentTimeMillis()
                                    )
                                }
                            }
                        } else {
                            // Reject invalid/tampered/rolled-back policy and keep last verified cache!
                            _uiState.update {
                                it.copy(
                                    policyVerification = verification,
                                    errorBanner = "تم رفض تحديث سياسة غير موثّق أو أقدم من النسخة المعتمدة ($verification)."
                                )
                            }
                        }
                    }
            }

            // Observe enrolled child devices
            launch {
                backend.observeChildDevices(familyId, callerUid, isParent)
                    .catch { handleStreamError(it) }
                    .collect { children ->
                        _uiState.update { it.copy(childDevices = children) }
                    }
            }

            // Observe sensitive action approval requests
            launch {
                backend.observeApprovalRequests(familyId, callerUid)
                    .catch { handleStreamError(it) }
                    .collect { reqs ->
                        _uiState.update { it.copy(approvalRequests = reqs) }
                    }
            }

            // Parent-only observers: pairing tickets + append-only audit logs
            if (isParent) {
                launch {
                    backend.observeParentPairingTickets(callerUid)
                        .catch { handleStreamError(it) }
                        .collect { tickets ->
                            val now = System.currentTimeMillis()
                            val claims = tickets.filter {
                                it.status == PairingTicketStatus.CLAIMED && it.expiresAtEpochMs > now
                            }
                            val openTicket = tickets.firstOrNull {
                                it.status == PairingTicketStatus.OPEN && it.expiresAtEpochMs > now
                            }?.let { t ->
                                val mem = inMemoryDisplayCodes[t.codeHash]
                                if (mem != null) t.copy(displayCode = mem.first, qrUri = mem.second) else t
                            }
                            _uiState.update {
                                it.copy(
                                    pendingPairingClaims = claims,
                                    activePairingTicket = openTicket ?: it.activePairingTicket?.takeIf { cur ->
                                        cur.status == PairingTicketStatus.OPEN && cur.expiresAtEpochMs > now
                                    }
                                )
                            }
                        }
                }
                launch {
                    backend.observeAuditLogs(familyId, callerUid)
                        .catch { handleStreamError(it) }
                        .collect { logs ->
                            val asc = logs.sortedBy { it.occurredAtEpochMs }
                            val valid = AuditHashChainVerifier.verifyChain(asc)
                            asc.lastOrNull()?.let { syncStore.saveLastAuditHash(it.entryHash) }
                            _uiState.update {
                                it.copy(auditEntries = logs, auditChainValid = valid)
                            }
                        }
                }
            }
        }
    }

    private fun handleStreamError(error: Throwable) {
        val fsErr = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fsErr == null && error is CancellationException) throw error
        val root = fsErr ?: error
        _uiState.update {
            it.copy(
                isLoading = false,
                isOffline = !isNetworkConnected(),
                errorBanner = root.localizedMessage ?: "تعذّرت مزامنة بيانات الأمان."
            )
        }
    }

    // -------------------------------------------------------------------------
    // Navigation & Banner Helpers
    // -------------------------------------------------------------------------

    fun navigateTo(route: ParentSecurityRoute) {
        _uiState.update { it.copy(route = route, errorBanner = null, statusBanner = null) }
        refreshBiometricStatus()
    }

    fun openApprovalDetail(requestId: String) {
        _uiState.update {
            it.copy(
                selectedApprovalId = requestId,
                route = ParentSecurityRoute.APPROVAL_DETAIL,
                errorBanner = null
            )
        }
    }

    fun navigateBack(): Boolean {
        val current = _uiState.value.route
        if (current == ParentSecurityRoute.OVERVIEW) return false
        if (current == ParentSecurityRoute.SETUP_WIZARD) {
            val step = _uiState.value.setupDraft.stepIndex
            if (step > 0 && !(step == 4 && _uiState.value.setupDraft.deviceRegistered)) {
                _uiState.update {
                    it.copy(setupDraft = it.setupDraft.copy(stepIndex = (step - 1).coerceAtLeast(0)))
                }
                return true
            }
        }
        _uiState.update { it.copy(route = ParentSecurityRoute.OVERVIEW, errorBanner = null) }
        return true
    }

    fun clearBanners() {
        _uiState.update { it.copy(statusBanner = null, errorBanner = null) }
    }

    fun startSetupWizard() {
        refreshBiometricStatus()
        val hasFamily = _uiState.value.family != null
        val initialStep = if (hasFamily && _uiState.value.role == DeviceSecurityRole.TRUSTED_PARENT) 5 else 0
        _uiState.update {
            it.copy(
                route = ParentSecurityRoute.SETUP_WIZARD,
                setupDraft = SetupWizardDraft(stepIndex = initialStep),
                errorBanner = null,
                statusBanner = null
            )
        }
    }

    fun advanceWizardStep(nextStep: Int) {
        _uiState.update {
            it.copy(
                setupDraft = it.setupDraft.copy(stepIndex = nextStep.coerceIn(0, 6)),
                errorBanner = null
            )
        }
    }

    fun updateWizardConfig(
        level: SafetyLevel = _uiState.value.setupDraft.securityLevel,
        actions: Set<SensitiveOperationType> = _uiState.value.setupDraft.requireApprovalActions,
        summaryEnabled: Boolean = _uiState.value.setupDraft.summaryEnabled
    ) {
        _uiState.update {
            it.copy(
                setupDraft = it.setupDraft.copy(
                    securityLevel = level,
                    requireApprovalActions = actions,
                    summaryEnabled = summaryEnabled
                )
            )
        }
    }

    fun acknowledgeRecoveryCode() {
        _uiState.update {
            it.copy(setupDraft = it.setupDraft.copy(recoveryCodeAcknowledged = true))
        }
    }

    // -------------------------------------------------------------------------
    // Native BiometricPrompt Execution Channel (Screen 3)
    // -------------------------------------------------------------------------

    private fun requestBiometricSignature(
        prompt: PendingBiometricPrompt,
        onSigned: suspend (BiometricSignResult.Signed) -> Unit
    ) {
        val avail = biometricAuthorizer.checkStrongBiometricAvailability()
        _uiState.update { it.copy(biometricAvailability = avail) }
        if (!avail.strongAvailable) {
            _uiState.update { it.copy(errorBanner = avail.messageAr) }
            return
        }
        pendingBiometricCallback = onSigned
        _uiState.update { it.copy(pendingBiometricPrompt = prompt, errorBanner = null) }
    }

    fun triggerNativeBiometricPrompt(hostContext: Context, isArabic: Boolean) {
        val pending = _uiState.value.pendingBiometricPrompt ?: return
        biometricAuthorizer.authenticateAndSign(
            hostContext = hostContext,
            title = if (isArabic) pending.titleAr else pending.titleEn,
            subtitle = if (isArabic) pending.subtitleAr else pending.subtitleEn,
            negativeButtonText = if (isArabic) "إلغاء" else "Cancel",
            dataToSign = pending.canonicalDataToSign,
            createKeyIfMissing = pending.requiresKeyCreation
        ) { result ->
            when (result) {
                is BiometricSignResult.Signed -> {
                    val cb = pendingBiometricCallback
                    pendingBiometricCallback = null
                    _uiState.update {
                        it.copy(
                            pendingBiometricPrompt = null,
                            hasLocalKey = true,
                            localKeyHardwareBacked = result.hardwareBacked,
                            keyInvalidatedNotice = false
                        )
                    }
                    if (cb != null) {
                        viewModelScope.launch { cb(result) }
                    }
                }
                BiometricSignResult.Cancelled -> {
                    pendingBiometricCallback = null
                    _uiState.update { it.copy(pendingBiometricPrompt = null) }
                }
                is BiometricSignResult.KeyInvalidated -> {
                    pendingBiometricCallback = null
                    _uiState.update {
                        it.copy(
                            pendingBiometricPrompt = null,
                            keyInvalidatedNotice = true,
                            errorBanner = if (isArabic) result.reasonAr else result.reasonEn
                        )
                    }
                }
                is BiometricSignResult.Unavailable -> {
                    pendingBiometricCallback = null
                    _uiState.update {
                        it.copy(
                            pendingBiometricPrompt = null,
                            errorBanner = if (isArabic) result.reasonAr else result.reasonEn
                        )
                    }
                }
                is BiometricSignResult.Failed -> {
                    pendingBiometricCallback = null
                    _uiState.update {
                        it.copy(
                            pendingBiometricPrompt = null,
                            errorBanner = if (isArabic) result.reasonAr else result.reasonEn
                        )
                    }
                }
            }
        }
    }

    fun dismissBiometricPrompt() {
        pendingBiometricCallback = null
        _uiState.update { it.copy(pendingBiometricPrompt = null) }
    }

    // -------------------------------------------------------------------------
    // Setup Step 3 — Biometric Key Creation & Verification
    // -------------------------------------------------------------------------

    fun wizardEnrollBiometricKey() {
        val user = authProvider.currentUser()
        if (user == null || !user.emailVerified) {
            _uiState.update {
                it.copy(errorBanner = "يلزم تسجيل الدخول بحساب Google موثّق البريد أولاً.")
            }
            return
        }
        val challenge = "DUNE_KEY_VERIFY|uid=${user.uid}|dev=${_uiState.value.localDeviceId}|nonce=${CanonicalSecurityCodec.generateNonce()}"
        requestBiometricSignature(
            prompt = PendingBiometricPrompt(
                titleAr = "تحقق من هويتك للمتابعة",
                titleEn = "Verify your identity to continue",
                subtitleAr = "إنشاء وتوثيق مفتاح ولي الأمر المحمي بالبصمة داخل Android Keystore",
                subtitleEn = "Create and verify your biometric-protected key in Android Keystore",
                operationSummaryAr = "توليد مفتاح ECDSA P-256 خاص لا يغادر هذا الجهاز أبداً",
                operationSummaryEn = "Generate a device-bound ECDSA P-256 private key that never leaves Android Keystore",
                canonicalDataToSign = challenge.toByteArray(StandardCharsets.UTF_8),
                requiresKeyCreation = true
            )
        ) { signed ->
            val verified = CanonicalSecurityCodec.verifyEcdsaP256(
                signed.publicKeyBase64,
                challenge.toByteArray(StandardCharsets.UTF_8),
                signed.signatureBase64
            )
            if (!verified) {
                _uiState.update { it.copy(errorBanner = "فشل التحقق التشفيري من المفتاح المُنشأ.") }
                return@requestBiometricSignature
            }
            _uiState.update {
                it.copy(
                    setupDraft = it.setupDraft.copy(
                        biometricKeyReady = true,
                        publicKeyBase64 = signed.publicKeyBase64,
                        hardwareBacked = signed.hardwareBacked,
                        stepIndex = 3
                    ),
                    statusBanner = "تم إنشاء مفتاح التوقيع الآمن والتحقق منه بنجاح."
                )
            }
        }
    }

    // -------------------------------------------------------------------------
    // Setup Step 4 — Register Single Trusted Parent Device
    // -------------------------------------------------------------------------

    fun wizardRegisterTrustedParentDevice() {
        val user = authProvider.currentUser()
        if (user == null || !user.emailVerified) {
            _uiState.update { it.copy(errorBanner = "يلزم توثيق بريد ولي الأمر عبر Google أولاً.") }
            return
        }
        val draft = _uiState.value.setupDraft
        val pubKey = draft.publicKeyBase64.ifBlank { keyManager.exportPublicKeyBase64().orEmpty() }
        if (pubKey.isBlank()) {
            _uiState.update { it.copy(errorBanner = "أنشئ مفتاح البصمة أولاً في الخطوة السابقة.") }
            return
        }
        val deviceId = _uiState.value.localDeviceId
        val emailHash = CanonicalSecurityCodec.emailHash(user.email)
        val nonce = CanonicalSecurityCodec.generateNonce()
        val now = System.currentTimeMillis()
        val canonicalReg = CanonicalSecurityCodec.canonicalDeviceRegistrationPayload(
            familyId = user.uid,
            parentEmailHash = emailHash,
            deviceId = deviceId,
            publicKeyBase64 = pubKey,
            nonce = nonce,
            issuedAtEpochMs = now
        )

        requestBiometricSignature(
            prompt = PendingBiometricPrompt(
                titleAr = "تحقق من هويتك للمتابعة",
                titleEn = "Verify your identity to continue",
                subtitleAr = "تسجيل هذا الجهاز كجهاز ولي الأمر الموثوق الوحيد",
                subtitleEn = "Register this phone as the sole trusted parent device",
                operationSummaryAr = "ربط الجهاز (${_uiState.value.localDeviceName}) والمفتاح العام بالعائلة ومنع تسجيل أي جهاز ولي أمر ثانٍ.",
                operationSummaryEn = "Bind ${_uiState.value.localDeviceName} and its public key to this family; subsequent parent devices will be rejected.",
                canonicalDataToSign = canonicalReg.toByteArray(StandardCharsets.UTF_8)
            )
        ) { signed ->
            _uiState.update { it.copy(isLoading = true, errorBanner = null) }
            // Confirm no existing family is registered on another device
            val existing = backend.getFamily(user.uid).getOrNull()
            if (existing != null) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        family = existing,
                        role = resolveRoleForParentAccount(existing, deviceId, pubKey),
                        errorBanner = "توجد عائلة وجهاز ولي أمر مسجَّل مسبقاً لهذا الحساب. يُسمح بجهاز ولي أمر واحد فقط."
                    )
                }
                return@requestBiometricSignature
            }

            val recoveryCode = CanonicalSecurityCodec.generateRecoveryCode()
            val recoveryHash = CanonicalSecurityCodec.recoveryCodeHash(recoveryCode)
            val record = FamilyAuthorityRecord(
                familyId = user.uid,
                parentUid = user.uid,
                parentEmail = CanonicalSecurityCodec.normalizeEmail(user.email),
                parentEmailHash = emailHash,
                activeParentDeviceId = deviceId,
                parentDeviceName = _uiState.value.localDeviceName,
                parentPublicKeyBase64 = signed.publicKeyBase64,
                parentKeyHardwareBacked = signed.hardwareBacked,
                parentDeviceStatus = ParentDeviceStatus.ACTIVE,
                recoveryCodeHash = recoveryHash,
                revokedDeviceCount = 0,
                protectionEnabled = false,
                securityLevel = draft.securityLevel,
                activePolicyVersion = 0,
                summaryEnabled = draft.summaryEnabled,
                summaryShareEmail = CanonicalSecurityCodec.normalizeEmail(user.email),
                memberUids = listOf(user.uid)
            )

            backend.registerInitialParentFamily(record).fold(
                onSuccess = {
                    syncStore.saveRoleAndFamily(
                        DeviceSecurityRole.TRUSTED_PARENT,
                        user.uid,
                        signed.publicKeyBase64
                    )
                    appendAudit(
                        familyId = user.uid,
                        parentUid = user.uid,
                        actorRole = "PARENT",
                        eventType = "PARENT_DEVICE_REGISTERED",
                        summary = "Registered sole trusted parent device: ${_uiState.value.localDeviceName}",
                        outcome = AuditOutcome.VERIFIED,
                        policyVersion = 0,
                        memberUids = listOf(user.uid)
                    )
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            family = record,
                            role = DeviceSecurityRole.TRUSTED_PARENT,
                            setupDraft = it.setupDraft.copy(
                                deviceRegistered = true,
                                generatedRecoveryCodeOnce = recoveryCode,
                                recoveryCodeAcknowledged = false
                            ),
                            statusBanner = "تم تسجيل هذا الجهاز كجهاز ولي الأمر الموثوق الوحيد."
                        )
                    }
                    startFamilyListeners(user.uid, user.uid, isParent = true)
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorBanner = "رفض الخادم التسجيل (قد يكون البريد أو الجهاز مسجلاً مسبقاً): ${err.localizedMessage ?: "خطأ صلاحيات"}"
                        )
                    }
                }
            )
        }
    }

    // -------------------------------------------------------------------------
    // Setup Step 7 & All Policy Mutations (Always Signed with Fresh Biometric!)
    // -------------------------------------------------------------------------

    fun wizardActivateSignedProtection() {
        val draft = _uiState.value.setupDraft
        signAndPublishPolicy(
            protectionEnabled = true,
            securityLevel = draft.securityLevel,
            summaryEnabled = draft.summaryEnabled,
            summaryShareEmail = _uiState.value.family?.summaryShareEmail
                ?: _uiState.value.authUser?.email.orEmpty(),
            requireApprovalActions = draft.requireApprovalActions.toList(),
            customRules = draft.customRules,
            operationSummaryAr = "توقيع وتفعيل السياسة الأمنية (المستوى: ${levelLabelAr(draft.securityLevel)})",
            operationSummaryEn = "Sign and activate protection policy (${draft.securityLevel.name})",
            auditEventType = "PROTECTION_ACTIVATED",
            onSuccess = {
                _uiState.update {
                    it.copy(
                        route = ParentSecurityRoute.OVERVIEW,
                        statusBanner = "تم توقيع السياسة ومزامنتها وتفعيل حماية الوالدين بنجاح."
                    )
                }
            }
        )
    }

    fun requestToggleProtection(enable: Boolean) {
        val fam = requireTrustedParentFamily() ?: return
        val cur = _uiState.value.activePolicy
        val level = cur?.securityLevel ?: fam.securityLevel
        signAndPublishPolicy(
            protectionEnabled = enable,
            securityLevel = level,
            summaryEnabled = cur?.summaryEnabled ?: fam.summaryEnabled,
            summaryShareEmail = fam.summaryShareEmail,
            requireApprovalActions = cur?.requireApprovalActions
                ?: MandatorySecurityBaseline.defaultApprovalActionsFor(level),
            customRules = cur?.rules?.filter { !it.mandatory } ?: emptyList(),
            operationSummaryAr = if (enable) "تفعيل حماية الوالدين بتوقيع جديد" else "إيقاف الحماية مؤقتاً (تبقى القواعد الأساسية مفعّلة)",
            operationSummaryEn = if (enable) "Enable parental protection with signed policy" else "Pause parental protection (mandatory anti-tamper stays active)",
            auditEventType = if (enable) "PROTECTION_ENABLED" else "PROTECTION_PAUSED"
        )
    }

    fun requestChangeSecurityLevel(newLevel: SafetyLevel) {
        val fam = requireTrustedParentFamily() ?: return
        val cur = _uiState.value.activePolicy
        signAndPublishPolicy(
            protectionEnabled = cur?.protectionEnabled ?: fam.protectionEnabled,
            securityLevel = newLevel,
            summaryEnabled = cur?.summaryEnabled ?: fam.summaryEnabled,
            summaryShareEmail = fam.summaryShareEmail,
            requireApprovalActions = MandatorySecurityBaseline.defaultApprovalActionsFor(newLevel),
            customRules = cur?.rules?.filter { !it.mandatory } ?: emptyList(),
            operationSummaryAr = "تغيير مستوى الأمان إلى «${levelLabelAr(newLevel)}»",
            operationSummaryEn = "Change security level to ${newLevel.name}",
            auditEventType = "SECURITY_LEVEL_CHANGED"
        )
    }

    fun requestToggleSummaries(enabled: Boolean, shareEmail: String) {
        val fam = requireTrustedParentFamily() ?: return
        val cur = _uiState.value.activePolicy
        val level = cur?.securityLevel ?: fam.securityLevel
        signAndPublishPolicy(
            protectionEnabled = cur?.protectionEnabled ?: fam.protectionEnabled,
            securityLevel = level,
            summaryEnabled = enabled,
            summaryShareEmail = shareEmail.trim().ifBlank { fam.parentEmail },
            requireApprovalActions = cur?.requireApprovalActions
                ?: MandatorySecurityBaseline.defaultApprovalActionsFor(level),
            customRules = cur?.rules?.filter { !it.mandatory } ?: emptyList(),
            operationSummaryAr = if (enabled) "تفعيل ملخصات نشاط الطفل" else "إيقاف ملخصات نشاط الطفل",
            operationSummaryEn = if (enabled) "Enable child activity summaries" else "Disable child activity summaries",
            auditEventType = "SUMMARY_SETTINGS_UPDATED"
        )
    }

    fun requestAddOrUpdateCustomRule(rule: StructuredAiRule) {
        if (rule.mandatory || rule.ruleId in MandatorySecurityBaseline.mandatoryIds) {
            _uiState.update { it.copy(errorBanner = "لا يمكن تعديل أو حذف سياسات الأمان الإلزامية للنظام.") }
            return
        }
        val fam = requireTrustedParentFamily() ?: return
        val cur = _uiState.value.activePolicy
        val existingCustom = (cur?.rules ?: emptyList()).filter { !it.mandatory }
        val exists = existingCustom.any { it.ruleId == rule.ruleId }
        val updated = if (exists) {
            existingCustom.map { if (it.ruleId == rule.ruleId) rule.copy(mandatory = false) else it }
        } else {
            existingCustom + rule.copy(mandatory = false)
        }
        val level = cur?.securityLevel ?: fam.securityLevel
        signAndPublishPolicy(
            protectionEnabled = cur?.protectionEnabled ?: fam.protectionEnabled,
            securityLevel = level,
            summaryEnabled = cur?.summaryEnabled ?: fam.summaryEnabled,
            summaryShareEmail = fam.summaryShareEmail,
            requireApprovalActions = cur?.requireApprovalActions
                ?: MandatorySecurityBaseline.defaultApprovalActionsFor(level),
            customRules = updated,
            operationSummaryAr = if (exists) "تحديث قاعدة: ${rule.displayTitle(true)}" else "إضافة قاعدة جديدة: ${rule.displayTitle(true)}",
            operationSummaryEn = if (exists) "Update rule: ${rule.displayTitle(false)}" else "Add rule: ${rule.displayTitle(false)}",
            auditEventType = if (exists) "RULE_UPDATED" else "RULE_ADDED"
        )
    }

    fun requestDeleteCustomRule(ruleId: String) {
        if (ruleId in MandatorySecurityBaseline.mandatoryIds) {
            _uiState.update { it.copy(errorBanner = "القواعد الإلزامية للنظام محمية ولا يمكن حذفها.") }
            return
        }
        val fam = requireTrustedParentFamily() ?: return
        val cur = _uiState.value.activePolicy
        val existingCustom = (cur?.rules ?: emptyList()).filter { !it.mandatory }
        val target = existingCustom.firstOrNull { it.ruleId == ruleId } ?: return
        val updated = existingCustom.filterNot { it.ruleId == ruleId }
        val level = cur?.securityLevel ?: fam.securityLevel
        signAndPublishPolicy(
            protectionEnabled = cur?.protectionEnabled ?: fam.protectionEnabled,
            securityLevel = level,
            summaryEnabled = cur?.summaryEnabled ?: fam.summaryEnabled,
            summaryShareEmail = fam.summaryShareEmail,
            requireApprovalActions = cur?.requireApprovalActions
                ?: MandatorySecurityBaseline.defaultApprovalActionsFor(level),
            customRules = updated,
            operationSummaryAr = "حذف قاعدة: ${target.displayTitle(true)}",
            operationSummaryEn = "Delete rule: ${target.displayTitle(false)}",
            auditEventType = "RULE_DELETED"
        )
    }

    private fun signAndPublishPolicy(
        protectionEnabled: Boolean,
        securityLevel: SafetyLevel,
        summaryEnabled: Boolean,
        summaryShareEmail: String,
        requireApprovalActions: List<SensitiveOperationType>,
        customRules: List<StructuredAiRule>,
        operationSummaryAr: String,
        operationSummaryEn: String,
        auditEventType: String,
        onSuccess: () -> Unit = {}
    ) {
        val fam = requireTrustedParentFamily() ?: return
        val mergedRules = MandatorySecurityBaseline.mergeWithMandatory(customRules)
        val nextVersion = maxOf(fam.activePolicyVersion, _uiState.value.lastTrustedPolicyVersion) + 1
        val issuedAt = System.currentTimeMillis()
        val deviceId = _uiState.value.localDeviceId

        val canonical = CanonicalSecurityCodec.canonicalPolicyPayload(
            familyId = fam.familyId,
            version = nextVersion,
            protectionEnabled = protectionEnabled,
            securityLevel = securityLevel.name,
            summaryEnabled = summaryEnabled,
            requireApprovalActions = requireApprovalActions,
            rules = mergedRules,
            signerDeviceId = deviceId,
            issuedAtEpochMs = issuedAt
        )
        val payloadHash = CanonicalSecurityCodec.sha256Hex(canonical)

        requestBiometricSignature(
            prompt = PendingBiometricPrompt(
                titleAr = "تحقق من هويتك للمتابعة",
                titleEn = "Verify your identity to continue",
                subtitleAr = "توقيع السياسة الإصدار v$nextVersion بمفتاح ولي الأمر",
                subtitleEn = "Sign policy v$nextVersion with parent device key",
                operationSummaryAr = operationSummaryAr,
                operationSummaryEn = operationSummaryEn,
                canonicalDataToSign = canonical.toByteArray(StandardCharsets.UTF_8)
            )
        ) { signed ->
            _uiState.update { it.copy(isLoading = true, errorBanner = null) }
            val bundle = SignedPolicyBundle(
                familyId = fam.familyId,
                parentUid = fam.parentUid,
                version = nextVersion,
                protectionEnabled = protectionEnabled,
                securityLevel = securityLevel,
                summaryEnabled = summaryEnabled,
                requireApprovalActions = requireApprovalActions,
                rules = mergedRules,
                canonicalPayload = canonical,
                payloadSha256 = payloadHash,
                signatureBase64 = signed.signatureBase64,
                signerDeviceId = deviceId,
                signerPublicKeyBase64 = signed.publicKeyBase64,
                issuedAtEpochMs = issuedAt
            )

            // Self-verify signature before uploading
            val verify = policyEngine.verifySignedPolicy(bundle, fam.parentPublicKeyBase64, nextVersion)
            if (verify != PolicyVerificationStatus.VERIFIED_ONLINE) {
                _uiState.update {
                    it.copy(isLoading = false, errorBanner = "فشل التحقق المحلي من التوقيع ($verify).")
                }
                return@requestBiometricSignature
            }

            val pubRes = backend.publishSignedPolicy(bundle, fam.memberUids)
            if (pubRes.isFailure) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorBanner = "تعذّرت مزامنة السياسة الموقّعة: ${pubRes.exceptionOrNull()?.localizedMessage ?: "خطأ شبكة"}"
                    )
                }
                return@requestBiometricSignature
            }

            val updRes = backend.updateFamilySettings(
                familyId = fam.familyId,
                protectionEnabled = protectionEnabled,
                securityLevel = securityLevel,
                activePolicyVersion = nextVersion,
                summaryEnabled = summaryEnabled,
                summaryShareEmail = summaryShareEmail
            )
            if (updRes.isFailure) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorBanner = "نُشرت السياسة ولكن تعذّر تحديث العائلة: ${updRes.exceptionOrNull()?.localizedMessage}"
                    )
                }
                return@requestBiometricSignature
            }

            syncStore.saveVerifiedPolicy(bundle)
            appendAudit(
                familyId = fam.familyId,
                parentUid = fam.parentUid,
                actorRole = "PARENT",
                eventType = auditEventType,
                summary = "$operationSummaryEn (v$nextVersion)",
                outcome = AuditOutcome.VERIFIED,
                policyVersion = nextVersion,
                memberUids = fam.memberUids
            )
            _uiState.update {
                it.copy(
                    isLoading = false,
                    activePolicy = bundle,
                    policyVerification = PolicyVerificationStatus.VERIFIED_ONLINE,
                    lastTrustedPolicyVersion = nextVersion,
                    statusBanner = "تم حفظ وتوقيع السياسة v$nextVersion بنجاح."
                )
            }
            onSuccess()
        }
    }

    // -------------------------------------------------------------------------
    // Module 5: Child Device Pairing (Parent Generates, Child Claims, Parent Approves)
    // -------------------------------------------------------------------------

    fun generatePairingTicket() {
        val fam = requireTrustedParentFamily() ?: return
        val code = CanonicalSecurityCodec.generatePairingCode()
        val codeHash = CanonicalSecurityCodec.pairingCodeHash(code)
        val nonce = CanonicalSecurityCodec.generateNonce(16)
        val expiresAt = System.currentTimeMillis() + PAIRING_TTL_MS
        val qrUri = CanonicalSecurityCodec.buildPairingQrUri(code, fam.familyId, expiresAt, nonce)
        val canonical = CanonicalSecurityCodec.canonicalPairingTicketPayload(
            codeHash = codeHash,
            familyId = fam.familyId,
            parentDeviceId = _uiState.value.localDeviceId,
            nonce = nonce,
            expiresAtEpochMs = expiresAt
        )

        requestBiometricSignature(
            prompt = PendingBiometricPrompt(
                titleAr = "تحقق من هويتك للمتابعة",
                titleEn = "Verify your identity to continue",
                subtitleAr = "إنشاء رمز إقران مؤقت لمرة واحدة (صالح 5 دقائق)",
                subtitleEn = "Generate a single-use child pairing code (valid 5 min)",
                operationSummaryAr = "توقيع تذكرة إقران مشفّرة ومؤقتة لإضافة جهاز طفل جديد.",
                operationSummaryEn = "Sign a short-lived cryptographic pairing ticket for a child device.",
                canonicalDataToSign = canonical.toByteArray(StandardCharsets.UTF_8)
            )
        ) { signed ->
            _uiState.update { it.copy(isLoading = true, errorBanner = null) }
            val ticket = PairingTicket(
                codeHash = codeHash,
                displayCode = code,
                qrUri = qrUri,
                familyId = fam.familyId,
                parentUid = fam.parentUid,
                parentDeviceId = _uiState.value.localDeviceId,
                parentPublicKeyBase64 = signed.publicKeyBase64,
                nonce = nonce,
                signatureBase64 = signed.signatureBase64,
                status = PairingTicketStatus.OPEN,
                expiresAtEpochMs = expiresAt
            )
            backend.createPairingTicket(ticket).fold(
                onSuccess = {
                    inMemoryDisplayCodes[codeHash] = code to qrUri
                    appendAudit(
                        familyId = fam.familyId,
                        parentUid = fam.parentUid,
                        actorRole = "PARENT",
                        eventType = "PAIRING_CODE_CREATED",
                        summary = "Generated single-use 5-minute pairing code",
                        outcome = AuditOutcome.PENDING,
                        policyVersion = fam.activePolicyVersion,
                        memberUids = fam.memberUids
                    )
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            activePairingTicket = ticket,
                            statusBanner = "رمز الإقران جاهز وصالح لمرة واحدة لمدة 5 دقائق."
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorBanner = "تعذّر إنشاء رمز الإقران: ${err.localizedMessage}"
                        )
                    }
                }
            )
        }
    }

    fun approveChildPairingClaim(claim: PairingTicket) {
        val fam = requireTrustedParentFamily() ?: return
        val childUid = claim.childUid ?: return
        val childDevId = claim.childDeviceId ?: return
        val label = claim.childProfileLabel?.ifBlank { "Child" } ?: "Child"
        val devName = claim.childDeviceName?.ifBlank { "Android Device" } ?: "Android Device"

        val payload = "DUNE_APPROVE_CHILD_V1|family=${fam.familyId}|childUid=$childUid|childDev=$childDevId|codeHash=${claim.codeHash}|ts=${System.currentTimeMillis()}"
        requestBiometricSignature(
            prompt = PendingBiometricPrompt(
                titleAr = "تحقق من هويتك للمتابعة",
                titleEn = "Verify your identity to continue",
                subtitleAr = "الموافقة على ربط جهاز الطفل: $label",
                subtitleEn = "Approve pairing for child device: $label",
                operationSummaryAr = "إضافة الجهاز «$devName» ($label) كجهاز طفل خاضع لسياساتك الموقّعة.",
                operationSummaryEn = "Enroll $devName ($label) as a child device bound to your signed policies.",
                canonicalDataToSign = payload.toByteArray(StandardCharsets.UTF_8)
            )
        ) {
            _uiState.update { it.copy(isLoading = true, errorBanner = null) }
            val record = ChildDeviceRecord(
                familyId = fam.familyId,
                parentUid = fam.parentUid,
                childUid = childUid,
                childDeviceId = childDevId,
                deviceName = devName,
                profileLabel = label,
                status = ChildDeviceStatus.ACTIVE,
                pairingCodeHash = claim.codeHash,
                appliedPolicyVersion = 0,
                lastSyncedEpochMs = System.currentTimeMillis()
            )
            backend.enrollApprovedChild(
                familyId = fam.familyId,
                updatedMemberUids = (fam.memberUids + childUid).distinct(),
                childDevice = record,
                parentPublicKeyBase64 = fam.parentPublicKeyBase64
            ).fold(
                onSuccess = {
                    appendAudit(
                        familyId = fam.familyId,
                        parentUid = fam.parentUid,
                        actorRole = "PARENT",
                        eventType = "CHILD_DEVICE_APPROVED",
                        summary = "Approved child device $devName ($label)",
                        outcome = AuditOutcome.VERIFIED,
                        policyVersion = fam.activePolicyVersion,
                        memberUids = (fam.memberUids + childUid).distinct()
                    )
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            activePairingTicket = null,
                            statusBanner = "تم اعتماد جهاز الطفل «$label» بنجاح."
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorBanner = "تعذّر اعتماد جهاز الطفل: ${err.localizedMessage}"
                        )
                    }
                }
            )
        }
    }

    fun rejectChildPairingClaim(claim: PairingTicket) {
        val fam = requireTrustedParentFamily() ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            backend.resolvePairingTicket(claim.codeHash, PairingTicketStatus.REJECTED).fold(
                onSuccess = {
                    appendAudit(
                        familyId = fam.familyId,
                        parentUid = fam.parentUid,
                        actorRole = "PARENT",
                        eventType = "CHILD_DEVICE_REJECTED",
                        summary = "Rejected pairing request from ${claim.childDeviceName ?: "unknown device"}",
                        outcome = AuditOutcome.DENIED,
                        policyVersion = fam.activePolicyVersion,
                        memberUids = fam.memberUids
                    )
                    _uiState.update {
                        it.copy(isLoading = false, statusBanner = "تم رفض طلب الإقران وإلغاء الرمز.")
                    }
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isLoading = false, errorBanner = err.localizedMessage) }
                }
            )
        }
    }

    fun revokeChildDevice(child: ChildDeviceRecord) {
        val fam = requireTrustedParentFamily() ?: return
        val payload = "DUNE_REVOKE_CHILD_V1|family=${fam.familyId}|childDev=${child.childDeviceId}|ts=${System.currentTimeMillis()}"
        requestBiometricSignature(
            prompt = PendingBiometricPrompt(
                titleAr = "تحقق من هويتك للمتابعة",
                titleEn = "Verify your identity to continue",
                subtitleAr = "إلغاء ربط جهاز الطفل: ${child.profileLabel}",
                subtitleEn = "Revoke child device: ${child.profileLabel}",
                operationSummaryAr = "إلغاء صلاحية الجهاز «${child.deviceName}» وإزالته من العائلة.",
                operationSummaryEn = "Revoke ${child.deviceName} and remove it from family sync.",
                canonicalDataToSign = payload.toByteArray(StandardCharsets.UTF_8)
            )
        ) {
            _uiState.update { it.copy(isLoading = true) }
            backend.revokeChildDevice(
                familyId = fam.familyId,
                childDeviceId = child.childDeviceId,
                childUid = child.childUid,
                updatedMemberUids = fam.memberUids.filter { it != child.childUid }
            ).fold(
                onSuccess = {
                    appendAudit(
                        familyId = fam.familyId,
                        parentUid = fam.parentUid,
                        actorRole = "PARENT",
                        eventType = "CHILD_DEVICE_REVOKED",
                        summary = "Revoked child device ${child.deviceName} (${child.profileLabel})",
                        outcome = AuditOutcome.REVOKED,
                        policyVersion = fam.activePolicyVersion,
                        memberUids = fam.memberUids.filter { it != child.childUid }
                    )
                    _uiState.update { it.copy(isLoading = false, statusBanner = "تم إلغاء ربط جهاز الطفل.") }
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isLoading = false, errorBanner = err.localizedMessage) }
                }
            )
        }
    }

    /** Child device flow: submit pairing code or scanned QR URI (`dune://pair?...`). */
    fun submitChildJoinRequest(rawCodeOrQr: String, profileLabel: String) {
        val user = authProvider.currentUser()
        if (user == null) {
            _uiState.update { it.copy(errorBanner = "سجّل الدخول بحساب Google أولاً للانضمام لعائلة ولي الأمر.") }
            return
        }
        val cleanCode = CanonicalSecurityCodec.extractCodeFromQrOrText(rawCodeOrQr)
        if (cleanCode.length < 6) {
            _uiState.update { it.copy(errorBanner = "أدخل رمز الإقران المؤقت المكوّن من 8 رموز أو رابط QR.") }
            return
        }
        val codeHash = CanonicalSecurityCodec.pairingCodeHash(cleanCode)
        val childLabel = profileLabel.trim().ifBlank { user.displayName.take(40) }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorBanner = null) }
            val lookup = backend.lookupPairingTicket(codeHash)
            val ticket = lookup.getOrNull()
            if (ticket == null) {
                _uiState.update {
                    it.copy(isLoading = false, errorBanner = "رمز الإقران غير صحيح أو غير موجود.")
                }
                return@launch
            }
            if (ticket.status != PairingTicketStatus.OPEN) {
                _uiState.update {
                    it.copy(isLoading = false, errorBanner = "تم استخدام هذا الرمز مسبقاً أو لم يعد متاحاً.")
                }
                return@launch
            }
            if (System.currentTimeMillis() > ticket.expiresAtEpochMs) {
                _uiState.update {
                    it.copy(isLoading = false, errorBanner = "انتهت صلاحية رمز الإقران. اطلب رمزاً جديداً من ولي الأمر.")
                }
                return@launch
            }
            if (ticket.parentDeviceId == _uiState.value.localDeviceId) {
                _uiState.update {
                    it.copy(isLoading = false, errorBanner = "لا يمكن ربط جهاز ولي الأمر بنفسه كجهاز طفل.")
                }
                return@launch
            }

            // Verify parent's cryptographic signature on the pairing ticket!
            val canonicalTicket = CanonicalSecurityCodec.canonicalPairingTicketPayload(
                codeHash = ticket.codeHash,
                familyId = ticket.familyId,
                parentDeviceId = ticket.parentDeviceId,
                nonce = ticket.nonce,
                expiresAtEpochMs = ticket.expiresAtEpochMs
            )
            val sigOk = CanonicalSecurityCodec.verifyEcdsaP256(
                ticket.parentPublicKeyBase64,
                canonicalTicket.toByteArray(StandardCharsets.UTF_8),
                ticket.signatureBase64
            )
            if (!sigOk) {
                _uiState.update {
                    it.copy(isLoading = false, errorBanner = "توقيع تذكرة الإقران غير صالح. تم رفض الطلب لحمايتك.")
                }
                return@launch
            }

            backend.claimPairingTicket(
                codeHash = codeHash,
                childUid = user.uid,
                childDeviceId = _uiState.value.localDeviceId,
                childDeviceName = _uiState.value.localDeviceName,
                childProfileLabel = childLabel
            ).fold(
                onSuccess = {
                    syncStore.saveRoleAndFamily(
                        DeviceSecurityRole.PENDING_CHILD_PAIRING,
                        ticket.familyId,
                        ticket.parentPublicKeyBase64
                    )
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            role = DeviceSecurityRole.PENDING_CHILD_PAIRING,
                            statusBanner = "تم إرسال طلب الربط. بانتظار موافقة ولي الأمر بالبصمة على جهازه الموثوق."
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorBanner = "تعذّر إرسال طلب الإقران: ${err.localizedMessage}"
                        )
                    }
                }
            )
        }
    }

    // -------------------------------------------------------------------------
    // Module 8: Sensitive Action Approval Requests (Biometric Signed & Bound)
    // -------------------------------------------------------------------------

    fun submitSensitiveActionForApproval(
        request: AiToolActionRequest,
        onResult: (Result<SensitiveActionApproval>) -> Unit = {}
    ) {
        val fam = _uiState.value.family
        val user = authProvider.currentUser()
        if (fam == null || user == null) {
            val err = IllegalStateException("Family protection is not linked to an authenticated account.")
            onResult(Result.failure(err))
            return
        }
        viewModelScope.launch {
            val payloadHash = CanonicalSecurityCodec.canonicalActionRequestPayloadHash(
                operationType = request.operationType,
                title = request.title,
                destination = request.destination,
                affectedResources = request.affectedResources,
                rawPayload = request.rawPayload
            )
            val approval = SensitiveActionApproval(
                requestId = "apr_${UUID.randomUUID().toString().replace("-", "").take(20)}",
                familyId = fam.familyId,
                parentUid = fam.parentUid,
                childUid = user.uid,
                childDeviceId = _uiState.value.localDeviceId,
                childProfileLabel = user.displayName.take(60),
                operationType = request.operationType,
                operationTitle = request.title.take(160),
                destination = request.destination.take(240),
                affectedResources = request.affectedResources.take(500),
                consequences = request.consequences.take(500),
                payloadSha256 = payloadHash,
                challengeNonce = CanonicalSecurityCodec.generateNonce(18),
                challengeExpiresAtEpochMs = System.currentTimeMillis() + APPROVAL_CHALLENGE_TTL_MS,
                status = ApprovalStatus.PENDING,
                createdAtEpochMs = System.currentTimeMillis()
            )
            val res = backend.submitApprovalRequest(approval, fam.memberUids)
            if (res.isSuccess) {
                appendAudit(
                    familyId = fam.familyId,
                    parentUid = fam.parentUid,
                    actorRole = if (user.uid == fam.parentUid) "PARENT" else "CHILD",
                    eventType = "APPROVAL_REQUESTED",
                    summary = "${request.operationType.name}: ${request.title}",
                    outcome = AuditOutcome.PENDING,
                    policyVersion = fam.activePolicyVersion,
                    memberUids = fam.memberUids
                )
                onResult(Result.success(approval))
            } else {
                onResult(Result.failure(res.exceptionOrNull() ?: IllegalStateException("Failed to submit approval")))
            }
        }
    }

    fun decideApprovalRequest(request: SensitiveActionApproval, approve: Boolean) {
        val fam = requireTrustedParentFamily() ?: return
        if (request.status != ApprovalStatus.PENDING) {
            _uiState.update { it.copy(errorBanner = "تم البت في هذا الطلب مسبقاً ولا يمكن تغييره.") }
            return
        }
        val now = System.currentTimeMillis()
        if (now > request.challengeExpiresAtEpochMs) {
            viewModelScope.launch {
                backend.expireApprovalRequest(fam.familyId, request.requestId)
                _uiState.update { it.copy(errorBanner = "انتهت صلاحية هذا الطلب.") }
            }
            return
        }
        val tokenExpiresAt = now + APPROVAL_TOKEN_TTL_MS
        val canonicalDecision = CanonicalSecurityCodec.canonicalApprovalDecisionPayload(
            requestId = request.requestId,
            familyId = request.familyId,
            childDeviceId = request.childDeviceId,
            operationType = request.operationType,
            destination = request.destination,
            payloadSha256 = request.payloadSha256,
            challengeNonce = request.challengeNonce,
            approved = approve,
            decisionExpiresAtEpochMs = tokenExpiresAt
        )

        requestBiometricSignature(
            prompt = PendingBiometricPrompt(
                titleAr = "تحقق من هويتك للمتابعة",
                titleEn = "Verify your identity to continue",
                subtitleAr = if (approve) "توقيع موافقة لمرة واحدة على هذه العملية فقط" else "تأكيد رفض العملية الحساسة",
                subtitleEn = if (approve) "Sign single-use approval bound to this exact action" else "Sign rejection of this sensitive action",
                operationSummaryAr = "${if (approve) "موافقة" else "رفض"}: ${request.operationTitle} (${request.destination})",
                operationSummaryEn = "${if (approve) "Approve" else "Reject"}: ${request.operationTitle} (${request.destination})",
                canonicalDataToSign = canonicalDecision.toByteArray(StandardCharsets.UTF_8)
            )
        ) { signed ->
            _uiState.update { it.copy(isLoading = true, errorBanner = null) }
            backend.recordApprovalDecision(
                familyId = fam.familyId,
                requestId = request.requestId,
                approved = approve,
                decisionSignatureBase64 = signed.signatureBase64,
                signerDeviceId = _uiState.value.localDeviceId,
                decidedAtEpochMs = now,
                decisionExpiresAtEpochMs = if (approve) tokenExpiresAt else null
            ).fold(
                onSuccess = {
                    appendAudit(
                        familyId = fam.familyId,
                        parentUid = fam.parentUid,
                        actorRole = "PARENT",
                        eventType = if (approve) "ACTION_APPROVED" else "ACTION_REJECTED",
                        summary = "${request.operationType.name}: ${request.operationTitle} -> ${request.destination}",
                        outcome = if (approve) AuditOutcome.ALLOWED else AuditOutcome.DENIED,
                        policyVersion = fam.activePolicyVersion,
                        memberUids = fam.memberUids
                    )
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            route = ParentSecurityRoute.OVERVIEW,
                            statusBanner = if (approve) {
                                "تم إصدار موافقة موقّعة قصيرة الأجل لهذه العملية فقط (تنتهي خلال 3 دقائق)."
                            } else {
                                "تم رفض العملية وتسجيل القرار في سجل التدقيق."
                            }
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isLoading = false, errorBanner = err.localizedMessage) }
                }
            )
        }
    }

    // -------------------------------------------------------------------------
    // High-Assurance Parent Device Revocation & Replacement
    // -------------------------------------------------------------------------

    fun revokeCurrentParentDevice(enteredRecoveryCode: String) {
        val fam = _uiState.value.family ?: return
        val user = authProvider.currentUser() ?: return
        if (user.uid != fam.parentUid || !user.emailVerified) {
            _uiState.update { it.copy(errorBanner = "غير مصرح: حساب ولي الأمر الموثّق فقط يمكنه تنفيذ الاسترداد.") }
            return
        }
        val expectedHash = fam.recoveryCodeHash
        if (!expectedHash.isNullOrBlank()) {
            val enteredHash = CanonicalSecurityCodec.recoveryCodeHash(enteredRecoveryCode)
            if (enteredHash != expectedHash) {
                _uiState.update {
                    it.copy(errorBanner = "رمز الاسترداد غير صحيح. لا يمكن استبدال جهاز ولي الأمر عبر البريد وحده.")
                }
                return
            }
        } else {
            _uiState.update {
                it.copy(errorBanner = "لا يوجد رمز استرداد مسجّل لإلغاء الجهاز الحالي.")
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorBanner = null) }
            backend.revokeParentDevice(fam.familyId, fam.revokedDeviceCount + 1).fold(
                onSuccess = {
                    if (fam.activeParentDeviceId == _uiState.value.localDeviceId) {
                        keyManager.deleteParentSigningKey()
                    }
                    appendAudit(
                        familyId = fam.familyId,
                        parentUid = fam.parentUid,
                        actorRole = "PARENT",
                        eventType = "PARENT_DEVICE_REVOKED",
                        summary = "Revoked previous trusted parent device ${fam.parentDeviceName} via recovery code",
                        outcome = AuditOutcome.REVOKED,
                        policyVersion = fam.activePolicyVersion,
                        memberUids = fam.memberUids
                    )
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            hasLocalKey = keyManager.hasParentSigningKey(),
                            role = DeviceSecurityRole.REVOKED_PARENT_DEVICE,
                            statusBanner = "تم إلغاء الجهاز السابق ومفاتيحه. يمكنك الآن تسجيل الجهاز البديل بالبصمة."
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isLoading = false, errorBanner = err.localizedMessage) }
                }
            )
        }
    }

    fun registerReplacementParentDevice() {
        val fam = _uiState.value.family ?: return
        val user = authProvider.currentUser() ?: return
        if (fam.parentDeviceStatus != ParentDeviceStatus.REVOKED) {
            _uiState.update { it.copy(errorBanner = "يجب إلغاء الجهاز السابق أولاً قبل تسجيل جهاز بديل.") }
            return
        }
        // Always rotate local Keystore key pair & device binding ID for replacement
        keyManager.deleteParentSigningKey()
        val replacementDeviceId = if (_uiState.value.localDeviceId == fam.activeParentDeviceId) {
            "dev_${UUID.randomUUID().toString().replace("-", "").take(24)}"
        } else {
            _uiState.value.localDeviceId
        }
        val challenge = "DUNE_REPLACE_PARENT|family=${fam.familyId}|newDev=$replacementDeviceId|nonce=${CanonicalSecurityCodec.generateNonce()}"

        requestBiometricSignature(
            prompt = PendingBiometricPrompt(
                titleAr = "تحقق من هويتك للمتابعة",
                titleEn = "Verify your identity to continue",
                subtitleAr = "إنشاء مفتاح جديد وتسجيل الجهاز البديل كجهاز ولي الأمر الوحيد",
                subtitleEn = "Generate a fresh key and register this replacement parent device",
                operationSummaryAr = "تفعيل الجهاز «${_uiState.value.localDeviceName}» وإبطال مفاتيح الجهاز القديم نهائياً.",
                operationSummaryEn = "Activate ${_uiState.value.localDeviceName} with a new ECDSA P-256 hardware key.",
                canonicalDataToSign = challenge.toByteArray(StandardCharsets.UTF_8),
                requiresKeyCreation = true
            )
        ) { signed ->
            _uiState.update { it.copy(isLoading = true, errorBanner = null) }
            val newRecoveryCode = CanonicalSecurityCodec.generateRecoveryCode()
            val newRecoveryHash = CanonicalSecurityCodec.recoveryCodeHash(newRecoveryCode)
            backend.replaceRevokedParentDevice(
                familyId = fam.familyId,
                newDeviceId = replacementDeviceId,
                newDeviceName = _uiState.value.localDeviceName,
                newPublicKeyBase64 = signed.publicKeyBase64,
                hardwareBacked = signed.hardwareBacked,
                newRecoveryCodeHash = newRecoveryHash
            ).fold(
                onSuccess = {
                    syncStore.saveRoleAndFamily(
                        DeviceSecurityRole.TRUSTED_PARENT,
                        fam.familyId,
                        signed.publicKeyBase64
                    )
                    appendAudit(
                        familyId = fam.familyId,
                        parentUid = fam.parentUid,
                        actorRole = "PARENT",
                        eventType = "PARENT_DEVICE_REPLACED",
                        summary = "Registered replacement trusted parent device ${_uiState.value.localDeviceName}",
                        outcome = AuditOutcome.VERIFIED,
                        policyVersion = fam.activePolicyVersion,
                        memberUids = fam.memberUids
                    )
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            localDeviceId = replacementDeviceId,
                            role = DeviceSecurityRole.TRUSTED_PARENT,
                            newRecoveryCodeAfterReplace = newRecoveryCode,
                            statusBanner = "تم تسجيل الجهاز البديل بنجاح. احفظ رمز الاسترداد الجديد في مكان آمن."
                        )
                    }
                    refreshAndBindForUser(user)
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isLoading = false, errorBanner = err.localizedMessage) }
                }
            )
        }
    }

    // -------------------------------------------------------------------------
    // Prompt Evaluation Helper (Used by Chat Pipeline)
    // -------------------------------------------------------------------------

    fun evaluateChatPrompt(promptText: String): PolicyEvaluationResult =
        policyEngine.evaluateUserPrompt(promptText, _uiState.value.activePolicy)

    fun evaluateToolAction(request: AiToolActionRequest): PolicyEvaluationResult =
        policyEngine.evaluateToolRequest(
            request.copy(isOffline = !isNetworkConnected()),
            _uiState.value.activePolicy
        )

    private fun requireTrustedParentFamily(): FamilyAuthorityRecord? {
        val state = _uiState.value
        val user = authProvider.currentUser()
        if (user == null || !user.emailVerified) {
            _uiState.update { it.copy(errorBanner = "سجّل الدخول بحساب Google موثّق أولاً.") }
            return null
        }
        val fam = state.family
        if (fam == null || state.role != DeviceSecurityRole.TRUSTED_PARENT) {
            _uiState.update {
                it.copy(errorBanner = "هذا الإجراء متاح حصراً من جهاز ولي الأمر الموثوق المسجّل.")
            }
            return null
        }
        if (fam.parentDeviceStatus != ParentDeviceStatus.ACTIVE) {
            _uiState.update {
                it.copy(errorBanner = "جهاز ولي الأمر مُلغى حالياً. أكمل إجراء الاسترداد أولاً.")
            }
            return null
        }
        return fam
    }

    private suspend fun appendAudit(
        familyId: String,
        parentUid: String,
        actorRole: String,
        eventType: String,
        summary: String,
        outcome: AuditOutcome,
        policyVersion: Int,
        memberUids: List<String>
    ) {
        val uid = authProvider.currentUser()?.uid ?: return
        val prevHash = syncStore.getLastAuditHash()
        val occurredAt = System.currentTimeMillis()
        val devId = _uiState.value.localDeviceId.ifBlank { syncStore.getOrCreateDeviceId() }
        val entryHash = CanonicalSecurityCodec.computeAuditEntryHash(
            prevHash = prevHash,
            familyId = familyId,
            actorUid = uid,
            actorRole = actorRole,
            actorDeviceId = devId,
            eventType = eventType,
            summary = summary,
            outcome = outcome,
            policyVersion = policyVersion,
            occurredAtEpochMs = occurredAt
        )
        val entry = SecurityAuditEntry(
            logId = "aud_${UUID.randomUUID().toString().replace("-", "").take(20)}",
            familyId = familyId,
            parentUid = parentUid,
            actorUid = uid,
            actorRole = actorRole,
            actorDeviceId = devId,
            eventType = eventType,
            summary = summary,
            outcome = outcome,
            policyVersion = policyVersion,
            prevHash = prevHash,
            entryHash = entryHash,
            occurredAtEpochMs = occurredAt
        )
        if (backend.appendAuditEntry(entry, memberUids).isSuccess) {
            syncStore.saveLastAuditHash(entryHash)
        }
    }

    private fun isNetworkConnected(): Boolean = runCatching {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }.getOrDefault(true)

    private fun buildFriendlyDeviceName(): String {
        val mfg = Build.MANUFACTURER?.trim().orEmpty()
        val model = Build.MODEL?.trim().orEmpty()
        return when {
            model.isBlank() -> "Android Device"
            mfg.isNotBlank() && !model.startsWith(mfg, ignoreCase = true) ->
                "${mfg.replaceFirstChar { it.uppercaseChar() }} $model"
            else -> model
        }.take(120)
    }

    private fun levelLabelAr(level: SafetyLevel): String = when (level) {
        SafetyLevel.STRICT -> "صارم"
        SafetyLevel.BALANCED -> "متوازن"
        SafetyLevel.STANDARD -> "قياسي"
    }

    companion object {
        fun factory(context: Context): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val appCtx = context.applicationContext
                val keyMgr = AndroidKeystoreSecureKeyManager()
                return ParentSecurityViewModel(
                    appContext = appCtx,
                    authProvider = FirebaseParentAuthProvider(),
                    keyManager = keyMgr,
                    biometricAuthorizer = AndroidBiometricAuthorizer(appCtx, keyMgr),
                    syncStore = DataStorePolicySyncStore(appCtx),
                    backend = FirestoreParentSecurityBackend(appCtx)
                ) as T
            }
        }
    }
}
