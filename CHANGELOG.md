# Changelog

## [1.0.10] — 2026-12-29 (`versionCode 13`)
### Dawn-to-Dusk Sun & Moon Launcher Logo, Status Bar Vector & Onboarding Emblem
- **Adaptive Launcher Icon Redesign (`ic_launcher_background`, `ic_launcher_foreground`):** Replaced dark icon layers with diagonal Cloud Mist dawn-blue -> peach -> coral -> twilight-indigo gradient framing a balanced 72dp-cropped S-wave, rising 5-ray golden sun dome, and deep midnight-indigo dusk dome cradling a silver-white crescent moon.
- **Material You Monochrome & Notification Icons (`ic_launcher_monochrome`, `ic_notification`, `LocalNotificationHelper`):** Added transparent `evenOdd` crescent-moon cutouts so Android 13–15 themed launchers and status bar notifications (`24dp` monochrome vector) render cleanly without solid icon blobs.
- **Onboarding Step 1 Sync (`OnboardingScreen`):** Updated `DaylightHorizonMark` welcome badge to render the exact adaptive sunrise-to-moon squircle artwork cleanly across Compose previews and device screens.
- **Verification:** `63 / 63` JVM/Robolectric tests pass (`0` failed, `0` skipped), `0` Lint errors and `0` code/resource warnings, and signed release APK (`3,492,082` bytes) passes `aapt2` & `apksigner` checks.

## [1.0.9] — 2026-12-28 (`versionCode 12`)
### Home Widget, Per-App Limits, Sleep Habits, Goal Streaks & Enhanced PDF/CSV Reports
- **Offline Home Screen Widget (`DaylightWidgetProvider`):** Glanceable dark launcher widget showing today's screen time, daily goal progress bar, last primary sleep duration, and longest phone-free break without network permissions or background polling.
- **Per-App Daily Time Limits & Alerts (`AppLimitEntity`, `UsageScreen`, `GoalsScreen`, `LocalNotificationHelper`):** Set daily usage limits (`15m`, `30m`, `1h`, `2h`, `3h`, or custom clear) from App Details and review/clear active limits from Settings -> Goals; fires a local once-per-day alert when notifications are enabled.
- **Optional Permission-Free Bedtime Alarm (`BedtimeAlarmScheduler`, `BedtimeAlarmReceiver`):** Schedules an internal `AlarmManager.setWindow` reminder 15 minutes before preferred bedtime when Sleep Schedule Reminder + Preferred Bedtime + Notifications are enabled, with zero `SCHEDULE_EXACT_ALARM` or `USE_EXACT_ALARM` permissions.
- **Sleep Habits & Manual Time Editor (`SleepSyncEngine`, `SleepViewModel`, `SleepDetailsScreen`, `InsightsEngine`):** Tracks bounded pre-sleep app (`45m` pre-onset window, excluding launcher/SystemUI), post-wake pickup delay (`0–180m`), and lets users manually adjust sleep start/end times (`isManuallyEdited = true`) while clipping/preserving night wake segments and blocking reconciliation overwrites.
- **Goal Streaks (`InsightsEngine`, `HomeScreen`, `InsightsScreen`):** Computes consecutive daily streaks against configured screen-time and sleep-duration goals without inventing targets when unconfigured.
- **Upgraded Reports & Performance (`LocalDataExporter`, `PackageMetadataResolver`, Room `v4`):** Added date-range presets (`Last 7 days`, `Last 30 days`, `All history`) in `PrivacyScreen`, executive summary + proportional PDF bar charts + night timelines + daily pickup/night-usage columns + `Page X of Y` footers, fixed overnight battery span rate calculation, added 128-entry package metadata LRU cache, bounded UI streams to 90 days, and shipped Room `v4` (`MIGRATION_3_4`) with JSON backup/restore parity.
- **Verification:** `63 / 63` JVM/Robolectric tests pass (`0` failed, `0` skipped), `0` Lint errors and `0` code/resource warnings, and debug/release APKs pass `aapt2 dump permissions` zero-network audit.

## [1.0.8] — 2026-12-26 (`versionCode 11`)
### Net Split-Night Sleep Calculation, Night Timeline & Showcase Gallery
- **Net Sleep Calculation & Split-Night Merging (`SleepDetectionEngine`, `SleepSyncEngine`):** Excludes awake phone-use minutes from calculated `durationMinutes` across both brief (`<= 5m`) checks and mid-night wakeups; bridges nocturnal `>= 90m` sleep bouts separated by `<= 45m` phone activity (up to `90m` when both bouts `>= 3h`, capped at `90m` total night wake time and blocked across shutdown/reboot gaps); automatically consolidates superseded legacy split rows without losing linked notes.
- **True Proportional Timeline Bar & Chronological Phase View (`SleepComponents`, `SleepDetailsScreen`):** Replaced centered placeholder wake markers with exact clock-positioned `SLEEP` vs `AWAKE_PHONE` segments across Home, Sleep, and Session Details cards; added a dedicated **Night timeline** breakdown inside `Sleep window details` showing exact start–end times, phase status, and durations (with live `ScreenEventDao` reconstruction fallback for older rows).
- **Room `v3` Migration & Backup Support:** Added `timelineSegments` (`@ColumnInfo(defaultValue = "''")`) with deterministic `MIGRATION_2_3`, schema `3.json`, `LocalBackupManager` export/restore round-trip support, and updated `README.md` with the 6-slide Cloud Mist showcase gallery (`docs/screenshots/`).
- **Verification:** `56 / 56` JVM/Robolectric tests pass (`0` failed, `0` skipped — including split-night consolidation, `MIGRATION_2_3`, backup round-trip, and `SleepDetailsScreen` Compose UI tests), `0` Lint errors and `0` code/resource warnings, and release APK passes `aapt2 dump permissions` zero-network audit.

