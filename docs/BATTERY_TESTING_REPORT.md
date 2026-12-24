# Daylight — Battery Design & Testing Report (v1.0.4)

## VM Architectural Verification (Completed)
1. **No Permanent Foreground Service:** Daylight uses WorkManager (`DaylightSyncWorker`) at a 45-minute periodic interval (15-minute flex) without `startForeground` services.
2. **No Continuous Polling / Sensors:** Battery level and charging state are read passively on demand via `BatteryManager` (`AndroidBatteryStatusProvider`) during UI refresh and reconciliation runs—no sticky background broadcast loops, no wakelock polling, and no location/accelerometer listeners.
3. **Incremental Transactional Processing:** `UsageSyncEngine` queries bounded overlapping windows (`48h` after initial 7-day backfill), throttles rapid foreground refreshes (`60s` cooldown), deduplicates `ScreenEventEntity` at SQLite level (`INSERT IGNORE`), and wraps writes in a single Room `@Transaction`.
4. **No Retry Loops on Revoked Permission:** `DaylightSyncWorker` returns `Result.success()` (logged as `SKIPPED_NO_PERMISSION`) rather than `Result.retry()` when Usage Access is disabled.
5. **Virtualized Lists & Optional OLED Themes:** History lists in Sleep and Usage screens render via `LazyColumn` `itemsIndexed` for minimal composition overhead, and users can switch from the default **Cloud Mist** light theme to **Midnight Slate** (`#0B1018`) or **True Black AMOLED** (`#000000`) to minimize OLED power draw on the OnePlus Nord 4.

## Physical Device Battery Profiling (Pending — Not Executed in VM)
> Because no OnePlus Nord 4 was connected to the build VM, multi-day battery drain measurements (`adb shell dumpsys batterystats` and OxygenOS Settings -> Battery percentage over 24–48 hours) are **pending** on-device validation (see `ONEPLUS_NORD_4_VALIDATION_CHECKLIST.md`).
