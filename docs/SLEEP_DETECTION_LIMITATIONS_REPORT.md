# Daylight — Sleep Detection Limitations Report

## Core Principle
Daylight estimates sleep windows exclusively from local Android `UsageStatsManager` / `UsageEvents` screen-activity history. **Phone inactivity is never proof of sleep**, and Daylight never claims confirmed or medical sleep.

## Implemented Safeguards
1. **Language & Labels:** UI and exports explicitly describe results as *"Estimated sleep window based on phone activity"* and include per-session confidence breakdowns.
2. **Power-Off & Battery Depletion:** Intervals ending at or containing `DEVICE_SHUTDOWN` or unpaired `DEVICE_STARTUP` (e.g., abrupt 0% battery depletion) are excluded from sleep windows or marked `INTERRUPTED` and never merged across reboots.
3. **Transient Wake Handling:** Sub-30-second wakes are ignored as passive wakes *only* when keyguard telemetry (`KEYGUARD_SHOWN` / `KEYGUARD_HIDDEN`) and `USER_INTERACTION` are available in the stream and confirm the device remained locked. If keyguard history is unavailable, uncertainty is preserved and the wake counts toward the interruption budget.
4. **Interruption Limits:** Short wakes up to **5 minutes** may merge across flanking inactive periods (`>= 15m`) only while cumulative interruptions remain `<= 10 minutes`. Longer active usage splits the candidate window.
5. **Cold-Start Confidence Honesty:** Schedule consistency weights (`40/100`) require `>= 3` prior `PRIMARY_SLEEP` sessions. New installations accurately report Low/Medium confidence rather than fabricating historical baselines.
6. **PRIMARY_SLEEP vs. NAP:** Daytime/secondary `3h+` periods are classified as `NAP` and excluded from overnight consistency calculations and Home's "Last Night" card.

## Real-World Scenarios Daylight Cannot Distinguish
- Reading a physical book, watching TV, or using another device while leaving the phone undisturbed.
- Leaving the phone charging in another room overnight or during the day.
- OxygenOS / Android purging raw `UsageEvents` older than ~7–10 days if Daylight was not opened or background sync was blocked for over a week.
- API 28 (Android 9) missing `DEVICE_SHUTDOWN` / `DEVICE_STARTUP` constants inside `UsageEvents`.
