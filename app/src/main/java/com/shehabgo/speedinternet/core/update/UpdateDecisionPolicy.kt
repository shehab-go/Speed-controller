package com.shehabgo.speedinternet.core.update

import androidx.compose.runtime.Immutable

@Immutable
enum class UpdateDecision {
    NONE,
    AVAILABLE_IN_SETTINGS_ONLY,
    PROMPT_FLEXIBLE,
    PROMPT_IMMEDIATE,
}

/**
 * Pure, deterministic policy mapping Google Play in-app update metadata
 * (priority 0..5, staleness days, allowed flows, and dismissal cooldown)
 * to the least disruptive update experience for Speed Controller.
 */
object UpdateDecisionPolicy {
    const val IMMEDIATE_PRIORITY_THRESHOLD = 4
    const val FLEXIBLE_PRIORITY_THRESHOLD = 2
    const val LOW_PRIORITY_STALENESS_DAYS = 3
    const val DEFAULT_COOLDOWN_MS = 24L * 60L * 60L * 1_000L
    const val LOW_PRIORITY_COOLDOWN_MS = 72L * 60L * 60L * 1_000L

    fun decideUpdateAction(
        isUpdateAvailable: Boolean,
        availableVersionCode: Int,
        updatePriority: Int,
        stalenessDays: Int?,
        isImmediateAllowed: Boolean,
        isFlexibleAllowed: Boolean,
        isManualCheck: Boolean,
        isVpnBlocked: Boolean,
        lastDismissedVersionCode: Int?,
        lastDismissedAtMs: Long?,
        nowMs: Long,
    ): UpdateDecision {
        if (!isUpdateAvailable) return UpdateDecision.NONE

        // Never trap the user in a full-screen update while they cut internet to 0.
        if (isVpnBlocked) return UpdateDecision.AVAILABLE_IN_SETTINGS_ONLY

        if (updatePriority >= IMMEDIATE_PRIORITY_THRESHOLD) {
            return when {
                isImmediateAllowed -> UpdateDecision.PROMPT_IMMEDIATE
                isFlexibleAllowed -> UpdateDecision.PROMPT_FLEXIBLE
                else -> UpdateDecision.NONE
            }
        }

        if (isManualCheck) {
            return when {
                isFlexibleAllowed -> UpdateDecision.PROMPT_FLEXIBLE
                isImmediateAllowed -> UpdateDecision.PROMPT_IMMEDIATE
                else -> UpdateDecision.NONE
            }
        }

        val meetsThreshold = updatePriority >= FLEXIBLE_PRIORITY_THRESHOLD ||
            (stalenessDays != null && stalenessDays >= LOW_PRIORITY_STALENESS_DAYS)
        if (!meetsThreshold) {
            return UpdateDecision.AVAILABLE_IN_SETTINGS_ONLY
        }

        if (lastDismissedVersionCode == availableVersionCode && lastDismissedAtMs != null) {
            val cooldownMs = if (updatePriority >= FLEXIBLE_PRIORITY_THRESHOLD) {
                DEFAULT_COOLDOWN_MS
            } else {
                LOW_PRIORITY_COOLDOWN_MS
            }
            val elapsedMs = (nowMs - lastDismissedAtMs).coerceAtLeast(0L)
            if (elapsedMs < cooldownMs) {
                return UpdateDecision.AVAILABLE_IN_SETTINGS_ONLY
            }
        }

        return if (isFlexibleAllowed) {
            UpdateDecision.PROMPT_FLEXIBLE
        } else {
            UpdateDecision.AVAILABLE_IN_SETTINGS_ONLY
        }
    }
}
