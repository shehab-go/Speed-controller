package com.shehabgo.speedinternet.core.network

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.shehabgo.speedinternet.SpeedInternetApplication
import com.shehabgo.speedinternet.core.model.AppCategorizer
import com.shehabgo.speedinternet.core.model.SmartModeTriggerSource
import com.shehabgo.speedinternet.core.model.SmartModesConfig
import kotlinx.coroutines.flow.first

/**
 * Play-Policy-safe Smart Mode schedule coordinator using [AlarmManager.setAndAllowWhileIdle]
 * (no SCHEDULE_EXACT_ALARM / USE_EXACT_ALARM permissions required).
 */
object SmartModeScheduleManager {
    const val ACTION_SCHEDULE_EVENT = "com.shehabgo.speedinternet.action.SMART_MODE_SCHEDULE"
    const val EXTRA_MODE_ID = "extra_mode_id"
    const val EXTRA_IS_START = "extra_is_start"

    private const val BASE_REQUEST_CODE = 7100
    private const val MAX_SLOTS = 6 // 3 built-ins + up to 3 custom modes

    fun syncSchedules(context: Context, config: SmartModesConfig) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        cancelAllSlots(context, alarmManager)

        val nowMs = System.currentTimeMillis()
        val modes = config.allModes().take(MAX_SLOTS)
        for ((index, profile) in modes.withIndex()) {
            if (!profile.scheduleEnabled) continue
            if (profile.scheduleStartMinute == profile.scheduleEndMinute) continue

            val startAt = SmartScenarioEngine.computeNextTransitionEpochMs(nowMs, profile.scheduleStartMinute)
            val endAt = SmartScenarioEngine.computeNextTransitionEpochMs(nowMs, profile.scheduleEndMinute)
            scheduleAlarm(
                context = context,
                alarmManager = alarmManager,
                requestCode = BASE_REQUEST_CODE + index * 2,
                modeId = profile.id,
                isStart = true,
                triggerAtMs = startAt,
            )
            scheduleAlarm(
                context = context,
                alarmManager = alarmManager,
                requestCode = BASE_REQUEST_CODE + index * 2 + 1,
                modeId = profile.id,
                isStart = false,
                triggerAtMs = endAt,
            )
        }
    }

    suspend fun handleScheduleEvent(context: Context, modeId: String, isStart: Boolean) {
        val app = context.applicationContext as? SpeedInternetApplication ?: return
        val prefs = app.preferencesRepository.preferencesFlow.first()
        val config = prefs.smartModesConfig

        if (isStart) {
            val profile = config.findById(modeId)
            val canOverride = prefs.activeSmartModeId == null ||
                prefs.activeModeTriggerSource == SmartModeTriggerSource.SCHEDULE
            if (profile != null && profile.scheduleEnabled && canOverride) {
                val installed = app.installedAppsRepository.loadLaunchableApps().getOrNull().orEmpty()
                val plan = SmartScenarioEngine.buildPlan(
                    profile = profile,
                    installedApps = installed,
                    categorize = AppCategorizer::categorize,
                )
                app.preferencesRepository.applySmartScenario(plan, SmartModeTriggerSource.SCHEDULE)
            }
        } else {
            if (prefs.activeSmartModeId == modeId &&
                prefs.activeModeTriggerSource == SmartModeTriggerSource.SCHEDULE
            ) {
                app.preferencesRepository.restoreAutoPersonalMode()
            }
        }

        val updatedConfig = app.preferencesRepository.preferencesFlow.first().smartModesConfig
        syncSchedules(context, updatedConfig)
    }

    suspend fun reconcileAllOnBootOrTimeChange(context: Context) {
        val app = context.applicationContext as? SpeedInternetApplication ?: return
        val prefs = app.preferencesRepository.preferencesFlow.first()
        val config = prefs.smartModesConfig
        val nowMinute = SmartScenarioEngine.currentMinuteOfDay()

        val activeScheduled = config.allModes().firstOrNull { mode ->
            mode.scheduleEnabled && SmartScenarioEngine.isTimeWithinSchedule(
                nowMinuteOfDay = nowMinute,
                startMinute = mode.scheduleStartMinute,
                endMinute = mode.scheduleEndMinute,
            )
        }

        val canOverride = prefs.activeSmartModeId == null ||
            prefs.activeModeTriggerSource == SmartModeTriggerSource.SCHEDULE

        if (activeScheduled != null && canOverride && prefs.activeSmartModeId != activeScheduled.id) {
            val installed = app.installedAppsRepository.loadLaunchableApps().getOrNull().orEmpty()
            val plan = SmartScenarioEngine.buildPlan(
                profile = activeScheduled,
                installedApps = installed,
                categorize = AppCategorizer::categorize,
            )
            app.preferencesRepository.applySmartScenario(plan, SmartModeTriggerSource.SCHEDULE)
        } else if (activeScheduled == null &&
            prefs.activeSmartModeId != null &&
            prefs.activeModeTriggerSource == SmartModeTriggerSource.SCHEDULE
        ) {
            app.preferencesRepository.restoreAutoPersonalMode()
        }

        syncSchedules(context, config)
    }

    private fun cancelAllSlots(context: Context, alarmManager: AlarmManager) {
        for (slot in 0 until MAX_SLOTS) {
            for (offset in 0..1) {
                val requestCode = BASE_REQUEST_CODE + slot * 2 + offset
                val intent = Intent(context, SmartModeScheduleReceiver::class.java).apply {
                    action = ACTION_SCHEDULE_EVENT
                }
                val flags = PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
                val existing = PendingIntent.getBroadcast(context, requestCode, intent, flags)
                if (existing != null) {
                    alarmManager.cancel(existing)
                    existing.cancel()
                }
            }
        }
    }

    private fun scheduleAlarm(
        context: Context,
        alarmManager: AlarmManager,
        requestCode: Int,
        modeId: String,
        isStart: Boolean,
        triggerAtMs: Long,
    ) {
        val intent = Intent(context, SmartModeScheduleReceiver::class.java).apply {
            action = ACTION_SCHEDULE_EVENT
            putExtra(EXTRA_MODE_ID, modeId)
            putExtra(EXTRA_IS_START, isStart)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
        } else {
            alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
        }
    }
}
