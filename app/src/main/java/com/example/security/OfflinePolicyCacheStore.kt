package com.example.security

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.SafetyLevel
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private val Context.parentSecurityDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "dune_parent_security_cache_v1"
)

/**
 * Module 9: App-private local persistence for:
 * - This device's stable unique installation ID
 * - Pinned parent public key (never private keys!)
 * - Last verified signed policy bundle (for offline enforcement)
 * - Monotonic last trusted policy version (anti-rollback counter)
 * - Consumed single-use approval challenge nonces (replay defense)
 * - Local audit hash chain tip
 */
class DataStorePolicySyncStore(
    private val context: Context
) : PolicySyncStore {

    private object Keys {
        val DEVICE_ID = stringPreferencesKey("ps_device_id")
        val DEVICE_ROLE = stringPreferencesKey("ps_device_role")
        val FAMILY_ID = stringPreferencesKey("ps_family_id")
        val PINNED_PUB_KEY = stringPreferencesKey("ps_pinned_parent_pub_key")
        val LAST_TRUSTED_VERSION = intPreferencesKey("ps_last_trusted_policy_version")
        val CACHED_POLICY_JSON = stringPreferencesKey("ps_cached_signed_policy_json")
        val CONSUMED_NONCES = stringSetPreferencesKey("ps_consumed_approval_nonces")
        val LAST_AUDIT_HASH = stringPreferencesKey("ps_last_audit_hash")
    }

    private suspend fun readPrefs(): Preferences =
        context.parentSecurityDataStore.data
            .catch { emit(emptyPreferences()) }
            .first()

    override suspend fun getOrCreateDeviceId(): String {
        val existing = readPrefs()[Keys.DEVICE_ID]
        if (!existing.isNullOrBlank()) return existing
        val generated = "dev_${UUID.randomUUID().toString().replace("-", "").take(24)}"
        context.parentSecurityDataStore.edit { prefs ->
            if (prefs[Keys.DEVICE_ID].isNullOrBlank()) {
                prefs[Keys.DEVICE_ID] = generated
            }
        }
        return readPrefs()[Keys.DEVICE_ID] ?: generated
    }

    override suspend fun getLastTrustedPolicyVersion(): Int =
        readPrefs()[Keys.LAST_TRUSTED_VERSION] ?: 0

    override suspend fun getPinnedParentPublicKey(): String? =
        readPrefs()[Keys.PINNED_PUB_KEY]?.takeIf { it.isNotBlank() }

    override suspend fun getPairedFamilyId(): String? =
        readPrefs()[Keys.FAMILY_ID]?.takeIf { it.isNotBlank() }

    override suspend fun getSavedRole(): DeviceSecurityRole {
        val raw = readPrefs()[Keys.DEVICE_ROLE]
        return DeviceSecurityRole.entries.firstOrNull { it.name == raw }
            ?: DeviceSecurityRole.UNCONFIGURED
    }

    override suspend fun saveRoleAndFamily(
        role: DeviceSecurityRole,
        familyId: String?,
        pinnedPublicKey: String?
    ) {
        context.parentSecurityDataStore.edit { prefs ->
            prefs[Keys.DEVICE_ROLE] = role.name
            if (familyId.isNullOrBlank()) prefs.remove(Keys.FAMILY_ID)
            else prefs[Keys.FAMILY_ID] = familyId
            if (pinnedPublicKey.isNullOrBlank()) prefs.remove(Keys.PINNED_PUB_KEY)
            else prefs[Keys.PINNED_PUB_KEY] = pinnedPublicKey
        }
    }

    override suspend fun saveVerifiedPolicy(bundle: SignedPolicyBundle) {
        val currentVersion = getLastTrustedPolicyVersion()
        // Never allow rollback of cached trusted policy version
        if (bundle.version < currentVersion) return

        val json = encodePolicyBundle(bundle)
        context.parentSecurityDataStore.edit { prefs ->
            prefs[Keys.CACHED_POLICY_JSON] = json
            prefs[Keys.LAST_TRUSTED_VERSION] = bundle.version
            prefs[Keys.PINNED_PUB_KEY] = bundle.signerPublicKeyBase64
            prefs[Keys.FAMILY_ID] = bundle.familyId
        }
    }

    override suspend fun loadCachedPolicy(): SignedPolicyBundle? {
        val raw = readPrefs()[Keys.CACHED_POLICY_JSON] ?: return null
        return runCatching { decodePolicyBundle(raw) }.getOrNull()
    }

    override suspend fun isNonceConsumed(nonce: String): Boolean {
        val set = readPrefs()[Keys.CONSUMED_NONCES].orEmpty()
        return nonce in set
    }

    override suspend fun markNonceConsumed(nonce: String) {
        context.parentSecurityDataStore.edit { prefs ->
            val current = prefs[Keys.CONSUMED_NONCES].orEmpty().toMutableList()
            if (nonce !in current) current.add(nonce)
            // Keep bounded to last 500 consumed nonces
            val trimmed = if (current.size > 500) current.takeLast(500) else current
            prefs[Keys.CONSUMED_NONCES] = trimmed.toSet()
        }
    }

    override suspend fun getLastAuditHash(): String =
        readPrefs()[Keys.LAST_AUDIT_HASH]
            ?.takeIf { it.length == 64 }
            ?: CanonicalSecurityCodec.GENESIS_HASH

    override suspend fun saveLastAuditHash(hash: String) {
        if (hash.length != 64) return
        context.parentSecurityDataStore.edit { prefs ->
            prefs[Keys.LAST_AUDIT_HASH] = hash
        }
    }

    override suspend fun clearLocalEnrollment() {
        context.parentSecurityDataStore.edit { prefs ->
            val keepDeviceId = prefs[Keys.DEVICE_ID]
            prefs.clear()
            if (!keepDeviceId.isNullOrBlank()) {
                prefs[Keys.DEVICE_ID] = keepDeviceId
            }
        }
    }

    companion object {
        internal fun encodePolicyBundle(b: SignedPolicyBundle): String {
            val rulesArr = JSONArray()
            b.rules.forEach { r ->
                val kwArr = JSONArray()
                r.keywordPatterns.forEach { kwArr.put(it) }
                rulesArr.put(
                    JSONObject().apply {
                        put("ruleId", r.ruleId)
                        put("titleAr", r.titleAr)
                        put("titleEn", r.titleEn)
                        put("descriptionAr", r.descriptionAr)
                        put("descriptionEn", r.descriptionEn)
                        put("category", r.category.name)
                        put("enforcement", r.enforcement.name)
                        put("mandatory", r.mandatory)
                        put("enabled", r.enabled)
                        put("targetOperation", r.targetOperation?.name ?: "")
                        put("keywordPatterns", kwArr)
                    }
                )
            }
            val actionsArr = JSONArray()
            b.requireApprovalActions.forEach { actionsArr.put(it.name) }

            return JSONObject().apply {
                put("familyId", b.familyId)
                put("parentUid", b.parentUid)
                put("version", b.version)
                put("protectionEnabled", b.protectionEnabled)
                put("securityLevel", b.securityLevel.name)
                put("summaryEnabled", b.summaryEnabled)
                put("requireApprovalActions", actionsArr)
                put("rules", rulesArr)
                put("canonicalPayload", b.canonicalPayload)
                put("payloadSha256", b.payloadSha256)
                put("signatureBase64", b.signatureBase64)
                put("signerDeviceId", b.signerDeviceId)
                put("signerPublicKeyBase64", b.signerPublicKeyBase64)
                put("issuedAtEpochMs", b.issuedAtEpochMs)
            }.toString()
        }

        internal fun decodePolicyBundle(raw: String): SignedPolicyBundle {
            val o = JSONObject(raw)
            val actionsArr = o.optJSONArray("requireApprovalActions") ?: JSONArray()
            val actions = buildList {
                for (i in 0 until actionsArr.length()) {
                    SensitiveOperationType.fromRaw(actionsArr.optString(i))?.let(::add)
                }
            }
            val rulesArr = o.optJSONArray("rules") ?: JSONArray()
            val rules = buildList {
                for (i in 0 until rulesArr.length()) {
                    val r = rulesArr.getJSONObject(i)
                    val kwArr = r.optJSONArray("keywordPatterns") ?: JSONArray()
                    val kws = buildList {
                        for (k in 0 until kwArr.length()) {
                            val s = kwArr.optString(k)
                            if (s.isNotBlank()) add(s)
                        }
                    }
                    add(
                        StructuredAiRule(
                            ruleId = r.getString("ruleId"),
                            titleAr = r.optString("titleAr"),
                            titleEn = r.optString("titleEn"),
                            descriptionAr = r.optString("descriptionAr"),
                            descriptionEn = r.optString("descriptionEn"),
                            category = RuleCategory.fromRaw(r.optString("category")),
                            enforcement = RuleEnforcement.fromRaw(r.optString("enforcement")),
                            mandatory = r.optBoolean("mandatory", false),
                            enabled = r.optBoolean("enabled", true),
                            targetOperation = SensitiveOperationType.fromRaw(r.optString("targetOperation")),
                            keywordPatterns = kws
                        )
                    )
                }
            }
            val level = SafetyLevel.entries.firstOrNull { it.name == o.optString("securityLevel") }
                ?: SafetyLevel.BALANCED
            return SignedPolicyBundle(
                familyId = o.getString("familyId"),
                parentUid = o.getString("parentUid"),
                version = o.getInt("version"),
                protectionEnabled = o.getBoolean("protectionEnabled"),
                securityLevel = level,
                summaryEnabled = o.optBoolean("summaryEnabled", false),
                requireApprovalActions = actions,
                rules = rules,
                canonicalPayload = o.getString("canonicalPayload"),
                payloadSha256 = o.getString("payloadSha256"),
                signatureBase64 = o.getString("signatureBase64"),
                signerDeviceId = o.getString("signerDeviceId"),
                signerPublicKeyBase64 = o.getString("signerPublicKeyBase64"),
                issuedAtEpochMs = o.getLong("issuedAtEpochMs")
            )
        }
    }
}
