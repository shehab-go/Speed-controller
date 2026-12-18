package com.shehabgo.speedinternet

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Bundle
import android.os.LocaleList
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.shehabgo.speedinternet.core.model.AppLanguage
import com.shehabgo.speedinternet.core.model.SpeedUnit
import com.shehabgo.speedinternet.core.model.ThemeMode
import com.shehabgo.speedinternet.core.model.VpnConnectionState
import com.shehabgo.speedinternet.core.model.isRtlLocale
import com.shehabgo.speedinternet.core.model.resolveAppLocale
import com.shehabgo.speedinternet.core.network.StandbyNotificationManager
import com.shehabgo.speedinternet.core.network.VpnStateHolder
import com.shehabgo.speedinternet.core.review.InAppReviewController
import com.shehabgo.speedinternet.core.review.ReviewTrigger
import com.shehabgo.speedinternet.core.update.InAppUpdateController
import com.shehabgo.speedinternet.core.update.InAppUpdateState
import com.shehabgo.speedinternet.ui.navigation.SpeedAppScaffold
import com.shehabgo.speedinternet.ui.theme.SpeedInternetTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val pendingStartVpnFromTile = MutableStateFlow(false)

    private lateinit var updateController: InAppUpdateController
    private lateinit var reviewController: InAppReviewController

    private val updateLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        if (::updateController.isInitialized) {
            updateController.onActivityResult(result.resultCode)
        }
    }

    @Volatile
    private var currentLocalizedResources: Resources? = null

    private class LocalizedContext(
        base: ComponentActivity,
        private val configContext: Context,
    ) : ContextWrapper(base), ActivityResultRegistryOwner by base {
        override fun getResources(): Resources = configContext.resources
    }

    override fun getResources(): Resources = currentLocalizedResources ?: super.getResources()

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)

        val app = application as SpeedInternetApplication
        if (savedInstanceState == null) {
            lifecycleScope.launch {
                runCatching { app.preferencesRepository.recordAppLaunchForReview() }
            }
        }
        val isVpnBlocked = {
            val conn = VpnStateHolder.connectionState.value as? VpnConnectionState.Connected
            conn != null && (
                conn.activeDownloadLimitBytesPerSec == SpeedUnit.BLOCKED ||
                    conn.activeUploadLimitBytesPerSec == SpeedUnit.BLOCKED
                )
        }
        updateController = InAppUpdateController(
            context = applicationContext,
            preferencesRepository = app.preferencesRepository,
            scope = lifecycleScope,
            isVpnBlockedProvider = isVpnBlocked,
            appUpdateManager = AppUpdateManagerFactory.create(applicationContext),
        )
        reviewController = InAppReviewController(
            context = applicationContext,
            preferencesRepository = app.preferencesRepository,
            scope = lifecycleScope,
        )
        // Keep splash visible for ~20-40ms until real DataStore preferences load (zero theme/lang flicker)
        splashScreen.setKeepOnScreenCondition { app.preferencesState.value == null }

        if (intent?.getBooleanExtra(EXTRA_START_VPN_ON_LAUNCH, false) == true) {
            pendingStartVpnFromTile.value = true
            intent.removeExtra(EXTRA_START_VPN_ON_LAUNCH)
        }
        handleDebugCaptureIntent(intent)

        enableEdgeToEdge()
        setContent {
            val loadedPrefs by app.preferencesState.collectAsStateWithLifecycle()
            val preferences = loadedPrefs ?: return@setContent
            val autoStartVpn by pendingStartVpnFromTile.collectAsStateWithLifecycle()
            val updateState by updateController.state.collectAsStateWithLifecycle()

            val systemInDark = isSystemInDarkTheme()
            val isDarkTheme = when (preferences.themeMode) {
                ThemeMode.SYSTEM -> systemInDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            DisposableEffect(isDarkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDarkTheme) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (isDarkTheme) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                    },
                )
                onDispose {}
            }

            val baseConfiguration = LocalConfiguration.current
            val targetLocale = remember(preferences.appLanguage, baseConfiguration) {
                resolveAppLocale(preferences.appLanguage, baseConfiguration)
            }

            val isRtl = isRtlLocale(targetLocale)
            val layoutDirection = if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

            DisposableEffect(isRtl) {
                window.decorView.layoutDirection = if (isRtl) {
                    View.LAYOUT_DIRECTION_RTL
                } else {
                    View.LAYOUT_DIRECTION_LTR
                }
                onDispose {}
            }

            val localizedConfiguration = remember(baseConfiguration, targetLocale) {
                Configuration(baseConfiguration).apply {
                    setLocales(LocaleList(targetLocale))
                    setLayoutDirection(targetLocale)
                }
            }

            val localizedContext = remember(this, localizedConfiguration) {
                val configCtx = baseContext.createConfigurationContext(localizedConfiguration)
                currentLocalizedResources = configCtx.resources
                LocalizedContext(
                    base = this,
                    configContext = configCtx,
                )
            }

            CompositionLocalProvider(
                LocalContext provides localizedContext,
                LocalResources provides localizedContext.resources,
                LocalActivityResultRegistryOwner provides this,
                LocalConfiguration provides localizedConfiguration,
                LocalLayoutDirection provides layoutDirection,
            ) {
                SpeedInternetTheme(darkTheme = isDarkTheme) {
                    SpeedAppScaffold(
                        preferences = preferences,
                        preferencesRepository = app.preferencesRepository,
                        installedAppsRepository = app.installedAppsRepository,
                        dailyUsageStore = app.dailyUsageStore,
                        autoTriggerVpnStart = autoStartVpn,
                        onAutoTriggerConsumed = { pendingStartVpnFromTile.value = false },
                        updateState = updateState,
                        updateFeedback = updateController.feedback,
                        onCheckForUpdates = { isManual ->
                            updateController.checkForUpdate(updateLauncher, isManual = isManual)
                        },
                        onCompleteUpdate = { updateController.completeUpdate() },
                        onMaybeRequestReview = { trigger: ReviewTrigger, isUiBusy: () -> Boolean ->
                            reviewController.maybeRequestReview(
                                activity = this@MainActivity,
                                trigger = trigger,
                                isVpnBlocked = isVpnBlocked,
                                isUpdateActive = {
                                    val s = updateController.state.value
                                    s is InAppUpdateState.Checking ||
                                        s is InAppUpdateState.Available ||
                                        s is InAppUpdateState.Downloading ||
                                        s is InAppUpdateState.Downloaded
                                },
                                isUiBusy = isUiBusy,
                            )
                        },
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (::updateController.isInitialized) {
            updateController.startObserving()
        }
    }

    override fun onResume() {
        super.onResume()
        val app = application as? SpeedInternetApplication
        val loadedPrefs = app?.preferencesState?.value
        if (::updateController.isInitialized && loadedPrefs?.hasCompletedOnboarding == true) {
            updateController.resumePendingUpdates(updateLauncher)
        }
        if (loadedPrefs?.showStandbyNotification == true) {
            val conn = VpnStateHolder.connectionState.value
            StandbyNotificationManager.sync(
                context = applicationContext,
                prefs = loadedPrefs,
                isVpnActiveOrTransitioning = conn.isActive || conn.isTransitioning,
            )
        }
    }

    override fun onStop() {
        if (::updateController.isInitialized) {
            updateController.stopObserving()
        }
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_START_VPN_ON_LAUNCH, false)) {
            pendingStartVpnFromTile.value = true
            intent.removeExtra(EXTRA_START_VPN_ON_LAUNCH)
        }
        handleDebugCaptureIntent(intent)
    }

    private fun handleDebugCaptureIntent(intent: Intent?) {
        if (!BuildConfig.DEBUG || intent == null) return
        val app = application as? SpeedInternetApplication ?: return
        val debugLocale = intent.getStringExtra("debug_locale")
        val debugTheme = intent.getStringExtra("debug_theme")
        if (debugLocale != null || debugTheme != null) {
            intent.removeExtra("debug_locale")
            intent.removeExtra("debug_theme")
            lifecycleScope.launch {
                if (debugLocale != null) {
                    runCatching { app.preferencesRepository.setAppLanguage(AppLanguage.fromCode(debugLocale)) }
                }
                if (debugTheme != null) {
                    runCatching { app.preferencesRepository.setThemeMode(ThemeMode.fromCode(debugTheme)) }
                }
            }
        }
    }

    companion object {
        const val EXTRA_START_VPN_ON_LAUNCH = "com.shehabgo.speedinternet.extra.START_VPN_ON_LAUNCH"
    }
}
