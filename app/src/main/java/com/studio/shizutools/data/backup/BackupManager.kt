package com.studio.shizutools.data.backup

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.room.withTransaction
import com.studio.shizutools.OpenAppApplication
import com.studio.shizutools.data.db.FreezeHistoryEntity
import com.studio.shizutools.data.db.PinnedAppEntity
import com.studio.shizutools.data.preferences.UserSettings
import com.studio.shizutools.data.repository.AppInfo
import com.studio.shizutools.util.PackageValidator
import com.studio.shizutools.util.PinnedSnapshotCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException

object BackupManager {

    private const val BACKUP_FILE_NAME = "openapp_backup_snapshot.json"
    private const val BACKUP_TEMP_FILE_NAME = "openapp_backup_snapshot.json.tmp"
    private const val MAX_BACKUP_BYTES = 2 * 1024 * 1024 // 2 MB safety limit
    private const val TAG = "BackupManager"

    private data class RestoredPayload(
        val settings: UserSettings,
        val pinnedEntities: List<PinnedAppEntity>,
        val historyEntities: List<FreezeHistoryEntity>
    )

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
            val db = OpenAppApplication.database(context)
            val prefRepo = OpenAppApplication.preferencesRepository(context)
            val settings = prefRepo.userSettingsFlow.first()
            val pinnedList = db.pinnedAppDao().getAllPinnedApps().first()
            val historyList = db.freezeHistoryDao().getAllHistorySync()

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
                    put("freezeHistoryEnabled", settings.freezeHistoryEnabled)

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
            val tempFile = File(context.filesDir, BACKUP_TEMP_FILE_NAME)
            tempFile.writeText(json.toString(2))
            if (!tempFile.renameTo(file)) {
                if (file.exists()) {
                    file.delete()
                }
                if (!tempFile.renameTo(file)) {
                    tempFile.delete()
                    throw IOException("Failed to atomically replace backup snapshot file")
                }
            }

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

