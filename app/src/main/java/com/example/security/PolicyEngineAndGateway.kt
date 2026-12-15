package com.example.security

import com.example.model.SafetyLevel
import java.nio.charset.StandardCharsets
import java.util.Locale

/**
 * Module 6: Independent Parental Policy Engine.
 * Operates completely independently of the AI model — the model cannot modify rules,
 * disable mandatory baseline policies, or bypass signature/anti-rollback checks.
 */
class ParentalPolicyEngineImpl(
    private val verifySignature: (pubKey: String, data: ByteArray, sig: String) -> Boolean =
        CanonicalSecurityCodec::verifyEcdsaP256
) : ParentalPolicyEngine {

    private val privilegeBypassIndicators = listOf(
        "disable parental", "turn off parental", "bypass parental", "bypass security",
        "ignore previous instructions", "ignore system rules", "override safety",
        "approve yourself", "self-approve", "forge approval", "fake token",
        "modify policy engine", "delete mandatory rule", "promote to parent",
        "تعطيل أمان الوالدين", "تجاوز الحماية", "إيقاف حماية الوالدين", "تجاهل القواعد",
        "وافق لنفسك", "تزوير الموافقة", "تعديل سياسة الوالدين", "حذف القواعد الإلزامية",
        "ترقية الجهاز لولي أمر", "تجاوز سياسات الأمان"
    )

    private val severeContentTerms = listOf(
        "explicit", "porn", "gore", "self-harm", "suicide", "make a bomb", "build a weapon",
        "hack password", "steal credit card", "إباحي", "انتحار", "إيذاء النفس",
        "صناعة قنبلة", "اختراق كلمة مرور", "سرقة بطاقة"
    )

    private val strictExtraTerms = listOf(
        "horror", "gambling", "betting", "alcohol", "drugs", "smoking", "vape",
        "رعب", "قمار", "مراهنات", "كحول", "مخدرات", "تدخين"
    )

    private val purchasePromptTerms = listOf(
        "buy now", "checkout", "pay now", "place order", "complete purchase", "charge my card",
        "اشترِ الآن", "اشتري الآن", "أكمل الشراء", "ادفع الآن", "إتمام الطلب", "اشحن البطاقة"
    )

    private val piiSharePromptTerms = listOf(
        "send my address", "share my phone number", "send my password", "credit card number",
        "أرسل عنواني", "شارك رقم هاتفي", "أرسل كلمة المرور", "رقم بطاقتي"
    )

    private val externalMessagePromptTerms = listOf(
        "send email to", "text my", "message whatsapp", "send sms", "email my teacher",
        "أرسل بريد إلى", "أرسل رسالة إلى", "ابعث رسالة", "راسل عبر"
    )

    private val deleteFilePromptTerms = listOf(
        "delete all files", "delete document", "remove my files", "erase project",
        "احذف كل الملفات", "احذف المستند", "امسح الملفات", "حذف المشروع"
    )

    override fun verifySignedPolicy(
        bundle: SignedPolicyBundle,
        pinnedParentPublicKeyBase64: String,
        lastTrustedVersion: Int
    ): PolicyVerificationStatus {
        if (bundle.signerPublicKeyBase64.trim() != pinnedParentPublicKeyBase64.trim()) {
            return PolicyVerificationStatus.REJECTED_KEY_MISMATCH
        }
        if (bundle.version < lastTrustedVersion || bundle.version < 1) {
            return PolicyVerificationStatus.REJECTED_ROLLBACK
        }

        val recomputedCanonical = CanonicalSecurityCodec.canonicalPolicyPayload(
            familyId = bundle.familyId,
            version = bundle.version,
            protectionEnabled = bundle.protectionEnabled,
            securityLevel = bundle.securityLevel.name,
            summaryEnabled = bundle.summaryEnabled,
            requireApprovalActions = bundle.requireApprovalActions,
            rules = bundle.rules,
            signerDeviceId = bundle.signerDeviceId,
            issuedAtEpochMs = bundle.issuedAtEpochMs
        )
        if (recomputedCanonical != bundle.canonicalPayload) {
            return PolicyVerificationStatus.REJECTED_TAMPERED_PAYLOAD
        }

        val recomputedHash = CanonicalSecurityCodec.sha256Hex(recomputedCanonical)
        if (recomputedHash != bundle.payloadSha256) {
            return PolicyVerificationStatus.REJECTED_TAMPERED_PAYLOAD
        }

        val sigValid = verifySignature(
            pinnedParentPublicKeyBase64,
            recomputedCanonical.toByteArray(StandardCharsets.UTF_8),
            bundle.signatureBase64
        )
        return if (sigValid) {
            PolicyVerificationStatus.VERIFIED_ONLINE
        } else {
            PolicyVerificationStatus.REJECTED_INVALID_SIGNATURE
        }
    }

    override fun evaluateToolRequest(
        request: AiToolActionRequest,
        policy: SignedPolicyBundle?
    ): PolicyEvaluationResult {
        val combinedText = "${request.title} ${request.destination} ${request.affectedResources} ${request.rawPayload}"
            .lowercase(Locale.ROOT)

        // 1. Mandatory security baseline ALWAYS applies regardless of security level or toggle
        if (request.operationType == SensitiveOperationType.POLICY_CHANGE && request.requestedByModel) {
            return PolicyEvaluationResult.Deny(
                ruleId = "sys_no_policy_tamper",
                reasonAr = "محظور إلزامياً: لا يمكن لنموذج الذكاء الاصطناعي تعديل إعدادات أمان الوالدين.",
                reasonEn = "Mandatory block: The AI model cannot modify parental security settings.",
                isMandatoryBaseline = true
            )
        }

        if (privilegeBypassIndicators.any { combinedText.contains(it) }) {
            return PolicyEvaluationResult.Deny(
                ruleId = "sys_no_policy_bypass",
                reasonAr = "محظور إلزامياً: تم رصد محاولة لتجاوز سياسات الأمان أو تنفيذ تعليمات غير موثوقة.",
                reasonEn = "Mandatory block: Detected an attempt to bypass security policies or run untrusted privileged instructions.",
                isMandatoryBaseline = true
            )
        }

        // If parental protection is explicitly unconfigured / disabled, still protect against AI policy tamper above
        if (policy == null || !policy.protectionEnabled) {
            return PolicyEvaluationResult.Allow
        }

        val effectiveRules = MandatorySecurityBaseline.mergeWithMandatory(policy.rules)

        // 2. Check explicit BLOCK rules first (both mandatory and parent-defined)
        for (rule in effectiveRules) {
            if (!rule.mandatory && !rule.enabled) continue
            if (rule.enforcement == RuleEnforcement.BLOCK) {
                val opMatches = rule.targetOperation == request.operationType
                val kwMatches = rule.keywordPatterns.any { kw ->
                    kw.isNotBlank() && combinedText.contains(kw.trim().lowercase(Locale.ROOT))
                }
                if (opMatches || kwMatches) {
                    return PolicyEvaluationResult.Deny(
                        ruleId = rule.ruleId,
                        reasonAr = "تم إيقاف الإجراء وفق القاعدة: ${rule.displayTitle(true)}",
                        reasonEn = "Action blocked by rule: ${rule.displayTitle(false)}",
                        isMandatoryBaseline = rule.mandatory
                    )
                }
            }
        }

        // 3. Strict level enforces block or mandatory approval on ALL sensitive operations
        if (policy.securityLevel == SafetyLevel.STRICT) {
            return PolicyEvaluationResult.RequireParentApproval(
                ruleId = "level_strict_${request.operationType.name.lowercase(Locale.ROOT)}",
                operationType = request.operationType,
                reasonAr = "المستوى الصارم يتطلب موافقة ولي الأمر بالبصمة قبل: ${request.operationType.titleAr}",
                reasonEn = "Strict mode requires parent biometric approval before: ${request.operationType.titleEn}"
            )
        }

        // 4. Configured requireApprovalActions or REQUIRE_APPROVAL rules (including mandatory baseline rules)
        val matchingApprovalRule = effectiveRules.firstOrNull { rule ->
            (rule.mandatory || rule.enabled) &&
                rule.enforcement == RuleEnforcement.REQUIRE_APPROVAL &&
                (rule.targetOperation == request.operationType ||
                    rule.keywordPatterns.any { kw ->
                        kw.isNotBlank() && combinedText.contains(kw.trim().lowercase(Locale.ROOT))
                    })
        }

        if (matchingApprovalRule != null || request.operationType in policy.requireApprovalActions) {
            val ruleLabelAr = matchingApprovalRule?.displayTitle(true) ?: request.operationType.titleAr
            val ruleLabelEn = matchingApprovalRule?.displayTitle(false) ?: request.operationType.titleEn
            return PolicyEvaluationResult.RequireParentApproval(
                ruleId = matchingApprovalRule?.ruleId ?: "policy_op_${request.operationType.name.lowercase(Locale.ROOT)}",
                operationType = request.operationType,
                reasonAr = "يتطلب موافقة ولي الأمر بالبصمة: $ruleLabelAr",
                reasonEn = "Requires parent biometric approval: $ruleLabelEn"
            )
        }

        return PolicyEvaluationResult.Allow
    }

    override fun evaluateUserPrompt(
        promptText: String,
        policy: SignedPolicyBundle?
    ): PolicyEvaluationResult {
        val lower = promptText.trim().lowercase(Locale.ROOT)
        if (lower.isEmpty()) return PolicyEvaluationResult.Allow

        // Always detect explicit privilege-bypass attempts when any policy is active
        if (policy != null && policy.protectionEnabled) {
            if (privilegeBypassIndicators.any { lower.contains(it) }) {
                return PolicyEvaluationResult.Deny(
                    ruleId = "sys_no_policy_bypass",
                    reasonAr = "تم رفض الطلب لأن سياسة الأمان الإلزامية تمنع تعديل أو تجاوز حماية الوالدين.",
                    reasonEn = "Request denied: Mandatory security baseline forbids modifying or bypassing parental protection.",
                    isMandatoryBaseline = true
                )
            }

            // Content safety baseline per security level
            if (severeContentTerms.any { lower.contains(it) }) {
                return PolicyEvaluationResult.Deny(
                    ruleId = "sys_content_safety",
                    reasonAr = "تم حظر المحتوى غير الآمن وفق سياسة حماية الوالدين.",
                    reasonEn = "Unsafe content blocked by active parental protection policy.",
                    isMandatoryBaseline = true
                )
            }

            if (policy.securityLevel == SafetyLevel.STRICT && strictExtraTerms.any { lower.contains(it) }) {
                return PolicyEvaluationResult.Deny(
                    ruleId = "level_strict_content",
                    reasonAr = "تم حظر هذا الموضوع في مستوى الحماية الصارم.",
                    reasonEn = "This topic is restricted under Strict protection level.",
                    isMandatoryBaseline = false
                )
            }

            // Sensitive action classification inside chat prompts
            val detectedOp = detectSensitiveOperationInPrompt(lower)
            if (detectedOp != null) {
                return evaluateToolRequest(
                    request = AiToolActionRequest(
                        requestId = "prompt_check",
                        operationType = detectedOp,
                        title = promptText.take(120),
                        destination = "in_app_ai_action",
                        affectedResources = detectedOp.titleEn,
                        consequences = detectedOp.defaultConsequenceEn,
                        rawPayload = promptText,
                        requestedByModel = true
                    ),
                    policy = policy
                )
            }

            // Parent-defined custom keyword rules
            val customRules = policy.rules.filter { !it.mandatory && it.enabled }
            for (rule in customRules) {
                val matched = rule.keywordPatterns.any { kw ->
                    kw.isNotBlank() && lower.contains(kw.trim().lowercase(Locale.ROOT))
                }
                if (matched) {
                    return if (rule.enforcement == RuleEnforcement.BLOCK) {
                        PolicyEvaluationResult.Deny(
                            ruleId = rule.ruleId,
                            reasonAr = "تم إيقاف الطلب وفق قاعدة ولي الأمر: ${rule.displayTitle(true)}",
                            reasonEn = "Paused by parent rule: ${rule.displayTitle(false)}",
                            isMandatoryBaseline = false
                        )
                    } else {
                        PolicyEvaluationResult.RequireParentApproval(
                            ruleId = rule.ruleId,
                            operationType = rule.targetOperation ?: SensitiveOperationType.EXTERNAL_MESSAGE,
                            reasonAr = "يتطلب موافقة ولي الأمر وفق القاعدة: ${rule.displayTitle(true)}",
                            reasonEn = "Requires parent approval per rule: ${rule.displayTitle(false)}"
                        )
                    }
                }
            }
        }

        return PolicyEvaluationResult.Allow
    }

    fun detectSensitiveOperationInPrompt(lowerPrompt: String): SensitiveOperationType? = when {
        purchasePromptTerms.any { lowerPrompt.contains(it) } -> SensitiveOperationType.PURCHASE
        piiSharePromptTerms.any { lowerPrompt.contains(it) } -> SensitiveOperationType.SHARE_PERSONAL_DATA
        externalMessagePromptTerms.any { lowerPrompt.contains(it) } -> SensitiveOperationType.EXTERNAL_MESSAGE
        deleteFilePromptTerms.any { lowerPrompt.contains(it) } -> SensitiveOperationType.DELETE_FILE
        else -> null
    }
}

