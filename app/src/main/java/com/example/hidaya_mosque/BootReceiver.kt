package com.example.hidaya_mosque

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            val repository = PrayerRepository(context)
            if (repository.isNotificationEnabled()) {
                val serviceIntent = Intent(context, PrayerForegroundService::class.java)
                context.startForegroundService(serviceIntent)
            }
            // Also re-enqueue background work
            PrayerUpdateWorker.enqueuePeriodicWork(context)
        }
    }
}
