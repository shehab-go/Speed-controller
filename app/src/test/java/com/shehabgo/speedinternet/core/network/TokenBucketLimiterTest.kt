package com.shehabgo.speedinternet.core.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TokenBucketLimiterTest {

    @Test
    fun unlimitedRateGrantsFullRequestedBytesImmediately() {
        var fakeNowNs = 1_000_000_000L
        val limiter = TokenBucketLimiter(
            rateBytesPerSec = 0L,
            nanoClock = { fakeNowNs },
        )

        assertEquals(65_536, limiter.tryConsume(65_536))
        assertEquals(0L, limiter.nanosUntilAvailable(1024))
    }

    @Test
    fun throttledRateConsumesBurstThenRefillsProportionallyWithTime() {
        var fakeNowNs = 0L
        // 100 KB/s (100_000 B/s) with 200ms burst -> 20_000 B initial capacity
        val limiter = TokenBucketLimiter(
            rateBytesPerSec = 100_000L,
            burstFactorMs = 200L,
            nanoClock = { fakeNowNs },
        )

        assertEquals(20_000, limiter.tryConsume(30_000))
        assertEquals(0, limiter.tryConsume(1024))
        assertTrue(limiter.nanosUntilAvailable(1) > 0L)

        // Advance 50ms -> refills 5_000 bytes
        fakeNowNs += 50_000_000L
        assertEquals(5_000, limiter.tryConsume(10_000))
        assertEquals(0, limiter.tryConsume(1))

        // Advance 1 second -> capped at burst capacity (20_000 bytes)
        fakeNowNs += 1_000_000_000L
        assertEquals(20_000, limiter.tryConsume(50_000))
    }

    @Test
    fun dynamicRateUpdateAppliesImmediately() {
        var fakeNowNs = 0L
        val limiter = TokenBucketLimiter(
            rateBytesPerSec = 1_000_000L,
            burstFactorMs = 200L,
            nanoClock = { fakeNowNs },
        )

        // Drain initial 200_000 B burst
        assertEquals(200_000, limiter.tryConsume(200_000))
        assertEquals(0, limiter.tryConsume(100))

        // Switch to unlimited -> immediate grant
        limiter.updateRate(0L)
        assertEquals(4096, limiter.tryConsume(4096))

        // Switch back to 200_000 B/s -> capped burst (40_000 B)
        limiter.updateRate(200_000L)
        assertEquals(40_000, limiter.tryConsume(100_000))
    }
}
