package com.example.data.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.RoamScoutApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Restores scheduled offline itinerary reminders after device reboot,
 * app update, clock adjustment, or timezone changes while traveling.
 */
class BootRescheduleReceiver : BroadcastReceiver() {

    private val allowedActions = setOf(
        Intent.ACTION_BOOT_COMPLETED,
        Intent.ACTION_MY_PACKAGE_REPLACED,
        Intent.ACTION_TIME_CHANGED,
        Intent.ACTION_TIMEZONE_CHANGED
    )

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action !in allowedActions) return

        val app = context.applicationContext as? RoamScoutApp ?: return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                withTimeoutOrNull(8_000L) {
                    app.repository.rescheduleAllFutureReminders()
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
