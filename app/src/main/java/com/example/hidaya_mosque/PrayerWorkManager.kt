package com.example.hidaya_mosque

import android.content.Context
import android.util.Log
import androidx.glance.appwidget.updateAll
import androidx.work.*
import java.time.LocalDate
import java.util.concurrent.TimeUnit

class PrayerUpdateWorker(
    context: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        Log.d("PrayerUpdateWorker", "Background check started...")
        val repository = PrayerRepository(applicationContext)
        val today = LocalDate.now().toString()

        // Check if we already have valid data for today
        val cachedData = repository.getCachedPrayerTimes()
        if (cachedData != null && cachedData.fetchedDate == today && cachedData.prayerTimes.isNotEmpty()) {
            Log.d("PrayerUpdateWorker", "Data for today ($today) already exists. Skipping network fetch.")
            return Result.success()
        }

        Log.d("PrayerUpdateWorker", "Cache is stale or empty. Starting background fetch...")
        return try {
            val parser = PrayerTimesParser()
            
            // Fetch fresh data from website
            val data = parser.fetchPrayerTimes()
            
            if (data.prayerTimes.isNotEmpty()) {
                Log.d("PrayerUpdateWorker", "Fetch successful, saving data for date: ${data.fetchedDate}")
                // Save to shared repository
                repository.savePrayerTimes(data)
                
                // Update Widget
                PrayerWidget().updateAll(applicationContext)
                
                Result.success()
            } else {
                Log.w("PrayerUpdateWorker", "Fetch returned empty data.")
                Result.retry()
            }
        } catch (e: Exception) {
            Log.e("PrayerUpdateWorker", "Error during background fetch", e)
            Result.retry()
        }
    }

    companion object {
        private const val WORK_NAME = "PrayerUpdateWork"

        fun enqueuePeriodicWork(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            // Run every 4 hours to ensure we catch the update shortly after midnight.
            // doWork() now handles checking if a fetch is actually necessary.
            val workRequest = PeriodicWorkRequestBuilder<PrayerUpdateWorker>(
                4, TimeUnit.HOURS 
            )
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                workRequest
            )
        }
    }
}
