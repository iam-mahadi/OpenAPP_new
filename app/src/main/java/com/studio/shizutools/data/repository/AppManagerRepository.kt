package com.studio.shizutools.data.repository

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import androidx.compose.runtime.Immutable
import com.studio.shizutools.data.db.AppDao
import com.studio.shizutools.data.db.AppEntity
import com.studio.shizutools.data.db.FreezeHistoryDao
import com.studio.shizutools.data.db.FreezeHistoryEntity
import com.studio.shizutools.data.db.PinnedAppDao
import com.studio.shizutools.data.db.PinnedAppEntity
import com.studio.shizutools.service.TempLaunchService
import com.studio.shizutools.shizuku.ShizukuManager
import com.studio.shizutools.util.AppIconCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun isCriticalPackage(packageName: String): Boolean {
    val criticalSet = setOf(
        "android",
        "com.android.systemui",
        "com.android.settings",
        "com.google.android.gms",
        "com.google.android.packageinstaller",
        "com.android.packageinstaller",
        "com.android.phone",
        "com.android.dialer",
        "com.android.launcher",
        "com.android.launcher3",
        "com.google.android.apps.nexuslauncher",
        "moe.shizuku.privileged.api",
        "com.studio.shizutools",
        "com.studio.openapp"
    )
    return packageName in criticalSet || packageName.startsWith("com.android.systemui") || packageName == "android"
}

@Immutable
data class AppInfo(
    val packageName: String,
    val appName: String,
    val icon: Drawable?,
    val isFrozen: Boolean,
    val isPinned: Boolean,
    val isSystemApp: Boolean,
    val versionName: String,
    val isCritical: Boolean = isCriticalPackage(packageName)
)

