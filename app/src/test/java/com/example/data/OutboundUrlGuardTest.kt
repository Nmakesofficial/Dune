package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress

class OutboundUrlGuardTest {

    private fun forbidden(literal: String) =
        OutboundUrlGuard.isForbiddenAddress(InetAddress.getByName(literal))

    @Test
    fun privateAndReservedIpv4AreForbidden() {
        listOf(
            "10.1.2.3", "127.0.0.1", "172.16.0.5", "172.31.255.1", "192.168.1.1",
            "169.254.169.254", "100.64.0.1", "100.127.255.254", "0.0.0.0", "198.18.0.1", "224.0.0.1"
        ).forEach { assertTrue("$it should be forbidden", forbidden(it)) }
    }

    @Test
    fun publicIpv4IsAllowed() {
        listOf("93.184.216.34", "8.8.8.8", "172.32.0.1", "100.63.255.255").forEach {
            assertFalse("$it should be allowed", forbidden(it))
        }
    }

    @Test
    fun ipv6PrivateAndEmbeddedIpv4AreForbidden() {
        listOf("::1", "fd00::1", "fe80::1", "::ffff:10.0.0.1", "64:ff9b::a00:1", "2002:0a00:0001::1")
            .forEach { assertTrue("$it should be forbidden", forbidden(it)) }
        assertFalse(forbidden("2606:4700:4700::1111"))
    }

    @Test
    fun hostLiteralsAreChecked() {
        listOf(
            "localhost", "api.localhost", "printer.local", "db.internal", "2130706433",
            "127.1", "0x7f.0.0.1", "[::1]", "100.64.0.9"
        ).forEach { assertTrue("$it should be forbidden", OutboundUrlGuard.isForbiddenHostLiteral(it)) }
        assertFalse(OutboundUrlGuard.isForbiddenHostLiteral("example.com"))
        assertFalse(OutboundUrlGuard.isForbiddenHostLiteral("my-site.workers.dev"))
    }

    @Test
    fun websiteMcpUrlValidationRejectsUnsafeEndpoints() {
        val client = WebsiteMcpClient()
        listOf(
            "http://example.com/mcp",
            "https://localhost/mcp",
            "https://127.0.0.1/mcp",
            "https://100.64.0.1/mcp",
            "https://[fd00::1]/mcp",
            "https://user:pass@example.com/mcp",
            "https://intranet.internal/mcp"
        ).forEach { url ->
            val failed = runCatching { client.normalizeAndValidateUrl(url) }.isFailure
            assertTrue("$url should be rejected", failed)
        }
        assertEquals(
            "https://example.com/mcp",
            client.normalizeAndValidateUrl(" https://example.com/mcp/ ")
        )
    }
}
