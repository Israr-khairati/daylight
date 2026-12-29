# Daylight — Final APK Permission Audit (v1.0.10)

**Tooling:** `/opt/android-sdk/build-tools/35.0.0/aapt2` & `apksigner`  
**Debug APK:** `app/build/outputs/apk/debug/app-debug.apk` (`62,600,142` bytes / `60 MB`, `com.daylight.app.debug`)  
**Release APK:** `Daylight-v1.0.10-release.apk` (`3,492,082` bytes / `3.3 MB`, `com.daylight.app`, `versionCode 13`, `apksigner` SHA-256 `7d696dc5...92e` verified)  
**AndroidTest APK:** `app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk` (`2,564,768` bytes / `2.4 MB`)

## Permissions Observed in Final Release APK (`aapt2 dump permissions`)

| Permission | Source | Purpose & Compliance |
| --- | --- | --- |
| `android.permission.PACKAGE_USAGE_STATS` | Daylight `AndroidManifest.xml` | Required special access granted manually by user in Android Settings for local `UsageStatsManager` queries. |
| `android.permission.POST_NOTIFICATIONS` | Daylight `AndroidManifest.xml` | Optional runtime permission on Android 13+ requested only when user enables local reminders. |
| `android.permission.WAKE_LOCK` | `androidx.work:work-runtime-ktx` | Internal WorkManager execution wake lock during periodic local reconciliation. |
| `android.permission.RECEIVE_BOOT_COMPLETED` | `androidx.work:work-runtime-ktx` | WorkManager's internal `RescheduleReceiver` for reboot persistence (no custom app boot receiver added). |
| `android.permission.FOREGROUND_SERVICE` | `androidx.work:work-runtime-ktx` | Merged by WorkManager library manifest; Daylight does not invoke `setForeground()` or run permanent foreground services. |
| `com.daylight.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` | `androidx.core:core` | Signature-level internal AndroidX receiver protection permission. |

## Forbidden Permissions Confirmed Absent
- `android.permission.INTERNET` — **ABSENT**
- `android.permission.ACCESS_NETWORK_STATE` — **ABSENT** (stripped with `tools:node="remove"`)
- `android.permission.ACCESS_WIFI_STATE` — **ABSENT**
- `android.permission.QUERY_ALL_PACKAGES` — **ABSENT**
- `android.permission.SCHEDULE_EXACT_ALARM`, `android.permission.USE_EXACT_ALARM` — **ABSENT** (optional bedtime reminder uses permission-free `AlarmManager.setWindow`)
- `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`, `RECORD_AUDIO`, `CAMERA`, `READ_CONTACTS`, `READ_SMS` — **ABSENT**

## Added Manifest Receivers (`v1.0.9`)
- `BedtimeAlarmReceiver` — `android:exported="false"` (internal alarm delivery only)
- `DaylightWidgetProvider` — `android:exported="true"` with `android.appwidget.action.APPWIDGET_UPDATE` (standard Android home screen widget contract, `android.permission` networkless)
