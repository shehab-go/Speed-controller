package com.shehabgo.speedinternet

import android.app.Application
import com.shehabgo.speedinternet.core.data.InstalledAppsRepository
import com.shehabgo.speedinternet.core.data.SpeedPreferencesRepository
import com.shehabgo.speedinternet.core.model.AppPreferences
import com.shehabgo.speedinternet.core.network.NetworkMonitor
import com.shehabgo.speedinternet.core.network.VpnStateHolder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SpeedInternetApplication : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    lateinit var preferencesRepository: SpeedPreferencesRepository
        private set

    lateinit var installedAppsRepository: InstalledAppsRepository
        private set

    lateinit var networkMonitor: NetworkMonitor
        private set

    lateinit var preferencesState: StateFlow<AppPreferences?>
        private set

    val vpnStateHolder: VpnStateHolder = VpnStateHolder

    override fun onCreate() {
        super.onCreate()
        preferencesRepository = SpeedPreferencesRepository(applicationContext)
        installedAppsRepository = InstalledAppsRepository(applicationContext)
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
    }
}
