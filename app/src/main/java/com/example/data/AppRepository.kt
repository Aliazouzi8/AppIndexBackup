package com.example.data

import kotlinx.coroutines.flow.Flow

class AppRepository(private val appDao: AppDao) {
    val allApps: Flow<List<AppEntity>> = appDao.getAllApps()
    val backupHistory: Flow<List<BackupHistoryEntity>> = appDao.getBackupHistory()
    val customSources: Flow<List<SourceEntity>> = appDao.getCustomSources()

    suspend fun getAllAppsOnce(): List<AppEntity> = appDao.getAllAppsOnce()
    suspend fun getAppByPackage(packageName: String): AppEntity? = appDao.getAppByPackage(packageName)
    suspend fun insertApp(app: AppEntity) = appDao.insertApp(app)
    suspend fun insertApps(apps: List<AppEntity>) = appDao.insertApps(apps)
    suspend fun updateApp(app: AppEntity) = appDao.updateApp(app)
    suspend fun deleteApp(packageName: String) = appDao.deleteApp(packageName)
    suspend fun addBackupHistory(history: BackupHistoryEntity) = appDao.insertBackupHistory(history)
    suspend fun insertSource(source: SourceEntity) = appDao.insertSource(source)
    suspend fun deleteSource(id: Long) = appDao.deleteSource(id)
}
