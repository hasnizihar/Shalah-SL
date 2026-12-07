package com.example.core.common

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.domain.model.DailyPrayerTimes
import com.example.domain.model.PrayerSlot
import com.example.domain.model.TimeFormat
import com.example.domain.model.normalizeLocationTitle
import java.io.File
import java.io.FileOutputStream

/**
 * Generates a minimalist, branded square PNG prayer timetable card ideal for WhatsApp statuses
 * and mosque groups, and launches the native Android Share sheet via FileProvider (zero storage permissions).
 */
object ShareCardGenerator {

    fun sharePrayerCard(
        context: Context,
        locationName: String,
        districtBadge: String?,
        schedule: DailyPrayerTimes,
        format: TimeFormat,
        hijriDateLabel: String?,
        formatter: PrayerFormatter,
    ) {
        val fallbackText = formatter.formatDailyPrayerTimesText(
            locationName = locationName,
            districtBadge = districtBadge,
            schedule = schedule,
            format = format,
            hijriDateLabel = hijriDateLabel,
        )

        val imageUri = runCatching {
            generateCardUri(
                context = context,
                locationName = locationName,
                districtBadge = districtBadge,
                schedule = schedule,
                format = format,
                hijriDateLabel = hijriDateLabel,
                formatter = formatter,
            )
        }.getOrNull()

        if (imageUri != null) {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, imageUri)
                putExtra(Intent.EXTRA_TEXT, fallbackText)
                putExtra(Intent.EXTRA_SUBJECT, "SalahSL · ${normalizeLocationTitle(locationName)}")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            runCatching {
                context.startActivity(Intent.createChooser(intent, "Share SalahSL prayer card"))
            }
        } else {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "SalahSL Sri Lanka Prayer Times")
                putExtra(Intent.EXTRA_TEXT, fallbackText)
            }
            runCatching {
                context.startActivity(Intent.createChooser(intent, "Share prayer times"))
            }
        }
    }

    private fun generateCardUri(
        context: Context,
        locationName: String,
        districtBadge: String?,
        schedule: DailyPrayerTimes,
        format: TimeFormat,
        hijriDateLabel: String?,
        formatter: PrayerFormatter,
    ): Uri {
        val size = 1080
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // 1. Deep OLED dark-emerald base canvas
        canvas.drawColor(Color.parseColor("#070A09"))

        // 2. Subtle top-right radial emerald ambient glow
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                size * 0.86f,
                size * 0.14f,
                size * 0.65f,
                intArrayOf(Color.parseColor("#3310B981"), Color.TRANSPARENT),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), glowPaint)

        // 3. Brand pill ("SALAHSL · SRI LANKA")
        val badgeRect = RectF(72f, 72f, 430f, 126f)
        val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0D261D")
        }
        val badgeStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#5910B981")
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        canvas.drawRoundRect(badgeRect, 27f, 27f, badgeBgPaint)
        canvas.drawRoundRect(badgeRect, 27f, 27f, badgeStrokePaint)

        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#22C55E")
        }
        canvas.drawCircle(104f, 99f, 7f, dotPaint)

        val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#34D399")
            textSize = 24f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.08f
        }
        canvas.drawText("SALAHSL · SRI LANKA", 124f, 108f, badgeTextPaint)

        // 4. Title-cased District Name + Gregorian & Hijri Date
        val cleanLocation = normalizeLocationTitle(locationName)
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F3F6F4")
            textSize = 58f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText(cleanLocation, 72f, 206f, titlePaint)

        val parsedDate = schedule.localDateOrNull()
        val gregorianLabel = parsedDate?.let { formatter.formatFullDate(it) } ?: schedule.date
        val subtitle = listOfNotNull(
            gregorianLabel,
            hijriDateLabel?.takeIf { it.isNotBlank() },
        ).joinToString("  ·  ")

        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#93A19B")
            textSize = 27f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        canvas.drawText(subtitle, 72f, 256f, subtitlePaint)

        if (!districtBadge.isNullOrBlank() && !districtBadge.equals(cleanLocation, ignoreCase = true)) {
            val subLocPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#34D399")
                textSize = 24f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            canvas.drawText(normalizeLocationTitle(districtBadge), 72f, 294f, subLocPaint)
        }

        // 5. Unified Schedule Card Container
        val cardTop = 330f
        val cardBottom = 946f
        val cardRect = RectF(72f, cardTop, size - 72f, cardBottom)
        val cardBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F1412")
        }
        val cardStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#18FFFFFF")
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        canvas.drawRoundRect(cardRect, 32f, 32f, cardBgPaint)
        canvas.drawRoundRect(cardRect, 32f, 32f, cardStrokePaint)

        val slots = PrayerSlot.entries
        val rowHeight = (cardBottom - cardTop) / slots.size
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 36f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 38f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#14FFFFFF")
            strokeWidth = 1.5f
        }

        slots.forEachIndexed { idx, slot ->
            val rowTop = cardTop + idx * rowHeight
            val centerY = rowTop + rowHeight / 2f + 12f
            val isSunrise = slot == PrayerSlot.SUNRISE

            labelPaint.color = if (isSunrise) Color.parseColor("#93A19B") else Color.parseColor("#F3F6F4")
            timePaint.color = if (isSunrise) Color.parseColor("#93A19B") else Color.parseColor("#34D399")

            canvas.drawText(slot.label, 120f, centerY, labelPaint)
            canvas.drawText(
                formatter.formatTime(schedule.timeFor(slot), format),
                size - 120f,
                centerY,
                timePaint,
            )

            if (idx < slots.lastIndex) {
                val divY = rowTop + rowHeight
                canvas.drawLine(116f, divY, size - 116f, divY, dividerPaint)
            }
        }

        // 6. Clean Footer Attribution
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#6E7D76")
            textSize = 23f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        canvas.drawText(
            "Official ACJU Sri Lanka Timetable  ·  salahsl.vercel.app",
            size / 2f,
            1016f,
            footerPaint,
        )

        val dir = File(context.cacheDir, "shared_cards").apply { mkdirs() }
        val file = File(dir, "salahsl_${schedule.slug}_${schedule.date}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
        }
        bitmap.recycle()

        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
    }
}
