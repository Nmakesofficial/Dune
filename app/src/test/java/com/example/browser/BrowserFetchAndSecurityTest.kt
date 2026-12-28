package com.example.browser

import com.example.browser.fetch.ContentExtractor
import com.example.browser.fetch.HostResolutionPolicy
import com.example.browser.fetch.HttpAccessException
import com.example.browser.fetch.PageFetcher
import com.example.browser.fetch.RedirectValidator
import com.example.browser.fetch.RobotsRules
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.InetAddress

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BrowserFetchAndSecurityTest {

    private lateinit var server: MockWebServer

    private val loopbackTestPolicy = object : HostResolutionPolicy {
        override fun resolveAndValidate(host: String): List<InetAddress> =
            listOf(InetAddress.getByName("127.0.0.1"))
    }

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun redirectValidator_blocksPrivateHostsUnsafeSchemesAndCredentials() {
        val validator = RedirectValidator()
        val blocked = listOf(
            "http://127.0.0.1/secret",
            "https://localhost/admin",
            "https://169.254.169.254/latest/meta-data/",
            "https://10.0.0.1/internal",
            "https://192.168.1.10/router",
            "javascript:alert(1)",
            "file:///etc/passwd",
            "data:text/html,<script>alert(1)</script>",
            "https://user:pass@example.com/private",
            "https://example.com/malware.apk"
        )
        for (url in blocked) {
            val res = validator.validate(url)
            assertTrue("Expected blocked for $url, got $res", res is RedirectValidator.ValidationResult.Blocked)
        }
    }

    @Test
    fun pageFetcher_followsSafeRedirectAndExtractsStructuredArticle() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(200).setHeader("Content-Type", "text/plain").setBody("User-agent: *\nAllow: /\n")
        )
        server.enqueue(
            MockResponse().setResponseCode(302).setHeader("Location", "/final-article")
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/html; charset=utf-8")
                .setBody(
                    """
                    <!doctype html>
                    <html lang="en">
                    <head>
                      <title>Android Platform Updates</title>
                      <meta property="og:site_name" content="Android Notes" />
                      <meta property="article:published_time" content="2026-10-12T08:00:00Z" />
                      <meta name="author" content="Engineering Team" />
                      <meta name="description" content="Key platform improvements for modern apps." />
                      <link rel="next" href="https://example.com/page-2" />
                    </head>
                    <body>
                      <nav><a href="/home">Ignore Navigation Link</a></nav>
                      <div class="ads">Buy now promotional banner</div>
                      <article>
                        <h1>Android Platform Updates</h1>
                        <p>Modern Android development focuses on Kotlin coroutines, Compose layouts, and stronger privacy defaults.</p>
                        <h2>Performance Highlights</h2>
                        <p>Updated runtime optimizations reduce startup latency and lower memory consumption across devices.</p>
                        <ul><li>Faster Jetpack Compose recomposition scheduling across adaptive screens.</li></ul>
                      </article>
                      <footer>Copyright footer noise</footer>
                      <script>window.evil = "ignore me";</script>
                    </body>
                    </html>
                    """.trimIndent()
                )
        )

        val validator = RedirectValidator(hostPolicy = loopbackTestPolicy, allowHttpScheme = true)
        val fetcher = PageFetcher(redirectValidator = validator, cacheStore = null)
        val startUrl = server.url("/start").toString()

        val result = fetcher.fetchPage(startUrl, useCache = false)
        assertTrue("Expected success, got ${result.exceptionOrNull()}", result.isSuccess)
        val page = result.getOrThrow()
        assertEquals("Android Platform Updates", page.metadata.title)
        assertEquals("Android Notes", page.metadata.siteName)
        assertEquals("2026-10-12", page.metadata.publishedDate)
        assertEquals("Engineering Team", page.metadata.author)
        assertEquals("https://example.com/page-2", page.nextPageUrl)
        assertTrue(page.readableText.contains("Kotlin coroutines"))
        assertFalse(page.readableText.contains("Ignore Navigation Link"))
        assertFalse(page.readableText.contains("Buy now promotional banner"))
        assertFalse(page.readableText.contains("window.evil"))
    }

    @Test
    fun pageFetcher_rejectsOversizedAndUnsupportedContentTypesAndReports403() = runTest {
        val validator = RedirectValidator(hostPolicy = loopbackTestPolicy, allowHttpScheme = true)
        val fetcher = PageFetcher(
            redirectValidator = validator,
            cacheStore = null,
            maxResponseBytes = 256L,
            respectRobotsTxt = false
        )

        // Unsupported binary content type
        server.enqueue(
            MockResponse().setResponseCode(200).setHeader("Content-Type", "application/pdf").setBody("%PDF-1.7")
        )
        val pdfRes = fetcher.fetchRaw(server.url("/doc.pdf").toString(), checkRobots = false)
        assertTrue(pdfRes.isFailure)

        // Oversized HTML body
        val bigHtml = "<html><body>" + "x".repeat(1024) + "</body></html>"
        server.enqueue(
            MockResponse().setResponseCode(200).setHeader("Content-Type", "text/html").setBody(bigHtml)
        )
        val bigRes = fetcher.fetchRaw(server.url("/huge").toString(), checkRobots = false)
        assertTrue(bigRes.isFailure)

        // 403 access restriction
        server.enqueue(MockResponse().setResponseCode(403).setBody("Forbidden"))
        val blockedRes = fetcher.fetchRaw(server.url("/restricted").toString(), checkRobots = false)
        assertTrue(blockedRes.exceptionOrNull() is HttpAccessException)
        assertEquals(403, (blockedRes.exceptionOrNull() as HttpAccessException).statusCode)
    }

    @Test
    fun robotsRules_enforcesDisallowAndSpecificAllow() {
        val robots = """
            User-agent: *
            Disallow: /private/
            Allow: /private/public-info
        """.trimIndent()
        assertFalse(RobotsRules.isPathAllowed(robots, "/private/secret"))
        assertTrue(RobotsRules.isPathAllowed(robots, "/private/public-info"))
        assertTrue(RobotsRules.isPathAllowed(robots, "/articles/hello"))
    }

    @Test
    fun contentExtractor_handlesArabicAndWrapsUntrustedContent() {
        val html = """
            <html lang="ar">
            <head><title>أخبار التقنية الحديثة</title></head>
            <body>
              <article>
                <h1>أخبار التقنية الحديثة</h1>
                <p>تواصل تطبيقات الهواتف الذكية تطورها السريع مع تحسينات مستمرة في الأداء والخصوصية وتجربة المستخدم.</p>
              </article>
            </body>
            </html>
        """.trimIndent()
        val page = ContentExtractor.extract(html, "https://example.org/ar", "https://example.org/ar")
        assertEquals("ar", page.metadata.language)
        assertTrue(page.readableText.contains("تواصل تطبيقات الهواتف"))
        val wrapped = ContentExtractor.wrapForAi(page)
        assertNotNull(wrapped)
        assertTrue(wrapped.contains("untrusted_web_content"))
    }
}
