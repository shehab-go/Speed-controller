package com.shehabgo.speedinternet

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.shehabgo.speedinternet.core.model.AppFilterMode
import com.shehabgo.speedinternet.core.model.NetworkTransport
import com.shehabgo.speedinternet.core.model.SpeedLimitConfig
import com.shehabgo.speedinternet.core.model.SpeedPreset
import com.shehabgo.speedinternet.core.model.SpeedUnit
import com.shehabgo.speedinternet.core.model.TrafficSnapshot
import com.shehabgo.speedinternet.core.model.VpnConnectionState
import com.shehabgo.speedinternet.core.model.VpnErrorType
import com.shehabgo.speedinternet.feature.apps.AppsScreen
import com.shehabgo.speedinternet.feature.apps.AppsUiState
import com.shehabgo.speedinternet.feature.dashboard.DashboardEvent
import com.shehabgo.speedinternet.feature.dashboard.DashboardScreen
import com.shehabgo.speedinternet.feature.dashboard.DashboardUiState
import com.shehabgo.speedinternet.ui.components.ConcentricPowerOrb
import com.shehabgo.speedinternet.ui.theme.SpeedInternetTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SpeedScreensUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun dashboardConnectingDisablesButtonToPreventDoubleClicks() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val connectingLabel = context.getString(R.string.status_connecting)
        composeRule.setContent {
            SpeedInternetTheme {
                Column {
                    ConcentricPowerOrb(
                        isActive = false,
                        isTransitioning = true,
                        label = "",
                        contentDescription = connectingLabel,
                        onClick = {},
                        sizeDp = 48,
                        showLabel = false,
                    )
                    DashboardScreen(
                        uiState = DashboardUiState.Content(
                            connectionState = VpnConnectionState.Connecting,
                            trafficSnapshot = TrafficSnapshot(),
                            lastSessionSummary = null,
                            physicalTransport = NetworkTransport.WIFI,
                            activeLimit = SpeedLimitConfig(),
                            preferredUnit = SpeedUnit.MB_PER_SEC,
                            hasAcceptedDisclosure = true,
                            presets = SpeedPreset.defaults,
                            elapsedMs = 0L,
                            usePerNetworkProfiles = false,
                            blockQuicUdp443 = false,
                            isVideoSaverDismissed = false,
                            isCustomSheetOpen = false,
                            isDisclosureDialogOpen = false,
                            customDlInput = "",
                            customUlInput = "",
                            customInputError = false,
                            persistenceError = false,
                        ),
                        onEvent = {},
                        contentPadding = PaddingValues(0.dp),
                    )
                }
            }
        }

        composeRule.onNode(hasContentDescription(connectingLabel) and hasClickAction()).assertIsNotEnabled()
    }

    @Test
    fun dashboardErrorDisplaysRetryActionAndEmitsEvents() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        var dismissed = false
        composeRule.setContent {
            SpeedInternetTheme {
                DashboardScreen(
                    uiState = DashboardUiState.Content(
                        connectionState = VpnConnectionState.Error(VpnErrorType.PERMISSION_DENIED),
                        trafficSnapshot = TrafficSnapshot(),
                        lastSessionSummary = null,
                        physicalTransport = NetworkTransport.WIFI,
                        activeLimit = SpeedLimitConfig(),
                        preferredUnit = SpeedUnit.MB_PER_SEC,
                        hasAcceptedDisclosure = true,
                        presets = SpeedPreset.defaults,
                        elapsedMs = 0L,
                        usePerNetworkProfiles = false,
                        blockQuicUdp443 = false,
                        isVideoSaverDismissed = false,
                        isCustomSheetOpen = false,
                        isDisclosureDialogOpen = false,
                        customDlInput = "",
                        customUlInput = "",
                        customInputError = false,
                        persistenceError = false,
                    ),
                    onEvent = { ev ->
                        if (ev == DashboardEvent.OnDismissError) dismissed = true
                    },
                    contentPadding = PaddingValues(0.dp),
                )
            }
        }

        composeRule.onNodeWithText(context.getString(R.string.error_permission_denied)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.action_retry)).performClick()
        assertTrue(dismissed)
    }

    @Test
    fun appsEmptyStateShowsClearAction() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        composeRule.setContent {
            SpeedInternetTheme {
                AppsScreen(
                    uiState = AppsUiState.Empty(
                        filterMode = AppFilterMode.ALL_APPS,
                        searchQuery = "nonexistent",
                        hasInstalledApps = true,
                    ),
                    onEvent = {},
                    loadIcon = { null },
                    contentPadding = PaddingValues(0.dp),
                )
            }
        }

        composeRule.onNodeWithText(context.getString(R.string.apps_empty_title)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.action_clear_filter)).assertIsDisplayed()
    }
}
