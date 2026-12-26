package com.studio.shizutools.data.backup

import android.content.Context
import android.net.Uri
import android.util.Log
import com.studio.shizutools.data.db.AppDatabase
import com.studio.shizutools.data.db.FreezeHistoryEntity
import com.studio.shizutools.data.db.PinnedAppEntity
import com.studio.shizutools.data.preferences.UserPreferencesRepository
import com.studio.shizutools.data.preferences.UserSettings
import com.studio.shizutools.data.repository.AppInfo
import com.studio.shizutools.util.PinnedSnapshotCache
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
                put("version", 3)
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
     * Restores settings, pinned apps, and history atomically from raw JSON content.
     */
    suspend fun restoreFromJson(context: Context, jsonString: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val json = JSONObject(jsonString)
            val db = AppDatabase.getInstance(context.applicationContext)
            val prefRepo = UserPreferencesRepository(context.applicationContext)

            // 1. Atomic restore of all preferences and custom commands
            val settingsJson = json.optJSONObject("settings")
            val currentSettings = prefRepo.userSettingsFlow.first()
            val restoredSettings = if (settingsJson != null) {
                val adbList = mutableListOf<String>()
                settingsJson.optJSONArray("customAdbCommands")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        adbList.add(arr.getString(i))
                    }
                }
                currentSettings.copy(
                    timeoutMinutes = settingsJson.optInt("timeoutMinutes", currentSettings.timeoutMinutes),
                    autoDisableOnRecentClear = settingsJson.optBoolean("autoDisableOnRecentClear", currentSettings.autoDisableOnRecentClear),
                    showPersistentNotification = settingsJson.optBoolean("showPersistentNotification", currentSettings.showPersistentNotification),
                    themeMode = settingsJson.optString("themeMode", currentSettings.themeMode),
                    optimizationProfile = settingsJson.optString("optimizationProfile", currentSettings.optimizationProfile),
                    customAdbCommands = if (settingsJson.has("customAdbCommands")) adbList else currentSettings.customAdbCommands,
                    floatingThemePreset = settingsJson.optString("floatingThemePreset", currentSettings.floatingThemePreset),
                    floatingUseDynamicWallpaperColor = settingsJson.optBoolean("floatingUseDynamicWallpaperColor", currentSettings.floatingUseDynamicWallpaperColor),
                    floatingCustomBgColor = settingsJson.optLong("floatingCustomBgColor", currentSettings.floatingCustomBgColor),
                    floatingBgOpacity = settingsJson.optDouble("floatingBgOpacity", currentSettings.floatingBgOpacity.toDouble()).toFloat(),
                    floatingScrimDim = settingsJson.optDouble("floatingScrimDim", currentSettings.floatingScrimDim.toDouble()).toFloat(),
                    floatingWindowWidthDp = settingsJson.optInt("floatingWindowWidthDp", currentSettings.floatingWindowWidthDp),
                    floatingMaxHeightDp = settingsJson.optInt("floatingMaxHeightDp", currentSettings.floatingMaxHeightDp),
                    floatingIconScaleDp = settingsJson.optInt("floatingIconScaleDp", currentSettings.floatingIconScaleDp),
                    floatingGridColumns = settingsJson.optInt("floatingGridColumns", currentSettings.floatingGridColumns),
                    floatingHeaderTitle = settingsJson.optString("floatingHeaderTitle", currentSettings.floatingHeaderTitle),
                    floatingShowSubtitle = settingsJson.optBoolean("floatingShowSubtitle", currentSettings.floatingShowSubtitle),
                    floatingSubtitleText = settingsJson.optString("floatingSubtitleText", currentSettings.floatingSubtitleText),
                    floatingHeaderLayout = settingsJson.optString("floatingHeaderLayout", currentSettings.floatingHeaderLayout),
                    floatingCardPaddingDp = settingsJson.optInt("floatingCardPaddingDp", currentSettings.floatingCardPaddingDp)
                )
            } else currentSettings

            prefRepo.restoreAll(restoredSettings)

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
                    db.appDao().updatePinState(pkg, true)
                }
                if (pinnedEntities.isNotEmpty()) {
                    db.pinnedAppDao().insertAllPinned(pinnedEntities)
                    restoredPinned = pinnedEntities.size
                }
            }

            // 3. Restore freeze history (deduplicated against existing records)
            var restoredHistory = 0
            json.optJSONArray("freezeHistory")?.let { historyArray ->
                val existingKeys = db.freezeHistoryDao().getRecentHistory().first()
                    .map { Triple(it.packageName, it.timestamp, it.action) }
                    .toSet()
                val historyEntities = mutableListOf<FreezeHistoryEntity>()
                for (i in 0 until historyArray.length()) {
                    val item = historyArray.getJSONObject(i)
                    val pkg = item.getString("packageName")
                    val ts = item.optLong("timestamp", System.currentTimeMillis())
                    val act = item.optString("action", "FREEZE")
                    if (Triple(pkg, ts, act) !in existingKeys) {
                        historyEntities.add(
                            FreezeHistoryEntity(
                                packageName = pkg,
                                appName = item.getString("appName"),
                                timestamp = ts,
                                action = act
                            )
                        )
                    }
                }
                if (historyEntities.isNotEmpty()) {
                    db.freezeHistoryDao().insertAllHistory(historyEntities)
                    restoredHistory = historyEntities.size
                }
            }

            // 4. Update in-memory PinnedSnapshotCache
            val pm = context.packageManager
            val allApps = db.appDao().getAllAppsSync().associateBy { it.packageName }
            val refreshedPinned = db.pinnedAppDao().getAllPinnedAppsSync().map { pinned ->
                val pkg = pinned.packageName
                val entity = allApps[pkg]
                val appName = entity?.appName ?: try {
                    pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
                } catch (e: Exception) {
                    pkg
                }
                AppInfo(
                    packageName = pkg,
                    appName = appName,
                    icon = null,
                    isFrozen = entity?.isFrozen ?: false,
                    isPinned = true,
                    isSystemApp = entity?.isSystemApp ?: false,
                    versionName = entity?.versionName ?: "1.0"
                )
            }
            PinnedSnapshotCache.update(refreshedPinned)

            Result.success("Restored successfully: $restoredPinned pinned apps, $restoredHistory logs, custom commands & preferences.")
        } catch (e: Exception) {
            Log.e(TAG, "Error restoring from JSON", e)
            Result.failure(e)
        }
    }

    /**
     * Exports backup JSON to a user-selected SAF Document Uri.
     */
    suspend fun exportToUri(context: Context, uri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val json = getBackupJsonString(context) ?: throw IllegalStateException("No backup found to export")
            context.contentResolver.openOutputStream(uri)?.use { os ->
                os.write(json.toByteArray(Charsets.UTF_8))
            } ?: throw IllegalStateException("Could not open destination file")
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Imports backup JSON from a user-selected SAF Document Uri.
     */
    suspend fun importFromUri(context: Context, uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        try {
            val json = context.contentResolver.openInputStream(uri)?.use { inputStream ->
                inputStream.bufferedReader().use { it.readText() }
            } ?: throw IllegalStateException("Could not read from file")
            restoreFromJson(context, json)
        } catch (e: Exception) {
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
