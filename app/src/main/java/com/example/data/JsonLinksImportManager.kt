package com.example.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream

enum class JsonLinkMatchStatus {
    MATCHED_INDEX,
    INSTALLED_DEVICE,
    UNMATCHED_NEW
}

data class JsonLinkImportItem(
    val packageName: String,
    val displayName: String,
    val downloadUrl: String,
    val source: String,
    val matchStatus: JsonLinkMatchStatus,
    val existingApp: AppEntity?,
    val deviceCandidate: DeviceAppCandidate?
)

data class JsonLinksPreview(
    val fileName: String,
    val items: List<JsonLinkImportItem>
)

class JsonLinksImportManager(private val context: Context) {

    companion object {
        private const val MAX_JSON_BYTES = 10L * 1024L * 1024L
        private val PKG_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+$")
    }

    suspend fun inspectJsonLinksFromUri(
        uri: Uri,
        repository: AppRepository,
        syncManager: AppIndexSyncManager
    ): JsonLinksPreview = withContext(Dispatchers.IO) {
        val pfdSize = try {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: -1L
        } catch (_: Exception) {
            -1L
        }
        if (pfdSize > MAX_JSON_BYTES) {
            throw IllegalArgumentException("حجم ملف JSON يتجاوز الحد المسموح (10 MB)")
        }

        val rawBytes = context.contentResolver.openInputStream(uri)?.use { input ->
            readBounded(BufferedInputStream(input), MAX_JSON_BYTES)
        } ?: throw IllegalArgumentException("تعذر قراءة ملف JSON")

        val jsonText = rawBytes.toString(Charsets.UTF_8).trim()
        if (jsonText.isEmpty()) {
            throw IllegalArgumentException("ملف JSON فارغ")
        }

        val rawEntries = parseRawEntries(jsonText)
        if (rawEntries.isEmpty()) {
            throw IllegalArgumentException("لم يُعثر على روابط تطبيقات صالحة داخل ملف JSON")
        }

        val existingMap = repository.getAllAppsOnce().associateBy { it.packageName }
        val resolvedItems = mutableListOf<JsonLinkImportItem>()
        val seenPackages = HashSet<String>()

        for (entry in rawEntries) {
            val pkg = entry.packageName
            if (!seenPackages.add(pkg)) continue

            val existing = existingMap[pkg]
            val deviceMeta = if (existing == null) syncManager.getDeviceAppMetadata(pkg) else null
            val status = when {
                existing != null -> JsonLinkMatchStatus.MATCHED_INDEX
                deviceMeta != null -> JsonLinkMatchStatus.INSTALLED_DEVICE
                else -> JsonLinkMatchStatus.UNMATCHED_NEW
            }
            val displayName = existing?.name
                ?: deviceMeta?.name
                ?: entry.name.takeIf { it.isNotBlank() }
                ?: pkg

            resolvedItems.add(
                JsonLinkImportItem(
                    packageName = pkg,
                    displayName = displayName,
                    downloadUrl = entry.downloadUrl,
                    source = entry.source,
                    matchStatus = status,
                    existingApp = existing,
                    deviceCandidate = deviceMeta
                )
            )
        }

        if (resolvedItems.isEmpty()) {
            throw IllegalArgumentException("لم يُعثر على معرّفات حزم صالحة داخل ملف JSON")
        }

        JsonLinksPreview(
            fileName = queryFileName(uri),
            items = resolvedItems
        )
    }

    suspend fun commitJsonLinks(
        preview: JsonLinksPreview,
        addUnmatched: Boolean,
        repository: AppRepository,
        syncManager: AppIndexSyncManager
    ): Int = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val toUpsert = mutableListOf<AppEntity>()

        for (item in preview.items) {
            when (item.matchStatus) {
                JsonLinkMatchStatus.MATCHED_INDEX -> {
                    val existing = item.existingApp ?: continue
                    toUpsert.add(
                        existing.copy(
                            downloadUrl = item.downloadUrl,
                            source = item.source,
                            sourceAuto = false,
                            updatedAt = now
                        )
                    )
                }
                JsonLinkMatchStatus.INSTALLED_DEVICE -> {
                    val dev = item.deviceCandidate ?: continue
                    val cachedIcon = syncManager.ensureIconCachedForPackage(dev.packageName)
                    toUpsert.add(
                        AppEntity(
                            packageName = dev.packageName,
                            name = dev.name,
                            version = dev.version,
                            versionCode = dev.versionCode,
                            kind = dev.kind,
                            icon = dev.iconSymbol,
                            tone = dev.tone,
                            saved = true,
                            source = item.source,
                            downloadUrl = item.downloadUrl,
                            sourceAuto = false,
                            installed = true,
                            iconPath = cachedIcon,
                            imported = true,
                            updatedAt = now
                        )
                    )
                }
                JsonLinkMatchStatus.UNMATCHED_NEW -> {
                    if (!addUnmatched) continue
                    toUpsert.add(
                        AppEntity(
                            packageName = item.packageName,
                            name = item.displayName,
                            version = "1.0",
                            versionCode = 0L,
                            kind = "user",
                            icon = item.displayName.take(2).uppercase().ifEmpty { "▦" },
                            tone = "",
                            saved = true,
                            source = item.source,
                            downloadUrl = item.downloadUrl,
                            sourceAuto = false,
                            installed = false,
                            imported = true,
                            updatedAt = now
                        )
                    )
                }
            }
        }

