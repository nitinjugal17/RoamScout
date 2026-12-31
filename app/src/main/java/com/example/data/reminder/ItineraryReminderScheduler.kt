package com.example.data.reminder

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import java.util.Calendar

object ItineraryReminderScheduler {

    const val CHANNEL_ID = "roam_scout_itinerary"
    const val EXTRA_ITEM_ID = "extra_item_id"
    const val EXTRA_TITLE = "extra_title"
    const val EXTRA_SUBTITLE = "extra_subtitle"
    const val EXTRA_PLACE_ID = "extra_place_id"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Trip Itinerary Reminders",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Alerts for scheduled tourist spots, restaurants, and custom stops"
                    enableVibration(true)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun computeTriggerMillis(
        startDateEpochDay: Long,
        dayIndex: Int,
        startMinuteOfDay: Int,
        minutesBefore: Int
    ): Long {
        val cal = Calendar.getInstance().apply {
            // Interpret epochDay in local timezone cleanly
            val utcMillis = (startDateEpochDay + (dayIndex - 1).coerceAtLeast(0)) * 86_400_000L
            val utcCal = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
                timeInMillis = utcMillis
            }
            set(
                utcCal.get(Calendar.YEAR),
                utcCal.get(Calendar.MONTH),
                utcCal.get(Calendar.DAY_OF_MONTH),
                startMinuteOfDay / 60,
                startMinuteOfDay % 60,
                0
            )
            set(Calendar.MILLISECOND, 0)
            add(Calendar.MINUTE, -minutesBefore.coerceAtLeast(0))
        }
        return cal.timeInMillis
    }

    fun scheduleReminder(
        context: Context,
        itemId: Long,
        title: String,
        subtitle: String,
        placeId: String?,
        triggerAtMillis: Long
    ): Boolean {
        ensureChannel(context)
        if (triggerAtMillis <= System.currentTimeMillis() + 5_000L) {
            cancelReminder(context, itemId)
            return false
        }
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        val pendingIntent = buildPendingIntent(context, itemId, title, subtitle, placeId)
        return runCatching {
            // Play-policy-friendly inexact idle-aware alarm (no restricted SCHEDULE_EXACT_ALARM permission)
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
            true
        }.getOrElse {
            runCatching {
                alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
                true
            }.getOrDefault(false)
        }
    }

    fun cancelReminder(context: Context, itemId: Long) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, ItineraryReminderReceiver::class.java)
        val pending = PendingIntent.getBroadcast(
            context,
            requestCodeFor(itemId),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        ) ?: return
        runCatching {
            alarmManager.cancel(pending)
            pending.cancel()
        }
    }

    private fun buildPendingIntent(
        context: Context,
        itemId: Long,
        title: String,
        subtitle: String,
        placeId: String?
    ): PendingIntent {
        val intent = Intent(context, ItineraryReminderReceiver::class.java).apply {
            putExtra(EXTRA_ITEM_ID, itemId)
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_SUBTITLE, subtitle)
            if (!placeId.isNullOrBlank()) putExtra(EXTRA_PLACE_ID, placeId)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCodeFor(itemId),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun requestCodeFor(itemId: Long): Int = (itemId and 0x7FFFFFFFL).toInt().coerceAtLeast(1)
}
