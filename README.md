# TrackPense

Native Android personal finance tracker built with Kotlin, Jetpack Compose and Room.

## Current architecture

- Room is the on-device working database.
- A user chooses a folder through Android's system folder picker.
- TrackPense creates or updates **TrackPense Finance Tracker.xlsx** in that folder.
- The workbook contains Accounts, Transactions, Transfers, Investments, Monthly Tracking, Yearly Tracking, reports, and an Assets tab.
- Changes made in the app are written to the workbook after a save.
- Changes made in Excel are read back when TrackPense next opens/resumes or when **Sync workbook now** is tapped.
- Stable row IDs and snapshots are stored in hidden workbook columns. When both sides changed the same record, TrackPense reports a conflict instead of silently replacing either side.

The workbook is a local mirror/interchange file. Room remains the source used by the app while it is running. Sync is not live while Excel is open; return to TrackPense or tap Sync workbook now to import changes.

## Build

Open the `android/` directory in Android Studio and allow Gradle sync. The app has **not yet been verified with a full Android build or device test**.

## First run

1. Install/run TrackPense.
2. Choose a folder when prompted (or open Settings → Local Excel workbook → Choose workbook folder).
3. TrackPense creates `TrackPense Finance Tracker.xlsx` there.
4. Keep that file in the selected folder. Open and edit it with Excel or another compatible spreadsheet app.
5. Return to TrackPense to sync workbook edits back into the app.

If you already have a detailed TrackPense workbook, copy it into the chosen folder and name it exactly `TrackPense Finance Tracker.xlsx` before selecting the folder. The app will open that workbook and preserve its other sheets while syncing its managed tabs.

## Privacy

No Google Cloud project, OAuth client, Apps Script endpoint, shared sync secret, or internet permission is required for this local workbook workflow. The folder can be on device storage or a connected document provider that supports read/write access.
