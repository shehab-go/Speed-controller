package com.shehabgo.speedinternet.core.network

import androidx.annotation.Keep
import com.shehabgo.speedinternet.core.model.PerAppLimitOverride
import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlin.concurrent.withLock

@Keep
interface NativeVpnCallback {
    @Keep
    fun protectSocket(fd: Int): Boolean

    @Keep
    fun resolveConnectionUid(
        protocol: Int,
        srcIp: String,
        srcPort: Int,
        dstIp: String,
        dstPort: Int,
    ): Int
}

@Keep
class NativeVpnEngine(callback: NativeVpnCallback) {

    private val rwLock = ReentrantReadWriteLock()

    private var handle: Long = nativeCreate(callback)
    private var isRunning: Boolean = false
    private var destroyRequested: Boolean = false

    fun updateLimits(
        globalDownloadBps: Long,
        globalUploadBps: Long,
        blockQuicUdp443: Boolean,
        perAppOverrides: List<PerAppLimitOverride>,
    ) {
        val uids: IntArray?
        val dls: LongArray?
        val uls: LongArray?

        if (perAppOverrides.isEmpty()) {
            uids = null
            dls = null
            uls = null
        } else {
            uids = IntArray(perAppOverrides.size) { perAppOverrides[it].uid }
            dls = LongArray(perAppOverrides.size) { perAppOverrides[it].downloadBytesPerSec }
            uls = LongArray(perAppOverrides.size) { perAppOverrides[it].uploadBytesPerSec }
        }

        rwLock.readLock().withLock {
            val currentHandle = handle
            if (currentHandle == 0L || destroyRequested) return
            nativeUpdateLimits(
                handle = currentHandle,
                globalDlBps = globalDownloadBps,
                globalUlBps = globalUploadBps,
                blockQuicUdp443 = blockQuicUdp443,
                perAppUids = uids,
                perAppDlBps = dls,
                perAppUlBps = uls,
            )
        }
    }

    fun run(tunFd: Int, mtu: Int): Int {
        val currentHandle = rwLock.writeLock().withLock {
            if (handle == 0L || destroyRequested || isRunning) {
                return -1
            }
            isRunning = true
            handle
        }

        return try {
            nativeRun(currentHandle, tunFd, mtu)
        } finally {
            rwLock.writeLock().withLock {
                isRunning = false
                if (destroyRequested && handle != 0L) {
                    val handleToDestroy = handle
                    handle = 0L
                    nativeDestroy(handleToDestroy)
                }
            }
        }
    }

    fun stop() {
        rwLock.readLock().withLock {
            val currentHandle = handle
            if (currentHandle != 0L) {
                nativeStop(currentHandle)
            }
        }
    }

    /**
     * Immediately aborts stale TCP/UDP upstream sockets and clears the UID cache without tearing
     * down the TUN interface (used during seamless Wi-Fi <-> Mobile Data or same-DNS handoffs).
     */
    fun resetConnections() {
        rwLock.readLock().withLock {
            val currentHandle = handle
            if (currentHandle != 0L && !destroyRequested) {
                nativeResetConnections(currentHandle)
            }
        }
    }

    fun readStats(outStats: LongArray): Boolean {
        if (outStats.size < STATS_ARRAY_SIZE) return false
        return rwLock.readLock().withLock {
            val currentHandle = handle
            if (currentHandle == 0L || destroyRequested) {
                false
            } else {
                nativeGetStats(currentHandle, outStats)
                true
            }
        }
    }

    fun setSessionUidTrackingEnabled(enabled: Boolean) {
        rwLock.readLock().withLock {
            val currentHandle = handle
            if (currentHandle == 0L || destroyRequested) return
            nativeSetSessionUidTrackingEnabled(currentHandle, enabled)
        }
    }

    fun setUidMonitoringEnabled(enabled: Boolean) {
        rwLock.readLock().withLock {
            val currentHandle = handle
            if (currentHandle == 0L || destroyRequested) return
            nativeSetUidMonitoringEnabled(currentHandle, enabled)
        }
    }

    fun readUidTrafficStats(outTriples: LongArray): Int {
        if (outTriples.size < 3) return 0
        return rwLock.readLock().withLock {
            val currentHandle = handle
            if (currentHandle == 0L || destroyRequested) {
                0
            } else {
                nativeGetUidTrafficStats(currentHandle, outTriples)
            }
        }
    }

    /**
     * Marks this engine for destruction and releases native resources safely.
     * If [run] is still active on the engine thread, signals stop immediately and
     * defers [nativeDestroy] to [run]'s finally block so Use-After-Free cannot occur.
     */
    fun destroy() {
        rwLock.writeLock().withLock {
            val currentHandle = handle
            if (currentHandle == 0L) return
            destroyRequested = true
            if (isRunning) {
                nativeStop(currentHandle)
            } else {
                handle = 0L
                nativeDestroy(currentHandle)
            }
        }
    }

    private external fun nativeCreate(callback: NativeVpnCallback): Long

    private external fun nativeUpdateLimits(
        handle: Long,
        globalDlBps: Long,
        globalUlBps: Long,
        blockQuicUdp443: Boolean,
        perAppUids: IntArray?,
        perAppDlBps: LongArray?,
        perAppUlBps: LongArray?,
    )

    private external fun nativeRun(handle: Long, tunFd: Int, mtu: Int): Int

    private external fun nativeStop(handle: Long)

    private external fun nativeResetConnections(handle: Long)

    private external fun nativeGetStats(handle: Long, outStats: LongArray)

    private external fun nativeSetSessionUidTrackingEnabled(handle: Long, enabled: Boolean)

    private external fun nativeSetUidMonitoringEnabled(handle: Long, enabled: Boolean)

    private external fun nativeGetUidTrafficStats(handle: Long, outTriples: LongArray): Int

    private external fun nativeDestroy(handle: Long)

    companion object {
        const val STATS_ARRAY_SIZE = 5
        const val MAX_UID_TRAFFIC_ENTRIES = 64
        const val UID_TRAFFIC_STRIDE = 3

        init {
            System.loadLibrary("speedvpn")
        }
    }
}
