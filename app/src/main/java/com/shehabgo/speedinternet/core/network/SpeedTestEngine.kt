package com.shehabgo.speedinternet.core.network

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import javax.net.ssl.HttpsURLConnection
import kotlin.math.min
import kotlin.math.roundToInt

enum class SpeedTestPhase {
    IDLE,
    PINGING,
    DOWNLOADING,
    UPLOADING,
    COMPLETED,
    ERROR,
}

enum class SpeedTestError {
    NO_INTERNET,
    TIMEOUT,
    SERVER_UNREACHABLE,
}

@Immutable
data class SpeedTestState(
    val phase: SpeedTestPhase = SpeedTestPhase.IDLE,
    val liveGaugeMbps: Float = 0f,
    val downloadMbps: Float = 0f,
    val uploadMbps: Float = 0f,
    val pingMs: Int? = null,
    val progress: Float = 0f,
    val measuredViaVpn: Boolean = false,
    val error: SpeedTestError? = null,
) {
    val isRunning: Boolean
        get() = phase == SpeedTestPhase.PINGING ||
            phase == SpeedTestPhase.DOWNLOADING ||
            phase == SpeedTestPhase.UPLOADING
}

/**
 * Lightweight, data-friendly HTTPS speed test engine (Ping -> Download -> Upload).
 *
 * Uses adaptive chunk sizing with strict data ceilings (<= 8 MB download, <= 2.5 MB upload)
 * so mobile data-saver users never burn their quota while still getting accurate readings
 * from 300 Kbps up to 100+ Mbps.
 */
