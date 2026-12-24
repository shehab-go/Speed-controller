package com.shehabgo.speedinternet.feature.profiles

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.VpnService
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.content.ContextCompat
import com.shehabgo.speedinternet.MainActivity
import com.shehabgo.speedinternet.R
import com.shehabgo.speedinternet.SpeedInternetApplication
import com.shehabgo.speedinternet.core.data.SpeedPreferencesRepository
import com.shehabgo.speedinternet.core.model.AppPreferences
import com.shehabgo.speedinternet.core.model.NetworkTransport
import com.shehabgo.speedinternet.core.model.SpeedFormatter
import com.shehabgo.speedinternet.core.model.VpnConnectionState
import com.shehabgo.speedinternet.core.model.createLocalizedContext
import com.shehabgo.speedinternet.core.network.SpeedControlVpnService
import com.shehabgo.speedinternet.core.network.StandbyNotificationManager
import com.shehabgo.speedinternet.core.network.VpnStateHolder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

internal data class TileDisplayLabels(
    val title: String,
    val unlimited: String,
    val blocked: String,
    val blockedActive: String,
    val connecting: String,
    val disconnecting: String,
    val idleWithLimit: (String) -> String,
)

internal data class TileDisplayState(
    val isActive: Boolean,
    val isUnavailable: Boolean,
    val label: String,
    val subtitle: String,
)

internal fun resolveTileDisplayState(
    connectionState: VpnConnectionState,
    prefs: AppPreferences,
    transport: NetworkTransport,
    labels: TileDisplayLabels,
): TileDisplayState {
    return when (connectionState) {
        is VpnConnectionState.Connected -> {
            val isBlocked = connectionState.activeDownloadLimitBytesPerSec ==
                com.shehabgo.speedinternet.core.model.SpeedUnit.BLOCKED ||
                connectionState.activeUploadLimitBytesPerSec ==
                com.shehabgo.speedinternet.core.model.SpeedUnit.BLOCKED
            val subtitle = if (isBlocked) {
                labels.blockedActive
            } else {
                SpeedFormatter.formatRate(
                    bytesPerSec = connectionState.activeDownloadLimitBytesPerSec,
                    unit = prefs.preferredUnit,
                    unlimitedLabel = labels.unlimited,
                    blockedLabel = labels.blocked,
                )
            }
            TileDisplayState(
                isActive = true,
                isUnavailable = false,
                label = labels.title,
                subtitle = subtitle,
            )
        }

        is VpnConnectionState.Connecting -> TileDisplayState(
            isActive = false,
            isUnavailable = true,
            label = labels.title,
            subtitle = labels.connecting,
        )

        is VpnConnectionState.Disconnecting -> TileDisplayState(
            isActive = false,
            isUnavailable = true,
            label = labels.title,
            subtitle = labels.disconnecting,
        )

        is VpnConnectionState.Disconnected,
        is VpnConnectionState.Error,
        -> {
            val savedLimit = StandbyNotificationManager.resolveSavedLimit(prefs, transport)
            val rateText = SpeedFormatter.formatRate(
                bytesPerSec = savedLimit.downloadBytesPerSec,
                unit = prefs.preferredUnit,
                unlimitedLabel = labels.unlimited,
                blockedLabel = labels.blocked,
            )
            // Isolate LTR numeric+unit tokens (e.g., "1 Mbps") so mixed Arabic/LTR Quick Settings
            // tiles never scramble "متوقف · 1 Mbps" into "1 · متوقف Mbps".
            val isolatedRate = if (rateText.any { it.isDigit() }) "\u2066$rateText\u2069" else rateText
            TileDisplayState(
                isActive = false,
                isUnavailable = false,
                label = labels.title,
                subtitle = labels.idleWithLimit(isolatedRate),
            )
        }
    }
}

class SpeedTileService : TileService() {

    private val tileScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observerJob: Job? = null

    private fun repository(): SpeedPreferencesRepository {
        return (application as? SpeedInternetApplication)?.preferencesRepository
            ?: SpeedPreferencesRepository(applicationContext)
    }

    override fun onTileAdded() {
        super.onTileAdded()
        val repo = repository()
        persistScope.launch { runCatching { repo.setQuickTileAdded(true) } }
    }

    override fun onTileRemoved() {
        super.onTileRemoved()
        val repo = repository()
        persistScope.launch { runCatching { repo.setQuickTileAdded(false) } }
    }

    override fun onStartListening() {
        super.onStartListening()
        observerJob?.cancel()
        val repo = repository()
        observerJob = tileScope.launch {
            combine(
                repo.preferencesFlow,
                VpnStateHolder.connectionState,
                VpnStateHolder.physicalTransport,
            ) { prefs, state, transport -> Triple(prefs, state, transport) }
                .collect { (prefs, state, transport) ->
                    updateTile(state, prefs, transport)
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
        if (isLocked) {
            unlockAndRun { performToggle() }
        } else {
            performToggle()
        }
    }

    private fun performToggle() {
        val state = VpnStateHolder.connectionState.value
        if (state.isTransitioning) return

        if (state.isActive) {
            startService(SpeedControlVpnService.stopServiceIntent(this))
            return
        }

        tileScope.launch {
            val acceptedDisclosure = runCatching {
                repository().preferencesFlow.first().hasAcceptedVpnDisclosure
            }.getOrDefault(false)
            val prepareIntent = runCatching { VpnService.prepare(this@SpeedTileService) }.getOrNull()

            if (acceptedDisclosure && prepareIntent == null) {
                runCatching {
                    ContextCompat.startForegroundService(
                        this@SpeedTileService,
                        SpeedControlVpnService.startServiceIntent(this@SpeedTileService),
                    )
                }.onFailure {
                    openMainActivityToStart()
                }
            } else {
                openMainActivityToStart()
            }
        }
    }

    private fun openMainActivityToStart() {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_START_VPN_ON_LAUNCH, true)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pending = PendingIntent.getActivity(
                this,
                10,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            startActivityAndCollapse(pending)
        } else {
            startActivityAndCollapseLegacy(launchIntent)
        }
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun startActivityAndCollapseLegacy(intent: Intent) {
        @Suppress("DEPRECATION")
        startActivityAndCollapse(intent)
    }

    private fun updateTile(
        state: VpnConnectionState,
        prefs: AppPreferences,
        transport: NetworkTransport,
    ) {
        val tile = qsTile ?: return
        val localized = createLocalizedContext(prefs.appLanguage)
        val labels = TileDisplayLabels(
            title = localized.getString(R.string.tile_speed_control),
            unlimited = localized.getString(R.string.label_unlimited),
            blocked = localized.getString(R.string.label_blocked_short),
            blockedActive = localized.getString(R.string.tile_subtitle_blocked_active),
            connecting = localized.getString(R.string.tile_subtitle_connecting),
            disconnecting = localized.getString(R.string.tile_subtitle_disconnecting),
            idleWithLimit = { rate -> localized.getString(R.string.tile_subtitle_idle_fmt, rate) },
        )
        val display = resolveTileDisplayState(state, prefs, transport, labels)
        tile.label = display.label
        tile.state = when {
            display.isUnavailable -> Tile.STATE_UNAVAILABLE
            display.isActive -> Tile.STATE_ACTIVE
            else -> Tile.STATE_INACTIVE
        }
        tile.contentDescription = "${display.label}, ${display.subtitle}"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = display.subtitle
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            tile.stateDescription = display.subtitle
        }
        tile.icon = Icon.createWithResource(this, R.drawable.ic_speed)
        tile.updateTile()
    }

    private companion object {
        val persistScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
