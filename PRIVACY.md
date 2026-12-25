# Privacy Policy — Daylight

**Effective Date:** December 25, 2026  
**Application:** Daylight (`com.daylight.app`)  
**Repository:** https://github.com/Israr-khairati/daylight

Daylight is built on an **absolute offline architecture**. Your digital wellbeing data, sleep window estimates, app usage summaries, battery checkpoints, and personal notes never leave your device unless you explicitly export a file using Android's document picker.

## 1. Zero Network & Zero Telemetry Guarantee

Daylight does not request or include:
- `android.permission.INTERNET`
- `android.permission.ACCESS_NETWORK_STATE`
- `android.permission.ACCESS_WIFI_STATE`
- Analytics, advertising, crash reporting, remote configuration, cloud sync, or user account SDKs

No background telemetry, diagnostic upload, or remote update polling occurs from inside the application. Optional links in Settings (`Updates & releases`) launch your device's browser or package manager (such as Obtainium) only when tapped directly by you.

## 2. Information Processed Locally on Your Device

When you grant permission, Daylight processes the following strictly on-device:
- **Usage Access (`PACKAGE_USAGE_STATS`):** Queries Android's local `UsageStatsManager` / `UsageEvents` for interactive screen transitions (`SCREEN_INTERACTIVE`, `SCREEN_NON_INTERACTIVE`, keyguard, shutdown/startup timestamps) and per-application foreground durations. Does **not** access messages, contacts, location, audio, camera, notification text, or browser URLs.
- **Installed App Metadata (`<queries>` launcher intent only):** Resolves user-facing launcher app names and icons via Android `PackageManager` without `QUERY_ALL_PACKAGES`.
- **Passive Battery State (`BatteryManager`):** Reads instant battery percentage and charging status strictly while Daylight runs in the foreground (or during optional user-enabled periodic sync) to compute overnight sleep charge delta.
- **Personal Notes & Goals:** Stores optional user notes, sleep/screen goals, theme preferences, and diagnostic run logs locally.
- **Notifications (`POST_NOTIFICATIONS`, Android 13+ optional):** Requested only if you enable local reminders.

## 3. Storage, Encryption & Backup Scope

- **Private App Sandbox:** Structured analytics live in local SQLite (`Room` database `daylight.db`) and Preferences `DataStore` (`daylight_preferences.preferences_pb`) inside your app's private data directory protected by Android File-Based Encryption (`FBE`).
- **Auto Backups Disabled:** `android:allowBackup="false"` with empty backup and extraction XML rules prevents Android cloud/ADB auto-backups from copying personal usage or sleep history off-device.
- **One-Way & User-Controlled Backups:** You can explicitly export records to CSV or A4 PDF reports, or save and restore local JSON archives via Android Storage Access Framework (`CreateDocument` / `OpenDocument`). Restores validate format and bounds locally on-device.

## 4. Retention & Deletion Controls

- **Configurable Raw Retention:** Raw screen events and passive battery checkpoints default to `30` days retention (`14`–`90` days configurable under **Settings → Preferences**).
- **Soft-Delete Tombstones:** Deleting an estimated sleep session permanently suppresses automatic recreation of that time window during historical reconciliation.
- **Instant Deletion:** Under **Settings → Privacy & Data Management**, you can delete sleep records, delete usage history, or permanently wipe all local application data at any time. Uninstalling Daylight removes all private app storage immediately.

## 5. Non-Medical Disclaimer

Daylight estimates possible sleep windows purely from phone inactivity signals and displays *"Estimated sleep window based on phone activity"*. It is not a medical device and does not diagnose sleep disorders or measure clinical sleep stages.

## 6. Contact

Questions or security reports can be opened on the public repository issue tracker:  
https://github.com/Israr-khairati/daylight/issues
