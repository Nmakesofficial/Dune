package com.example.browser.fetch

import com.example.data.AiBrowserSecurityGuard
import com.example.data.OutboundUrlGuard
import com.example.data.UrlGuardDecision
import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.IOException
import java.net.InetAddress
import java.net.URI
import java.net.UnknownHostException
import java.util.Locale

/**
 * Validates outbound HTTP/HTTPS URLs, DNS resolutions, and redirect hops to prevent SSRF,
 * DNS rebinding, unsafe schemes, embedded credentials, and dangerous downloads.
 *
 * Reuses [AiBrowserSecurityGuard] and [OutboundUrlGuard] rather than duplicating rules.
 */
interface HostResolutionPolicy {
    @Throws(IOException::class)
    fun resolveAndValidate(host: String): List<InetAddress>
}

object PublicHostResolutionPolicy : HostResolutionPolicy {
    override fun resolveAndValidate(host: String): List<InetAddress> {
        val clean = host.trim().trimEnd('.')
        if (clean.isEmpty()) throw UnknownHostException("Empty host")
        OutboundUrlGuard.assertPublicHost(clean)
        val addresses = InetAddress.getAllByName(clean)
        if (addresses.isEmpty()) throw UnknownHostException("Host could not be resolved")
        return addresses.toList()
    }
}

class RedirectValidator(
    private val hostPolicy: HostResolutionPolicy = PublicHostResolutionPolicy,
    private val allowHttpScheme: Boolean = false
) {
    sealed interface ValidationResult {
        data class Allowed(val normalizedUrl: String, val httpUrl: HttpUrl) : ValidationResult
        data class Blocked(val reason: String) : ValidationResult
    }

    /**
     * Validates a candidate navigation or fetch URL before opening a socket.
     * Upgrades `http://` to `https://` for public hosts unless [allowHttpScheme] is explicitly enabled
     * (used only by loopback MockWebServer unit tests with a custom [hostPolicy]).
     */
    fun validate(rawUrl: String): ValidationResult {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return ValidationResult.Blocked("Empty URL")

        val lower = trimmed.lowercase(Locale.ROOT)
        if (lower.startsWith("javascript:") || lower.startsWith("data:") ||
            lower.startsWith("file:") || lower.startsWith("content:") ||
            lower.startsWith("blob:") || lower.startsWith("intent:") ||
            lower.startsWith("about:") || lower.startsWith("chrome:")
        ) {
            return ValidationResult.Blocked("Blocked unsupported URL scheme")
        }

        val candidate = when {
            lower.startsWith("https://") -> trimmed
            lower.startsWith("http://") -> if (allowHttpScheme) trimmed else "https://${trimmed.substring(7)}"
            else -> return ValidationResult.Blocked("Only HTTP/HTTPS URLs are allowed")
        }

        if (AiBrowserSecurityGuard.isDangerousDownloadUrl(candidate)) {
            return ValidationResult.Blocked("Blocked potentially dangerous file download")
        }

        val parsed = candidate.toHttpUrlOrNull()
            ?: return ValidationResult.Blocked("Invalid URL format")

        if (parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) {
            return ValidationResult.Blocked("URLs with embedded credentials are blocked")
        }

        if (!allowHttpScheme) {
            val guard = AiBrowserSecurityGuard.validateNavigationUrl(candidate)
            if (guard is UrlGuardDecision.Block) {
                return ValidationResult.Blocked(guard.reason)
            }
            if (parsed.scheme != "https") {
                return ValidationResult.Blocked("Only HTTPS URLs are allowed")
            }
        } else {
            // Even in custom-policy mode, verify standard URI parsing and forbid credentials.
            val uri = runCatching { URI(candidate) }.getOrNull()
                ?: return ValidationResult.Blocked("Invalid URI")
            if (uri.userInfo != null) {
                return ValidationResult.Blocked("URLs with embedded credentials are blocked")
            }
            if (parsed.scheme != "http" && parsed.scheme != "https") {
                return ValidationResult.Blocked("Unsupported scheme")
            }
        }

        return try {
            hostPolicy.resolveAndValidate(parsed.host)
            ValidationResult.Allowed(parsed.toString(), parsed)
        } catch (se: SecurityException) {
            ValidationResult.Blocked(se.message ?: "Blocked unsafe destination host")
        } catch (ioe: IOException) {
            ValidationResult.Blocked("Could not resolve host safely")
        }
    }

    /**
     * Resolves a redirect `Location` header relative to [currentUrl] and validates the target hop.
     */
    fun resolveAndValidateRedirect(currentUrl: HttpUrl, locationHeader: String?): ValidationResult {
        val loc = locationHeader?.trim().orEmpty()
        if (loc.isEmpty()) return ValidationResult.Blocked("Empty redirect location")
        val resolved = currentUrl.resolve(loc)
            ?: return ValidationResult.Blocked("Invalid redirect target")
        return validate(resolved.toString())
    }

    /**
     * OkHttp [Dns] implementation that enforces [hostPolicy] right before socket connect,
     * mitigating DNS-rebinding TOCTOU attacks.
     */
    fun asOkHttpDns(): Dns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            return try {
                hostPolicy.resolveAndValidate(hostname)
            } catch (se: SecurityException) {
                throw UnknownHostException(se.message ?: "Blocked host")
            }
        }
    }
}
