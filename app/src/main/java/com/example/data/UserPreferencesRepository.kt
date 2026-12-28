package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "app_index_prefs")

data class UserPrefs(
    val showSystem: Boolean = false,
    val sortBy: String = "name",
    val autoBackupEnabled: Boolean = false,
    val autoBackupDest: String = "folder",
    val autoBackupFreq: String = "daily",
    val autoBackupTime: String = "03:00",
    val cloudBackupNewOnly: Boolean = false,
    val cloudExportedSnapshot: Set<String> = emptySet(),
    val driveConnected: Boolean = false,
    val driveAccountEmail: String? = null,
    val driveAccountName: String? = null,
    val driveFolderId: String? = null,
    val lastDriveSyncTime: Long? = null,
    val backupFolderUri: String? = null,
    val lastSyncTime: Long = System.currentTimeMillis(),
    val lastAutoBackupTime: Long? = null,
    val backedUp: Boolean = false,
    val exportIncludeSystem: Boolean = false,
    val importIncludeSystem: Boolean = false
)

class UserPreferencesRepository(private val context: Context) {
    private object Keys {
        val SHOW_SYSTEM = booleanPreferencesKey("show_system")
        val SORT_BY = stringPreferencesKey("sort_by")
        val AUTO_BACKUP_ENABLED = booleanPreferencesKey("auto_backup_enabled")
        val AUTO_BACKUP_DEST = stringPreferencesKey("auto_backup_dest")
        val AUTO_BACKUP_FREQ = stringPreferencesKey("auto_backup_freq")
        val AUTO_BACKUP_TIME = stringPreferencesKey("auto_backup_time")
        val CLOUD_BACKUP_NEW_ONLY = booleanPreferencesKey("cloud_backup_new_only")
        val CLOUD_EXPORTED_SNAPSHOT = stringSetPreferencesKey("cloud_exported_snapshot")
        val DRIVE_CONNECTED = booleanPreferencesKey("drive_connected")
        val DRIVE_ACCOUNT_EMAIL = stringPreferencesKey("drive_account_email")
        val DRIVE_ACCOUNT_NAME = stringPreferencesKey("drive_account_name")
        val DRIVE_FOLDER_ID = stringPreferencesKey("drive_folder_id")
        val LAST_DRIVE_SYNC_TIME = longPreferencesKey("last_drive_sync_time")
        val BACKUP_FOLDER_URI = stringPreferencesKey("backup_folder_uri")
        val LAST_SYNC_TIME = longPreferencesKey("last_sync_time")
        val LAST_AUTO_BACKUP_TIME = longPreferencesKey("last_auto_backup_time")
        val BACKED_UP = booleanPreferencesKey("backed_up")
        val EXPORT_INCLUDE_SYSTEM = booleanPreferencesKey("export_include_system")
        val IMPORT_INCLUDE_SYSTEM = booleanPreferencesKey("import_include_system")
    }

    val prefsFlow: Flow<UserPrefs> = context.dataStore.data.map { p ->
        UserPrefs(
            showSystem = p[Keys.SHOW_SYSTEM] ?: false,
            sortBy = p[Keys.SORT_BY] ?: "name",
            autoBackupEnabled = p[Keys.AUTO_BACKUP_ENABLED] ?: false,
            autoBackupDest = p[Keys.AUTO_BACKUP_DEST] ?: "folder",
            autoBackupFreq = p[Keys.AUTO_BACKUP_FREQ] ?: "daily",
            autoBackupTime = p[Keys.AUTO_BACKUP_TIME] ?: "03:00",
            cloudBackupNewOnly = p[Keys.CLOUD_BACKUP_NEW_ONLY] ?: false,
            cloudExportedSnapshot = p[Keys.CLOUD_EXPORTED_SNAPSHOT] ?: emptySet(),
            driveConnected = p[Keys.DRIVE_CONNECTED] ?: false,
            driveAccountEmail = p[Keys.DRIVE_ACCOUNT_EMAIL],
            driveAccountName = p[Keys.DRIVE_ACCOUNT_NAME],
            driveFolderId = p[Keys.DRIVE_FOLDER_ID],
            lastDriveSyncTime = p[Keys.LAST_DRIVE_SYNC_TIME],
            backupFolderUri = p[Keys.BACKUP_FOLDER_URI],
            lastSyncTime = p[Keys.LAST_SYNC_TIME] ?: System.currentTimeMillis(),
            lastAutoBackupTime = p[Keys.LAST_AUTO_BACKUP_TIME],
            backedUp = p[Keys.BACKED_UP] ?: false,
            exportIncludeSystem = p[Keys.EXPORT_INCLUDE_SYSTEM] ?: false,
            importIncludeSystem = p[Keys.IMPORT_INCLUDE_SYSTEM] ?: false
        )
    }

