package com.shehabgo.speedinternet.core.network

import androidx.compose.runtime.Immutable
import com.shehabgo.speedinternet.core.model.AppCategory
import com.shehabgo.speedinternet.core.model.LimitPair
import com.shehabgo.speedinternet.core.model.NetworkTransport
import com.shehabgo.speedinternet.core.model.SpeedLimitConfig
import com.shehabgo.speedinternet.core.model.SpeedUnit
import com.shehabgo.speedinternet.core.model.UidTrafficSample

@Immutable
data class SmartAppDescriptor(
    val packageName: String?,
    val displayName: String,
    val category: AppCategory = AppCategory.TOOLS,
)

@Immutable
sealed interface SmartInsight {
    val id: String

    @Immutable
    data class ScreenOffDrain(
        val uid: Int,
        val packageName: String,
        val appName: String,
        val drainedBytes: Long,
        val suggestedCapMbps: Float?,
    ) : SmartInsight {
        override val id: String = "screen_off:$packageName"
    }

    @Immutable
    data class DominantDrainer(
        val uid: Int,
        val packageName: String,
        val appName: String,
        val sessionBytes: Long,
        val sharePercent: Int,
        val suggestedCapMbps: Float,
    ) : SmartInsight {
        override val id: String = "dominant:$packageName"
    }

    @Immutable
    data class UploadSpike(
        val uid: Int,
        val packageName: String,
        val appName: String,
        val uploadedBytes: Long,
        val suggestedCapMbps: Float?,
    ) : SmartInsight {
        override val id: String = "upload:$packageName"
    }

    @Immutable
    data class CellularVideoSaverTip(
        val sessionDownloadBytes: Long,
    ) : SmartInsight {
        override val id: String = "cellular_video_saver"
    }

    @Immutable
    data class AnomalySpike(
        val packageName: String,
        val appName: String,
        val todayBytes: Long,
        val multiplierRounded: Int,
        val suggestedCapMbps: Float?,
    ) : SmartInsight {
        override val id: String = "anomaly:$packageName"
    }
}

enum class SpeedTestRecommendationKind {
    CELLULAR_SAVER,
    WIFI_BALANCE,
    SLOW_LINE_UNLIMITED,
}

@Immutable
data class SmartSpeedTestRecommendation(
    val kind: SpeedTestRecommendationKind,
    val measuredMbps: Float,
    val suggestedDlMbps: Float,
    val suggestedUlMbps: Float,
)

/**
 * 100% on-device, deterministic statistical analyzer for detecting abnormal or hidden
 * data consumption and recommending actionable one-tap speed rules with zero cloud calls.
 */
object SmartConsumptionAnalyzer {
    const val MIN_SCREEN_OFF_DRAIN_BYTES = 10L * 1024L * 1024L   // 10 MB while screen was off
    const val MIN_DOMINANT_BYTES = 15L * 1024L * 1024L           // 15 MB in current session
    const val MIN_DOMINANT_SHARE_PERCENT = 55                    // >= 55% of session traffic
    const val MIN_UPLOAD_SPIKE_BYTES = 15L * 1024L * 1024L       // 15 MB uploaded
    const val MIN_UPLOAD_SHARE_PERCENT = 60                      // >= 60% of app traffic is upload
    const val MIN_CELLULAR_TIP_BYTES = 20L * 1024L * 1024L       // 20 MB downloaded on Cellular

    fun suggestedCapMbpsFor(category: AppCategory): Float = when (category) {
        AppCategory.MEDIA -> 2f
        AppCategory.SOCIAL -> 1f
        AppCategory.GAMES -> 4f
        AppCategory.TOOLS,
        AppCategory.SYSTEM,
        AppCategory.ALL,
        -> 1f
    }

