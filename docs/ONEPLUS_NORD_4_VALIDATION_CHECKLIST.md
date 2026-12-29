# OnePlus Nord 4 — Physical Device Validation Checklist (Pending Manual Execution)

> **Status:** **PENDING** — No physical OnePlus Nord 4 was connected to the build VM (`adb devices` empty). Complete these checks directly on your device after installing `Daylight-v1.0.10-release.apk`.

## 1. Installation & Permissions (OxygenOS 14 / 15)
- [ ] Install `Daylight-v1.0.10-release.apk` (`versionName 1.0.10`, `versionCode 13`) on OnePlus Nord 4 (verify clean in-place upgrade over v1.0.9 via matching signing certificate).
- [ ] Optionally run `./gradlew connectedDebugAndroidTest` via USB ADB to execute `DaylightDeviceInstrumentationTest` (`Room` + `WorkManager` + hardware `PdfDocument`) directly on device.
- [ ] Verify the new Dawn-to-Dusk sunrise & crescent moon launcher icon (Squircle/Circle/Material You monochrome cutout), onboarding Step 1 badge, and status bar notification icon (`ic_notification`) render cleanly in OxygenOS 14/15.
- [ ] Grant **Usage Access**; verify the "Toggle greyed out -> App Info -> Allow restricted settings" guide works if sideload restriction appears.
- [ ] Verify app labels and icons resolve cleanly for launcher apps without `QUERY_ALL_PACKAGES`.

## 2. Offline & Airplane Mode Verification (PRD Section 16.5)
- [ ] Enable Wi-Fi and mobile data; open Home, Sleep, Usage, Insights, Settings, Privacy, and Diagnostics; confirm zero external network connections.
- [ ] Enable **Airplane Mode**, reboot the OnePlus Nord 4, open Daylight, and verify historical records, sleep estimates, usage charts, and local notes persist intact.
- [ ] Optionally enable local reminders (`POST_NOTIFICATIONS` prompt on Android 13+) and verify local notification delivery, including optional 15m pre-bedtime window reminder and per-app limit alerts.

## 3. Core Functionality, Accessibility & OxygenOS Quirks
- [ ] Add the **Daylight** Home Screen Widget and verify screen time, goal bar, primary sleep, and longest phone-free break update after syncing.
- [ ] Check today's screen-on minutes and app list match observed habits reasonably (while keeping foreground app sums independent of total screen-on time).
- [ ] Set a per-app daily usage limit from **App Details** (`15m`–`3h`), confirm the badge shows on **Usage**, and manage/clear active limits under **Settings -> Goals**.
- [ ] Open Daylight before sleeping and again after waking; confirm `Sleep window details` reports overnight battery percentage used (`start% → end% (X% used)`), last app before sleep, and morning pickup delay.
- [ ] Verify waking at night to use the phone splits net sleep cleanly (subtracting awake minutes) and displays each `Estimated sleep` / `Phone used` phase inside **Night timeline**.
- [ ] Adjust bedtime/wake time via **Edit times** inside **Sleep window details**, then re-run **Diagnostics -> Run Reconciliation Now** and confirm manual edits stay intact.
- [ ] Configure screen-time and sleep goals under **Settings -> Goals** and verify goal streaks display accurately on **Home** and **Insights** when consecutive days qualify.
- [ ] Verify Always-On Display / Lift-to-Wake / notification peeks do not fracture overnight sleep windows falsely.
- [ ] Verify date transitions across `00:00` midnight refresh Home, Sleep, Usage, and Insights cleanly upon returning to the app.
- [ ] Optionally test **TalkBack** traversal over the Sleep and Usage charts (`HourlyUsageBarChart`, `DailyTrendBarChart`, `SleepDurationBarChart`).
- [ ] Switch between **Cloud Mist**, **Midnight Slate**, and **True Black AMOLED** and test **Periodic background sync** (`Off` by default) in `Settings -> Preferences`.
- [ ] Create/edit/delete a local note from Home, Sleep Details, and Settings -> Local Notes.
- [ ] Delete a sleep session and verify `Diagnostics -> Run Reconciliation Now` does not restore it.
- [ ] Select `Last 7 days`, `Last 30 days`, or `All history` in `Settings -> Privacy & data`, export CSV, PDF (check Executive Summary, Night timeline, visual bars, and `Page X of Y` footers), and JSON Backup, and test `Restore Backup` (confirming limits/habits/duplicates/tombstones handle cleanly).

## 4. Performance & Battery Observations
- [ ] Verify warm launch feels under 2 seconds and dashboard/history scrolling is smooth.
- [ ] Confirm `0%` background battery drain in OxygenOS Battery usage with **Periodic background sync** set to `Off` (default), and verify `Diagnostics` reflects `Disabled (0% background mode)`.
