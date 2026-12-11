package com.shehabgo.speedinternet.core.network

/**
 * Deterministic Token Bucket rate limiter with nanosecond precision.
 * Mirrors the native C++ TokenBucket implementation so behavior can be unit-tested
 * with a deterministic clock on JVM.
 */
class TokenBucketLimiter(
    rateBytesPerSec: Long = 0L,
    burstFactorMs: Long = 200L,
    private val nanoClock: () -> Long = { System.nanoTime() },
) {
    private var rateBps: Long = rateBytesPerSec.coerceAtLeast(0L)
    private val burstMs: Long = burstFactorMs.coerceIn(50L, 1_000L)
    private var capacityBytes: Double = computeCapacity(rateBps, burstMs)
    private var availableTokens: Double = capacityBytes
    private var lastRefillNs: Long = nanoClock()

    @Synchronized
    fun updateRate(newRateBytesPerSec: Long) {
        refill()
        val oldRate = rateBps
        rateBps = newRateBytesPerSec.coerceAtLeast(0L)
        capacityBytes = computeCapacity(rateBps, burstMs)
        availableTokens = when {
            rateBps == 0L -> capacityBytes
            oldRate == 0L -> capacityBytes
            else -> availableTokens.coerceAtMost(capacityBytes)
        }
    }

    /**
     * Returns how many bytes (up to [requestedBytes]) may be transmitted right now,
     * consuming them from the bucket. Returns [requestedBytes] immediately when unlimited (0).
     */
    @Synchronized
    fun tryConsume(requestedBytes: Int): Int {
        if (requestedBytes <= 0) return 0
        if (rateBps <= 0L) return requestedBytes

        refill()
        if (availableTokens < 1.0) return 0

        val granted = availableTokens.toInt().coerceAtMost(requestedBytes)
        availableTokens -= granted.toDouble()
        return granted
    }

    /**
     * Estimates nanoseconds until at least [minBytes] become available.
     * Returns 0 when unlimited or already available.
     */
    @Synchronized
    fun nanosUntilAvailable(minBytes: Int = 1): Long {
        if (rateBps <= 0L) return 0L
        refill()
        val deficit = minBytes.toDouble() - availableTokens
        if (deficit <= 0.0) return 0L
        val nanos = (deficit / rateBps.toDouble()) * 1_000_000_000.0
        return nanos.toLong().coerceAtLeast(1L)
    }

    private fun refill() {
        val now = nanoClock()
        val elapsedNs = (now - lastRefillNs).coerceAtLeast(0L)
        lastRefillNs = now
        if (rateBps <= 0L || elapsedNs == 0L) return

        val added = (elapsedNs.toDouble() / 1_000_000_000.0) * rateBps.toDouble()
        availableTokens = (availableTokens + added).coerceAtMost(capacityBytes)
    }

    private companion object {
        const val MIN_BUCKET_CAPACITY_BYTES = 16_384.0 // At least 16 KB burst for MSS frames

        fun computeCapacity(rateBps: Long, burstMs: Long): Double {
            if (rateBps <= 0L) return Double.MAX_VALUE
            val burstBytes = (rateBps.toDouble() * burstMs.toDouble()) / 1_000.0
            return burstBytes.coerceAtLeast(MIN_BUCKET_CAPACITY_BYTES)
        }
    }
}
