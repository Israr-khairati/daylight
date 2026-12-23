# Daylight — Product Requirements Document (PRD)

| Field | Specification |
| --- | --- |
| **Product** | Daylight — Personal Intelligence & Digital Wellbeing |
| **Platform** | Android |
| **Target Device** | OnePlus Nord 4 |
| **Distribution** | Standalone APK |
| **Development Language** | Kotlin |
| **UI Framework** | Jetpack Compose |
| **Minimum Android Version** | Android 9 (API 28) |
| **Architecture** | Native Android, offline-first |
| **Document Version** | 1.0 |
| **Status** | Development Specification |

---

## 1. Product Overview

### 1.1 Vision

Daylight is a privacy-first Android personal intelligence dashboard that helps users understand their daily digital habits, sleep patterns, phone usage, and personal routines.

The experience takes inspiration from Vivo Jovi Home, bringing useful personal information together in one clean, intelligent dashboard.

Unlike cloud-based wellbeing applications, Daylight processes and stores everything locally on the device.

The application automatically analyses phone activity to estimate potential sleep periods, tracks screen time, provides usage statistics, and generates meaningful insights.

### 1.2 Core Concept

Daylight should answer questions such as:

- How long did I probably sleep last night?
- When did I put my phone down?
- When did I first use my phone after waking?
- How much time did I spend on my phone today?
- Which applications consume most of my time?
- Am I maintaining a consistent sleep schedule?
- How has my phone usage changed this week?
- When am I most active on my phone?

### 1.3 Product Philosophy

1. **Privacy first:** All processing happens locally.
2. **Automatic tracking:** Avoid unnecessary manual input.
3. **Useful intelligence:** Present meaningful insights instead of overwhelming statistics.
4. **Honest data:** Never fabricate missing information.
5. **Minimal interaction:** Important information should be available immediately.
6. **Native experience:** The application should feel like a polished Android application.
7. **Zero internet access:** The application must work without network access.

---

## 2. Goals and Non-Goals

### 2.1 Primary Goals

- Build a complete personal dashboard.
- Automatically estimate sleep periods using phone inactivity.
- Track daily and historical screen time.
- Provide application-wise usage analytics.
- Display weekly and monthly trends.
- Generate deterministic, locally calculated insights.
- Maintain historical data using a local database.
- Work reliably in the background.
- Provide privacy controls and local data export.
- Deliver a standalone APK.

### 2.2 Non-Goals

The initial version must not include:

- Cloud synchronisation.
- User accounts or authentication.
- Online AI or cloud-based analysis.
- Social features.
- Advertising.
- Subscription functionality.
- Online weather information.
- Remote notifications.
- Health-device integration.
- Medical sleep diagnosis.
- REM, deep-sleep or light-sleep detection.
- Heart-rate or oxygen monitoring.
- Access to messages, notification contents or browsing history.
- Launcher replacement functionality.

---

## 3. Absolute Offline Architecture

This is a non-negotiable product requirement.

Daylight must not have application-level internet access.

### 3.1 Network Restrictions

The application must not include:

- `android.permission.INTERNET`
- `android.permission.ACCESS_NETWORK_STATE`
- `android.permission.ACCESS_WIFI_STATE`
- Firebase.
- Supabase.
- Retrofit.
- OkHttp.
- Ktor networking.
- Volley.
- Cloud APIs.
- Remote analytics.
- Crash reporting services that transmit data.
- Remote configuration.
- Online AI APIs.
- Remote image or font loading.
- Runtime asset downloads.

No application feature should attempt to communicate with an external server.

### 3.2 Local Processing

All processing must happen on the device.

| Component | Implementation |
| --- | --- |
| Database | Room / SQLite |
| Preferences | DataStore |
| Sleep estimation | Local Kotlin algorithm |
| Usage statistics | Android UsageStatsManager |
| Background processing | WorkManager |
| Notifications | Android NotificationManager |
| Charts | Local chart rendering |
| Insights | Deterministic Kotlin rules |
| Export | Local CSV/PDF generation |

### 3.3 Offline Acceptance Criteria

- The final merged Android manifest must not contain `INTERNET`.
- The final release APK must not request internet permission.
- No dependency may introduce an unwanted networking capability.
- No external communication may occur with Wi-Fi and mobile data enabled.
- All application functionality must continue in airplane mode.
- All images, fonts and other assets must be bundled locally.

