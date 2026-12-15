package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.util.Base64
import com.example.security.AppLog
import com.example.BuildConfig
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.util.UUID

/** Error from the Dune Image Engine with a code the UI can localise. */
class ImageEngineException(
    val code: String,
    val httpStatus: Int,
    val retryable: Boolean,
    message: String
) : Exception(message)

data class ImageQuotaInfo(val dailyLimit: Int, val remaining: Int)

/**
 * Client for the Dune Image Engine (Cloudflare Worker).
 * - No Cloudflare token exists in the app: the Worker authenticates the caller with a Firebase ID token
 *   (+ App Check) and applies the per-user quota the admin configured.
 * - Reference images are downscaled to 512px (FLUX.2 limit) before upload.
 */
class CloudflareImageService(context: Context) {
    private val appContext = context.applicationContext

    @Volatile
    var lastQuota: ImageQuotaInfo? = null
        private set

    suspend fun generate(
        prompt: String,
        references: List<Bitmap> = emptyList(),
        highQuality: Boolean = false,
        width: Int = 1024,
        height: Int = 1024
    ): File {
        val base = BuildConfig.IMAGE_ENGINE_URL.trimEnd('/')
        if (base.isBlank() || !base.startsWith("https://")) {
            throw ImageEngineException("not_configured", 0, false, "IMAGE_ENGINE_URL is not configured.")
        }
        val body = JSONObject().apply {
            put("prompt", prompt)
            put("quality", if (highQuality) "hq" else "standard")
            put("width", width)
            put("height", height)
            if (references.isNotEmpty()) {
                put("references", JSONArray().apply {
                    references.take(MAX_REFS).forEach { put(encodeReference(it)) }
                })
            }
        }.toString().toByteArray(Charsets.UTF_8)

        var attempt = 0
        var forceToken = false
        while (true) {
            try {
                return withContext(Dispatchers.IO) { callOnce("$base/v1/images/generate", body, forceToken) }
            } catch (e: ImageEngineException) {
                // Expired ID token: refresh once, then retry without counting as a failure.
                if (e.httpStatus == 401 && e.code == "invalid_token" && !forceToken) { forceToken = true; continue }
                // Quota, auth, blocked and bad-input errors are final; only transient ones retry.
                if (!e.retryable || attempt >= MAX_RETRIES) throw e
            } catch (e: IOException) {
                if (attempt >= MAX_RETRIES) {
                    val code = if (e is SocketTimeoutException) "timeout" else "network"
                    throw ImageEngineException(code, 0, true, e.message ?: "Network error")
                }
            }
            attempt++
            delay(1_000L * (1 shl attempt))
        }
    }

    private suspend fun callOnce(endpoint: String, body: ByteArray, forceToken: Boolean): File {
        val user = FirebaseAuth.getInstance().currentUser
            ?: throw ImageEngineException("unauthenticated", 401, false, "Not signed in.")
        val idToken = user.getIdToken(forceToken).await().token
            ?: throw ImageEngineException("unauthenticated", 401, false, "No ID token.")
        val appCheck = runCatching { FirebaseAppCheck.getInstance().getAppCheckToken(forceToken).await().token }
            .getOrNull().orEmpty()

        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 90_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Authorization", "Bearer $idToken")
            if (appCheck.isNotEmpty()) setRequestProperty("X-Firebase-AppCheck", appCheck)
        }
        try {
            conn.outputStream.use { it.write(body) }
            val status = conn.responseCode
            if (status !in 200..299) {
                val raw = (conn.errorStream ?: conn.inputStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
                throw parseError(status, raw)
            }
            val limit = conn.getHeaderField("x-quota-limit")?.toIntOrNull()
            val remaining = conn.getHeaderField("x-quota-remaining")?.toIntOrNull()
            if (limit != null && remaining != null) lastQuota = ImageQuotaInfo(limit, remaining)

            val ext = if (conn.contentType?.contains("jpeg") == true) "jpg" else "png"
            val dir = File(appContext.cacheDir, "generated_images").apply { mkdirs() }
            val out = File(dir, "dune_${UUID.randomUUID().toString().take(8)}.$ext")
            conn.inputStream.use { input -> out.outputStream().use { input.copyTo(it) } }
            if (out.length() < 100) {
                out.delete()
                throw ImageEngineException("empty_image", status, true, "Empty image received.")
            }
            return out
        } finally {
            conn.disconnect()
        }
    }

    private fun parseError(status: Int, raw: String): ImageEngineException {
        val err = runCatching { JSONObject(raw).getJSONObject("error") }.getOrNull()
        val code = err?.optString("code").orEmpty().ifBlank { "http_$status" }
        val msg = err?.optString("message").orEmpty().ifBlank { "HTTP $status" }
        val retryable = err?.optBoolean("retryable", false) ?: (status >= 500)
        AppLog.w(TAG, "Image engine error $status/$code: $msg")
        return ImageEngineException(code, status, retryable, msg)
    }

    private fun encodeReference(src: Bitmap): String {
        val scale = minOf(1f, MAX_REF_DIM.toFloat() / maxOf(src.width, src.height))
        val bmp = if (scale < 1f) {
            Bitmap.createScaledBitmap(src, (src.width * scale).toInt().coerceAtLeast(1), (src.height * scale).toInt().coerceAtLeast(1), true)
        } else src
        val bos = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 88, bos)
        if (bmp !== src) bmp.recycle()
        return Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP)
    }

    /** Localised, user-facing text for an engine error. */
    object Messages {
        fun format(e: ImageEngineException, isArabic: Boolean): String = when (e.code) {
            "quota_exceeded" -> if (isArabic) "انتهت حصتك اليومية من الصور. تُجدَّد الحصة غداً، أو تواصل مع المشرف لزيادتها." else "You've used today's image quota. It resets tomorrow, or ask the admin for more."
            "rate_limited" -> AppError.RATE_LIMITED.message(isArabic)
            "blocked" -> if (isArabic) "توليد الصور غير مفعّل لحسابك. تواصل مع المشرف." else "Image generation is disabled for your account. Contact the admin."
            "hq_not_allowed" -> if (isArabic) "الجودة العالية غير مفعّلة لحسابك." else "High quality mode isn't enabled for your account."
            "unauthenticated", "invalid_token", "app_check_missing", "app_check_invalid" -> AppError.AUTH.message(isArabic)
            "not_configured" -> if (isArabic) "خدمة الصور غير مُهيّأة في هذا الإصدار." else "Image service isn't configured in this build."
            else -> AppError.from(e).takeIf { it != AppError.UNKNOWN }?.message(isArabic)
                ?: if (isArabic) "فشل توليد الصورة ولم تُخصم من حصتك. حاول مرة أخرى." else "Image generation failed and wasn't charged. Please try again."
        }
    }

    private companion object {
        const val TAG = "CloudflareImage"
        const val MAX_REFS = 4
        const val MAX_REF_DIM = 512
        const val MAX_RETRIES = 2
    }
}
