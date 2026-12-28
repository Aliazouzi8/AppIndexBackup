package com.example.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class BackupWriteResult(
    val filePath: String,
    val byteSize: Long,
    val formattedSize: String,
    val appCount: Int
)

data class ImportResult(
    val importedCount: Int,
    val iconsRestored: Int
)

data class ImportedAppPreviewItem(
    val app: AppEntity,
    val isNew: Boolean,
    val installedOnDevice: Boolean
)

data class ImportArchivePreview(
    val fileName: String,
    val items: List<ImportedAppPreviewItem>,
    val iconsRestored: Int,
    val archiveBytes: Long
)

class BackupArchiveManager(private val context: Context) {

    companion object {
        private const val MAX_ARCHIVE_BYTES = 25L * 1024L * 1024L // 25 MB limit
        private const val MAX_TOTAL_UNCOMPRESSED = 50L * 1024L * 1024L // 50 MB zip-bomb limit
        private const val MAX_ENTRY_BYTES = 5L * 1024L * 1024L // 5 MB per entry
        private const val MAX_ENTRIES = 2500
        private val PKG_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+$")
    }

    private val backupsDir: File by lazy {
        File(context.filesDir, "backups").apply { if (!exists()) mkdirs() }
    }

    private val iconsDir: File by lazy {
        File(context.filesDir, "app_icons").apply { if (!exists()) mkdirs() }
    }

    fun buildPreviewJson(apps: List<AppEntity>): String {
        val root = JSONObject()
        root.put("format", "appindexbackup-lcapps")
        root.put("version", "1.0")
        root.put("includesApk", false)
        root.put("createdAt", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).format(Date()))
        root.put("appCount", apps.size)

