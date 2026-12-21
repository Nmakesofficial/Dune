package com.example.data

import java.io.IOException
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress

/**
 * SSRF guard for every user-supplied outbound endpoint (Website MCP, custom connectors).
 *
 * Two layers:
 *  1. [isForbiddenHostLiteral] — cheap, offline check on the host text (localhost, `.local`,
 *     `.internal`, and IP literals in any notation Java accepts, e.g. `2130706433`).
 *  2. [assertPublicHost] — resolves the host with DNS and rejects it if ANY returned address is
 *     non-public. This is what stops a public-looking domain that resolves to 10.x / 127.x / the
 *     cloud metadata address (DNS rebinding style attacks).
 *
 * Call [assertPublicHost] on a background thread, immediately before opening each connection.
 */
object OutboundUrlGuard {

    class BlockedHostException(message: String) : IOException(message)

    // Plain decimal forms (10.0.0.1, 127.1, 2130706433). Java parses these numerically, never via DNS.
    private val DECIMAL_IPV4 = Regex("^\\d+(\\.\\d+){0,3}$")
    // Hex/octal-style forms (0x7f.0.0.1) that Java would send to DNS instead of parsing: never legitimate.
    private val HEX_IPV4 = Regex("^0[xX][0-9a-fA-F]*(\\.[0-9a-fA-FxX]+){0,3}$")

    fun isForbiddenHostLiteral(rawHost: String): Boolean {
        val host = rawHost.trim().trim('[', ']').trimEnd('.').lowercase()
        if (host.isEmpty()) return true
        if (host == "localhost" ||
            host.endsWith(".localhost") ||
            host.endsWith(".local") ||
            host.endsWith(".internal") ||
            host.endsWith(".lan") ||
            host.endsWith(".home.arpa")
        ) return true
        if (HEX_IPV4.matches(host)) return true
        val looksNumeric = host.contains(':') || DECIMAL_IPV4.matches(host)
        if (!looksNumeric) return false
        // Literal parsing only: for these shapes getByName never touches DNS (safe on the main thread).
        val addr = runCatching { InetAddress.getByName(host) }.getOrNull() ?: return true
        return isForbiddenAddress(addr)
    }

    /** Throws [BlockedHostException] unless EVERY address [host] resolves to is publicly routable. */
    fun assertPublicHost(host: String) {
        val clean = host.trim().trim('[', ']')
        if (isForbiddenHostLiteral(clean)) {
            throw BlockedHostException("Private, local, and link-local addresses are not allowed.")
        }
        val addresses = InetAddress.getAllByName(clean)
        if (addresses.isEmpty() || addresses.any { isForbiddenAddress(it) }) {
            throw BlockedHostException("This host resolves to a private or reserved network address.")
        }
    }

    fun isForbiddenAddress(addr: InetAddress): Boolean {
        if (addr.isAnyLocalAddress || addr.isLoopbackAddress || addr.isLinkLocalAddress ||
            addr.isSiteLocalAddress || addr.isMulticastAddress
        ) return true
        val b = addr.address
        return when (addr) {
            is Inet4Address -> isForbiddenIpv4(b)
            is Inet6Address -> {
                val first = b[0].toInt() and 0xFF
                // fc00::/7 unique-local addresses (not covered by isSiteLocalAddress)
                if ((first and 0xFE) == 0xFC) return true
                // 64:ff9b::/96 NAT64 — the last 4 bytes are an IPv4 address
                val nat64 = b[0].toInt() == 0x00 && b[1].toInt() == 0x64 &&
                    (b[2].toInt() and 0xFF) == 0xFF && (b[3].toInt() and 0xFF) == 0x9B &&
                    (4..11).all { b[it].toInt() == 0 }
                if (nat64) return isForbiddenIpv4(b.copyOfRange(12, 16))
                // 2002::/16 6to4 — bytes 2..5 are an embedded IPv4 address
                if ((b[0].toInt() and 0xFF) == 0x20 && (b[1].toInt() and 0xFF) == 0x02) {
                    return isForbiddenIpv4(b.copyOfRange(2, 6))
                }
                false
            }
            else -> true
        }
    }

    private fun isForbiddenIpv4(b: ByteArray): Boolean {
        val a = b[0].toInt() and 0xFF
        val c = b[1].toInt() and 0xFF
        val d = b[2].toInt() and 0xFF
        return a == 0 ||
            a == 10 ||
            a == 127 ||
            (a == 100 && c in 64..127) ||      // carrier-grade NAT
            (a == 169 && c == 254) ||           // link-local / cloud metadata
            (a == 172 && c in 16..31) ||
            (a == 192 && c == 168) ||
            (a == 192 && c == 0 && d == 0) ||   // IETF protocol assignments
            (a == 198 && c in 18..19) ||        // benchmarking
            a >= 224                            // multicast + reserved + broadcast
    }
}
