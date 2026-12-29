package com.example.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.security.AppLog
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encryption backend for [ConnectorTokenVault].
 * Production uses [AndroidKeystoreVaultCipher]; unit tests may inject an ephemeral AES-GCM cipher.
 */
interface VaultCipher {
    fun encrypt(plaintext: ByteArray): ByteArray
    fun decrypt(blob: ByteArray): ByteArray
}

/**
 * Hardware/platform-backed Android Keystore AES-256-GCM cipher.
 * Uses a random 12-byte IV per write and a 128-bit GCM authentication tag.
 */
object AndroidKeystoreVaultCipher : VaultCipher {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "dune_connector_tokens_aes_gcm_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val IV_SIZE_BYTES = 12
    private const val GCM_TAG_BITS = 128
    private val secureRandom = SecureRandom()

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        gen.init(spec)
        return gen.generateKey()
    }

    override fun encrypt(plaintext: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        require(iv.size == IV_SIZE_BYTES) { "Unexpected GCM IV length: ${iv.size}" }
        val ciphertext = cipher.doFinal(plaintext)
        return ByteArray(1 + iv.size + ciphertext.size).apply {
            this[0] = iv.size.toByte()
            System.arraycopy(iv, 0, this, 1, iv.size)
            System.arraycopy(ciphertext, 0, this, 1 + iv.size, ciphertext.size)
        }
    }

    override fun decrypt(blob: ByteArray): ByteArray {
        require(blob.size > 1 + IV_SIZE_BYTES) { "Encrypted vault blob is truncated" }
        val ivLen = blob[0].toInt() and 0xFF
        require(ivLen == IV_SIZE_BYTES && blob.size > 1 + ivLen) { "Invalid GCM IV length" }
        val iv = blob.copyOfRange(1, 1 + ivLen)
        val ciphertext = blob.copyOfRange(1 + ivLen, blob.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        return cipher.doFinal(ciphertext)
    }
}

/**
 * Per-account encrypted vault for connector credentials and OAuth tokens.
 *
 * Safeguards:
 * - All token values AND expiry timestamps are sealed inside a single AES-256-GCM encrypted blob
 *   using Android Keystore (`dune_connector_tokens_aes_gcm_v1`).
 * - Files are scoped per authenticated user UID hash (`filesDir/secure_connector_tokens/<hash>.enc`).
 * - Expired entries are removed immediately on access and reported via [isExpired] so callers
 *   can prompt the user to reconnect.
 * - Corrupted or invalidated ciphertext is safely discarded rather than crashing.
 * - Token values and ciphertext are never logged.
 */
object ConnectorTokenVault {
    private const val TAG = "ConnectorTokenVault"
    private const val DIR_NAME = "secure_connector_tokens"
    private const val DEFAULT_SCOPE = "default"
    private const val VERSION_BYTE: Byte = 1

    data class Entry(
        val value: String,
        val expiresAtMs: Long = 0L // 0 = no client-side expiry (server decides on 401)
    ) {
        fun isExpired(nowMs: Long): Boolean = expiresAtMs > 0L && nowMs >= expiresAtMs
    }

    @Volatile
    private var vaultDir: File? = null

    @Volatile
    private var cipher: VaultCipher = AndroidKeystoreVaultCipher

    @Volatile
    private var activeScope: String = DEFAULT_SCOPE

    private val lock = Any()
    private val cache = ConcurrentHashMap<String, Entry>()
    private val expiredKeys = ConcurrentHashMap.newKeySet<String>()

    fun init(context: Context, customCipher: VaultCipher = AndroidKeystoreVaultCipher) {
        synchronized(lock) {
            val appCtx = context.applicationContext ?: context
            vaultDir = File(appCtx.filesDir, DIR_NAME)
            cipher = customCipher
            loadLocked(activeScope)
        }
    }

    /** Switches active account scope and loads that account's encrypted entries from disk. */
    fun setScope(uid: String?, nowMs: Long = System.currentTimeMillis()) {
        val nextScope = uid?.trim().takeIf { !it.isNullOrEmpty() } ?: DEFAULT_SCOPE
        synchronized(lock) {
            if (nextScope == activeScope && cache.isNotEmpty()) return
            activeScope = nextScope
            cache.clear()
            expiredKeys.clear()
            loadLocked(nextScope, nowMs)
        }
    }

    /** Stores or removes a token inside the encrypted vault. */
    fun put(key: String, value: String?, expiresAtMs: Long = 0L) {
        val cleanKey = key.trim()
        if (cleanKey.isEmpty()) return
        val cleanVal = value?.trim().orEmpty()
        synchronized(lock) {
            if (cleanVal.isEmpty()) {
                cache.remove(cleanKey)
                expiredKeys.remove(cleanKey)
            } else {
                cache[cleanKey] = Entry(value = cleanVal, expiresAtMs = expiresAtMs)
                expiredKeys.remove(cleanKey)
            }
            persistLocked(activeScope)
        }
    }

    /** Returns the token if present and unexpired; returns null and records expiry if expired. */
    fun get(key: String, nowMs: Long = System.currentTimeMillis()): String? {
        val entry = cache[key] ?: return null
        if (entry.isExpired(nowMs)) {
            synchronized(lock) {
                if (cache[key]?.isExpired(nowMs) == true) {
                    cache.remove(key)
                    expiredKeys.add(key)
                    persistLocked(activeScope)
                }
            }
            return null
        }
        return entry.value.takeIf { it.isNotBlank() }
    }

