# Masjid Al-Hidayah App - Technical Documentation

This document provides a detailed overview of the Hidaya Mosque Android application, explaining how the different modules interact to provide real-time prayer times, background synchronization, and dynamic UI components.

---

## 1. High-Level Architecture
The app follows a **Single Source of Truth (SSoT)** pattern. All data is fetched and processed in one place, stored in a local cache, and then distributed to the UI components (App, Widget, and Notifications).

- **Data Source**: ISBC Website (`theisbc.ca`)
- **Persistence**: `SharedPreferences` (JSON via Gson)
- **UI Framework**: Jetpack Compose & Jetpack Glance

---

## 2. Core Components

### A. PrayerTimesParser.kt (The Scraper)
This is the "brain" of the data retrieval. Because the target website uses dynamic widgets, a standard HTML parser isn't enough.
- **Multi-URL Strategy**: It attempts to fetch from simplified "TV" views first, which contain cleaner text data.
- **Regex Scraper**: Instead of relying on fragile HTML tags, it uses Regular Expressions to find prayer names (including Arabic variations) and extract the time strings.
- **Time Normalization**: It forces all extracted times into a standard `h:mm AM/PM` format to ensure the app's internal logic stays consistent.
- **SSL Bypass**: It includes a custom `SSLSocketFactory` to handle the specific SSL certificate mismatch on the mosque's widget provider server.

### B. PrayerRepository.kt (The Storage)
Acts as the bridge between the network and the UI.
- **Serialization**: Uses **Gson** to convert the complex `PrayerTimesToday` object into a JSON string for storage.
- **Metadata**: Stores the `fetchedDate` and `lastUpdated` timestamp to prevent unnecessary network calls and inform the user of data freshness.

### C. PrayerWorkManager.kt (Background Sync)
Ensures the app stays updated without being opened.
- **WorkManager**: Schedules a periodic task every 4 hours.
- **Smart Fetching**: Before downloading, it checks the local repository. If data for the current date already exists, it skips the network call to save battery and data.
- **Instant Updates**: After a successful fetch, it immediately triggers an update to the Home Screen Widget.

---

## 3. User Interface Modules

### D. MainActivity.kt (The Main App)
- **Live State**: Uses a 1-second loop (`LaunchedEffect`) to update the "Current Time" state, which triggers real-time countdown recalculations for the UI.
- **Dynamic Calculation**: Countdowns are calculated locally by comparing the current device time with the Azan and Iqama times stored in the cache.
- **Permissions**: Handles the Android 13+ `POST_NOTIFICATIONS` runtime permission.

### E. PrayerWidget.kt (Home Screen Widget)
Built using **Jetpack Glance**, this is a compacted version of the app.
- **Dynamic Scaling**: Uses a mathematical "Scale Factor" based on the actual width and height of the widget window. This allows the font to grow or shrink so that the 7 rows (on Fridays) always fit perfectly in a 3x2 space.
- **Read-Only**: The widget *never* fetches from the internet. It strictly reads from the `PrayerRepository`, ensuring it is fast and never gets "stuck on loading."
- **Next Highlighting**: Intelligently highlights the upcoming Iqama row and stops highlighting after the final prayer of the day (Isha) is completed.

### F. PrayerForegroundService.kt (Live Notification)
Provides a persistent, non-dismissible notification.
- **Foreground Service**: Runs as a separate system process to ensure the countdown stays accurate even when the phone is locked.
- **Dual-Line Display**: Uses the `Title` slot for Azan and the `Text` slot for Iqama to show both lines in the collapsed view without needing to expand the notification.

---

## 4. Special Features Logic

1.  **Friday Logic**: The code checks `LocalDate.now().dayOfWeek`. If it's not Friday, the "Jumu'ah" entry is automatically filtered out of the list.
2.  **Chronological Sorting**: The parser converts string times (e.g., "12:40 PM") into `LocalTime` objects to sort the list correctly, ensuring Jumu'ah appears between Dhuhr and Asr.
3.  **Adaptive Icon**: The app icon is an **Adaptive Vector Icon**, designed with a safe-zone mosque logo and a brand-colored background to look professional on all Android versions.

---

## 5. Development Debugging
- **Refresh Button**: Forces an immediate fetch and cache update.
- **"Retrieved" Timestamp**: Visible in both the app and widget to verify sync timing.
- **Manual Refresh**: Tapping anywhere on the Home Screen Widget triggers an immediate update from the local cache.
