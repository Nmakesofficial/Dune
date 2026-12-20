package com.example.data

import android.content.Context
import com.google.firebase.Firebase
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.auth.auth
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ceil

/**
 * Persistence abstraction for per-user sliding-window request timestamps.
 */
interface RateLimitTimestampStore {
    suspend fun load(userKey: String): List<Long>
    suspend fun save(userKey: String, timestamps: List<Long>)
}

class InMemoryRateLimitTimestampStore : RateLimitTimestampStore {
    private val buckets = ConcurrentHashMap<String, List<Long>>()

    override suspend fun load(userKey: String): List<Long> = buckets[userKey].orEmpty()

    override suspend fun save(userKey: String, timestamps: List<Long>) {
        if (timestamps.isEmpty()) {
            buckets.remove(userKey)
        } else {
            buckets[userKey] = timestamps
        }
    }
}

class DataStoreRateLimitTimestampStore(
    private val preferencesRepository: PreferencesRepository
) : RateLimitTimestampStore {
    override suspend fun load(userKey: String): List<Long> =
        preferencesRepository.loadRateLimitTimestamps(userKey)

    override suspend fun save(userKey: String, timestamps: List<Long>) {
        preferencesRepository.saveRateLimitTimestamps(userKey, timestamps)
    }
}

class GeminiRateLimitException(
    val retryAfterMs: Long,
    val maxRequests: Int,
    val windowMs: Long,
    val isBackendQuota: Boolean = false
) : Exception(
    if (isBackendQuota) {
        "Symphony quota exceeded (429 / RESOURCE_EXHAUSTED)."
    } else {
        "Client rate limit exceeded ($maxRequests requests per ${windowMs / 1000}s). Retry after ${
            ceil(retryAfterMs / 1000.0).toInt().coerceAtLeast(1)
        }s."
    }
) {
    val retryAfterSeconds: Int
        get() = ceil(retryAfterMs / 1000.0).toInt().coerceAtLeast(1)
}

/**
 * Thread-safe sliding-window per-user rate limiter guarding outbound Gemini API calls.
 * Timestamps are pruned against [windowMs] and saved via [store] so limits persist across restarts.
 */
class GeminiRateLimiter(
    val maxRequestsPerWindow: Int = DEFAULT_MAX_REQUESTS_PER_WINDOW,
    val windowMs: Long = DEFAULT_WINDOW_MS,
    private val store: RateLimitTimestampStore,
    private val nowProvider: () -> Long = { System.currentTimeMillis() }
) {
    companion object {
        const val DEFAULT_MAX_REQUESTS_PER_WINDOW = 20
        const val DEFAULT_WINDOW_MS = 60_000L
    }

    init {
        require(maxRequestsPerWindow > 0) { "maxRequestsPerWindow must be > 0" }
        require(windowMs > 0L) { "windowMs must be > 0" }
    }

    private val mutex = Mutex()

    suspend fun acquireOrThrow(userKey: String = "local_guest") {
        if (GeminiRateLimiterRegistry.unlimitedAccess) return
        val cleanKey = userKey.trim().ifEmpty { "local_guest" }.take(64)
        mutex.withLock {
            val now = nowProvider()
            val cutoff = now - windowMs
            val active = store.load(cleanKey)
                .asSequence()
                .filter { it in (cutoff + 1)..now }
                .sorted()
                .toMutableList()

            if (active.size >= maxRequestsPerWindow) {
                // Keep pruned timestamps even on rejection so stale entries don't accumulate.
                store.save(cleanKey, active)
                val oldestInWindow = active.first()
                val retryAfter = ((oldestInWindow + windowMs) - now).coerceAtLeast(1_000L)
                throw GeminiRateLimitException(
                    retryAfterMs = retryAfter,
                    maxRequests = maxRequestsPerWindow,
                    windowMs = windowMs,
                    isBackendQuota = false
                )
            }

            active.add(now)
            store.save(cleanKey, active)
        }
    }

    suspend fun remainingQuota(userKey: String = "local_guest"): Int {
        val cleanKey = userKey.trim().ifEmpty { "local_guest" }.take(64)
        return mutex.withLock {
            val now = nowProvider()
            val cutoff = now - windowMs
            val count = store.load(cleanKey).count { it in (cutoff + 1)..now }
            (maxRequestsPerWindow - count).coerceAtLeast(0)
        }
    }

    suspend fun reset(userKey: String = "local_guest") {
        val cleanKey = userKey.trim().ifEmpty { "local_guest" }.take(64)
        mutex.withLock {
            store.save(cleanKey, emptyList())
        }
    }
}

object GeminiRateLimiterRegistry {
    /** Set only from a server-verified admin check (custom claim or /admins doc). */
    @Volatile
    var unlimitedAccess: Boolean = false
    @Volatile
    private var instance: GeminiRateLimiter? = null

    fun getInstance(context: Context): GeminiRateLimiter {
        return instance ?: synchronized(this) {
            instance ?: GeminiRateLimiter(
                maxRequestsPerWindow = GeminiRateLimiter.DEFAULT_MAX_REQUESTS_PER_WINDOW,
                windowMs = GeminiRateLimiter.DEFAULT_WINDOW_MS,
                store = DataStoreRateLimitTimestampStore(
                    PreferencesRepository(context.applicationContext ?: context)
                )
            ).also { instance = it }
        }
    }

