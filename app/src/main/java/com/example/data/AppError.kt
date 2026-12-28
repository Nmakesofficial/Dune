package com.example.data

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.functions.FirebaseFunctionsException
import kotlinx.coroutines.TimeoutCancellationException
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/** Non-2xx response from one of the app's HTTP backends. */
class AppHttpException(val status: Int) : IOException("HTTP $status")

/** The single mapping from any failure to a user-facing category and its localized text. */
enum class AppError(private val ar: String, private val en: String) {
    OFFLINE(
        "لا يوجد اتصال بالإنترنت. تحقق من الشبكة ثم أعد المحاولة.",
        "You're offline. Check your connection and try again."
    ),
    TIMEOUT(
        "انتهت مهلة الاتصال. يرجى التحقق من الإنترنت والمحاولة مرة أخرى.",
        "The request timed out. Please check your connection and try again."
    ),
    RATE_LIMITED(
        "الخدمة مشغولة حالياً. يرجى الانتظار قليلاً ثم إعادة المحاولة.",
        "The service is busy right now. Please wait a moment and try again."
    ),
    AUTH(
        "تعذّر التحقق من حسابك أو التطبيق. يرجى تسجيل الدخول مجدداً أو تحديث التطبيق.",
        "Couldn't verify your account or app. Please sign in again or update the app."
    ),
    SERVER(
        "حدث خطأ في الخادم. يرجى المحاولة مرة أخرى بعد قليل.",
        "The server had a problem. Please try again in a moment."
    ),
    UNKNOWN(
        "حدث خطأ ما. يرجى المحاولة مرة أخرى بعد قليل.",
        "Something went wrong. Please try again in a moment."
    );

    fun message(isArabic: Boolean): String = if (isArabic) ar else en

    /** Only timeouts and server errors are worth an automatic retry. */
    val isRetryable: Boolean get() = this == TIMEOUT || this == SERVER

    companion object {
        private val OFFLINE_TEXT = Regex("unable to resolve host|failed to connect|network is unreachable|network error")
        private val RATE_TEXT = Regex("\\b429\\b|resource.exhausted|quota|rate limit|too many requests")
        private val AUTH_TEXT = Regex("\\b40[13]\\b|app check|permission_denied|unauthenticated|unauthorized")
        private val HTTP_5XX_TEXT = Regex("(?:http|status|code)\\D{0,3}5\\d\\d\\b")
        private val SERVER_EXCEPTION_TEXT = Regex("\\b5\\d\\d\\b|unavailable|overloaded|high demand|internal error|deadline exceeded")

        fun from(error: Throwable): AppError {
            val chain = generateSequence(error) { it.cause }.take(10).toList()
            chain.forEach { e -> typed(e)?.let { return it } }
            val text = chain.joinToString(" ") { it.message.orEmpty() }.lowercase()
            return when {
                OFFLINE_TEXT.containsMatchIn(text) -> OFFLINE
                RATE_TEXT.containsMatchIn(text) -> RATE_LIMITED
                AUTH_TEXT.containsMatchIn(text) -> AUTH
                HTTP_5XX_TEXT.containsMatchIn(text) -> SERVER
                chain.any { it is ServerException } && SERVER_EXCEPTION_TEXT.containsMatchIn(text) -> SERVER
                else -> UNKNOWN
            }
        }

        fun fromHttpStatus(status: Int): AppError = when (status) {
            401, 403 -> AUTH
            408, 504 -> TIMEOUT
            429 -> RATE_LIMITED
            in 500..599 -> SERVER
            else -> UNKNOWN
        }

        private fun typed(e: Throwable): AppError? = when (e) {
            is TimeoutCancellationException, is RequestTimeoutException, is SocketTimeoutException -> TIMEOUT
            is UnknownHostException, is ConnectException, is NoRouteToHostException, is FirebaseNetworkException -> OFFLINE
            // A dropped or reset connection is not proof that the device is offline.
            is SocketException -> SERVER
            is QuotaExceededException, is GeminiRateLimitException -> RATE_LIMITED
            is AppHttpException -> fromHttpStatus(e.status)
            is ImageEngineException -> when (e.code) {
                "network" -> OFFLINE
                "timeout" -> TIMEOUT
                else -> fromHttpStatus(e.httpStatus).takeIf { it != UNKNOWN }
            }
            is FirebaseFirestoreException -> fromCode(e.code.name)
            is FirebaseFunctionsException ->
                // A transport failure is wrapped as INTERNAL; let the cause decide.
                if (e.cause is IOException) null else fromCode(e.code.name)
            else -> null
        }

        private fun fromCode(code: String): AppError? = when (code) {
            "UNAVAILABLE" -> OFFLINE
            "DEADLINE_EXCEEDED" -> TIMEOUT
            "RESOURCE_EXHAUSTED" -> RATE_LIMITED
            "PERMISSION_DENIED", "UNAUTHENTICATED" -> AUTH
            "INTERNAL" -> SERVER
            else -> null
        }
    }
}