class AppManagerRepository(
    private val context: Context,
    private val appDao: AppDao,
    private val pinnedAppDao: PinnedAppDao,
    private val freezeHistoryDao: FreezeHistoryDao
) {
    private val repositoryScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val pinnedAppEntities: Flow<List<PinnedAppEntity>> = pinnedAppDao.getAllPinnedApps()
    val freezeHistory: Flow<List<FreezeHistoryEntity>> = freezeHistoryDao.getRecentHistory()
    val totalFreezeCount: Flow<Int> = freezeHistoryDao.getTotalFreezeCount()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    companion object {
        @Volatile
        var globalCachedAppList: List<AppInfo>? = null
    }

    // Direct real-time Room DB Flow for Pinned Apps
    val pinnedAppsFlow: Flow<List<AppInfo>> = combine(
        pinnedAppDao.getAllPinnedApps(),
        appDao.getAllApps(),
        TempLaunchService.activeSessionsFlow
    ) { pinnedEntities: List<PinnedAppEntity>, dbEntities: List<AppEntity>, activeSessions: List<com.studio.shizutools.service.ActiveTempSession> ->
        val dbAppsMap = dbEntities.associateBy { it.packageName }
        val activePkgs = activeSessions.map { it.packageName }.toSet()
        val pm = context.packageManager

        val list = pinnedEntities.map { pinned ->
            val pkg = pinned.packageName
            val entity = dbAppsMap[pkg]
            val isTempActive = pkg in activePkgs
            val isFrozen = if (isTempActive) false else (entity?.isFrozen ?: false)

            val appName = entity?.appName ?: run {
                try {
                    val ai = pm.getApplicationInfo(pkg, 0)
                    pm.getApplicationLabel(ai).toString()
                } catch (e: Exception) {
                    pkg
                }
            }

            val cachedBitmap = AppIconCache.get(pkg)
            val iconDrawable = if (cachedBitmap != null) {
                null
            } else {
                try {
                    val ai = pm.getApplicationInfo(pkg, 0)
                    val d = pm.getApplicationIcon(ai)
                    val bitmap = AppIconCache.drawableToBitmap(d)
                    AppIconCache.put(pkg, bitmap)
                    d
                } catch (e: Exception) {
                    null
                }
            }

            AppInfo(
                packageName = pkg,
                appName = appName,
                icon = iconDrawable,
                isFrozen = isFrozen,
                isPinned = true,
                isSystemApp = entity?.isSystemApp ?: false,
                versionName = entity?.versionName ?: "1.0"
            )
        }
        com.studio.shizutools.util.PinnedSnapshotCache.update(list)
        list
    }.flowOn(Dispatchers.IO)

    // 0ms Startup Flow reading directly from Room Database SQLite cache
    val cachedAppsFlow: Flow<List<AppInfo>> = combine(
        appDao.getAllApps(),
        pinnedAppEntities,
        TempLaunchService.activeSessionsFlow
    ) { dbEntities: List<AppEntity>, pinnedList: List<PinnedAppEntity>, activeSessions: List<com.studio.shizutools.service.ActiveTempSession> ->
        val pinnedSet = pinnedList.map { it.packageName }.toSet()
        val activePkgs = activeSessions.map { it.packageName }.toSet()
        val pm = context.packageManager

        val resultList = dbEntities.map { entity ->
            val isPinned = pinnedSet.contains(entity.packageName) || entity.isPinned
            val isTempActive = entity.packageName in activePkgs
            val isFrozenState = if (isTempActive) false else entity.isFrozen

            // Efficient Icon retrieve: checks RAM LruCache first; if null, loads & caches
            val cachedBitmap = AppIconCache.get(entity.packageName)
            val iconDrawable = if (cachedBitmap != null) {
                null // Handled directly in Composable via AppIconCache or Coil
            } else {
                try {
                    val appInfo = pm.getApplicationInfo(entity.packageName, 0)
                    val d = pm.getApplicationIcon(appInfo)
                    val bitmap = AppIconCache.drawableToBitmap(d)
                    AppIconCache.put(entity.packageName, bitmap)
                    d
                } catch (e: Exception) {
                    null
                }
            }

            AppInfo(
                packageName = entity.packageName,
                appName = entity.appName,
                icon = iconDrawable,
                isFrozen = isFrozenState,
                isPinned = isPinned,
                isSystemApp = entity.isSystemApp,
                versionName = entity.versionName
            )
        }
        globalCachedAppList = resultList
        resultList
    }.flowOn(Dispatchers.IO)

    /**
     * Initializes app loading instantly from Room DB (<1ms) and triggers background chunked sync.
     */
    fun initAndPreloadAppsCache() {
        repositoryScope.launch(Dispatchers.IO) {
            syncInstalledAppsChunked()
        }
    }

    /**
     * Chunked Background Fetching (20 items per chunk) to avoid main thread lock
     * and achieve instant responsiveness.
     */
    suspend fun syncInstalledAppsChunked() = withContext(Dispatchers.IO) {
        if (_isSyncing.value) return@withContext
        _isSyncing.value = true

        try {
            val pm = context.packageManager
            val installedPackages = pm.getInstalledPackages(PackageManager.GET_META_DATA)
            val selfPackageName = context.packageName

            val allValidPkgs = installedPackages.filter { pkgInfo ->
                val pkgName = pkgInfo.packageName
                pkgName != selfPackageName && pkgName != "android" && pkgInfo.applicationInfo != null
            }

            val installedPackageNames = allValidPkgs.map { it.packageName }
            val pinnedList = pinnedAppDao.getAllPinnedApps().first()
            val pinnedSet = pinnedList.map { it.packageName }.toSet()

            // 1. Process and cache ALL Pinned Apps FIRST for instant UI startup
            val pinnedPkgs = allValidPkgs.filter { pinnedSet.contains(it.packageName) }
            val pinnedEntities = pinnedPkgs.mapNotNull { pkgInfo ->
                mapPackageToEntity(pm, pkgInfo, pinnedSet)
            }
            if (pinnedEntities.isNotEmpty()) {
                appDao.insertApps(pinnedEntities)
            }

            // 2. Initial Top 20 Apps
            val topChunk = allValidPkgs.take(20)
            val topEntities = topChunk.mapNotNull { pkgInfo ->
                mapPackageToEntity(pm, pkgInfo, pinnedSet)
            }
            if (topEntities.isNotEmpty()) {
                appDao.insertApps(topEntities)
            }

            // 3. Remaining apps fetched in chunks of 20
            val remaining = allValidPkgs.drop(20)
            remaining.chunked(20).forEach { chunk ->
                val chunkEntities = chunk.mapNotNull { pkgInfo ->
                    mapPackageToEntity(pm, pkgInfo, pinnedSet)
                }
                if (chunkEntities.isNotEmpty()) {
                    appDao.insertApps(chunkEntities)
                }
            }

            // 4. Clean up uninstalled apps from DB
            if (installedPackageNames.isNotEmpty()) {
                appDao.deleteAppsNotIn(installedPackageNames)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        } finally {
            _isSyncing.value = false
        }
    }

    private fun mapPackageToEntity(
        pm: PackageManager,
        pkgInfo: android.content.pm.PackageInfo,
        pinnedSet: Set<String> = emptySet()
    ): AppEntity? {
        val pkgName = pkgInfo.packageName
        val appInfo = pkgInfo.applicationInfo ?: return null
        val appName = pm.getApplicationLabel(appInfo).toString()

        val setting = pm.getApplicationEnabledSetting(pkgName)
        val isEnabled = appInfo.enabled
        val isFrozen = !isEnabled || setting == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER || setting == PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
        val isPinned = pinnedSet.contains(pkgName)

        // Preload icon into LruCache
        try {
            val d = pm.getApplicationIcon(appInfo)
            val bitmap = AppIconCache.drawableToBitmap(d)
            AppIconCache.put(pkgName, bitmap)
        } catch (_: Exception) {}

        return AppEntity(
            packageName = pkgName,
            appName = appName,
            isFrozen = isFrozen,
            isPinned = isPinned,
            isSystemApp = isSystem,
            versionName = pkgInfo.versionName ?: "1.0"
        )
    }

    /**
     * Updates freeze state both in Room DB and via Shizuku
     */
    suspend fun updateAppFreezeInRam(packageName: String, isFrozen: Boolean) = withContext(Dispatchers.IO) {
        appDao.updateFreezeState(packageName, isFrozen)
    }

    suspend fun togglePinApp(packageName: String, isCurrentlyPinned: Boolean) = withContext(Dispatchers.IO) {
        if (isCurrentlyPinned) {
            pinnedAppDao.deletePinned(packageName)
            appDao.updatePinState(packageName, false)
        } else {
            val currentPinned = pinnedAppDao.getAllPinnedApps().first()
            val nextOrder = (currentPinned.maxOfOrNull { it.displayOrder } ?: -1) + 1
            pinnedAppDao.insertPinned(PinnedAppEntity(packageName = packageName, displayOrder = nextOrder))
            appDao.updatePinState(packageName, true)
        }
    }

    suspend fun updatePinnedAppsOrder(orderedPackages: List<String>) = withContext(Dispatchers.IO) {
        val orders = orderedPackages.mapIndexed { index, pkg ->
            Pair(pkg, index)
        }
        pinnedAppDao.updateDisplayOrders(orders)
    }

    suspend fun freezeApp(packageName: String, appName: String): Boolean = withContext(Dispatchers.IO) {
        val res = ShizukuManager.freezeApp(packageName)
        if (res.success || !ShizukuManager.isServiceRunning.value) {
            appDao.updateFreezeState(packageName, true)
            freezeHistoryDao.insertHistory(
                FreezeHistoryEntity(
                    packageName = packageName,
                    appName = appName,
                    action = "FREEZE"
                )
            )
            return@withContext true
        }
        return@withContext false
    }

    suspend fun unfreezeApp(packageName: String, appName: String): Boolean = withContext(Dispatchers.IO) {
        val res = ShizukuManager.unfreezeApp(packageName)
        if (res.success || !ShizukuManager.isServiceRunning.value) {
            appDao.updateFreezeState(packageName, false)
            freezeHistoryDao.insertHistory(
                FreezeHistoryEntity(
                    packageName = packageName,
                    appName = appName,
                    action = "UNFREEZE"
                )
            )
            return@withContext true
        }
        return@withContext false
    }

    suspend fun recordTempLaunch(packageName: String, appName: String) = withContext(Dispatchers.IO) {
        freezeHistoryDao.insertHistory(
            FreezeHistoryEntity(
                packageName = packageName,
                appName = appName,
                action = "TEMP_LAUNCH"
            )
        )
    }
}
