package com.shehabgo.speedinternet.core.network

import com.shehabgo.speedinternet.core.model.LastSessionSummary
import com.shehabgo.speedinternet.core.model.NetworkTransport
import com.shehabgo.speedinternet.core.model.SpeedHistory
import com.shehabgo.speedinternet.core.model.TrafficSnapshot
import com.shehabgo.speedinternet.core.model.UidTrafficSample
import com.shehabgo.speedinternet.core.model.VpnConnectionState
import com.shehabgo.speedinternet.core.model.VpnErrorType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicInteger

/**
 * Process-wide live state holder shared between [SpeedControlVpnService], Quick Settings Tile,
 * and UI ViewModels. Never holds Context references.
 */
object VpnStateHolder {

    private const val MAX_HISTORY_SAMPLES = 36

    private val _connectionState = MutableStateFlow<VpnConnectionState>(VpnConnectionState.Disconnected)
    val connectionState: StateFlow<VpnConnectionState> = _connectionState.asStateFlow()

    private val _trafficSnapshot = MutableStateFlow(TrafficSnapshot())
    val trafficSnapshot: StateFlow<TrafficSnapshot> = _trafficSnapshot.asStateFlow()

    private val _physicalTransport = MutableStateFlow(NetworkTransport.NONE)
    val physicalTransport: StateFlow<NetworkTransport> = _physicalTransport.asStateFlow()

    private val _lastSessionSummary = MutableStateFlow<LastSessionSummary?>(null)
    val lastSessionSummary: StateFlow<LastSessionSummary?> = _lastSessionSummary.asStateFlow()

    private val _screenOffUidDrains = MutableStateFlow<Map<Int, Long>>(emptyMap())
    val screenOffUidDrains: StateFlow<Map<Int, Long>> = _screenOffUidDrains.asStateFlow()

    private val _dataBudgetStatus = MutableStateFlow(DataBudgetStatus())
    val dataBudgetStatus: StateFlow<DataBudgetStatus> = _dataBudgetStatus.asStateFlow()

    private val uidMonitorObserverCount = AtomicInteger(0)
    private val _isUidMonitorObserved = MutableStateFlow(false)
    val isUidMonitorObserved: StateFlow<Boolean> = _isUidMonitorObserved.asStateFlow()

    @Volatile
    private var activeSessionStartMs: Long? = null

    fun acquireUidMonitorObserver() {
        if (uidMonitorObserverCount.incrementAndGet() > 0) {
            _isUidMonitorObserved.value = true
        }
    }

    fun releaseUidMonitorObserver() {
        val next = uidMonitorObserverCount.updateAndGet { current -> (current - 1).coerceAtLeast(0) }
        if (next == 0) {
            _isUidMonitorObserved.value = false
        }
    }

    fun setConnecting() {
        _connectionState.value = VpnConnectionState.Connecting
    }

    fun setConnected(
        connectedSinceEpochMs: Long,
        transport: NetworkTransport,
        downloadLimitBytesPerSec: Long,
        uploadLimitBytesPerSec: Long,
    ) {
        activeSessionStartMs = connectedSinceEpochMs
        _lastSessionSummary.value = null
        _screenOffUidDrains.value = emptyMap()
        _dataBudgetStatus.value = DataBudgetStatus()
        _connectionState.value = VpnConnectionState.Connected(
            connectedSinceEpochMs = connectedSinceEpochMs,
            networkTransport = transport,
            activeDownloadLimitBytesPerSec = downloadLimitBytesPerSec,
            activeUploadLimitBytesPerSec = uploadLimitBytesPerSec,
        )
    }

    fun updateActiveConnectedLimits(
        transport: NetworkTransport,
        downloadLimitBytesPerSec: Long,
        uploadLimitBytesPerSec: Long,
    ) {
        _connectionState.update { current ->
            if (current is VpnConnectionState.Connected) {
                current.copy(
                    networkTransport = transport,
                    activeDownloadLimitBytesPerSec = downloadLimitBytesPerSec,
                    activeUploadLimitBytesPerSec = uploadLimitBytesPerSec,
                )
            } else {
                current
            }
        }
    }

