package com.shehabgo.speedinternet

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultRegistryOwner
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
import com.shehabgo.speedinternet.core.model.ThemeMode
import com.shehabgo.speedinternet.core.model.resolveAppLocale
import com.shehabgo.speedinternet.ui.navigation.SpeedAppScaffold
import com.shehabgo.speedinternet.ui.theme.SpeedInternetTheme
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {

    private val pendingStartVpnFromTile = MutableStateFlow(false)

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
        // Keep splash visible for ~20-40ms until real DataStore preferences load (zero theme/lang flicker)
        splashScreen.setKeepOnScreenCondition { app.preferencesState.value == null }

        if (intent?.getBooleanExtra(EXTRA_START_VPN_ON_LAUNCH, false) == true) {
            pendingStartVpnFromTile.value = true
            intent.removeExtra(EXTRA_START_VPN_ON_LAUNCH)
        }

        enableEdgeToEdge()
        setContent {
            val loadedPrefs by app.preferencesState.collectAsStateWithLifecycle()
            val preferences = loadedPrefs ?: return@setContent
            val autoStartVpn by pendingStartVpnFromTile.collectAsStateWithLifecycle()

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

            val targetLocale = remember(preferences.appLanguage) {
                resolveAppLocale(preferences.appLanguage)
            }

            val isRtl = targetLocale.language == "ar"
            val layoutDirection = if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

            val baseConfiguration = LocalConfiguration.current
            val localizedConfiguration = remember(baseConfiguration, targetLocale) {
                Configuration(baseConfiguration).apply {
                    setLocale(targetLocale)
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
                        autoTriggerVpnStart = autoStartVpn,
                        onAutoTriggerConsumed = { pendingStartVpnFromTile.value = false },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_START_VPN_ON_LAUNCH, false)) {
            pendingStartVpnFromTile.value = true
            intent.removeExtra(EXTRA_START_VPN_ON_LAUNCH)
        }
    }

    companion object {
        const val EXTRA_START_VPN_ON_LAUNCH = "com.shehabgo.speedinternet.extra.START_VPN_ON_LAUNCH"
    }
}
