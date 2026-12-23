# Daylight — Build & Installation Instructions

## Toolchain Requirements
- **JDK:** 17 or 21 (verified with OpenJDK `21.0.13.0.3`)
- **Gradle:** `./gradlew` (`8.10.2`, dependency locking enabled via `app/gradle.lockfile`)
- **Android SDK:** `compileSdk 35`, `targetSdk 35`, `minSdk 28` (`build-tools 35.0.0`)

## Build & Verification Commands

```bash
# Run all 42 JVM & Robolectric unit, Room, WorkManager, export, and Compose UI tests
./gradlew testDebugUnitTest --no-daemon

# Compile Android instrumentation smoke test APK
./gradlew assembleDebugAndroidTest --no-daemon

# Run Android Lint
./gradlew lintDebug --no-daemon

# Build Debug APK
./gradlew assembleDebug --no-daemon
# Output: app/build/outputs/apk/debug/app-debug.apk

# Build Signed Release APK
./gradlew assembleRelease --no-daemon
# Output: app/build/outputs/apk/release/app-release.apk (copied as Daylight-v1.0.3-release.apk)

# Run on-device instrumentation smoke tests on an attached OnePlus Nord 4
./gradlew connectedDebugAndroidTest --no-daemon
```

## Signing Configuration
- `app/build.gradle.kts` reads `DAYLIGHT_KEYSTORE_PATH`, `DAYLIGHT_KEYSTORE_PASSWORD`, `DAYLIGHT_KEY_ALIAS`, and `DAYLIGHT_KEY_PASSWORD` environment variables first, falling back to `keystore.properties` at the project root.
- A local development keystore (`signing/daylight-local-release.jks`) is configured in the workspace (gitignored) so `Daylight-v1.0.3-release.apk` is immediately sideloadable on the OnePlus Nord 4. Use a private keystore via CI secrets/env variables before wider distribution.
- Automated CI validation is defined in `.github/workflows/android-ci.yml`, which decodes `DAYLIGHT_KEYSTORE_BASE64` + `DAYLIGHT_KEYSTORE_PASSWORD` + `DAYLIGHT_KEY_ALIAS` + `DAYLIGHT_KEY_PASSWORD` when GitHub Secrets are configured (or falls back to auditing `app-release-unsigned.apk`), and fails if `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, or `QUERY_ALL_PACKAGES` ever appear.

## Installing on OnePlus Nord 4
1. Transfer `Daylight-v1.0.3-release.apk` (or install via `adb install -r Daylight-v1.0.3-release.apk`).
2. Complete onboarding and grant **Usage Access**.
3. If the Usage Access toggle is greyed out on Android 13–15 (OxygenOS 14/15 sideload protection), open **App Info -> three-dot menu -> Allow restricted settings**, then return and enable Usage Access.
