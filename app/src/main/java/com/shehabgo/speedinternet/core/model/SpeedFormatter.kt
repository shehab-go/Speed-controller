package com.shehabgo.speedinternet.core.model

import java.util.Locale

/**
 * Pure formatting helpers for bandwidth limits and total byte counters.
 * Always keeps numeric formatting consistent and independent of UI layout direction.
 */
object SpeedFormatter {

    fun formatRate(
        bytesPerSec: Long,
        unit: SpeedUnit = SpeedUnit.MBPS,
        unlimitedLabel: String = "Unlimited",
        blockedLabel: String = "0",
    ): String {
        if (bytesPerSec <= 0L) return unlimitedLabel
        if (bytesPerSec == SpeedUnit.BLOCKED) return blockedLabel
        val bitsPerSec = bytesPerSec * 8.0
        val kbps = bitsPerSec / 1_000.0
        return if (kbps < 950.0) {
            String.format(Locale.US, "%.0f Kbps", kbps)
        } else {
            val mbps = kbps / 1_000.0
            if (mbps % 1.0 == 0.0) {
                String.format(Locale.US, "%.0f Mbps", mbps)
            } else if ((mbps * 10.0) % 1.0 == 0.0) {
                String.format(Locale.US, "%.1f Mbps", mbps)
            } else {
                String.format(Locale.US, "%.2f Mbps", mbps)
            }
        }
    }

    fun formatLiveSpeed(bytesPerSec: Long): String {
        if (bytesPerSec <= 0L) return "0.0 Mbps"
        val bitsPerSec = bytesPerSec * 8.0
        val kbps = bitsPerSec / 1_000.0
        return when {
            kbps < 1.0 -> String.format(Locale.US, "%.1f Kbps", kbps.coerceAtLeast(0.1))
            kbps < 950.0 -> String.format(Locale.US, "%.0f Kbps", kbps)
            else -> {
                val mbps = kbps / 1_000.0
                String.format(Locale.US, "%.2f Mbps", mbps)
            }
        }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < SpeedUnit.BYTES_PER_KB) return "$bytes B"
        val kb = bytes.toDouble() / SpeedUnit.BYTES_PER_KB
        if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale.US, "%.2f MB", mb)
        val gb = mb / 1024.0
        return String.format(Locale.US, "%.2f GB", gb)
    }

    fun formatDuration(elapsedMs: Long): String {
        val totalSec = (elapsedMs / 1000L).coerceAtLeast(0L)
        val hours = totalSec / 3600L
        val minutes = (totalSec % 3600L) / 60L
        val seconds = totalSec % 60L
        return if (hours > 0) {
            String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }
}
