package com.shehabgo.speedinternet.core.review

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewEligibilityPolicyTest {

    private val dayMs = 24L * 60L * 60L * 1_000L
    private val now = 100L * dayMs

    private fun eligibleMetrics() = ReviewMetrics(
        firstSeenAtMs = now - 3L * dayMs,
        launchCount = 4,
        successfulVpnSessions = 2,
        completedSpeedTests = 0,
        lastVpnErrorAtMs = null,
        lastPromptAtMs = null,
        promptCount = 0,
    )

    @Test
    fun eligibleWhenAllConditionsMet() {
        assertTrue(
            ReviewEligibilityPolicy.isEligibleForReview(
                metrics = eligibleMetrics(),
                nowMs = now,
                isVpnBlocked = false,
                isUpdateActive = false,
                isUiBusy = false,
            ),
        )
    }

    @Test
    fun eligibleWithOneSessionAndOneSpeedTest() {
        val metrics = eligibleMetrics().copy(successfulVpnSessions = 1, completedSpeedTests = 1)
        assertTrue(
            ReviewEligibilityPolicy.isEligibleForReview(
                metrics = metrics,
                nowMs = now,
                isVpnBlocked = false,
                isUpdateActive = false,
                isUiBusy = false,
            ),
        )
    }

    @Test
    fun blockedWhenTooNew() {
        val metrics = eligibleMetrics().copy(firstSeenAtMs = now - dayMs)
        assertFalse(
            ReviewEligibilityPolicy.isEligibleForReview(metrics, now, false, false, false),
        )
    }

    @Test
    fun blockedWhenTooFewLaunches() {
        val metrics = eligibleMetrics().copy(launchCount = 2)
        assertFalse(
            ReviewEligibilityPolicy.isEligibleForReview(metrics, now, false, false, false),
        )
    }

    @Test
    fun blockedWhenNoValueSignalYet() {
        val metrics = eligibleMetrics().copy(successfulVpnSessions = 1, completedSpeedTests = 0)
        assertFalse(
            ReviewEligibilityPolicy.isEligibleForReview(metrics, now, false, false, false),
        )
    }

    @Test
    fun blockedDuringSevenDayErrorCooldown() {
        val recentError = eligibleMetrics().copy(lastVpnErrorAtMs = now - 6L * dayMs)
        assertFalse(
            ReviewEligibilityPolicy.isEligibleForReview(recentError, now, false, false, false),
        )

        val oldError = eligibleMetrics().copy(lastVpnErrorAtMs = now - 8L * dayMs)
        assertTrue(
            ReviewEligibilityPolicy.isEligibleForReview(oldError, now, false, false, false),
        )
    }

    @Test
    fun blockedDuringSixtyDayPromptCooldown() {
        val recentPrompt = eligibleMetrics().copy(lastPromptAtMs = now - 30L * dayMs, promptCount = 1)
        assertFalse(
            ReviewEligibilityPolicy.isEligibleForReview(recentPrompt, now, false, false, false),
        )

        val expiredPrompt = eligibleMetrics().copy(lastPromptAtMs = now - 61L * dayMs, promptCount = 1)
        assertTrue(
            ReviewEligibilityPolicy.isEligibleForReview(expiredPrompt, now, false, false, false),
        )
    }

    @Test
    fun blockedAfterMaxPromptCount() {
        val maxed = eligibleMetrics().copy(
            lastPromptAtMs = now - 90L * dayMs,
            promptCount = ReviewEligibilityPolicy.MAX_PROMPT_COUNT,
        )
        assertFalse(
            ReviewEligibilityPolicy.isEligibleForReview(maxed, now, false, false, false),
        )
    }

    @Test
    fun blockedWhenVpnCutOrUpdateActiveOrUiBusy() {
        assertFalse(ReviewEligibilityPolicy.isEligibleForReview(eligibleMetrics(), now, true, false, false))
        assertFalse(ReviewEligibilityPolicy.isEligibleForReview(eligibleMetrics(), now, false, true, false))
        assertFalse(ReviewEligibilityPolicy.isEligibleForReview(eligibleMetrics(), now, false, false, true))
    }

    @Test
    fun successfulSessionThresholdChecksDurationOrBytes() {
        assertFalse(ReviewEligibilityPolicy.isSuccessfulVpnSession(durationMs = 30_000L, totalBytes = 10_000L))
        assertTrue(ReviewEligibilityPolicy.isSuccessfulVpnSession(durationMs = 60_000L, totalBytes = 0L))
        assertTrue(ReviewEligibilityPolicy.isSuccessfulVpnSession(durationMs = 5_000L, totalBytes = 256L * 1_024L))
    }
}