> **Important:** The application must be independently offline. It cannot prevent Android system services or other installed applications from accessing the internet.

---

## 4. Target Users

Daylight is designed for people who want to understand their digital habits and improve their daily routines.

Primary use cases:

- Users interested in sleep consistency.
- Users trying to reduce unnecessary phone usage.
- Users who want automatic screen-time tracking.
- Users who prefer privacy-first applications.
- Users who want personal analytics without creating an account.

---

## 5. Application Navigation

Use a four-destination bottom navigation system.

1. Home
2. Sleep
3. Usage
4. Insights

Settings should be accessible through a settings icon on the Home screen.

### 5.1 Screen Structure

```text
Daylight
│
├── Onboarding
│   ├── Welcome
│   ├── How Sleep Estimation Works
│   ├── Privacy Explanation
│   └── Usage Access Permission
│
├── Home
│   ├── Daily Overview
│   ├── Sleep Summary
│   ├── Screen Time Summary
│   ├── Phone-Free Duration
│   └── Daily Insights
│
├── Sleep
│   ├── Sleep Overview
│   ├── Sleep History
│   ├── Sleep Details
│   └── Sleep Trends
│
├── Usage
│   ├── Daily Screen Time
│   ├── Application Usage
│   ├── Hourly Usage
│   ├── Usage History
│   └── Application Details
│
├── Insights
│   ├── Weekly Insights
│   ├── Monthly Insights
│   ├── Sleep Consistency
│   └── Digital Wellbeing
│
└── Settings
    ├── Goals
    ├── Preferences
    ├── Notifications
    ├── Privacy
    ├── Data Management
    └── Diagnostics
```

---

## 6. Feature Requirements

### 6.1 Home Dashboard

The Home screen is the central experience.

It should provide a quick overview of the user's day without requiring navigation through multiple screens.

#### Required Elements

##### A. Header

Display:

- Greeting based on local time.
- Current date.
- Day of the week.
- Settings icon.

Example:

> Good morning.
>
> Tuesday, 23 December

##### B. Sleep Summary Card

Display:

- Estimated sleep duration.
- Estimated bedtime.
- Estimated wake-up time.
- Confidence level.
- Comparison with the previous night.

Example:

> **Last Night**
>
> **7h 25m**
>
> 11:35 PM – 7:00 AM
>
> Estimated sleep window
>
> Confidence: Medium

##### C. Screen Time Card

Display:

- Today's screen time.
- Comparison with yesterday.
- Daily screen-time goal.
- Progress indicator.

##### D. Phone-Free Time

Display:

- Current continuous phone inactivity duration.
- Last recorded screen interaction.
- Longest phone-free period today.

Do not describe every inactive period as sleep.

##### E. Daily Overview

Display useful information such as:

- Most-used application.
- Number of applications used.
- First phone interaction.
- Last phone interaction.
- Daily usage trend.

##### F. Daily Insight

Show one meaningful insight when sufficient data is available.

Example:

> "Your phone usage was 18% lower than yesterday."

Do not generate an insight if the required data is missing.

---

### 6.2 Automatic Sleep Estimation

This is the flagship feature.

The application must estimate potential sleep periods automatically using historical device activity.

There must be no requirement to manually start or stop sleep tracking.

#### 6.2.1 Data Sources

Use Android:

- `UsageStatsManager`
- `UsageEvents`

Relevant events include:

- `SCREEN_INTERACTIVE`
- `SCREEN_NON_INTERACTIVE`

These events help reconstruct changes in device screen-interactive state.

The application should also consider available supporting signals, but must not depend on inaccessible or unreliable signals.

#### 6.2.2 Detection Process

1. Retrieve available historical usage events.
2. Sort events chronologically.
3. Reconstruct device interactive and non-interactive periods.
4. Identify prolonged periods of inactivity.
5. Evaluate possible sleep windows.
6. Detect short interruptions.
7. Merge interruptions where appropriate.
8. Calculate duration and confidence.
9. Save the estimated session.
10. Reconcile recent history periodically.

#### 6.2.3 Initial Detection Parameters

These are starting values and must be validated on the actual device.

| Parameter | Initial Value |
| --- | --- |
| Minimum inactivity candidate | 3 hours |
| Maximum candidate duration | 14 hours |
| Preferred sleep window | 7 PM–12 PM next day |
| Short interruption | 5 minutes |
| Interruption merge gap | 10 minutes |
| Historical reconciliation | 24–48 hours |

