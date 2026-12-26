# OnePlus Nord 4 — Physical Device Validation Checklist (Pending Manual Execution)

> **Status:** **PENDING** — No physical OnePlus Nord 4 was connected to the build VM (`adb devices` empty). Complete these checks directly on your device after installing `Daylight-v1.0.8-release.apk`.

## 1. Installation & Permissions (OxygenOS 14 / 15)
- [ ] Install `Daylight-v1.0.8-release.apk` (`versionName 1.0.8`, `versionCode 11`) on OnePlus Nord 4 (verified clean in-place upgrade over v1.0.7 via matching signing certificate).
- [ ] Optionally run `./gradlew connectedDebugAndroidTest` via USB ADB to execute `DaylightDeviceInstrumentationTest` (`Room` + `WorkManager` + hardware `PdfDocument`) directly on device.
- [ ] Verify onboarding Steps 1–5 render cleanly in **Cloud Mist** default theme and Material You monochrome adaptive launcher icon renders cleanly.
- [ ] Grant **Usage Access**; verify the "Toggle greyed out -> App Info -> Allow restricted settings" guide works if sideload restriction appears.
- [ ] Verify app labels and icons resolve cleanly for launcher apps without `QUERY_ALL_PACKAGES`.

## 2. Offline & Airplane Mode Verification (PRD Section 16.5)
- [ ] Enable Wi-Fi and mobile data; open Home, Sleep, Usage, Insights, Settings, Privacy, and Diagnostics; confirm zero external network connections.
- [ ] Enable **Airplane Mode**, reboot the OnePlus Nord 4, open Daylight, and verify historical records, sleep estimates, usage charts, and local notes persist intact.
- [ ] Optionally enable local reminders (`POST_NOTIFICATIONS` prompt on Android 13+) and verify local notification delivery.

## 3. Core Functionality, Accessibility & OxygenOS Quirks
- [ ] Check today's screen-on minutes and app list match observed habits reasonably (while keeping foreground app sums independent of total screen-on time).
- [ ] Open Daylight before sleeping and again after waking; confirm `Sleep window details` reports overnight battery percentage used (`start% → end% (X% used)`).
- [ ] Verify waking at night to use the phone splits net sleep cleanly (subtracting awake minutes) and displays each `Estimated sleep` / `Phone used` phase inside **Night timeline**.
- [ ] Verify Always-On Display / Lift-to-Wake / notification peeks do not fracture overnight sleep windows falsely.
- [ ] Verify date transitions across `00:00` midnight refresh Home, Sleep, Usage, and Insights cleanly upon returning to the app.
- [ ] Optionally test **TalkBack** traversal over the Sleep and Usage charts (`HourlyUsageBarChart`, `DailyTrendBarChart`, `SleepDurationBarChart`).
- [ ] Switch between **Cloud Mist**, **Midnight Slate**, and **True Black AMOLED** and test **Periodic background sync** (`Off` by default) in `Settings -> Preferences`.
- [ ] Create/edit/delete a local note from Home, Sleep Details, and Settings -> Local Notes.
- [ ] Delete a sleep session and verify `Diagnostics -> Run Reconciliation Now` does not restore it.
- [ ] Export CSV, PDF, and JSON Backup via `Settings -> Privacy & data`, open CSV/PDF locally, and test `Restore Backup` (confirming duplicates skipped and deleted sessions remain absent).

## 4. Performance & Battery Observations
- [ ] Verify warm launch feels under 2 seconds and dashboard/history scrolling is smooth.
- [ ] Confirm `0%` background battery drain in OxygenOS Battery usage with **Periodic background sync** set to `Off` (default), and verify `Diagnostics` reflects `Disabled (0% background mode)`.
