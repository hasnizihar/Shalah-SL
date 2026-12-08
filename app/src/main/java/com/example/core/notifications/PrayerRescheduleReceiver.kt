package com.example.core.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.SalahSlApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Restores the idempotent rolling 10-day prayer alert queue after device reboot,
 * manual clock adjustments, timezone changes, or app updates.
 */
class PrayerRescheduleReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in SUPPORTED_ACTIONS) return

        val app = context.applicationContext as? SalahSlApplication ?: return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val prefs = app.container.prefsStore.getUserPrefsOnce()
                if (action == ACTION_DAILY_ROLLOVER) {
                    app.container.repository.prefetchNextMonthIfNeeded(prefs.slug)
                }
                app.container.notificationScheduler.rescheduleRollingNotifications()
                com.example.feature.widget.SalahSlWidgetUpdater.updateAllSuspend(context)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_DAILY_ROLLOVER = "com.example.action.DAILY_ROLLOVER"

        private val SUPPORTED_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            ACTION_DAILY_ROLLOVER,
        )
    }
}
