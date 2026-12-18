package com.shehabgo.speedinternet.core.network

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.shehabgo.speedinternet.SpeedInternetApplication
import com.shehabgo.speedinternet.core.data.SpeedPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Handles disabling the standby notification from its inline action button and restoring
 * the notification after device reboot or app update (without starting any ForegroundService).
 */
class StandbyNotificationReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val appContext = context.applicationContext
        val repository = (appContext as? SpeedInternetApplication)?.preferencesRepository
            ?: SpeedPreferencesRepository(appContext)

        when (action) {
            StandbyNotificationManager.ACTION_DISABLE_STANDBY -> {
                StandbyNotificationManager.cancel(appContext)
                val pendingResult = goAsync()
                receiverScope.launch {
                    try {
                        runCatching { repository.setShowStandbyNotification(false) }
                    } finally {
                        pendingResult.finish()
                    }
                }
            }

            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            -> {
                val pendingResult = goAsync()
                receiverScope.launch {
                    try {
                        val prefs = runCatching { repository.preferencesFlow.first() }.getOrNull() ?: return@launch
                        val state = VpnStateHolder.connectionState.value
                        StandbyNotificationManager.sync(
                            context = appContext,
                            prefs = prefs,
                            isVpnActiveOrTransitioning = state.isActive || state.isTransitioning,
                        )
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        }
    }

    private companion object {
        val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
