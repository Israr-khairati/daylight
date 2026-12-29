# Daylight — Offline Security Audit (v1.0.10)

## Audit Scope
Static manifest, dependency classpath, code-level network capability, storage recovery, backup exposure, diagnostic sanitization, and data export audit on `Daylight-v1.0.10-release.apk` (`versionCode 13`, `versionName 1.0.10`).

## Findings

| Check | Status | Verification Evidence |
| --- | --- | --- |
| **`android.permission.INTERNET`** | **PASS (Absent)** | Confirmed absent via `aapt2 dump permissions` on `app-debug.apk` and `Daylight-v1.0.10-release.apk`, merged manifest inspection, `OfflineManifestAndWorkManagerTest`, and `DaylightDeviceInstrumentationTest`. |
| **`android.permission.ACCESS_NETWORK_STATE`** | **PASS (Stripped)** | Transitive permission from `androidx.work:work-runtime-ktx` stripped via `tools:node="remove"` in `AndroidManifest.xml`; confirmed absent via `aapt2` and Robolectric test. |
| **`android.permission.ACCESS_WIFI_STATE`** | **PASS (Absent)** | Confirmed absent in merged manifest and both APKs. |
| **`QUERY_ALL_PACKAGES`** | **PASS (Absent)** | Replaced with launcher-scoped `<queries>` (`ACTION_MAIN` + `CATEGORY_LAUNCHER`). |
| **Networking & Telemetry Libraries** | **PASS (Zero found)** | `releaseRuntimeClasspath` contains zero Firebase, Supabase, Retrofit, OkHttp, Ktor, Volley, Google Play Services, Ads, or crash-reporting SDKs; locked via `app/gradle.lockfile`. |
| **Cloud / Device Auto Backups** | **PASS (Disabled)** | `android:allowBackup="false"`, `fullBackupContent="@xml/backup_rules_empty"`, and `dataExtractionRules="@xml/data_extraction_rules_empty"` prevent Android backup extraction. |
| **Remote Fonts / Images / Assets** | **PASS (Local only)** | System typography + bundled XML adaptive/monochrome icon vectors + Compose `Canvas` charts + Android `PdfDocument`; zero network asset loaders. |
| **DataStore Corruption Recovery** | **PASS** | Configured `ReplaceFileCorruptionHandler { emptyPreferences() }` on `daylight_preferences`, verified against corrupt bytes for both read and write paths. |
| **Local Data Export & JSON Backup** | **PASS** | CSV, PDF & JSON backup/restore run only on explicit user action via Storage Access Framework (`CreateDocument` / `OpenDocument`); CSV neutralizes formula prefixes (`=`, `+`, `-`, `@`, `\t`), PDF supports `Last 7 days` / `Last 30 days` / `All history` filtering with clean wrapping (`500`-row cap + CSV notice), and JSON restore enforces `10 MB` cap, `formatVersion = 1`, field sanitization (including `appLimits` and sleep habit fields), `@Transaction` idempotency, and deleted-session tombstone preservation. |
| **Diagnostic Error Sanitization** | **PASS** | `UsageSyncEngine` maps internal exceptions to bounded categories (`UsageSyncEngineTest`), preventing system path or stack leakage in diagnostic logs and UI. |

## Pending Physical Device Check
- Live packet/connection observation on **OnePlus Nord 4** with Wi-Fi + mobile data active and Airplane Mode reboot verification (see `ONEPLUS_NORD_4_VALIDATION_CHECKLIST.md`).
