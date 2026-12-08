package com.example.feature.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.SalahSlApplication
import com.example.domain.model.PrayerSlot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class SalahSlWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        if (appWidgetIds.isEmpty()) return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                SalahSlWidgetUpdater.renderWidgets(context, appWidgetManager, appWidgetIds)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_WIDGET_REFRESH) {
            val pendingResult = goAsync()
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                try {
                    val manager = AppWidgetManager.getInstance(context)
                    val ids = manager.getAppWidgetIds(
                        ComponentName(context, SalahSlWidgetProvider::class.java),
                    )
                    if (ids.isNotEmpty()) {
                        SalahSlWidgetUpdater.renderWidgets(context, manager, ids)
                    }
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }

    companion object {
        const val ACTION_WIDGET_REFRESH = "com.example.action.WIDGET_REFRESH"
    }
}

object SalahSlWidgetUpdater {
    private val COLOR_FOREGROUND = Color.parseColor("#FFF3F6F4")
    private val COLOR_ACCENT = Color.parseColor("#FF34D399")
    private val COLOR_MUTED = Color.parseColor("#FF93A19B")
    private val COLOR_PASSED = Color.parseColor("#FF8C9E96") // ~58% luminance for crisp outdoor legibility

    fun updateAllAsync(context: Context) {
        val appContext = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            updateAllSuspend(appContext)
        }
    }

    suspend fun updateAllSuspend(context: Context) {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext)
        val ids = manager.getAppWidgetIds(
            ComponentName(appContext, SalahSlWidgetProvider::class.java),
        )
        if (ids.isEmpty()) return
        renderWidgets(appContext, manager, ids)
    }

    fun isPinSupported(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val manager = AppWidgetManager.getInstance(context)
        return manager.isRequestPinAppWidgetSupported
    }

    fun requestPinWidget(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val manager = AppWidgetManager.getInstance(context)
        if (!manager.isRequestPinAppWidgetSupported) return false
        val provider = ComponentName(context, SalahSlWidgetProvider::class.java)
        return runCatching {
            manager.requestPinAppWidget(provider, null, null)
        }.getOrDefault(false)
    }

    suspend fun renderWidgets(
        context: Context,
        manager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val app = context.applicationContext as? SalahSlApplication ?: return
        val container = app.container
        val prefs = container.prefsStore.getUserPrefsOnce()
        val now = container.timeEngine.getSriLankaNow()
        val todayDate = now.toLocalDate()
        val tomorrowDate = todayDate.plusDays(1)

        val todaySchedule = container.repository.getDayPerpetualOnce(prefs.slug, todayDate)
        val tomorrowSchedule = container.repository.getDayPerpetualOnce(prefs.slug, tomorrowDate)

        val snapshot = SalahSlWidgetSnapshotBuilder(container.timeEngine, container.formatter).build(
            prefs = prefs,
            todaySchedule = todaySchedule,
            tomorrowSchedule = tomorrowSchedule,
            now = now,
        )

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openAppPi = PendingIntent.getActivity(
            context,
            5001,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val refreshIntent = Intent(context, SalahSlWidgetProvider::class.java).apply {
            action = SalahSlWidgetProvider.ACTION_WIDGET_REFRESH
        }
        val refreshPi = PendingIntent.getBroadcast(
            context,
            5002,
            refreshIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        for (widgetId in appWidgetIds) {
            val views = RemoteViews(context.packageName, R.layout.widget_salahsl_today)
            views.setOnClickPendingIntent(R.id.widget_root, openAppPi)
            views.setOnClickPendingIntent(R.id.widget_refresh_btn, refreshPi)

            views.setTextViewText(R.id.widget_location, snapshot.locationLabel)
            views.setTextViewText(R.id.widget_date, snapshot.dateLabel)
            views.setTextViewText(R.id.widget_next_caption, snapshot.heroCaption)
            views.setTextViewText(R.id.widget_next_name, snapshot.heroPrayerName)
            views.setTextViewText(R.id.widget_next_time, snapshot.heroTime)
            views.setTextViewText(R.id.widget_next_remaining, snapshot.heroRemaining)
            views.setProgressBar(R.id.widget_window_progress, 100, snapshot.windowProgressPercent, false)
            views.setTextViewText(R.id.widget_hijri_footer, snapshot.hijriFooterLabel)

            snapshot.slots.forEach { item ->
                val ids = slotViewIds(item.slot) ?: return@forEach
                views.setTextViewText(ids.timeId, item.formattedTime)
                views.setInt(
                    ids.containerId,
                    "setBackgroundResource",
                    if (item.isActive) R.drawable.widget_bg_slot_active else R.drawable.widget_bg_slot_default,
                )
                val labelColor = when {
                    item.isActive -> COLOR_ACCENT
                    item.isPassed -> COLOR_PASSED
                    else -> COLOR_MUTED
                }
                val timeColor = when {
                    item.isActive -> COLOR_ACCENT
                    item.isPassed -> COLOR_PASSED
                    else -> COLOR_FOREGROUND
                }
                views.setTextColor(ids.labelId, labelColor)
                views.setTextColor(ids.timeId, timeColor)
            }

            manager.updateAppWidget(widgetId, views)
        }
    }

    private data class SlotViewIds(
        val containerId: Int,
        val labelId: Int,
        val timeId: Int,
    )

    private fun slotViewIds(slot: PrayerSlot): SlotViewIds? = when (slot) {
        PrayerSlot.FAJR -> SlotViewIds(R.id.slot_fajr_container, R.id.slot_fajr_label, R.id.slot_fajr_time)
        PrayerSlot.DHUHR -> SlotViewIds(R.id.slot_dhuhr_container, R.id.slot_dhuhr_label, R.id.slot_dhuhr_time)
        PrayerSlot.ASR -> SlotViewIds(R.id.slot_asr_container, R.id.slot_asr_label, R.id.slot_asr_time)
        PrayerSlot.MAGHRIB -> SlotViewIds(R.id.slot_maghrib_container, R.id.slot_maghrib_label, R.id.slot_maghrib_time)
        PrayerSlot.ISHA -> SlotViewIds(R.id.slot_isha_container, R.id.slot_isha_label, R.id.slot_isha_time)
        PrayerSlot.SUNRISE -> null
    }
}