    fun getEntry(key: String, nowMs: Long = System.currentTimeMillis()): Entry? {
        val entry = cache[key] ?: return null
        if (entry.isExpired(nowMs)) {
            synchronized(lock) {
                if (cache[key]?.isExpired(nowMs) == true) {
                    cache.remove(key)
                    expiredKeys.add(key)
                    persistLocked(activeScope)
                }
            }
            return null
        }
        return entry
    }

    fun hasValid(key: String, nowMs: Long = System.currentTimeMillis()): Boolean =
        get(key, nowMs) != null

    /** True if a token for [key] was previously present and expired (or marked invalid after HTTP 401). */
    fun isExpired(key: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val entry = cache[key]
        if (entry != null && entry.isExpired(nowMs)) {
            get(key, nowMs) // triggers eviction + marks expired
            return true
        }
        return key in expiredKeys
    }

    /** Explicitly marks a key expired (e.g., on HTTP 401 from provider) and removes the stale token. */
    fun markExpired(key: String) {
        synchronized(lock) {
            cache.remove(key)
            expiredKeys.add(key)
            persistLocked(activeScope)
        }
    }

    fun remove(key: String) {
        synchronized(lock) {
            cache.remove(key)
            expiredKeys.remove(key)
            persistLocked(activeScope)
        }
    }

    fun removeByPrefix(prefix: String) {
        synchronized(lock) {
            val keys = cache.keys.filter { it.startsWith(prefix) }
            val exp = expiredKeys.filter { it.startsWith(prefix) }
            keys.forEach { cache.remove(it) }
            exp.forEach { expiredKeys.remove(it) }
            if (keys.isNotEmpty() || exp.isNotEmpty()) persistLocked(activeScope)
        }
    }

    /** Clears only the in-memory cache without deleting the encrypted file on disk. */
    fun clearMemoryOnly() {
        synchronized(lock) {
            cache.clear()
            expiredKeys.clear()
        }
    }

    /** Deletes the active account's encrypted token file and clears memory. */
    fun clearCurrentScope() {
        synchronized(lock) {
            cache.clear()
            expiredKeys.clear()
            fileFor(activeScope)?.let { runCatching { it.delete() } }
        }
    }

    /** Wipes memory and deletes ALL encrypted token files across every account scope. */
    fun clearAll() {
        synchronized(lock) {
            cache.clear()
            expiredKeys.clear()
            vaultDir?.listFiles()?.forEach { runCatching { it.delete() } }
        }
    }

    /** Test-only reset helper for isolating unit test runs. */
    internal fun resetForTesting(dir: File?, customCipher: VaultCipher, scope: String = DEFAULT_SCOPE) {
        synchronized(lock) {
            vaultDir = dir
            cipher = customCipher
            activeScope = scope
            cache.clear()
            expiredKeys.clear()
            loadLocked(scope)
        }
    }

    private fun loadLocked(scope: String, nowMs: Long = System.currentTimeMillis()) {
        val file = fileFor(scope) ?: return
        if (!file.exists()) return
        try {
            val raw = file.readText(Charsets.UTF_8).trim()
            if (raw.isEmpty()) return
            val decoded = Base64.decode(raw, Base64.NO_WRAP)
            if (decoded.size <= 2 || decoded[0] != VERSION_BYTE) {
                runCatching { file.delete() }
                return
            }
            val payload = decoded.copyOfRange(1, decoded.size)
            val json = JSONObject(String(cipher.decrypt(payload), Charsets.UTF_8))
            val entriesObj = json.optJSONObject("entries") ?: return
            var mutated = false
            val it = entriesObj.keys()
            while (it.hasNext()) {
                val k = it.next()
                val obj = entriesObj.optJSONObject(k) ?: continue
                val v = obj.optString("value").trim()
                val exp = obj.optLong("expiresAtMs", 0L)
                if (v.isEmpty()) continue
                val entry = Entry(value = v, expiresAtMs = exp)
                if (entry.isExpired(nowMs)) {
                    expiredKeys.add(k)
                    mutated = true
                } else {
                    cache[k] = entry
                }
            }
            if (mutated) persistLocked(scope)
        } catch (e: Exception) {
            AppLog.w(TAG, "Vault blob unreadable (${e.javaClass.simpleName}); resetting scope for reconnect")
            cache.clear()
            runCatching { file.delete() }
        }
    }

    private fun persistLocked(scope: String) {
        val file = fileFor(scope) ?: return
        try {
            if (cache.isEmpty()) {
                if (file.exists()) file.delete()
                return
            }
            val dir = file.parentFile ?: return
            dir.mkdirs()
            val entriesObj = JSONObject()
            for ((k, entry) in cache) {
                entriesObj.put(
                    k,
                    JSONObject()
                        .put("value", entry.value)
                        .put("expiresAtMs", entry.expiresAtMs)
                )
            }
            val plaintext = JSONObject().put("entries", entriesObj).toString().toByteArray(Charsets.UTF_8)
            val encrypted = cipher.encrypt(plaintext)
            val versioned = ByteArray(1 + encrypted.size).apply {
                this[0] = VERSION_BYTE
                System.arraycopy(encrypted, 0, this, 1, encrypted.size)
            }
            val encoded = Base64.encodeToString(versioned, Base64.NO_WRAP)
            val tmp = File(dir, "${file.name}.tmp")
            tmp.writeText(encoded, Charsets.UTF_8)
            if (!tmp.renameTo(file)) {
                file.writeText(encoded, Charsets.UTF_8)
                runCatching { tmp.delete() }
            }
        } catch (e: Exception) {
            AppLog.w(TAG, "Failed to persist encrypted token vault: ${e.javaClass.simpleName}")
        }
    }

    private fun fileFor(scope: String): File? {
        val dir = vaultDir ?: return null
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(scope.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(32)
        return File(dir, "$digest.enc")
    }
}
