package com.example.security

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import org.junit.Assert.assertEquals
import org.junit.runner.RunWith
import org.junit.Test
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class EmailAuthErrorMappingTest {

    @Test
    fun weakPasswordMaps() {
        val e = FirebaseAuthWeakPasswordException("ERROR_WEAK_PASSWORD", "weak", "too short")
        assertEquals(EmailAuthError.WEAK_PASSWORD, mapEmailAuthException(e))
    }

    @Test
    fun existingEmailMaps() {
        val e = FirebaseAuthUserCollisionException("ERROR_EMAIL_ALREADY_IN_USE", "exists")
        assertEquals(EmailAuthError.EMAIL_IN_USE, mapEmailAuthException(e))
    }

    @Test
    fun unknownUserAndBadPasswordShareOneMessage() {
        val noUser = FirebaseAuthInvalidUserException("ERROR_USER_NOT_FOUND", "none")
        val badPw = FirebaseAuthInvalidCredentialsException("ERROR_WRONG_PASSWORD", "bad")
        assertEquals(EmailAuthError.WRONG_CREDENTIALS, mapEmailAuthException(noUser))
        assertEquals(EmailAuthError.WRONG_CREDENTIALS, mapEmailAuthException(badPw))
    }

    @Test
    fun disabledAccountMaps() {
        val e = FirebaseAuthInvalidUserException("ERROR_USER_DISABLED", "disabled")
        assertEquals(EmailAuthError.USER_DISABLED, mapEmailAuthException(e))
    }

    @Test
    fun malformedEmailMaps() {
        val e = FirebaseAuthInvalidCredentialsException("ERROR_INVALID_EMAIL", "bad email")
        assertEquals(EmailAuthError.INVALID_EMAIL, mapEmailAuthException(e))
    }

    @Test
    fun throttlingAndNetworkMap() {
        assertEquals(
            EmailAuthError.TOO_MANY_REQUESTS,
            mapEmailAuthException(FirebaseTooManyRequestsException("slow down"))
        )
        assertEquals(
            EmailAuthError.NETWORK,
            mapEmailAuthException(FirebaseNetworkException("offline"))
        )
    }

    @Test
    fun anythingElseIsUnknown() {
        assertEquals(EmailAuthError.UNKNOWN, mapEmailAuthException(IllegalStateException("x")))
    }
}
