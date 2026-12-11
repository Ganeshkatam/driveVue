package com.drivevue.feature.authentication.pairing

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ReplayProtectionManagerTest {

    private lateinit var replayManager: ReplayProtectionManager

    @Before
    fun setup() {
        replayManager = ReplayProtectionManager(maxTimeDriftMs = 30000L) // 30 sec drift
    }

    @Test
    fun `test valid nonce and timestamp is accepted on first use`() {
        val now = 1000000L
        val expiry = now + 300000L
        val nonce = "fresh_nonce_1"

        val isValid = replayManager.validateAndConsume(
            nonce = nonce,
            timestampEpochMs = now,
            sessionExpiryEpochMs = expiry,
            currentEpochMs = now
        )
        assertTrue("First use of fresh nonce must be accepted", isValid)
    }

    @Test
    fun `test identical nonce is rejected on second attempt (replay defense)`() {
        val now = 1000000L
        val expiry = now + 300000L
        val nonce = "fresh_nonce_2"

        val firstAttempt = replayManager.validateAndConsume(
            nonce = nonce,
            timestampEpochMs = now,
            sessionExpiryEpochMs = expiry,
            currentEpochMs = now
        )
        assertTrue(firstAttempt)

        val replayAttempt = replayManager.validateAndConsume(
            nonce = nonce,
            timestampEpochMs = now,
            sessionExpiryEpochMs = expiry,
            currentEpochMs = now
        )
        assertFalse("Replaying the same nonce must be rejected", replayAttempt)
    }

    @Test
    fun `test expired session timestamp is rejected`() {
        val now = 1000000L
        val expired = now - 1000L
        val nonce = "fresh_nonce_3"

        val result = replayManager.validateAndConsume(
            nonce = nonce,
            timestampEpochMs = now,
            sessionExpiryEpochMs = expired,
            currentEpochMs = now
        )
        assertFalse("Expired session must be rejected", result)
    }

    @Test
    fun `test excessive clock drift is rejected`() {
        val now = 1000000L
        val staleTimestamp = now - 50000L // 50s drift > 30s allowed
        val expiry = now + 300000L
        val nonce = "fresh_nonce_4"

        val result = replayManager.validateAndConsume(
            nonce = nonce,
            timestampEpochMs = staleTimestamp,
            sessionExpiryEpochMs = expiry,
            currentEpochMs = now
        )
        assertFalse("Excessive clock drift must be rejected", result)
    }
}

