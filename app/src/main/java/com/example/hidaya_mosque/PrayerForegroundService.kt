package com.example.hidaya_mosque

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.*
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.*

class PrayerForegroundService : Service() {

    private val serviceScope = CoroutineScope(Dispatchers.Main + Job())
    private var updateJob: Job? = null
    private lateinit var repository: PrayerRepository
    private val CHANNEL_ID = "PrayerCountdownChannel"
    private val NOTIFICATION_ID = 1001

    override fun onCreate() {
        super.onCreate()
        repository = PrayerRepository(this)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val initialNotification = createSimpleNotification("Azan: --:--:--", "Iqama: --:--:--")
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, initialNotification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, initialNotification)
        }
        
        startTimer()
        return START_STICKY
    }

    private fun startTimer() {
        updateJob?.cancel()
        updateJob = serviceScope.launch {
            while (isActive) {
                val data = repository.getCachedPrayerTimes()
                if (data != null && data.prayerTimes.isNotEmpty()) {
                    updateNotification(data)
                } else {
                    val errorNotif = createSimpleNotification("Hidaya Mosque", "No data. Open app to fetch.")
                    val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    manager.notify(NOTIFICATION_ID, errorNotif)
                }
                delay(1000)
            }
        }
    }

    private fun createSimpleNotification(title: String, content: String): Notification {
        val pendingIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setSubText("Hidaya Mosque")
            .setContentTitle(title)
            .setContentText(content)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(pendingIntent)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun updateNotification(data: PrayerTimesToday) {
        val now = LocalTime.now()
        val formatter = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
        
        val azanTargets = data.prayerTimes.mapNotNull { prayer ->
            try {
                val time = LocalTime.parse(prayer.azan.uppercase(), formatter)
                prayer.name to time
            } catch (e: Exception) { null }
        }.sortedBy { it.second }

        val iqamaTargets = data.prayerTimes.mapNotNull { prayer ->
            try {
                if (prayer.iqama != "-") {
                    val time = LocalTime.parse(prayer.iqama.uppercase(), formatter)
                    prayer.name to time
                } else null
            } catch (e: Exception) { null }
        }.sortedBy { it.second }

        if (azanTargets.isEmpty() || iqamaTargets.isEmpty()) return

        val nextAzan = azanTargets.firstOrNull { it.second.isAfter(now) } ?: azanTargets.first()
        val nextIqama = iqamaTargets.firstOrNull { it.second.isAfter(now) } ?: iqamaTargets.first()

        val azanSecs = java.time.Duration.between(now, nextAzan.second).seconds.let { if (it < 0) it + 86400 else it }
        val iqamaSecs = java.time.Duration.between(now, nextIqama.second).seconds.let { if (it < 0) it + 86400 else it }

        val azanTimeStr = String.format("%02d:%02d:%02d", azanSecs / 3600, (azanSecs % 3600) / 60, azanSecs % 60)
        val iqamaTimeStr = String.format("%02d:%02d:%02d", iqamaSecs / 3600, (iqamaSecs % 3600) / 60, iqamaSecs % 60)

        // Using ContentTitle for Azan and ContentText for Iqama shows two lines by default on most Androids
        val azanLine = "Azan (${nextAzan.first}): $azanTimeStr"
        val iqamaLine = "Iqama (${nextIqama.first}): $iqamaTimeStr"

        val pendingIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setSubText("Hidaya Mosque") // Small label at the top
            .setContentTitle(azanLine)    // Bold first line
            .setContentText(iqamaLine)     // Second line
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(pendingIntent)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, notification)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Prayer Times Countdown",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        updateJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
