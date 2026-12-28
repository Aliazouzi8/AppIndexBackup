package com.appindex.backup.core

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import java.io.File
import com.appindex.backup.data.AppDatabase
import com.appindex.backup.data.AppRecord
import com.appindex.backup.data.ScanSummary
import org.json.JSONArray
import org.json.JSONObject

class AppScanner(context: Context) {
    private val appContext = context.applicationContext
    private val packageManager = appContext.packageManager
    private val database = AppDatabase(appContext)
    private val iconStore = IconStore(appContext)

    fun scanAll(onProgress: ((processed: Int, total: Int) -> Unit)? = null): ScanSummary {
        val packages = installedPackages()
        if (packages.isEmpty()) {
            throw IllegalStateException("Android returned an empty package list; existing records were kept unchanged")
        }

        val seen = HashSet<String>(packages.size)
        var added = 0
        var updated = 0
        var processed = 0

        packages.forEach { info ->
            val appInfo = info.applicationInfo ?: return@forEach
            val packageName = info.packageName
            if (packageName.isBlank() || !seen.add(packageName)) return@forEach

            val previous = database.find(packageName)
            val versionName = info.versionName.orEmpty()
            val versionCode = info.versionCodeCompat().toString()
            val changed = previous == null ||
                !previous.isPresent ||
                previous.versionCode != versionCode ||
                previous.versionName != versionName ||
                previous.lastUpdatedAt != info.lastUpdateTime

            // Keep the stored icon for unchanged apps. Re-encoding hundreds of
            // identical icons on every scan was a major source of unnecessary work.
            val iconFileIsValid = previous?.iconFile?.let { File(it).isFile } == true
            val icon = if (changed || !iconFileIsValid) {
                runCatching { iconStore.saveDrawable(packageManager.getApplicationIcon(appInfo)) }.getOrNull()
            } else null

            // Expensive permissions/manifest metadata is loaded only for new or
            // updated packages, not for every app on every inventory pass.
            val detailedInfo = if (changed) {
                runCatching { getPackageInfo(packageName) }.getOrNull() ?: info
            } else info
            val detailedAppInfo = detailedInfo.applicationInfo ?: appInfo
            val extra = if (changed) {
                buildMinimalInfo(detailedInfo, detailedAppInfo, packageName)
            } else {
                previous?.extraJson?.takeIf { it.isNotBlank() }
                    ?: buildMinimalInfo(detailedInfo, detailedAppInfo, packageName)
            }

            val record = AppRecord(
                packageName = packageName,
                appName = runCatching { appInfo.loadLabel(packageManager).toString() }.getOrDefault(packageName),
                versionName = versionName,
                versionCode = versionCode,
                firstSeenAt = previous?.firstSeenAt ?: System.currentTimeMillis(),
                lastSeenAt = System.currentTimeMillis(),
                lastUpdatedAt = info.lastUpdateTime,
                isSystemApp = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
                isPresent = true,
                iconFile = icon?.file?.absolutePath ?: previous?.iconFile,
                iconSha256 = icon?.sha256 ?: previous?.iconSha256,
                source = "local",
                extraJson = extra
            )
            when (database.observeInstalled(record)) {
                "ADDED", "REAPPEARED" -> added++
                "UPDATED", "ICON_CHANGED" -> updated++
            }
            processed++
            if (processed == packages.size || processed % PROGRESS_INTERVAL == 0) {
                onProgress?.invoke(processed, packages.size)
            }
        }

        val removed = database.markMissingInstalled(seen)
        if (processed != packages.size) onProgress?.invoke(processed, packages.size)
        return ScanSummary(seen.size, added, updated, removed)
    }

