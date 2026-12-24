package com.shehabgo.speedinternet.core.network

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.InetAddresses
import android.net.IpPrefix
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.PowerManager
import android.service.quicksettings.TileService
import android.system.OsConstants
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.shehabgo.speedinternet.BuildConfig
import com.shehabgo.speedinternet.MainActivity
import com.shehabgo.speedinternet.R
import com.shehabgo.speedinternet.SpeedInternetApplication
import com.shehabgo.speedinternet.core.data.DailyUsageAnalyzer
import com.shehabgo.speedinternet.core.data.DailyUsageHistory
import com.shehabgo.speedinternet.core.model.AppFilterMode
import com.shehabgo.speedinternet.core.model.AppLanguage
import com.shehabgo.speedinternet.core.model.AppPreferences
import com.shehabgo.speedinternet.core.model.NetworkTransport
import com.shehabgo.speedinternet.core.model.PerAppLimitOverride
import com.shehabgo.speedinternet.core.model.SpeedFormatter
import com.shehabgo.speedinternet.core.model.SpeedLimitConfig
import com.shehabgo.speedinternet.core.model.VpnErrorType
import com.shehabgo.speedinternet.core.model.createLocalizedContext
import com.shehabgo.speedinternet.feature.profiles.SpeedTileService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentHashMap

class SpeedControlVpnService : VpnService(), NativeVpnCallback {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val sessionMutex = Mutex()

    private lateinit var networkMonitor: NetworkMonitor
    private lateinit var connectivityManager: ConnectivityManager
    private lateinit var powerManager: PowerManager
    private lateinit var notificationManager: NotificationManager

    private lateinit var openAppPendingIntent: PendingIntent
    private lateinit var stopPendingIntent: PendingIntent
    private lateinit var togglePendingIntent: PendingIntent
    private lateinit var restoreAutoPendingIntent: PendingIntent