        val arr = JSONArray()
        for (app in apps) {
            val obj = JSONObject()
            obj.put("name", app.name)
            obj.put("pkg", app.packageName)
            obj.put("version", app.version)
            obj.put("versionCode", app.versionCode)
            obj.put("kind", app.kind)
            obj.put("saved", app.saved)
            obj.put("source", app.source)
            obj.put("downloadUrl", app.downloadUrl ?: JSONObject.NULL)
            obj.put("sourceAuto", app.sourceAuto)
            obj.put("iconFile", "icons/${app.packageName}.png")
            arr.put(obj)
        }
        root.put("apps", arr)
        return root.toString(2)
    }

    suspend fun createLocalArchive(apps: List<AppEntity>, syncManager: AppIndexSyncManager): BackupWriteResult =
        withContext(Dispatchers.IO) {
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val outFile = File(backupsDir, "appindex_$stamp.lcapps")
            FileOutputStream(outFile).use { fos ->
                writeArchiveToStream(fos, apps, syncManager)
            }
            val bytes = outFile.length()
            BackupWriteResult(
                filePath = outFile.absolutePath,
                byteSize = bytes,
                formattedSize = formatSize(bytes),
                appCount = apps.size
            )
        }

    suspend fun exportArchiveToUri(uri: Uri, apps: List<AppEntity>, syncManager: AppIndexSyncManager): Long =
        withContext(Dispatchers.IO) {
            val tempFile = File(context.cacheDir, "export_tmp.lcapps")
            FileOutputStream(tempFile).use { fos ->
                writeArchiveToStream(fos, apps, syncManager)
            }
            val size = tempFile.length()
            context.contentResolver.openOutputStream(uri)?.use { out ->
                FileInputStream(tempFile).use { input ->
                    input.copyTo(out)
                }
            } ?: throw IllegalStateException("تعذر فتح وجهة الحفظ")
            tempFile.delete()
            size
        }

    private fun writeArchiveToStream(
        outputStream: OutputStream,
        apps: List<AppEntity>,
        syncManager: AppIndexSyncManager
    ) {
        val manifestJson = buildPreviewJson(apps)
        ZipOutputStream(BufferedOutputStream(outputStream)).use { zos ->
            zos.putNextEntry(ZipEntry("manifest.json"))
            zos.write(manifestJson.toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            val writtenIcons = HashSet<String>()
            for (app in apps) {
                val safePkg = app.packageName.replace("..", "")
                if (writtenIcons.contains(safePkg)) continue

                val iconFile = app.iconPath?.let { File(it) }?.takeIf { it.exists() }
                    ?: syncManager.ensureIconCachedForPackage(app.packageName)?.let { File(it) }

                if (iconFile != null && iconFile.exists() && iconFile.length() > 0L) {
                    zos.putNextEntry(ZipEntry("icons/$safePkg.png"))
                    FileInputStream(iconFile).use { fis -> fis.copyTo(zos) }
                    zos.closeEntry()
                    writtenIcons.add(safePkg)
                }
            }
        }
    }

    suspend fun inspectArchiveFromUri(
        uri: Uri,
        repository: AppRepository,
        syncManager: AppIndexSyncManager
    ): ImportArchivePreview = withContext(Dispatchers.IO) {
        val pfdSize = try {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: -1L
        } catch (_: Exception) {
            -1L
        }
        if (pfdSize > MAX_ARCHIVE_BYTES) {
            throw IllegalArgumentException("حجم الأرشيف يتجاوز الحد المسموح (25 MB)")
        }

        val rawBytes = context.contentResolver.openInputStream(uri)?.use { input ->
            readBounded(BufferedInputStream(input), MAX_ARCHIVE_BYTES)
        } ?: throw IllegalArgumentException("تعذر قراءة الملف المحدد")

        if (rawBytes.isEmpty()) {
            throw IllegalArgumentException("الملف فارغ أو تالف")
        }

        val isZip = rawBytes.size >= 4 &&
            rawBytes[0] == 0x50.toByte() &&
            rawBytes[1] == 0x4B.toByte()

        var manifestStr: String? = null
        var iconsRestored = 0
        val restoredIconPaths = mutableMapOf<String, String>()

        if (isZip) {
            var entryCount = 0
            var totalUncompressed = 0L

            ZipInputStream(rawBytes.inputStream()).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    entryCount++
                    if (entryCount > MAX_ENTRIES) {
                        throw SecurityException("عدد الملفات داخل الأرشيف كبير جداً")
                    }
                    val name = entry.name
                    if (name.contains("..") || name.startsWith("/") || name.contains("\\")) {
                        throw SecurityException("مسار غير آمن داخل الأرشيف")
                    }

                    if (!entry.isDirectory) {
                        val entryBytes = readBounded(zis, MAX_ENTRY_BYTES)
                        totalUncompressed += entryBytes.size
                        if (totalUncompressed > MAX_TOTAL_UNCOMPRESSED) {
                            throw SecurityException("الحجم المفكوك يتجاوز الحد المسموح")
                        }

                        if (name == "manifest.json" || name == "apps.json" || name == "index.json") {
                            manifestStr = entryBytes.toString(Charsets.UTF_8)
                        } else if (name.startsWith("icons/") && name.endsWith(".png")) {
                            val pkg = name.removePrefix("icons/").removeSuffix(".png")
                            if (PKG_REGEX.matches(pkg)) {
                                val target = File(iconsDir, "$pkg.png")
                                FileOutputStream(target).use { it.write(entryBytes) }
                                restoredIconPaths[pkg] = target.absolutePath
                                iconsRestored++
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        } else {
            manifestStr = rawBytes.toString(Charsets.UTF_8)
        }

        val jsonText = manifestStr ?: throw IllegalArgumentException("ملف النسخة لا يحتوي على manifest.json صالح")
        val root = try {
            JSONObject(jsonText)
        } catch (_: Exception) {
            throw IllegalArgumentException("صيغة JSON غير صالحة داخل النسخة")
        }

        val appsArr = root.optJSONArray("apps")
            ?: throw IllegalArgumentException("بيانات التطبيقات غير موجودة في النسخة")

        val existingMap = repository.getAllAppsOnce().associateBy { it.packageName }
        val previewItems = mutableListOf<ImportedAppPreviewItem>()

        for (i in 0 until appsArr.length()) {
            val obj = appsArr.optJSONObject(i) ?: continue
            val pkg = obj.optString("pkg", "").trim()
            if (pkg.isEmpty() || !PKG_REGEX.matches(pkg)) continue

            val name = obj.optString("name", pkg).ifBlank { pkg }
            val version = obj.optString("version", "1.0")
            val versionCode = obj.optLong("versionCode", 0L)
            val kind = obj.optString("kind", "user").let { if (it == "system") "system" else "user" }
            val saved = obj.optBoolean("saved", true)
            val source = obj.optString("source", "Google Play")
            val rawUrl = if (obj.isNull("downloadUrl")) null else obj.optString("downloadUrl", "").ifBlank { null }
            val sourceAuto = obj.optBoolean("sourceAuto", false)

            val existing = existingMap[pkg]
            val deviceMeta = syncManager.getDeviceAppMetadata(pkg)
            val isInstalledOnDevice = deviceMeta != null
            val resolvedIconPath = existing?.iconPath ?: restoredIconPaths[pkg]

            val entity = AppEntity(
                packageName = pkg,
                name = deviceMeta?.name ?: name,
                version = deviceMeta?.version ?: version,
                versionCode = deviceMeta?.versionCode ?: versionCode,
                kind = deviceMeta?.kind ?: kind,
                icon = existing?.icon ?: name.take(2).uppercase().ifEmpty { "▦" },
                tone = existing?.tone ?: "",
                saved = saved || (existing?.saved == true),
                source = source,
                downloadUrl = rawUrl ?: existing?.downloadUrl,
                sourceAuto = sourceAuto,
                installed = isInstalledOnDevice,
                lastDeviceUpdateTime = existing?.lastDeviceUpdateTime ?: 0L,
                iconPath = resolvedIconPath,
                imported = true,
                updatedAt = System.currentTimeMillis()
            )
            previewItems.add(
                ImportedAppPreviewItem(
                    app = entity,
                    isNew = existing == null,
                    installedOnDevice = isInstalledOnDevice
                )
            )
        }

        if (previewItems.isEmpty()) {
            throw IllegalArgumentException("لم يُعثر على أي سجلات تطبيقات صالحة للاستيراد")
        }

        ImportArchivePreview(
            fileName = queryFileName(uri),
            items = previewItems,
            iconsRestored = iconsRestored,
            archiveBytes = rawBytes.size.toLong()
        )
    }

    suspend fun commitImportedApps(
        preview: ImportArchivePreview,
        includeSystem: Boolean,
        repository: AppRepository
    ): ImportResult = withContext(Dispatchers.IO) {
        val selectedApps = preview.items
            .map { it.app }
            .filter { includeSystem || it.kind != "system" }

        if (selectedApps.isEmpty()) {
            throw IllegalArgumentException("لا توجد تطبيقات مطابقة للاستيراد")
        }

        repository.insertApps(selectedApps)
        ImportResult(importedCount = selectedApps.size, iconsRestored = preview.iconsRestored)
    }

    private fun queryFileName(uri: Uri): String {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        } catch (_: Exception) {
            null
        } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "backup.lcapps"
    }

    private fun readBounded(input: java.io.InputStream, maxBytes: Long): ByteArray {
        val baos = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0L
        while (true) {
            val read = input.read(buf)
            if (read == -1) break
            total += read
            if (total > maxBytes) {
                throw SecurityException("حجم البيانات يتجاوز الحد الآمن المسموح")
            }
            baos.write(buf, 0, read)
        }
        return baos.toByteArray()
    }

    fun formatSize(bytes: Long): String {
        return when {
            bytes < 1024 -> "$bytes بايت"
            bytes < 1024 * 1024 -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
            else -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
        }
    }
}