    suspend fun setShowSystem(value: Boolean) {
        context.dataStore.edit { it[Keys.SHOW_SYSTEM] = value }
    }

    suspend fun setSortBy(value: String) {
        context.dataStore.edit { it[Keys.SORT_BY] = value }
    }

    suspend fun setAutoBackupEnabled(value: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_BACKUP_ENABLED] = value }
    }

    suspend fun setAutoBackupDest(value: String) {
        context.dataStore.edit { it[Keys.AUTO_BACKUP_DEST] = value }
    }

    suspend fun setAutoBackupFreq(value: String) {
        context.dataStore.edit { it[Keys.AUTO_BACKUP_FREQ] = value }
    }

    suspend fun setAutoBackupTime(value: String) {
        context.dataStore.edit { it[Keys.AUTO_BACKUP_TIME] = value }
    }

    suspend fun setCloudBackupNewOnly(value: Boolean) {
        context.dataStore.edit { it[Keys.CLOUD_BACKUP_NEW_ONLY] = value }
    }

    suspend fun recordCloudExportedSnapshot(keys: Set<String>) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.CLOUD_EXPORTED_SNAPSHOT] ?: emptySet()
            prefs[Keys.CLOUD_EXPORTED_SNAPSHOT] = current + keys
        }
    }

    suspend fun setDriveConnected(value: Boolean) {
        context.dataStore.edit { it[Keys.DRIVE_CONNECTED] = value }
    }

    suspend fun setDriveAccount(email: String, name: String, folderId: String) {
        context.dataStore.edit {
            it[Keys.DRIVE_CONNECTED] = true
            it[Keys.DRIVE_ACCOUNT_EMAIL] = email
            it[Keys.DRIVE_ACCOUNT_NAME] = name
            it[Keys.DRIVE_FOLDER_ID] = folderId
        }
    }

    suspend fun setDriveFolderId(value: String) {
        context.dataStore.edit { it[Keys.DRIVE_FOLDER_ID] = value }
    }

    suspend fun setLastDriveSyncTime(value: Long) {
        context.dataStore.edit { it[Keys.LAST_DRIVE_SYNC_TIME] = value }
    }

    suspend fun clearDriveConnection() {
        context.dataStore.edit {
            it[Keys.DRIVE_CONNECTED] = false
            it.remove(Keys.DRIVE_ACCOUNT_EMAIL)
            it.remove(Keys.DRIVE_ACCOUNT_NAME)
            it.remove(Keys.DRIVE_FOLDER_ID)
            it.remove(Keys.LAST_DRIVE_SYNC_TIME)
        }
    }

    suspend fun setBackupFolderUri(value: String?) {
        context.dataStore.edit {
            if (value == null) it.remove(Keys.BACKUP_FOLDER_URI)
            else it[Keys.BACKUP_FOLDER_URI] = value
        }
    }

    suspend fun setLastSyncTime(value: Long) {
        context.dataStore.edit { it[Keys.LAST_SYNC_TIME] = value }
    }

    suspend fun setLastAutoBackupTime(value: Long) {
        context.dataStore.edit { it[Keys.LAST_AUTO_BACKUP_TIME] = value }
    }

    suspend fun setBackedUp(value: Boolean) {
        context.dataStore.edit { it[Keys.BACKED_UP] = value }
    }

    suspend fun setExportIncludeSystem(value: Boolean) {
        context.dataStore.edit { it[Keys.EXPORT_INCLUDE_SYSTEM] = value }
    }

    suspend fun setImportIncludeSystem(value: Boolean) {
        context.dataStore.edit { it[Keys.IMPORT_INCLUDE_SYSTEM] = value }
    }
}
