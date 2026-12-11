package com.drivevue.feature.authentication.pairing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PairingSessionTest {

    @Test
    fun `test toPairingUri and fromUri roundtrip`() {
        val session = PairingSession(
            sessionId = "test-session-uuid-1234",
            sessionKeyBase64 = "YWJjZGVmZ2hpamtsbW5vcHFyc3R1dnd4eXoxMjM0NTY=",
            ipAddress = "192.168.1.150",
            port = 8765,
            pin = "481923",
            nonce = "N0nc3Str1ng12345",
            expiresAtEpochMs = 1750000000000L
        )

        val uri = session.toPairingUri()
        assertTrue(uri.startsWith("drivevue://pair?"))

        val parsed = PairingSession.fromUri(uri)
        assertNotNull(parsed)
        assertEquals(session.sessionId, parsed?.sessionId)
        assertEquals(session.sessionKeyBase64, parsed?.sessionKeyBase64)
        assertEquals(session.ipAddress, parsed?.ipAddress)
        assertEquals(session.port, parsed?.port)
        assertEquals(session.pin, parsed?.pin)
        assertEquals(session.nonce, parsed?.nonce)
        assertEquals(session.expiresAtEpochMs, parsed?.expiresAtEpochMs)
    }

    @Test
    fun `test fromUri with invalid scheme or host returns null`() {
        assertNull(PairingSession.fromUri("https://pair?sid=123"))
        assertNull(PairingSession.fromUri("drivevue://wronghost?sid=123"))
        assertNull(PairingSession.fromUri("not_a_valid_uri"))
    }

    @Test
    fun `test isExpired logic`() {
        val now = 1000000L
        val activeSession = PairingSession(
            sessionId = "1",
            sessionKeyBase64 = "key",
            ipAddress = "127.0.0.1",
            port = 8080,
            pin = "123456",
            nonce = "nonce",
            expiresAtEpochMs = now + 60000L
        )
        assertFalse(activeSession.isExpired(now))

        val expiredSession = activeSession.copy(expiresAtEpochMs = now - 1000L)
        assertTrue(expiredSession.isExpired(now))
    }
}

