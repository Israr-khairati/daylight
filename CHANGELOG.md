# Changelog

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
