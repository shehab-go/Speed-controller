package com.shehabgo.speedinternet.core.update

import android.app.Activity
import android.content.Context
import android.content.IntentSender
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.compose.runtime.Immutable
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallException
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallErrorCode
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import com.shehabgo.speedinternet.core.data.SpeedPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@Immutable
sealed interface InAppUpdateState {
    data object Idle : InAppUpdateState
    data object Checking : InAppUpdateState
    data object UpToDate : InAppUpdateState
    data class Available(val versionCode: Int, val isImmediate: Boolean) : InAppUpdateState
    data class Downloading(val progressFraction: Float?) : InAppUpdateState
    data object Downloaded : InAppUpdateState
    data object BlockedByZeroSpeed : InAppUpdateState
    data object NotSupported : InAppUpdateState
    data object Failed : InAppUpdateState
}

@Immutable
sealed interface InAppUpdateFeedback {
    data object UpToDate : InAppUpdateFeedback
    data object BlockedByZeroSpeed : InAppUpdateFeedback
    data object NotSupported : InAppUpdateFeedback
    data object CheckFailed : InAppUpdateFeedback
    data object DownloadReady : InAppUpdateFeedback
}

/**
 * Coordinates Google Play In-App Updates using the modern ActivityResultLauncher API.
 * Auto-checks fail silently on sideloaded APKs and debug builds without Play Store ownership.
 */
