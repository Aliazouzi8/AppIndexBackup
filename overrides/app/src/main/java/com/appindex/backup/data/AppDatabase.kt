package com.appindex.backup.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class AppDatabase(context: Context) : SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE apps (
                package_name TEXT PRIMARY KEY NOT NULL,
                app_name TEXT NOT NULL,
                version_name TEXT NOT NULL DEFAULT '',
                version_code TEXT NOT NULL DEFAULT '',
                first_seen_at INTEGER NOT NULL,
                last_seen_at INTEGER NOT NULL,
                last_updated_at INTEGER NOT NULL,
                is_system_app INTEGER NOT NULL DEFAULT 0,
                is_present INTEGER NOT NULL DEFAULT 0,
                icon_file TEXT,
                icon_sha256 TEXT,
                source TEXT NOT NULL DEFAULT 'local',
                extra_json TEXT NOT NULL DEFAULT ''
            )""".trimIndent()
        )
        db.execSQL("CREATE INDEX apps_name_idx ON apps(app_name COLLATE NOCASE)")
        db.execSQL("CREATE INDEX apps_present_idx ON apps(is_present)")
        db.execSQL(
            """CREATE TABLE change_events (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                package_name TEXT NOT NULL,
                event_type TEXT NOT NULL,
                old_version TEXT NOT NULL DEFAULT '',
                new_version TEXT NOT NULL DEFAULT '',
                created_at INTEGER NOT NULL
            )""".trimIndent()
        )
        db.execSQL("CREATE TABLE favorite_apps (package_name TEXT PRIMARY KEY NOT NULL, created_at INTEGER NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("CREATE TABLE IF NOT EXISTS favorite_apps (package_name TEXT PRIMARY KEY NOT NULL, created_at INTEGER NOT NULL)")
        }
    }

    @Synchronized
    fun observeInstalled(record: AppRecord): String? {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val old = find(record.packageName)
            val event = when {
                old == null -> "ADDED"
                !old.isPresent -> "REAPPEARED"
                old.versionCode != record.versionCode || old.versionName != record.versionName ||
                    old.lastUpdatedAt != record.lastUpdatedAt -> "UPDATED"
                !old.iconSha256.isNullOrBlank() && old.iconSha256 != record.iconSha256 -> "ICON_CHANGED"
                else -> null
            }
            val now = System.currentTimeMillis()
            val values = record.toValues().apply {
                put("first_seen_at", old?.firstSeenAt ?: record.firstSeenAt.takeIf { it > 0L } ?: now)
                put("last_seen_at", now)
                put("is_present", 1)
                put("source", "local")
                if (record.extraJson.isBlank() && old != null && old.versionCode == record.versionCode && old.versionName == record.versionName) {
                    put("extra_json", old.extraJson)
                }
            }
            db.insertWithOnConflict("apps", null, values, SQLiteDatabase.CONFLICT_REPLACE)
            if (event != null) addEvent(db, record.packageName, event, old?.versionCode.orEmpty(), record.versionCode, now)
            db.setTransactionSuccessful()
            return event
        } finally {
            db.endTransaction()
        }
    }

    @Synchronized
    fun importRecord(record: AppRecord): Boolean {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val old = find(record.packageName)
            if (old?.isPresent == true) {
                val sameInstalledVersion = old.versionName == record.versionName && old.versionCode == record.versionCode
                val hasNewDetails = sameInstalledVersion && record.extraJson.isNotBlank() && old.extraJson != record.extraJson
                val canAddIcon = sameInstalledVersion && old.iconFile.isNullOrBlank() && !record.iconFile.isNullOrBlank()
                if (hasNewDetails || canAddIcon) {
                    if (hasNewDetails && canAddIcon) {
                        db.execSQL("UPDATE apps SET extra_json = ?, icon_file = ?, icon_sha256 = ? WHERE package_name = ?", arrayOf(record.extraJson, record.iconFile, record.iconSha256, record.packageName))
                    } else if (hasNewDetails) {
                        db.execSQL("UPDATE apps SET extra_json = ? WHERE package_name = ?", arrayOf(record.extraJson, record.packageName))
                    } else {
                        db.execSQL("UPDATE apps SET icon_file = ?, icon_sha256 = ? WHERE package_name = ?", arrayOf(record.iconFile, record.iconSha256, record.packageName))
                    }
                    addEvent(db, record.packageName, "ENRICHED_FROM_ARCHIVE", old.versionCode, record.versionCode, System.currentTimeMillis())
                    db.setTransactionSuccessful()
                    return true
                }
                return false
            }
            if (old != null && old.versionName == record.versionName && old.versionCode == record.versionCode &&
                old.appName == record.appName && old.lastUpdatedAt == record.lastUpdatedAt &&
                (record.iconSha256 == null || old.iconSha256 == record.iconSha256) &&
                (record.extraJson.isBlank() || old.extraJson == record.extraJson)) return false

            val now = System.currentTimeMillis()
            val values = record.toValues().apply {
                put("first_seen_at", old?.firstSeenAt ?: record.firstSeenAt.takeIf { it > 0L } ?: now)
                put("last_seen_at", old?.lastSeenAt ?: record.lastSeenAt)
                put("is_present", 0)
                put("source", "lcapps")
                if (record.iconFile == null && old != null) {
                    put("icon_file", old.iconFile)
                    put("icon_sha256", old.iconSha256)
                }
                if (record.extraJson.isBlank() && old != null) put("extra_json", old.extraJson)
            }
            db.insertWithOnConflict("apps", null, values, SQLiteDatabase.CONFLICT_REPLACE)
            if (old == null) addEvent(db, record.packageName, "IMPORTED", "", record.versionCode, now)
            db.setTransactionSuccessful()
            return true
        } finally {
            db.endTransaction()
        }
    }

    @Synchronized
    fun markRemoved(packageName: String): Boolean {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val old = find(packageName) ?: return false
            if (!old.isPresent) return false
            db.execSQL("UPDATE apps SET is_present = 0 WHERE package_name = ?", arrayOf(packageName))
            addEvent(db, packageName, "REMOVED", old.versionCode, "", System.currentTimeMillis())
            db.setTransactionSuccessful()
            return true
        } finally {
            db.endTransaction()
        }
    }

    @Synchronized
    fun markMissingInstalled(currentPackages: Set<String>): Int {
        if (currentPackages.isEmpty()) return 0 // Never interpret an empty/incomplete scan as mass removal.
        val db = writableDatabase
        db.beginTransaction()
        try {
            val previous = mutableListOf<AppRecord>()
            db.rawQuery("SELECT * FROM apps WHERE is_present = 1", null).use { cursor ->
                while (cursor.moveToNext()) previous += cursor.toRecord()
            }
            // A sudden large inventory drop is more likely an incomplete visibility result than mass uninstall.
            // Individual package removal broadcasts still mark genuine removals immediately.
            if (previous.isNotEmpty() && currentPackages.size * 2 < previous.size) return 0
            val missing = previous.filter { it.packageName !in currentPackages }
            if (missing.isEmpty()) {
                db.setTransactionSuccessful()
                return 0
            }
            val now = System.currentTimeMillis()
            missing.forEach { record ->
                db.execSQL("UPDATE apps SET is_present = 0 WHERE package_name = ?", arrayOf(record.packageName))
                addEvent(db, record.packageName, "REMOVED", record.versionCode, "", now)
            }
            db.setTransactionSuccessful()
            return missing.size
        } finally {
            db.endTransaction()
        }
    }

    @Synchronized
    fun find(packageName: String): AppRecord? {
        readableDatabase.rawQuery("SELECT * FROM apps WHERE package_name = ? LIMIT 1", arrayOf(packageName)).use { cursor ->
            return if (cursor.moveToFirst()) cursor.toRecord() else null
        }
    }

    @Synchronized
    fun listApps(query: String = ""): List<AppRecord> {
        val trimmed = query.trim()
        val sql = if (trimmed.isEmpty()) {
            "SELECT * FROM apps ORDER BY is_present DESC, app_name COLLATE NOCASE"
        } else {
            "SELECT * FROM apps WHERE app_name LIKE ? OR package_name LIKE ? ORDER BY is_present DESC, app_name COLLATE NOCASE"
        }
        val args = if (trimmed.isEmpty()) null else arrayOf("%$trimmed%", "%$trimmed%")
        val result = mutableListOf<AppRecord>()
        readableDatabase.rawQuery(sql, args).use { cursor ->
            while (cursor.moveToNext()) result += cursor.toRecord()
        }
        return result
    }

    @Synchronized
    fun listAppsPage(query: String = "", filter: String = "all", limit: Int = 36, offset: Int = 0): List<AppRecord> {
        val clauses = mutableListOf<String>()
        val args = mutableListOf<String>()
        when (filter) {
            "user" -> clauses += "is_system_app = 0"
            "installed" -> clauses += "is_present = 1"
            "saved" -> clauses += "EXISTS (SELECT 1 FROM favorite_apps f WHERE f.package_name = apps.package_name)"
            "saved_user" -> clauses += "is_system_app = 0 AND EXISTS (SELECT 1 FROM favorite_apps f WHERE f.package_name = apps.package_name)"
            "system" -> clauses += "is_system_app = 1"
        }
        val trimmed = query.trim()
        if (trimmed.isNotEmpty()) {
            clauses += "(app_name LIKE ? OR package_name LIKE ?)"
            args += "%$trimmed%"
            args += "%$trimmed%"
        }
        val where = if (clauses.isEmpty()) "" else "WHERE " + clauses.joinToString(" AND ")
        val safeLimit = limit.coerceIn(1, 100)
        val safeOffset = offset.coerceAtLeast(0)
        args += safeLimit.toString()
        args += safeOffset.toString()
        val sql = "SELECT * FROM apps $where ORDER BY is_present DESC, app_name COLLATE NOCASE LIMIT ? OFFSET ?"
        val result = mutableListOf<AppRecord>()
        readableDatabase.rawQuery(sql, args.toTypedArray()).use { cursor ->
            while (cursor.moveToNext()) result += cursor.toRecord()
        }
        return result
    }

    @Synchronized
    fun countAppsPage(query: String = "", filter: String = "all"): Int {
        val clauses = mutableListOf<String>()
        val args = mutableListOf<String>()
        when (filter) {
            "user" -> clauses += "is_system_app = 0"
            "installed" -> clauses += "is_present = 1"
            "saved" -> clauses += "EXISTS (SELECT 1 FROM favorite_apps f WHERE f.package_name = apps.package_name)"
            "saved_user" -> clauses += "is_system_app = 0 AND EXISTS (SELECT 1 FROM favorite_apps f WHERE f.package_name = apps.package_name)"
            "system" -> clauses += "is_system_app = 1"
        }
        val trimmed = query.trim()
        if (trimmed.isNotEmpty()) {
            clauses += "(app_name LIKE ? OR package_name LIKE ?)"
            args += "%$trimmed%"
            args += "%$trimmed%"
        }
        val where = if (clauses.isEmpty()) "" else "WHERE " + clauses.joinToString(" AND ")
        readableDatabase.rawQuery("SELECT COUNT(*) FROM apps $where", args.toTypedArray()).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
    }

    @Synchronized
    fun counts(): Triple<Int, Int, Int> {
        val total = scalar("SELECT COUNT(*) FROM apps")
        val installed = scalar("SELECT COUNT(*) FROM apps WHERE is_present = 1")
        val savedOnly = scalar("SELECT COUNT(*) FROM favorite_apps")
        return Triple(total, installed, savedOnly)
    }

    @Synchronized
    fun eventCount(): Int = scalar("SELECT COUNT(*) FROM change_events")

    @Synchronized
    fun isFavorite(packageName: String): Boolean =
        scalar("SELECT COUNT(*) FROM favorite_apps WHERE package_name = ?", arrayOf(packageName)) > 0

    @Synchronized
    fun setFavorite(packageName: String, favorite: Boolean) {
        val db = writableDatabase
        if (favorite) {
            val values = ContentValues().apply {
                put("package_name", packageName)
                put("created_at", System.currentTimeMillis())
            }
            db.insertWithOnConflict("favorite_apps", null, values, SQLiteDatabase.CONFLICT_IGNORE)
        } else {
            db.delete("favorite_apps", "package_name = ?", arrayOf(packageName))
        }
    }

    @Synchronized
    fun favoritePackages(): Set<String> {
        val result = linkedSetOf<String>()
        readableDatabase.rawQuery("SELECT package_name FROM favorite_apps ORDER BY created_at DESC", null).use { cursor ->
            while (cursor.moveToNext()) result += cursor.getString(0)
        }
        return result
    }

    @Synchronized
    fun updateSource(packageName: String, source: String): Boolean {
        val values = ContentValues().apply { put("source", source) }
        return writableDatabase.update("apps", values, "package_name = ?", arrayOf(packageName)) > 0
    }

    @Synchronized
    fun renameSource(oldName: String, newName: String): Int {
        if (oldName.isBlank() || newName.isBlank() || oldName == newName) return 0
        val values = ContentValues().apply { put("source", newName) }
        return writableDatabase.update("apps", values, "source = ?", arrayOf(oldName))
    }

    private fun scalar(sql: String, args: Array<String>? = null): Int {
        readableDatabase.rawQuery(sql, args).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
    }

    private fun addEvent(db: SQLiteDatabase, packageName: String, type: String, oldVersion: String, newVersion: String, at: Long) {
        val values = ContentValues().apply {
            put("package_name", packageName)
            put("event_type", type)
            put("old_version", oldVersion)
            put("new_version", newVersion)
            put("created_at", at)
        }
        db.insert("change_events", null, values)
    }

    private fun AppRecord.toValues() = ContentValues().apply {
        put("package_name", packageName)
        put("app_name", appName)
        put("version_name", versionName)
        put("version_code", versionCode)
        put("first_seen_at", firstSeenAt)
        put("last_seen_at", lastSeenAt)
        put("last_updated_at", lastUpdatedAt)
        put("is_system_app", if (isSystemApp) 1 else 0)
        put("is_present", if (isPresent) 1 else 0)
        put("icon_file", iconFile)
        put("icon_sha256", iconSha256)
        put("source", source)
        put("extra_json", extraJson)
    }

    private fun Cursor.toRecord() = AppRecord(
        packageName = getString(getColumnIndexOrThrow("package_name")),
        appName = getString(getColumnIndexOrThrow("app_name")),
        versionName = getString(getColumnIndexOrThrow("version_name")),
        versionCode = getString(getColumnIndexOrThrow("version_code")),
        firstSeenAt = getLong(getColumnIndexOrThrow("first_seen_at")),
        lastSeenAt = getLong(getColumnIndexOrThrow("last_seen_at")),
        lastUpdatedAt = getLong(getColumnIndexOrThrow("last_updated_at")),
        isSystemApp = getInt(getColumnIndexOrThrow("is_system_app")) != 0,
        isPresent = getInt(getColumnIndexOrThrow("is_present")) != 0,
        iconFile = getStringOrNull("icon_file"),
        iconSha256 = getStringOrNull("icon_sha256"),
        source = getString(getColumnIndexOrThrow("source")),
        extraJson = getString(getColumnIndexOrThrow("extra_json"))
    )

    private fun Cursor.getStringOrNull(column: String): String? {
        val index = getColumnIndexOrThrow(column)
        return if (isNull(index)) null else getString(index)
    }

    companion object {
        private const val DATABASE_NAME = "app-index.db"
        private const val DATABASE_VERSION = 2
    }
}