The preferred sleep window must not exclude daytime sleep or naps.

The algorithm should support multiple sessions.

#### 6.2.4 Example

Consider this device activity:

| Time | Event |
| --- | --- |
| 11:20 PM | Screen becomes inactive |
| 2:15 AM | Screen becomes interactive |
| 2:17 AM | Screen becomes inactive |
| 7:10 AM | Screen becomes interactive |

The algorithm should:

- Identify the prolonged inactivity period.
- Detect the short interruption.
- Preserve the interruption in the underlying event history.
- Consider merging the short interruption into the candidate sleep window.
- Avoid claiming that the user was definitely asleep.

The result should be labelled as an estimated sleep window.

#### 6.2.5 Sleep Confidence

Calculate an explainable confidence score.

Initial proposed weights:

| Signal | Weight |
| --- | --- |
| Long inactivity period | 35 |
| Historical bedtime consistency | 20 |
| Historical wake consistency | 20 |
| Overnight timing | 15 |
| Supporting device signals | 10 |

Confidence classification:

- **High:** 80–100
- **Medium:** 55–79
- **Low:** Below 55

Missing signals must not be treated as positive evidence.

The score represents confidence in the phone-inactivity-based estimate, not sleep quality.

#### 6.2.6 Important Detection Limitations

The application must never claim to know actual sleep from phone inactivity alone.

Examples:

- The user might be reading a physical book.
- The user might be watching television.
- The user might be using another device.
- The phone might be switched off.
- The phone might have run out of battery.
- Android might not provide complete historical events.

Therefore:

- Device inactivity is not proof of sleep.
- Screen non-interactive does not mean the phone is powered off.
- Screen interactive does not necessarily mean a person touched the device.
- Missing events must be represented as incomplete data.
- Phone shutdown or battery depletion must not automatically be counted as sleep.

Use clear language such as:

> "Estimated sleep window based on phone activity."

Never use:

> "Confirmed sleep."

#### 6.2.7 Sleep Screen

Display:

- Last estimated sleep duration.
- Estimated bedtime.
- Estimated wake-up time.
- Confidence indicator.
- Sleep goal.
- Weekly sleep history.
- Average sleep duration.
- Bedtime consistency.
- Wake-up consistency.
- Historical sleep sessions.

#### 6.2.8 Sleep Details

Each session should display:

- Start time.
- End time.
- Total estimated duration.
- Short interruptions.
- Confidence score.
- Detection explanation.
- Data completeness.

Allow the user to delete an individual record.

Manual correction may be supported as an optional future enhancement, but must not be required for automatic tracking.

---

### 6.3 Digital Wellbeing and Screen-Time Tracking

Use Android `UsageStatsManager` to retrieve application usage statistics.

#### Required Metrics

- Daily screen-on duration.
- Application foreground duration.
- Most-used applications.
- First recorded screen interaction.
- Last recorded screen interaction.
- Hourly usage distribution.
- Daily usage history.
- Weekly comparisons.
- Monthly comparisons.
- Longest continuous phone-free period.
- Night-time phone usage.

#### Application Usage

Show:

- Application icon.
- Application name.
- Foreground duration.
- Percentage of recorded application usage.

Example:

| Application | Usage |
| --- | --- |
| YouTube | 1h 35m |
| Instagram | 55m |
| Chrome | 42m |
| WhatsApp | 35m |

Use actual retrieved statistics.

Application foreground duration and total screen-on duration are different metrics. Do not force them to match.

System screens, split-screen activity and Android reporting behaviour can affect the difference.

#### Application Details

When a user selects an application, show:

- Today's usage.
- Weekly usage.
- Monthly usage.
- Usage trend.
- Hourly activity where reliable.

Use `PackageManager` for application names and icons.

---

### 6.4 Insights Engine

The Insights screen must provide useful information based on locally stored records.

No cloud AI or online processing.

Use deterministic Kotlin calculations.

#### Example Insights

**Sleep**

- Average estimated sleep duration this week.
- Average estimated bedtime.
- Bedtime consistency.
- Average estimated wake-up time.
- Change compared with the previous week.

**Digital Wellbeing**

- Daily screen-time average.
- Most-used application.
- Screen-time change compared with yesterday.
- Most active usage period.
- Night-time phone usage.

**Routine**

- Longest phone-free period.
- Consistency of first daily phone interaction.
- Trends in estimated sleep windows.

