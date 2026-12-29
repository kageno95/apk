# Shadowv2

Android WebView application for the current ShadowTools web app.

## Main sections
- Beranda
- TikTok
- YouTube (MP4, MP3, and playlist tools)
- Kompres Video

The Android app loads the deployed web app at https://tools.kagenou95.qzz.io/. The web app remains the source of truth for downloader behavior and UI. This Android project is a fresh, minimal WebView shell; it does not reuse the legacy Shadow Tools Android implementation.

## Build
Push to the `shadowv2` branch or run **Build Shadowv2 APK** from GitHub Actions. The workflow builds, verifies the APK package/signature, launches it on an Android emulator, then uploads and publishes the APK.

Package: `com.kageno95.shadowv2`
Version: `2.0.0`
