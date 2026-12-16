package com.shehabgo.speedinternet.feature.apps

import com.shehabgo.speedinternet.core.data.SpeedPreferencesRepository
import com.shehabgo.speedinternet.core.model.AppFilterMode
import com.shehabgo.speedinternet.core.model.AppThrottleRule
import com.shehabgo.speedinternet.core.model.LimitPair
import com.shehabgo.speedinternet.core.model.SpeedUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSpeedSelectionTest {

    @Test
    fun selectionMapsDistinctlyAcrossAllFourModes() {
        assertNull(AppSpeedSelection.FollowGlobal.toLimitPair())

        assertEquals(
            LimitPair(SpeedUnit.UNLIMITED, SpeedUnit.UNLIMITED),
            AppSpeedSelection.Unlimited.toLimitPair(),
        )

        assertEquals(
            LimitPair(SpeedUnit.BLOCKED, SpeedUnit.BLOCKED),
            AppSpeedSelection.Blocked.toLimitPair(),
        )

        assertEquals(
            LimitPair(37_500L, 18_750L),
            AppSpeedSelection.Custom(dlMbps = 0.3f, ulMbps = 0.15f).toLimitPair(),
        )
    }

    @Test
    fun throttleRuleFlagsSeparateGlobalUnlimitedCustomAndBlocked() {
        val globalRule = AppThrottleRule(
            packageName = "com.example.global",
            uid = 10001,
            displayName = "Global",
            isSystemApp = false,
            isSelected = false,
            customDownloadBytesPerSec = null,
            customUploadBytesPerSec = null,
        )
        assertFalse(globalRule.isBlocked)
        assertFalse(globalRule.isUnlimitedOverride)
        assertFalse(globalRule.hasCustomCap)

        val unlimitedRule = globalRule.copy(
            customDownloadBytesPerSec = SpeedUnit.UNLIMITED,
            customUploadBytesPerSec = SpeedUnit.UNLIMITED,
        )
        assertFalse(unlimitedRule.isBlocked)
        assertTrue(unlimitedRule.isUnlimitedOverride)
        assertFalse(unlimitedRule.hasCustomCap)

        val blockedRule = globalRule.copy(
            customDownloadBytesPerSec = SpeedUnit.BLOCKED,
            customUploadBytesPerSec = SpeedUnit.BLOCKED,
        )
        assertTrue(blockedRule.isBlocked)
        assertFalse(blockedRule.isUnlimitedOverride)
        assertFalse(blockedRule.hasCustomCap)

        val cappedRule = globalRule.copy(
            customDownloadBytesPerSec = 1_000_000L,
            customUploadBytesPerSec = 500_000L,
        )
        assertFalse(cappedRule.isBlocked)
        assertFalse(cappedRule.isUnlimitedOverride)
        assertTrue(cappedRule.hasCustomCap)
    }

    @Test
    fun repositoryPreservesUnlimitedOverrideDuringRoundTripEncoding() {
        val original = mapOf(
            "com.example.open" to LimitPair(SpeedUnit.UNLIMITED, SpeedUnit.UNLIMITED),
            "com.example.blocked" to LimitPair(SpeedUnit.BLOCKED, SpeedUnit.BLOCKED),
            "com.example.capped" to LimitPair(125_000L, 62_500L),
        )
        val encoded = SpeedPreferencesRepository.encodePerAppLimits(original)
        val decoded = SpeedPreferencesRepository.decodePerAppLimits(encoded)
        assertEquals(original, decoded)
    }

    @Test
    fun batchPackageSelectionPreservesOtherCategoriesOnSelectAndDeselect() {
        val initial = setOf("com.whatsapp", "com.youtube")
        val gamesCategory = listOf("com.pubg", "com.roblox")

        val afterSelectGames = computeBatchPackageSelection(
            current = initial,
            targets = gamesCategory,
            select = true,
        )
        assertEquals(
            setOf("com.whatsapp", "com.youtube", "com.pubg", "com.roblox"),
            afterSelectGames,
        )

        val afterDeselectGames = computeBatchPackageSelection(
            current = afterSelectGames,
            targets = gamesCategory,
            select = false,
        )
        assertEquals(initial, afterDeselectGames)
    }

    @Test
    fun uncheckingLastSelectedAppAutoExitsSelectionMode() {
        assertEquals(
            AppFilterMode.ALL_APPS,
            resolvePostSelectionFilterMode(AppFilterMode.ONLY_SELECTED, emptySet()),
        )
        assertEquals(
            AppFilterMode.ALL_APPS,
            resolvePostSelectionFilterMode(AppFilterMode.EXCLUDE_SELECTED, emptySet()),
        )
        assertEquals(
            AppFilterMode.ONLY_SELECTED,
            resolvePostSelectionFilterMode(AppFilterMode.ONLY_SELECTED, setOf("com.whatsapp")),
        )
        assertEquals(
            AppFilterMode.EXCLUDE_SELECTED,
            resolvePostSelectionFilterMode(AppFilterMode.EXCLUDE_SELECTED, setOf("com.whatsapp")),
        )
    }

    @Test
    fun quickSelectSwitchesAllToOnlySelectedAndPreservesExcludeMode() {
        assertEquals(AppFilterMode.ONLY_SELECTED, resolveQuickSelectMode(AppFilterMode.ALL_APPS))
        assertEquals(AppFilterMode.ONLY_SELECTED, resolveQuickSelectMode(AppFilterMode.ONLY_SELECTED))
        assertEquals(AppFilterMode.EXCLUDE_SELECTED, resolveQuickSelectMode(AppFilterMode.EXCLUDE_SELECTED))
    }

    @Test
    fun batchLimitUpdatesMapOnlySelectedPackagesAcrossModes() {
        val selected = listOf("com.youtube", "com.chrome", "com.whatsapp")

        val customUpdates = buildBatchLimitUpdates(selected, AppSpeedSelection.Custom(dlMbps = 4f, ulMbps = 2f))
        assertEquals(3, customUpdates.size)
        assertEquals(LimitPair(500_000L, 250_000L), customUpdates["com.youtube"])
        assertNull(customUpdates["com.unselected"])

        val unlimitedUpdates = buildBatchLimitUpdates(selected, AppSpeedSelection.Unlimited)
        assertEquals(LimitPair(SpeedUnit.UNLIMITED, SpeedUnit.UNLIMITED), unlimitedUpdates["com.chrome"])

        val autoUpdates = buildBatchLimitUpdates(selected, AppSpeedSelection.FollowGlobal)
        assertTrue(autoUpdates.containsKey("com.whatsapp"))
        assertNull(autoUpdates["com.whatsapp"])
    }
}
