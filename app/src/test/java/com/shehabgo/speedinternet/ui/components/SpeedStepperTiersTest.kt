package com.shehabgo.speedinternet.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class SpeedStepperTiersTest {

    @Test
    fun cappedTiersFollowExact300KTo100MProgression() {
        val expectedMbps = listOf(
            0.3f, 0.4f, 0.5f, 0.6f, 0.7f, 0.8f, 0.9f,
            1f, 2f, 3f, 4f, 5f, 6f, 7f, 8f, 9f, 10f,
            20f, 30f, 40f, 50f, 60f, 70f, 80f, 90f, 100f,
        )
        assertEquals(expectedMbps.size, DefaultCappedStepperTiers.size)
        expectedMbps.forEachIndexed { index, expected ->
            assertEquals(expected, DefaultCappedStepperTiers[index].dlMbps, 0.0001f)
            assertEquals(expected * 0.5f, DefaultCappedStepperTiers[index].ulMbps, 0.0001f)
        }
    }

    @Test
    fun fullTiersAppendUnlimitedAtEnd() {
        assertEquals(DefaultCappedStepperTiers.size + 1, DefaultStepperTiers.size)
        assertEquals(0f, DefaultStepperTiers.last().dlMbps, 0.0001f)
        assertEquals(0f, DefaultStepperTiers.last().ulMbps, 0.0001f)
    }

    @Test
    fun mbpsToBytesPerSecAvoidsFloatTruncation() {
        assertEquals(0L, mbpsToBytesPerSec(0f))
        assertEquals(37_500L, mbpsToBytesPerSec(0.3f))
        assertEquals(50_000L, mbpsToBytesPerSec(0.4f))
        assertEquals(87_500L, mbpsToBytesPerSec(0.7f)) // IEEE-754 0.7f = 0.699999988 -> must round to 87,500
        assertEquals(112_500L, mbpsToBytesPerSec(0.9f))
        assertEquals(125_000L, mbpsToBytesPerSec(1f))
        assertEquals(1_250_000L, mbpsToBytesPerSec(10f))
        assertEquals(12_500_000L, mbpsToBytesPerSec(100f))
    }

    @Test
    fun nearestStepperTierIndexMapsBoundariesAccurately() {
        assertEquals(0, nearestStepperTierIndex(0.3f, DefaultStepperTiers))
        assertEquals(4, nearestStepperTierIndex(0.7f, DefaultStepperTiers))
        assertEquals(7, nearestStepperTierIndex(1f, DefaultStepperTiers))
        assertEquals(16, nearestStepperTierIndex(10f, DefaultStepperTiers))
        assertEquals(25, nearestStepperTierIndex(100f, DefaultStepperTiers))
        assertEquals(26, nearestStepperTierIndex(0f, DefaultStepperTiers))
        // Capped list has no unlimited tier, so 0f falls back to last capped tier safely
        assertEquals(25, nearestStepperTierIndex(100f, DefaultCappedStepperTiers))
    }

    @Test
    fun formatStepperSpeedLabelMatchesExpectedUnits() {
        assertEquals("300 Kbps", formatStepperSpeedLabel(0.3f, "Open"))
        assertEquals("700 Kbps", formatStepperSpeedLabel(0.7f, "Open"))
        assertEquals("1 Mbps", formatStepperSpeedLabel(1f, "Open"))
        assertEquals("1.5 Mbps", formatStepperSpeedLabel(1.5f, "Open"))
        assertEquals("100 Mbps", formatStepperSpeedLabel(100f, "Open"))
        assertEquals("∞ Open", formatStepperSpeedLabel(0f, "Open"))
    }
}
