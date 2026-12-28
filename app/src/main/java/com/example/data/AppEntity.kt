package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "apps")
data class AppEntity(
    @PrimaryKey val packageName: String,
    val name: String,
    val version: String,
    val versionCode: Long = 0L,
    val kind: String, // "user" or "system"
    val icon: String,
    val tone: String, // "", "blue", "orange"
    val saved: Boolean,
    val source: String,
    val downloadUrl: String?,
    val sourceAuto: Boolean,
    val installed: Boolean = true,
    val lastDeviceUpdateTime: Long = 0L,
    val iconPath: String? = null,
    val imported: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)
