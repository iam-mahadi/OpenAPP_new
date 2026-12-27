package com.studio.shizutools.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "app_entities",
    indices = [Index(value = ["isPinned", "appName"])]
)
data class AppEntity(
    @PrimaryKey val packageName: String,
    val appName: String,
    val isFrozen: Boolean = false,
    val isPinned: Boolean = false,
    val isSystemApp: Boolean = false,
    val versionName: String = "1.0",
    val lastUpdated: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "pinned_apps",
    indices = [Index(value = ["displayOrder"])]
)
data class PinnedAppEntity(
    @PrimaryKey val packageName: String,
    val pinnedAt: Long = System.currentTimeMillis(),
    val displayOrder: Int = 0
)

@Entity(
    tableName = "freeze_history",
    indices = [
        Index(value = ["timestamp"]),
        Index(value = ["action"])
    ]
)
data class FreezeHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val packageName: String,
    val appName: String,
    val action: String, // "FREEZE", "UNFREEZE", "TEMP_LAUNCH", "AUTO_FREEZE"
    val timestamp: Long = System.currentTimeMillis()
)
