package com.example.security

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyInfo
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import java.util.Locale

private const val ANDROID_KEYSTORE = "AndroidKeyStore"
private const val PARENT_KEY_ALIAS = "dune_parent_trusted_signing_ec_p256_v1"
private const val ECDSA_ALGORITHM = "SHA256withECDSA"

/**
 * Deterministic canonical encoders, SHA-256 hashing, cryptographic random tokens,
 * and ECDSA P-256 signature verification. Pure JVM compatible for security unit testing.
 */
object CanonicalSecurityCodec {
    private val secureRandom = SecureRandom()
    private val pairingAlphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".toCharArray()
    private val recoveryAlphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".toCharArray()
    const val GENESIS_HASH = "0000000000000000000000000000000000000000000000000000000000000000"

    fun sha256Hex(input: String): String = sha256Hex(input.toByteArray(StandardCharsets.UTF_8))

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) {
            val v = b.toInt() and 0xFF
            sb.append(Character.forDigit(v ushr 4, 16))
            sb.append(Character.forDigit(v and 0x0F, 16))
        }
        return sb.toString()
    }

    fun normalizeEmail(email: String): String = email.trim().lowercase(Locale.ROOT)

    fun emailHash(email: String): String = sha256Hex(normalizeEmail(email))

    fun generateNonce(byteCount: Int = 24): String {
        val bytes = ByteArray(byteCount)
        secureRandom.nextBytes(bytes)
        val sb = StringBuilder(byteCount * 2)
        for (b in bytes) {
            val v = b.toInt() and 0xFF
            sb.append(Character.forDigit(v ushr 4, 16))
            sb.append(Character.forDigit(v and 0x0F, 16))
        }
        return sb.toString()
    }

    /** Generates an 8-character single-use pairing code formatted as XXXX-XXXX (~40 bits entropy + 5-min TTL + signature). */
    fun generatePairingCode(): String {
        val raw = CharArray(8) { pairingAlphabet[secureRandom.nextInt(pairingAlphabet.size)] }
        return "${String(raw, 0, 4)}-${String(raw, 4, 4)}"
    }

    fun normalizePairingCode(input: String): String =
        input.trim().uppercase(Locale.ROOT).filter { it in 'A'..'Z' || it in '0'..'9' }

    fun pairingCodeHash(rawOrFormatted: String): String =
        sha256Hex("dune_pair_v1:${normalizePairingCode(rawOrFormatted)}")

    /** Generates a high-entropy 20-character single-use recovery code (XXXX-XXXX-XXXX-XXXX-XXXX, 100 bits). */
    fun generateRecoveryCode(): String {
        val groups = List(5) {
            CharArray(4) { recoveryAlphabet[secureRandom.nextInt(recoveryAlphabet.size)] }.concatToString()
        }
        return groups.joinToString("-")
    }

    fun recoveryCodeHash(rawOrFormatted: String): String {
        val normalized = rawOrFormatted.trim().uppercase(Locale.ROOT).filter { it in 'A'..'Z' || it in '0'..'9' }
        return sha256Hex("dune_recovery_v1:$normalized")
    }

    fun buildPairingQrUri(
        code: String,
        familyId: String,
        expiresAtEpochMs: Long,
        nonce: String
    ): String {
        val cleanCode = normalizePairingCode(code)
        return "dune://pair?v=1&c=$cleanCode&f=$familyId&e=$expiresAtEpochMs&n=$nonce"
    }

    fun extractCodeFromQrOrText(input: String): String {
        val trimmed = input.trim()
        if (trimmed.startsWith("dune://pair", ignoreCase = true)) {
            val query = trimmed.substringAfter('?', "")
            val codeParam = query.split('&')
                .mapNotNull { part ->
                    val kv = part.split('=', limit = 2)
                    if (kv.size == 2 && kv[0] == "c") kv[1] else null
                }
                .firstOrNull()
            if (!codeParam.isNullOrBlank()) return normalizePairingCode(codeParam)
        }
        return normalizePairingCode(trimmed)
    }

    fun canonicalDeviceRegistrationPayload(
        familyId: String,
        parentEmailHash: String,
        deviceId: String,
        publicKeyBase64: String,
        nonce: String,
        issuedAtEpochMs: Long
    ): String = listOf(
        "DUNE_PARENT_DEVICE_REG_V1",
        "family=$familyId",
        "emailHash=$parentEmailHash",
        "device=$deviceId",
        "pub=$publicKeyBase64",
        "nonce=$nonce",
        "iat=$issuedAtEpochMs"
    ).joinToString("|")

    fun canonicalPairingTicketPayload(
        codeHash: String,
        familyId: String,
        parentDeviceId: String,
        nonce: String,
        expiresAtEpochMs: Long
    ): String = listOf(
        "DUNE_PAIRING_TICKET_V1",
        "codeHash=$codeHash",
        "family=$familyId",
        "parentDev=$parentDeviceId",
        "nonce=$nonce",
        "exp=$expiresAtEpochMs"
    ).joinToString("|")

    fun canonicalPolicyPayload(
        familyId: String,
        version: Int,
        protectionEnabled: Boolean,
        securityLevel: String,
        summaryEnabled: Boolean,
        requireApprovalActions: List<SensitiveOperationType>,
        rules: List<StructuredAiRule>,
        signerDeviceId: String,
        issuedAtEpochMs: Long
    ): String {
        val actionsSorted = requireApprovalActions.map { it.name }.distinct().sorted().joinToString(",")
        val rulesSorted = rules.sortedBy { it.ruleId }.joinToString(";") { r ->
            val patterns = r.keywordPatterns.map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotEmpty() }.sorted().joinToString("~")
            listOf(
                r.ruleId,
                r.category.name,
                r.enforcement.name,
                r.mandatory.toString(),
                r.enabled.toString(),
                r.targetOperation?.name.orEmpty(),
                escapeField(r.titleAr),
                escapeField(r.titleEn),
                escapeField(patterns)
            ).joinToString(":")
        }
        return listOf(
            "DUNE_SIGNED_POLICY_V1",
            "family=$familyId",
            "v=$version",
            "enabled=$protectionEnabled",
            "level=$securityLevel",
            "summary=$summaryEnabled",
            "approvals=[$actionsSorted]",
            "rules=[$rulesSorted]",
            "signer=$signerDeviceId",
            "iat=$issuedAtEpochMs"
        ).joinToString("|")
    }

    fun canonicalActionRequestPayloadHash(
        operationType: SensitiveOperationType,
        title: String,
        destination: String,
        affectedResources: String,
        rawPayload: String
    ): String {
        val canonical = listOf(
            "DUNE_ACTION_REQ_V1",
            "op=${operationType.name}",
            "title=${escapeField(title)}",
            "dest=${escapeField(destination)}",
            "res=${escapeField(affectedResources)}",
            "payload=${escapeField(rawPayload)}"
        ).joinToString("|")
        return sha256Hex(canonical)
    }

    fun canonicalApprovalDecisionPayload(
        requestId: String,
        familyId: String,
        childDeviceId: String,
        operationType: SensitiveOperationType,
        destination: String,
        payloadSha256: String,
        challengeNonce: String,
        approved: Boolean,
        decisionExpiresAtEpochMs: Long
    ): String = listOf(
        "DUNE_APPROVAL_DECISION_V1",
        "req=$requestId",
        "family=$familyId",
        "childDev=$childDeviceId",
        "op=${operationType.name}",
        "dest=${escapeField(destination)}",
        "sha=$payloadSha256",
        "nonce=$challengeNonce",
        "decision=${if (approved) "APPROVED" else "REJECTED"}",
        "exp=$decisionExpiresAtEpochMs"
    ).joinToString("|")

    fun computeAuditEntryHash(
        prevHash: String,
        familyId: String,
        actorUid: String,
        actorRole: String,
        actorDeviceId: String,
        eventType: String,
        summary: String,
        outcome: AuditOutcome,
        policyVersion: Int,
        occurredAtEpochMs: Long
    ): String {
        val canonical = listOf(
            "DUNE_AUDIT_V1",
            prevHash,
            familyId,
            actorUid,
            actorRole,
            actorDeviceId,
            eventType,
            escapeField(summary),
            outcome.name,
            policyVersion.toString(),
            occurredAtEpochMs.toString()
        ).joinToString("|")
        return sha256Hex(canonical)
    }

    fun verifyEcdsaP256(
        publicKeyBase64: String,
        data: ByteArray,
        signatureBase64: String
    ): Boolean = runCatching {
        val pubBytes = decodeBase64(publicKeyBase64)
        val sigBytes = decodeBase64(signatureBase64)
        if (pubBytes.isEmpty() || sigBytes.isEmpty()) return false
        val pubKey = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(pubBytes))
        val verifier = Signature.getInstance(ECDSA_ALGORITHM)
        verifier.initVerify(pubKey)
        verifier.update(data)
        verifier.verify(sigBytes)
    }.getOrDefault(false)

    fun encodeBase64(bytes: ByteArray): String = try {
        Base64.encodeToString(bytes, Base64.NO_WRAP)
    } catch (_: Throwable) {
        rfc4648Encode(bytes)
    }

    fun decodeBase64(value: String): ByteArray = try {
        Base64.decode(value.trim(), Base64.DEFAULT)
    } catch (_: Throwable) {
        rfc4648Decode(value.trim())
    }

    private fun rfc4648Encode(input: ByteArray): String {
        val table = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
        val out = StringBuilder(((input.size + 2) / 3) * 4)
        var i = 0
        while (i < input.size) {
            val b0 = input[i++].toInt() and 0xFF
            val hasB1 = i < input.size
            val b1 = if (hasB1) input[i++].toInt() and 0xFF else 0
            val hasB2 = i < input.size
            val b2 = if (hasB2) input[i++].toInt() and 0xFF else 0
            out.append(table[b0 ushr 2])
            out.append(table[((b0 and 0x03) shl 4) or (b1 ushr 4)])
            out.append(if (hasB1) table[((b1 and 0x0F) shl 2) or (b2 ushr 6)] else '=')
            out.append(if (hasB2) table[b2 and 0x3F] else '=')
        }
        return out.toString()
    }

    private fun rfc4648Decode(raw: String): ByteArray {
        val clean = raw.filter { !it.isWhitespace() }
        if (clean.isEmpty()) return ByteArray(0)
        val out = java.io.ByteArrayOutputStream((clean.length * 3) / 4)
        var buffer = 0
        var bitsLeft = 0
        for (ch in clean) {
            if (ch == '=') break
            val value = when (ch) {
                in 'A'..'Z' -> ch - 'A'
                in 'a'..'z' -> ch - 'a' + 26
                in '0'..'9' -> ch - '0' + 52
                '+' -> 62
                '/' -> 63
                else -> return ByteArray(0)
            }
            buffer = (buffer shl 6) or value
            bitsLeft += 6
            if (bitsLeft >= 8) {
                bitsLeft -= 8
                out.write((buffer ushr bitsLeft) and 0xFF)
            }
        }
        return out.toByteArray()
    }

    private fun escapeField(raw: String): String =
        raw.replace("\\", "\\\\")
            .replace("|", "\\p")
            .replace(":", "\\c")
            .replace(";", "\\s")
}

