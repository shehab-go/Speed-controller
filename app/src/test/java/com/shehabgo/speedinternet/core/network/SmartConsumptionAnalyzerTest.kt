package com.shehabgo.speedinternet.core.network

import com.shehabgo.speedinternet.core.model.AppCategory
import com.shehabgo.speedinternet.core.model.LimitPair
import com.shehabgo.speedinternet.core.model.NetworkTransport
import com.shehabgo.speedinternet.core.model.SpeedLimitConfig
import com.shehabgo.speedinternet.core.model.SpeedUnit
import com.shehabgo.speedinternet.core.model.UidTrafficSample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartConsumptionAnalyzerTest {

    private val mb = 1024L * 1024L

    @Test
    fun prioritizesScreenOffDrainAboveOtherInsights() {
        val samples = listOf(
            UidTrafficSample(101, 0, 0, 30 * mb, 0, isActiveNow = false),
            UidTrafficSample(102, 0, 0, 2 * mb, 20 * mb, isActiveNow = false),
        )
        val descriptors = mapOf(
            101 to SmartAppDescriptor("com.video.app", "VideoApp", AppCategory.MEDIA),
            102 to SmartAppDescriptor("com.cloud.app", "CloudApp", AppCategory.TOOLS),
        )
        val insight = SmartConsumptionAnalyzer.analyzeSession(
            samples = samples,
            descriptors = descriptors,
            screenOffDrains = mapOf(102 to 12 * mb),
            perAppLimits = emptyMap(),
            transport = NetworkTransport.WIFI,
            blockQuicUdp443 = true,
            totalSessionDownloadBytes = 32 * mb,
            dismissedIds = emptySet(),
        )
        assertTrue(insight is SmartInsight.ScreenOffDrain)
        val drain = insight as SmartInsight.ScreenOffDrain
        assertEquals("com.cloud.app", drain.packageName)
        assertEquals(12 * mb, drain.drainedBytes)
        assertEquals(1f, drain.suggestedCapMbps)
    }

    @Test
    fun detectsUploadSpikeWhenNotAlreadyThrottled() {
        val samples = listOf(
            UidTrafficSample(201, 0, 0, 4 * mb, 18 * mb, isActiveNow = true),
        )
        val descriptors = mapOf(
            201 to SmartAppDescriptor("com.photos.backup", "Photos", AppCategory.TOOLS),
        )
        val insight = SmartConsumptionAnalyzer.analyzeSession(
            samples = samples,
            descriptors = descriptors,
            screenOffDrains = emptyMap(),
            perAppLimits = emptyMap(),
            transport = NetworkTransport.CELLULAR,
            blockQuicUdp443 = true,
            totalSessionDownloadBytes = 4 * mb,
            dismissedIds = emptySet(),
        )
        assertTrue(insight is SmartInsight.UploadSpike)
        assertEquals("com.photos.backup", (insight as SmartInsight.UploadSpike).packageName)
    }

    @Test
    fun detectsDominantMediaDrainerAndSkipsGamesOrCustomRules() {
        val samples = listOf(
            UidTrafficSample(301, 0, 0, 25 * mb, 1 * mb, isActiveNow = true),
            UidTrafficSample(302, 0, 0, 5 * mb, 0, isActiveNow = false),
        )
        val descriptors = mapOf(
            301 to SmartAppDescriptor("com.google.android.youtube", "YouTube", AppCategory.MEDIA),
            302 to SmartAppDescriptor("com.chat.app", "Chat", AppCategory.SOCIAL),
        )
        val insight = SmartConsumptionAnalyzer.analyzeSession(
            samples = samples,
            descriptors = descriptors,
            screenOffDrains = emptyMap(),
            perAppLimits = emptyMap(),
            transport = NetworkTransport.WIFI,
            blockQuicUdp443 = true,
            totalSessionDownloadBytes = 30 * mb,
            dismissedIds = emptySet(),
        )
        assertTrue(insight is SmartInsight.DominantDrainer)
        val dominant = insight as SmartInsight.DominantDrainer
        assertEquals(2f, dominant.suggestedCapMbps)
        assertTrue(dominant.sharePercent >= 80)

        // Already has custom rule -> suppressed
        val suppressed = SmartConsumptionAnalyzer.analyzeSession(
            samples = samples,
            descriptors = descriptors,
            screenOffDrains = emptyMap(),
            perAppLimits = mapOf("com.google.android.youtube" to LimitPair(250_000L, 125_000L)),
            transport = NetworkTransport.WIFI,
            blockQuicUdp443 = true,
            totalSessionDownloadBytes = 30 * mb,
            dismissedIds = emptySet(),
        )
        assertNull(suppressed)
    }

    @Test
    fun respectsDismissedInsightIdsAndFallsBackToCellularTip() {
        val samples = listOf(
            UidTrafficSample(401, 0, 0, 25 * mb, 0, isActiveNow = true),
        )
        val descriptors = mapOf(
            401 to SmartAppDescriptor("com.social.app", "Social", AppCategory.SOCIAL),
        )
        val insight = SmartConsumptionAnalyzer.analyzeSession(
            samples = samples,
            descriptors = descriptors,
            screenOffDrains = emptyMap(),
            perAppLimits = emptyMap(),
            transport = NetworkTransport.CELLULAR,
            blockQuicUdp443 = false,
            totalSessionDownloadBytes = 25 * mb,
            dismissedIds = setOf("dominant:com.social.app"),
        )
        assertTrue(insight is SmartInsight.CellularVideoSaverTip)
    }

    @Test
    fun speedTestRecommendationsMatchTransportAndLineSpeed() {
        val unlimited = SpeedLimitConfig(SpeedUnit.UNLIMITED, SpeedUnit.UNLIMITED)
        val cellularRec = SmartConsumptionAnalyzer.recommendAfterSpeedTest(
            measuredDownloadMbps = 18f,
            transport = NetworkTransport.CELLULAR,
            currentLimit = unlimited,
        )
        assertEquals(SpeedTestRecommendationKind.CELLULAR_SAVER, cellularRec?.kind)
        assertEquals(4f, cellularRec?.suggestedDlMbps)

        val wifiRec = SmartConsumptionAnalyzer.recommendAfterSpeedTest(
            measuredDownloadMbps = 42f,
            transport = NetworkTransport.WIFI,
            currentLimit = unlimited,
        )
        assertEquals(SpeedTestRecommendationKind.WIFI_BALANCE, wifiRec?.kind)
        assertEquals(8f, wifiRec?.suggestedDlMbps)

        val slowLineRec = SmartConsumptionAnalyzer.recommendAfterSpeedTest(
            measuredDownloadMbps = 1.8f,
            transport = NetworkTransport.CELLULAR,
            currentLimit = SpeedLimitConfig(125_000L, 62_500L),
        )
        assertEquals(SpeedTestRecommendationKind.SLOW_LINE_UNLIMITED, slowLineRec?.kind)
        assertEquals(0f, slowLineRec?.suggestedDlMbps)

        // Already capped at 4 Mbps on Cellular -> no redundant tip
        val alreadyOptimal = SmartConsumptionAnalyzer.recommendAfterSpeedTest(
            measuredDownloadMbps = 20f,
            transport = NetworkTransport.CELLULAR,
            currentLimit = SpeedLimitConfig(4L * SpeedUnit.BYTES_PER_MBIT, 2L * SpeedUnit.BYTES_PER_MBIT),
        )
        assertNull(alreadyOptimal)
    }
}
