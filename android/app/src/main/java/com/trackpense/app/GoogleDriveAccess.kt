package com.trackpense.app

import android.app.Activity
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.auth.api.identity.Scope

/**
 * Per-user Google Drive authorization. Access tokens are kept in memory only;
 * no OAuth secrets or user tokens are stored in source control.
 */
object GoogleDriveAccess {
    private const val DRIVE_FILE_SCOPE = "https://www.googleapis.com/auth/drive.file"

    fun requestAuthorization(activity: Activity, onToken: (String) -> Unit, onError: (String) -> Unit) {
        val request = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(DRIVE_FILE_SCOPE)))
            .build()

        Identity.getAuthorizationClient(activity)
            .authorize(request)
            .addOnSuccessListener { result ->
                if (result.hasResolution()) {
                    try {
                        activity.startIntentSenderForResult(
                            result.pendingIntent!!.intentSender,
                            REQUEST_CODE,
                            null,
                            0,
                            0,
                            0
                        )
                    } catch (error: Exception) {
                        onError(error.message ?: "Could not open Google authorization.")
                    }
                } else {
                    val token = result.accessToken
                    if (token.isNullOrBlank()) onError("Google did not return an access token.")
                    else onToken(token)
                }
            }
            .addOnFailureListener { error ->
                onError(error.message ?: "Google authorization failed.")
            }
    }

    fun tokenFromResult(activity: Activity, data: android.content.Intent?): String? {
        return try {
            Identity.getAuthorizationClient(activity)
                .getAuthorizationResultFromIntent(data)
                .accessToken
        } catch (_: Exception) {
            null
        }
    }

    const val REQUEST_CODE = 7401
}
