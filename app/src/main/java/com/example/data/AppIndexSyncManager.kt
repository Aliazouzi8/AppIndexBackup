package com.example.data

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class DeviceAppCandidate(
    val packageName: String,
    val name: String,
    val version: String,
    val versionCode: Long,
    val kind: String,
    val iconSymbol: String,
    val tone: String
)

data class AppPermissionInfo(
    val permission: String,
    val shortName: String,
    val granted: Boolean
)

class AppIndexSyncManager(private val context: Context) {
    private val pm: PackageManager = context.packageManager
    private val iconsDir: File by lazy {
        File(context.filesDir, "app_icons").apply { if (!exists()) mkdirs() }
    }

    private fun isIgnoredInternalPackage(pkg: String): Boolean {
        return pkg.startsWith("androidx.test.")
    }

    suspend fun performDifferentialSync(repository: AppRepository): SyncResult = withContext(Dispatchers.IO) {
        val existingMap = repository.getAllAppsOnce().associateBy { it.packageName }
        val installedInfos = queryInstalledApplicationsMap()

        var addedCount = 0
        var updatedCount = 0
        var removedCount = 0

        val toUpsert = mutableListOf<AppEntity>()

        for ((pkg, appInfo) in installedInfos) {
            if (isIgnoredInternalPackage(pkg)) continue

            val pkgInfo = try {
                pm.getPackageInfo(pkg, 0)
            } catch (_: Exception) {
                null
            } ?: continue

            val lastUpdate = pkgInfo.lastUpdateTime
            val verCode = getLongVersionCode(pkgInfo)
            val existing = existingMap[pkg]

            // Skip unnecessary re-extraction if unchanged and cached icon already exists
            val cachedIconFile = File(iconsDir, "$pkg.png")
            if (existing != null &&
                existing.installed &&
                existing.lastDeviceUpdateTime == lastUpdate &&
                existing.versionCode == verCode &&
                existing.iconPath != null &&
                cachedIconFile.exists()
            ) {
                continue
            }

            val label = try {
                pm.getApplicationLabel(appInfo).toString().ifBlank { pkg }
            } catch (_: Exception) {
                pkg
            }
            val versionName = pkgInfo.versionName ?: "1.0"
            val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
            val kind = if (isSystem) "system" else "user"
            val iconPath = ensureIconCached(pkg, appInfo, forceRefresh = existing == null || existing.lastDeviceUpdateTime != lastUpdate)

            if (existing == null) {
                val detected = SourceDetector.detectSource(pkg)
                toUpsert.add(
                    AppEntity(
                        packageName = pkg,
                        name = label,
                        version = versionName,
                        versionCode = verCode,
                        kind = kind,
                        icon = label.take(2).uppercase().ifEmpty { "▦" },
                        tone = resolveTone(pkg),
                        saved = pkg == context.packageName,
                        source = detected.source,
                        downloadUrl = detected.url,
                        sourceAuto = true,
                        installed = true,
                        lastDeviceUpdateTime = lastUpdate,
                        iconPath = iconPath,
                        updatedAt = System.currentTimeMillis()
                    )
                )
                addedCount++
            } else {
                toUpsert.add(
                    existing.copy(
                        version = versionName,
                        versionCode = verCode,
                        installed = true,
                        lastDeviceUpdateTime = lastUpdate,
                        iconPath = iconPath ?: existing.iconPath,
                        updatedAt = System.currentTimeMillis()
                    )
                )
                updatedCount++
            }
        }

        if (toUpsert.isNotEmpty()) {
            repository.insertApps(toUpsert)
        }

        // Detect removed packages
        for ((pkg, existing) in existingMap) {
            if (!installedInfos.containsKey(pkg) && existing.installed) {
                if (existing.saved || !existing.sourceAuto) {
                    repository.updateApp(existing.copy(installed = false, updatedAt = System.currentTimeMillis()))
                } else {
                    repository.deleteApp(pkg)
                }
                removedCount++
            }
        }

        SyncResult(addedCount, updatedCount, removedCount)
    }

