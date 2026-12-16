package com.shehabgo.speedinternet.ui.components

import com.shehabgo.speedinternet.core.model.SpeedFormatter
import com.shehabgo.speedinternet.core.model.SpeedUnit
import com.shehabgo.speedinternet.feature.apps.AppSpeedSelection
import com.shehabgo.speedinternet.feature.apps.stepperMbpsToAppSpeedSelection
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
    fun fullTiersSpanZeroBlockedToInfinityUnlimited() {
        assertEquals(DefaultCappedStepperTiers.size + 2, DefaultStepperTiers.size)
        assertEquals(STEPPER_MBPS_BLOCKED, DefaultStepperTiers.first().dlMbps, 0.0001f)
        assertEquals(STEPPER_MBPS_BLOCKED, DefaultStepperTiers.first().ulMbps, 0.0001f)
        assertEquals(STEPPER_MBPS_UNLIMITED, DefaultStepperTiers.last().dlMbps, 0.0001f)
        assertEquals(STEPPER_MBPS_UNLIMITED, DefaultStepperTiers.last().ulMbps, 0.0001f)
    }

    @Test
    fun mbpsToBytesPerSecMapsBlockedUnlimitedAndCappedAccurately() {
        assertEquals(SpeedUnit.BLOCKED, mbpsToBytesPerSec(STEPPER_MBPS_BLOCKED))
        assertEquals(SpeedUnit.UNLIMITED, mbpsToBytesPerSec(STEPPER_MBPS_UNLIMITED))
        assertEquals(37_500L, mbpsToBytesPerSec(0.3f))
        assertEquals(50_000L, mbpsToBytesPerSec(0.4f))
        assertEquals(87_500L, mbpsToBytesPerSec(0.7f)) // IEEE-754 0.7f = 0.699999988 -> must round to 87,500
        assertEquals(112_500L, mbpsToBytesPerSec(0.9f))
        assertEquals(125_000L, mbpsToBytesPerSec(1f))
        assertEquals(1_250_000L, mbpsToBytesPerSec(10f))
        assertEquals(12_500_000L, mbpsToBytesPerSec(100f))

        assertEquals(STEPPER_MBPS_BLOCKED, bytesPerSecToStepperMbps(SpeedUnit.BLOCKED), 0.0001f)
        assertEquals(STEPPER_MBPS_UNLIMITED, bytesPerSecToStepperMbps(SpeedUnit.UNLIMITED), 0.0001f)
        assertEquals(4f, bytesPerSecToStepperMbps(500_000L), 0.0001f)
    }

    @Test
    fun nearestStepperTierIndexMapsBoundariesAccurately() {
        assertEquals(0, nearestStepperTierIndex(STEPPER_MBPS_BLOCKED, DefaultStepperTiers))
        assertEquals(1, nearestStepperTierIndex(0.3f, DefaultStepperTiers))
        assertEquals(5, nearestStepperTierIndex(0.7f, DefaultStepperTiers))
        assertEquals(8, nearestStepperTierIndex(1f, DefaultStepperTiers))
        assertEquals(17, nearestStepperTierIndex(10f, DefaultStepperTiers))
        assertEquals(26, nearestStepperTierIndex(100f, DefaultStepperTiers))
        assertEquals(27, nearestStepperTierIndex(STEPPER_MBPS_UNLIMITED, DefaultStepperTiers))
        assertEquals(25, nearestStepperTierIndex(100f, DefaultCappedStepperTiers))
    }

    @Test
    fun formatStepperAndRateHandleBlockedAndUnlimitedCleanly() {
        assertEquals("0 · Cut", formatStepperSpeedLabel(STEPPER_MBPS_BLOCKED, "Open", "Cut"))
        assertEquals("300 Kbps", formatStepperSpeedLabel(0.3f, "Open", "Cut"))
        assertEquals("700 Kbps", formatStepperSpeedLabel(0.7f, "Open", "Cut"))
        assertEquals("1 Mbps", formatStepperSpeedLabel(1f, "Open", "Cut"))
        assertEquals("1.5 Mbps", formatStepperSpeedLabel(1.5f, "Open", "Cut"))
        assertEquals("100 Mbps", formatStepperSpeedLabel(100f, "Open", "Cut"))
        assertEquals("∞ Open", formatStepperSpeedLabel(STEPPER_MBPS_UNLIMITED, "Open", "Cut"))

        assertEquals("Cut", SpeedFormatter.formatRate(SpeedUnit.BLOCKED, SpeedUnit.MBPS, "Unlimited", "Cut"))
        assertEquals("Unlimited", SpeedFormatter.formatRate(SpeedUnit.UNLIMITED, SpeedUnit.MBPS, "Unlimited", "Cut"))

        assertEquals(AppSpeedSelection.Blocked, stepperMbpsToAppSpeedSelection(STEPPER_MBPS_BLOCKED, STEPPER_MBPS_BLOCKED))
        assertEquals(AppSpeedSelection.Unlimited, stepperMbpsToAppSpeedSelection(STEPPER_MBPS_UNLIMITED, STEPPER_MBPS_UNLIMITED))
        assertEquals(AppSpeedSelection.Custom(4f, 2f), stepperMbpsToAppSpeedSelection(4f, 2f))
    }
}
