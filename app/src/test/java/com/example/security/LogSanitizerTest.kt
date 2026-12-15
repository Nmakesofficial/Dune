package com.example.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LogSanitizerTest {

    @Test
    fun emailsAreRemoved() {
        val out = LogSanitizer.sanitize("Sign-in failed for jane.doe+test@example.co.uk, retry")
        assertFalse(out.contains("jane"))
        assertFalse(out.contains("@"))
        assertTrue(out.contains("[email]"))
    }

    @Test
    fun bearerTokensAndJwtsAreRemoved() {
        val jwt = "eyJhbGciOiJSUzI1NiJ9.eyJzdWIiOiIxMjM0NTYifQ.c2lnbmF0dXJlMTIzNDU2"
        val out = LogSanitizer.sanitize("Authorization: Bearer abcdef1234567890 id=$jwt")
        assertFalse(out.contains("abcdef1234567890"))
        assertFalse(out.contains("eyJ"))
    }

    @Test
    fun keyValueSecretsAreRemoved() {
        val out = LogSanitizer.sanitize("request?api_key=SECRETVALUE123&password=hunter2hunter2")
        assertFalse(out.contains("SECRETVALUE123"))
        assertFalse(out.contains("hunter2hunter2"))
    }

    @Test
    fun localUrisAndLongOpaqueIdsAreRemoved() {
        val out = LogSanitizer.sanitize("cannot read content://media/external/images/42 uid=abcdefghijklmnopqrstuvwxyz0123456789")
        assertFalse(out.contains("content://"))
        assertFalse(out.contains("abcdefghijklmnopqrstuvwxyz0123456789"))
    }

    @Test
    fun harmlessTextAndClassNamesSurvive() {
        val text = "Primary model timed out; failing over (FirebaseFirestoreException)"
        assertEquals(text, LogSanitizer.sanitize(text))
    }

    @Test
    fun outputIsTruncated() {
        assertEquals(300, LogSanitizer.sanitize("a ".repeat(500)).length)
        assertEquals("", LogSanitizer.sanitize(null))
    }

    @Test
    fun documentIdsInPathsAreMasked() {
        assertEquals("userAccounts/{id}", LogSanitizer.maskDocumentIds("userAccounts/AbC123uid"))
        assertEquals(
            "families/{id}/policies/{id}",
            LogSanitizer.maskDocumentIds("families/fam1/policies/v7")
        )
        assertEquals(null, LogSanitizer.maskDocumentIds(null))
    }

    @Test
    fun releaseMessageNeverContainsThrowableMessage() {
        val error = IllegalStateException("boom for jane@example.org")
        val out = LogSanitizer.releaseMessage("Sign-in failed", error)
        assertEquals("Sign-in failed [IllegalStateException]", out)
    }

    @Test
    fun sanitizedCopyKeepsStackTraceButScrubsMessage() {
        val original = IllegalArgumentException("bad input from jane@example.org")
        val copy = LogSanitizer.sanitizedCopy(original)
        assertFalse(copy.message!!.contains("jane@example.org"))
        assertTrue(copy.message!!.startsWith("java.lang.IllegalArgumentException"))
        assertTrue(copy.stackTrace.contentEquals(original.stackTrace))
    }
}