    suspend fun syncSinglePackage(packageName: String, repository: AppRepository) = withContext(Dispatchers.IO) {
        if (isIgnoredInternalPackage(packageName)) return@withContext
        val existing = repository.getAppByPackage(packageName)
        val pkgInfo = try {
            pm.getPackageInfo(packageName, 0)
        } catch (_: Exception) {
            null
        }

        if (pkgInfo == null) {
            // Uninstalled
            if (existing != null) {
                if (existing.saved || !existing.sourceAuto) {
                    repository.updateApp(existing.copy(installed = false, updatedAt = System.currentTimeMillis()))
                } else {
                    repository.deleteApp(packageName)
                }
            }
            return@withContext
        }

        val appInfo = pkgInfo.applicationInfo ?: return@withContext
        val label = try {
            pm.getApplicationLabel(appInfo).toString().ifBlank { packageName }
        } catch (_: Exception) {
            packageName
        }
        val versionName = pkgInfo.versionName ?: "1.0"
        val verCode = getLongVersionCode(pkgInfo)
        val lastUpdate = pkgInfo.lastUpdateTime
        val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
            (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
        val kind = if (isSystem) "system" else "user"
        val iconPath = ensureIconCached(packageName, appInfo, forceRefresh = true)

        if (existing == null) {
            val detected = SourceDetector.detectSource(packageName)
            repository.insertApp(
                AppEntity(
                    packageName = packageName,
                    name = label,
                    version = versionName,
                    versionCode = verCode,
                    kind = kind,
                    icon = label.take(2).uppercase().ifEmpty { "▦" },
                    tone = resolveTone(packageName),
                    saved = false,
                    source = detected.source,
                    downloadUrl = detected.url,
                    sourceAuto = true,
                    installed = true,
                    lastDeviceUpdateTime = lastUpdate,
                    iconPath = iconPath,
                    updatedAt = System.currentTimeMillis()
                )
            )
        } else {
            repository.updateApp(
                existing.copy(
                    version = versionName,
                    versionCode = verCode,
                    installed = true,
                    lastDeviceUpdateTime = lastUpdate,
                    iconPath = iconPath ?: existing.iconPath,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun getInstalledCandidates(): List<DeviceAppCandidate> = withContext(Dispatchers.IO) {
        val map = queryInstalledApplicationsMap()
        map.values
            .filter { !isIgnoredInternalPackage(it.packageName) }
            .mapNotNull { info ->
                try {
                    val pkgInfo = pm.getPackageInfo(info.packageName, 0)
                    val label = pm.getApplicationLabel(info).toString().ifBlank { info.packageName }
                    val isSystem = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                        (info.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
                    DeviceAppCandidate(
                        packageName = info.packageName,
                        name = label,
                        version = pkgInfo.versionName ?: "1.0",
                        versionCode = getLongVersionCode(pkgInfo),
                        kind = if (isSystem) "system" else "user",
                        iconSymbol = label.take(2).uppercase().ifEmpty { "▦" },
                        tone = resolveTone(info.packageName)
                    )
                } catch (_: Exception) {
                    null
                }
            }
            .sortedBy { it.name.lowercase() }
    }

    fun getDeviceAppMetadata(pkg: String): DeviceAppCandidate? {
        return try {
            val pkgInfo = pm.getPackageInfo(pkg, 0)
            val info = pkgInfo.applicationInfo ?: return null
            val label = pm.getApplicationLabel(info).toString().ifBlank { pkg }
            val isSystem = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                (info.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
            DeviceAppCandidate(
                packageName = pkg,
                name = label,
                version = pkgInfo.versionName ?: "1.0",
                versionCode = getLongVersionCode(pkgInfo),
                kind = if (isSystem) "system" else "user",
                iconSymbol = label.take(2).uppercase().ifEmpty { "▦" },
                tone = resolveTone(pkg)
            )
        } catch (_: Exception) {
            null
        }
    }

    fun getAppPermissions(pkg: String): List<AppPermissionInfo> {
        return try {
            val pkgInfo = pm.getPackageInfo(pkg, PackageManager.GET_PERMISSIONS)
            val requested = pkgInfo.requestedPermissions ?: return emptyList()
            val flags = pkgInfo.requestedPermissionsFlags
            requested.mapIndexed { index, perm ->
                val isGranted = flags != null && index < flags.size &&
                    (flags[index] and PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0
                AppPermissionInfo(
                    permission = perm,
                    shortName = perm.substringAfterLast('.'),
                    granted = isGranted
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun ensureIconCachedForPackage(pkg: String): String? {
        return try {
            val appInfo = pm.getApplicationInfo(pkg, 0)
            ensureIconCached(pkg, appInfo, forceRefresh = false)
        } catch (_: Exception) {
            val f = File(iconsDir, "$pkg.png")
            if (f.exists()) f.absolutePath else null
        }
    }

    private fun queryInstalledApplicationsMap(): Map<String, ApplicationInfo> {
        val result = LinkedHashMap<String, ApplicationInfo>()
        try {
            val installed = pm.getInstalledApplications(0)
            for (info in installed) {
                result[info.packageName] = info
            }
        } catch (_: Exception) {
        }
        try {
            val mainIntent = Intent(Intent.ACTION_MAIN, null).addCategory(Intent.CATEGORY_LAUNCHER)
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(mainIntent, 0)
            }
            for (ri in resolved) {
                val ai = ri.activityInfo?.applicationInfo ?: continue
                result.putIfAbsent(ai.packageName, ai)
            }
        } catch (_: Exception) {
        }
        return result
    }

    private fun ensureIconCached(pkg: String, appInfo: ApplicationInfo, forceRefresh: Boolean): String? {
        val target = File(iconsDir, "$pkg.png")
        if (!forceRefresh && target.exists() && target.length() > 0L) {
            return target.absolutePath
        }
        return try {
            val drawable = pm.getApplicationIcon(appInfo)
            val bitmap = drawableToScaledBitmap(drawable, 128)
            FileOutputStream(target).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 90, out)
            }
            target.absolutePath
        } catch (_: Exception) {
            if (target.exists()) target.absolutePath else null
        }
    }

    private fun drawableToScaledBitmap(drawable: Drawable, targetSize: Int): Bitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            val bmp = drawable.bitmap
            return if (bmp.width == targetSize && bmp.height == targetSize) bmp
            else Bitmap.createScaledBitmap(bmp, targetSize, targetSize, true)
        }
        val width = if (drawable.intrinsicWidth > 0) drawable.intrinsicWidth else targetSize
        val height = if (drawable.intrinsicHeight > 0) drawable.intrinsicHeight else targetSize
        val raw = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(raw)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return if (width == targetSize && height == targetSize) raw
        else Bitmap.createScaledBitmap(raw, targetSize, targetSize, true)
    }

    private fun getLongVersionCode(pkgInfo: PackageInfo): Long {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pkgInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            pkgInfo.versionCode.toLong()
        }
    }

    private fun resolveTone(pkg: String): String {
        return when {
            pkg.contains("google") || pkg.contains("android") || pkg.contains("discord") || pkg.contains("telegram") -> "blue"
            pkg.contains("firefox") || pkg.contains("mozilla") || pkg.contains("youtube") || pkg.contains("instagram") || pkg.contains("brave") -> "orange"
            else -> ""
        }
    }
}

data class SyncResult(
    val added: Int,
    val updated: Int,
    val removed: Int
)
