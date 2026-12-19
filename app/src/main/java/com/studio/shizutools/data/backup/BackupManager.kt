package com.studio.shizutools.data.backup

import android.content.Context
import android.util.Log
import com.studio.shizutools.data.db.AppDatabase
import com.studio.shizutools.data.db.FreezeHistoryEntity
import com.studio.shizutools.data.db.PinnedAppEntity
import com.studio.shizutools.data.preferences.UserPreferencesRepository
import com.studio.shizutools.data.preferences.UserSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object BackupManager {

    private const val BACKUP_FILE_NAME = "openapp_backup_snapshot.json"
    private const val TAG = "BackupManager"

    data class BackupSummary(
        val timestamp: Long,
        val pinnedCount: Int,
        val historyCount: Int,
        val timeoutMinutes: Int,
        val themeMode: String,
        val floatingPreset: String = "DYNAMIC_MONET"
    )

    data class DryRunRestorePreview(
        val isValid: Boolean,
        val timestamp: Long,
        val pinnedAppsCount: Int,
        val pinnedPackageNames: List<String>,
        val historyCount: Int,
        val timeoutMinutes: Int,
        val themeMode: String,
        val floatingPreset: String,
        val floatingMaxHeightDp: Int,
        val error: String? = null
    )

    /**
     * Creates and saves a snapshot backup to private internal storage.
     */
    suspend fun createSnapshotBackup(context: Context): Result<BackupSummary> = withContext(Dispatchers.IO) {
        try {
            val db = AppDatabase.getInstance(context.applicationContext)
            val prefRepo = UserPreferencesRepository(context.applicationContext)
            val settings = prefRepo.userSettingsFlow.first()
            val pinnedList = db.pinnedAppDao().getAllPinnedApps().first()
            val historyList = db.freezeHistoryDao().getRecentHistory().first()

            val json = JSONObject().apply {
                put("version", 2)
                put("timestamp", System.currentTimeMillis())

                // User settings
                val settingsJson = JSONObject().apply {
                    put("timeoutMinutes", settings.timeoutMinutes)
                    put("autoDisableOnRecentClear", settings.autoDisableOnRecentClear)
                    put("showPersistentNotification", settings.showPersistentNotification)
                    put("themeMode", settings.themeMode)
                    put("optimizationProfile", settings.optimizationProfile)
                    val adbArray = JSONArray()
                    settings.customAdbCommands.forEach { adbArray.put(it) }
                    put("customAdbCommands", adbArray)

                    // Floating window customization
                    put("floatingThemePreset", settings.floatingThemePreset)
                    put("floatingUseDynamicWallpaperColor", settings.floatingUseDynamicWallpaperColor)
                    put("floatingCustomBgColor", settings.floatingCustomBgColor)
                    put("floatingBgOpacity", settings.floatingBgOpacity.toDouble())
                    put("floatingScrimDim", settings.floatingScrimDim.toDouble())
                    put("floatingWindowWidthDp", settings.floatingWindowWidthDp)
                    put("floatingMaxHeightDp", settings.floatingMaxHeightDp)
                    put("floatingIconScaleDp", settings.floatingIconScaleDp)
                    put("floatingGridColumns", settings.floatingGridColumns)
                    put("floatingHeaderTitle", settings.floatingHeaderTitle)
                    put("floatingShowSubtitle", settings.floatingShowSubtitle)
                    put("floatingSubtitleText", settings.floatingSubtitleText)
                    put("floatingHeaderLayout", settings.floatingHeaderLayout)
                    put("floatingCardPaddingDp", settings.floatingCardPaddingDp)
                }
                put("settings", settingsJson)

                // Pinned apps
                val pinnedArray = JSONArray()
                pinnedList.forEach { pinned ->
                    val item = JSONObject().apply {
                        put("packageName", pinned.packageName)
                        put("pinnedAt", pinned.pinnedAt)
                        put("displayOrder", pinned.displayOrder)
                    }
                    pinnedArray.put(item)
                }
                put("pinnedApps", pinnedArray)

                // History
                val historyArray = JSONArray()
                historyList.forEach { hist ->
                    val item = JSONObject().apply {
                        put("packageName", hist.packageName)
                        put("appName", hist.appName)
                        put("timestamp", hist.timestamp)
                        put("action", hist.action)
                    }
                    historyArray.put(item)
                }
                put("freezeHistory", historyArray)
            }

            val file = File(context.filesDir, BACKUP_FILE_NAME)
            file.writeText(json.toString(2))

            val summary = BackupSummary(
                timestamp = json.getLong("timestamp"),
                pinnedCount = pinnedList.size,
                historyCount = historyList.size,
                timeoutMinutes = settings.timeoutMinutes,
                themeMode = settings.themeMode,
                floatingPreset = settings.floatingThemePreset
            )
            Result.success(summary)
        } catch (e: Exception) {
            Log.e(TAG, "Error creating snapshot backup", e)
            Result.failure(e)
        }
    }

    /**
     * Checks if a snapshot backup exists and returns its summary.
     */
    suspend fun getLatestSnapshotSummary(context: Context): BackupSummary? = withContext(Dispatchers.IO) {
        try {
            val file = File(context.filesDir, BACKUP_FILE_NAME)
            if (!file.exists()) return@withContext null

            val json = JSONObject(file.readText())
            val settingsJson = json.optJSONObject("settings")
            val pinnedArray = json.optJSONArray("pinnedApps")
            val historyArray = json.optJSONArray("freezeHistory")

            BackupSummary(
                timestamp = json.optLong("timestamp", file.lastModified()),
                pinnedCount = pinnedArray?.length() ?: 0,
                historyCount = historyArray?.length() ?: 0,
                timeoutMinutes = settingsJson?.optInt("timeoutMinutes", 5) ?: 5,
                themeMode = settingsJson?.optString("themeMode", "SYSTEM") ?: "SYSTEM",
                floatingPreset = settingsJson?.optString("floatingThemePreset", "DYNAMIC_MONET") ?: "DYNAMIC_MONET"
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error reading snapshot summary", e)
            null
        }
    }

    /**
     * Inspects a backup without applying changes (Dry-Run Preview).
     */
    suspend fun previewRestore(context: Context, jsonString: String? = null): DryRunRestorePreview = withContext(Dispatchers.IO) {
        try {
            val content = jsonString ?: run {
                val file = File(context.filesDir, BACKUP_FILE_NAME)
                if (!file.exists()) {
                    return@withContext DryRunRestorePreview(
                        isValid = false,
                        timestamp = 0L,
                        pinnedAppsCount = 0,
                        pinnedPackageNames = emptyList(),
                        historyCount = 0,
                        timeoutMinutes = 5,
                        themeMode = "SYSTEM",
                        floatingPreset = "DYNAMIC_MONET",
                        floatingMaxHeightDp = 390,
                        error = "No backup snapshot file found on device."
                    )
                }
                file.readText()
            }

            val json = JSONObject(content)
            val settingsJson = json.optJSONObject("settings")
            val pinnedArray = json.optJSONArray("pinnedApps")
            val historyArray = json.optJSONArray("freezeHistory")

            val packageNames = mutableListOf<String>()
            if (pinnedArray != null) {
                for (i in 0 until pinnedArray.length()) {
                    packageNames.add(pinnedArray.getJSONObject(i).getString("packageName"))
                }
            }

            DryRunRestorePreview(
                isValid = true,
                timestamp = json.optLong("timestamp", System.currentTimeMillis()),
                pinnedAppsCount = packageNames.size,
                pinnedPackageNames = packageNames,
                historyCount = historyArray?.length() ?: 0,
                timeoutMinutes = settingsJson?.optInt("timeoutMinutes", 5) ?: 5,
                themeMode = settingsJson?.optString("themeMode", "SYSTEM") ?: "SYSTEM",
                floatingPreset = settingsJson?.optString("floatingThemePreset", "DYNAMIC_MONET") ?: "DYNAMIC_MONET",
                floatingMaxHeightDp = settingsJson?.optInt("floatingMaxHeightDp", 390) ?: 390
            )
        } catch (e: Exception) {
            DryRunRestorePreview(
                isValid = false,
                timestamp = 0L,
                pinnedAppsCount = 0,
                pinnedPackageNames = emptyList(),
                historyCount = 0,
                timeoutMinutes = 5,
                themeMode = "SYSTEM",
                floatingPreset = "DYNAMIC_MONET",
                floatingMaxHeightDp = 390,
                error = e.localizedMessage ?: "Invalid JSON format"
            )
        }
    }

    /**
     * Restores data from the saved internal snapshot backup.
     */
    suspend fun restoreSnapshotBackup(context: Context): Result<String> = withContext(Dispatchers.IO) {
        try {
            val file = File(context.filesDir, BACKUP_FILE_NAME)
            if (!file.exists()) {
                return@withContext Result.failure(IllegalStateException("No backup snapshot found. Please create a backup first."))
            }

            val jsonString = file.readText()
            restoreFromJson(context, jsonString)
        } catch (e: Exception) {
            Log.e(TAG, "Error restoring snapshot backup", e)
            Result.failure(e)
        }
    }

    /**
     * Restores settings, pinned apps, and history from raw JSON content.
     */
    suspend fun restoreFromJson(context: Context, jsonString: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val json = JSONObject(jsonString)
            val db = AppDatabase.getInstance(context.applicationContext)
            val prefRepo = UserPreferencesRepository(context.applicationContext)

            // 1. Restore settings
            json.optJSONObject("settings")?.let { settingsJson ->
                if (settingsJson.has("timeoutMinutes")) {
                    prefRepo.updateTimeoutMinutes(settingsJson.getInt("timeoutMinutes"))
                }
                if (settingsJson.has("autoDisableOnRecentClear")) {
                    prefRepo.updateAutoDisableOnRecentClear(settingsJson.getBoolean("autoDisableOnRecentClear"))
                }
                if (settingsJson.has("showPersistentNotification")) {
                    prefRepo.updateShowPersistentNotification(settingsJson.getBoolean("showPersistentNotification"))
                }
                if (settingsJson.has("themeMode")) {
                    prefRepo.updateThemeMode(settingsJson.getString("themeMode"))
                }
                if (settingsJson.has("optimizationProfile")) {
                    prefRepo.updateOptimizationProfile(settingsJson.getString("optimizationProfile"))
                }

                // Floating window restoration
                if (settingsJson.has("floatingThemePreset")) {
                    prefRepo.updateFloatingThemePreset(settingsJson.getString("floatingThemePreset"))
                }
                if (settingsJson.has("floatingUseDynamicWallpaperColor")) {
                    prefRepo.updateFloatingUseDynamicWallpaperColor(settingsJson.getBoolean("floatingUseDynamicWallpaperColor"))
                }
                if (settingsJson.has("floatingCustomBgColor")) {
                    prefRepo.updateFloatingCustomBgColor(settingsJson.getLong("floatingCustomBgColor"))
                }
                if (settingsJson.has("floatingBgOpacity")) {
                    prefRepo.updateFloatingBgOpacity(settingsJson.getDouble("floatingBgOpacity").toFloat())
                }
                if (settingsJson.has("floatingScrimDim")) {
                    prefRepo.updateFloatingScrimDim(settingsJson.getDouble("floatingScrimDim").toFloat())
                }
                if (settingsJson.has("floatingWindowWidthDp")) {
                    prefRepo.updateFloatingWindowWidth(settingsJson.getInt("floatingWindowWidthDp"))
                }
                if (settingsJson.has("floatingMaxHeightDp")) {
                    prefRepo.updateFloatingMaxHeight(settingsJson.getInt("floatingMaxHeightDp"))
                }
                if (settingsJson.has("floatingIconScaleDp")) {
                    prefRepo.updateFloatingIconScale(settingsJson.getInt("floatingIconScaleDp"))
                }
                if (settingsJson.has("floatingGridColumns")) {
                    prefRepo.updateFloatingGridColumns(settingsJson.getInt("floatingGridColumns"))
                }
                if (settingsJson.has("floatingHeaderTitle")) {
                    prefRepo.updateFloatingHeaderTitle(settingsJson.getString("floatingHeaderTitle"))
                }
                if (settingsJson.has("floatingShowSubtitle")) {
                    prefRepo.updateFloatingShowSubtitle(settingsJson.getBoolean("floatingShowSubtitle"))
                }
                if (settingsJson.has("floatingSubtitleText")) {
                    prefRepo.updateFloatingSubtitleText(settingsJson.getString("floatingSubtitleText"))
                }
                if (settingsJson.has("floatingHeaderLayout")) {
                    prefRepo.updateFloatingHeaderLayout(settingsJson.getString("floatingHeaderLayout"))
                }
                if (settingsJson.has("floatingCardPaddingDp")) {
                    prefRepo.updateFloatingCardPadding(settingsJson.getInt("floatingCardPaddingDp"))
                }
            }

            // 2. Restore pinned apps
            var restoredPinned = 0
            json.optJSONArray("pinnedApps")?.let { pinnedArray ->
                val pinnedEntities = mutableListOf<PinnedAppEntity>()
                for (i in 0 until pinnedArray.length()) {
                    val item = pinnedArray.getJSONObject(i)
                    val pkg = item.getString("packageName")
                    val pinnedAt = item.optLong("pinnedAt", System.currentTimeMillis())
                    val order = item.optInt("displayOrder", i)
                    pinnedEntities.add(PinnedAppEntity(packageName = pkg, pinnedAt = pinnedAt, displayOrder = order))
                    // Mark as pinned in main app table as well
                    db.appDao().updatePinState(pkg, true)
                }
                if (pinnedEntities.isNotEmpty()) {
                    db.pinnedAppDao().insertAllPinned(pinnedEntities)
                    restoredPinned = pinnedEntities.size
                }
            }

            // 3. Restore freeze history
            var restoredHistory = 0
            json.optJSONArray("freezeHistory")?.let { historyArray ->
                val historyEntities = mutableListOf<FreezeHistoryEntity>()
                for (i in 0 until historyArray.length()) {
                    val item = historyArray.getJSONObject(i)
                    historyEntities.add(
                        FreezeHistoryEntity(
                            packageName = item.getString("packageName"),
                            appName = item.getString("appName"),
                            timestamp = item.optLong("timestamp", System.currentTimeMillis()),
                            action = item.optString("action", "FREEZE")
                        )
                    )
                }
                if (historyEntities.isNotEmpty()) {
                    db.freezeHistoryDao().insertAllHistory(historyEntities)
                    restoredHistory = historyEntities.size
                }
            }

            Result.success("Restored successfully: $restoredPinned pinned apps, $restoredHistory logs, floating window theme & preferences.")
        } catch (e: Exception) {
            Log.e(TAG, "Error restoring from JSON", e)
            Result.failure(e)
        }
    }

    /**
     * Returns full JSON backup string for clipboard copy or sharing.
     */
    suspend fun getBackupJsonString(context: Context): String? = withContext(Dispatchers.IO) {
        val file = File(context.filesDir, BACKUP_FILE_NAME)
        if (file.exists()) file.readText() else null
    }
}
