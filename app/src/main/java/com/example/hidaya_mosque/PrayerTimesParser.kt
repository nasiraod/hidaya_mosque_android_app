package com.example.hidaya_mosque

import android.annotation.SuppressLint
import android.util.Log
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.net.ssl.*

class PrayerTimesParser {

    private val gson = Gson()

    // Internal DTOs for the new API
    private data class ApiScheduleResponse(
        val date: String,
        val fajr: ApiPrayerTime,
        val sunrise: String,
        val dhuhr: ApiPrayerTime,
        val asr: ApiPrayerTime,
        val maghrib: ApiPrayerTime,
        val isha: ApiPrayerTime
    )

    private data class ApiPrayerTime(
        val azan: String,
        val iqama: String
    )

    suspend fun fetchPrayerTimes(): PrayerTimesToday = withContext(Dispatchers.IO) {
        val today = LocalDate.now()
        val url = "https://iqama.theisbc.ca/api/v1/schedule?date=$today"
        
        try {
            val json = fetchRawText(url)
            if (json != null) {
                val apiResponse = gson.fromJson(json, ApiScheduleResponse::class.java)
                return@withContext mapResponseToModel(apiResponse)
            }
        } catch (e: Exception) {
            Log.e("PrayerTimesParser", "Error fetching from API: ${e.message}")
        }

        PrayerTimesToday(prayerTimes = emptyList())
    }

    private fun mapResponseToModel(response: ApiScheduleResponse): PrayerTimesToday {
        val prayerTimes = mutableListOf<PrayerTime>()
        val inputFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)
        val outputFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

        fun formatTime(timeStr: String): String {
            return try {
                LocalTime.parse(timeStr, inputFormatter).format(outputFormatter)
            } catch (_: Exception) {
                timeStr
            }
        }

        // Add prayers
        prayerTimes.add(PrayerTime("Fajr", formatTime(response.fajr.azan), formatTime(response.fajr.iqama)))
        prayerTimes.add(PrayerTime("Sunrise", formatTime(response.sunrise), "-"))
        
        // Handle Jumu'ah / Dhuhr logic
        val isFriday = LocalDate.now().dayOfWeek == java.time.DayOfWeek.FRIDAY
        if (isFriday) {
            // Note: The new API labels Friday noon as Dhuhr, but we'll display it as Jumua for the user
            prayerTimes.add(PrayerTime("Jumua", formatTime(response.dhuhr.azan), formatTime(response.dhuhr.iqama)))
        } else {
            prayerTimes.add(PrayerTime("Dhuhr", formatTime(response.dhuhr.azan), formatTime(response.dhuhr.iqama)))
        }

        prayerTimes.add(PrayerTime("Asr", formatTime(response.asr.azan), formatTime(response.asr.iqama)))
        prayerTimes.add(PrayerTime("Maghrib", formatTime(response.maghrib.azan), formatTime(response.maghrib.iqama)))
        prayerTimes.add(PrayerTime("Isha", formatTime(response.isha.azan), formatTime(response.isha.iqama)))

        val now = LocalDateTime.now()
        return PrayerTimesToday(
            prayerTimes = prayerTimes,
            lastUpdated = now.format(DateTimeFormatter.ofPattern("MMM dd, HH:mm:ss")),
            fetchedDate = now.toLocalDate().toString()
        )
    }

    private fun fetchRawText(urlStr: String): String? {
        var connection: HttpURLConnection? = null
        return try {
            val url = URL(urlStr)
            connection = url.openConnection() as HttpURLConnection
            if (connection is HttpsURLConnection) {
                connection.sslSocketFactory = getUnsafeSSLSocketFactory()
                connection.hostnameVerifier = HostnameVerifier { _, _ -> true }
            }
            connection.apply {
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("User-Agent", "Mozilla/5.0")
            }
            if (connection.responseCode == HttpURLConnection.HTTP_OK) {
                connection.inputStream.bufferedReader().use { it.readText() }
            } else null
        } catch (e: Exception) {
            Log.e("PrayerTimesParser", "HTTP Error: ${e.message}")
            null
        } finally {
            connection?.disconnect()
        }
    }

    @SuppressLint("CustomX509TrustManager", "TrustAllX509TrustManager")
    private fun getUnsafeSSLSocketFactory(): SSLSocketFactory {
        val trustAllCerts = arrayOf<TrustManager>(object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {}
            override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {}
            override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
        })
        val sslContext = SSLContext.getInstance("SSL")
        sslContext.init(null, trustAllCerts, SecureRandom())
        return sslContext.socketFactory
    }
}
