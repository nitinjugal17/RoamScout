package com.example.ui

import com.example.data.model.DistanceUnit
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object Formatters {
    fun distance(km: Double, unit: DistanceUnit): String {
        val safeKm = if (km.isFinite()) km.coerceAtLeast(0.0) else 0.0
        return when (unit) {
            DistanceUnit.KM -> if (safeKm < 1.0) "${(safeKm * 1000).toInt()} m" else String.format(Locale.US, "%.1f km", safeKm)
            DistanceUnit.MI -> {
                val miles = safeKm * 0.621371
                if (miles < 0.2) "${(miles * 5280).toInt()} ft" else String.format(Locale.US, "%.1f mi", miles)
            }
        }
    }

    fun relativeTime(timestampMs: Long): String {
        val diff = (System.currentTimeMillis() - timestampMs).coerceAtLeast(0L)
        val sec = diff / 1000L
        return when {
            sec < 60 -> "Just now"
            sec < 3600 -> "${sec / 60}m ago"
            sec < 86400 -> "${sec / 3600}h ago"
            else -> "${sec / 86400}d ago"
        }
    }

    fun bytes(b: Long): String {
        val safe = b.coerceAtLeast(0L)
        return when {
            safe < 1024 -> "$safe B"
            safe < 1024 * 1024 -> String.format(Locale.US, "%.1f KB", safe / 1024.0)
            safe < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.1f MB", safe / (1024.0 * 1024.0))
            else -> String.format(Locale.US, "%.2f GB", safe / (1024.0 * 1024.0 * 1024.0))
        }
    }

    fun todayEpochDay(): Long {
        val local = Calendar.getInstance()
        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH))
        }
        return utc.timeInMillis / 86_400_000L
    }

    fun formatEpochDay(epochDay: Long, pattern: String = "EEE, MMM d"): String {
        val sdf = SimpleDateFormat(pattern, Locale.getDefault()).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return sdf.format(Date(epochDay * 86_400_000L))
    }

    fun formatMinuteOfDay(minuteOfDay: Int): String {
        val clamped = minuteOfDay.coerceIn(0, 1439)
        val hour24 = clamped / 60
        val min = clamped % 60
        val amPm = if (hour24 < 12) "AM" else "PM"
        val hour12 = when {
            hour24 == 0 -> 12
            hour24 > 12 -> hour24 - 12
            else -> hour24
        }
        return String.format(Locale.US, "%d:%02d %s", hour12, min, amPm)
    }

    fun formatDuration(startMin: Int, endMin: Int): String {
        val diff = (endMin - startMin).coerceAtLeast(15)
        val h = diff / 60
        val m = diff % 60
        return when {
            h > 0 && m > 0 -> "${h}h ${m}m"
            h > 0 -> "${h}h"
            else -> "${m}m"
        }
    }

    fun reminderLabel(minutesBefore: Int): String = when (minutesBefore) {
        0 -> "At start"
        10 -> "10m before"
        15 -> "15m before"
        30 -> "30m before"
        60 -> "1h before"
        120 -> "2h before"
        else -> "${minutesBefore}m before"
    }
}
