# TrackPense Google Drive & Sheets setup

This document is the implementation plan for the multi-user connection flow. It does not claim that OAuth/Picker is already implemented in the current app.

## Intended experience

1. Install the same TrackPense APK.
2. Open Settings → Backup & Sync → Connect Google Drive.
3. Sign in with the user's own Google account.
4. Select an existing Google spreadsheet in that account's Drive, or choose Create a new TrackPense sheet.
5. TrackPense stores that selection for that account on that device and syncs only to that spreadsheet.

The sheet belongs to the user. It is not created in the developer's Drive. Switching Google accounts must clear the previous account's spreadsheet association.

## Google Cloud project

1. Sign in to [Google Cloud Console](https://console.cloud.google.com/).
2. Create a project named TrackPense and select it.
3. Enable Google Drive API and Google Sheets API.
4. Configure Google Auth Platform branding: app name TrackPense, support email, developer contact details and (before public release) a public home page and privacy policy.
5. Set the audience to External if people outside your Workspace organization will use the APK.
6. Keep the app in Testing while developing and add only the test accounts.
7. Create the Android OAuth client using the exact application ID and SHA-1 fingerprint for the signing certificate. Debug and release signing certificates have different SHA-1 values; register the appropriate clients.
8. Follow Google's current [Picker desktop/mobile guide](https://developers.google.com/workspace/drive/picker/guides/desktop-mobile-picker) for the required Picker configuration and any API key/web client details. Restrict API keys to the APIs and app origins/restrictions actually required.

Current proposed Android application ID: `com.trackpense.app`. Confirm this before creating credentials.

## Least-privilege access

Use `https://www.googleapis.com/auth/drive.file` for the selected-file workflow, subject to confirmation against the final Picker integration. This scope is designed for files the user creates with or explicitly opens/shares with the app. Do not request broad Drive access such as `drive` unless a documented feature absolutely requires it.

The Sheets API also documents scopes at [Sheets API authorization](https://developers.google.com/workspace/sheets/api/scopes). Request the minimum scope set needed by the actual implementation. Never put an OAuth client secret in the APK.

## Picker and spreadsheet flow

### Existing spreadsheet
- Open Google Picker in spreadsheet-only mode after authorization.
- Capture the selected file ID.
- Verify that the selected item is a Google Sheets spreadsheet.
- Persist the selected spreadsheet ID against the signed-in account on that device.

### Create a spreadsheet
- Use the signed-in user's authorization to create a spreadsheet in that user's Drive.
- Initialize TrackPense tabs and headers without overwriting unrelated user data.
- Save the returned spreadsheet ID against that account.

Suggested tabs: Accounts, Transactions, Transfers, Investments, Categories, Monthly Summary, Balance History and Sync Log.

If an existing spreadsheet lacks the expected TrackPense schema, ask the user before creating tabs or modifying headers.

## Security requirements

- Store authorization tokens using secure, platform-appropriate storage backed by Android Keystore where applicable.
- Never log access tokens, secrets or financial payloads.
- Never hard-code a developer-owned spreadsheet ID or shared secret.
- Save locally first; queue sync for network availability.
- Use stable record IDs and idempotent upserts to prevent duplicate rows on retry.
- Provide Change spreadsheet, Disconnect account and Revoke access actions.
- On account switch, do not reuse the previous account's spreadsheet ID or token.
- Keep user data on-device and in the spreadsheet selected by that user; no developer-controlled data relay is part of this design.
- Publish a privacy policy explaining local storage, Google API access, spreadsheet writes, retention and disconnection.

## Testing checklist

- Test with two different Google accounts.
- Confirm each account sees/selects its own Drive files.
- Confirm a new sheet is created in the currently signed-in user's Drive.
- Confirm a transaction from account A never appears in account B's sheet.
- Test offline writes and retry after reconnecting.
- Confirm retry does not create duplicate rows.
- Test account switching, token expiry, denied permission, deleted spreadsheet and revoked access.
- Verify that no secrets or tokens appear in logs or source control.

## Testing mode and public verification

During development, leave the OAuth app in Testing and add the accounts that need access. Google imposes tester limits and testing-mode token behavior; check the current [OAuth production-readiness guidance](https://developers.google.com/identity/protocols/oauth2/production-readiness/sensitive-scope-verification) before relying on it for a wider pilot.

For public distribution:
1. Publish a real privacy policy and app/support website on domains you control.
2. Verify domain ownership where Google requests it.
3. Complete branding and developer contact details.
4. In Google Auth Platform's Verification Center, declare only the scopes the app actually requests and explain their use.
5. Provide a short demo showing sign-in, consent, Picker selection and a sample sync.
6. Submit for any verification Google requires and respond to review requests.

Verification requirements depend on the final scope set and Google policy at submission time. Approval is determined by Google and is not guaranteed. Do not claim the app is verified until the console confirms it.

## Official references

- [Google Picker overview](https://developers.google.com/workspace/drive/picker/guides/overview)
- [Google Picker desktop/mobile setup](https://developers.google.com/workspace/drive/picker/guides/desktop-mobile-picker)
- [Drive API authorization scopes](https://developers.google.com/workspace/drive/api/guides/api-specific-auth)
- [Sheets API authorization scopes](https://developers.google.com/workspace/sheets/api/scopes)
- [OAuth production readiness](https://developers.google.com/identity/protocols/oauth2/production-readiness/sensitive-scope-verification)
- [Google verification help](https://support.google.com/cloud/answer/13461325)

## Implementation status

Not yet implemented in this repository: Android OAuth, Picker UI, per-user token storage, Sheets API sync, account switching, and the user-owned spreadsheet flow. This guide describes the target design and setup work only.
