# Daylight — Battery Design & Testing Report (v1.0.5)

## VM Architectural Verification (Completed)
1. **Strict Zero-Background Default:** Periodic WorkManager sync (`DaylightSyncWorker`, 45-minute interval) is **disabled (`false`) by default** so Daylight consumes `0%` background CPU/battery when closed; users can optionally opt in under `Settings -> Preferences`. Never uses `startForeground` services, alarms, sensors, or manifest battery receivers.
2. **Direct Low-Overhead Battery Checkpoints:** `AndroidBatteryStatusProvider` queries `BatteryManager.BATTERY_PROPERTY_CAPACITY` and `BATTERY_PROPERTY_STATUS` first without sticky broadcast allocation unless unavailable. `BatteryCheckpointTracker` passively records foreground lifecycle (`onStart`/`onStop`) and sync checkpoints (`>= 5m` interval / delta-deduplicated).
3. **Incremental Transactional Processing:** `UsageSyncEngine` queries bounded overlapping windows (`48h` after initial 7-day backfill), throttles rapid foreground refreshes (`60s` cooldown), deduplicates `ScreenEventEntity` and `BatterySampleEntity` at SQLite level (`INSERT IGNORE`), and wraps writes in single Room `@Transaction` blocks.
4. **No Retry Loops on Revoked Permission:** `DaylightSyncWorker` (when enabled) returns `Result.success()` (`SKIPPED_NO_PERMISSION`) rather than `Result.retry()` when Usage Access is disabled.
5. **Virtualized Lists & Optional OLED Themes:** History lists in Sleep and Usage screens render via `LazyColumn` `itemsIndexed` for minimal composition overhead, and users can switch from the default **Cloud Mist** light theme to **Midnight Slate** (`#0B1018`) or **True Black AMOLED** (`#000000`) to minimize OLED power draw on the OnePlus Nord 4.

## Physical Device Battery Profiling (Pending — Not Executed in VM)
> Because no OnePlus Nord 4 was connected to the build VM, multi-day battery drain measurements (`adb shell dumpsys batterystats` and OxygenOS Settings -> Battery percentage over 24–48 hours) are **pending** on-device validation (see `ONEPLUS_NORD_4_VALIDATION_CHECKLIST.md`).
