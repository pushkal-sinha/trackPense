# TrackPense

Native Android expense tracker built with Kotlin, Jetpack Compose, Room and WorkManager.

## Repository status

This repository currently contains an early starter implementation. It is source code, **not a built or tested APK**.

### Included
- Android app module with Compose UI.
- Local Room database for accounts and transactions.
- Expense/income entry and recent-transaction list.
- WorkManager network-constrained sync worker.
- Manual sync action.
- Legacy Google Apps Script endpoint and spreadsheet schema.

### Not yet implemented
- Per-user Google OAuth and Google Drive Picker.
- Selecting or creating a spreadsheet in each user's own Drive.
- Google Sheets API integration using each user's authorization.
- Transfers and investment entry screens.
- Database encryption, biometric/PIN lock, encrypted backup/restore.
- Dark/light/system theme settings and home-screen widgets.
- A production release build and device testing.

## Important security note

The current Apps Script + shared-secret path is a **personal-use prototype only**. A shared secret embedded in an APK can be extracted and must not be used for a public multi-user release. Do not publish real secrets or personal spreadsheet IDs.

The intended multi-user architecture is:
1. Each user signs in with their own Google account.
2. Each user explicitly selects a spreadsheet using Google Picker, or creates one in their own Drive.
3. TrackPense accesses only files the user selects/creates, using the narrow `drive.file` scope where supported.
4. The app syncs directly to that user's selected spreadsheet. The developer's Drive is not used as a shared storage location.

## Build

Open the `android/` directory in Android Studio and allow Gradle sync. The project does not currently include a Gradle wrapper and has not been validated by a full Android SDK build.

## Project layout

- `android/` — native Android application source.
- `google-apps-script/` — legacy single-user Apps Script prototype (not the planned public multi-user sync architecture).

See [docs/GOOGLE_DRIVE_SETUP.md](docs/GOOGLE_DRIVE_SETUP.md) for the planned per-user Google Drive/OAuth setup.
