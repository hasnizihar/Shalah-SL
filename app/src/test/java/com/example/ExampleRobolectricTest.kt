package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("SalahSL", appName)
  }

  @Test
  fun `widget layout inflates in remoteviews without crash`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val views = android.widget.RemoteViews(context.packageName, R.layout.widget_salahsl_today)

    // Simulate all actions performed by SalahSlWidgetUpdater
    views.setTextViewText(R.id.widget_location, "Colombo")
    views.setTextViewText(R.id.widget_date, "17 Dec 2026")
    views.setTextViewText(R.id.widget_next_caption, "NEXT SALAH")
    views.setTextViewText(R.id.widget_next_name, "Fajr")
    views.setTextViewText(R.id.widget_next_time, "05:02")
    views.setTextViewText(R.id.widget_next_remaining, "in 2h 15m")
    views.setProgressBar(R.id.widget_window_progress, 100, 45, false)

    views.setTextViewText(R.id.widget_streak_summary, "Streak 5d · Dec 14d")
    views.setTextViewText(R.id.widget_monthly_progress_label, "70/85 · 82%")
    views.setProgressBar(R.id.widget_monthly_progress, 100, 82, false)

    val slotContainers = listOf(
      R.id.slot_fajr_container,
      R.id.slot_dhuhr_container,
      R.id.slot_asr_container,
      R.id.slot_maghrib_container,
      R.id.slot_isha_container,
    )
    val slotLabels = listOf(
      R.id.slot_fajr_label,
      R.id.slot_dhuhr_label,
      R.id.slot_asr_label,
      R.id.slot_maghrib_label,
      R.id.slot_isha_label,
    )
    val slotTimes = listOf(
      R.id.slot_fajr_time,
      R.id.slot_dhuhr_time,
      R.id.slot_asr_time,
      R.id.slot_maghrib_time,
      R.id.slot_isha_time,
    )

    for (i in slotContainers.indices) {
      views.setTextViewText(slotTimes[i], "12:00")
      views.setInt(slotContainers[i], "setBackgroundResource", if (i == 0) R.drawable.widget_bg_slot_active else 0)
      views.setTextColor(slotLabels[i], android.graphics.Color.WHITE)
      views.setTextColor(slotTimes[i], android.graphics.Color.GREEN)
    }

    val container = android.widget.FrameLayout(context)
    val inflated = views.apply(context, container)
    org.junit.Assert.assertNotNull(inflated)
  }
}
