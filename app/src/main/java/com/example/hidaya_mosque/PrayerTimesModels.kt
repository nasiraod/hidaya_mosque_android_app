package com.example.hidaya_mosque

data class PrayerTime(
    val name: String,
    val azan: String,
    val iqama: String
)

data class PrayerTimesToday(
    val prayerTimes: List<PrayerTime> = emptyList(),
    val nextPrayerName: String? = null,
    val countdown: String? = null,
    val lastUpdated: String? = null,
    val fetchedDate: String? = null // Format: YYYY-MM-DD
)
