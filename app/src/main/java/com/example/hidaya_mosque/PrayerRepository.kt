package com.example.hidaya_mosque

import android.content.Context
import com.google.gson.Gson

class PrayerRepository(context: Context) {
    private val prefs = context.getSharedPreferences("prayer_prefs", Context.MODE_PRIVATE)
    private val gson = Gson()

    fun savePrayerTimes(data: PrayerTimesToday) {
        val json = gson.toJson(data)
        prefs.edit().putString("cached_prayer_times", json).apply()
    }

    fun getCachedPrayerTimes(): PrayerTimesToday? {
        val json = prefs.getString("cached_prayer_times", null)
        return if (json != null) {
            try {
                gson.fromJson(json, PrayerTimesToday::class.java)
            } catch (e: Exception) {
                null
            }
        } else null
    }

    fun isNotificationEnabled(): Boolean {
        return prefs.getBoolean("notification_enabled", false)
    }

    fun setNotificationEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("notification_enabled", enabled).apply()
    }
}