    fun currentUserKey(): String =
        runCatching { Firebase.auth.currentUser?.uid }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: "local_guest"
}

enum class GeminiErrorCategory {
    LOCAL_RATE_LIMIT,
    SERVER_QUOTA_EXCEEDED,
    TIMEOUT,
    AUTH_OR_APP_CHECK,
    INPUT_TOO_LARGE,
    GENERIC
}

/**
 * Classifies Gemini/AI exceptions and returns clean, localized user-facing messages
 * without leaking raw stack traces, internal hostnames, or API implementation details.
 */
object GeminiAiErrorMapper {
    private val QUOTA_PATTERNS = listOf(
        "429",
        "resource_exhausted",
        "resource exhausted",
        "quota",
        "rate limit",
        "too many requests"
    )
    private val AUTH_PATTERNS = listOf(
        "app check",
        "401",
        "403",
        "permission_denied",
        "unauthenticated",
        "unauthorized"
    )

    fun classify(error: Throwable): GeminiErrorCategory {
        val chain = generateSequence(error) { it.cause }.toList()
        if (chain.any { it is InputTooLargeException }) {
            return GeminiErrorCategory.INPUT_TOO_LARGE
        }
        if (chain.any { it is GeminiRateLimitException && !it.isBackendQuota }) {
            return GeminiErrorCategory.LOCAL_RATE_LIMIT
        }
        if (chain.any {
                it is QuotaExceededException ||
                    (it is GeminiRateLimitException && it.isBackendQuota) ||
                    QUOTA_PATTERNS.any { phrase -> it.message.orEmpty().contains(phrase, ignoreCase = true) }
            }
        ) {
            return GeminiErrorCategory.SERVER_QUOTA_EXCEEDED
        }
        if (chain.any { it is TimeoutCancellationException || it is RequestTimeoutException }) {
            return GeminiErrorCategory.TIMEOUT
        }
        if (chain.any {
                AUTH_PATTERNS.any { phrase -> it.message.orEmpty().contains(phrase, ignoreCase = true) }
            }
        ) {
            return GeminiErrorCategory.AUTH_OR_APP_CHECK
        }
        if (chain.any { it is ServerException }) {
            return GeminiErrorCategory.GENERIC
        }
        return GeminiErrorCategory.GENERIC
    }

    fun formatUserMessage(error: Throwable, isArabic: Boolean): String {
        generateSequence(error) { it.cause }
            .filterIsInstance<ImageEngineException>()
            .firstOrNull()
            ?.let { return CloudflareImageService.Messages.format(it, isArabic) }
        val localLimit = generateSequence(error) { it.cause }
            .filterIsInstance<GeminiRateLimitException>()
            .firstOrNull { !it.isBackendQuota }

        return when (classify(error)) {
            GeminiErrorCategory.LOCAL_RATE_LIMIT -> {
                val secs = localLimit?.retryAfterSeconds ?: 15
                if (isArabic) {
                    "لقد أرسلت عدداً كبيراً من الطلبات خلال فترة قصيرة. يرجى الانتظار $secs ثانية قبل المحاولة مرة أخرى."
                } else {
                    "You've reached the request limit for now. Please wait ${secs}s before sending another request."
                }
            }
            GeminiErrorCategory.SERVER_QUOTA_EXCEEDED -> AppError.RATE_LIMITED.message(isArabic)
            GeminiErrorCategory.INPUT_TOO_LARGE -> {
                val tooLarge = generateSequence(error) { it.cause }.filterIsInstance<InputTooLargeException>().first()
                when (tooLarge.kind) {
                    InputTooLargeException.Kind.TEXT ->
                        if (isArabic) "رسالتك طويلة جداً (الحد الأقصى ${InputLimits.MAX_USER_TEXT_CHARS} حرف). يرجى اختصارها والمحاولة مجدداً."
                        else "Your message is too long (max ${InputLimits.MAX_USER_TEXT_CHARS} characters). Please shorten it and try again."
                    InputTooLargeException.Kind.FILE ->
                        if (isArabic) "نص الملفات المرفقة كبير جداً (الحد الأقصى ${InputLimits.MAX_FILE_SNIPPET_CHARS} حرف). يرجى إرفاق ملف أصغر."
                        else "The attached file text is too large (max ${InputLimits.MAX_FILE_SNIPPET_CHARS} characters). Please attach a smaller file."
                    InputTooLargeException.Kind.VIDEO ->
                        if (isArabic) "الفيديو المرفق كبير جداً. أرفق مقطعاً أقصر (الحد الأقصى 14 ميغابايت إجمالاً وفيديوهان كحد أقصى)."
                        else "The attached video is too large. Attach a shorter clip (max 14 MB in total, up to 2 videos)."
                }
            }
            GeminiErrorCategory.TIMEOUT,
            GeminiErrorCategory.AUTH_OR_APP_CHECK,
            GeminiErrorCategory.GENERIC -> AppError.from(error).message(isArabic)
        }
    }
}
