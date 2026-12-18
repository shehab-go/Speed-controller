package com.shehabgo.speedinternet.core.review

import android.app.Activity
import android.content.Context
import com.google.android.play.core.review.ReviewManager
import com.google.android.play.core.review.ReviewManagerFactory
import com.shehabgo.speedinternet.core.data.SpeedPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Launches Google Play's native In-App Review sheet directly (no pre-prompt / gating)
 * at natural happy moments, failing silently on sideloaded APKs and debug builds.
 */
class InAppReviewController(
    context: Context,
    private val preferencesRepository: SpeedPreferencesRepository,
    private val scope: CoroutineScope,
    private val reviewManager: ReviewManager = ReviewManagerFactory.create(context.applicationContext),
    private val nowMsProvider: () -> Long = System::currentTimeMillis,
) {
    private var hasAttemptedThisSession = false
    private var isRequestInFlight = false

    fun maybeRequestReview(
        activity: Activity,
        trigger: ReviewTrigger,
        isVpnBlocked: () -> Boolean,
        isUpdateActive: () -> Boolean,
        isUiBusy: () -> Boolean,
    ) {
        if (hasAttemptedThisSession || isRequestInFlight) return

        isRequestInFlight = true
        scope.launch {
            val initialMetrics = runCatching { preferencesRepository.getReviewMetrics() }.getOrNull()
            if (initialMetrics == null || !ReviewEligibilityPolicy.isEligibleForReview(
                    metrics = initialMetrics,
                    nowMs = nowMsProvider(),
                    isVpnBlocked = isVpnBlocked(),
                    isUpdateActive = isUpdateActive(),
                    isUiBusy = isUiBusy(),
                )
            ) {
                isRequestInFlight = false
                return@launch
            }

            delay(trigger.delayMs)

            if (activity.isFinishing || activity.isDestroyed || isVpnBlocked() || isUpdateActive() || isUiBusy()) {
                isRequestInFlight = false
                return@launch
            }

            runCatching {
                reviewManager.requestReviewFlow().addOnCompleteListener { requestTask ->
                    if (!requestTask.isSuccessful) {
                        isRequestInFlight = false
                        return@addOnCompleteListener
                    }
                    if (activity.isFinishing || activity.isDestroyed || isVpnBlocked() || isUpdateActive() || isUiBusy()) {
                        isRequestInFlight = false
                        return@addOnCompleteListener
                    }
                    val reviewInfo = requestTask.result
                    hasAttemptedThisSession = true
                    val promptedAtMs = nowMsProvider()
                    scope.launch {
                        runCatching { preferencesRepository.recordReviewPrompted(promptedAtMs) }
                    }
                    runCatching {
                        reviewManager.launchReviewFlow(activity, reviewInfo).addOnCompleteListener {
                            isRequestInFlight = false
                        }
                    }.onFailure {
                        isRequestInFlight = false
                    }
                }
            }.onFailure {
                isRequestInFlight = false
            }
        }
    }
}