        if (toUpsert.isNotEmpty()) {
            repository.insertApps(toUpsert)
        }
        toUpsert.size
    }

    private data class RawLinkEntry(
        val packageName: String,
        val name: String,
        val downloadUrl: String,
        val source: String
    )

    private fun parseRawEntries(jsonText: String): List<RawLinkEntry> {
        val entries = mutableListOf<RawLinkEntry>()
        if (jsonText.startsWith("[")) {
            val arr = try {
                JSONArray(jsonText)
            } catch (_: Exception) {
                throw IllegalArgumentException("صيغة مصفوفة JSON غير صالحة")
            }
            parseJsonArray(arr, entries)
        } else if (jsonText.startsWith("{")) {
            val root = try {
                JSONObject(jsonText)
            } catch (_: Exception) {
                throw IllegalArgumentException("صيغة ملف JSON غير صالحة")
            }
            val arrayKey = listOf("apps", "links", "items", "data", "entries")
                .firstOrNull { root.optJSONArray(it) != null }
            if (arrayKey != null) {
                parseJsonArray(root.getJSONArray(arrayKey), entries)
            } else {
                // Key-value map: packageName -> url OR packageName -> {url, source, name}
                val keys = root.keys()
                while (keys.hasNext()) {
                    val key = keys.next().trim()
                    if (!PKG_REGEX.matches(key)) continue
                    val value = root.opt(key)
                    when (value) {
                        is String -> {
                            val url = value.trim()
                            if (isValidHttpUrl(url)) {
                                entries.add(
                                    RawLinkEntry(
                                        packageName = key,
                                        name = "",
                                        downloadUrl = url,
                                        source = resolveSourceFromUrl(url, key)
                                    )
                                )
                            }
                        }
                        is JSONObject -> {
                            parseJsonObject(value, fallbackPkg = key)?.let { entries.add(it) }
                        }
                    }
                }
            }
        } else {
            throw IllegalArgumentException("الملف ليس بصيغة JSON صالحة")
        }
        return entries
    }

    private fun parseJsonArray(arr: JSONArray, out: MutableList<RawLinkEntry>) {
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            parseJsonObject(obj, fallbackPkg = null)?.let { out.add(it) }
        }
    }

    private fun parseJsonObject(obj: JSONObject, fallbackPkg: String?): RawLinkEntry? {
        val rawUrl = listOf("downloadUrl", "url", "link", "href", "downloadLink")
            .firstNotNullOfOrNull { k ->
                if (obj.isNull(k)) null else obj.optString(k, "").trim().takeIf { it.isNotEmpty() }
            } ?: return null

        if (!isValidHttpUrl(rawUrl)) return null

        val rawPkg = listOf("packageName", "pkg", "package", "appId", "id")
            .firstNotNullOfOrNull { k ->
                if (obj.isNull(k)) null else obj.optString(k, "").trim().takeIf { it.isNotEmpty() }
            } ?: fallbackPkg ?: extractPackageFromUrl(rawUrl)

        val pkg = rawPkg?.trim() ?: return null
        if (!PKG_REGEX.matches(pkg)) return null

        val name = listOf("name", "appName", "title", "label")
            .firstNotNullOfOrNull { k ->
                if (obj.isNull(k)) null else obj.optString(k, "").trim().takeIf { it.isNotEmpty() }
            } ?: ""

        val explicitSource = listOf("source", "store", "provider", "origin", "sourceName")
            .firstNotNullOfOrNull { k ->
                if (obj.isNull(k)) null else obj.optString(k, "").trim().takeIf { it.isNotEmpty() }
            }

        val resolvedSource = explicitSource ?: resolveSourceFromUrl(rawUrl, pkg)
        return RawLinkEntry(
            packageName = pkg,
            name = name,
            downloadUrl = rawUrl,
            source = resolvedSource
        )
    }

    private fun isValidHttpUrl(url: String): Boolean {
        return url.startsWith("http://", ignoreCase = true) ||
            url.startsWith("https://", ignoreCase = true)
    }

    private fun extractPackageFromUrl(url: String): String? {
        return try {
            val uri = Uri.parse(url)
            val host = uri.host?.lowercase() ?: return null
            when {
                host.contains("play.google.com") -> uri.getQueryParameter("id")
                host.contains("f-droid.org") -> {
                    val seg = uri.pathSegments
                    val idx = seg.indexOf("packages")
                    if (idx != -1 && seg.size > idx + 1) seg[idx + 1] else null
                }
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun resolveSourceFromUrl(url: String, pkg: String): String {
        val host = try {
            Uri.parse(url).host?.lowercase().orEmpty()
        } catch (_: Exception) {
            ""
        }
        return when {
            host.contains("play.google.com") -> "Google Play"
            host.contains("f-droid.org") || host.contains("izzysoft.de") -> "F-Droid"
            host.contains("github.com") -> "GitHub"
            host.contains("gitlab.com") -> "GitLab"
            host.contains("apkmirror.com") -> "APKMirror"
            host.contains("galaxystore") || host.contains("samsung") -> "Galaxy Store"
            host.contains("huawei") || host.contains("appgallery") -> "AppGallery"
            host.contains("amazon.") -> "Amazon Appstore"
            host.isNotBlank() -> host.removePrefix("www.")
            else -> SourceDetector.detectSource(pkg).source
        }
    }

    private fun queryFileName(uri: Uri): String {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        } catch (_: Exception) {
            null
        } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "links.json"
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
                throw SecurityException("حجم ملف JSON يتجاوز الحد الآمن")
            }
            baos.write(buf, 0, read)
        }
        return baos.toByteArray()
    }
}
