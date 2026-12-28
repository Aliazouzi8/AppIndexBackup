package com.example.worker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.R
import com.example.data.AppDatabase
import com.example.data.AppIndexSyncManager
import com.example.data.AppRepository
import com.example.data.BackupArchiveManager
import com.example.data.BackupHistoryEntity
import com.example.data.UserPreferencesRepository
import kotlinx.coroutines.flow.first
import java.io.File
import java.io.FileInputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

class AutoBackupWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return try {
            val db = AppDatabase.getDatabase(applicationContext)
            val repo = AppRepository(db.appDao())
            val prefsRepo = UserPreferencesRepository(applicationContext)
            val syncManager = AppIndexSyncManager(applicationContext)
            val archiveManager = BackupArchiveManager(applicationContext)

            syncManager.performDifferentialSync(repo)
            val allApps = repo.getAllAppsOnce()
            val prefs = prefsRepo.prefsFlow.first()

            val systemFiltered = if (prefs.exportIncludeSystem) {
                allApps
            } else {
                allApps.filter { it.kind != "system" }
            }

            val appsToExport = if (prefs.cloudBackupNewOnly) {
                systemFiltered.filter {
                    !prefs.cloudExportedSnapshot.contains("${it.packageName}:${it.versionCode}")
                }
            } else {
                systemFiltered
            }

            if (appsToExport.isEmpty()) {
                return Result.success()
            }

            val result = archiveManager.createLocalArchive(appsToExport, syncManager)

            val folderUriStr = prefs.backupFolderUri
            if (!folderUriStr.isNullOrBlank() && (prefs.autoBackupDest == "folder" || prefs.autoBackupDest == "both")) {
                copyArchiveToTreeUri(applicationContext, Uri.parse(folderUriStr), File(result.filePath))
            }

            val now = System.currentTimeMillis()
            repo.addBackupHistory(
                BackupHistoryEntity(
                    timestamp = now,
                    destination = prefs.autoBackupDest,
                    size = result.formattedSize,
                    filePath = result.filePath,
                    appCount = result.appCount
                )
            )
            prefsRepo.recordCloudExportedSnapshot(
                appsToExport.map { "${it.packageName}:${it.versionCode}" }.toSet()
            )
            prefsRepo.setLastAutoBackupTime(now)
            prefsRepo.setBackedUp(true)

            postBackupNotification(applicationContext, result.appCount, result.formattedSize)
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    companion object {
        private const val WORK_NAME = "AppIndexAutoBackupWork"
        private const val CHANNEL_ID = "backup_status_channel"

        fun copyArchiveToTreeUri(context: Context, treeUri: Uri, sourceFile: File): Boolean {
            return try {
                val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
                val dirUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
                val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                val createdUri = DocumentsContract.createDocument(
                    context.contentResolver,
                    dirUri,
                    "application/octet-stream",
                    "appindex_$stamp.lcapps"
                ) ?: return false

                context.contentResolver.openOutputStream(createdUri)?.use { out ->
                    FileInputStream(sourceFile).use { input ->
                        input.copyTo(out)
                    }
                }
                true
            } catch (_: Exception) {
                false
            }
        }

        fun schedule(context: Context, enabled: Boolean, frequency: String, timeStr: String) {
            val wm = WorkManager.getInstance(context)
            if (!enabled) {
                wm.cancelUniqueWork(WORK_NAME)
                return
            }
            val repeatHours = when (frequency) {
                "6h" -> 6L
                "12h" -> 12L
                "weekly" -> 24L * 7L
                else -> 24L
            }
            val initialDelayMinutes = computeInitialDelayMinutes(frequency, timeStr)

            val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(repeatHours, TimeUnit.HOURS)
                .setInitialDelay(initialDelayMinutes, TimeUnit.MINUTES)
                .build()

            wm.enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        fun computeNextRunEpoch(frequency: String, timeStr: String): Long {
            if (frequency == "6h" || frequency == "12h") {
                val hours = if (frequency == "6h") 6 else 12
                return System.currentTimeMillis() + hours * 3_600_000L
            }
            val parts = timeStr.split(":")
            val hour = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 3
            val minute = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
            val now = Calendar.getInstance()
            val next = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            if (!next.after(now)) {
                next.add(Calendar.DAY_OF_YEAR, if (frequency == "weekly") 7 else 1)
            }
            return next.timeInMillis
        }

        private fun computeInitialDelayMinutes(frequency: String, timeStr: String): Long {
            val nextMillis = computeNextRunEpoch(frequency, timeStr)
            val diffMin = (nextMillis - System.currentTimeMillis()) / 60_000L
            return diffMin.coerceAtLeast(15L)
        }

        fun postBackupNotification(context: Context, appCount: Int, sizeStr: String) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) return
            }
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "النسخ الاحتياطي السحابي",
                    NotificationManager.IMPORTANCE_DEFAULT
                )
                nm.createNotificationChannel(channel)
            }
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_nav_backup)
                .setContentTitle("اكتملت النسخة الاحتياطية")
                .setContentText("تم تصدير $appCount تطبيقًا ($sizeStr) في أرشيف .lcapps")
                .setAutoCancel(true)
                .build()
            nm.notify(1004, notification)
        }
    }
}
