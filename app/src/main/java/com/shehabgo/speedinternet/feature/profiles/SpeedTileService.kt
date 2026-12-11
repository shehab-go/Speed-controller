package com.shehabgo.speedinternet.feature.profiles

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import com.shehabgo.speedinternet.MainActivity
import com.shehabgo.speedinternet.R
import com.shehabgo.speedinternet.SpeedInternetApplication
import com.shehabgo.speedinternet.core.model.AppLanguage
import com.shehabgo.speedinternet.core.model.SpeedFormatter
import com.shehabgo.speedinternet.core.model.SpeedUnit
import com.shehabgo.speedinternet.core.model.VpnConnectionState
import com.shehabgo.speedinternet.core.model.createLocalizedContext
import com.shehabgo.speedinternet.core.network.SpeedControlVpnService
import com.shehabgo.speedinternet.core.network.VpnStateHolder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@RequiresApi(Build.VERSION_CODES.N)
class SpeedTileService : TileService() {

    private val tileScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observerJob: Job? = null

    override fun onStartListening() {
        super.onStartListening()
        observerJob?.cancel()
        observerJob = tileScope.launch {
            VpnStateHolder.connectionState.collect { state ->
                updateTile(state)
            }
        }
    }

    override fun onStopListening() {
        observerJob?.cancel()
        observerJob = null
        super.onStopListening()
    }

    override fun onDestroy() {
        tileScope.cancel()
        super.onDestroy()
    }

    override fun onClick() {
        super.onClick()
        val state = VpnStateHolder.connectionState.value
        if (state.isTransitioning) return

        if (state.isActive) {
            startService(SpeedControlVpnService.stopServiceIntent(this))
            return
        }

        tileScope.launch {
            val app = application as? SpeedInternetApplication
            val acceptedDisclosure = app?.preferencesRepository?.preferencesFlow?.first()?.hasAcceptedVpnDisclosure == true
            val prepareIntent = VpnService.prepare(this@SpeedTileService)

            if (acceptedDisclosure && prepareIntent == null) {
                runCatching {
                    ContextCompat.startForegroundService(
                        this@SpeedTileService,
                        SpeedControlVpnService.startServiceIntent(this@SpeedTileService),
                    )
                }
            } else {
                val launchIntent = Intent(this@SpeedTileService, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(MainActivity.EXTRA_START_VPN_ON_LAUNCH, true)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    val pending = PendingIntent.getActivity(
                        this@SpeedTileService,
                        10,
                        launchIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    )
                    startActivityAndCollapse(pending)
                } else {
                    startActivityAndCollapseLegacy(launchIntent)
                }
            }
        }
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun startActivityAndCollapseLegacy(intent: Intent) {
        @Suppress("DEPRECATION")
        startActivityAndCollapse(intent)
    }

    private fun updateTile(state: VpnConnectionState) {
        val tile = qsTile ?: return
        val appLanguage = (application as? SpeedInternetApplication)
            ?.preferencesState?.value?.appLanguage ?: AppLanguage.SYSTEM
        val localized = createLocalizedContext(appLanguage)
        tile.label = localized.getString(R.string.tile_speed_control)
        when (state) {
            is VpnConnectionState.Connected -> {
                tile.state = Tile.STATE_ACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val unlimited = localized.getString(R.string.label_unlimited)
                    tile.subtitle = SpeedFormatter.formatRate(
                        state.activeDownloadLimitBytesPerSec,
                        SpeedUnit.MBPS,
                        unlimited,
                    )
                }
            }

            is VpnConnectionState.Connecting,
            is VpnConnectionState.Disconnecting,
            -> {
                tile.state = Tile.STATE_UNAVAILABLE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = localized.getString(
                        if (state is VpnConnectionState.Connecting) {
                            R.string.status_connecting
                        } else {
                            R.string.status_disconnecting
                        },
                    )
                }
            }

            is VpnConnectionState.Disconnected,
            is VpnConnectionState.Error,
            -> {
                tile.state = Tile.STATE_INACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = localized.getString(R.string.status_disconnected)
                }
            }
        }
        tile.updateTile()
    }
}