    /**
     * Ensures an insight never suggests a per-app cap faster than or equal to the user's active
     * global limit (which would actually speed the app up instead of throttling it).
     * Returns null when the global limit is already at minimum (<= 300 Kbps) or blocked.
     */
    fun resolveStricterCapMbps(
        desiredCapMbps: Float,
        globalLimit: SpeedLimitConfig,
    ): Float? {
        if (globalLimit.isBlocked) return null
        if (globalLimit.downloadBytesPerSec <= SpeedUnit.UNLIMITED) return desiredCapMbps
        val globalDlMbps = globalLimit.downloadBytesPerSec / 125_000f
        if (desiredCapMbps < globalDlMbps - 0.05f) return desiredCapMbps
        return if (globalDlMbps > 0.35f) 0.3f else null
    }

    fun analyzeSession(
        samples: List<UidTrafficSample>,
        descriptors: Map<Int, SmartAppDescriptor>,
        screenOffDrains: Map<Int, Long>,
        perAppLimits: Map<String, LimitPair>,
        transport: NetworkTransport,
        blockQuicUdp443: Boolean,
        totalSessionDownloadBytes: Long,
        dismissedIds: Set<String>,
        globalLimit: SpeedLimitConfig = SpeedLimitConfig(),
    ): SmartInsight? {
        if (globalLimit.isBlocked) return null

        // 1. Highest priority: Silent screen-off background drain
        if (screenOffDrains.isNotEmpty()) {
            val topScreenOff = screenOffDrains.entries
                .asSequence()
                .filter { it.value >= MIN_SCREEN_OFF_DRAIN_BYTES }
                .sortedByDescending { it.value }
                .mapNotNull { (uid, drainedBytes) ->
                    val desc = descriptors[uid] ?: return@mapNotNull null
                    val pkg = desc.packageName ?: return@mapNotNull null
                    if (pkg in perAppLimits) return@mapNotNull null
                    val insight = SmartInsight.ScreenOffDrain(
                        uid = uid,
                        packageName = pkg,
                        appName = desc.displayName.ifBlank { pkg },
                        drainedBytes = drainedBytes,
                        suggestedCapMbps = resolveStricterCapMbps(1f, globalLimit),
                    )
                    if (insight.id in dismissedIds) null else insight
                }
                .firstOrNull()
            if (topScreenOff != null) return topScreenOff
        }

        // 2. Upload spike (e.g., silent cloud photo backup or heavy background upload)
        val topUploadSpike = samples
            .asSequence()
            .filter { it.uploadedBytes >= MIN_UPLOAD_SPIKE_BYTES && it.totalBytes > 0L }
            .filter { ((it.uploadedBytes * 100L) / it.totalBytes) >= MIN_UPLOAD_SHARE_PERCENT }
            .sortedByDescending { it.uploadedBytes }
            .mapNotNull { sample ->
                val desc = descriptors[sample.uid] ?: return@mapNotNull null
                val pkg = desc.packageName ?: return@mapNotNull null
                if (pkg in perAppLimits) return@mapNotNull null
                val insight = SmartInsight.UploadSpike(
                    uid = sample.uid,
                    packageName = pkg,
                    appName = desc.displayName.ifBlank { pkg },
                    uploadedBytes = sample.uploadedBytes,
                    suggestedCapMbps = resolveStricterCapMbps(1f, globalLimit),
                )
                if (insight.id in dismissedIds) null else insight
            }
            .firstOrNull()
        if (topUploadSpike != null) return topUploadSpike

        // 3. Dominant session drainer (>= 55% of session traffic & >= 15 MB, excluding games)
        val totalSessionBytes = samples.sumOf { it.totalBytes }
        if (totalSessionBytes >= MIN_DOMINANT_BYTES) {
            val topDominant = samples
                .asSequence()
                .filter { it.totalBytes >= MIN_DOMINANT_BYTES }
                .sortedByDescending { it.totalBytes }
                .mapNotNull { sample ->
                    val share = ((sample.totalBytes * 100L) / totalSessionBytes).toInt().coerceIn(0, 100)
                    if (share < MIN_DOMINANT_SHARE_PERCENT) return@mapNotNull null
                    val desc = descriptors[sample.uid] ?: return@mapNotNull null
                    val pkg = desc.packageName ?: return@mapNotNull null
                    if (pkg in perAppLimits || desc.category == AppCategory.GAMES) return@mapNotNull null
                    val stricterCap = resolveStricterCapMbps(suggestedCapMbpsFor(desc.category), globalLimit)
                        ?: return@mapNotNull null
                    val insight = SmartInsight.DominantDrainer(
                        uid = sample.uid,
                        packageName = pkg,
                        appName = desc.displayName.ifBlank { pkg },
                        sessionBytes = sample.totalBytes,
                        sharePercent = share,
                        suggestedCapMbps = stricterCap,
                    )
                    if (insight.id in dismissedIds) null else insight
                }
                .firstOrNull()
            if (topDominant != null) return topDominant
        }

        // 4. Cellular video-saver tip when downloading heavily on mobile data without QUIC saver
        if (transport == NetworkTransport.CELLULAR &&
            !blockQuicUdp443 &&
            totalSessionDownloadBytes >= MIN_CELLULAR_TIP_BYTES
        ) {
            val tip = SmartInsight.CellularVideoSaverTip(totalSessionDownloadBytes)
            if (tip.id !in dismissedIds) return tip
        }

        return null
    }