## [1.0.7] — 2026-12-25 (`versionCode 10`)
### Production Readiness Hardening, Local JSON Backup/Restore & Strings Externalization
- **Local JSON Backup & Transactional Restore (`LocalBackupManager`):** Added **Export Backup** (`CreateDocument("application/json")`) and **Restore Backup** (`OpenDocument`) under `Settings -> Privacy & data`, using built-in `org.json` with a `10 MB` cap, strict `formatVersion = 1` validation, bounded field sanitization, `@Transaction` atomic merge, idempotent duplicate skipping, and tombstone respect so deleted sleep sessions are never resurrected.
- **Compose UI Resource Externalization (`strings.xml`):** Extracted static UI labels across all screens and chart components into `res/values/strings.xml` with proper `<plurals>` and `formatted="false"` flags for localization readiness and zero Lint resource warnings.
- **Diagnostic Privacy & CI Toolchain Updates:** Sanitized `UsageSyncEngine` exception categories stored in `DiagnosticLogEntity` / `UsageSyncOutcome.Failed`, updated `.github/workflows/android-ci.yml` to `actions/checkout@v7`, `actions/setup-java@v6`, and `actions/upload-artifact@v7` (Node 24), and added root [LICENSE](LICENSE) (MIT) and [PRIVACY.md](PRIVACY.md).
- **Verification:** `51 / 51` JVM/Robolectric tests pass (`0` failed, `0` skipped), `0` Lint errors and `0` code/resource warnings, `0` `unslop-anything` mobile findings across `75` files, and `3.3 MB` signed release APK passes `aapt2` and `apksigner` verification.

## [1.0.6] — 2026-12-25 (`versionCode 9`)
### Public Releases, Consistent Keystore & External OTA Updates
- **Public Signed GitHub Releases & Obtainium OTA:** Made `Israr-khairati/daylight` public and updated `.github/workflows/android-ci.yml` to verify `apksigner` certificates, upload workflow APK artifacts, and auto-publish signed `Daylight-v<version>-release.apk` + `SHA256SUMS.txt` assets to GitHub Releases on `v*` tags (`DAYLIGHT_KEYSTORE_*` repository secrets matching local dev signing key `7d696dc5...92e`).
- **Offline-Safe Update Shortcut in Settings:** Added **Updates & releases** under `Settings` opening `https://github.com/Israr-khairati/daylight/releases/latest` via Android's browser/Obtainium `ACTION_VIEW` intent without adding `INTERNET` or `REQUEST_INSTALL_PACKAGES` permissions.
- **Deterministic CI Synchronization:** Synchronized `DaylightApplication.startupWorkSyncJob` before `WorkManagerTestInitHelper` in WorkManager Robolectric tests to eliminate startup cancellation races across CI runners.
- **Verification:** `48 / 48` JVM/Robolectric tests pass (`0` failed, `0` skipped), `0` Kotlin/Compose/resource Lint warnings, `0` `unslop-anything` mobile findings across `74` files, and `3.1 MB` signed release APK passes `aapt2` and `apksigner` verification.

## [1.0.5] — 2026-12-25 (`versionCode 8`)
### Battery Drain Calculation & Strict Zero-Background Optimization
- **Overnight Battery Drain Calculation:** Added `BatterySampleEntity` (`Room` schema v2 with deterministic `MIGRATION_1_2`) and `BatteryCheckpointTracker` to log lightweight foreground battery readings on `MainActivity` `onStart`/`onStop` and sync runs without background polling, alarms, or receivers.
- **Sleep Summary & Export:** `SleepSyncEngine` matches bedtime (`<= 60m` before sleep) and wake (`+-45m`) battery checkpoints cleanly; `Sleep window details`, `Sleep`, `Home`, and CSV/PDF exports report total overnight drain and hourly rate (e.g. `53% → 41% (12% used)`), or clearly note when starting % is missing without fabricating history.
- **Strict Zero-Background Default:** Added `backgroundSyncEnabled` (default `false`), cancelling `WorkManager` periodic runs automatically unless manually enabled in `Settings -> Preferences`; updated `Diagnostics` and `AndroidBatteryStatusProvider` (`BATTERY_PROPERTY_CAPACITY` / `BATTERY_PROPERTY_STATUS` direct reads before sticky fallback) to eliminate unnecessary background wakeups and IPC calls.
- **Verification:** `47 / 47` JVM/Robolectric tests pass (`0` failed, `0` skipped — including Room `MIGRATION_1_2`, overnight battery delta matching, zero-background `WorkManager` cancellation, and Compose UI coverage), `0` Kotlin/Lint code warnings, `0` `unslop-anything` mobile findings across `74` files, and `3.1 MB` signed APK verified via `aapt2` & `apksigner`.

