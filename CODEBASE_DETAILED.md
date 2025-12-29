# Masjid Al-Hidayah App - Detailed Code Explainer

This document provides a deep dive into the specific logic and code implementation of the Hidaya Mosque application.

---

## 1. System Architecture Diagram

This diagram illustrates how data flows from the website into your device's UI components through a **Single Source of Truth** pattern.

```text
          [ ISBC WEBSITE ]
                 |
                 v (Scrape / Regex)
        [ PRAYER TIMES PARSER ]
                 |
        +--------+--------+
        |                 |
        v                 v
 [ MAIN ACTIVITY ] <-> [ PRAYER WORK MANAGER ]
 (Manual Refresh)      (Background Sync)
        |                 |
        +--------+--------+
                 |
                 v (Save JSON)
        [ PRAYER REPOSITORY ]
        (SharedPreferences Cache)
                 |
        +--------+--------+----------------+
        |                 |                |
        v                 v                v
 [ MAIN ACTIVITY ] [ PRAYER WIDGET ] [ FOREGROUND SERVICE ]
 (Real-time UI)    (Home Screen)     (Live Notification)
```

---

## 2. Data Retrieval: `PrayerTimesParser.kt`

The parser is the most complex part of the app because it handles non-standard, dynamic web content.

### A. SSL Security Bypass
Since the mosque's widget provider has an SSL certificate mismatch, we manually bypass verification to allow the connection:

```kotlin
private fun getUnsafeSSLSocketFactory(): SSLSocketFactory {
    val trustAllCerts = arrayOf<TrustManager>(object : X509TrustManager {
        override fun checkClientTrusted(...) {} // Trusts all
        override fun checkServerTrusted(...) {} // Trusts all
        override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
    })
    val sslContext = SSLContext.getInstance("SSL")
    sslContext.init(null, trustAllCerts, SecureRandom())
    return sslContext.socketFactory
}
```

### B. Regex Data Extraction
Instead of searching for HTML tags (which can change), we treat the page as a raw text stream and look for patterns:

```kotlin
// Matches times like "6:25 AM" or "12:45 PM"
val timeRegex = """(\d{1,2}:\d{2})\s?([AP]M)""".toRegex(RegexOption.IGNORE_CASE)

// Normalizes mismatched formats (e.g. "12:40pm" -> "12:40 PM")
fun normalize(match: MatchResult): String {
    val time = match.groupValues[1]
    val ampm = match.groupValues[2].uppercase()
    return "$time $ampm"
}
```

---

## 3. Background Task: `PrayerWorkManager.kt`

This handles the automated daily update without user intervention.

### A. Intelligent Throttling
To save battery, the worker checks if the data we already have is for "today" before making a network call:

```kotlin
val cachedData = repository.getCachedPrayerTimes()
if (cachedData != null && cachedData.fetchedDate == today) {
    // If date matches, skip the fetch and finish early
    return Result.success()
}
```

---

## 4. The Widget: `PrayerWidget.kt`

The widget uses **Jetpack Glance** and features a highly customized dynamic layout.

### A. Dual-Dimension Scaling Math
To ensure the widget looks good on everything from a small phone to a large tablet, we calculate a `scaleFactor`:

```kotlin
val size = LocalSize.current
val widthScale = (size.width.value / 240f).coerceIn(0.6f, 1.5f)
val heightScale = (size.height.value / 180f).coerceIn(0.6f, 1.5f)

// minOf ensures we fit the most restricted dimension
val scaleFactor = minOf(widthScale, heightScale)
```

### B. Friday Adjustment
When an extra row (Jumu'ah) is added, the table body font shrinks automatically to prevent Isha from clipping:

```kotlin
val rowCount = data.prayerTimes.size
val rowScale = if (rowCount > 6) 0.85f else 1.0f // 15% smaller on Fridays
val contentSize = (10.5 * scaleFactor * rowScale).sp
```

---

## 5. Notification: `PrayerForegroundService.kt`

The non-dismissible notification provides a live countdown.

### A. The 1-Second Loop
The service maintains its own lifecycle and runs a coroutine loop to keep the timer ticking:

```kotlin
updateJob = serviceScope.launch {
    while (isActive) {
        val data = repository.getCachedPrayerTimes()
        updateNotification(data) // Push text update to system tray
        delay(1000) // Wait 1 second
    }
}
```

---

## 6. UI: `MainActivity.kt`

The main app interface handles real-time calculations and system settings.

### A. 24h/12h Detection
The app automatically matches the user's Android system clock setting:

```kotlin
val is24HourFormat = DateFormat.is24HourFormat(context)
val displayFormatter = if (is24HourFormat) {
    DateTimeFormatter.ofPattern("HH:mm")
} else {
    DateTimeFormatter.ofPattern("h:mm a")
}
```
