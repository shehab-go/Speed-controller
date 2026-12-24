package com.shehabgo.speedinternet

import android.app.Application
import com.shehabgo.speedinternet.core.data.DailyUsageStore
import com.shehabgo.speedinternet.core.data.InstalledAppsRepository
import com.shehabgo.speedinternet.core.data.SpeedPreferencesRepository
import com.shehabgo.speedinternet.core.diagnostics.CrashReporter
import com.shehabgo.speedinternet.core.model.AppCategorizer
import com.shehabgo.speedinternet.core.model.AppPreferences
import com.shehabgo.speedinternet.core.model.NetworkTransport
import com.shehabgo.speedinternet.core.model.SmartModeTriggerSource
import com.shehabgo.speedinternet.core.network.NetworkMonitor
import com.shehabgo.speedinternet.core.network.SmartModeScheduleManager
import com.shehabgo.speedinternet.core.network.SmartScenarioEngine
import com.shehabgo.speedinternet.core.network.StandbyNotificationManager
import com.shehabgo.speedinternet.core.network.VpnStateHolder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SpeedInternetApplication : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    lateinit var preferencesRepository: SpeedPreferencesRepository
        private set

    lateinit var installedAppsRepository: InstalledAppsRepository
        private set

    lateinit var dailyUsageStore: DailyUsageStore
        private set

    lateinit var networkMonitor: NetworkMonitor
        private set

    lateinit var preferencesState: StateFlow<AppPreferences?>
        private set

    val vpnStateHolder: VpnStateHolder = VpnStateHolder

    override fun onCreate() {
        super.onCreate()
        CrashReporter.initialize(applicationContext)
        preferencesRepository = SpeedPreferencesRepository(applicationContext)
        installedAppsRepository = InstalledAppsRepository(applicationContext)
        dailyUsageStore = DailyUsageStore(applicationContext)
        networkMonitor = NetworkMonitor(applicationContext)

        // Preload preferences immediately so SplashScreen holds until real theme/language/onboarding load
        preferencesState = preferencesRepository.preferencesFlow.stateIn(
            scope = appScope,
            started = SharingStarted.Eagerly,
            initialValue = null,
        )

        // Seed and continuously observe physical network transport even before VPN starts
        VpnStateHolder.setPhysicalTransport(networkMonitor.currentPhysicalTransport())
        appScope.launch {
            networkMonitor.physicalTransportFlow.collect { transport ->
                VpnStateHolder.setPhysicalTransport(transport)
            }
        }

        // Sync inexact Smart Mode schedule alarms whenever mode profiles change
        appScope.launch {
            preferencesRepository.preferencesFlow
                .map { it.smartModesConfig }
                .distinctUntilChanged()
                .collect { config ->
                    runCatching {
                        SmartModeScheduleManager.syncSchedules(applicationContext, config)
                    }
                }
        }

        // Auto-activate/restore Smart Mode when switching between Mobile Data and Wi-Fi
        appScope.launch {
            networkMonitor.physicalTransportFlow
                .distinctUntilChanged()
                .collect { transport ->
                    runCatching {
                        val prefs = preferencesRepository.preferencesFlow.first()
                        val isAutoTriggerOwned = prefs.activeSmartModeId == null ||
                            prefs.activeModeTriggerSource == SmartModeTriggerSource.CELLULAR ||
                            prefs.activeModeTriggerSource == SmartModeTriggerSource.WIFI
                        when (transport) {
                            NetworkTransport.CELLULAR -> {
                                val triggerMode = prefs.smartModesConfig.cellularTriggerMode()
                                if (triggerMode != null && isAutoTriggerOwned) {
                                    if (prefs.activeSmartModeId != triggerMode.id) {
                                        val installed = installedAppsRepository.loadLaunchableApps().getOrNull().orEmpty()
                                        val plan = SmartScenarioEngine.buildPlan(
                                            profile = triggerMode,
                                            installedApps = installed,
                                            categorize = AppCategorizer::categorize,
                                        )
                                        preferencesRepository.applySmartScenario(plan, SmartModeTriggerSource.CELLULAR)
                                    }
                                } else if (prefs.activeSmartModeId != null &&
                                    prefs.activeModeTriggerSource == SmartModeTriggerSource.WIFI
                                ) {
                                    preferencesRepository.restoreAutoPersonalMode()
                                }
                            }

                            NetworkTransport.WIFI -> {
                                val triggerMode = prefs.smartModesConfig.wifiTriggerMode()
                                if (triggerMode != null && isAutoTriggerOwned) {
                                    if (prefs.activeSmartModeId != triggerMode.id) {
                                        val installed = installedAppsRepository.loadLaunchableApps().getOrNull().orEmpty()
                                        val plan = SmartScenarioEngine.buildPlan(
                                            profile = triggerMode,
                                            installedApps = installed,
                                            categorize = AppCategorizer::categorize,
                                        )
                                        preferencesRepository.applySmartScenario(plan, SmartModeTriggerSource.WIFI)
                                    }
                                } else if (prefs.activeSmartModeId != null &&
                                    prefs.activeModeTriggerSource == SmartModeTriggerSource.CELLULAR
                                ) {
                                    preferencesRepository.restoreAutoPersonalMode()
                                }
                            }

                            else -> Unit
                        }
                    }
                }
        }

        // Keep the optional zero-battery standby notification in sync with prefs, VPN state, and transport
        appScope.launch {
            combine(
                preferencesRepository.preferencesFlow,
                VpnStateHolder.connectionState,
                VpnStateHolder.physicalTransport,
            ) { prefs, connState, transport ->
                Triple(prefs, connState.isActive || connState.isTransitioning, transport)
            }
                .distinctUntilChanged { old, new ->
                    old.second == new.second &&
                        old.third == new.third &&
                        old.first.showStandbyNotification == new.first.showStandbyNotification &&
                        old.first.hasCompletedOnboarding == new.first.hasCompletedOnboarding &&
                        old.first.hasAcceptedVpnDisclosure == new.first.hasAcceptedVpnDisclosure &&
                        old.first.activeLimit == new.first.activeLimit &&
                        old.first.networkProfiles == new.first.networkProfiles &&
                        old.first.activeSmartModeId == new.first.activeSmartModeId &&
                        old.first.baselineActiveLimit == new.first.baselineActiveLimit &&
                        old.first.smartModesConfig == new.first.smartModesConfig &&
                        old.first.appLanguage == new.first.appLanguage &&
                        old.first.preferredUnit == new.first.preferredUnit
                }
                .collect { (prefs, isActiveOrTransitioning, transport) ->
                    StandbyNotificationManager.sync(
                        context = applicationContext,
                        prefs = prefs,
                        isVpnActiveOrTransitioning = isActiveOrTransitioning,
                        transport = transport,
                    )
                }
        }
    }
}
