package com.example.ui

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.content.IntentSender
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.AppEntity
import com.example.data.AppIndexSyncManager
import com.example.data.AppPermissionInfo
import com.example.data.AppRepository
import com.example.data.BackupArchiveManager
import com.example.data.BackupHistoryEntity
import com.example.data.DeviceAppCandidate
import com.example.data.DriveAuthInitResult
import com.example.data.DriveBackupFile
import com.example.data.DriveUnauthorizedException
import com.example.data.GoogleDriveBackupManager
import com.example.data.ImportArchivePreview
import com.example.data.JsonLinksImportManager
import com.example.data.JsonLinksPreview
import com.example.data.PackageChangeReceiver
import com.example.data.SourceDetectionResult
import com.example.data.SourceDetector
import com.example.data.SourceEntity
import com.example.data.UserPreferencesRepository
import com.example.data.UserPrefs
import com.example.worker.AutoBackupWorker
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = getApplication<Application>()
    private val database = AppDatabase.getDatabase(appContext)
    private val repository = AppRepository(database.appDao())
    private val prefsRepo = UserPreferencesRepository(appContext)
    private val syncManager = AppIndexSyncManager(appContext)
    private val archiveManager = BackupArchiveManager(appContext)
    private val jsonLinksManager = JsonLinksImportManager(appContext)
    private val driveManager = GoogleDriveBackupManager(appContext)

    private var packageReceiver: PackageChangeReceiver? = null

    val apps: StateFlow<List<AppEntity>> = repository.allApps
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val backupHistory: StateFlow<List<BackupHistoryEntity>> = repository.backupHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val customSources: StateFlow<List<SourceEntity>> = repository.customSources
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val prefs: StateFlow<UserPrefs> = prefsRepo.prefsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserPrefs())

    val detectionRules = SourceDetector.rules

    private val _deviceCandidates = MutableStateFlow<List<DeviceAppCandidate>>(emptyList())
    val deviceCandidates: StateFlow<List<DeviceAppCandidate>> = _deviceCandidates.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _filterTab = MutableStateFlow("all")
    val filterTab: StateFlow<String> = _filterTab.asStateFlow()

    private val _selectMode = MutableStateFlow(false)
    val selectMode: StateFlow<Boolean> = _selectMode.asStateFlow()

    private val _selectedPackages = MutableStateFlow<Set<String>>(emptySet())
    val selectedPackages: StateFlow<Set<String>> = _selectedPackages.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _isShowingSkeleton = MutableStateFlow(false)
    val isShowingSkeleton: StateFlow<Boolean> = _isShowingSkeleton.asStateFlow()

    private val _isBackupRunning = MutableStateFlow(false)
    val isBackupRunning: StateFlow<Boolean> = _isBackupRunning.asStateFlow()

    private val _backupStepIndex = MutableStateFlow(-1)
    val backupStepIndex: StateFlow<Int> = _backupStepIndex.asStateFlow()

    private val _backupProgress = MutableStateFlow(0f)
    val backupProgress: StateFlow<Float> = _backupProgress.asStateFlow()

    private val _isUploadingSync = MutableStateFlow(false)
    val isUploadingSync: StateFlow<Boolean> = _isUploadingSync.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _selectedAppPkg = MutableStateFlow<String?>(null)
    val selectedAppPkg: StateFlow<String?> = _selectedAppPkg.asStateFlow()

    private val _editingAppPkg = MutableStateFlow<String?>(null)
    val editingAppPkg: StateFlow<String?> = _editingAppPkg.asStateFlow()

    private val _linkEditPkg = MutableStateFlow<String?>(null)
    val linkEditPkg: StateFlow<String?> = _linkEditPkg.asStateFlow()

    private val _showAddAppSheet = MutableStateFlow(false)
    val showAddAppSheet: StateFlow<Boolean> = _showAddAppSheet.asStateFlow()

    private val _showSourceSheet = MutableStateFlow(false)
    val showSourceSheet: StateFlow<Boolean> = _showSourceSheet.asStateFlow()

    private val _showPreviewSheet = MutableStateFlow(false)
    val showPreviewSheet: StateFlow<Boolean> = _showPreviewSheet.asStateFlow()

    private val _showTransferSheet = MutableStateFlow(false)
    val showTransferSheet: StateFlow<Boolean> = _showTransferSheet.asStateFlow()

    private val _transferSheetTab = MutableStateFlow("export")
    val transferSheetTab: StateFlow<String> = _transferSheetTab.asStateFlow()

    private val _pendingImportPreview = MutableStateFlow<ImportArchivePreview?>(null)
    val pendingImportPreview: StateFlow<ImportArchivePreview?> = _pendingImportPreview.asStateFlow()

    private val _pendingJsonLinksPreview = MutableStateFlow<JsonLinksPreview?>(null)
    val pendingJsonLinksPreview: StateFlow<JsonLinksPreview?> = _pendingJsonLinksPreview.asStateFlow()

    private val _jsonAddUnmatched = MutableStateFlow(true)
    val jsonAddUnmatched: StateFlow<Boolean> = _jsonAddUnmatched.asStateFlow()

    private val _lastExportedApps = MutableStateFlow<List<AppEntity>>(emptyList())
    val lastExportedApps: StateFlow<List<AppEntity>> = _lastExportedApps.asStateFlow()

    private val _lastExportSummary = MutableStateFlow<String?>(null)
    val lastExportSummary: StateFlow<String?> = _lastExportSummary.asStateFlow()

    private val _driveBackups = MutableStateFlow<List<DriveBackupFile>>(emptyList())
    val driveBackups: StateFlow<List<DriveBackupFile>> = _driveBackups.asStateFlow()

    private val _isDriveBusy = MutableStateFlow(false)
    val isDriveBusy: StateFlow<Boolean> = _isDriveBusy.asStateFlow()

    private val _driveAuthIntentSender = MutableStateFlow<IntentSender?>(null)
    val driveAuthIntentSender: StateFlow<IntentSender?> = _driveAuthIntentSender.asStateFlow()

    init {
        refreshDeviceIndex(silent = true)
        packageReceiver = PackageChangeReceiver.register(appContext) { pkg ->
            viewModelScope.launch {
                syncManager.syncSinglePackage(pkg, repository)
                _deviceCandidates.value = syncManager.getInstalledCandidates()
                prefsRepo.setLastSyncTime(System.currentTimeMillis())
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        packageReceiver?.let {
            try {
                appContext.unregisterReceiver(it)
            } catch (_: Exception) {
            }
        }
    }

    fun refreshDeviceIndex(silent: Boolean = false) {
        if (_isSyncing.value) return
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                val res = syncManager.performDifferentialSync(repository)
                _deviceCandidates.value = syncManager.getInstalledCandidates()
                prefsRepo.setLastSyncTime(System.currentTimeMillis())
                if (!silent) {
                    val totalChanges = res.added + res.updated + res.removed
                    showToast(
                        if (totalChanges > 0) "تمت المزامنة: +${res.added} جديد، ${res.updated} محدّث"
                        else "الفهرس محدّث بالفعل"
                    )
                }
            } catch (_: Exception) {
                if (!silent) showToast("تعذر فحص تطبيقات الجهاز")
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun triggerSkeletonBriefly() {
        viewModelScope.launch {
            _isShowingSkeleton.value = true
            delay(280)
            _isShowingSkeleton.value = false
        }
    }

    fun detectSource(pkg: String): SourceDetectionResult = SourceDetector.detectSource(pkg)

    fun getDeviceAppMetadata(pkg: String): DeviceAppCandidate? = syncManager.getDeviceAppMetadata(pkg)

    fun getAppPermissions(pkg: String): List<AppPermissionInfo> = syncManager.getAppPermissions(pkg)

    fun buildPreviewJson(targetApps: List<AppEntity> = apps.value): String {
        return archiveManager.buildPreviewJson(targetApps)
    }

    fun setSearchQuery(q: String) { _searchQuery.value = q }
    fun setFilterTab(f: String) { _filterTab.value = f }

    fun toggleShowSystem() {
        viewModelScope.launch {
            val next = !prefs.value.showSystem
            prefsRepo.setShowSystem(next)
            showToast(if (next) "تم إظهار تطبيقات النظام" else "تم إخفاء تطبيقات النظام")
        }
    }

    fun setSortBy(s: String) {
        viewModelScope.launch {
            prefsRepo.setSortBy(s)
            triggerSkeletonBriefly()
        }
    }

    fun toggleSelectMode() {
        val next = !_selectMode.value
        _selectMode.value = next
        _selectedPackages.value = emptySet()
        if (next) showToast("وضع التحديد — اضغط على التطبيقات لتحديدها")
    }

    fun toggleSelectPackage(pkg: String) {
        val current = _selectedPackages.value.toMutableSet()
        if (current.contains(pkg)) current.remove(pkg) else current.add(pkg)
        _selectedPackages.value = current
    }

    fun clearSelection() {
        _selectMode.value = false
        _selectedPackages.value = emptySet()
    }

    fun showToast(msg: String) {
        _toastMessage.value = msg
        viewModelScope.launch {
            delay(2200)
            if (_toastMessage.value == msg) _toastMessage.value = null
        }
    }

    fun setSelectedAppPkg(pkg: String?) { _selectedAppPkg.value = pkg }
    fun setEditingAppPkg(pkg: String?) { _editingAppPkg.value = pkg }
    fun setLinkEditPkg(pkg: String?) { _linkEditPkg.value = pkg }
    fun setShowAddAppSheet(show: Boolean) {
        _showAddAppSheet.value = show
        if (show) {
            viewModelScope.launch {
                _deviceCandidates.value = syncManager.getInstalledCandidates()
            }
        }
    }
    fun setShowSourceSheet(show: Boolean) { _showSourceSheet.value = show }
    fun setShowPreviewSheet(show: Boolean) { _showPreviewSheet.value = show }

    fun openTransferSheet(tab: String = "export") {
        _transferSheetTab.value = tab
        _showTransferSheet.value = true
    }

    fun setTransferSheetTab(tab: String) {
        _transferSheetTab.value = tab
    }

    fun closeTransferSheet() {
        _showTransferSheet.value = false
    }

    fun toggleExportIncludeSystem() {
        viewModelScope.launch {
            val next = !prefs.value.exportIncludeSystem
            prefsRepo.setExportIncludeSystem(next)
            showToast(
                if (next) "تم حفظ تفعيل تصدير تطبيقات النظام"
                else "تم حفظ استبعاد تطبيقات النظام عند التصدير"
            )
        }
    }

    fun toggleImportIncludeSystem() {
        viewModelScope.launch {
            val next = !prefs.value.importIncludeSystem
            prefsRepo.setImportIncludeSystem(next)
            showToast(
                if (next) "تم حفظ السماح باستيراد تطبيقات النظام"
                else "تم حفظ استبعاد تطبيقات النظام عند الاستيراد"
            )
        }
    }

    fun toggleCloudBackupNewOnly() {
        viewModelScope.launch {
            val next = !prefs.value.cloudBackupNewOnly
            prefsRepo.setCloudBackupNewOnly(next)
            showToast(
                if (next) "تم تفعيل التعرّف على التطبيقات الجديدة فقط"
                else "سيتم شمل جميع التطبيقات في النسخ السحابي"
            )
        }
    }

    fun getExportCandidates(): List<AppEntity> {
        val currentPrefs = prefs.value
        val base = if (currentPrefs.exportIncludeSystem) apps.value else apps.value.filter { it.kind != "system" }
        return if (currentPrefs.cloudBackupNewOnly) {
            base.filter { !currentPrefs.cloudExportedSnapshot.contains("${it.packageName}:${it.versionCode}") }
        } else {
            base
        }
    }

    fun getNewAppsPendingCount(): Int {
        val currentPrefs = prefs.value
        val base = if (currentPrefs.exportIncludeSystem) apps.value else apps.value.filter { it.kind != "system" }
        return base.count { !currentPrefs.cloudExportedSnapshot.contains("${it.packageName}:${it.versionCode}") }
    }

    fun toggleAppSaved(pkg: String) {
        viewModelScope.launch {
            apps.value.find { it.packageName == pkg }?.let { app ->
                val updated = app.copy(saved = !app.saved, updatedAt = System.currentTimeMillis())
                repository.updateApp(updated)
                showToast(if (updated.saved) "أُضيف إلى المحفوظة" else "أُزيل من المحفوظة")
            }
        }
    }

    fun deleteApp(pkg: String) {
        viewModelScope.launch {
            repository.deleteApp(pkg)
            _selectedAppPkg.value = null
            _editingAppPkg.value = null
            showToast("تم حذف التطبيق")
        }
    }

    fun addApp(
        name: String,
        pkg: String,
        version: String,
        kind: String,
        icon: String,
        tone: String,
        source: String,
        downloadUrl: String?,
        sourceAuto: Boolean
    ) {
        viewModelScope.launch {
            if (apps.value.any { it.packageName == pkg }) {
                showToast("معرّف الحزمة مستخدم بالفعل")
                return@launch
            }
            val deviceMeta = syncManager.getDeviceAppMetadata(pkg)
            val cachedIcon = if (deviceMeta != null) syncManager.ensureIconCachedForPackage(pkg) else null
            val newApp = AppEntity(
                packageName = pkg,
                name = name,
                version = version,
                versionCode = deviceMeta?.versionCode ?: 0L,
                kind = kind,
                icon = icon.ifEmpty { "▦" },
                tone = tone,
                saved = false,
                source = source,
                downloadUrl = downloadUrl,
                sourceAuto = sourceAuto,
                installed = deviceMeta != null,
                iconPath = cachedIcon,
                updatedAt = System.currentTimeMillis()
            )
            repository.insertApp(newApp)
            setShowAddAppSheet(false)
            showToast("تمت إضافة $name")
        }
    }

    fun updateApp(
        oldPkg: String,
        newPkg: String,
        name: String,
        version: String,
        kind: String,
        icon: String,
        tone: String
    ) {
        viewModelScope.launch {
            val existing = apps.value.find { it.packageName == oldPkg } ?: return@launch
            if (newPkg != oldPkg && apps.value.any { it.packageName == newPkg }) {
                showToast("معرّف الحزمة مستخدم بالفعل")
                return@launch
            }
            val updated = existing.copy(
                packageName = newPkg,
                name = name,
                version = version,
                kind = kind,
                icon = icon.ifEmpty { "▦" },
                tone = tone,
                updatedAt = System.currentTimeMillis()
            )
            if (newPkg != oldPkg) {
                repository.deleteApp(oldPkg)
                repository.insertApp(updated)
            } else {
                repository.updateApp(updated)
            }
            setEditingAppPkg(null)
            showToast("تم تعديل التطبيق")
        }
    }

    fun updateAppDownloadUrl(pkg: String, url: String, source: String) {
        viewModelScope.launch {
            apps.value.find { it.packageName == pkg }?.let { app ->
                val updated = app.copy(
                    downloadUrl = url.ifEmpty { null },
                    source = source.ifEmpty { app.source },
                    sourceAuto = false,
                    updatedAt = System.currentTimeMillis()
                )
                repository.updateApp(updated)
                setLinkEditPkg(null)
                showToast("تم حفظ رابط التحميل")
            }
        }
    }

    fun clearAppDownloadUrl(pkg: String) {
        viewModelScope.launch {
            apps.value.find { it.packageName == pkg }?.let { app ->
                val updated = app.copy(downloadUrl = null, sourceAuto = false, updatedAt = System.currentTimeMillis())
                repository.updateApp(updated)
                setLinkEditPkg(null)
                showToast("تم مسح رابط التحميل")
            }
        }
    }

    fun autoDetectAppUrl(pkg: String) {
        viewModelScope.launch {
            apps.value.find { it.packageName == pkg }?.let { app ->
                val detected = detectSource(pkg)
                if (detected.url == null) {
                    showToast("هذا التطبيق لا يحتوي على رابط متجر")
                    return@launch
                }
                val updated = app.copy(
                    downloadUrl = detected.url,
                    source = detected.source,
                    sourceAuto = true,
                    updatedAt = System.currentTimeMillis()
                )
                repository.updateApp(updated)
                showToast("اكتُشف الرابط من ${detected.source}")
            }
        }
    }

    fun scanAllSources() {
        viewModelScope.launch {
            var count = 0
            val updates = mutableListOf<AppEntity>()
            apps.value.forEach { app ->
                if (app.kind != "system") {
                    val detected = detectSource(app.packageName)
                    if (detected.url != null) {
                        updates.add(app.copy(downloadUrl = detected.url, source = detected.source, sourceAuto = true))
                        count++
                    }
                }
            }
            if (updates.isNotEmpty()) {
                repository.insertApps(updates)
            }
            showToast("تم اكتشاف $count رابط تلقائيًا")
        }
    }

    fun addCustomSource(name: String, url: String, type: String) {
        viewModelScope.launch {
            repository.insertSource(SourceEntity(name = name, url = url, type = type, enabled = true))
            setShowSourceSheet(false)
            showToast("تمت إضافة المصدر")
        }
    }

    fun deleteCustomSource(id: Long) {
        viewModelScope.launch {
            repository.deleteSource(id)
            showToast("تم حذف المصدر")
        }
    }

    fun bulkSave() {
        viewModelScope.launch {
            val selectedSet = _selectedPackages.value
            val count = selectedSet.size
            val updates = apps.value.filter { selectedSet.contains(it.packageName) }.map { it.copy(saved = true) }
            if (updates.isNotEmpty()) repository.insertApps(updates)
            clearSelection()
            showToast("تم حفظ $count تطبيق")
        }
    }

    fun bulkBackup() {
        val selectedSet = _selectedPackages.value
        val subset = apps.value.filter { selectedSet.contains(it.packageName) }
        if (subset.isEmpty()) return
        clearSelection()
        runRealBackup(targetApps = subset, isAuto = false)
    }

    fun bulkDelete() {
        viewModelScope.launch {
            val selectedSet = _selectedPackages.value
            val count = selectedSet.size
            selectedSet.forEach { pkg -> repository.deleteApp(pkg) }
            clearSelection()
            showToast("تم حذف $count تطبيق")
        }
    }

    fun toggleAutoBackup() {
        viewModelScope.launch {
            val next = !prefs.value.autoBackupEnabled
            prefsRepo.setAutoBackupEnabled(next)
            AutoBackupWorker.schedule(appContext, next, prefs.value.autoBackupFreq, prefs.value.autoBackupTime)
            showToast(if (next) "تم تفعيل النسخ الاحتياطي السحابي" else "تم إيقاف النسخ التلقائي")
        }
    }

    fun setAutoBackupDest(dest: String) {
        viewModelScope.launch {
            prefsRepo.setAutoBackupDest(dest)
        }
    }

    fun setAutoBackupFreq(freq: String) {
        viewModelScope.launch {
            prefsRepo.setAutoBackupFreq(freq)
            if (prefs.value.autoBackupEnabled) {
                AutoBackupWorker.schedule(appContext, true, freq, prefs.value.autoBackupTime)
            }
        }
    }

    fun setAutoBackupTime(timeStr: String) {
        viewModelScope.launch {
            prefsRepo.setAutoBackupTime(timeStr)
            if (prefs.value.autoBackupEnabled) {
                AutoBackupWorker.schedule(appContext, true, prefs.value.autoBackupFreq, timeStr)
            }
        }
    }

    fun setBackupFolderUri(uri: Uri?) {
        viewModelScope.launch {
            if (uri != null) {
                try {
                    appContext.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    )
                } catch (_: Exception) {
                }
                prefsRepo.setBackupFolderUri(uri.toString())
                showToast("تم اختيار مجلد السحابة / النسخ الاحتياطي")
            }
        }
    }

    fun runRealBackup(targetApps: List<AppEntity>? = null, isAuto: Boolean = false) {
        if (_isBackupRunning.value) return
        viewModelScope.launch {
            _isBackupRunning.value = true
            _backupStepIndex.value = 0
            _backupProgress.value = 0.25f

            try {
                // Step 1: Collect index data (preserves all persistent prefs)
                syncManager.performDifferentialSync(repository)
                val baseList = targetApps ?: repository.getAllAppsOnce()
                val currentPrefs = prefs.value
                val systemFiltered = if (targetApps != null) {
                    baseList
                } else if (currentPrefs.exportIncludeSystem) {
                    baseList
                } else {
                    baseList.filter { it.kind != "system" }
                }
                val listToBackup = if (targetApps == null && currentPrefs.cloudBackupNewOnly) {
                    systemFiltered.filter {
                        !currentPrefs.cloudExportedSnapshot.contains("${it.packageName}:${it.versionCode}")
                    }
                } else {
                    systemFiltered
                }

                if (listToBackup.isEmpty()) {
                    showToast("لا توجد تطبيقات جديدة للتصدير منذ آخر نسخة")
                    return@launch
                }
                delay(250)

                // Step 2: Compress archive (.lcapps ZIP + PNG icons, zero APKs)
                _backupStepIndex.value = 1
                _backupProgress.value = 0.50f
                val writeResult = archiveManager.createLocalArchive(listToBackup, syncManager)
                delay(280)

                // Step 3: Save to selected destination / SAF cloud folder / Google Drive
                _backupStepIndex.value = 2
                _backupProgress.value = 0.75f
                val dest = currentPrefs.autoBackupDest
                val folderUriStr = currentPrefs.backupFolderUri
                if (!folderUriStr.isNullOrBlank() && (dest == "folder" || dest == "both")) {
                    AutoBackupWorker.copyArchiveToTreeUri(appContext, Uri.parse(folderUriStr), File(writeResult.filePath))
                }
                var driveUploaded = false
                if (dest == "drive" || dest == "both") {
                    _isUploadingSync.value = true
                    if (currentPrefs.driveConnected) {
                        try {
                            val token = driveManager.getSilentAccessToken()
                            if (token != null) {
                                val folderId = driveManager.ensureBackupFolderId(token, currentPrefs.driveFolderId)
                                if (folderId != currentPrefs.driveFolderId) {
                                    prefsRepo.setDriveFolderId(folderId)
                                }
                                driveManager.uploadBackupFile(token, folderId, File(writeResult.filePath))
                                prefsRepo.setLastDriveSyncTime(System.currentTimeMillis())
                                _driveBackups.value = driveManager.listBackupFiles(token, folderId)
                                driveUploaded = true
                            }
                        } catch (_: Exception) {
                            // Preserve local archive even if cloud upload needs re-authorization
                        }
                    }
                    _isUploadingSync.value = false
                }

                // Step 4: Verify archive integrity & record snapshot
                _backupStepIndex.value = 3
                _backupProgress.value = 1.0f
                val outFile = File(writeResult.filePath)
                if (!outFile.exists() || outFile.length() == 0L) {
                    throw IllegalStateException("تعذر التحقق من سلامة ملف النسخة")
                }
                delay(200)

                val now = System.currentTimeMillis()
                repository.addBackupHistory(
                    BackupHistoryEntity(
                        timestamp = now,
                        destination = dest,
                        size = writeResult.formattedSize,
                        filePath = writeResult.filePath,
                        appCount = writeResult.appCount
                    )
                )
                prefsRepo.recordCloudExportedSnapshot(
                    listToBackup.map { "${it.packageName}:${it.versionCode}" }.toSet()
                )
                prefsRepo.setBackedUp(true)
                if (isAuto) {
                    prefsRepo.setLastAutoBackupTime(now)
                }
                _lastExportedApps.value = listToBackup
                _lastExportSummary.value = "${writeResult.appCount} تطبيق · ${writeResult.formattedSize}"
                AutoBackupWorker.postBackupNotification(appContext, writeResult.appCount, writeResult.formattedSize)
                val statusNote = when {
                    (dest == "drive" || dest == "both") && driveUploaded -> "ورُفعت إلى Google Drive"
                    (dest == "drive" || dest == "both") && !currentPrefs.driveConnected -> "(اربط حساب Drive للرفع السحابي)"
                    else -> "بنجاح"
                }
                showToast("تم تصدير ${writeResult.appCount} تطبيق (${writeResult.formattedSize}) $statusNote")
            } catch (e: Exception) {
                _isUploadingSync.value = false
                showToast(e.message ?: "فشل إنشاء النسخة الاحتياطية")
            } finally {
                _backupStepIndex.value = -1
                _isBackupRunning.value = false
            }
        }
    }

    fun exportToSafUri(uri: Uri) {
        viewModelScope.launch {
            try {
                _isUploadingSync.value = true
                val toExport = getExportCandidates()
                if (toExport.isEmpty()) {
                    showToast("لا توجد تطبيقات جديدة أو متاحة للتصدير")
                    return@launch
                }
                val bytes = archiveManager.exportArchiveToUri(uri, toExport, syncManager)
                val formattedSize = archiveManager.formatSize(bytes)
                prefsRepo.recordCloudExportedSnapshot(
                    toExport.map { "${it.packageName}:${it.versionCode}" }.toSet()
                )
                prefsRepo.setBackedUp(true)
                _lastExportedApps.value = toExport
                _lastExportSummary.value = "${toExport.size} تطبيق · $formattedSize"
                _transferSheetTab.value = "export"
                _showTransferSheet.value = true
                showToast("تم تصدير ${toExport.size} تطبيق (.lcapps · $formattedSize)")
            } catch (e: Exception) {
                showToast(e.message ?: "تعذر تصدير النسخة")
            } finally {
                _isUploadingSync.value = false
            }
        }
    }

    fun inspectImportFromSafUri(uri: Uri) {
        viewModelScope.launch {
            try {
                _isUploadingSync.value = true
                val preview = archiveManager.inspectArchiveFromUri(uri, repository, syncManager)
                _pendingImportPreview.value = preview
                _transferSheetTab.value = "import"
                _showTransferSheet.value = true
            } catch (e: Exception) {
                showToast(e.message ?: "ملف النسخة غير صالح أو تالف")
            } finally {
                _isUploadingSync.value = false
            }
        }
    }

    fun confirmPendingImport() {
        val preview = _pendingImportPreview.value ?: return
        viewModelScope.launch {
            try {
                val res = archiveManager.commitImportedApps(preview, prefs.value.importIncludeSystem, repository)
                prefsRepo.setLastSyncTime(System.currentTimeMillis())
                _pendingImportPreview.value = null
                _transferSheetTab.value = "import"
                showToast("تم استيراد ${res.importedCount} تطبيق و${res.iconsRestored} أيقونة")
            } catch (e: Exception) {
                showToast(e.message ?: "تعذر إتمام الاستيراد")
            }
        }
    }

    fun cancelPendingImport() {
        _pendingImportPreview.value = null
    }

    fun inspectJsonLinksFromSafUri(uri: Uri) {
        viewModelScope.launch {
            try {
                _isUploadingSync.value = true
                val preview = jsonLinksManager.inspectJsonLinksFromUri(uri, repository, syncManager)
                _pendingJsonLinksPreview.value = preview
                _transferSheetTab.value = "links"
                _showTransferSheet.value = true
            } catch (e: Exception) {
                showToast(e.message ?: "تعذر قراءة روابط JSON")
            } finally {
                _isUploadingSync.value = false
            }
        }
    }

    fun setJsonAddUnmatched(add: Boolean) {
        _jsonAddUnmatched.value = add
    }

    fun confirmJsonLinksImport() {
        val preview = _pendingJsonLinksPreview.value ?: return
        viewModelScope.launch {
            try {
                val count = jsonLinksManager.commitJsonLinks(preview, _jsonAddUnmatched.value, repository, syncManager)
                _pendingJsonLinksPreview.value = null
                showToast("تم ربط واستيراد $count رابط تطبيق بنجاح")
            } catch (e: Exception) {
                showToast(e.message ?: "تعذر حفظ روابط JSON")
            }
        }
    }

    fun cancelJsonLinksImport() {
        _pendingJsonLinksPreview.value = null
    }

    fun startDriveConnect(activity: Activity) {
        if (_isDriveBusy.value) return
        viewModelScope.launch {
            _isDriveBusy.value = true
            try {
                when (val auth = driveManager.requestAuthorization(activity)) {
                    is DriveAuthInitResult.NeedsConsent -> {
                        _driveAuthIntentSender.value = auth.intentSender
                    }
                    is DriveAuthInitResult.Authorized -> {
                        completeDriveLinkWithToken(auth.accessToken)
                    }
                }
            } catch (e: Exception) {
                showToast(e.message ?: "تعذر الاتصال بخدمة Google Drive")
            } finally {
                _isDriveBusy.value = false
            }
        }
    }

    fun clearDriveAuthIntentSender() {
        _driveAuthIntentSender.value = null
    }

    fun onDriveConsentResult(data: Intent?) {
        _driveAuthIntentSender.value = null
        viewModelScope.launch {
            _isDriveBusy.value = true
            try {
                val token = driveManager.extractTokenFromConsentResult(data)
                if (token == null) {
                    showToast("تم إلغاء ربط حساب Google Drive")
                    return@launch
                }
                completeDriveLinkWithToken(token)
            } catch (e: Exception) {
                showToast(e.message ?: "فشل تفويض حساب Google Drive")
            } finally {
                _isDriveBusy.value = false
            }
        }
    }

    private suspend fun completeDriveLinkWithToken(accessToken: String) {
        val profile = driveManager.fetchUserInfo(accessToken)
        val folderId = driveManager.ensureBackupFolderId(accessToken, prefs.value.driveFolderId)
        prefsRepo.setDriveAccount(
            email = profile.email,
            name = profile.name,
            folderId = folderId
        )
        if (prefs.value.autoBackupDest == "folder") {
            prefsRepo.setAutoBackupDest("both")
        }
        _driveBackups.value = driveManager.listBackupFiles(accessToken, folderId)
        showToast("تم ربط Google Drive (${profile.email})")
    }

    fun disconnectGoogleDrive() {
        viewModelScope.launch {
            _driveBackups.value = emptyList()
            prefsRepo.clearDriveConnection()
            if (prefs.value.autoBackupDest == "drive") {
                prefsRepo.setAutoBackupDest("folder")
            }
            showToast("تم فك ربط حساب Google Drive")
        }
    }

    fun refreshDriveBackups() {
        if (_isDriveBusy.value || !prefs.value.driveConnected) return
        viewModelScope.launch {
            _isDriveBusy.value = true
            try {
                val token = driveManager.getSilentAccessToken()
                    ?: throw DriveUnauthorizedException()
                val folderId = driveManager.ensureBackupFolderId(token, prefs.value.driveFolderId)
                if (folderId != prefs.value.driveFolderId) {
                    prefsRepo.setDriveFolderId(folderId)
                }
                _driveBackups.value = driveManager.listBackupFiles(token, folderId)
            } catch (e: Exception) {
                showToast(e.message ?: "تعذر تحديث قائمة نسخ Google Drive")
            } finally {
                _isDriveBusy.value = false
            }
        }
    }

    fun restoreFromDriveBackup(driveFile: DriveBackupFile) {
        if (_isDriveBusy.value) return
        viewModelScope.launch {
            _isDriveBusy.value = true
            _isUploadingSync.value = true
            try {
                val token = driveManager.getSilentAccessToken()
                    ?: throw DriveUnauthorizedException()
                val localFile = driveManager.downloadBackupFile(token, driveFile.id, driveFile.name)
                val preview = archiveManager.inspectArchiveFromUri(Uri.fromFile(localFile), repository, syncManager)
                _pendingImportPreview.value = preview
                _transferSheetTab.value = "import"
                _showTransferSheet.value = true
            } catch (e: Exception) {
                showToast(e.message ?: "تعذر تنزيل النسخة من Google Drive")
            } finally {
                _isDriveBusy.value = false
                _isUploadingSync.value = false
            }
        }
    }
}
