package com.shehabgo.speedinternet.core.network

import com.shehabgo.speedinternet.core.data.ResolvedUidApp
import com.shehabgo.speedinternet.core.model.LimitPair
import com.shehabgo.speedinternet.core.model.SpeedFormatter
import com.shehabgo.speedinternet.core.model.SpeedUnit
import com.shehabgo.speedinternet.feature.dashboard.ActiveAppsFilter
import com.shehabgo.speedinternet.feature.dashboard.buildActiveAppTrafficItems
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UidTrafficTrackerTest {

    @Test
    fun sortsActiveUidsDescendingAndExcludesOwnUid() {
        val tracker = UidTrafficTracker(excludedUid = 10999, holdWindowMs = 4_000L)
        val triples = longArrayOf(
            10001L, 100_000L, 10_000L,   // 110 KB/s
            10999L, 9_000_000L, 50_000L, // excluded (own app)
            10002L, 500_000L, 50_000L,   // 550 KB/s (highest)
            10003L, 20_000L, 5_000L,     // 25 KB/s (lowest)
        )

        val result = tracker.sample(
            rawTriples = triples,
            count = 4,
            elapsedSec = 1.0,
            nowMs = 10_000L,
        )

        assertEquals(listOf(10002, 10001, 10003), result.map { it.uid })
        assertEquals(550_000L, result[0].combinedBytesPerSec)
        assertEquals(110_000L, result[1].combinedBytesPerSec)
        assertEquals(25_000L, result[2].combinedBytesPerSec)
        assertTrue(result.all { it.isActiveNow })
    }

    @Test
    fun holdWindowMarksIdleAfterExpiryWhilePreservingSessionTotals() {
        val tracker = UidTrafficTracker(excludedUid = 10999, holdWindowMs = 4_000L)
        val burst = longArrayOf(10010L, 200_000L, 50_000L)

        val t0 = tracker.sample(burst, count = 1, elapsedSec = 1.0, nowMs = 1_000L)
        assertEquals(1, t0.size)
        assertTrue(t0[0].isActiveNow)
        assertEquals(200_000L, t0[0].downloadBytesPerSec)

        // 2 seconds later with zero new bytes: still active inside 4s hold window
        val t2 = tracker.sample(burst, count = 1, elapsedSec = 1.0, nowMs = 3_000L)
        assertEquals(1, t2.size)
        assertTrue(t2[0].isActiveNow)
        assertEquals(0L, t2[0].downloadBytesPerSec)
        assertEquals(250_000L, t2[0].totalBytes)

        // 5 seconds after last burst: isActiveNow becomes false (hidden in LIVE),
        // but session totals remain intact for SESSION / DOWNLOAD / UPLOAD filters!
        val t5 = tracker.sample(burst, count = 1, elapsedSec = 1.0, nowMs = 6_000L)
        assertEquals(1, t5.size)
        assertFalse(t5[0].isActiveNow)
        assertEquals(200_000L, t5[0].downloadedBytes)
        assertEquals(50_000L, t5[0].uploadedBytes)
    }

    @Test
    fun allFourFilterLensesSortAndComputePercentagesAccurately() {
        val tracker = UidTrafficTracker(excludedUid = 10999, holdWindowMs = 4_000L)
        val resolved = mapOf(
            10001 to ResolvedUidApp(10001, "com.youtube", "YouTube", isSystemApp = false),
            10002 to ResolvedUidApp(10002, "com.photos", "Photos", isSystemApp = false),
            10003 to ResolvedUidApp(10003, "com.chrome", "Chrome", isSystemApp = false),
        )
        val limits = mapOf(
            "com.youtube" to LimitPair(SpeedUnit.UNLIMITED, SpeedUnit.UNLIMITED),
            "com.chrome" to LimitPair(250_000L, 125_000L),
        )

        // Tick 1 (t=1s): YouTube downloads 800KB, Photos uploads 300KB, Chrome downloads 100KB
        tracker.sample(
            longArrayOf(
                10001L, 800_000L, 0L,
                10002L, 0L, 300_000L,
                10003L, 100_000L, 0L,
            ),
            count = 3,
            elapsedSec = 1.0,
            nowMs = 1_000L,
        )
        // Tick 2 (t=7s, >4s later): only Chrome is actively downloading 50KB now
        val samples = tracker.sample(
            longArrayOf(
                10001L, 800_000L, 0L,
                10002L, 0L, 300_000L,
                10003L, 150_000L, 0L,
            ),
            count = 3,
            elapsedSec = 1.0,
            nowMs = 7_000L,
        )

        // 1. LIVE: only Chrome is active now
        val live = buildActiveAppTrafficItems(samples, resolved, limits, ActiveAppsFilter.LIVE)
        assertEquals(listOf("Chrome"), live.map { it.displayName })
        assertTrue(live[0].hasCustomCap)

        // 2. SESSION: sorted by total bytes (YouTube 800KB > Photos 300KB > Chrome 150KB)
        val session = buildActiveAppTrafficItems(samples, resolved, limits, ActiveAppsFilter.SESSION)
        assertEquals(listOf("YouTube", "Photos", "Chrome"), session.map { it.displayName })
        assertEquals(64, session[0].sharePercent) // 800 / 1250 = 64%
        assertEquals(24, session[1].sharePercent) // 300 / 1250 = 24%
        assertEquals(12, session[2].sharePercent) // 150 / 1250 = 12%
        assertTrue(session[0].isUnlimitedOverride)

        // 3. DOWNLOAD: only YouTube (800KB) and Chrome (150KB), Photos excluded (0 DL)
        val dl = buildActiveAppTrafficItems(samples, resolved, limits, ActiveAppsFilter.DOWNLOAD)
        assertEquals(listOf("YouTube", "Chrome"), dl.map { it.displayName })
        assertEquals(1.0f, dl[0].relativeShare, 0.001f)

        // 4. UPLOAD: only Photos (300KB)
        val ul = buildActiveAppTrafficItems(samples, resolved, limits, ActiveAppsFilter.UPLOAD)
        assertEquals(listOf("Photos"), ul.map { it.displayName })
        assertEquals(100, ul[0].sharePercent)
    }

    @Test
    fun formatLiveSpeedNeverShowsZeroKbpsForSubOneKbpsTraffic() {
        assertEquals("0.0 Mbps", SpeedFormatter.formatLiveSpeed(0L))
        assertEquals("0.4 Kbps", SpeedFormatter.formatLiveSpeed(50L))
        assertEquals("12 Kbps", SpeedFormatter.formatLiveSpeed(1_500L))
        assertEquals("2.00 Mbps", SpeedFormatter.formatLiveSpeed(250_000L))
    }
}
