package com.shehabgo.speedinternet.core.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeedTestEngineTest {

    @Test
    fun computeMbpsMatchesExactWireMath() {
        // 125,000 bytes in 1 second = exactly 1.0 Mbps
        assertEquals(1.0f, SpeedTestEngine.computeMbps(125_000L, 1_000_000_000L), 0.0001f)
        // 37,500 bytes in 1 second = exactly 0.3 Mbps (300 Kbps)
        assertEquals(0.3f, SpeedTestEngine.computeMbps(37_500L, 1_000_000_000L), 0.0001f)
        // Guard zero / negative inputs
        assertEquals(0f, SpeedTestEngine.computeMbps(0L, 1_000_000_000L), 0.0001f)
        assertEquals(0f, SpeedTestEngine.computeMbps(125_000L, 0L), 0.0001f)
    }

    @Test
    fun smoothRateMbpsInitializesDirectlyAndDampsSpikes() {
        assertEquals(4.0f, SpeedTestEngine.smoothRateMbps(0f, 4.0f), 0.0001f)
        // 0.65 * 4.0 + 0.35 * 8.0 = 5.4
        assertEquals(5.4f, SpeedTestEngine.smoothRateMbps(4.0f, 8.0f, alpha = 0.35f), 0.0001f)
    }

    @Test
    fun adaptiveChunkSizingStaysSmallOn300KbpsAndScalesUpOnFastLinks() {
        assertEquals(128 * 1024, SpeedTestEngine.nextAdaptiveDownloadChunkBytes(128 * 1024, 0.3f))
        assertTrue(SpeedTestEngine.nextAdaptiveDownloadChunkBytes(128 * 1024, 25f) >= 2 * 1024 * 1024)

        assertEquals(48 * 1024, SpeedTestEngine.initialUploadChunkBytes(0.3f))
        assertEquals(256 * 1024, SpeedTestEngine.initialUploadChunkBytes(20f))

        assertEquals(48 * 1024, SpeedTestEngine.nextAdaptiveUploadChunkBytes(48 * 1024, 0.15f))
        assertTrue(SpeedTestEngine.nextAdaptiveUploadChunkBytes(256 * 1024, 15f) >= 512 * 1024)
    }

    @Test
    fun dataBudgetCeilingsProtectMobileDataUsers() {
        assertTrue(SpeedTestEngine.MAX_DOWNLOAD_BYTES <= 8L * 1024L * 1024L)
        assertTrue(SpeedTestEngine.MAX_UPLOAD_BYTES <= 3L * 1024L * 1024L)
    }

    @Test
    fun formatSpeedDisplayShowsKbpsBelowOneMbps() {
        assertEquals("0.00" to "Mbps", SpeedTestEngine.formatSpeedDisplay(0f))
        assertEquals("290" to "Kbps", SpeedTestEngine.formatSpeedDisplay(0.29f))
        assertEquals("4.00" to "Mbps", SpeedTestEngine.formatSpeedDisplay(4.0f))
        assertEquals("24.85" to "Mbps", SpeedTestEngine.formatSpeedDisplay(24.85f))
    }
}
