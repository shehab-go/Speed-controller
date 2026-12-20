package com.shehabgo.speedinternet.core.network

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Handles inexact Smart Mode schedule transitions and reschedules alarms after
 * device reboot, package update, clock change, or timezone change.
 */
class SmartModeScheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val appContext = context.applicationContext
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (action) {
                    SmartModeScheduleManager.ACTION_SCHEDULE_EVENT -> {
                        val modeId = intent.getStringExtra(SmartModeScheduleManager.EXTRA_MODE_ID)
                        val isStart = intent.getBooleanExtra(SmartModeScheduleManager.EXTRA_IS_START, true)
                        if (!modeId.isNullOrBlank()) {
                            SmartModeScheduleManager.handleScheduleEvent(appContext, modeId, isStart)
                        } else {
                            SmartModeScheduleManager.reconcileAllOnBootOrTimeChange(appContext)
                        }
                    }

                    Intent.ACTION_BOOT_COMPLETED,
                    Intent.ACTION_MY_PACKAGE_REPLACED,
                    Intent.ACTION_TIME_CHANGED,
                    Intent.ACTION_TIMEZONE_CHANGED,
                    -> {
                        SmartModeScheduleManager.reconcileAllOnBootOrTimeChange(appContext)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
