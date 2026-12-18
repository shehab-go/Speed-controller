package com.shehabgo.speedinternet.core.review

import androidx.compose.runtime.Immutable

@Immutable
data class ReviewMetrics(
    val firstSeenAtMs: Long? = null,
    val launchCount: Int = 0,
    val successfulVpnSessions: Int = 0,
    val completedSpeedTests: Int = 0,
    val lastVpnErrorAtMs: Long? = null,
    val lastPromptAtMs: Long? = null,
    val promptCount: Int = 0,
)

enum class ReviewTrigger(val delayMs: Long) {
    VPN_SESSION_COMPLETED(1_500L),
    SPEED_TEST_COMPLETED(2_000L),
}

/**
 * Pure, policy-compliant eligibility check for Google Play In-App Review.
 * Never performs opinion/sentiment gating; only checks positive usage milestones
 * and avoids interrupting users during errors, zero-speed cuts, or active updates.
 */
object ReviewEligibilityPolicy {
    const val MIN_INSTALL_AGE_MS = 2L * 24L * 60L * 60L * 1_000L
    const val MIN_LAUNCH_COUNT = 3
    const val MIN_SUCCESSFUL_VPN_SESSIONS = 2
    const val MIN_SESSION_DURATION_MS = 60L * 1_000L
    const val MIN_SESSION_TOTAL_BYTES = 256L * 1_024L
    const val ERROR_COOLDOWN_MS = 7L * 24L * 60L * 60L * 1_000L
    const val PROMPT_COOLDOWN_MS = 60L * 24L * 60L * 60L * 1_000L
    const val MAX_PROMPT_COUNT = 3

    fun isSuccessfulVpnSession(durationMs: Long, totalBytes: Long): Boolean {
        return durationMs >= MIN_SESSION_DURATION_MS || totalBytes >= MIN_SESSION_TOTAL_BYTES
    }

    fun isEligibleForReview(
        metrics: ReviewMetrics,
        nowMs: Long,
        isVpnBlocked: Boolean,
        isUpdateActive: Boolean,
        isUiBusy: Boolean,
    ): Boolean {
        if (isVpnBlocked || isUpdateActive || isUiBusy) return false

        val firstSeen = metrics.firstSeenAtMs ?: return false
        if ((nowMs - firstSeen).coerceAtLeast(0L) < MIN_INSTALL_AGE_MS) return false

        if (metrics.launchCount < MIN_LAUNCH_COUNT) return false

        val hasValueSignal = metrics.successfulVpnSessions >= MIN_SUCCESSFUL_VPN_SESSIONS ||
            (metrics.successfulVpnSessions >= 1 && metrics.completedSpeedTests >= 1)
        if (!hasValueSignal) return false

        val lastError = metrics.lastVpnErrorAtMs
        if (lastError != null && (nowMs - lastError).coerceAtLeast(0L) < ERROR_COOLDOWN_MS) {
            return false
        }

        if (metrics.promptCount >= MAX_PROMPT_COUNT) return false

        val lastPrompt = metrics.lastPromptAtMs
        if (lastPrompt != null && (nowMs - lastPrompt).coerceAtLeast(0L) < PROMPT_COOLDOWN_MS) {
            return false
        }

        return true
    }
}
