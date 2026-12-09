# QMart

QMart is a soft-themed Android app catalog with search and category filters for compatible open-source apps from F-Droid.

## Installation flow

QMart loads the F-Droid repository over HTTPS and shows apps with an APK compatible with the device's Android version and CPU architecture. **Get** downloads the APK from F-Droid, checks its SHA-256 against the repository index and verifies its package name, then opens the OS package installer for user confirmation. On Android 8 and later, allow QMart to install unknown apps when prompted and return to QMart. No Google Play app or account is required.

The catalog contains F-Droid apps, not the previous Google Play listings; proprietary apps absent from F-Droid are not available. The catalog and APK downloads require an internet connection. Android's installer may reject an app for other compatibility reasons, or if an existing installation has a different signing key.

## Build

GitHub Actions runs the unit tests and builds debug and unsigned release APKs on pushes to `main`. They are uploaded as `QMart-debug-apk` and `QMart-release-unsigned-apk`. For a local build, use JDK 17 and Gradle 8.9: `gradle testDebugUnitTest assembleDebug assembleRelease`.

Outputs: `app/build/outputs/apk/debug/app-debug.apk` and `app/build/outputs/apk/release/app-release-unsigned.apk`. The release APK must be signed with a persistent release key before it can be installed; use the same key for future updates.
