package com.shehabgo.speedinternet.core.network

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.shehabgo.speedinternet.MainActivity
import com.shehabgo.speedinternet.R
import com.shehabgo.speedinternet.core.model.AppLanguage
import com.shehabgo.speedinternet.core.model.AppPreferences
import com.shehabgo.speedinternet.core.model.NetworkTransport
import com.shehabgo.speedinternet.core.model.SpeedFormatter
import com.shehabgo.speedinternet.core.model.SpeedLimitConfig
import com.shehabgo.speedinternet.core.model.createLocalizedContext

/**
 * Manages a lightweight, zero-battery standby notification posted ONLY when Speed Control
 * is inactive and the user opted in. Uses no background ForegroundService and a separate
 * notification channel/ID (1002) from the active VPN notification (1001).
 */
object StandbyNotificationManager {

    const val CHANNEL_ID = "speed_control_standby_shortcut"
    const val NOTIFICATION_ID = 1002
    const val ACTION_DISABLE_STANDBY = "com.shehabgo.speedinternet.action.DISABLE_STANDBY_NOTIFICATION"

    private const val REQ_OPEN_APP = 200
    private const val REQ_START_DIRECT = 201
    private const val REQ_START_VIA_ACTIVITY = 202
    private const val REQ_DISABLE = 203

    fun shouldShowStandbyNotification(
        enabled: Boolean,
        hasNotificationPermission: Boolean,
        isVpnActiveOrTransitioning: Boolean,
        hasCompletedOnboarding: Boolean,
    ): Boolean {
        return enabled && hasNotificationPermission && !isVpnActiveOrTransitioning && hasCompletedOnboarding
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun resolveSavedLimit(
        prefs: AppPreferences,
        transport: NetworkTransport,
    ): SpeedLimitConfig {
        if (!prefs.networkProfiles.usePerNetworkProfiles) {
            return prefs.activeLimit
        }
        return when (transport) {
            NetworkTransport.WIFI -> prefs.networkProfiles.wifiLimit
            NetworkTransport.CELLULAR -> prefs.networkProfiles.cellularLimit
            NetworkTransport.OTHER, NetworkTransport.NONE -> prefs.activeLimit
        }
    }

    @SuppressLint("MissingPermission")
    fun sync(
        context: Context,
        prefs: AppPreferences,
        isVpnActiveOrTransitioning: Boolean,
        transport: NetworkTransport = VpnStateHolder.physicalTransport.value,
    ) {
        val appContext = context.applicationContext
        val hasPerm = hasNotificationPermission(appContext)
        if (!shouldShowStandbyNotification(
                enabled = prefs.showStandbyNotification,
                hasNotificationPermission = hasPerm,
                isVpnActiveOrTransitioning = isVpnActiveOrTransitioning,
                hasCompletedOnboarding = prefs.hasCompletedOnboarding,
            )
        ) {
            cancel(appContext)
            return
        }

        val notificationManager =
            appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val localized = appContext.createLocalizedContext(prefs.appLanguage)
        ensureChannel(notificationManager, localized, prefs.appLanguage)

        val limit = resolveSavedLimit(prefs, transport)
        val unlimited = localized.getString(R.string.label_unlimited)
        val blocked = localized.getString(R.string.label_blocked_short)
        val contentText = if (limit.isBlocked) {
            localized.getString(R.string.notif_standby_content_blocked)
        } else {
            val dlText = SpeedFormatter.formatRate(
                bytesPerSec = limit.downloadBytesPerSec,
                unit = prefs.preferredUnit,
                unlimitedLabel = unlimited,
                blockedLabel = blocked,
            )
            localized.getString(R.string.notif_standby_content_fmt, dlText)
        }

        val openAppIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openAppPending = PendingIntent.getActivity(
            appContext,
            REQ_OPEN_APP,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val canStartDirectly = prefs.hasAcceptedVpnDisclosure &&
            runCatching { VpnService.prepare(appContext) == null }.getOrDefault(false)

        val startPending = if (canStartDirectly) {
            val serviceIntent = SpeedControlVpnService.startServiceIntent(appContext)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                PendingIntent.getForegroundService(
                    appContext,
                    REQ_START_DIRECT,
                    serviceIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            } else {
                PendingIntent.getService(
                    appContext,
                    REQ_START_DIRECT,
                    serviceIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            }
        } else {
            val startActivityIntent = Intent(appContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_START_VPN_ON_LAUNCH, true)
            }
            PendingIntent.getActivity(
                appContext,
                REQ_START_VIA_ACTIVITY,
                startActivityIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        val disableIntent = Intent(appContext, StandbyNotificationReceiver::class.java).apply {
            action = ACTION_DISABLE_STANDBY
        }
        val disablePending = PendingIntent.getBroadcast(
            appContext,
            REQ_DISABLE,
            disableIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_speed)
            .setContentTitle(localized.getString(R.string.notif_standby_title))
            .setContentText(contentText)
            .setContentIntent(openAppPending)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(
                R.drawable.ic_power,
                localized.getString(R.string.notif_action_start_short),
                startPending,
            )
            .addAction(
                R.drawable.ic_close,
                localized.getString(R.string.notif_action_hide_short),
                disablePending,
            )
            .build()

        runCatching { notificationManager.notify(NOTIFICATION_ID, notification) }
    }

    fun cancel(context: Context) {
        val manager = context.applicationContext
            .getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        runCatching { manager?.cancel(NOTIFICATION_ID) }
    }

    private fun ensureChannel(
        notificationManager: NotificationManager,
        localized: Context,
        @Suppress("UNUSED_PARAMETER") appLanguage: AppLanguage,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                localized.getString(R.string.notif_standby_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = localized.getString(R.string.notif_standby_channel_desc)
                setShowBadge(false)
            }
            notificationManager.createNotificationChannel(channel)
        }
    }
}
