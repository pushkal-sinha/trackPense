# TrackPense local Excel workbook setup

The app now uses a user-selected workbook instead of Google Drive OAuth or Google Sheets API.

## Setup

1. Open TrackPense.
2. On first launch, choose a folder. You can also open Settings → Local Excel workbook → Choose workbook folder.
3. Android's folder picker lets you choose device storage or a connected document provider.
4. TrackPense creates or opens `TrackPense Finance Tracker.xlsx` in that folder.
5. Keep the workbook in that location. Edit it using Excel or a compatible spreadsheet app.
6. Return to TrackPense or tap **Sync workbook now** to import workbook edits.

## Two-way sync behavior

- App changes are written to the workbook after saving transactions, accounts, or assets.
- Workbook changes are imported when TrackPense next opens/resumes or when manual sync is requested.
- Sync metadata (stable IDs, last app update time, and row snapshots) is stored in hidden columns.
- If the workbook and local database both changed the same record since the last sync, that row is left untouched on both sides and the status reports a conflict. Resolve the row manually in the workbook, then sync again.
- Sync is not instantaneous while the spreadsheet is open in another app.

Room remains the on-device database used by TrackPense. The workbook is an editable mirror and transfer format.

## Existing workbook

If you already have a TrackPense finance workbook, copy it into the folder before choosing that folder and rename it exactly:

`TrackPense Finance Tracker.xlsx`

The app will use that file and preserve unrelated sheets/formulas while updating its managed data tabs.

## Google Cloud

No Google Cloud project, OAuth client, API key, service account, Apps Script deployment, or shared secret is needed for this workflow. Existing Google Cloud resources can simply remain unused.
