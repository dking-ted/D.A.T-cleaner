# D.A.T Cleaner

Stage 1: app detection, storage monitoring and the rotary home screen.

## Get a test APK
1. Push these files to GitHub (keep the `.github` folder).
2. Open **Actions > Build test APK** and wait for the run.
3. Download the `dat-cleaner-debug-apk` artifact, unzip it and install the APK.
4. Open the app and grant **Usage access**.

## What works in this stage
- Lists installed apps with total, cache and data sizes (needs Usage access)
- Scheduled monitoring with WorkManager (approximate times)
- Knob sets the cache limit: Light 100 MB, Medium 250 MB, Deep 500 MB

## Not built yet
- Cache cleaning: CLEAR only opens Android's storage screen
- Charts, cleaning history, notifications

## Before publishing on Google Play
`QUERY_ALL_PACKAGES` is restricted and needs a declaration.