    fun setDisconnecting() {
        _connectionState.value = VpnConnectionState.Disconnecting
    }

    fun setDisconnected() {
        captureLastSessionSummary()
        _connectionState.value = VpnConnectionState.Disconnected
        _trafficSnapshot.value = TrafficSnapshot()
        _screenOffUidDrains.value = emptyMap()
        _dataBudgetStatus.value = DataBudgetStatus()
    }

    fun setError(errorType: VpnErrorType) {
        captureLastSessionSummary()
        _connectionState.value = VpnConnectionState.Error(errorType)
        _trafficSnapshot.value = TrafficSnapshot()
        _screenOffUidDrains.value = emptyMap()
        _dataBudgetStatus.value = DataBudgetStatus()
    }

    fun setDataBudgetStatus(status: DataBudgetStatus) {
        _dataBudgetStatus.value = status
    }

    fun recordScreenOffDrains(deltas: Map<Int, Long>) {
        if (deltas.isEmpty()) return
        _screenOffUidDrains.update { current ->
            val merged = LinkedHashMap<Int, Long>(current.size + deltas.size)
            merged.putAll(current)
            for ((uid, bytes) in deltas) {
                if (bytes > 0L) {
                    merged[uid] = (merged[uid] ?: 0L) + bytes
                }
            }
            merged
        }
    }

    fun dismissLastSessionSummary() {
        _lastSessionSummary.value = null
    }

    fun setPhysicalTransport(transport: NetworkTransport) {
        _physicalTransport.value = transport
    }

    fun recordStatsSample(
        downloadSpeedBytesPerSec: Long,
        uploadSpeedBytesPerSec: Long,
        totalDownloadedBytes: Long,
        totalUploadedBytes: Long,
        activeTcpSessions: Int,
        activeUdpSessions: Int,
        droppedUdpPackets: Long,
        activeUidTraffic: List<UidTrafficSample> = emptyList(),
    ) {
        _trafficSnapshot.update { prev ->
            val nextDlHistory = (prev.history.downloadSamplesBytesPerSec + downloadSpeedBytesPerSec)
                .takeLast(MAX_HISTORY_SAMPLES)
            val nextUlHistory = (prev.history.uploadSamplesBytesPerSec + uploadSpeedBytesPerSec)
                .takeLast(MAX_HISTORY_SAMPLES)

            TrafficSnapshot(
                downloadSpeedBytesPerSec = downloadSpeedBytesPerSec,
                uploadSpeedBytesPerSec = uploadSpeedBytesPerSec,
                totalDownloadedBytes = totalDownloadedBytes,
                totalUploadedBytes = totalUploadedBytes,
                activeTcpSessions = activeTcpSessions,
                activeUdpSessions = activeUdpSessions,
                droppedUdpPackets = droppedUdpPackets,
                history = SpeedHistory(
                    downloadSamplesBytesPerSec = nextDlHistory,
                    uploadSamplesBytesPerSec = nextUlHistory,
                ),
                activeUidTraffic = activeUidTraffic,
            )
        }
    }

    private fun captureLastSessionSummary() {
        val startedAt = activeSessionStartMs ?: return
        activeSessionStartMs = null
        val snapshot = _trafficSnapshot.value
        val nowMs = System.currentTimeMillis()
        val durationMs = (nowMs - startedAt).coerceAtLeast(0L)
        if (durationMs >= 1_000L || snapshot.totalDownloadedBytes > 0L || snapshot.totalUploadedBytes > 0L) {
            _lastSessionSummary.value = LastSessionSummary(
                durationMs = durationMs,
                totalDownloadedBytes = snapshot.totalDownloadedBytes,
                totalUploadedBytes = snapshot.totalUploadedBytes,
                endedAtEpochMs = nowMs,
            )
        }
    }
}
