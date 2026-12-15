package com.example.data

import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TinyFishSearchServiceTest {

    private val originalBaseUrl = TinyFishSearchService.baseUrlProvider
    private val originalCredentials = TinyFishSearchService.credentialsProvider
    private val originalConnectTimeout = TinyFishSearchService.connectTimeoutMs
    private val originalReadTimeout = TinyFishSearchService.readTimeoutMs

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
        TinyFishSearchService.baseUrlProvider = { server.url("/").toString() }
        TinyFishSearchService.credentialsProvider = {
            TinyFishSearchService.SearchCredentials("test-id-token", "test-app-check")
        }
        TinyFishSearchService.connectTimeoutMs = 5_000
        TinyFishSearchService.readTimeoutMs = 5_000
    }

    @After
    fun tearDown() {
        TinyFishSearchService.baseUrlProvider = originalBaseUrl
        TinyFishSearchService.credentialsProvider = originalCredentials
        TinyFishSearchService.connectTimeoutMs = originalConnectTimeout
        TinyFishSearchService.readTimeoutMs = originalReadTimeout
        server.shutdown()
    }

    private fun json(body: String) =
        MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json").setBody(body)

    @Test
    fun successParsesHitsSkipsBlankUrlsAndSendsAuthHeaders() {
        server.enqueue(
            json(
                """{"results":[
                    {"title":"A","snippet":"sa","url":"https://a.example/1","site_name":"a.example"},
                    {"title":"No url","snippet":"x","url":"","site_name":"x"},
                    {"title":"B","snippet":"sb","url":"https://b.example/2","site_name":"b.example"}
                ]}"""
            )
        )
        val hits = runBlocking { TinyFishSearchService.search("kotlin coroutines", isArabic = false) }.getOrThrow()

        assertEquals(
            listOf(
                WebSearchHit("A", "sa", "https://a.example/1", "a.example"),
                WebSearchHit("B", "sb", "https://b.example/2", "b.example")
            ),
            hits
        )
        val request = server.takeRequest(2, TimeUnit.SECONDS)
        assertNotNull(request)
        assertEquals("GET", request!!.method)
        assertEquals("/search?query=kotlin+coroutines&language=en", request.path)
        assertEquals("Bearer test-id-token", request.getHeader("Authorization"))
        assertEquals("test-app-check", request.getHeader("X-Firebase-AppCheck"))
    }

    @Test
    fun arabicFlagAndLimitAreHonoured() {
        server.enqueue(
            json(
                """{"results":[
                    {"title":"1","snippet":"","url":"https://e.example/1","site_name":"e"},
                    {"title":"2","snippet":"","url":"https://e.example/2","site_name":"e"},
                    {"title":"3","snippet":"","url":"https://e.example/3","site_name":"e"}
                ]}"""
            )
        )
        val hits = runBlocking { TinyFishSearchService.search("q", isArabic = true, limit = 2) }.getOrThrow()

        assertEquals(2, hits.size)
        assertTrue(server.takeRequest(2, TimeUnit.SECONDS)!!.path!!.endsWith("language=ar"))
    }

    @Test
    fun unauthorizedFailsWithHttp401() {
        server.enqueue(MockResponse().setResponseCode(401).setHeader("WWW-Authenticate", "Bearer").setBody("{}"))
        val error = runBlocking { TinyFishSearchService.search("q", isArabic = false) }.exceptionOrNull()

        assertTrue(error is AppHttpException)
        assertEquals(401, (error as AppHttpException).status)
        assertEquals(AppError.AUTH, AppError.from(error))
    }

    @Test
    fun tooManyRequestsFailsWithHttp429() {
        server.enqueue(MockResponse().setResponseCode(429).setBody("{}"))
        val error = runBlocking { TinyFishSearchService.search("q", isArabic = false) }.exceptionOrNull()

        assertTrue(error is AppHttpException)
        assertEquals(429, (error as AppHttpException).status)
        assertEquals(AppError.RATE_LIMITED, AppError.from(error))
    }

    @Test
    fun silentServerFailsWithTimeout() {
        TinyFishSearchService.readTimeoutMs = 300
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        val error = runBlocking { TinyFishSearchService.search("q", isArabic = false) }.exceptionOrNull()

        assertTrue("expected SocketTimeoutException but was $error", error is SocketTimeoutException)
        assertEquals(AppError.TIMEOUT, AppError.from(error!!))
    }

    @Test
    fun emptyResultsArrayReturnsEmptyList() {
        server.enqueue(json("""{"results":[]}"""))
        val result = runBlocking { TinyFishSearchService.search("q", isArabic = false) }

        assertTrue(result.isSuccess)
        assertTrue(result.getOrThrow().isEmpty())
    }

    @Test
    fun missingResultsFieldReturnsEmptyList() {
        server.enqueue(json("{}"))
        val result = runBlocking { TinyFishSearchService.search("q", isArabic = false) }

        assertTrue(result.isSuccess)
        assertTrue(result.getOrThrow().isEmpty())
    }

    @Test
    fun missingProxyUrlFailsWithoutNetworkCall() {
        TinyFishSearchService.baseUrlProvider = { "" }
        val error = runBlocking { TinyFishSearchService.search("q", isArabic = false) }.exceptionOrNull()

        assertTrue(error is IllegalStateException)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun signedOutUserFailsWith401WithoutNetworkCall() {
        TinyFishSearchService.credentialsProvider = { throw AppHttpException(401) }
        val error = runBlocking { TinyFishSearchService.search("q", isArabic = false) }.exceptionOrNull()

        assertEquals(401, (error as AppHttpException).status)
        assertEquals(0, server.requestCount)
    }
}
