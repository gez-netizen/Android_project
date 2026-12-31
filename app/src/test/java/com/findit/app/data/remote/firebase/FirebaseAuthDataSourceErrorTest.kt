package com.findit.app.data.remote.firebase

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Test
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class FirebaseAuthDataSourceErrorTest {

    @Test
    fun sanitizeAuthError_mapsNetworkErrorsAndPreservesCauseWithoutLeakingHostOrProxy() {
        val dnsFailure = UnknownHostException("identitytoolkit.googleapis.com via proxy 10.0.2.2:9099 key=AIzaFake")
        val mappedDns = FirebaseAuthDataSourceImpl.sanitizeAuthError(dnsFailure)
        assertEquals(
            "Unable to reach the authentication server. Check your internet connection and try again.",
            mappedDns.message,
        )
        assertFalse(mappedDns.message.orEmpty().contains("10.0.2.2"))
        assertFalse(mappedDns.message.orEmpty().contains("AIzaFake"))
        assertFalse(mappedDns.message.orEmpty().contains("identitytoolkit"))
        assertSame(dnsFailure, mappedDns.cause)

        val timeoutFailure = SocketTimeoutException("connect timed out to 192.168.1.50/token=leak_123")
        val mappedTimeout = FirebaseAuthDataSourceImpl.sanitizeAuthError(timeoutFailure)
        assertEquals(
            "Unable to reach the authentication server. Check your internet connection and try again.",
            mappedTimeout.message,
        )
        assertFalse(mappedTimeout.message.orEmpty().contains("192.168.1.50"))
        assertFalse(mappedTimeout.message.orEmpty().contains("leak_123"))
        assertSame(timeoutFailure, mappedTimeout.cause)
    }

    @Test
    fun sanitizeAuthError_neverExposesRawSdkOrCredentialDetailsOnUnexpectedErrors() {
        val unexpected = RuntimeException(
            "Internal reCAPTCHA token=leak_abc email=user@example.com uid=uid_999 failed",
        )
        val mappedUnexpected = FirebaseAuthDataSourceImpl.sanitizeAuthError(unexpected)
        assertEquals(
            "Authentication failed. Please check your connection and try again.",
            mappedUnexpected.message,
        )
        assertFalse(mappedUnexpected.message.orEmpty().contains("leak_abc"))
        assertFalse(mappedUnexpected.message.orEmpty().contains("user@example.com"))
        assertFalse(mappedUnexpected.message.orEmpty().contains("uid_999"))
        assertSame(unexpected, mappedUnexpected.cause)

        val illegalState = IllegalStateException("FirebaseApp internal path /data/data/com.findit.app/secret")
        val mappedIllegalState = FirebaseAuthDataSourceImpl.sanitizeAuthError(illegalState)
        assertEquals(
            "Authentication failed. Please check your connection and try again.",
            mappedIllegalState.message,
        )
        assertFalse(mappedIllegalState.message.orEmpty().contains("/data/data"))
        assertSame(illegalState, mappedIllegalState.cause)
    }
}