#### Data Requirements

Do not display misleading insights when insufficient historical information exists.

Example:

If only one day of data is available, do not claim a weekly trend.

Use a clear empty state:

> "More activity data is needed before we can calculate this insight."

---

### 6.5 Goals and Preferences

Allow users to configure:

- Daily screen-time goal.
- Preferred sleep duration goal.
- Preferred bedtime.
- Preferred wake-up time.
- Notification preferences.
- Data retention preferences.

Goals should be optional.

Do not force the user to configure every setting during onboarding.

---

### 6.6 Local Notifications

Support optional local reminders.

Examples:

- Daily screen-time goal reached.
- Sleep schedule reminder.
- Weekly personal summary.

Notifications must be generated locally.

Use Android `NotificationManager`.

Request `POST_NOTIFICATIONS` on Android 13 and newer when required.

Do not send notifications to external services.

---

### 6.7 Battery Summary

Optionally show basic device battery information using Android `BatteryManager`.

Possible information:

- Battery percentage.
- Charging state.
- Battery level at the time of a recorded observation, where available.

Do not introduce continuous monitoring that unnecessarily drains battery.

---

### 6.8 Local Notes

Allow users to save short personal notes.

Examples:

- Daily observations.
- Routine changes.
- Personal reminders.

Store notes in Room.

No account or synchronisation.

---

### 6.9 Local Data Export

Allow users to export their own data.

Supported formats:

- CSV
- PDF

Export must be initiated explicitly by the user.

Use Android's local document-sharing or save interface.

No automatic uploads.

---

## 7. UI and UX Design System

### 7.1 Design Direction

The interface should feel like a premium native Android application.

Visual references:

- Vivo Jovi Home.
- OxygenOS.
- Modern digital wellbeing dashboards.
- Minimal personal analytics applications.

Avoid generic AI-generated dashboard styling.

### 7.2 Theme

Dark-first interface.

#### Colour Palette

| Role | Hex |
| --- | --- |
| Background | `#0B1018` |
| Secondary background | `#121B26` |
| Card background | `#172330` |
| Primary text | `#F4F7FA` |
| Secondary text | `#9BA9B8` |
| Primary accent | `#64C5C0` |
| Sleep accent | `#91A9E8` |
| Warning | `#E7B86B` |
| Error | `#E17D83` |

### 7.3 Components

Create reusable components:

- Dashboard cards.
- Statistic cards.
- Sleep duration indicator.
- Confidence badge.
- Progress indicator.
- Usage bar chart.
- Sleep timeline.
- Application usage row.
- Empty state.
- Permission explanation.
- Bottom navigation.

### 7.4 UI Guidelines

- Use rounded cards with restrained corner radii.
- Maintain consistent spacing.
- Use readable typography.
- Keep statistics visually prominent.
- Use subtle gradients only where appropriate.
- Avoid excessive glassmorphism.
- Avoid excessive animations.
- Use short, smooth transitions.
- Avoid transitions that feel like glitches or delays.
- Respect system font scaling.
- Ensure mobile accessibility.

### 7.5 Motion

Use Jetpack Compose animation APIs.

Animations should be:

- Fast.
- Smooth.
- Consistent.
- Subtle.

Avoid long page transitions.

---

## 8. Technical Architecture

### 8.1 Technology Stack

| Layer | Technology |
| --- | --- |
| Language | Kotlin |
| UI | Jetpack Compose |
| Design | Material 3 |
| Architecture | MVVM |
| Dependency Injection | Hilt |
| Database | Room |
| Preferences | DataStore |
| Usage Tracking | UsageStatsManager |
| Background Tasks | WorkManager |
| Notifications | NotificationManager |
| Testing | JUnit |
| UI Testing | Compose UI Testing |

No networking framework should be included.

### 8.2 Architecture Layers

**Presentation**

- Compose screens.
- ViewModels.
- UI state.
- Reusable components.

**Domain**

- Sleep detection engine.
- Usage statistics engine.
- Insights calculations.
- Goal calculations.

**Data**

- Room database.
- DAOs.
- Repository implementations.
- DataStore preferences.

**System Integration**

- UsageStatsManager.
- UsageEvents.
- PackageManager.
- BatteryManager.
- WorkManager.

### 8.3 Suggested Project Structure