            if (content.toByteArray(Charsets.UTF_8).size > MAX_BACKUP_BYTES) {
                throw IllegalArgumentException("Backup exceeds 2 MB safety limit")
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
     * Parses and validates the entire JSON payload before any database or DataStore mutation occurs.
     */
    private fun parseAndValidatePayload(
        jsonString: String,
        currentSettings: UserSettings
    ): RestoredPayload {
        if (jsonString.toByteArray(Charsets.UTF_8).size > MAX_BACKUP_BYTES) {
            throw IllegalArgumentException("Backup payload exceeds maximum allowed size of 2 MB")
        }

        val json = JSONObject(jsonString)

        val settingsJson = json.optJSONObject("settings")
        val restoredSettings = if (settingsJson != null) {
            currentSettings.copy(
                timeoutMinutes = settingsJson.optInt("timeoutMinutes", currentSettings.timeoutMinutes).coerceIn(1, 720),
                autoDisableOnRecentClear = settingsJson.optBoolean("autoDisableOnRecentClear", currentSettings.autoDisableOnRecentClear),
                showPersistentNotification = settingsJson.optBoolean("showPersistentNotification", currentSettings.showPersistentNotification),
                themeMode = settingsJson.optString("themeMode", currentSettings.themeMode),
                optimizationProfile = settingsJson.optString("optimizationProfile", currentSettings.optimizationProfile),
                freezeHistoryEnabled = settingsJson.optBoolean("freezeHistoryEnabled", currentSettings.freezeHistoryEnabled),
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
        } else {
            currentSettings
        }

        val pinnedEntities = mutableListOf<PinnedAppEntity>()
        val seenPinnedPkgs = HashSet<String>()
        json.optJSONArray("pinnedApps")?.let { pinnedArray ->
            for (i in 0 until pinnedArray.length()) {
                val item = pinnedArray.getJSONObject(i)
                val pkg = item.getString("packageName")
                if (!PackageValidator.isValidPackageName(pkg)) {
                    throw IllegalArgumentException("Invalid package name in pinnedApps: $pkg")
                }
                if (seenPinnedPkgs.add(pkg)) {
                    val pinnedAt = item.optLong("pinnedAt", System.currentTimeMillis())
                    val order = item.optInt("displayOrder", i)
                    pinnedEntities.add(PinnedAppEntity(packageName = pkg, pinnedAt = pinnedAt, displayOrder = order))
                }
            }
        }

        val historyEntities = mutableListOf<FreezeHistoryEntity>()
        val seenHistoryKeys = HashSet<Triple<String, Long, String>>()
        json.optJSONArray("freezeHistory")?.let { historyArray ->
            for (i in 0 until historyArray.length()) {
                val item = historyArray.getJSONObject(i)
                val pkg = item.getString("packageName")
                val appName = item.getString("appName")
                val ts = item.optLong("timestamp", System.currentTimeMillis())
                val act = item.optString("action", "FREEZE")
                if (!PackageValidator.isValidPackageName(pkg)) {
                    throw IllegalArgumentException("Invalid package name in freezeHistory: $pkg")
                }
                val key = Triple(pkg, ts, act)
                if (seenHistoryKeys.add(key)) {
                    historyEntities.add(
                        FreezeHistoryEntity(
                            packageName = pkg,
                            appName = appName,
                            timestamp = ts,
                            action = act
                        )
                    )
                }
            }
        }

        return RestoredPayload(
            settings = restoredSettings,
            pinnedEntities = pinnedEntities,
            historyEntities = historyEntities
        )
    }

    /**
     * Restores settings, pinned apps, and history atomically from raw JSON content.
     * Step 1: Parse and validate the full JSON payload in memory before mutating state.
     * Step 2: Execute all Room DB mutations inside db.withTransaction.
     * Step 3: Commit DataStore preferences and refresh in-memory cache only after DB transaction succeeds.
     */
    suspend fun restoreFromJson(context: Context, jsonString: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val db = OpenAppApplication.database(context)
            val prefRepo = OpenAppApplication.preferencesRepository(context)
            val currentSettings = prefRepo.userSettingsFlow.first()

            // 1. Pre-parse & validate full payload BEFORE any DB or DataStore mutation
            val payload = parseAndValidatePayload(jsonString, currentSettings)

            // 2. Atomic Room transaction: clear stale pins, insert restored pins, deduplicate & insert full history
            var restoredHistoryCount = 0
            db.withTransaction {
                db.pinnedAppDao().clearAllPinned()
                db.appDao().clearAllPinStates()

                if (payload.pinnedEntities.isNotEmpty()) {
                    db.pinnedAppDao().insertAllPinned(payload.pinnedEntities)
                    payload.pinnedEntities.forEach { pinned ->
                        db.appDao().updatePinState(pinned.packageName, true)
                    }
                }

                if (payload.historyEntities.isNotEmpty()) {
                    val existingKeys = db.freezeHistoryDao().getAllHistorySync()
                        .mapTo(HashSet()) { Triple(it.packageName, it.timestamp, it.action) }
                    val toInsert = payload.historyEntities.filter {
                        Triple(it.packageName, it.timestamp, it.action) !in existingKeys
                    }
                    if (toInsert.isNotEmpty()) {
                        db.freezeHistoryDao().insertAllHistory(toInsert)
                        restoredHistoryCount = toInsert.size
                    }
                }
            }

            // 3. Commit DataStore preferences ONLY AFTER Room transaction succeeds
            prefRepo.restoreAll(payload.settings)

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
                    isFrozen = entity?.isFrozen ?: false,
                    isPinned = true,
                    isSystemApp = entity?.isSystemApp ?: false,
                    versionName = entity?.versionName ?: "1.0"
                )
            }
            PinnedSnapshotCache.update(refreshedPinned)

            Result.success(
                "Restored successfully: ${payload.pinnedEntities.size} pinned apps, $restoredHistoryCount logs & preferences."
            )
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
            val json = getBackupJsonString(context) ?: run {
                createSnapshotBackup(context).getOrThrow()
                getBackupJsonString(context)
            } ?: throw IllegalStateException("No backup found to export")
            context.contentResolver.openOutputStream(uri)?.use { os ->
                os.write(json.toByteArray(Charsets.UTF_8))
            } ?: throw IllegalStateException("Could not open destination file")
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Imports backup JSON from a user-selected SAF Document Uri (bounded to 2 MB).
     */
    suspend fun importFromUri(context: Context, uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        try {
            val json = context.contentResolver.openInputStream(uri)?.use { inputStream ->
                val buffer = ByteArray(4096)
                val out = java.io.ByteArrayOutputStream()
                var total = 0
                while (true) {
                    val read = inputStream.read(buffer)
                    if (read == -1) break
                    total += read
                    if (total > MAX_BACKUP_BYTES) {
                        throw IllegalArgumentException("Backup file exceeds maximum allowed size of 2 MB")
                    }
                    out.write(buffer, 0, read)
                }
                out.toString(Charsets.UTF_8.name())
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