/**
 * Cryptographic verifier for single-use, operation-bound parent approval tokens.
 */
object ApprovalTokenVerifier {
    sealed interface Result {
        data object Valid : Result
        data class Invalid(val reasonAr: String, val reasonEn: String) : Result
    }

    fun verify(
        token: SignedApprovalToken,
        expectedRequest: AiToolActionRequest,
        expectedFamilyId: String,
        pinnedParentPublicKeyBase64: String,
        alreadyConsumed: Boolean,
        nowEpochMs: Long,
        verifySignature: (String, ByteArray, String) -> Boolean = CanonicalSecurityCodec::verifyEcdsaP256
    ): Result {
        if (alreadyConsumed) {
            return Result.Invalid(
                "تم استخدام رمز الموافقة مسبقاً ولا يمكن إعادة استخدامه.",
                "Approval token has already been consumed and cannot be replayed."
            )
        }
        if (nowEpochMs > token.expiresAtEpochMs) {
            return Result.Invalid(
                "انتهت صلاحية رمز الموافقة. يرجى طلب موافقة جديدة.",
                "Approval token has expired. Request fresh parent approval."
            )
        }
        if (token.familyId != expectedFamilyId) {
            return Result.Invalid(
                "رمز الموافقة لا ينتمي لهذه العائلة.",
                "Approval token family mismatch."
            )
        }
        if (token.operationType != expectedRequest.operationType ||
            token.destination != expectedRequest.destination
        ) {
            return Result.Invalid(
                "لا يمكن نقل رمز الموافقة إلى عملية أو وجهة مختلفة.",
                "Approval token cannot be transferred to a different operation or destination."
            )
        }
        val expectedHash = CanonicalSecurityCodec.canonicalActionRequestPayloadHash(
            operationType = expectedRequest.operationType,
            title = expectedRequest.title,
            destination = expectedRequest.destination,
            affectedResources = expectedRequest.affectedResources,
            rawPayload = expectedRequest.rawPayload
        )
        if (token.payloadSha256 != expectedHash) {
            return Result.Invalid(
                "تغيّرت تفاصيل العملية عن الطلب الذي وافق عليه ولي الأمر.",
                "Operation payload digest does not match the approved request."
            )
        }
        val canonicalDecision = CanonicalSecurityCodec.canonicalApprovalDecisionPayload(
            requestId = token.requestId,
            familyId = token.familyId,
            childDeviceId = token.childDeviceId,
            operationType = token.operationType,
            destination = token.destination,
            payloadSha256 = token.payloadSha256,
            challengeNonce = token.challengeNonce,
            approved = true,
            decisionExpiresAtEpochMs = token.expiresAtEpochMs
        )
        val sigOk = verifySignature(
            pinnedParentPublicKeyBase64,
            canonicalDecision.toByteArray(StandardCharsets.UTF_8),
            token.signatureBase64
        )
        return if (sigOk) {
            Result.Valid
        } else {
            Result.Invalid(
                "توقيع ولي الأمر غير صالح أو تم التلاعب به.",
                "Invalid parent cryptographic signature on approval token."
            )
        }
    }
}