```text
app/src/main/java/com/daylight/app/
│
├── core/
│   ├── database/
│   ├── permissions/
│   ├── preferences/
│   └── utilities/
│
├── data/
│   ├── entities/
│   ├── dao/
│   └── repository/
│
├── domain/
│   ├── sleep/
│   ├── usage/
│   └── insights/
│
├── system/
│   ├── usage/
│   ├── battery/
│   └── notifications/
│
├── workers/
│
├── ui/
│   ├── home/
│   ├── sleep/
│   ├── usage/
│   ├── insights/
│   ├── settings/
│   ├── privacy/
│   ├── diagnostics/
│   ├── components/
│   └── theme/
│
└── MainActivity.kt
```

---

## 9. Database Design

Use Room with SQLite.

### 9.1 SleepSession

| Field | Type |
| --- | --- |
| `id` | `Long` |
| `startTime` | `Long` |
| `endTime` | `Long` |
| `durationMinutes` | `Int` |
| `confidenceScore` | `Int` |
| `interruptionMinutes` | `Int` |
| `detectionMethod` | `String` |
| `isManuallyEdited` | `Boolean` |
| `createdAt` | `Long` |

### 9.2 DailyUsage

| Field | Type |
| --- | --- |
| `date` | `String` |
| `screenOnMinutes` | `Int` |
| `firstInteraction` | `Long?` |
| `lastInteraction` | `Long?` |
| `sessionCount` | `Int` |
| `phoneFreeMinutes` | `Int` |

### 9.3 AppUsage

| Field | Type |
| --- | --- |
| `id` | `Long` |
| `date` | `String` |
| `packageName` | `String` |
| `foregroundMinutes` | `Int` |

### 9.4 ScreenEvent

| Field | Type |
| --- | --- |
| `id` | `Long` |
| `timestamp` | `Long` |
| `eventType` | `String` |
| `source` | `String` |

### 9.5 DataStore Preferences

Store:

- Theme preference.
- Sleep goal.
- Screen-time goal.
- Preferred sleep window.
- Notification settings.
- First-run status.
- Last processed timestamp.
- Data retention settings.

### 9.6 Database Requirements

- Use safe database migrations.
- Prevent duplicate event records.
- Handle timezone changes.
- Use crash-safe writes.
- Keep timestamps consistent.
- Preserve historical processed data.
- Remove raw events according to retention rules.

---

## 10. Permissions

### Required Special Access

**Usage Access**

Required for historical application usage and relevant device activity events.

Explain why this permission is necessary.

The user must manually enable Usage Access through Android Settings.

### Optional Permission

**`POST_NOTIFICATIONS`**

Only request when local notifications are enabled and the Android version requires it.

### Forbidden Permissions

Do not request:

- `INTERNET`
- `ACCESS_NETWORK_STATE`
- `ACCESS_WIFI_STATE`
- `ACCESS_FINE_LOCATION`
- `ACCESS_COARSE_LOCATION`
- `RECORD_AUDIO`
- `CAMERA`
- `READ_CONTACTS`
- `READ_SMS`
- Accessibility service permissions

Avoid unnecessary permissions.

### Permission Revocation

When Usage Access is revoked:

- Stop processing unavailable data.
- Preserve previously collected records.
- Display a clear warning.
- Mark new periods as incomplete.
- Provide a path to restore permission.

---

## 11. Background Processing

Background reliability is essential for automatic sleep estimation.

### 11.1 WorkManager

Use WorkManager for periodic reconciliation.

Suggested frequency: 30–60 minutes.

Actual execution time is controlled by Android and is not guaranteed.

Do not use a permanent foreground service.

### 11.2 Processing Strategy

1. Retrieve available recent usage events.
2. Read the last successful processing checkpoint.
3. Reconcile an overlapping historical window.
4. Deduplicate events.
5. Reconstruct screen activity.
6. Update sleep candidates.
7. Calculate daily usage.
8. Persist results.
9. Update the checkpoint only after successful processing.

### 11.3 Recovery

Support:

- Application force-stop.
- Device restart.
- Background work delays.
- Temporary permission loss.
- Process termination.
- Missing historical events.

Refresh data whenever the user opens the application.

WorkManager should manage persistent scheduling. Do not add a custom boot receiver solely to restart WorkManager.

### 11.4 OnePlus Optimisation

Test background behaviour on the actual OnePlus Nord 4.

Provide optional troubleshooting instructions when required.

Do not unnecessarily ask users to disable all battery optimisation.