## [1.0.4] — 2026-12-24 (`versionCode 7`)
### Redesigned UI & Themes
- **Cloud Mist Default Light Theme (`ThemeMode.CLOUD_MIST`):** Added airy sky-mist gradient atmospheric canvas (`DaylightScreenBackground`), frosted pearl focal hero cards (`DaylightHeroCard`), pure crisp white grouped sheets (`#FFFFFF`), high-contrast jet-black (`#111318`) capsule CTAs and value callout badges (`DaylightCalloutBadge`), and emerald positive trend deltas (`#19935B`).
- **Dark Theme Preservation:** Retained **Midnight Slate** (`#0B1018`) and **True Black AMOLED** (`#000000`) selectable under `Settings -> Preferences`, with reactive edge-to-edge system bar appearance switching and adaptive light/dark window splash configuration.
- **Zenvest Chart Polish:** Redesigned `DailyTrendBarChart` with a smooth Bezier trend line, vertical gradient fill, interactive node marker, crosshair rule, and floating onyx callout tooltip; updated sleep duration bars and screen headers to match.
- **Verification:** `44 / 44` JVM/Robolectric tests pass (`0` failed, `0` skipped — including Cloud Mist hero, trend curve, and `SleepScreen` Compose render tests + `360dp` / `2.0x` font scaling), `0` Lint errors and `0` Kotlin/Compose/resource warnings, `0` `unslop-anything` mobile findings across `71` files, `aapt2 dump permissions` confirms zero forbidden permissions in Debug & Signed Release (`3.1 MB`) APKs.

## [1.0.3] — 2026-12-23 (`versionCode 6`)
### Hardened & Fixed
- **Preferences Resilience:** Added `ReplaceFileCorruptionHandler` to `daylight_preferences` DataStore so corrupted preference files recover cleanly on both reads and writes.
- **Data Export Safety & Completeness:** Hardened CSV formula-prefix neutralization for leading tabs/whitespace (`\t`, leading spaces before `=`, `+`, `-`, `@`), added clean multi-line PDF word-wrapping (`90`-char line width), raised PDF per-section limit from `30` to `500` rows, and added an explicit CSV-archive notice whenever a section exceeds `500` rows.
- **Midnight Rollover & List Virtualization:** Replaced eager initialization date keys in `HomeViewModel`, `InsightsViewModel`, `UsageViewModel`, `SleepViewModel`, and `AppDetailsViewModel` with reactive date state refreshed on resume; virtualized Sleep session lists and Usage app/daily logs using `LazyColumn` `itemsIndexed`.
- **Accessibility & Android Lint Cleanup:** Resolved all app Kotlin, Compose, and adaptive launcher icon Lint warnings (`ConstantLocale`, `AutoboxingStateCreation`, `ModifierParameter`, `MonochromeLauncherIcon`, `ObsoleteSdkInt`) and added TalkBack semantics (`Role.Button`, `selected`, `contentDescription`) to interactive Sleep and Usage chart bars.
- **Release Tooling & Testing:** Added environment-variable release signing support (`DAYLIGHT_KEYSTORE_*`) with `keystore.properties` fallback, Gradle dependency locking (`app/gradle.lockfile`), `.github/workflows/android-ci.yml` offline permission CI workflow, and `app/src/androidTest/` instrumentation smoke tests.
- **Verification:** `42 / 42` JVM/Robolectric tests pass, `0` code/resource Lint warnings (`0` errors), `0` `unslop-anything` mobile findings across `71` files. Physical OnePlus Nord 4 verification remains a separate manual device step.

## [1.0.2] — 2026-12-23 (`versionCode 5`)
- Completed mobile visual polish and `unslop-anything` audit (`0` findings across `61` files), verified `39 / 39` unit/UI tests at `360dp` width and `2.0x` font scaling.

## [1.0.1] — 2026-12-23 (`versionCode 4`)
- Replaced clipped multi-column stat boxes and tiny sparklines with full-width grouped ledger rows, unified `16dp` rounded hairline surfaces, interactive touch-selectable charts, and `FlowRow` goal/date chips.

## [1.0.0] — 2026-12-23 (`versionCode 3`)
- Initial full implementation across Phases 1–6: offline Room database with soft-delete tombstones, `UsageStatsManager` / `UsageEvents` usage tracking, automatic sleep window estimation (`PRIMARY_SLEEP` and `NAP`), WorkManager 45-minute background reconciliation, Insights engine, local notes, SAF CSV/PDF export, Diagnostics, and dark-first Material 3 Compose UI (`Midnight Slate` & `True Black AMOLED`).
