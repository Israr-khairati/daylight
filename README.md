# Daylight — Personal Intelligence & Digital Wellbeing

**Daylight** is an offline-first, privacy-focused native Android personal intelligence dashboard built with **Kotlin** and **Jetpack Compose**. Inspired by minimal system wellbeing dashboards such as Vivo Jovi Home and OxygenOS, Daylight tracks screen time, application usage, phone-free intervals, and estimated sleep windows **100% locally on your device**—with no user accounts, no cloud sync, no analytics SDKs, and no internet permission.

- **Current Version:** `v1.0.10` (`versionCode 13`)
- **Latest APK Download:** [GitHub Releases](https://github.com/Israr-khairati/daylight/releases/latest)
- **Platform:** Android 9.0+ (`minSdk 28`, `targetSdk 35`)
- **Primary Target Hardware:** OnePlus Nord 4 (OxygenOS 14 / 15)
- **Authoritative Specification:** [PRD.md](PRD.md)

---

## Screenshots

| Brand & Rhythm | Offline by Design | Sleep Estimation |
| :---: | :---: | :---: |
| ![Daylight hero showcase](docs/screenshots/01-hero.jpg) | ![0 Internet Access offline showcase](docs/screenshots/02-offline-metric.jpg) | ![Automatic sleep estimates showcase](docs/screenshots/03-sleep-estimates.jpg) |
| **Daily Habits** | **Privacy & Themes** | **Trends & Goals** |
| ![Track screen habits showcase](docs/screenshots/04-screen-habits.jpg) | ![Private by default showcase](docs/screenshots/05-privacy.jpg) | ![Spot trends cleanly showcase](docs/screenshots/06-trends.jpg) |

---

## Download, Install & OTA Updates

1. **Direct Download:** Open the [Latest GitHub Release](https://github.com/Israr-khairati/daylight/releases/latest) on Android and tap `Daylight-v1.0.10-release.apk`.
2. **Automatic OTA Updates (while Daylight remains 100% offline):**
   - Daylight never includes `INTERNET` or self-installer permissions, so it does not phone home on its own.
   - Install **[Obtainium](https://obtainium.imranr.dev/)** and add `https://github.com/Israr-khairati/daylight` to receive automatic release notifications and seamless one-tap upgrades (all CI releases and local builds share the same signing certificate).
   - Or open **Settings → Updates & releases** inside Daylight to jump directly to the latest GitHub Release in your browser.
3. **Android 13–15 Sideload Note:** Allow *Install unknown apps* for your browser/Obtainium, and before enabling **Usage Access**, open **Settings → Apps → Daylight → ⋮ (top-right) → Allow restricted settings**.

---

## Core Philosophy & Offline Guarantee

Daylight enforces an **absolute offline architecture** (`0` network capabilities):

- **Forbidden Permissions Absent:** Confirmed absent in merged manifest and built APKs via `aapt2 dump permissions`:
  - `android.permission.INTERNET`
  - `android.permission.ACCESS_NETWORK_STATE` *(WorkManager's transitive declaration is explicitly removed via `tools:node="remove"`)*
  - `android.permission.ACCESS_WIFI_STATE`
  - `android.permission.QUERY_ALL_PACKAGES` *(replaced with `<queries>` scoped only to `ACTION_MAIN` + `CATEGORY_LAUNCHER`)*
  - `android.permission.SCHEDULE_EXACT_ALARM`, `android.permission.USE_EXACT_ALARM` *(optional bedtime reminder uses permission-free `AlarmManager.setWindow`)*
  - Location, Camera, Microphone, Contacts, SMS, and Accessibility services
- **Zero Networking & Telemetry SDKs:** No Firebase, Supabase, Retrofit, OkHttp, Ktor, Volley, Play Services analytics, ads, or crash-reporting libraries.
- **No Auto Backup Leakage:** `android:allowBackup="false"` with explicit empty backup rules and data-extraction rules (`app/src/main/res/xml/`).
- **Honest Non-Medical Sleep Language:** Daylight estimates likely sleep windows strictly from phone inactivity signals and explicitly labels them *"Estimated sleep window based on phone activity"*—never claiming confirmed or medical sleep.

### Permissions Used

| Permission | Requirement | Purpose |
| --- | --- | --- |
| `PACKAGE_USAGE_STATS` | Special Access (Settings) | Reads local `UsageStatsManager` / `UsageEvents` screen and app activity history |
| `POST_NOTIFICATIONS` | Optional (Android 13+) | Delivers local reminders (screen-time goal, per-app limit alerts, bedtime window, weekly summary) only when enabled |
| WorkManager runtime permissions (`WAKE_LOCK`, `RECEIVE_BOOT_COMPLETED`, `FOREGROUND_SERVICE`) | Merged by `androidx.work` | Schedules opt-in local reconciliation (~45 min) without custom boot receivers or permanent foreground services |

---

## Features & Screens

### 1. Onboarding (`5` Steps)
- Explains Daylight's offline-first design and how phone inactivity estimates sleep windows without medical claims.
- Includes dedicated Android 13–15 **Restricted Settings** guidance (*App Info → Allow restricted settings*) for sideloaded APKs when enabling Usage Access, plus optional limited mode if skipped.

### 2. Home Dashboard & Launcher Widget
- **Time-Aware Greeting & Header:** Dynamic greeting, local date header, and Settings shortcut.
- **Last Night Primary Sleep Card:** Estimated sleep duration, bedtime/wake times, timeline interruption bar, delta vs previous night, and confidence summary.
- **Today's Screen Time Card:** Total daily screen-on duration, delta vs yesterday, circular goal/average progress gauge, and top apps breakdown strip.
- **Goal Streaks Strip:** Shows active consecutive-day screen-time and sleep-duration goal streaks directly on Home when goals are configured.
- **Today's Activity Ledger:** Most-used application, app count, longest phone-free break, unlock count, first & last phone pickup times, passive battery percentage/charging snapshot (`BatteryManager`), and a deterministic daily insight (shown only when history exists).
- **Quick Local Notes:** Instant note capture sheet stored locally in SQLite/Room.
- **Offline Home Screen Widget (`DaylightWidgetProvider`):** Glanceable dark launcher widget showing today's screen time, daily goal progress bar, last primary sleep duration, and longest phone-free break—refreshed passively after sync without background polling.

### 3. Sleep Estimation (`Sleep` & `Sleep Details`)
- **Automatic Screen-State Reconstruction:** Analyzes `SCREEN_INTERACTIVE`, `SCREEN_NON_INTERACTIVE`, keyguard (`KEYGUARD_SHOWN`/`KEYGUARD_HIDDEN`), `USER_INTERACTION`, and power events (`DEVICE_SHUTDOWN`/`DEVICE_STARTUP`).
- **Detection Rules:**
  - `3h–14h` net inactivity candidates (`180–840` min) excluding awake phone-use intervals (`durationMinutes` reflects true estimated sleep), with `PRIMARY_SLEEP` vs `NAP` separation.
  - Merges brief wakes (`<= 5` min gap, `10` min budget), bridges nocturnal `>= 90` min sleep bouts across `<= 45` min mid-night phone use (up to `90` min when both bouts `>= 3h`, capped at `90` min cumulative awake time), and filters `< 30s` transient locked wakes via keyguard evidence.
  - Treats `DEVICE_SHUTDOWN` or unpaired `DEVICE_STARTUP` battery-depletion gaps conservatively as interrupted/non-sleep intervals rather than inflating sleep duration.
- **Chronological Night Timeline, Habits & Manual Adjustment:** Renders exact clock-positioned sleep/awake bars on Home and Sleep cards, shows **Night timeline** phase blocks inside `Sleep window details`, tracks bounded **last pre-sleep app** (`45m` window, excluding launcher/SystemUI) and **morning pickup delay** (`0–180m`), and offers **Edit times** (`-15m`/`-5m`/`+5m`/`+15m` steppers) while preserving enclosed night wake segments and locking manual edits from reconciliation overwrites.
- **Weekly Chart, Schedule Averages & History:** Interactive 7-night TalkBack-accessible duration bar chart, virtualized recorded-session list, explainable confidence scores (`0–100`), linked personal notes, and **soft-delete tombstones** preventing historical reconciliation from restoring user-deleted sessions.

### 4. Digital Wellbeing & App Analytics (`Usage` & `App Details`)
- **Date Switcher & Midnight Rollover:** Browse available history days and automatically advance after midnight (`00:00`) upon resume, backed by bounded `90`-day UI streams for fast loading on large histories.
- **Metrics:** Daily screen-on time, unlock count, longest phone-free break, night usage (`11 PM – 6 AM`), 7-day average, and 30-day total.
- **Interactive Charts:** 24-hour hourly usage bar chart and 7-day daily trend chart with touch & TalkBack accessibility inspection.
- **Application Usage List & Per-App Daily Limits:** Virtualized launcher-visible app list cached via a `128`-entry LRU resolver (`PackageManager`), showing foreground durations, percentage shares, optional **daily usage limits** (`15m`, `30m`, `1h`, `2h`, `3h`) configured inside `App Details`, and local once-per-day limit alerts.

### 5. Deterministic Insights Engine (`Insights`)
- Rule-based Kotlin analytics covering weekly sleep averages, bedtime/wake consistency, goal streaks (when configured), pre-sleep app & morning pickup delay habits, daily screen-time averages, top weekly app, day-over-day comparison, night-time phone usage, longest phone-free periods, and routine stability.
- Enforces honest insufficient-data guardrails instead of synthesizing trends from sparse history.

### 6. Settings, Privacy & System Diagnostics
- **Goals & Preferences:** Optional daily screen-time target, sleep duration goal, preferred bedtime/wake window, active **per-app daily limits** management/clearing, theme selector (**Cloud Mist** light default, **Midnight Slate** `#0B1018`, and **True Black AMOLED** `#000000`), and **Periodic background sync** toggle (**Off by default** for `0%` background battery drain).
- **Local Notifications & Bedtime Window:** Optional screen-goal alerts, per-app daily limit notifications, weekly summaries, and a permission-free bedtime reminder scheduled 15 minutes before preferred bedtime (`AlarmManager.setWindow` via non-exported `BedtimeAlarmReceiver`).
- **Local Notes Manager & Data Retention:** Full CRUD management for standalone or sleep-linked notes, plus configurable raw `ScreenEvent` and `BatterySample` pruning (`7–365` days).
- **Privacy, Local Backup & Export:** Record counts overview, selective deletion (sleep / usage / limits / notes / full wipe), date-range selector (`Last 7 days`, `Last 30 days`, `All history`), and explicit **Storage Access Framework** (`CreateDocument` / `OpenDocument`) exports & restore:
  - **CSV:** Formula-injection protection neutralizing leading `=`, `+`, `-`, `@`, `\t`, and whitespace-prefixed formulas.
  - **PDF:** Native Android `PdfDocument` A4 paginated reports featuring an Executive Summary card, sleep timelines & habit attribution, overnight battery drain (`start% -> end%` rate), daily pickups & night usage, Top Apps total + proportional visual bar charts, clean `90`-character word wrapping (`500`-row per-section bound with CSV archive notice), and `Page X of Y` footers.
  - **JSON Backup & Restore (`LocalBackupManager`):** Self-contained schema-v1 backup (`org.json`, `10 MB` cap, bounded sanitization, transactional idempotent merge) that preserves soft-delete tombstones, per-session `timelineSegments`, sleep habit fields, and `appLimits`.
- **Diagnostics Screen:** Live transparency into Usage Access status, Notification permission status, zero-background / optional WorkManager sync state, last successful sync/retrieval timestamps, data completeness, and bounded (`100`-row) sanitized local run logs with manual reconciliation trigger.

---

## Technical Architecture

| Layer | Technology |
| --- | --- |
| Language & UI | Kotlin `2.0.21`, Jetpack Compose (`BOM 2024.12.01`), Material 3 |
| Architecture & DI | MVVM + Clean Domain/Repository Layers, Dagger Hilt `2.53.1` (`KSP`) |
| Persistence | Room SQLite `2.6.1` (`exportSchema = true`, `version = 4` with `MIGRATION_1_2`, `MIGRATION_2_3` & `MIGRATION_3_4`), Preferences DataStore `1.1.1` with `ReplaceFileCorruptionHandler` |
| System & Background | `UsageStatsManager`, `UsageEvents`, `PackageManager`, `BatteryManager`, `AppWidgetManager`, `AlarmManager.setWindow`, opt-in `WorkManager 2.10.0`, `NotificationManager` |
| Tooling & Lockfiles | AGP `8.7.3`, Gradle `8.10.2` with `dependencyLocking` (`app/gradle.lockfile`, `settings-gradle.lockfile`) |
| Testing | JUnit 4, Kotlin Coroutines Test, Robolectric `4.14.1`, Room/WorkManager Testing, Compose UI Testing, AndroidX Instrumentation |

### Project Layout

```text
app/src/main/java/com/daylight/app/
├── core/
│   ├── database/       # DaylightDatabase (Room v4, 9 tables), DatabaseMigrations, Hilt module
│   ├── permissions/    # Usage Access & Notification runtime/settings permission helpers
│   ├── preferences/    # DataStore schema + corruption-safe repository
│   └── utilities/      # Locale-aware formatters, battery-drain summaries & TimeProvider
├── data/
│   ├── entities/       # SleepSession, DailyUsage, HourlyUsage, AppUsage, AppLimit, ScreenEvent, BatterySample, PersonalNote, DiagnosticLog
│   ├── dao/            # Deduplication indices, soft-delete queries, bounded 90d queries, diagnostics
│   └── repository/     # Room repositories + transactional data management
├── domain/
│   ├── sleep/          # Pure Kotlin sleep reconstruction engine, timeline codec & confidence scoring
│   ├── usage/          # Screen/app usage calculator & bounded historical reconciliation sync
│   ├── insights/       # Deterministic weekly/monthly/routine/streak/habit insights rules
│   └── export/         # Range-filtered CSV/PDF exporter & transactional JSON backup/restore manager
├── system/
│   ├── usage/          # Android UsageEvents wrapper & LRU-cached PackageManager metadata resolver
│   ├── battery/        # Direct BatteryManager reader & passive foreground checkpoint tracker
│   ├── widget/         # Offline DaylightWidgetProvider launcher widget
│   └── notifications/  # Local notification channels, limit/goal evaluator & BedtimeAlarmScheduler
├── workers/            # Opt-in WorkManager periodic sync worker & coordination mutex
└── ui/
    ├── home/           # Home dashboard screen & midnight-aware ViewModel
    ├── sleep/          # Sleep screen, details/editor screen & ViewModels
    ├── usage/          # Usage screen, App details/limits screen & ViewModels
    ├── insights/       # Insights screen & ViewModel
    ├── onboarding/     # 5-step onboarding wizard
    ├── settings/       # Goals, active app limits, Preferences, Notifications, Notes management
    ├── privacy/        # Privacy overview, range-filtered export actions, selective/full wipe
    ├── diagnostics/    # Live WorkManager, permission & run-log diagnostics
    ├── components/     # Cards, grouped rows, virtualized list containers, interactive charts
    └── theme/          # Cloud Mist (default), Midnight Slate & True Black AMOLED themes
```

---

## Build, Verification & Release Setup

### Prerequisites
- **JDK:** 17 or 21
- **Android SDK:** `compileSdk 35`, `build-tools 35.0.0`, `minSdk 28`

### Local Commands

```bash
# Run all 63 JVM & Robolectric unit, Room, WorkManager, backup/export, and Compose UI tests
./gradlew testDebugUnitTest --no-daemon

# Compile Android instrumentation smoke test APK
./gradlew assembleDebugAndroidTest --no-daemon

# Run Android Lint checks
./gradlew lintDebug --no-daemon

# Build Debug APK
./gradlew assembleDebug --no-daemon
# Output: app/build/outputs/apk/debug/app-debug.apk

# Build Minified & Signed Release APK (uses DAYLIGHT_KEYSTORE_* env vars or local keystore.properties)
./gradlew assembleRelease --no-daemon

# Verify offline APK permissions (must NOT include INTERNET or ACCESS_NETWORK_STATE)
/opt/android-sdk/build-tools/35.0.0/aapt2 dump permissions app/build/outputs/apk/release/app-release.apk
```

### Release Signing & CI
- **Signing Config:** [app/build.gradle.kts](app/build.gradle.kts) reads `DAYLIGHT_KEYSTORE_PATH`, `DAYLIGHT_KEYSTORE_PASSWORD`, `DAYLIGHT_KEYSTORE_ALIAS`, and `DAYLIGHT_KEY_PASSWORD` environment variables first, with optional fallback to a local gitignored `keystore.properties` for personal sideloading. Keystore credentials and `.apk` binaries are excluded via [.gitignore](.gitignore). Repository secrets store the matching signing certificate (`7d696dc5...92e`) so local and CI APKs upgrade seamlessly in place.
- **Automated CI:** [.github/workflows/android-ci.yml](.github/workflows/android-ci.yml) runs `testDebugUnitTest`, `assembleDebugAndroidTest`, `lintDebug`, `assembleRelease` (`DAYLIGHT_KEYSTORE_BASE64`), `aapt2 dump permissions`, and `apksigner verify`, uploads workflow APK artifacts on `main`, and automatically publishes signed releases + `SHA256SUMS.txt` on `v*` tags.

---

## Verification Status

| Check Area | Environment | Result |
| --- | --- | --- |
| Unit, Room, WorkManager, Backup/Export, Midnight & Compose UI Tests | Build VM (JVM + Robolectric, `360dp` / `2.0x` font scale) | **63 / 63 Passed** (`0` failed, `0` skipped) |
| Android Lint | Build VM | **0 errors**, **0 code/resource warnings** |
| Offline Permission Audit (`aapt2`) | Build VM | **Pass** (Zero `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, `QUERY_ALL_PACKAGES`, `SCHEDULE_EXACT_ALARM`) |
| Minified Release Build (`R8` + GitHub CI Signing) | Build VM / CI | **Pass** (`3.3 MB` minified release APK built & audited) |
| Device Instrumentation Smoke Suite (`androidTest`) | Build VM / Physical Device | Compiled (`app-debug-androidTest.apk`); awaiting `./gradlew connectedDebugAndroidTest` on OnePlus Nord 4 |
| Hardware Runtime, 24–48h Battery, Airplane Mode Reboot & TalkBack | Physical OnePlus Nord 4 | **Pending Manual Device Validation** — see [OnePlus Nord 4 Checklist](docs/ONEPLUS_NORD_4_VALIDATION_CHECKLIST.md) |

---

## Documentation

- [Product Requirements Document (PRD)](PRD.md)
- [Privacy Policy](PRIVACY.md)
- [MIT License](LICENSE)
- [Build & Installation Instructions](docs/BUILD_INSTRUCTIONS.md)
- [Offline Security Audit](docs/OFFLINE_SECURITY_AUDIT.md)
- [Final APK Permission Audit](docs/APK_PERMISSION_AUDIT.md)
- [Sleep Detection Limitations Report](docs/SLEEP_DETECTION_LIMITATIONS_REPORT.md)
- [Battery Design & Testing Report](docs/BATTERY_TESTING_REPORT.md)
- [OnePlus Nord 4 Physical Validation Checklist](docs/ONEPLUS_NORD_4_VALIDATION_CHECKLIST.md)
- [Technical Deviations & Engineering Refinements](docs/TECHNICAL_DEVIATIONS.md)
- [Changelog](CHANGELOG.md)
