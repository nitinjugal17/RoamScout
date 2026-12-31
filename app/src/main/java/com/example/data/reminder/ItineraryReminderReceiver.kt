package com.example.data.reminder

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

class ItineraryReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val itemId = intent.getLongExtra(ItineraryReminderScheduler.EXTRA_ITEM_ID, 0L)
        val title = intent.getStringExtra(ItineraryReminderScheduler.EXTRA_TITLE) ?: "Upcoming Stop"
        val subtitle = intent.getStringExtra(ItineraryReminderScheduler.EXTRA_SUBTITLE) ?: "Scheduled in your Roam Scout itinerary"
        val placeId = intent.getStringExtra(ItineraryReminderScheduler.EXTRA_PLACE_ID)

        ItineraryReminderScheduler.ensureChannel(context)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("open_tab", "plan")
            if (!placeId.isNullOrBlank()) putExtra("open_place_id", placeId)
        }
        val tapPending = PendingIntent.getActivity(
            context,
            (itemId and 0x7FFFFFFFL).toInt().coerceAtLeast(1),
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, ItineraryReminderScheduler.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_roam)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setStyle(NotificationCompat.BigTextStyle().bigText(subtitle))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(tapPending)
            .build()

        runCatching {
            NotificationManagerCompat.from(context)
                .notify((itemId and 0x7FFFFFFFL).toInt().coerceAtLeast(1), notification)
        }
    }
}