    fun syncOne(packageName: String): Boolean {
        val info = runCatching { getPackageInfo(packageName) }.getOrNull() ?: return false
        val appInfo = info.applicationInfo ?: return false
        val previous = database.find(packageName)
        val icon = runCatching { iconStore.saveDrawable(packageManager.getApplicationIcon(appInfo)) }.getOrNull()
        database.observeInstalled(
            AppRecord(
                packageName = packageName,
                appName = runCatching { appInfo.loadLabel(packageManager).toString() }.getOrDefault(packageName),
                versionName = info.versionName.orEmpty(),
                versionCode = info.versionCodeCompat().toString(),
                firstSeenAt = previous?.firstSeenAt ?: System.currentTimeMillis(),
                lastSeenAt = System.currentTimeMillis(),
                lastUpdatedAt = info.lastUpdateTime,
                isSystemApp = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
                isPresent = true,
                iconFile = icon?.file?.absolutePath ?: previous?.iconFile,
                iconSha256 = icon?.sha256 ?: previous?.iconSha256,
                source = "local",
                extraJson = if (previous != null && previous.versionCode == info.versionCodeCompat().toString() && previous.versionName == info.versionName.orEmpty()) {
                    previous.extraJson.ifBlank { buildMinimalInfo(info, appInfo, packageName) }
                } else {
                    buildMinimalInfo(info, appInfo, packageName)
                }
            )
        )
        return true
    }

    fun markRemoved(packageName: String): Boolean = database.markRemoved(packageName)

    private fun installedPackages(): List<PackageInfo> {
        return if (Build.VERSION.SDK_INT >= 33) {
            packageManager.getInstalledPackages(PackageManager.PackageInfoFlags.of(QUERY_FLAGS.toLong()))
        } else {
            @Suppress("DEPRECATION")
            packageManager.getInstalledPackages(QUERY_FLAGS)
        }
    }

    private fun getPackageInfo(packageName: String): PackageInfo {
        return if (Build.VERSION.SDK_INT >= 33) {
            packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(DETAIL_FLAGS.toLong()))
        } else {
            @Suppress("DEPRECATION")
            packageManager.getPackageInfo(packageName, DETAIL_FLAGS)
        }
    }

    private fun buildMinimalInfo(info: PackageInfo, appInfo: ApplicationInfo, packageName: String): String {
        val permissions = JSONArray()
        info.requestedPermissions.orEmpty().forEach { permissions.put(it) }
        val metadata = JSONArray()
        appInfo.metaData?.let { bundle ->
            bundle.keySet().sorted().forEach { key ->
                metadata.put(JSONObject().put("name", key).put("value", bundle.get(key)?.toString().orEmpty()))
            }
        }
        val minSdk = if (Build.VERSION.SDK_INT >= 24) appInfo.minSdkVersion else 0
        val compileSdk = if (Build.VERSION.SDK_INT >= 24) appInfo.compileSdkVersion else 0
        return JSONObject().apply {
            put("appName", runCatching { appInfo.loadLabel(packageManager).toString() }.getOrDefault(packageName))
            put("packageName", packageName)
            put("versionName", info.versionName.orEmpty())
            put("versionCode", info.versionCodeCompat().toString())
            put("minSdk", minSdk.toString())
            put("targetSdk", appInfo.targetSdkVersion.toString())
            put("compileSdk", compileSdk.toString())
            put("permissions", permissions)
            put("nativeLibraries", JSONArray())
            put("components", JSONObject().apply {
                put("activities", JSONArray()); put("services", JSONArray())
                put("receivers", JSONArray()); put("providers", JSONArray())
            })
            put("metaData", JSONObject().put("application", metadata).put("components", JSONArray()))
            put("buildFeatures", JSONObject().put("kotlinDetected", false).put("composeDetected", false))
            put("signatures", JSONObject().put("schemes", JSONArray()).put("certificates", JSONArray()))
            put("sdkSummary", JSONObject().put("native", JSONArray()).put("components", JSONArray()))
        }.toString()
    }

    @Suppress("DEPRECATION")
    private fun PackageInfo.versionCodeCompat(): Long =
        if (Build.VERSION.SDK_INT >= 28) longVersionCode else versionCode.toLong()

    companion object {
        private const val QUERY_FLAGS = 0
        private const val DETAIL_FLAGS = PackageManager.GET_PERMISSIONS or PackageManager.GET_META_DATA
        private const val PROGRESS_INTERVAL = 24
    }
}
