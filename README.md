# Shadowv2

Android WebView application for the current ShadowTools web app.

## Main categories
- TikTok
- YouTube (MP4, MP3, and playlist tools)
- Kompres Video
- QRIS Generator

Beranda is the landing page. The Android app loads the deployed web app at https://tools.kagenou95.qzz.io/. The web app remains the source of truth for the interface and tool behavior. This is a fresh Android project with a minimal WebView shell; it does not reuse the legacy Shadow Tools Android implementation.

## Build
The `shadowv2` branch contains the new app. GitHub Actions builds and verifies the APK, then runs an Android emulator launch smoke test before uploading the APK artifact.

Package: `com.kageno95.shadowv2`
App name: `Shadowv2`
Version: `2.0.0`