    fun recommendAfterSpeedTest(
        measuredDownloadMbps: Float,
        transport: NetworkTransport,
        currentLimit: SpeedLimitConfig,
        measuredViaVpn: Boolean = false,
        isBudgetStepdownActive: Boolean = false,
    ): SmartSpeedTestRecommendation? {
        if (measuredDownloadMbps <= 0f || currentLimit.isBlocked || isBudgetStepdownActive) return null

        val activeCapMbps = if (currentLimit.downloadBytesPerSec > SpeedUnit.UNLIMITED) {
            currentLimit.downloadBytesPerSec / 125_000f
        } else {
            0f
        }

        // Slow line: never confuse the user's own active VPN throttle (e.g. 300 Kbps / 1 Mbps)
        // with a slow ISP line.
        if (activeCapMbps > 0f) {
            val shouldSuggestUnlimited = if (measuredViaVpn) {
                activeCapMbps >= 5f &&
                    measuredDownloadMbps < 2.5f &&
                    measuredDownloadMbps < activeCapMbps * 0.55f
            } else {
                measuredDownloadMbps < 3f && activeCapMbps >= 1f
            }
            if (shouldSuggestUnlimited) {
                return SmartSpeedTestRecommendation(
                    kind = SpeedTestRecommendationKind.SLOW_LINE_UNLIMITED,
                    measuredMbps = measuredDownloadMbps,
                    suggestedDlMbps = 0f,
                    suggestedUlMbps = 0f,
                )
            }
        }

        // Fast Cellular: suggest balanced 4 Mbps cap to save mobile data
        val fourMbpsBytes = 4L * SpeedUnit.BYTES_PER_MBIT
        if (transport == NetworkTransport.CELLULAR &&
            measuredDownloadMbps >= 8f &&
            !currentLimit.isBlocked &&
            (currentLimit.downloadBytesPerSec == SpeedUnit.UNLIMITED || currentLimit.downloadBytesPerSec > fourMbpsBytes)
        ) {
            return SmartSpeedTestRecommendation(
                kind = SpeedTestRecommendationKind.CELLULAR_SAVER,
                measuredMbps = measuredDownloadMbps,
                suggestedDlMbps = 4f,
                suggestedUlMbps = 2f,
            )
        }

        // Fast Wi-Fi: suggest 8 Mbps cap to keep network smooth for other household devices
        val eightMbpsBytes = 8L * SpeedUnit.BYTES_PER_MBIT
        if (transport == NetworkTransport.WIFI &&
            measuredDownloadMbps >= 15f &&
            !currentLimit.isBlocked &&
            (currentLimit.downloadBytesPerSec == SpeedUnit.UNLIMITED || currentLimit.downloadBytesPerSec > eightMbpsBytes)
        ) {
            return SmartSpeedTestRecommendation(
                kind = SpeedTestRecommendationKind.WIFI_BALANCE,
                measuredMbps = measuredDownloadMbps,
                suggestedDlMbps = 8f,
                suggestedUlMbps = 4f,
            )
        }

        return null
    }
}
