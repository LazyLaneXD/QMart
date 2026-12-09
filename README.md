# QMart

QMart is a soft-themed Android app catalog with search and category filters for 43 popular apps.

## Installation flow

The **Get** buttons open the corresponding official Google Play listing with an Android `market://` intent. Google Play handles downloads and presents the normal user-confirmed Android installation flow. QMart does not scrape third-party APK sites or silently install packages. If no compatible app store is installed, QMart displays a message and does not open a browser or download an unverified APK.

## Build

GitHub Actions builds a debug APK on pushes to `main` and uploads it as the `QMart-debug-apk` artifact. For a local build, use JDK 17 and Gradle 8.9: `gradle assembleDebug`.

APK output: `app/build/outputs/apk/debug/app-debug.apk`.
