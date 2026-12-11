package com.drivevue.feature.authentication.pairing

import java.util.concurrent.ConcurrentHashMap

/**
 * Enforces replay protection and expiration for TV pairing requests.
 */
class ReplayProtectionManager(
    private val maxTimeDriftMs: Long = 60 * 1000L // 1 minute allowed drift
) {
    private val consumedNonces = ConcurrentHashMap<String, Long>()

    /**
     * Validates that the request timestamp is within valid boundaries,
     * the session is not expired, and the nonce has not been previously consumed.
     * Consumes the nonce atomically if valid.
     */
    fun validateAndConsume(
        nonce: String,
        timestampEpochMs: Long,
        sessionExpiryEpochMs: Long,
        currentEpochMs: Long = System.currentTimeMillis()
    ): Boolean {
        // Check if session itself expired
        if (currentEpochMs > sessionExpiryEpochMs) {
            return false
        }

        // Check timestamp clock drift
        val drift = Math.abs(currentEpochMs - timestampEpochMs)
        if (drift > maxTimeDriftMs) {
            return false
        }

        // Clean up expired nonces periodically
        cleanupExpiredNonces(currentEpochMs)

        // Atomically check and put nonce
        val existing = consumedNonces.putIfAbsent(nonce, currentEpochMs)
        return existing == null
    }

    private fun cleanupExpiredNonces(nowEpochMs: Long) {
        val iterator = consumedNonces.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (nowEpochMs - entry.value > maxTimeDriftMs * 5) {
                iterator.remove()
            }
        }
    }

    fun clear() {
        consumedNonces.clear()
    }
}