class SpeedTestEngine(
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    fun runTest(measuredViaVpn: Boolean): Flow<SpeedTestState> = flow {
        emit(
            SpeedTestState(
                phase = SpeedTestPhase.PINGING,
                progress = 0.05f,
                measuredViaVpn = measuredViaVpn,
            ),
        )

        try {
            // 1. Ping phase (3 lightweight 0-byte HTTPS requests; min RTT of warm requests)
            val pingMs = measurePingMs()
            emit(
                SpeedTestState(
                    phase = SpeedTestPhase.DOWNLOADING,
                    pingMs = pingMs,
                    progress = 0.15f,
                    measuredViaVpn = measuredViaVpn,
                ),
            )

            // 2. Adaptive Download phase (<= 5.5s, <= 8 MB)
            var finalDlMbps = 0f
            measureDownload(
                onSample = { liveMbps, phaseProgress ->
                    finalDlMbps = liveMbps
                    emit(
                        SpeedTestState(
                            phase = SpeedTestPhase.DOWNLOADING,
                            liveGaugeMbps = liveMbps,
                            downloadMbps = liveMbps,
                            pingMs = pingMs,
                            progress = 0.15f + phaseProgress * 0.45f,
                            measuredViaVpn = measuredViaVpn,
                        ),
                    )
                },
            ).also { accurateFinalDl ->
                if (accurateFinalDl > 0f) finalDlMbps = accurateFinalDl
            }

            emit(
                SpeedTestState(
                    phase = SpeedTestPhase.UPLOADING,
                    liveGaugeMbps = 0f,
                    downloadMbps = finalDlMbps,
                    pingMs = pingMs,
                    progress = 0.62f,
                    measuredViaVpn = measuredViaVpn,
                ),
            )

            // 3. Adaptive Upload phase (<= 4.2s, <= 2.5 MB; timed through HTTP 200 ACK to avoid send-buffer spikes)
            var finalUlMbps = 0f
            measureUpload(
                estimatedDlMbps = finalDlMbps,
                onSample = { liveMbps, phaseProgress ->
                    finalUlMbps = liveMbps
                    emit(
                        SpeedTestState(
                            phase = SpeedTestPhase.UPLOADING,
                            liveGaugeMbps = liveMbps,
                            downloadMbps = finalDlMbps,
                            uploadMbps = liveMbps,
                            pingMs = pingMs,
                            progress = 0.62f + phaseProgress * 0.36f,
                            measuredViaVpn = measuredViaVpn,
                        ),
                    )
                },
            ).also { accurateFinalUl ->
                if (accurateFinalUl > 0f) finalUlMbps = accurateFinalUl
            }

            emit(
                SpeedTestState(
                    phase = SpeedTestPhase.COMPLETED,
                    liveGaugeMbps = finalDlMbps,
                    downloadMbps = finalDlMbps,
                    uploadMbps = finalUlMbps,
                    pingMs = pingMs,
                    progress = 1f,
                    measuredViaVpn = measuredViaVpn,
                ),
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: UnknownHostException) {
            emitError(SpeedTestError.NO_INTERNET, measuredViaVpn)
        } catch (e: ConnectException) {
            emitError(SpeedTestError.NO_INTERNET, measuredViaVpn)
        } catch (e: SocketTimeoutException) {
            emitError(SpeedTestError.TIMEOUT, measuredViaVpn)
        } catch (_: IOException) {
            emitError(SpeedTestError.SERVER_UNREACHABLE, measuredViaVpn)
        }
    }.flowOn(ioDispatcher)

    private suspend fun kotlinx.coroutines.flow.FlowCollector<SpeedTestState>.emitError(
        error: SpeedTestError,
        measuredViaVpn: Boolean,
    ) {
        emit(
            SpeedTestState(
                phase = SpeedTestPhase.ERROR,
                measuredViaVpn = measuredViaVpn,
                error = error,
            ),
        )
    }

    private suspend fun measurePingMs(): Int {
        val samples = mutableListOf<Long>()
        repeat(PING_PROBES) { attempt ->
            currentCoroutineContext().ensureActive()
            var conn: HttpsURLConnection? = null
            try {
                val url = URL("$DOWNLOAD_ENDPOINT?bytes=0&r=${System.nanoTime()}")
                conn = (url.openConnection() as HttpsURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    useCaches = false
                    setRequestProperty("Cache-Control", "no-store")
                    setRequestProperty("User-Agent", USER_AGENT)
                }
                val startNs = System.nanoTime()
                val code = conn.responseCode
                conn.inputStream.use { stream ->
                    while (stream.read() != -1) {
                        // Drain 0-byte body cleanly so connection can be reused
                    }
                }
                val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
                if (code in 200..399) {
                    // Skip cold TLS handshake on attempt 0 if we get subsequent samples
                    if (attempt > 0 || samples.isEmpty()) {
                        samples += elapsedMs
                    }
                }
            } finally {
                conn?.disconnect()
            }
        }
        val best = if (samples.size >= 2) {
            samples.drop(1).minOrNull() ?: samples.minOrNull()
        } else {
            samples.minOrNull()
        } ?: throw IOException("No ping response received")
        return best.toInt().coerceIn(1, 9_999)
    }

    private suspend fun measureDownload(
        onSample: suspend (liveMbps: Float, phaseProgress: Float) -> Unit,
    ): Float {
        var totalBytes = 0L
        var steadyBytes = 0L
        var firstByteNs = 0L
        var steadyStartNs = 0L
        var smoothedMbps = 0f
        var lastEmitNs = 0L
        var windowBytes = 0L
        var windowStartNs = 0L
        val buffer = ByteArray(IO_BUFFER_BYTES)

        // Single streaming HTTPS request eliminates repeated TLS handshakes from throughput math.
        // We stop cleanly at MAX_DOWNLOAD_DURATION_NS (5.5s) or MAX_DOWNLOAD_BYTES (8 MB).
        var conn: HttpsURLConnection? = null
        try {
            val url = URL("$DOWNLOAD_ENDPOINT?bytes=$MAX_DOWNLOAD_BYTES&r=${System.nanoTime()}")
            conn = (url.openConnection() as HttpsURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                useCaches = false
                setRequestProperty("Cache-Control", "no-store")
                setRequestProperty("Accept-Encoding", "identity")
                setRequestProperty("User-Agent", USER_AGENT)
            }
            if (conn.responseCode !in 200..299) {
                throw IOException("Download endpoint returned HTTP ${conn.responseCode}")
            }

            conn.inputStream.use { input ->
                while (totalBytes < MAX_DOWNLOAD_BYTES) {
                    currentCoroutineContext().ensureActive()
                    val read = input.read(buffer)
                    if (read <= 0) break

                    val nowNs = System.nanoTime()
                    if (firstByteNs == 0L) {
                        firstByteNs = nowNs
                        windowStartNs = nowNs
                        lastEmitNs = nowNs
                    }
                    totalBytes += read
                    windowBytes += read

                    val transferElapsedNs = nowNs - firstByteNs
                    if (steadyStartNs == 0L && transferElapsedNs >= WARMUP_NS) {
                        steadyStartNs = nowNs
                        steadyBytes = 0L
                    } else if (steadyStartNs > 0L) {
                        steadyBytes += read
                    }

                    if (nowNs - lastEmitNs >= EMIT_INTERVAL_NS) {
                        val windowMbps = computeMbps(windowBytes, nowNs - windowStartNs)
                        smoothedMbps = smoothRateMbps(smoothedMbps, windowMbps)
                        val timeFrac = (transferElapsedNs.toFloat() / MAX_DOWNLOAD_DURATION_NS.toFloat())
                        val bytesFrac = (totalBytes.toFloat() / MAX_DOWNLOAD_BYTES.toFloat())
                        onSample(smoothedMbps, maxOf(timeFrac, bytesFrac).coerceIn(0f, 1f))
                        lastEmitNs = nowNs
                        windowBytes = 0L
                        windowStartNs = nowNs
                    }

                    if (transferElapsedNs >= MAX_DOWNLOAD_DURATION_NS || totalBytes >= MAX_DOWNLOAD_BYTES) {
                        break
                    }
                }
            }
        } finally {
            conn?.disconnect()
        }

        if (firstByteNs == 0L || totalBytes <= 0L) return smoothedMbps
        val endNs = System.nanoTime()
        val totalElapsedNs = (endNs - firstByteNs).coerceAtLeast(1L)
        val steadyElapsedNs = if (steadyStartNs > 0L) (endNs - steadyStartNs) else 0L
        return if (steadyBytes >= 32 * 1024L && steadyElapsedNs >= 700_000_000L) {
            computeMbps(steadyBytes, steadyElapsedNs)
        } else {
            computeMbps(totalBytes, totalElapsedNs)
        }
    }

    private suspend fun measureUpload(
        estimatedDlMbps: Float,
        onSample: suspend (liveMbps: Float, phaseProgress: Float) -> Unit,
    ): Float {
        val phaseStartNs = System.nanoTime()
        var totalAckedBytes = 0L
        var totalUploadActiveNs = 0L
        var smoothedMbps = 0f
        var chunkBytes = initialUploadChunkBytes(estimatedDlMbps)
        val payloadSlice = ByteArray(IO_BUFFER_BYTES) { idx -> (idx * 31 and 0xFF).toByte() }

        while (totalAckedBytes < MAX_UPLOAD_BYTES) {
            currentCoroutineContext().ensureActive()
            val elapsedPhaseNs = System.nanoTime() - phaseStartNs
            if (elapsedPhaseNs >= MAX_UPLOAD_DURATION_NS && totalAckedBytes > 0L) break

            val remainingBudget = (MAX_UPLOAD_BYTES - totalAckedBytes).toInt()
            val sendBytes = min(chunkBytes, remainingBudget).coerceAtLeast(32 * 1024)

            var conn: HttpsURLConnection? = null
            try {
                val url = URL("$UPLOAD_ENDPOINT?r=${System.nanoTime()}")
                conn = (url.openConnection() as HttpsURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = UPLOAD_READ_TIMEOUT_MS
                    useCaches = false
                    setFixedLengthStreamingMode(sendBytes)
                    setRequestProperty("Content-Type", "application/octet-stream")
                    setRequestProperty("Cache-Control", "no-store")
                    setRequestProperty("User-Agent", USER_AGENT)
                }

                // Complete TCP/TLS handshake before starting the upload throughput stopwatch
                conn.connect()
                val outStream = conn.outputStream
                val chunkStartNs = System.nanoTime()
                var sentInChunk = 0
                outStream.use { out ->
                    while (sentInChunk < sendBytes) {
                        currentCoroutineContext().ensureActive()
                        val toWrite = min(payloadSlice.size, sendBytes - sentInChunk)
                        out.write(payloadSlice, 0, toWrite)
                        sentInChunk += toWrite
                    }
                    out.flush()
                }

                // Wait for HTTP 200 ACK so kernel send-buffer latency cannot inflate upload speed
                val code = conn.responseCode
                runCatching { conn.inputStream.use { it.readBytes() } }
                val chunkElapsedNs = (System.nanoTime() - chunkStartNs).coerceAtLeast(1L)

                if (code in 200..299) {
                    totalAckedBytes += sendBytes
                    totalUploadActiveNs += chunkElapsedNs
                    val chunkMbps = computeMbps(sendBytes.toLong(), chunkElapsedNs)
                    smoothedMbps = smoothRateMbps(smoothedMbps, chunkMbps, alpha = 0.55f)

                    val nowPhaseNs = System.nanoTime() - phaseStartNs
                    val timeFrac = (nowPhaseNs.toFloat() / MAX_UPLOAD_DURATION_NS.toFloat())
                    val bytesFrac = (totalAckedBytes.toFloat() / MAX_UPLOAD_BYTES.toFloat())
                    onSample(smoothedMbps, maxOf(timeFrac, bytesFrac).coerceIn(0f, 1f))

                    chunkBytes = nextAdaptiveUploadChunkBytes(chunkBytes, chunkMbps)
                } else {
                    throw IOException("Upload endpoint returned HTTP $code")
                }
            } finally {
                conn?.disconnect()
            }
        }

        return if (totalAckedBytes > 0L && totalUploadActiveNs > 0L) {
            computeMbps(totalAckedBytes, totalUploadActiveNs)
        } else {
            smoothedMbps
        }
    }

    companion object {
        private const val DOWNLOAD_ENDPOINT = "https://speed.cloudflare.com/__down"
        private const val UPLOAD_ENDPOINT = "https://speed.cloudflare.com/__up"
        private const val USER_AGENT = "SpeedControlVPN/1.2.1 (Android)"

        private const val PING_PROBES = 3
        private const val CONNECT_TIMEOUT_MS = 6_000
        private const val READ_TIMEOUT_MS = 7_000
        private const val UPLOAD_READ_TIMEOUT_MS = 10_000
        private const val IO_BUFFER_BYTES = 16 * 1024

        internal const val INITIAL_DL_CHUNK_BYTES = 128 * 1024
        internal const val MAX_DOWNLOAD_BYTES = 8L * 1024L * 1024L // 8 MB ceiling
        internal const val MAX_UPLOAD_BYTES = 2_560L * 1024L // 2.5 MB ceiling
        private const val MIN_VALID_BYTES = 32L * 1024L

        private const val MAX_DOWNLOAD_DURATION_NS = 5_500_000_000L
        private const val MAX_UPLOAD_DURATION_NS = 4_200_000_000L
        private const val WARMUP_NS = 350_000_000L
        private const val EMIT_INTERVAL_NS = 140_000_000L

        internal fun computeMbps(bytes: Long, elapsedNs: Long): Float {
            if (bytes <= 0L || elapsedNs <= 0L) return 0f
            val seconds = elapsedNs.toDouble() / 1_000_000_000.0
            val bitsPerSec = (bytes.toDouble() * 8.0) / seconds
            return (bitsPerSec / 1_000_000.0).toFloat().coerceAtLeast(0f)
        }

        internal fun smoothRateMbps(
            previousMbps: Float,
            sampleMbps: Float,
            alpha: Float = 0.35f,
        ): Float {
            if (previousMbps <= 0f) return sampleMbps.coerceAtLeast(0f)
            return ((1f - alpha) * previousMbps + alpha * sampleMbps).coerceAtLeast(0f)
        }

        internal fun nextAdaptiveDownloadChunkBytes(
            currentChunkBytes: Int,
            measuredMbps: Float,
        ): Int = when {
            measuredMbps < 1.2f -> 128 * 1024
            measuredMbps < 5f -> maxOf(currentChunkBytes, 512 * 1024).coerceAtMost(1024 * 1024)
            measuredMbps < 15f -> maxOf(currentChunkBytes, 1024 * 1024).coerceAtMost(2 * 1024 * 1024)
            else -> maxOf(currentChunkBytes, 2 * 1024 * 1024).coerceAtMost(4 * 1024 * 1024)
        }

        internal fun initialUploadChunkBytes(estimatedDlMbps: Float): Int = when {
            estimatedDlMbps in 0.01f..1.2f -> 48 * 1024
            estimatedDlMbps < 5f -> 128 * 1024
            else -> 256 * 1024
        }

        internal fun nextAdaptiveUploadChunkBytes(
            currentChunkBytes: Int,
            measuredMbps: Float,
        ): Int = when {
            measuredMbps < 1f -> 48 * 1024
            measuredMbps < 4f -> maxOf(currentChunkBytes, 192 * 1024).coerceAtMost(384 * 1024)
            else -> maxOf(currentChunkBytes, 512 * 1024).coerceAtMost(1024 * 1024)
        }

        internal fun formatSpeedDisplay(mbps: Float): Pair<String, String> = when {
            mbps < 0.0005f -> "0.00" to "Mbps"
            mbps < 0.95f -> (mbps * 1_000f).roundToInt().toString() to "Kbps"
            else -> String.format(java.util.Locale.US, "%.2f", mbps) to "Mbps"
        }
    }
}
