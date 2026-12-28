package com.example.data

import android.app.Activity
import android.content.Intent
import android.content.IntentSender
import java.io.File

/**
 * Explicit unavailable adapter for the Google Drive integration referenced by the
 * exported UI project. The supplied archive does not include an OAuth client,
 * Drive API implementation, or configured Google Cloud project. Local backup,
 * import, and export remain fully available; this adapter never reports a fake
 * successful cloud connection.
 */
data class DriveBackupFile(
    val id: String,
    val name: String,
    val sizeBytes: Long
)

data class DriveAccountProfile(
    val email: String,
    val name: String
)

sealed class DriveAuthInitResult {
    data class NeedsConsent(val intentSender: IntentSender) : DriveAuthInitResult()
    data class Authorized(val accessToken: String) : DriveAuthInitResult()
}

class DriveUnauthorizedException : IllegalStateException(
    "Google Drive is not configured in this build. Use local backup or a selected folder instead."
)

class GoogleDriveBackupManager(@Suppress("UNUSED_PARAMETER") private val context: android.content.Context) {
    fun requestAuthorization(@Suppress("UNUSED_PARAMETER") activity: Activity): DriveAuthInitResult {
        throw UnsupportedOperationException(
            "Google Drive integration is not included in the supplied project archive. Local backup is available."
        )
    }

    fun extractTokenFromConsentResult(@Suppress("UNUSED_PARAMETER") data: Intent?): String? = null

    suspend fun fetchUserInfo(@Suppress("UNUSED_PARAMETER") accessToken: String): DriveAccountProfile {
        throw DriveUnauthorizedException()
    }

    suspend fun ensureBackupFolderId(
        @Suppress("UNUSED_PARAMETER") accessToken: String,
        @Suppress("UNUSED_PARAMETER") existingFolderId: String?
    ): String = throw DriveUnauthorizedException()

    suspend fun listBackupFiles(
        @Suppress("UNUSED_PARAMETER") accessToken: String,
        @Suppress("UNUSED_PARAMETER") folderId: String
    ): List<DriveBackupFile> = throw DriveUnauthorizedException()

    suspend fun getSilentAccessToken(): String? = null

    suspend fun uploadBackupFile(
        @Suppress("UNUSED_PARAMETER") accessToken: String,
        @Suppress("UNUSED_PARAMETER") folderId: String,
        @Suppress("UNUSED_PARAMETER") file: File
    ) {
        throw DriveUnauthorizedException()
    }

    suspend fun downloadBackupFile(
        @Suppress("UNUSED_PARAMETER") accessToken: String,
        @Suppress("UNUSED_PARAMETER") fileId: String,
        @Suppress("UNUSED_PARAMETER") fileName: String
    ): File = throw DriveUnauthorizedException()
}
