# Project Memory: Masjid Al-Hidayah App (Hidaya Mosque)

This file serves as a persistent technical memory for the project's state, architectural decisions, and ongoing development notes.

## 1. Core Architecture
- **Pattern**: Single Source of Truth (SSoT).
- **Data Flow**: ISBC API (`iqama.theisbc.ca`) -> `PrayerTimesParser` (JSON Parser) -> `PrayerRepository` (Persistence) -> UI Components.
- **UI Stack**: 
    - **Main App**: Jetpack Compose (Material 3).
    - **Home Screen Widget**: Jetpack Glance (Material 3).
- **Background Work**: `WorkManager` running `PrayerUpdateWorker` every 4 hours.

## 2. Technical Implementation Details

### A. Parser Logic (`PrayerTimesParser.kt`)
- **Data Source**: Fetches from `https://iqama.theisbc.ca/api/v1/schedule?date=YYYY-MM-DD`.
- **API Capabilities**: Supports range queries using `start_date` and `end_date` (e.g., `?start_date=2026-01-01&end_date=2026-12-31`), which allows fetching a full year of data in one call.
- **Extraction Strategy**: 
    - Uses `Gson` to parse the API's JSON response.
    - **Normalization**: API returns 24-hour format (e.g., `13:08`). The parser converts these to `h:mm a` (e.g., `1:08 PM`) to maintain consistency with existing UI and sorting logic.
- **Security**: Continues to use `getUnsafeSSLSocketFactory` and a permissive `HostnameVerifier` to handle certificate issues on the mosque's subdomains.

### B. Background Sync (`PrayerWorkManager.kt`)
- **Smart Fetching**: Before hitting the network, the worker checks if `cachedData.fetchedDate == today`. If true, it skips the fetch to save battery/data.
- **Policy**: Uses `ExistingPeriodicWorkPolicy.UPDATE` to ensure only one worker is active.
- **Reliability**: Exponential backoff (30 mins) for failed fetches.

### C. Foreground Service (`PrayerForegroundService.kt`)
- **Android 14+**: Uses `FOREGROUND_SERVICE_TYPE_SPECIAL_USE` for API 34+ compliance.
- **Notification Engine**: Runs a 1-second ticker loop.
- **UI**: Shows two lines (Azan Countdown in Title, Iqama Countdown in Text). Uses `IMPORTANCE_LOW` to remain silent during updates.

### D. Main UI & Permissions (`MainActivity.kt`)
- **Dual Countdowns**: Calculates separate "Next Azan" and "Next Iqama" timers in real-time.
- **Permission Flow**: Handles Android 13+ `POST_NOTIFICATIONS` via `rememberLauncherForActivityResult`.
- **State**: Tracks `isNotificationEnabled` in `SharedPreferences` to auto-start the service on app launch.

### E. Widget Scaling & UI (`PrayerWidget.kt`)
- **Adaptive Math**: Calculates `scaleFactor` against a 240x180 baseline.
- **Bilingual Display**: Uses a hardcoded `arabicNames` map for labels like "Dhuhr (ظهر)".
- **Row Density**: Scales font size by 0.85x if 7 rows (Friday) are present to prevent clipping.

## 3. Tech Stack
- **Language**: Kotlin | **Networking**: HttpURLConnection | **JSON**: Gson.
- **Jetpack**: Compose, Glance, WorkManager, Lifecycle, Core-KTX.

## 4. Maintenance & Diagnostic Tools
- **API Stability**: The app now depends on the `iqama` subdomain API. This is significantly more stable than HTML scraping.
- **Diagnostic Test (`FetchWebsiteTest.kt`)**: Located in `src/test`, this file acts as a network probe to verify API responses and explore new endpoints. It is designed to fail on purpose to display the fetched JSON in the test report.
- **Jumu'ah**: The API labels Friday noon as `dhuhr`. The parser dynamically renames it to `Jumua` if `LocalDate.now()` is Friday.
- **Sunrise**: Handled as a special case without an Iqama time (`-`).

## 5. Future Roadmap
- **Full Year Offline**: Use the range API (`start_date`/`end_date`) to download and cache the entire year's schedule, allowing the app to work without internet for long periods.
- **Schedule View**: Implement a screen to view future prayer times in a list or calendar format.
