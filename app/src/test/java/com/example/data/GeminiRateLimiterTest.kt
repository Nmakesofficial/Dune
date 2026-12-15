package com.example.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicLong

class GeminiRateLimiterTest {

    @Test
    fun allowsRequestsWithinLimitAndBlocksWhenExceeded() = runTest {
        val now = AtomicLong(1_000_000L)
        val store = InMemoryRateLimitTimestampStore()
        val limiter = GeminiRateLimiter(
            maxRequestsPerWindow = 3,
            windowMs = 60_000L,
            store = store,
            nowProvider = { now.get() }
        )

        limiter.acquireOrThrow("user-1")
        now.addAndGet(500L)
        limiter.acquireOrThrow("user-1")
        now.addAndGet(500L)
        limiter.acquireOrThrow("user-1")

        assertEquals(0, limiter.remainingQuota("user-1"))

        val thrown = runCatching { limiter.acquireOrThrow("user-1") }.exceptionOrNull()
        assertTrue(thrown is GeminiRateLimitException)
        val rateEx = thrown as GeminiRateLimitException
        assertTrue(rateEx.retryAfterMs >= 58_000L)
        assertEquals(3, rateEx.maxRequests)
    }

    @Test
    fun resetsAfterSlidingWindowExpires() = runTest {
        val now = AtomicLong(100_000L)
        val store = InMemoryRateLimitTimestampStore()
        val limiter = GeminiRateLimiter(
            maxRequestsPerWindow = 2,
            windowMs = 10_000L,
            store = store,
            nowProvider = { now.get() }
        )

        limiter.acquireOrThrow("user-a") // t = 100_000
        now.set(102_000L)
        limiter.acquireOrThrow("user-a") // t = 102_000

        assertTrue(runCatching { limiter.acquireOrThrow("user-a") }.exceptionOrNull() is GeminiRateLimitException)

        // Advance past window expiry of the oldest entry (100_000 + 10_000 = 110_000)
        now.set(110_000L)
        assertEquals(1, limiter.remainingQuota("user-a"))
        limiter.acquireOrThrow("user-a")
        assertEquals(0, limiter.remainingQuota("user-a"))
    }

    @Test
    fun enforcesLimitAcrossConcurrentCoroutines() = runTest {
        val now = AtomicLong(50_000L)
        val store = InMemoryRateLimitTimestampStore()
        val limiter = GeminiRateLimiter(
            maxRequestsPerWindow = 5,
            windowMs = 60_000L,
            store = store,
            nowProvider = { now.get() }
        )

        val results = coroutineScope {
            (1..20).map {
                async(Dispatchers.Default) {
                    runCatching { limiter.acquireOrThrow("concurrent-user") }
                }
            }.awaitAll()
        }

        val successes = results.count { it.isSuccess }
        val rateLimited = results.count { it.exceptionOrNull() is GeminiRateLimitException }
        assertEquals(5, successes)
        assertEquals(15, rateLimited)
    }

    @Test
    fun isolatesAndPersistsLimitsPerUserAcrossInstances() = runTest {
        val now = AtomicLong(200_000L)
        val persistentStore = InMemoryRateLimitTimestampStore()

        val firstSession = GeminiRateLimiter(
            maxRequestsPerWindow = 2,
            windowMs = 60_000L,
            store = persistentStore,
            nowProvider = { now.get() }
        )
        firstSession.acquireOrThrow("alice")
        firstSession.acquireOrThrow("alice")

        // New instance simulating app restart reading the same persisted store
        val restartedSession = GeminiRateLimiter(
            maxRequestsPerWindow = 2,
            windowMs = 60_000L,
            store = persistentStore,
            nowProvider = { now.get() }
        )
        assertTrue(runCatching { restartedSession.acquireOrThrow("alice") }.exceptionOrNull() is GeminiRateLimitException)

        // Separate user retains full quota
        restartedSession.acquireOrThrow("bob")
        assertEquals(1, restartedSession.remainingQuota("bob"))
    }

    @Test
    fun errorMapperSeparatesRateLimitQuotaAndGenericErrorsWithoutStackTraces() {
        val localEx = GeminiRateLimitException(retryAfterMs = 14_200L, maxRequests = 20, windowMs = 60_000L)
        assertEquals(GeminiErrorCategory.LOCAL_RATE_LIMIT, GeminiAiErrorMapper.classify(localEx))
        val localMsgEn = GeminiAiErrorMapper.formatUserMessage(localEx, isArabic = false)
        assertTrue(localMsgEn.contains("15s"))
        assertTrue(!localMsgEn.contains("StackTrace"))

        val quota429 = RuntimeException("HTTP 429 RESOURCE_EXHAUSTED: Quota exceeded for project 123")
        assertEquals(GeminiErrorCategory.SERVER_QUOTA_EXCEEDED, GeminiAiErrorMapper.classify(quota429))
        val quotaMsgAr = GeminiAiErrorMapper.formatUserMessage(quota429, isArabic = true)
        assertTrue(!quotaMsgAr.contains("429"))
        assertTrue(!quotaMsgAr.contains("project 123"))

        val genericEx = RuntimeException("Internal socket error at sun.nio.ch.Net")
        assertEquals(GeminiErrorCategory.GENERIC, GeminiAiErrorMapper.classify(genericEx))
        val genericMsgEn = GeminiAiErrorMapper.formatUserMessage(genericEx, isArabic = false)
        assertTrue(!genericMsgEn.contains("sun.nio.ch"))
    }
}
