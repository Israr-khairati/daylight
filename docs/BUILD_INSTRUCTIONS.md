# Daylight — Build & Installation Instructions

## Toolchain Requirements
- **JDK:** 17 or 21 (verified with OpenJDK `21.0.13.0.3`)
- **Gradle:** `./gradlew` (`8.10.2`, dependency locking enabled via `app/gradle.lockfile`)
- **Android SDK:** `compileSdk 35`, `targetSdk 35`, `minSdk 28` (`build-tools 35.0.0`)

## Build & Verification Commands

```bash
# Run all 63 JVM & Robolectric unit, Room, WorkManager, backup/export, and Compose UI tests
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
# Output: app/build/outputs/apk/release/app-release.apk (copied as Daylight-v1.0.10-release.apk)

# Run on-device instrumentation smoke tests on an attached OnePlus Nord 4
./gradlew connectedDebugAndroidTest --no-daemon
```

## Signing Configuration & Automated Releases
- `app/build.gradle.kts` reads `DAYLIGHT_KEYSTORE_PATH`, `DAYLIGHT_KEYSTORE_PASSWORD`, `DAYLIGHT_KEY_ALIAS`, and `DAYLIGHT_KEY_PASSWORD` environment variables first, falling back to `keystore.properties` at the project root.
- GitHub Actions repository secrets (`DAYLIGHT_KEYSTORE_*`) match the local release certificate (`7d696dc5...92e`), ensuring seamless in-place upgrades across local and CI-published APKs.
- `.github/workflows/android-ci.yml` audits permissions & signing certificates on `main`, uploads workflow artifacts, and auto-publishes signed APKs to **GitHub Releases** on `v*` tags.

## Installing on OnePlus Nord 4
1. Download `Daylight-v1.0.10-release.apk` from [GitHub Releases](https://github.com/Israr-khairati/daylight/releases/latest) (or install via `adb install -r Daylight-v1.0.10-release.apk`, or track updates via **Obtainium**).
2. Complete onboarding and grant **Usage Access**.
3. If the Usage Access toggle is greyed out on Android 13–15 (OxygenOS 14/15 sideload protection), open **App Info -> three-dot menu -> Allow restricted settings**, then return and enable Usage Access.
