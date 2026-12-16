package com.shehabgo.speedinternet.core.network

import com.shehabgo.speedinternet.core.model.UidTrafficSample

/**
 * Computes per-UID live bandwidth rates and preserves cumulative session download/upload totals
 * for every app observed during the active VPN session.
 *
 * Keeps recently active apps marked [UidTrafficSample.isActiveNow] for [holdWindowMs] to prevent
 * flicker between network bursts, while preserving all session apps for Session/Download/Upload lenses.
 */
internal class UidTrafficTracker(
    private val excludedUid: Int,
    private val holdWindowMs: Long = DEFAULT_HOLD_WINDOW_MS,
) {
    private data class UidState(
        var prevRx: Long = 0L,
        var prevTx: Long = 0L,
        var lastActiveMs: Long = 0L,
    )

    private val states = HashMap<Int, UidState>()

    fun rebaseline(rawTriples: LongArray, count: Int) {
        val safeCount = count.coerceAtMost(rawTriples.size / NativeVpnEngine.UID_TRAFFIC_STRIDE)
        for (i in 0 until safeCount) {
            val base = i * NativeVpnEngine.UID_TRAFFIC_STRIDE
            val uid = rawTriples[base].toInt()
            if (uid < 0 || uid == excludedUid) continue
            val rx = rawTriples[base + 1].coerceAtLeast(0L)
            val tx = rawTriples[base + 2].coerceAtLeast(0L)
            val st = states.getOrPut(uid) { UidState() }
            st.prevRx = rx
            st.prevTx = tx
        }
    }

    fun clear() {
        states.clear()
    }

    fun sample(
        rawTriples: LongArray,
        count: Int,
        elapsedSec: Double,
        nowMs: Long,
    ): List<UidTrafficSample> {
        val safeElapsed = elapsedSec.coerceAtLeast(0.05)
        val safeCount = count.coerceAtMost(rawTriples.size / NativeVpnEngine.UID_TRAFFIC_STRIDE)
        val result = ArrayList<UidTrafficSample>(safeCount)

        for (i in 0 until safeCount) {
            val base = i * NativeVpnEngine.UID_TRAFFIC_STRIDE
            val uid = rawTriples[base].toInt()
            if (uid < 0 || uid == excludedUid) continue

            val rx = rawTriples[base + 1].coerceAtLeast(0L)
            val tx = rawTriples[base + 2].coerceAtLeast(0L)
            val total = rx + tx
            if (total <= 0L) continue

            val existing = states[uid]
            val rxDelta: Long
            val txDelta: Long
            val st: UidState
            if (existing == null) {
                st = UidState(prevRx = rx, prevTx = tx, lastActiveMs = nowMs)
                states[uid] = st
                rxDelta = rx
                txDelta = tx
            } else {
                st = existing
                rxDelta = (rx - st.prevRx).coerceAtLeast(0L)
                txDelta = (tx - st.prevTx).coerceAtLeast(0L)
                st.prevRx = rx
                st.prevTx = tx
                if (rxDelta > 0L || txDelta > 0L) {
                    st.lastActiveMs = nowMs
                }
            }

            val dlRate = (rxDelta / safeElapsed).toLong()
            val ulRate = (txDelta / safeElapsed).toLong()
            val withinHold = st.lastActiveMs > 0L && (nowMs - st.lastActiveMs) <= holdWindowMs
            val isActiveNow = dlRate > 0L || ulRate > 0L || withinHold

            result += UidTrafficSample(
                uid = uid,
                downloadBytesPerSec = dlRate,
                uploadBytesPerSec = ulRate,
                downloadedBytes = rx,
                uploadedBytes = tx,
                isActiveNow = isActiveNow,
            )
        }

        if (result.size > 1) {
            result.sortWith(
                compareByDescending<UidTrafficSample> { it.combinedBytesPerSec }
                    .thenByDescending { it.totalBytes }
                    .thenBy { it.uid },
            )
        }
        return result
    }

    companion object {
        const val DEFAULT_HOLD_WINDOW_MS = 4_000L
    }
}
