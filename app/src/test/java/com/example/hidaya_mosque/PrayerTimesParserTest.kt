package com.example.hidaya_mosque

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Test

class PrayerTimesParserTest {

    @Test
    fun testFetchPrayerTimes() = runBlocking {
        val parser = PrayerTimesParser()
        val result = parser.fetchPrayerTimes()
        
        println("Fetched: ${result.prayerTimes.size} prayers")
        result.prayerTimes.forEach { 
            println("${it.name}: Azan=${it.azan}, Iqama=${it.iqama}")
        }
        
        assertNotNull(result)
        assertFalse("Prayer times should not be empty", result.prayerTimes.isEmpty())
        
        // Basic validation of the new API format (h:mm a)
        val timePattern = """\d{1,2}:\d{2}\s[AP]M""".toRegex()
        result.prayerTimes.forEach { prayer ->
            assert(prayer.azan.matches(timePattern)) { "Azan format wrong: ${prayer.azan}" }
            if (prayer.iqama != "-") {
                assert(prayer.iqama.matches(timePattern)) { "Iqama format wrong: ${prayer.iqama}" }
            }
        }
    }
}