class InAppUpdateController(
    context: Context,
    private val preferencesRepository: SpeedPreferencesRepository,
    private val scope: CoroutineScope,
    private val isVpnBlockedProvider: () -> Boolean,
    private val appUpdateManager: AppUpdateManager = AppUpdateManagerFactory.create(context.applicationContext),
    private val nowMsProvider: () -> Long = System::currentTimeMillis,
) {
    private val _state = MutableStateFlow<InAppUpdateState>(InAppUpdateState.Idle)
    val state: StateFlow<InAppUpdateState> = _state.asStateFlow()

    private val _feedback = MutableSharedFlow<InAppUpdateFeedback>(extraBufferCapacity = 4)
    val feedback: SharedFlow<InAppUpdateFeedback> = _feedback.asSharedFlow()

    private var isListenerRegistered = false
    private var pendingPromptVersionCode: Int? = null
    private var pendingPromptType: Int? = null
    private var hasNotifiedDownloaded = false

    private val installStateListener = InstallStateUpdatedListener { installState ->
        when (installState.installStatus()) {
            InstallStatus.PENDING -> {
                _state.value = InAppUpdateState.Downloading(progressFraction = null)
            }

            InstallStatus.DOWNLOADING -> {
                val total = installState.totalBytesToDownload()
                val downloaded = installState.bytesDownloaded()
                val fraction = if (total > 0L) {
                    (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                } else {
                    null
                }
                _state.value = InAppUpdateState.Downloading(progressFraction = fraction)
            }

            InstallStatus.DOWNLOADED -> {
                _state.value = InAppUpdateState.Downloaded
                if (!hasNotifiedDownloaded) {
                    hasNotifiedDownloaded = true
                    _feedback.tryEmit(InAppUpdateFeedback.DownloadReady)
                }
            }

            InstallStatus.INSTALLING -> {
                _state.value = InAppUpdateState.Downloading(progressFraction = 1f)
            }

            InstallStatus.INSTALLED -> {
                hasNotifiedDownloaded = false
                pendingPromptVersionCode = null
                pendingPromptType = null
                _state.value = InAppUpdateState.Idle
            }

            InstallStatus.FAILED, InstallStatus.CANCELED -> {
                val versionCode = pendingPromptVersionCode
                val wasImmediate = pendingPromptType == AppUpdateType.IMMEDIATE
                _state.value = if (versionCode != null) {
                    InAppUpdateState.Available(versionCode = versionCode, isImmediate = wasImmediate)
                } else {
                    InAppUpdateState.Idle
                }
            }

            else -> Unit
        }
    }

    fun startObserving() {
        if (!isListenerRegistered) {
            appUpdateManager.registerListener(installStateListener)
            isListenerRegistered = true
        }
    }

    fun stopObserving() {
        if (isListenerRegistered) {
            appUpdateManager.unregisterListener(installStateListener)
            isListenerRegistered = false
        }
    }

    fun checkForUpdate(
        launcher: ActivityResultLauncher<IntentSenderRequest>,
        isManual: Boolean,
    ) {
        val current = _state.value
        if (current is InAppUpdateState.Checking || current is InAppUpdateState.Downloading) {
            return
        }
        if (current is InAppUpdateState.Downloaded) {
            if (isManual) {
                completeUpdate()
            } else if (!hasNotifiedDownloaded) {
                hasNotifiedDownloaded = true
                _feedback.tryEmit(InAppUpdateFeedback.DownloadReady)
            }
            return
        }

        if (isManual) {
            _state.value = InAppUpdateState.Checking
        }

        appUpdateManager.appUpdateInfo
            .addOnSuccessListener { info ->
                scope.launch {
                    handleUpdateInfo(info = info, launcher = launcher, isManual = isManual)
                }
            }
            .addOnFailureListener { error ->
                if (!isManual) return@addOnFailureListener
                val installErrorCode = (error as? InstallException)?.errorCode
                val isUnsupportedSource = installErrorCode == InstallErrorCode.ERROR_APP_NOT_OWNED ||
                    installErrorCode == InstallErrorCode.ERROR_PLAY_STORE_NOT_FOUND ||
                    installErrorCode == InstallErrorCode.ERROR_API_NOT_AVAILABLE ||
                    installErrorCode == InstallErrorCode.ERROR_INSTALL_NOT_ALLOWED ||
                    installErrorCode == InstallErrorCode.ERROR_UNKNOWN
                if (isUnsupportedSource) {
                    _state.value = InAppUpdateState.NotSupported
                    _feedback.tryEmit(InAppUpdateFeedback.NotSupported)
                } else {
                    _state.value = InAppUpdateState.Failed
                    _feedback.tryEmit(InAppUpdateFeedback.CheckFailed)
                }
            }
    }

    fun resumePendingUpdates(launcher: ActivityResultLauncher<IntentSenderRequest>) {
        appUpdateManager.appUpdateInfo
            .addOnSuccessListener { info ->
                when {
                    info.installStatus() == InstallStatus.DOWNLOADED -> {
                        _state.value = InAppUpdateState.Downloaded
                        if (!hasNotifiedDownloaded) {
                            hasNotifiedDownloaded = true
                            _feedback.tryEmit(InAppUpdateFeedback.DownloadReady)
                        }
                    }

                    info.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS -> {
                        if (!isVpnBlockedProvider() && info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)) {
                            launchUpdateFlow(info, AppUpdateType.IMMEDIATE, launcher)
                        }
                    }
                }
            }
    }

    fun onActivityResult(resultCode: Int) {
        val versionCode = pendingPromptVersionCode ?: return
        val promptType = pendingPromptType ?: return
        if (resultCode != Activity.RESULT_OK) {
            if (promptType == AppUpdateType.FLEXIBLE && resultCode == Activity.RESULT_CANCELED) {
                val nowMs = nowMsProvider()
                scope.launch {
                    runCatching {
                        preferencesRepository.recordUpdatePromptDismissed(
                            versionCode = versionCode,
                            dismissedAtMs = nowMs,
                        )
                    }
                }
            }
            _state.value = InAppUpdateState.Available(
                versionCode = versionCode,
                isImmediate = promptType == AppUpdateType.IMMEDIATE,
            )
            pendingPromptType = null
        }
    }

    fun completeUpdate() {
        runCatching { appUpdateManager.completeUpdate() }
    }

    private suspend fun handleUpdateInfo(
        info: AppUpdateInfo,
        launcher: ActivityResultLauncher<IntentSenderRequest>,
        isManual: Boolean,
    ) {
        if (info.installStatus() == InstallStatus.DOWNLOADED) {
            _state.value = InAppUpdateState.Downloaded
            if (!hasNotifiedDownloaded || isManual) {
                hasNotifiedDownloaded = true
                _feedback.tryEmit(InAppUpdateFeedback.DownloadReady)
            }
            return
        }

        val isBlocked = isVpnBlockedProvider()
        if (info.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS) {
            if (!isBlocked && info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)) {
                launchUpdateFlow(info, AppUpdateType.IMMEDIATE, launcher)
            }
            return
        }

        val isAvailable = info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE
        val availableVersionCode = info.availableVersionCode()
        val priority = info.updatePriority()
        val isImmediateAllowed = info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)
        val isFlexibleAllowed = info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE)

        val dismissal = runCatching { preferencesRepository.getUpdatePromptDismissal() }.getOrNull()
        val decision = UpdateDecisionPolicy.decideUpdateAction(
            isUpdateAvailable = isAvailable,
            availableVersionCode = availableVersionCode,
            updatePriority = priority,
            stalenessDays = info.clientVersionStalenessDays(),
            isImmediateAllowed = isImmediateAllowed,
            isFlexibleAllowed = isFlexibleAllowed,
            isManualCheck = isManual,
            isVpnBlocked = isBlocked,
            lastDismissedVersionCode = dismissal?.first,
            lastDismissedAtMs = dismissal?.second,
            nowMs = nowMsProvider(),
        )

        when (decision) {
            UpdateDecision.NONE -> {
                if (isManual) {
                    _state.value = InAppUpdateState.UpToDate
                    _feedback.tryEmit(InAppUpdateFeedback.UpToDate)
                } else {
                    _state.value = InAppUpdateState.Idle
                }
            }

            UpdateDecision.AVAILABLE_IN_SETTINGS_ONLY -> {
                if (isBlocked && isManual) {
                    _state.value = InAppUpdateState.BlockedByZeroSpeed
                    _feedback.tryEmit(InAppUpdateFeedback.BlockedByZeroSpeed)
                } else {
                    _state.value = InAppUpdateState.Available(
                        versionCode = availableVersionCode,
                        isImmediate = priority >= UpdateDecisionPolicy.IMMEDIATE_PRIORITY_THRESHOLD,
                    )
                }
            }

            UpdateDecision.PROMPT_FLEXIBLE -> {
                _state.value = InAppUpdateState.Available(
                    versionCode = availableVersionCode,
                    isImmediate = false,
                )
                launchUpdateFlow(info, AppUpdateType.FLEXIBLE, launcher)
            }

            UpdateDecision.PROMPT_IMMEDIATE -> {
                _state.value = InAppUpdateState.Available(
                    versionCode = availableVersionCode,
                    isImmediate = true,
                )
                launchUpdateFlow(info, AppUpdateType.IMMEDIATE, launcher)
            }
        }
    }

    private fun launchUpdateFlow(
        info: AppUpdateInfo,
        @AppUpdateType updateType: Int,
        launcher: ActivityResultLauncher<IntentSenderRequest>,
    ) {
        pendingPromptVersionCode = info.availableVersionCode()
        pendingPromptType = updateType
        val options = AppUpdateOptions.newBuilder(updateType).build()
        try {
            appUpdateManager.startUpdateFlowForResult(info, launcher, options)
        } catch (_: IntentSender.SendIntentException) {
            pendingPromptType = null
        } catch (_: IllegalStateException) {
            pendingPromptType = null
        }
    }
}