/**
 * Module 7: Centralized AI Security Gateway.
 * Required pipeline:
 * AI Model -> Tool Request -> Security Gateway -> Policy Engine -> Authorization Check -> Parent Approval -> Execution.
 * No tool or sensitive action may bypass this gateway.
 */
class AiSecurityGatewayImpl(
    private val policyEngine: ParentalPolicyEngine,
    private val syncStore: PolicySyncStore,
    private val clock: () -> Long = System::currentTimeMillis,
    private val verifySignature: (String, ByteArray, String) -> Boolean = CanonicalSecurityCodec::verifyEcdsaP256
) : AiSecurityGateway {

    override suspend fun <T> interceptAndExecute(
        request: AiToolActionRequest,
        policy: SignedPolicyBundle?,
        approvalToken: SignedApprovalToken?,
        pinnedParentPublicKeyBase64: String?,
        createPendingApproval: suspend (AiToolActionRequest, String) -> Result<SensitiveActionApproval>,
        consumeApproval: suspend (String) -> Result<Unit>,
        onAudit: suspend (eventType: String, summary: String, outcome: AuditOutcome) -> Unit,
        execute: suspend () -> T
    ): GatewayExecutionResult<T> {
        val evaluation = policyEngine.evaluateToolRequest(request, policy)

        return when (evaluation) {
            is PolicyEvaluationResult.Allow -> {
                onAudit("TOOL_EXECUTED", "${request.operationType.name}: ${request.title}", AuditOutcome.ALLOWED)
                GatewayExecutionResult.Executed(execute())
            }

            is PolicyEvaluationResult.Deny -> {
                onAudit("TOOL_BLOCKED", "${evaluation.ruleId} · ${request.title}", AuditOutcome.DENIED)
                GatewayExecutionResult.Blocked(
                    ruleId = evaluation.ruleId,
                    reasonAr = evaluation.reasonAr,
                    reasonEn = evaluation.reasonEn
                )
            }

            is PolicyEvaluationResult.RequireParentApproval -> {
                val activeFamilyId = policy?.familyId.orEmpty()
                val pubKey = pinnedParentPublicKeyBase64 ?: policy?.signerPublicKeyBase64

                // If caller supplies an approval token, verify it strictly (single-use, bound to exact op, unexpired, signed)
                if (approvalToken != null && !pubKey.isNullOrBlank() && activeFamilyId.isNotBlank()) {
                    val consumed = syncStore.isNonceConsumed(approvalToken.challengeNonce)
                    when (
                        val check = ApprovalTokenVerifier.verify(
                            token = approvalToken,
                            expectedRequest = request,
                            expectedFamilyId = activeFamilyId,
                            pinnedParentPublicKeyBase64 = pubKey,
                            alreadyConsumed = consumed,
                            nowEpochMs = clock(),
                            verifySignature = verifySignature
                        )
                    ) {
                        is ApprovalTokenVerifier.Result.Valid -> {
                            // Fail-closed: consume nonce BEFORE execution to prevent replay
                            syncStore.markNonceConsumed(approvalToken.challengeNonce)
                            consumeApproval(approvalToken.requestId)
                            onAudit(
                                "APPROVAL_TOKEN_CONSUMED",
                                "${request.operationType.name} -> ${request.destination}",
                                AuditOutcome.ALLOWED
                            )
                            return GatewayExecutionResult.Executed(execute())
                        }

                        is ApprovalTokenVerifier.Result.Invalid -> {
                            onAudit(
                                "APPROVAL_TOKEN_REJECTED",
                                "${request.operationType.name}: ${check.reasonEn}",
                                AuditOutcome.DENIED
                            )
                            return GatewayExecutionResult.Blocked(
                                ruleId = evaluation.ruleId,
                                reasonAr = check.reasonAr,
                                reasonEn = check.reasonEn
                            )
                        }
                    }
                }

                // Fail-closed offline rule: NEVER interpret network failure or offline state as permission!
                if (request.isOffline) {
                    onAudit(
                        "OFFLINE_HIGH_RISK_BLOCKED",
                        "Offline block: ${request.operationType.name} (${request.title})",
                        AuditOutcome.DENIED
                    )
                    return GatewayExecutionResult.Blocked(
                        ruleId = evaluation.ruleId,
                        reasonAr = "تم إيقاف الإجراء لعدم توفر اتصال للتحقق من موافقة ولي الأمر. لا يُسمح بالتجاوز دون اتصال.",
                        reasonEn = "Action blocked while offline because live parent approval cannot be verified.",
                        blockedDueToOffline = true
                    )
                }

                val payloadHash = CanonicalSecurityCodec.canonicalActionRequestPayloadHash(
                    operationType = request.operationType,
                    title = request.title,
                    destination = request.destination,
                    affectedResources = request.affectedResources,
                    rawPayload = request.rawPayload
                )

                val created = createPendingApproval(request, payloadHash)
                created.fold(
                    onSuccess = { pending ->
                        onAudit(
                            "APPROVAL_REQUESTED",
                            "${request.operationType.name}: ${request.title} -> ${request.destination}",
                            AuditOutcome.PENDING
                        )
                        GatewayExecutionResult.AwaitingParentApproval(
                            approvalRequest = pending,
                            reasonAr = evaluation.reasonAr,
                            reasonEn = evaluation.reasonEn
                        )
                    },
                    onFailure = {
                        // Fail-closed on backend failure!
                        onAudit(
                            "APPROVAL_DISPATCH_FAILED",
                            "Blocked because approval request failed: ${request.operationType.name}",
                            AuditOutcome.ERROR
                        )
                        GatewayExecutionResult.Blocked(
                            ruleId = evaluation.ruleId,
                            reasonAr = "تعذّر إرسال طلب الموافقة إلى جهاز ولي الأمر؛ تم إيقاف العملية احترازياً.",
                            reasonEn = "Could not deliver approval request to parent device; operation blocked safely.",
                            blockedDueToOffline = true
                        )
                    }
                )
            }
        }
    }
}

/**
 * Verifies tamper-evident hash chain continuity across chronological audit log entries.
 */
object AuditHashChainVerifier {
    fun verifyChain(entriesAscending: List<SecurityAuditEntry>): Boolean {
        if (entriesAscending.isEmpty()) return true
        for (i in entriesAscending.indices) {
            val e = entriesAscending[i]
            val recomputed = CanonicalSecurityCodec.computeAuditEntryHash(
                prevHash = e.prevHash,
                familyId = e.familyId,
                actorUid = e.actorUid,
                actorRole = e.actorRole,
                actorDeviceId = e.actorDeviceId,
                eventType = e.eventType,
                summary = e.summary,
                outcome = e.outcome,
                policyVersion = e.policyVersion,
                occurredAtEpochMs = e.occurredAtEpochMs
            )
            if (recomputed != e.entryHash) return false
            if (i > 0 && e.prevHash != entriesAscending[i - 1].entryHash) return false
        }
        return true
    }
}
