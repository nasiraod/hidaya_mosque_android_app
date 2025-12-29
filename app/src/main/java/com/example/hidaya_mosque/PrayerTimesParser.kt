package com.example.hidaya_mosque

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.net.ssl.*

class PrayerTimesParser {

    suspend fun fetchPrayerTimes(): PrayerTimesToday = withContext(Dispatchers.IO) {
        val allResults = mutableListOf<List<PrayerTime>>()
        val today = LocalDate.now()
        val isFriday = today.dayOfWeek == DayOfWeek.FRIDAY

        val urls = listOf(
            "https://theisbc.ca/prayer-times/tv/maintable",
            "https://theisbc.ca/prayer-times/tv/main2",
            "https://theisbc.ca/"
        )

        try {
            for (url in urls) {
                val text = fetchRawText(url) ?: continue
                val extracted = extractPrayersFromText(text)
                
                if (extracted.size >= 5) {
                    val cleaned = extracted.filter { 
                        if (it.name.contains("Jumua", true)) isFriday else true 
                    }.map { 
                        if (it.name.contains("Sunrise", true)) it.copy(iqama = "-") else it 
                    }
                    allResults.add(cleaned)
                    if (url.contains("maintable") && cleaned.size >= 5) break
                }
            }
        } catch (e: Exception) {
            Log.e("PrayerTimesParser", "Global error: ${e.message}")
        }

        val bestList = allResults.maxByOrNull { it.size } ?: emptyList()
        val uniqueList = bestList.distinctBy { it.name.lowercase() }
        
        // Chronological sort
        val sortedList = sortChronologically(uniqueList)

        val now = LocalDateTime.now()
        val lastUpdated = now.format(DateTimeFormatter.ofPattern("MMM dd, HH:mm:ss"))
        val fetchedDate = now.toLocalDate().toString()

        PrayerTimesToday(
            prayerTimes = sortedList,
            lastUpdated = lastUpdated,
            fetchedDate = fetchedDate
        )
    }

    private fun sortChronologically(list: List<PrayerTime>): List<PrayerTime> {
        val formatter = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
        return list.sortedBy { prayer ->
            try {
                LocalTime.parse(prayer.azan.uppercase(), formatter)
            } catch (e: Exception) {
                // If parsing fails, use a predefined order for stability
                val order = listOf("Fajr", "Sunrise", "Dhuhr", "Jumua", "Asr", "Maghrib", "Isha")
                val index = order.indexOfFirst { prayer.name.contains(it, true) }
                LocalTime.MIDNIGHT.plusMinutes(if (index != -1) index.toLong() else 999L)
            }
        }
    }

    private fun extractPrayersFromText(text: String): List<PrayerTime> {
        val list = mutableListOf<PrayerTime>()
        val prayerNames = listOf(
            "Fajr" to listOf("Fajr"),
            "Sunrise" to listOf("Sunrise", "Shuruq"),
            "Dhuhr" to listOf("Dhuhr", "Zuhr", "Zohr"),
            "Asr" to listOf("Asr"),
            "Maghrib" to listOf("Maghrib", "Maghreb"),
            "Isha" to listOf("Isha"),
            "Jumua" to listOf("Jumua", "Jumu'ah")
        )

        val timeRegex = """(\d{1,2}:\d{2})\s?([AP]M)""".toRegex(RegexOption.IGNORE_CASE)
        val cleanText = text.replace(Regex("\\s+"), " ")

        for ((displayName, searchNames) in prayerNames) {
            for (searchName in searchNames) {
                val index = cleanText.indexOf(searchName, ignoreCase = true)
                if (index != -1) {
                    val chunk = cleanText.substring(index, (index + 300).coerceAtMost(cleanText.length))
                    val matches = timeRegex.findAll(chunk).toList()
                    
                    if (matches.isNotEmpty()) {
                        // Normalize format to "h:mm AM/PM" (with space and uppercase)
                        fun normalize(match: MatchResult): String {
                            val time = match.groupValues[1]
                            val ampm = match.groupValues[2].uppercase()
                            return "$time $ampm"
                        }

                        val azan = normalize(matches[0])
                        val iqama = if (matches.size > 1) normalize(matches[1]) else azan
                        list.add(PrayerTime(displayName, azan, iqama))
                        break 
                    }
                }
            }
        }
        return list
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
                setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                instanceFollowRedirects = true
            }
            if (connection.responseCode == HttpURLConnection.HTTP_OK) {
                val html = connection.inputStream.bufferedReader().use { it.readText() }
                Jsoup.parse(html).text() 
            } else null
        } catch (e: Exception) { 
            null 
        } finally {
            connection?.disconnect()
        }
    }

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