    private val isScreenInteractive = MutableStateFlow(true)
    private var screenReceiverRegistered = false
    private val screenStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_ON -> isScreenInteractive.value = true
                Intent.ACTION_SCREEN_OFF -> isScreenInteractive.value = false
            }
        }
    }

    @Volatile
    private var cachedLocalizedLang: AppLanguage? = null
    @Volatile
    private var cachedLocalizedContext: Context? = null
    @Volatile
    private var lastNotificationSignature: String? = null

    @Volatile
    private var latestEffectiveLimit: SpeedLimitConfig = SpeedLimitConfig()

    @Volatile
    private var latestPrefs: AppPreferences = AppPreferences()

    @Volatile
    private var tunInterface: ParcelFileDescriptor? = null

    @Volatile
    private var nativeEngine: NativeVpnEngine? = null

    @Volatile
    private var engineThread: Thread? = null

    private var observerJob: Job? = null
    private var networkReconfigJob: Job? = null
    private var uidMonitorJob: Job? = null
    private var statsJob: Job? = null

    @Volatile
    private var currentStructuralKey: StructuralBuilderKey? = null

    @Volatile
    private var lastObservedNetworkHandle: Long = -1L

    @Volatile
    private var consecutiveRecoveries: Int = 0

    @Volatile
    private var lastEngineStartMs: Long = 0L

    @Volatile
    private var isStopping = false

    @Volatile
    private var isTemporaryUnlimited = false
    private var savedPreUnlimitedConfig: SpeedLimitConfig? = null

    @Volatile
    private var persistedTodayWifiBytes: Long = 0L

    @Volatile
    private var sessionWifiBytes: Long = 0L

    @Volatile
    private var persistedTodayCellularBytes: Long = 0L

    @Volatile
    private var sessionCellularBytes: Long = 0L

    @Volatile
    private var currentBudgetStatus: DataBudgetStatus = DataBudgetStatus()

    @Volatile
    private var latestDailyHistory: DailyUsageHistory = DailyUsageHistory()

    @Volatile
    private var activeUsageDayKey: String = ""

    @Volatile
    private var lastAlertedBudgetStage: Pair<String, DataBudgetStage>? = null

    private val packageUidCache = ConcurrentHashMap<String, Int>()

    private data class AppliedEngineLimitsKey(
        val downloadBps: Long,
        val uploadBps: Long,
        val blockQuicUdp443: Boolean,
        val perAppOverrides: List<PerAppLimitOverride>,
    )

    @Volatile
    private var lastAppliedEngineLimitsKey: AppliedEngineLimitsKey? = null

    private fun resolvePackageUid(pkg: String): Int? {
        packageUidCache[pkg]?.let { cached ->
            return if (cached >= 0) cached else null
        }
        val uid = runCatching {
            packageManager.getApplicationInfo(pkg, 0).uid
        }.getOrDefault(-1)
        packageUidCache[pkg] = uid
        return if (uid >= 0) uid else null
    }

    private data class StructuralBuilderKey(
        val filterMode: AppFilterMode,
        val selectedPackages: Set<String>,
        val markVpnAsMetered: Boolean,
        val hasIpv6: Boolean,
        val dnsSignature: List<String>,
    )

    private fun buildStructuralKey(
        prefs: AppPreferences,
        snapshot: ActiveNetworkSnapshot,
    ): StructuralBuilderKey {
        val dnsSignature = ActiveNetworkSelector.resolveTunDnsServers(
            physicalDns = snapshot.dnsServers,
            hasIpv6 = snapshot.hasIpv6,
        ).mapNotNull { it.hostAddress }
        return StructuralBuilderKey(
            filterMode = prefs.filterMode,
            selectedPackages = prefs.selectedPackages,
            markVpnAsMetered = prefs.markVpnAsMetered,
            hasIpv6 = snapshot.hasIpv6,
            dnsSignature = dnsSignature,
        )
    }

    override fun onCreate() {
        super.onCreate()
        networkMonitor = (application as? SpeedInternetApplication)?.networkMonitor
            ?: NetworkMonitor(applicationContext)
        connectivityManager = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        openAppPendingIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        stopPendingIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, SpeedControlVpnService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        togglePendingIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, SpeedControlVpnService::class.java).apply { action = ACTION_TOGGLE_UNLIMITED },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        restoreAutoPendingIntent = PendingIntent.getService(
            this,
            4,
            Intent(this, SpeedControlVpnService::class.java).apply { action = ACTION_RESTORE_AUTO_MODE },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        isScreenInteractive.value = powerManager.isInteractive
        val screenFilter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        ContextCompat.registerReceiver(
            this,
            screenStateReceiver,
            screenFilter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        screenReceiverRegistered = true

        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (BuildConfig.DEBUG) {
            Log.i(TAG, "onStartCommand: action = ${intent?.action}")
        }
        when (intent?.action) {
            ACTION_STOP -> {
                serviceScope.launch { stopVpnSession(errorType = null) }
                return START_NOT_STICKY
            }

            ACTION_TOGGLE_UNLIMITED -> {
                toggleUnlimitedLimit()
                return START_STICKY
            }

            ACTION_EXTEND_BUDGET_100MB -> {
                extendActiveBudgetBonus(100)
                return START_STICKY
            }

            ACTION_RESTORE_AUTO_MODE -> {
                val app = application as? SpeedInternetApplication
                serviceScope.launch {
                    runCatching { app?.preferencesRepository?.restoreAutoPersonalMode() }
                }
                return START_STICKY
            }

            ACTION_START, null -> {
                startOrRestartSession()
                return START_STICKY
            }
        }
        return START_STICKY
    }

    override fun onRevoke() {
        // Do not call super.onRevoke() immediately; it calls stopSelf() synchronously,
        // which can trigger onDestroy() and cancel serviceScope before stopVpnSession
        // records VpnErrorType.REVOKED_BY_SYSTEM_OR_OTHER_VPN and shuts down cleanly.
        serviceScope.launch {
            stopVpnSession(errorType = VpnErrorType.REVOKED_BY_SYSTEM_OR_OTHER_VPN)
        }
    }

    override fun onDestroy() {
        val wasStopping = isStopping
        isStopping = true
        observerJob?.cancel()
        networkReconfigJob?.cancel()
        uidMonitorJob?.cancel()
        statsJob?.cancel()
        // Non-blocking teardown on main thread; NativeVpnEngine.destroy() defers nativeDestroy
        // to the engine thread's finally block if nativeRun is still exiting.
        val engine = nativeEngine
        nativeEngine = null
        engine?.stop()
        runCatching { tunInterface?.close() }
        tunInterface = null
        engineThread = null
        engine?.destroy()
        if (!wasStopping && VpnStateHolder.connectionState.value.isActive) {
            VpnStateHolder.setDisconnected()
        }
        if (screenReceiverRegistered) {
            runCatching { unregisterReceiver(screenStateReceiver) }
            screenReceiverRegistered = false
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun protectSocket(fd: Int): Boolean = protect(fd)

    override fun resolveConnectionUid(
        protocol: Int,
        srcIp: String,
        srcPort: Int,
        dstIp: String,
        dstPort: Int,
    ): Int {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return -1
        }
        if (srcIp.isBlank() || dstIp.isBlank() || srcPort <= 0 || dstPort <= 0) {
            return -1
        }
        return try {
            val osProto = when (protocol) {
                6 -> OsConstants.IPPROTO_TCP
                17 -> OsConstants.IPPROTO_UDP
                else -> protocol
            }
            val parsedSrc = InetAddresses.parseNumericAddress(srcIp)
            val parsedDst = InetAddresses.parseNumericAddress(dstIp)
            connectivityManager.getConnectionOwnerUid(
                osProto,
                InetSocketAddress(parsedSrc, srcPort),
                InetSocketAddress(parsedDst, dstPort),
            )
        } catch (_: SecurityException) {
            -1
        } catch (_: IllegalArgumentException) {
            -1
        }
    }

    private fun startOrRestartSession() {
        val app = application as SpeedInternetApplication
        serviceScope.launch {
            sessionMutex.withLock {
                if (nativeEngine != null) return@withLock
                isStopping = false
                VpnStateHolder.setConnecting()

                val prefs = app.preferencesRepository.preferencesFlow.first()
                val snapshot = networkMonitor.currentActiveNetworkSnapshot()
                val transport = snapshot.transport
                VpnStateHolder.setPhysicalTransport(transport)

                val todayKey = DailyUsageAnalyzer.dayKeyForEpochMs(System.currentTimeMillis())
                val todayHistory = runCatching {
                    app.dailyUsageStore.historyFlow.first()
                }.getOrNull() ?: DailyUsageHistory()
                activeUsageDayKey = todayKey
                latestDailyHistory = todayHistory
                persistedTodayWifiBytes = todayHistory.wifiBytesByDay[todayKey] ?: 0L
                persistedTodayCellularBytes = todayHistory.cellularBytesByDay[todayKey] ?: 0L
                sessionWifiBytes = 0L
                sessionCellularBytes = 0L
                currentBudgetStatus = evaluateBudgetForTransport(prefs, transport, 0L)
                VpnStateHolder.setDataBudgetStatus(currentBudgetStatus)

                val effectiveLimit = resolveEffectiveLimit(prefs, transport)
                latestEffectiveLimit = effectiveLimit
                latestPrefs = prefs
                if (BuildConfig.DEBUG) {
                    Log.i(
                        TAG,
                        "Starting VPN session: transport=$transport, DL=${effectiveLimit.downloadBytesPerSec} B/s, UL=${effectiveLimit.uploadBytesPerSec} B/s",
                    )
                }
                val foregroundStarted = promoteToForeground(effectiveLimit, prefs)
                if (!foregroundStarted) {
                    Log.e(TAG, "Failed to start foreground service")
                    VpnStateHolder.setError(VpnErrorType.FOREGROUND_START_NOT_ALLOWED)
                    stopSelf()
                    return@withLock
                }

                // If VPN permission was revoked while the app was dead and user tapped the standby
                // notification's direct-start action, stop cleanly after startForeground() and
                // refresh the standby notification so its next tap opens MainActivity for consent.
                if (runCatching { VpnService.prepare(this@SpeedControlVpnService) != null }.getOrDefault(false)) {
                    VpnStateHolder.setError(VpnErrorType.PERMISSION_DENIED)
                    stopSelfGracefully()
                    return@withLock
                }

                val pfd = establishTunInterface(prefs, snapshot)
                if (pfd == null) {
                    Log.e(TAG, "Failed to establish TUN interface")
                    VpnStateHolder.setError(VpnErrorType.TUN_ESTABLISH_FAILED)
                    stopSelfGracefully()
                    return@withLock
                }
                if (BuildConfig.DEBUG) {
                    Log.i(TAG, "TUN interface established successfully with fd=${pfd.fd}, mtu=$VPN_MTU, ipv6=${snapshot.hasIpv6}")
                }

                tunInterface = pfd
                packageUidCache.clear()
                lastAppliedEngineLimitsKey = null
                currentStructuralKey = buildStructuralKey(prefs, snapshot)
                lastObservedNetworkHandle = snapshot.networkHandle
                lastEngineStartMs = System.currentTimeMillis()
                consecutiveRecoveries = 0

                val engine = try {
                    NativeVpnEngine(this@SpeedControlVpnService)
                } catch (_: UnsatisfiedLinkError) {
                    runCatching { pfd.close() }
                    tunInterface = null
                    VpnStateHolder.setError(VpnErrorType.NATIVE_ENGINE_FAILED)
                    stopSelfGracefully()
                    return@withLock
                }

                nativeEngine = engine
                engine.setSessionUidTrackingEnabled(Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
                val perAppOverrides = buildPerAppOverrides(prefs, transport)
                val effectiveQuic = SmartModePolicy.resolveEffectiveVideoSaver(prefs, transport)
                lastAppliedEngineLimitsKey = AppliedEngineLimitsKey(
                    downloadBps = effectiveLimit.downloadBytesPerSec,
                    uploadBps = effectiveLimit.uploadBytesPerSec,
                    blockQuicUdp443 = effectiveQuic,
                    perAppOverrides = perAppOverrides,
                )
                engine.updateLimits(
                    globalDownloadBps = effectiveLimit.downloadBytesPerSec,
                    globalUploadBps = effectiveLimit.uploadBytesPerSec,
                    blockQuicUdp443 = effectiveQuic,
                    perAppOverrides = perAppOverrides,
                )

                val tunFd = pfd.fd
                val worker = Thread(
                    {
                        val exitCode = engine.run(tunFd, VPN_MTU)
                        if (!isStopping && nativeEngine === engine) {
                            handleUnexpectedEngineExit(engine, exitCode)
                        }
                    },
                    "SpeedVpnEngineLoop",
                )
                engineThread = worker
                worker.start()

                VpnStateHolder.setConnected(
                    connectedSinceEpochMs = System.currentTimeMillis(),
                    transport = transport,
                    downloadLimitBytesPerSec = effectiveLimit.downloadBytesPerSec,
                    uploadLimitBytesPerSec = effectiveLimit.uploadBytesPerSec,
                )
                requestTileUpdate()

                startLiveObservers(app)
                startUidMonitorObserver(engine)
                startStatsPolling(engine)
            }
        }
    }

    private fun handleUnexpectedEngineExit(failedEngine: NativeVpnEngine, exitCode: Int) {
        serviceScope.launch {
            if (isStopping || nativeEngine !== failedEngine) return@launch
            if (runCatching { VpnService.prepare(this@SpeedControlVpnService) != null }.getOrDefault(false)) {
                Log.w(TAG, "VPN permission revoked during engine exit (code=$exitCode)")
                stopVpnSession(
                    errorType = VpnErrorType.REVOKED_BY_SYSTEM_OR_OTHER_VPN,
                    expectedEngine = failedEngine,
                )
                return@launch
            }
            val uptimeMs = System.currentTimeMillis() - lastEngineStartMs
            if (uptimeMs >= RECOVERY_RESET_UPTIME_MS) {
                consecutiveRecoveries = 0
            }
            if (consecutiveRecoveries < MAX_CONSECUTIVE_RECOVERIES) {
                consecutiveRecoveries += 1
                Log.w(TAG, "Native engine exited unexpectedly (code=$exitCode, uptime=${uptimeMs}ms); self-healing attempt $consecutiveRecoveries/$MAX_CONSECUTIVE_RECOVERIES")
                delay(RECOVERY_BACKOFF_MS)
                if (isStopping || nativeEngine !== failedEngine) return@launch
                val recoverySnapshot = networkMonitor.currentActiveNetworkSnapshot()
                reconfigureTun(latestPrefs, recoverySnapshot, force = true)
            } else {
                Log.e(TAG, "Native engine failed after $MAX_CONSECUTIVE_RECOVERIES recovery attempts (code=$exitCode)")
                stopVpnSession(
                    errorType = VpnErrorType.NATIVE_ENGINE_FAILED,
                    expectedEngine = failedEngine,
                )
            }
        }
    }

    private fun startLiveObservers(app: SpeedInternetApplication) {
        observerJob?.cancel()
        observerJob = serviceScope.launch {
            var lastObservedLimit: SpeedLimitConfig? = null
            combine(
                app.preferencesRepository.preferencesFlow,
                networkMonitor.activeNetworkFlow,
            ) { prefs, snapshot -> prefs to snapshot }
                .collect { (prefs, snapshot) ->
                    val transport = snapshot.transport
                    if (SmartModePolicy.isModeEnforcedOn(prefs, transport) ||
                        (lastObservedLimit != null && lastObservedLimit != prefs.activeLimit)
                    ) {
                        isTemporaryUnlimited = false
                        savedPreUnlimitedConfig = null
                    }
                    lastObservedLimit = prefs.activeLimit

                    VpnStateHolder.setPhysicalTransport(transport)
                    val desiredKey = buildStructuralKey(prefs, snapshot)
                    val existingKey = currentStructuralKey

                    // 1. User-driven structural change (filter mode, excluded/included apps, metered flag)
                    val userStructuralChanged = existingKey != null && (
                        desiredKey.filterMode != existingKey.filterMode ||
                            desiredKey.selectedPackages != existingKey.selectedPackages ||
                            desiredKey.markVpnAsMetered != existingKey.markVpnAsMetered
                        )
                    if (userStructuralChanged) {
                        networkReconfigJob?.cancel()
                        reconfigureTun(prefs, snapshot)
                        return@collect
                    }

                    // 2. Physical network tracking, underlying-network binding, DNS/IPv6 sync & stale socket reset
                    if (snapshot.network == null) {
                        // Offline momentarily: keep TUN alive, cancel any pending rebuild, wait for recovery
                        lastObservedNetworkHandle = 0L
                        networkReconfigJob?.cancel()
                    } else {
                        runCatching { setUnderlyingNetworks(arrayOf(snapshot.network)) }
                        val networkChanged = lastObservedNetworkHandle != -1L &&
                            snapshot.networkHandle != lastObservedNetworkHandle
                        lastObservedNetworkHandle = snapshot.networkHandle

                        val networkStructuralChanged = existingKey != null && (
                            desiredKey.hasIpv6 != existingKey.hasIpv6 ||
                                desiredKey.dnsSignature != existingKey.dnsSignature
                            )
                        if (networkStructuralChanged) {
                            if (networkChanged) {
                                nativeEngine?.resetConnections()
                            }
                            networkReconfigJob?.cancel()
                            networkReconfigJob = serviceScope.launch {
                                delay(NETWORK_RECONFIG_DEBOUNCE_MS)
                                if (isStopping || nativeEngine == null) return@launch
                                val freshSnapshot = networkMonitor.currentActiveNetworkSnapshot()
                                if (freshSnapshot.network != null) {
                                    reconfigureTun(latestPrefs, freshSnapshot)
                                }
                            }
                        } else if (networkChanged) {
                            // Same DNS & IPv6 family (e.g. Wi-Fi A -> Wi-Fi B or offline -> online):
                            // flush dead sockets immediately without tearing down tun0.
                            networkReconfigJob?.cancel()
                            nativeEngine?.resetConnections()
                        }
                    }

                    val effective = resolveEffectiveLimit(prefs, transport)
                    latestEffectiveLimit = effective
                    latestPrefs = prefs
                    val nextBudget = evaluateBudgetForTransport(prefs, transport, 0L)
                    currentBudgetStatus = nextBudget
                    VpnStateHolder.setDataBudgetStatus(nextBudget)
                    val perAppOverrides = buildPerAppOverrides(prefs, transport)
                    val effectiveQuic = SmartModePolicy.resolveEffectiveVideoSaver(prefs, transport)
                    val nextLimitsKey = AppliedEngineLimitsKey(
                        downloadBps = effective.downloadBytesPerSec,
                        uploadBps = effective.uploadBytesPerSec,
                        blockQuicUdp443 = effectiveQuic,
                        perAppOverrides = perAppOverrides,
                    )
                    if (nextLimitsKey != lastAppliedEngineLimitsKey) {
                        lastAppliedEngineLimitsKey = nextLimitsKey
                        nativeEngine?.updateLimits(
                            globalDownloadBps = effective.downloadBytesPerSec,
                            globalUploadBps = effective.uploadBytesPerSec,
                            blockQuicUdp443 = effectiveQuic,
                            perAppOverrides = perAppOverrides,
                        )
                    }
                    VpnStateHolder.updateActiveConnectedLimits(
                        transport = transport,
                        downloadLimitBytesPerSec = effective.downloadBytesPerSec,
                        uploadLimitBytesPerSec = effective.uploadBytesPerSec,
                    )
                    updateNotification(effective, prefs, forceRebuild = false)
                }
        }
    }

    private suspend fun reconfigureTun(
        prefs: AppPreferences,
        snapshot: ActiveNetworkSnapshot,
        force: Boolean = false,
    ) {
        val transport = snapshot.transport
        sessionMutex.withLock {
            if (isStopping || nativeEngine == null) return@withLock
            val desiredKey = buildStructuralKey(prefs, snapshot)
            if (!force && currentStructuralKey == desiredKey) {
                if (snapshot.network != null) {
                    runCatching { setUnderlyingNetworks(arrayOf(snapshot.network)) }
                }
                return@withLock
            }
            uidMonitorJob?.cancel()
            statsJob?.cancel()

            val stoppedCleanly = stopEngineOnly()
            if (!stoppedCleanly) {
                Log.e(TAG, "Previous native engine thread did not exit before TUN reconfigure")
                stopVpnSessionLocked(VpnErrorType.NATIVE_ENGINE_FAILED)
                return@withLock
            }

            val pfd = establishTunInterface(prefs, snapshot)
            if (pfd == null) {
                stopVpnSessionLocked(VpnErrorType.TUN_ESTABLISH_FAILED)
                return@withLock
            }
            tunInterface = pfd
            currentStructuralKey = desiredKey
            lastObservedNetworkHandle = snapshot.networkHandle
            lastEngineStartMs = System.currentTimeMillis()

            val engine = try {
                NativeVpnEngine(this@SpeedControlVpnService)
            } catch (_: UnsatisfiedLinkError) {
                runCatching { pfd.close() }
                tunInterface = null
                stopVpnSessionLocked(VpnErrorType.NATIVE_ENGINE_FAILED)
                return@withLock
            }

            nativeEngine = engine
            engine.setSessionUidTrackingEnabled(Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
            val effective = resolveEffectiveLimit(prefs, transport)
            latestEffectiveLimit = effective
            latestPrefs = prefs
            val perAppOverrides = buildPerAppOverrides(prefs, transport)
            val effectiveQuic = SmartModePolicy.resolveEffectiveVideoSaver(prefs, transport)
            lastAppliedEngineLimitsKey = AppliedEngineLimitsKey(
                downloadBps = effective.downloadBytesPerSec,
                uploadBps = effective.uploadBytesPerSec,
                blockQuicUdp443 = effectiveQuic,
                perAppOverrides = perAppOverrides,
            )
            engine.updateLimits(
                globalDownloadBps = effective.downloadBytesPerSec,
                globalUploadBps = effective.uploadBytesPerSec,
                blockQuicUdp443 = effectiveQuic,
                perAppOverrides = perAppOverrides,
            )

            val tunFd = pfd.fd
            val worker = Thread(
                {
                    val exitCode = engine.run(tunFd, VPN_MTU)
                    if (!isStopping && nativeEngine === engine) {
                        handleUnexpectedEngineExit(engine, exitCode)
                    }
                },
                "SpeedVpnEngineLoop",
            )
            engineThread = worker
            worker.start()

            VpnStateHolder.updateActiveConnectedLimits(
                transport = transport,
                downloadLimitBytesPerSec = effective.downloadBytesPerSec,
                uploadLimitBytesPerSec = effective.uploadBytesPerSec,
            )
            updateNotification(effective, prefs)
            startUidMonitorObserver(engine)
            startStatsPolling(engine)
        }
    }

    private fun startUidMonitorObserver(engine: NativeVpnEngine) {
        uidMonitorJob?.cancel()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            engine.setUidMonitoringEnabled(false)
            return
        }
        uidMonitorJob = serviceScope.launch {
            combine(
                isScreenInteractive,
                VpnStateHolder.isUidMonitorObserved,
            ) { interactive, observed -> interactive && observed }
                .collect { enabled ->
                    engine.setUidMonitoringEnabled(enabled)
                }
        }
    }

    private fun startStatsPolling(engine: NativeVpnEngine) {
        statsJob?.cancel()
        statsJob = serviceScope.launch {
            val statsBuffer = LongArray(NativeVpnEngine.STATS_ARRAY_SIZE)
            val uidStatsBuffer = LongArray(
                NativeVpnEngine.MAX_UID_TRAFFIC_ENTRIES * NativeVpnEngine.UID_TRAFFIC_STRIDE,
            )
            val uidTracker = UidTrafficTracker(excludedUid = android.os.Process.myUid())
            val supportsUidMonitor = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
            var wasMonitoringUid = false
            val screenOffBaseline = HashMap<Int, Long>()
            var pendingScreenOffDelta = false
            val myUid = android.os.Process.myUid()
            var lastRx = 0L
            var lastTx = 0L
            var lastSampleTimeNs = System.nanoTime()
            var notifTick = 0

            while (isActive && !isStopping) {
                // Suspend cleanly with zero CPU wakeups while the screen is turned off
                if (!isScreenInteractive.value) {
                    wasMonitoringUid = false
                    if (supportsUidMonitor) {
                        screenOffBaseline.clear()
                        val preCount = engine.readUidTrafficStats(uidStatsBuffer)
                        val safePre = preCount.coerceAtMost(uidStatsBuffer.size / NativeVpnEngine.UID_TRAFFIC_STRIDE)
                        for (i in 0 until safePre) {
                            val base = i * NativeVpnEngine.UID_TRAFFIC_STRIDE
                            val uid = uidStatsBuffer[base].toInt()
                            if (uid >= 0 && uid != myUid) {
                                screenOffBaseline[uid] =
                                    uidStatsBuffer[base + 1].coerceAtLeast(0L) +
                                    uidStatsBuffer[base + 2].coerceAtLeast(0L)
                            }
                        }
                        pendingScreenOffDelta = true
                    }
                    val screenOffPrefs = latestPrefs
                    val screenOffTransport = VpnStateHolder.physicalTransport.value
                    val hasActiveBudget = screenOffPrefs.budgetConfigFor(screenOffTransport).isEnabled
                    if (hasActiveBudget) {
                        val wokeUp = withTimeoutOrNull(SCREEN_OFF_BUDGET_POLL_MS) {
                            isScreenInteractive.first { it }
                            true
                        } == true
                        if (!wokeUp && engine.readStats(statsBuffer)) {
                            val totalRxBg = statsBuffer[0].coerceAtLeast(0L)
                            val totalTxBg = statsBuffer[1].coerceAtLeast(0L)
                            val bgDelta = ((totalRxBg - lastRx).coerceAtLeast(0L)) +
                                ((totalTxBg - lastTx).coerceAtLeast(0L))
                            lastRx = totalRxBg
                            lastTx = totalTxBg
                            lastSampleTimeNs = System.nanoTime()
                            checkMidnightRollover()
                            if (bgDelta > 0L) {
                                when (screenOffTransport) {
                                    NetworkTransport.WIFI -> sessionWifiBytes += bgDelta
                                    NetworkTransport.CELLULAR -> sessionCellularBytes += bgDelta
                                    else -> Unit
                                }
                            }
                            evaluateAndEnforceBudget(engine, screenOffPrefs, screenOffTransport, 0L)
                            continue
                        }
                    } else {
                        isScreenInteractive.first { it }
                    }
                    // Re-baseline counters on wake so screen-off downloads don't cause an artificial rate spike
                    if (engine.readStats(statsBuffer)) {
                        lastRx = statsBuffer[0].coerceAtLeast(0L)
                        lastTx = statsBuffer[1].coerceAtLeast(0L)
                        lastSampleTimeNs = System.nanoTime()
                    }
                    if (supportsUidMonitor && VpnStateHolder.isUidMonitorObserved.value) {
                        val count = engine.readUidTrafficStats(uidStatsBuffer)
                        uidTracker.rebaseline(uidStatsBuffer, count)
                    }
                    continue
                }

                delay(STATS_POLL_INTERVAL_MS)
                if (!isScreenInteractive.value) continue
                if (!engine.readStats(statsBuffer)) continue

                val nowNs = System.nanoTime()
                val elapsedSec = ((nowNs - lastSampleTimeNs).coerceAtLeast(1L)) / 1_000_000_000.0
                lastSampleTimeNs = nowNs

                val totalRx = statsBuffer[0].coerceAtLeast(0L)
                val totalTx = statsBuffer[1].coerceAtLeast(0L)
                val activeTcp = statsBuffer[2].toInt().coerceAtLeast(0)
                val activeUdp = statsBuffer[3].toInt().coerceAtLeast(0)
                val droppedUdp = statsBuffer[4].coerceAtLeast(0L)

                val rxDelta = (totalRx - lastRx).coerceAtLeast(0L)
                val txDelta = (totalTx - lastTx).coerceAtLeast(0L)
                lastRx = totalRx
                lastTx = totalTx

                val dlRate = (rxDelta / elapsedSec).toLong()
                val ulRate = (txDelta / elapsedSec).toLong()

                checkMidnightRollover()
                val currentTransport = VpnStateHolder.physicalTransport.value
                val totalDelta = rxDelta + txDelta
                if (totalDelta > 0L) {
                    when (currentTransport) {
                        NetworkTransport.WIFI -> sessionWifiBytes += totalDelta
                        NetworkTransport.CELLULAR -> sessionCellularBytes += totalDelta
                        else -> Unit
                    }
                }
                val livePrefs = latestPrefs
                evaluateAndEnforceBudget(engine, livePrefs, currentTransport, dlRate + ulRate)

                val monitoringUidNow = supportsUidMonitor && VpnStateHolder.isUidMonitorObserved.value
                val activeUidTraffic = if (monitoringUidNow) {
                    val count = engine.readUidTrafficStats(uidStatsBuffer)
                    if (pendingScreenOffDelta) {
                        pendingScreenOffDelta = false
                        val safePost = count.coerceAtMost(uidStatsBuffer.size / NativeVpnEngine.UID_TRAFFIC_STRIDE)
                        val deltas = HashMap<Int, Long>()
                        for (i in 0 until safePost) {
                            val base = i * NativeVpnEngine.UID_TRAFFIC_STRIDE
                            val uid = uidStatsBuffer[base].toInt()
                            if (uid < 0 || uid == myUid) continue
                            val nowTotal = uidStatsBuffer[base + 1].coerceAtLeast(0L) +
                                uidStatsBuffer[base + 2].coerceAtLeast(0L)
                            val beforeTotal = screenOffBaseline[uid] ?: 0L
                            val delta = (nowTotal - beforeTotal).coerceAtLeast(0L)
                            if (delta > 0L) {
                                deltas[uid] = delta
                            }
                        }
                        if (deltas.isNotEmpty()) {
                            VpnStateHolder.recordScreenOffDrains(deltas)
                        }
                    }
                    if (!wasMonitoringUid) {
                        wasMonitoringUid = true
                        // Re-baseline cumulative counters accumulated in the background so returning to
                        // Dashboard never produces a fake speed spike while still surfacing full session totals.
                        uidTracker.rebaseline(uidStatsBuffer, count)
                    }
                    uidTracker.sample(
                        rawTriples = uidStatsBuffer,
                        count = count,
                        elapsedSec = elapsedSec,
                        nowMs = nowNs / 1_000_000L,
                    )
                } else {
                    if (wasMonitoringUid) {
                        wasMonitoringUid = false
                        uidTracker.clear()
                    }
                    emptyList()
                }

                if (BuildConfig.DEBUG && (rxDelta > 0L || txDelta > 0L || activeTcp > 0 || activeUdp > 0)) {
                    Log.d(
                        TAG,
                        "Traffic sample: DL=$dlRate B/s, UL=$ulRate B/s, totalRx=$totalRx, totalTx=$totalTx, TCP=$activeTcp, UDP=$activeUdp, droppedUDP=$droppedUdp, uids=${activeUidTraffic.size}",
                    )
                }

                VpnStateHolder.recordStatsSample(
                    downloadSpeedBytesPerSec = dlRate,
                    uploadSpeedBytesPerSec = ulRate,
                    totalDownloadedBytes = totalRx,
                    totalUploadedBytes = totalTx,
                    activeTcpSessions = activeTcp,
                    activeUdpSessions = activeUdp,
                    droppedUdpPackets = droppedUdp,
                    activeUidTraffic = activeUidTraffic,
                )

                notifTick += 1
                if (notifTick % LIVE_NOTIF_EVERY_N_TICKS == 0 && isScreenInteractive.value) {
                    updateLiveNotification(
                        limit = latestEffectiveLimit,
                        prefs = latestPrefs,
                        liveDlBps = dlRate,
                        liveUlBps = ulRate,
                        totalBytes = totalRx + totalTx,
                    )
                }
            }
        }
    }

    private fun establishTunInterface(
        prefs: AppPreferences,
        snapshot: ActiveNetworkSnapshot,
    ): ParcelFileDescriptor? {
        return try {
            val builder = Builder()
                .setSession(getString(R.string.app_name))
                .setMtu(VPN_MTU)
                .addAddress(VPN_IPV4_ADDRESS, 32)
                .addRoute("0.0.0.0", 0)

            val hasIpv6 = snapshot.hasIpv6
            if (hasIpv6) {
                builder.addAddress(VPN_IPV6_ADDRESS, 128)
                builder.addRoute("::", 0)
            }

            val dnsServers = ActiveNetworkSelector.resolveTunDnsServers(
                physicalDns = snapshot.dnsServers,
                hasIpv6 = hasIpv6,
            )
            dnsServers.forEach { builder.addDnsServer(it) }

            // Exclude multicast and link-local ranges on API 33+ so local discovery/printing never stalls
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                runCatching { builder.excludeRoute(IpPrefix(InetAddress.getByName("224.0.0.0"), 4)) }
                runCatching { builder.excludeRoute(IpPrefix(InetAddress.getByName("169.254.0.0"), 16)) }
                if (hasIpv6) {
                    runCatching { builder.excludeRoute(IpPrefix(InetAddress.getByName("ff00::"), 8)) }
                    runCatching { builder.excludeRoute(IpPrefix(InetAddress.getByName("fe80::"), 10)) }
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                builder.setMetered(prefs.markVpnAsMetered)
            }

            when (prefs.filterMode) {
                AppFilterMode.ALL_APPS -> {
                    // All native upstream TCP/UDP sockets in vpn_engine.cpp are explicitly protected
                    // via VpnService.protect(), so routing this app's own HTTPS traffic through tun0
                    // is loop-free and lets the built-in speed test verify the active throttle live.
                }

                AppFilterMode.EXCLUDE_SELECTED -> {
                    prefs.selectedPackages.forEach { pkg ->
                        if (pkg != packageName) {
                            runCatching { builder.addDisallowedApplication(pkg) }
                        }
                    }
                }

                AppFilterMode.ONLY_SELECTED -> {
                    val targets = prefs.selectedPackages.filter { it != packageName }
                    if (targets.isEmpty()) {
                        // Defensive fallback so an empty selection doesn't capture everything unexpectedly
                        runCatching { builder.addAllowedApplication(packageName) }
                    } else {
                        targets.forEach { pkg ->
                            runCatching { builder.addAllowedApplication(pkg) }
                        }
                    }
                }
            }

            val pfd = builder.establish() ?: return null
            runCatching {
                setUnderlyingNetworks(snapshot.network?.let { arrayOf(it) })
            }
            pfd
        } catch (_: SecurityException) {
            null
        } catch (_: IllegalStateException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private fun buildPerAppOverrides(
        prefs: AppPreferences,
        transport: NetworkTransport,
    ): List<PerAppLimitOverride> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return emptyList()
        }
        val effectiveMap = prefs.effectivePerAppLimits(transport)
        val baseList = if (effectiveMap.isEmpty()) {
            emptyList()
        } else {
            val result = ArrayList<PerAppLimitOverride>(effectiveMap.size)
            for ((pkg, pair) in effectiveMap) {
                if (pkg == packageName) continue
                val uid = resolvePackageUid(pkg) ?: continue
                result += PerAppLimitOverride(
                    packageName = pkg,
                    uid = uid,
                    downloadBytesPerSec = pair.downloadBytesPerSec,
                    uploadBytesPerSec = pair.uploadBytesPerSec,
                )
            }
            result
        }
        val budgetConfig = prefs.budgetConfigFor(transport)
        val status = evaluateBudgetForTransport(prefs, transport, 0L)
        return DataBudgetPolicy.applyPerAppOverridesPolicy(
            overrides = baseList,
            status = status,
            config = budgetConfig,
            ownPackageName = packageName,
            resolveUid = ::resolvePackageUid,
        )
    }

    private fun resolveEffectiveLimit(
        prefs: AppPreferences,
        transport: NetworkTransport,
    ): SpeedLimitConfig {
        val lockedByMode = SmartModePolicy.isModeEnforcedOn(prefs, transport)
        if (!lockedByMode && isTemporaryUnlimited) {
            return SpeedLimitConfig(
                downloadBytesPerSec = 0L,
                uploadBytesPerSec = 0L,
                presetId = SpeedLimitConfig.PRESET_UNLIMITED_ID,
            )
        }
        val baseLimit = SmartModePolicy.resolveBaseGlobalLimit(prefs, transport)
        val budgetStatus = evaluateBudgetForTransport(prefs, transport, 0L)
        if (budgetStatus.stage != DataBudgetStage.INACTIVE) {
            return DataBudgetPolicy.applyStepdown(baseLimit, budgetStatus)
        }
        return baseLimit
    }

    private fun evaluateBudgetForTransport(
        prefs: AppPreferences,
        transport: NetworkTransport,
        currentBytesPerSec: Long,
    ): DataBudgetStatus {
        val config = prefs.budgetConfigFor(transport)
        val liveBytes = when (transport) {
            NetworkTransport.WIFI -> sessionWifiBytes
            NetworkTransport.CELLULAR -> sessionCellularBytes
            else -> 0L
        }
        return DataBudgetPolicy.evaluateConfig(
            config = config,
            history = latestDailyHistory,
            liveSessionBytes = liveBytes,
            currentBytesPerSec = currentBytesPerSec,
            transport = transport,
        )
    }

    private suspend fun checkMidnightRollover() {
        val nowDayKey = DailyUsageAnalyzer.dayKeyForEpochMs(System.currentTimeMillis())
        if (activeUsageDayKey.isEmpty()) {
            activeUsageDayKey = nowDayKey
            return
        }
        if (nowDayKey == activeUsageDayKey) return
        val app = application as? SpeedInternetApplication ?: return
        val flushWifi = sessionWifiBytes
        val flushCell = sessionCellularBytes
        sessionWifiBytes = 0L
        sessionCellularBytes = 0L
        activeUsageDayKey = nowDayKey
        lastAlertedBudgetStage = null
        if (flushWifi > 0L || flushCell > 0L) {
            withContext(Dispatchers.IO) {
                runCatching {
                    app.dailyUsageStore.recordSessionUsage(
                        appBytes = emptyMap(),
                        cellularBytes = flushCell,
                        wifiBytes = flushWifi,
                    )
                }
            }
        }
        latestDailyHistory = runCatching { app.dailyUsageStore.historyFlow.first() }.getOrNull() ?: DailyUsageHistory()
        persistedTodayWifiBytes = latestDailyHistory.wifiBytesByDay[nowDayKey] ?: 0L
        persistedTodayCellularBytes = latestDailyHistory.cellularBytesByDay[nowDayKey] ?: 0L
    }

    private fun evaluateAndEnforceBudget(
        engine: NativeVpnEngine,
        prefs: AppPreferences,
        transport: NetworkTransport,
        currentBytesPerSec: Long,
    ) {
        val nextBudgetStatus = evaluateBudgetForTransport(
            prefs = prefs,
            transport = transport,
            currentBytesPerSec = currentBytesPerSec,
        )
        val prevStage = currentBudgetStatus.stage
        currentBudgetStatus = nextBudgetStatus
        VpnStateHolder.setDataBudgetStatus(nextBudgetStatus)
        if (nextBudgetStatus.stage != prevStage) {
            val steppedLimit = resolveEffectiveLimit(prefs, transport)
            latestEffectiveLimit = steppedLimit
            val perAppOverrides = buildPerAppOverrides(prefs, transport)
            val effectiveQuic = SmartModePolicy.resolveEffectiveVideoSaver(prefs, transport)
            lastAppliedEngineLimitsKey = AppliedEngineLimitsKey(
                downloadBps = steppedLimit.downloadBytesPerSec,
                uploadBps = steppedLimit.uploadBytesPerSec,
                blockQuicUdp443 = effectiveQuic,
                perAppOverrides = perAppOverrides,
            )
            engine.updateLimits(
                globalDownloadBps = steppedLimit.downloadBytesPerSec,
                globalUploadBps = steppedLimit.uploadBytesPerSec,
                blockQuicUdp443 = effectiveQuic,
                perAppOverrides = perAppOverrides,
            )
            VpnStateHolder.updateActiveConnectedLimits(
                transport = transport,
                downloadLimitBytesPerSec = steppedLimit.downloadBytesPerSec,
                uploadLimitBytesPerSec = steppedLimit.uploadBytesPerSec,
            )
            updateNotification(steppedLimit, prefs)
            if (nextBudgetStatus.stage == DataBudgetStage.WARNING_80 ||
                nextBudgetStatus.stage == DataBudgetStage.EXCEEDED_100
            ) {
                postBudgetAlertIfNeeded(nextBudgetStatus, prefs)
            }
        }
    }

    private fun postBudgetAlertIfNeeded(status: DataBudgetStatus, prefs: AppPreferences) {
        val alertKey = "${status.transport.name}_${status.cycleKey}" to status.stage
        if (lastAlertedBudgetStage == alertKey) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        lastAlertedBudgetStage = alertKey
        ensureBudgetAlertChannel(prefs.appLanguage)
        val localized = localizedContextFor(prefs.appLanguage)
        val title = localized.getString(
            if (status.stage == DataBudgetStage.EXCEEDED_100) {
                R.string.budget_alert_exceeded_title
            } else {
                R.string.budget_alert_warning_title
            },
        )
        val body = localized.getString(
            R.string.budget_used_fmt,
            SpeedFormatter.formatBytes(status.usedBytes),
            SpeedFormatter.formatBytes(status.budgetBytes),
        )
        val builder = NotificationCompat.Builder(this, BUDGET_ALERT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_speed)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(openAppPendingIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)

        if (status.stage == DataBudgetStage.EXCEEDED_100) {
            val extendIntent = PendingIntent.getService(
                this,
                3,
                Intent(this, SpeedControlVpnService::class.java).apply { action = ACTION_EXTEND_BUDGET_100MB },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(
                R.drawable.ic_bolt,
                localized.getString(R.string.budget_extend_100mb),
                extendIntent,
            )
        }
        notificationManager.notify(BUDGET_ALERT_NOTIFICATION_ID, builder.build())
    }

    private fun extendActiveBudgetBonus(bonusMb: Int) {
        val app = application as? SpeedInternetApplication ?: return
        serviceScope.launch {
            val transport = VpnStateHolder.physicalTransport.value
            val status = currentBudgetStatus
            if (status.cycleKey.isNotBlank()) {
                app.preferencesRepository.addNetworkBudgetBonusMb(transport, bonusMb, status.cycleKey)
                notificationManager.cancel(BUDGET_ALERT_NOTIFICATION_ID)
            }
        }
    }

    private fun toggleUnlimitedLimit() {
        val app = application as? SpeedInternetApplication ?: return
        serviceScope.launch {
            sessionMutex.withLock {
                if (isStopping || nativeEngine == null) return@withLock
                val prefs = app.preferencesRepository.preferencesFlow.first()
                val transport = networkMonitor.currentPhysicalTransport()
                if (SmartModePolicy.isModeEnforcedOn(prefs, transport)) {
                    // Never allow temporary unlock to bypass an active Smart Mode lock
                    return@withLock
                }
                val currentEffective = resolveEffectiveLimit(prefs, transport)
                val isCurrentlyUnlimited = currentEffective.downloadBytesPerSec == 0L && currentEffective.uploadBytesPerSec == 0L

                if (!isCurrentlyUnlimited) {
                    savedPreUnlimitedConfig = currentEffective
                    isTemporaryUnlimited = true
                } else {
                    isTemporaryUnlimited = false
                    savedPreUnlimitedConfig = null
                }

                val newEffective = resolveEffectiveLimit(prefs, transport)
                latestEffectiveLimit = newEffective
                latestPrefs = prefs
                val perAppOverrides = buildPerAppOverrides(prefs, transport)
                val effectiveQuic = SmartModePolicy.resolveEffectiveVideoSaver(prefs, transport)
                lastAppliedEngineLimitsKey = AppliedEngineLimitsKey(
                    downloadBps = newEffective.downloadBytesPerSec,
                    uploadBps = newEffective.uploadBytesPerSec,
                    blockQuicUdp443 = effectiveQuic,
                    perAppOverrides = perAppOverrides,
                )
                nativeEngine?.updateLimits(
                    globalDownloadBps = newEffective.downloadBytesPerSec,
                    globalUploadBps = newEffective.uploadBytesPerSec,
                    blockQuicUdp443 = effectiveQuic,
                    perAppOverrides = perAppOverrides,
                )
                VpnStateHolder.updateActiveConnectedLimits(
                    transport = transport,
                    downloadLimitBytesPerSec = newEffective.downloadBytesPerSec,
                    uploadLimitBytesPerSec = newEffective.uploadBytesPerSec,
                )
                updateNotification(newEffective, prefs)
            }
        }
    }

    private suspend fun stopVpnSession(
        errorType: VpnErrorType?,
        expectedEngine: NativeVpnEngine? = null,
    ) {
        sessionMutex.withLock {
            if (expectedEngine != null && nativeEngine !== expectedEngine) {
                return@withLock
            }
            stopVpnSessionLocked(errorType)
        }
    }

    private suspend fun stopVpnSessionLocked(errorType: VpnErrorType?) {
        if (isStopping) return
        isStopping = true
        VpnStateHolder.setDisconnecting()

        isTemporaryUnlimited = false
        savedPreUnlimitedConfig = null

        observerJob?.cancel()
        networkReconfigJob?.cancel()
        uidMonitorJob?.cancel()
        statsJob?.cancel()

        // Capture final byte totals after the native engine thread exits so background VPN stops
        // (when Dashboard/monitor_uid_traffic is closed) still publish and flush full per-app totals.
        val flushedAppBytes = LinkedHashMap<String, Long>()
        stopEngineOnly { engine ->
            val finalStats = LongArray(NativeVpnEngine.STATS_ARRAY_SIZE)
            if (engine.readStats(finalStats)) {
                VpnStateHolder.recordStatsSample(
                    downloadSpeedBytesPerSec = 0L,
                    uploadSpeedBytesPerSec = 0L,
                    totalDownloadedBytes = finalStats[0].coerceAtLeast(0L),
                    totalUploadedBytes = finalStats[1].coerceAtLeast(0L),
                    activeTcpSessions = 0,
                    activeUdpSessions = 0,
                    droppedUdpPackets = finalStats[4].coerceAtLeast(0L),
                )
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val uidBuf = LongArray(
                    NativeVpnEngine.MAX_UID_TRAFFIC_ENTRIES * NativeVpnEngine.UID_TRAFFIC_STRIDE,
                )
                val myUid = android.os.Process.myUid()
                val count = engine.readUidTrafficStats(uidBuf)
                val safeCount = count.coerceAtMost(uidBuf.size / NativeVpnEngine.UID_TRAFFIC_STRIDE)
                for (i in 0 until safeCount) {
                    val base = i * NativeVpnEngine.UID_TRAFFIC_STRIDE
                    val uid = uidBuf[base].toInt()
                    if (uid < 0 || uid == myUid) continue
                    val total = uidBuf[base + 1].coerceAtLeast(0L) + uidBuf[base + 2].coerceAtLeast(0L)
                    if (total <= 0L) continue
                    val pkg = runCatching { packageManager.getPackagesForUid(uid)?.firstOrNull() }.getOrNull()
                    if (!pkg.isNullOrBlank()) {
                        flushedAppBytes[pkg] = (flushedAppBytes[pkg] ?: 0L) + total
                    }
                }
            }
        }
        lastAppliedEngineLimitsKey = null

        val cellularToFlush = sessionCellularBytes
        val wifiToFlush = sessionWifiBytes
        sessionCellularBytes = 0L
        sessionWifiBytes = 0L
        if (flushedAppBytes.isNotEmpty() || cellularToFlush > 0L || wifiToFlush > 0L) {
            (application as? SpeedInternetApplication)?.dailyUsageStore?.let { store ->
                withContext(Dispatchers.IO) {
                    runCatching {
                        store.recordSessionUsage(
                            appBytes = flushedAppBytes,
                            cellularBytes = cellularToFlush,
                            wifiBytes = wifiToFlush,
                        )
                    }
                }
            }
        }

        lastNotificationSignature = null

        if (errorType != null) {
            VpnStateHolder.setError(errorType)
        } else {
            VpnStateHolder.setDisconnected()
        }
        requestTileUpdate()
        stopSelfGracefully()
    }

    /**
     * Stops the native VPN engine and closes the TUN descriptor on [Dispatchers.IO].
     * Invokes [beforeDestroy] after the engine thread exits (so final stats are flushed)
     * and before [NativeVpnEngine.destroy] frees native memory.
     * Returns true if the engine thread exited cleanly (meaning lwip_fini() completed).
     */
    private suspend fun stopEngineOnly(
        beforeDestroy: ((NativeVpnEngine) -> Unit)? = null,
    ): Boolean = withContext(Dispatchers.IO) {
        val engine = nativeEngine
        nativeEngine = null
        lastAppliedEngineLimitsKey = null
        engine?.stop()

        runCatching { tunInterface?.close() }
        tunInterface = null

        val thread = engineThread
        engineThread = null
        var exitedCleanly = true
        if (thread != null && thread !== Thread.currentThread()) {
            runCatching { thread.join(ENGINE_JOIN_TIMEOUT_MS) }
            exitedCleanly = !thread.isAlive
        }
        if (engine != null) {
            beforeDestroy?.invoke(engine)
            engine.destroy()
        }
        exitedCleanly
    }

    private fun stopSelfGracefully() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        StandbyNotificationManager.sync(
            context = this,
            prefs = latestPrefs,
            isVpnActiveOrTransitioning = false,
        )
        stopSelf()
    }

    private fun localizedContextFor(appLanguage: AppLanguage): Context {
        val existing = cachedLocalizedContext
        if (existing != null && cachedLocalizedLang == appLanguage) {
            return existing
        }
        val created = createLocalizedContext(appLanguage)
        cachedLocalizedLang = appLanguage
        cachedLocalizedContext = created
        return created
    }

    private fun promoteToForeground(
        limit: SpeedLimitConfig,
        prefs: AppPreferences,
    ): Boolean {
        lastNotificationSignature = null
        ensureNotificationChannel(prefs.appLanguage)
        val notification = buildNotification(limit, prefs)
        return try {
            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
            StandbyNotificationManager.cancel(this)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun updateNotification(
        limit: SpeedLimitConfig,
        prefs: AppPreferences,
        forceRebuild: Boolean = true,
    ) {
        ensureNotificationChannel(prefs.appLanguage)
        val notification = buildNotification(limit, prefs, forceRebuild = forceRebuild) ?: return
        notificationManager.notify(NOTIFICATION_ID, notification)
    }

    private fun updateLiveNotification(
        limit: SpeedLimitConfig,
        prefs: AppPreferences,
        liveDlBps: Long,
        liveUlBps: Long,
        totalBytes: Long,
    ) {
        val notification = buildNotification(
            limit = limit,
            prefs = prefs,
            liveDlBps = liveDlBps,
            liveUlBps = liveUlBps,
            totalBytes = totalBytes,
            forceRebuild = false,
        ) ?: return
        notificationManager.notify(NOTIFICATION_ID, notification)
    }

    private fun buildNotification(
        limit: SpeedLimitConfig,
        prefs: AppPreferences,
        liveDlBps: Long? = null,
        liveUlBps: Long? = null,
        totalBytes: Long? = null,
    ): Notification = buildNotification(
        limit = limit,
        prefs = prefs,
        liveDlBps = liveDlBps,
        liveUlBps = liveUlBps,
        totalBytes = totalBytes,
        forceRebuild = true,
    )!!

    private fun buildNotification(
        limit: SpeedLimitConfig,
        prefs: AppPreferences,
        liveDlBps: Long? = null,
        liveUlBps: Long? = null,
        totalBytes: Long? = null,
        forceRebuild: Boolean,
    ): Notification? {
        val localized = localizedContextFor(prefs.appLanguage)
        val unlimited = localized.getString(R.string.label_unlimited)
        val blocked = localized.getString(R.string.label_blocked_short)
        val dlText = SpeedFormatter.formatRate(limit.downloadBytesPerSec, prefs.preferredUnit, unlimited, blocked)
        val ulText = SpeedFormatter.formatRate(limit.uploadBytesPerSec, prefs.preferredUnit, unlimited, blocked)

        val lockedByMode = SmartModePolicy.isModeEnforcedOn(prefs, VpnStateHolder.physicalTransport.value)
        val isCurrentlyUnlimited = limit.downloadBytesPerSec == 0L && limit.uploadBytesPerSec == 0L
        val isCurrentlyBlocked = limit.isBlocked
        val toggleActionTitle = if (lockedByMode) {
            localized.getString(R.string.smart_mode_action_unlock_auto)
        } else if (isCurrentlyUnlimited) {
            localized.getString(R.string.notif_action_limit_short)
        } else {
            localized.getString(R.string.notif_action_unlock_short)
        }
        val toggleActionIcon = if (lockedByMode || isCurrentlyUnlimited) R.drawable.ic_tune else R.drawable.ic_speed
        val toggleActionIntent = if (lockedByMode) restoreAutoPendingIntent else togglePendingIntent

        val title = when {
            isCurrentlyBlocked -> localized.getString(R.string.notif_title_blocked)
            isCurrentlyUnlimited -> localized.getString(R.string.notif_title_unlimited_temp)
            else -> localized.getString(R.string.notif_title_active_limit, dlText)
        }
        val content = if (liveDlBps != null && liveUlBps != null && totalBytes != null) {
            localized.getString(
                R.string.notif_content_live,
                SpeedFormatter.formatLiveSpeed(liveDlBps),
                SpeedFormatter.formatLiveSpeed(liveUlBps),
                SpeedFormatter.formatBytes(totalBytes),
            )
        } else {
            localized.getString(R.string.notif_content_limits, dlText, ulText)
        }

        val signature = "$title|$content|$isCurrentlyUnlimited|$lockedByMode|${prefs.appLanguage}"
        if (!forceRebuild && signature == lastNotificationSignature) {
            return null
        }
        lastNotificationSignature = signature

        return NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_speed)
            .setContentTitle(title)
            .setContentText(content)
            .setContentIntent(openAppPendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .addAction(
                toggleActionIcon,
                toggleActionTitle,
                toggleActionIntent,
            )
            .addAction(
                R.drawable.ic_power,
                localized.getString(R.string.notif_action_stop_short),
                stopPendingIntent,
            )
            .build()
    }

    private fun ensureNotificationChannel(appLanguage: AppLanguage = AppLanguage.SYSTEM) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val localized = localizedContextFor(appLanguage)
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                localized.getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = localized.getString(R.string.notif_channel_desc)
                setShowBadge(false)
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun ensureBudgetAlertChannel(appLanguage: AppLanguage = AppLanguage.SYSTEM) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val localized = localizedContextFor(appLanguage)
            val channel = NotificationChannel(
                BUDGET_ALERT_CHANNEL_ID,
                localized.getString(R.string.budget_alert_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = localized.getString(R.string.budget_guard_subtitle)
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun requestTileUpdate() {
        runCatching {
            TileService.requestListeningState(
                this,
                ComponentName(this, SpeedTileService::class.java),
            )
        }
    }

    companion object {
        private const val TAG = "SpeedControlVpn"

        const val ACTION_START = "com.shehabgo.speedinternet.action.START_VPN"
        const val ACTION_STOP = "com.shehabgo.speedinternet.action.STOP_VPN"
        const val ACTION_TOGGLE_UNLIMITED = "com.shehabgo.speedinternet.action.TOGGLE_UNLIMITED"
        const val ACTION_EXTEND_BUDGET_100MB = "com.shehabgo.speedinternet.action.EXTEND_BUDGET_100MB"
        const val ACTION_RESTORE_AUTO_MODE = "com.shehabgo.speedinternet.action.RESTORE_AUTO_MODE"

        private const val NOTIFICATION_CHANNEL_ID = "speed_control_vpn_status"
        private const val BUDGET_ALERT_CHANNEL_ID = "budget_guard_alerts_channel"
        private const val NOTIFICATION_ID = 1001
        private const val BUDGET_ALERT_NOTIFICATION_ID = 2002
        private const val VPN_MTU = 1420
        private const val VPN_IPV4_ADDRESS = "10.254.254.2"
        private const val VPN_IPV6_ADDRESS = "fd00:1:fd00::2"
        private const val NETWORK_RECONFIG_DEBOUNCE_MS = 350L
        private const val RECOVERY_BACKOFF_MS = 300L
        private const val MAX_CONSECUTIVE_RECOVERIES = 2
        private const val RECOVERY_RESET_UPTIME_MS = 15_000L
        private const val STATS_POLL_INTERVAL_MS = 1000L
        private const val SCREEN_OFF_BUDGET_POLL_MS = 10_000L
        private const val LIVE_NOTIF_EVERY_N_TICKS = 4
        private const val ENGINE_JOIN_TIMEOUT_MS = 3_000L

        fun startServiceIntent(context: Context): Intent =
            Intent(context, SpeedControlVpnService::class.java).apply {
                action = ACTION_START
            }

        fun stopServiceIntent(context: Context): Intent =
            Intent(context, SpeedControlVpnService::class.java).apply {
                action = ACTION_STOP
            }
    }
}