/**
 * Module 4: Production Android Keystore ECDSA P-256 key manager.
 * - Private key NEVER leaves Android Keystore hardware/TEE boundary.
 * - Requires strong biometric authentication per signature operation (`AUTH_BIOMETRIC_STRONG`).
 * - Automatically invalidates key when new device biometrics are enrolled.
 * - Zero plaintext private key storage and zero biometric template collection.
 */
class AndroidKeystoreSecureKeyManager(
    private val alias: String = PARENT_KEY_ALIAS
) : SecureKeyManager {

    private fun loadKeyStore(): KeyStore =
        KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    override fun hasParentSigningKey(): Boolean = runCatching {
        loadKeyStore().containsAlias(alias)
    }.getOrDefault(false)

    override fun getOrCreateParentSigningKey(): KeyCreationResult {
        return try {
            val ks = loadKeyStore()
            if (ks.containsAlias(alias)) {
                val existingPub = exportPublicKeyBase64()
                if (!existingPub.isNullOrBlank()) {
                    return KeyCreationResult.Ready(existingPub, isKeyHardwareBacked())
                }
            }

            // Try StrongBox hardware module first on API 28+, then fall back to TEE AndroidKeyStore
            val created = tryGenerateKey(preferStrongBox = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
                || tryGenerateKey(preferStrongBox = false)

            if (!created) {
                return KeyCreationResult.Failed(
                    messageAr = "تعذّر إنشاء مفتاح التوقيع المحمي بالبصمة على هذا الجهاز. تأكد من تسجيل بصمة قوية في إعدادات الجهاز.",
                    messageEn = "Could not generate the biometric-protected signing key. Ensure a strong biometric is enrolled in Android Settings."
                )
            }

            val pub = exportPublicKeyBase64()
            if (pub.isNullOrBlank()) {
                KeyCreationResult.Failed(
                    messageAr = "تم إنشاء المفتاح ولكن تعذّر قراءة المفتاح العام.",
                    messageEn = "Key was generated, but exporting the public key failed."
                )
            } else {
                KeyCreationResult.Ready(pub, isKeyHardwareBacked())
            }
        } catch (e: Exception) {
            KeyCreationResult.Failed(
                messageAr = "خطأ في مخزن المفاتيح الآمن: ${e.localizedMessage ?: "تعذّر التهيئة"}",
                messageEn = "Android Keystore error: ${e.localizedMessage ?: "Initialization failed"}"
            )
        }
    }

    private fun tryGenerateKey(preferStrongBox: Boolean): Boolean = runCatching {
        val kpg = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, ANDROID_KEYSTORE)
        val builder = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY
        )
            .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
            .setDigests(KeyProperties.DIGEST_SHA256)
            .setUserAuthenticationRequired(true)
            .setInvalidatedByBiometricEnrollment(true)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // Timeout = 0 enforces FRESH strong biometric authentication for EVERY single signature operation
            builder.setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
        } else {
            @Suppress("DEPRECATION")
            builder.setUserAuthenticationValidityDurationSeconds(-1)
        }

        if (preferStrongBox && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            builder.setIsStrongBoxBacked(true)
        }

        kpg.initialize(builder.build())
        kpg.generateKeyPair()
        true
    }.getOrDefault(false)

    override fun deleteParentSigningKey() {
        runCatching {
            val ks = loadKeyStore()
            if (ks.containsAlias(alias)) {
                ks.deleteEntry(alias)
            }
        }
    }

    override fun exportPublicKeyBase64(): String? = runCatching {
        val ks = loadKeyStore()
        val cert = ks.getCertificate(alias) ?: return null
        CanonicalSecurityCodec.encodeBase64(cert.publicKey.encoded)
    }.getOrNull()

    override fun isKeyHardwareBacked(): Boolean = runCatching {
        val ks = loadKeyStore()
        val privateKey = ks.getKey(alias, null) as? PrivateKey ?: return false
        val factory = KeyFactory.getInstance(privateKey.algorithm, ANDROID_KEYSTORE)
        val info = factory.getKeySpec(privateKey, KeyInfo::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            info.securityLevel == KeyProperties.SECURITY_LEVEL_TRUSTED_ENVIRONMENT ||
                info.securityLevel == KeyProperties.SECURITY_LEVEL_STRONGBOX
        } else {
            @Suppress("DEPRECATION")
            info.isInsideSecureHardware
        }
    }.getOrDefault(false)

    override fun initBiometricSignature(): SignatureInitResult {
        return try {
            val ks = loadKeyStore()
            if (!ks.containsAlias(alias)) return SignatureInitResult.KeyMissing
            val privateKey = ks.getKey(alias, null) as? PrivateKey ?: return SignatureInitResult.KeyMissing
            val sig = Signature.getInstance(ECDSA_ALGORITHM)
            sig.initSign(privateKey)
            SignatureInitResult.Ready(sig)
        } catch (_: KeyPermanentlyInvalidatedException) {
            SignatureInitResult.KeyPermanentlyInvalidated
        } catch (e: Exception) {
            SignatureInitResult.Error(
                messageAr = "تعذّر تهيئة التوقيع الآمن: ${e.localizedMessage ?: "خطأ غير معروف"}",
                messageEn = "Could not initialize secure signature: ${e.localizedMessage ?: "Unknown error"}"
            )
        }
    }

    override fun verifyEcdsaSignature(
        publicKeyBase64: String,
        data: ByteArray,
        signatureBase64: String
    ): Boolean = CanonicalSecurityCodec.verifyEcdsaP256(publicKeyBase64, data, signatureBase64)
}
