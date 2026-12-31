# D.A.T Cleaner

Stage 1: app detection, storage monitoring and the rotary home screen.

## Get a test APK
1. Push these files to GitHub (keep the `.github` folder).
2. Open **Actions > Build test APK** and wait for the run.
3. Download the `dat-cleaner-debug-apk` artifact, unzip it and install the APK.
4. Open the app and grant **Usage access**.

## What works
- App list with total, cache and data sizes (needs Usage access)
- Scheduled monitoring (approximate times)
- Knob sets the cache limit: Light 100 MB, Medium 250 MB, Deep 500 MB
- CLEAR: you clear each app in Android, D.A.T measures and records what was freed
- Stats: week, month and year charts, cleaning history, free storage

- Notifications: high cache, total cache, missing access, completed checks

- Optional silent and scheduled cleaning of all apps through Shizuku

## Limits
- Android alone never lets an app clear other apps silently
- Shizuku must be started again after every phone restart

## Before publishing on Google Play
`QUERY_ALL_PACKAGES` is restricted and needs a declaration.