---

## 12. Onboarding

Keep onboarding simple.

### Step 1 — Welcome

Explain what Daylight does.

### Step 2 — Sleep Estimation

Explain that sleep is estimated from phone inactivity and is not medically measured sleep.

### Step 3 — Privacy

Explain:

- All data stays on the phone.
- No internet access.
- No accounts.
- No cloud storage.
- No advertisements.
- No external analytics.

### Step 4 — Usage Access

Explain the Android permission and guide the user to the appropriate settings page.

### Step 5 — Initial Analysis

If permission is granted, analyse available historical usage data.

Do not display fabricated history.

### Step 6 — Home

Open the dashboard.

If permission is not granted, allow the user to continue with limited functionality and show an appropriate explanation.

---

## 13. Privacy and Data Management

Create a dedicated Privacy section.

### Features

- View locally collected data.
- Delete an individual sleep session.
- Delete historical usage records.
- Clear all application data.
- Review permissions.
- View data retention settings.
- Export local records.

### Privacy Principles

- No external data transmission.
- No cloud storage.
- No third-party analytics.
- No advertising identifiers.
- No tracking SDKs.
- No account registration.
- No automatic backups of sensitive application data.

All records should remain inside the application's private local storage unless the user explicitly exports them.

---

## 14. Diagnostics Screen

Provide a diagnostics screen for debugging and user transparency.

Display actual system status.

### Required Information

- Usage Access status.
- Notification permission status.
- Last successful processing time.
- Last event retrieval time.
- Background work status.
- Historical data availability.
- Last processing error, if any.
- Data completeness.

Never hardcode a successful status.

Do not expose sensitive application usage information unnecessarily.

---

## 15. Performance Requirements

These are engineering targets to validate on the OnePlus Nord 4.

| Metric | Target |
| --- | --- |
| Warm application launch | Under 2 seconds |
| Dashboard rendering after local data load | Under 500 ms |
| Network requests | Zero |
| Internet permission | Absent |
| Background processing | Lightweight |
| Database operations | Incremental |
| UI navigation | Smooth |
| Crash recovery | Supported |

Avoid excessive polling and unnecessary background work.

---

## 16. Testing Strategy

### 16.1 Sleep Detection Tests

Test the following cases:

1. 11 PM to 7 AM inactivity.
2. Short interruption during the night.
3. Extended night-time phone usage.
4. Device shutdown.
5. Battery depletion.
6. Device restart.
7. Usage permission revoked.
8. Daytime nap.
9. Multiple inactivity sessions.
10. Timezone changes.
11. Missing events.
12. Application force-stop.
13. Incomplete historical data.

### 16.2 Usage Tracking Tests

- Daily usage calculation.
- Application-wise usage.
- Missing application information.
- Midnight boundary.
- Timezone changes.
- Historical aggregation.
- Duplicate event handling.

### 16.3 Database Tests

- Insert and retrieve records.
- Update records.
- Delete records.
- Migration.
- Duplicate prevention.
- Crash-safe persistence.

### 16.4 UI Tests

- Onboarding.
- Permission flow.
- Navigation.
- Empty states.
- Dashboard.
- Sleep history.
- Usage history.
- Privacy controls.
- Data deletion.

### 16.5 Offline Tests

Perform the following:

1. Install the APK while connectivity is available.
2. Enable Wi-Fi.
3. Enable mobile data.
4. Open every application screen.
5. Verify that Daylight makes no external connections.
6. Enable airplane mode.
7. Restart the phone.
8. Open Daylight.
9. Verify local history.
10. Verify sleep estimation.
11. Verify usage analytics.
12. Verify local notifications.
13. Inspect the final release APK permissions.

The release must not contain `android.permission.INTERNET`.

---

## 17. Development Roadmap

Implementation should be divided into separate phases.

### Phase 1 — Foundation

- Inspect Android development environment.
- Create native Kotlin project.
- Configure Gradle.
- Set up Jetpack Compose.
- Implement application navigation.
- Configure Room.
- Configure DataStore.
- Implement onboarding.
- Implement permission handling.
- Establish the offline architecture.

**Deliverable:** Working application foundation.

### Phase 2 — Usage Tracking

- Integrate `UsageStatsManager`.
- Retrieve `UsageEvents`.
- Reconstruct device activity.
- Calculate daily screen usage.
- Calculate application usage.
- Save local records.
- Implement usage history.

