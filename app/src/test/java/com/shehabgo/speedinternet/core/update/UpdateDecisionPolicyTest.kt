package com.shehabgo.speedinternet.core.update

import org.junit.Assert.assertEquals
import org.junit.Test

class UpdateDecisionPolicyTest {

    private val baseNow = 10_000_000_000L

    @Test
    fun returnsNoneWhenNoUpdateAvailable() {
        val decision = UpdateDecisionPolicy.decideUpdateAction(
            isUpdateAvailable = false,
            availableVersionCode = 20,
            updatePriority = 5,
            stalenessDays = 10,
            isImmediateAllowed = true,
            isFlexibleAllowed = true,
            isManualCheck = true,
            isVpnBlocked = false,
            lastDismissedVersionCode = null,
            lastDismissedAtMs = null,
            nowMs = baseNow,
        )
        assertEquals(UpdateDecision.NONE, decision)
    }

    @Test
    fun defersToSettingsWhenVpnIsBlockedAtZero() {
        val decision = UpdateDecisionPolicy.decideUpdateAction(
            isUpdateAvailable = true,
            availableVersionCode = 20,
            updatePriority = 5,
            stalenessDays = 0,
            isImmediateAllowed = true,
            isFlexibleAllowed = true,
            isManualCheck = false,
            isVpnBlocked = true,
            lastDismissedVersionCode = null,
            lastDismissedAtMs = null,
            nowMs = baseNow,
        )
        assertEquals(UpdateDecision.AVAILABLE_IN_SETTINGS_ONLY, decision)
    }

    @Test
    fun highPriorityPromptsImmediateWhenAllowed() {
        val decision = UpdateDecisionPolicy.decideUpdateAction(
            isUpdateAvailable = true,
            availableVersionCode = 20,
            updatePriority = 4,
            stalenessDays = 0,
            isImmediateAllowed = true,
            isFlexibleAllowed = true,
            isManualCheck = false,
            isVpnBlocked = false,
            lastDismissedVersionCode = 20,
            lastDismissedAtMs = baseNow - 1_000L,
            nowMs = baseNow,
        )
        assertEquals(UpdateDecision.PROMPT_IMMEDIATE, decision)
    }

    @Test
    fun highPriorityFallsBackToFlexibleIfImmediateNotAllowed() {
        val decision = UpdateDecisionPolicy.decideUpdateAction(
            isUpdateAvailable = true,
            availableVersionCode = 20,
            updatePriority = 5,
            stalenessDays = 0,
            isImmediateAllowed = false,
            isFlexibleAllowed = true,
            isManualCheck = false,
            isVpnBlocked = false,
            lastDismissedVersionCode = null,
            lastDismissedAtMs = null,
            nowMs = baseNow,
        )
        assertEquals(UpdateDecision.PROMPT_FLEXIBLE, decision)
    }

    @Test
    fun defaultPriorityPromptsFlexibleWhenNotDismissed() {
        val decision = UpdateDecisionPolicy.decideUpdateAction(
            isUpdateAvailable = true,
            availableVersionCode = 20,
            updatePriority = 2,
            stalenessDays = 0,
            isImmediateAllowed = true,
            isFlexibleAllowed = true,
            isManualCheck = false,
            isVpnBlocked = false,
            lastDismissedVersionCode = null,
            lastDismissedAtMs = null,
            nowMs = baseNow,
        )
        assertEquals(UpdateDecision.PROMPT_FLEXIBLE, decision)
    }

    @Test
    fun defaultPriorityRespects24HourCooldownForSameVersion() {
        val twelveHoursAgo = baseNow - (12L * 60L * 60L * 1_000L)
        val decision = UpdateDecisionPolicy.decideUpdateAction(
            isUpdateAvailable = true,
            availableVersionCode = 20,
            updatePriority = 2,
            stalenessDays = 1,
            isImmediateAllowed = true,
            isFlexibleAllowed = true,
            isManualCheck = false,
            isVpnBlocked = false,
            lastDismissedVersionCode = 20,
            lastDismissedAtMs = twelveHoursAgo,
            nowMs = baseNow,
        )
        assertEquals(UpdateDecision.AVAILABLE_IN_SETTINGS_ONLY, decision)
    }

    @Test
    fun cooldownResetsWhenNewerVersionCodeArrives() {
        val oneMinuteAgo = baseNow - 60_000L
        val decision = UpdateDecisionPolicy.decideUpdateAction(
            isUpdateAvailable = true,
            availableVersionCode = 21,
            updatePriority = 2,
            stalenessDays = 0,
            isImmediateAllowed = true,
            isFlexibleAllowed = true,
            isManualCheck = false,
            isVpnBlocked = false,
            lastDismissedVersionCode = 20,
            lastDismissedAtMs = oneMinuteAgo,
            nowMs = baseNow,
        )
        assertEquals(UpdateDecision.PROMPT_FLEXIBLE, decision)
    }

    @Test
    fun lowPriorityStaysQuietUntilStalenessThreshold() {
        val fresh = UpdateDecisionPolicy.decideUpdateAction(
            isUpdateAvailable = true,
            availableVersionCode = 20,
            updatePriority = 0,
            stalenessDays = 2,
            isImmediateAllowed = true,
            isFlexibleAllowed = true,
            isManualCheck = false,
            isVpnBlocked = false,
            lastDismissedVersionCode = null,
            lastDismissedAtMs = null,
            nowMs = baseNow,
        )
        assertEquals(UpdateDecision.AVAILABLE_IN_SETTINGS_ONLY, fresh)

        val stale = UpdateDecisionPolicy.decideUpdateAction(
            isUpdateAvailable = true,
            availableVersionCode = 20,
            updatePriority = 0,
            stalenessDays = 3,
            isImmediateAllowed = true,
            isFlexibleAllowed = true,
            isManualCheck = false,
            isVpnBlocked = false,
            lastDismissedVersionCode = null,
            lastDismissedAtMs = null,
            nowMs = baseNow,
        )
        assertEquals(UpdateDecision.PROMPT_FLEXIBLE, stale)
    }

    @Test
    fun manualCheckBypassesCooldownAndLowPriority() {
        val decision = UpdateDecisionPolicy.decideUpdateAction(
            isUpdateAvailable = true,
            availableVersionCode = 20,
            updatePriority = 0,
            stalenessDays = 0,
            isImmediateAllowed = true,
            isFlexibleAllowed = true,
            isManualCheck = true,
            isVpnBlocked = false,
            lastDismissedVersionCode = 20,
            lastDismissedAtMs = baseNow - 1_000L,
            nowMs = baseNow,
        )
        assertEquals(UpdateDecision.PROMPT_FLEXIBLE, decision)
    }
}