**Deliverable:** Working digital wellbeing engine.

### Phase 3 — Sleep Detection

- Implement screen-state reconstruction.
- Detect inactivity candidates.
- Handle interruptions.
- Calculate candidate sleep windows.
- Calculate confidence.
- Store historical sessions.
- Add unit tests.

**Deliverable:** Automatic sleep estimation engine.

### Phase 4 — Dashboard and Insights

- Implement Home.
- Implement Sleep.
- Implement Usage.
- Implement Insights.
- Add charts.
- Add goals.
- Add meaningful empty states.

**Deliverable:** Complete user-facing dashboard.

### Phase 5 — Background Reliability

- Configure WorkManager.
- Implement historical reconciliation.
- Add processing checkpoints.
- Implement duplicate prevention.
- Handle restarts.
- Add diagnostics.

**Deliverable:** Reliable background processing.

### Phase 6 — Privacy and Release

- Implement data management.
- Implement local export.
- Audit permissions.
- Audit dependencies.
- Run offline tests.
- Run performance tests.
- Generate debug APK.
- Generate release APK.
- Validate installation on OnePlus Nord 4.

**Deliverable:** Final tested APK and source code.

---

## 18. Final Deliverables

The completed project must include:

1. Complete Android Studio source code.
2. Kotlin implementation.
3. Jetpack Compose UI.
4. Room database.
5. Automatic sleep estimation.
6. Screen-time tracking.
7. Application usage analytics.
8. Local insights engine.
9. Background processing.
10. Privacy and data management.
11. Diagnostics screen.
12. Unit test results.
13. UI and instrumentation test results.
14. Debug APK.
15. Release APK.
16. Build instructions.
17. Sleep detection limitations report.
18. Battery testing report.
19. Offline security audit.
20. Final APK permission audit.

---

## 19. Definition of Done

Daylight is considered complete only when:

- [ ] It is a native Kotlin Android application.
- [ ] It installs and runs on the OnePlus Nord 4.
- [ ] All four primary navigation destinations work.
- [ ] Sleep estimation works automatically.
- [ ] Sleep estimates include confidence and limitations.
- [ ] Historical sleep records persist locally.
- [ ] Daily screen-time statistics work.
- [ ] Application-wise usage statistics work.
- [ ] Insights are calculated from real data.
- [ ] Missing data is represented honestly.
- [ ] Background processing works within Android restrictions.
- [ ] Data survives application restarts and device reboots.
- [ ] Permission revocation is handled correctly.
- [ ] Users can delete their locally stored data.
- [ ] No account or backend is required.
- [ ] No advertising or analytics SDK exists.
- [ ] No networking dependencies are included.
- [ ] No `INTERNET` permission exists in the final APK.
- [ ] The application works with Wi-Fi and mobile data enabled without external communication.
- [ ] The application continues working in airplane mode.
- [ ] The final APK is tested on the target device.

---

## 20. Master Implementation Instruction

Build Daylight according to this PRD.

Treat this document as the authoritative product specification.

### Before Implementation

1. Inspect the existing repository and development environment.
2. Identify available Android SDK versions.
3. Verify Java, Kotlin and Gradle compatibility.
4. Check the existing project structure.
5. Identify any existing implementation that should be preserved.
6. Prepare a phased implementation plan.

### Implementation Rules

- Use native Kotlin and Jetpack Compose.
- Follow MVVM and repository architecture.
- Keep the code modular.
- Avoid unnecessary dependencies.
- Do not introduce networking libraries.
- Never add `INTERNET` permission.
- Do not introduce cloud services.
- Do not use fabricated production statistics.
- Do not claim that phone inactivity proves sleep.
- Test the sleep algorithm independently.
- Handle Android background execution restrictions.
- Preserve existing working code.
- Do not rewrite components without a clear reason.
- Do not commit, push or modify remote Git repositories without explicit permission.

### Phased Execution Protocol

Implement one phase at a time.

After each phase:

1. Compile the application.
2. Run relevant tests.
3. Resolve errors.
4. Verify the implemented functionality.
5. Report completed work and remaining issues.
6. Proceed to the next phase only after the current phase is stable.

> **Final Priority:** A genuinely functional, completely offline personal intelligence and digital wellbeing application for the OnePlus Nord 4—not merely a visually attractive dashboard.
>
> If a feature conflicts with the absolute offline requirement, exclude that feature.
