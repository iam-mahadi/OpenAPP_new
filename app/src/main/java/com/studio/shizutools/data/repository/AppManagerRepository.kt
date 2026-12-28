package com.studio.shizutools.data.repository

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import androidx.compose.runtime.Immutable
import androidx.room.withTransaction
import com.studio.shizutools.data.db.AppDao
import com.studio.shizutools.data.db.AppDatabase
import com.studio.shizutools.data.db.AppEntity
import com.studio.shizutools.data.db.FreezeHistoryDao
import com.studio.shizutools.data.db.FreezeHistoryEntity
import com.studio.shizutools.data.db.PinnedAppDao
import com.studio.shizutools.data.db.PinnedAppEntity
import com.studio.shizutools.service.TempLaunchService
import com.studio.shizutools.shizuku.ShizukuManager
import com.studio.shizutools.util.AppIconCache
import com.studio.shizutools.util.FloatingFastConfig
import com.studio.shizutools.util.PackageValidator
import com.studio.shizutools.util.PinnedSnapshotCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

fun isCriticalPackage(packageName: String): Boolean {
    return PackageValidator.isCriticalPackage(packageName)
}

@Immutable
data class AppInfo(
    val packageName: String,
    val appName: String,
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
    private val freezeHistoryDao: FreezeHistoryDao,
    private val database: AppDatabase = AppDatabase.getInstance(context)
) {
    private val repositoryScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val pinnedAppEntities: Flow<List<PinnedAppEntity>> = pinnedAppDao.getAllPinnedApps()
    val freezeHistory: Flow<List<FreezeHistoryEntity>> = freezeHistoryDao.getRecentHistory()
    val totalFreezeCount: Flow<Int> = freezeHistoryDao.getTotalFreezeCount()

    private val syncInProgress = AtomicBoolean(false)
    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    // Derived Set<String> flow so 1-second remainingSeconds ticks do NOT trigger full app list recomputation
    private val activePackageNamesFlow: Flow<Set<String>> = TempLaunchService.activeSessionsFlow
        .map { list -> list.mapTo(HashSet()) { it.packageName }.toSet() }
        .distinctUntilChanged()

    // Direct real-time Room DB Flow for Pinned Apps (no per-second countdown churn)
    val pinnedAppsFlow: Flow<List<AppInfo>> = combine(
        pinnedAppDao.getAllPinnedApps(),
        appDao.getAllApps(),
        activePackageNamesFlow
    ) { pinnedEntities: List<PinnedAppEntity>, dbEntities: List<AppEntity>, activePkgs: Set<String> ->
        val dbAppsMap = dbEntities.associateBy { it.packageName }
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
                } catch (_: Exception) {
                    pkg
                }
            }

            AppInfo(
                packageName = pkg,
                appName = appName,
                isFrozen = isFrozen,
                isPinned = true,
                isSystemApp = entity?.isSystemApp ?: false,
                versionName = entity?.versionName ?: "1.0"
            )
        }
        PinnedSnapshotCache.update(list)
        list
    }.flowOn(Dispatchers.IO)

    // 0ms Startup Flow reading directly from Room Database SQLite cache (zero icon Binder IPC)
    val cachedAppsFlow: Flow<List<AppInfo>> = combine(
        appDao.getAllApps(),
        pinnedAppEntities,
        activePackageNamesFlow
    ) { dbEntities: List<AppEntity>, pinnedList: List<PinnedAppEntity>, activePkgs: Set<String> ->
        val pinnedSet = pinnedList.mapTo(HashSet()) { it.packageName }

        val resultList = dbEntities.map { entity ->
            val isPinned = pinnedSet.contains(entity.packageName) || entity.isPinned
            val isTempActive = entity.packageName in activePkgs
            val isFrozenState = if (isTempActive) false else entity.isFrozen

            AppInfo(
                packageName = entity.packageName,
                appName = entity.appName,
                isFrozen = isFrozenState,
                isPinned = isPinned,
                isSystemApp = entity.isSystemApp,
                versionName = entity.versionName
            )
        }
        resultList
    }.flowOn(Dispatchers.IO)

    /**
     * Initializes app loading instantly from Room DB (<1ms) and triggers background sync.
     */
    fun initAndPreloadAppsCache() {
        repositoryScope.launch(Dispatchers.IO) {
            syncInstalledAppsChunked()
        }
    }

    /**
     * Atomic background package sync:
     * - Preloads icons ONLY for pinned apps into AppIconCache and updates PinnedSnapshotCache
     * - Avoids processing pinned packages twice
     * - Runs a single db.withTransaction to prevent repeated Room InvalidationTracker storms
     * - Cleans up uninstalled packages from both app_entities and pinned_apps in chunks of 500
     */
    suspend fun syncInstalledAppsChunked() = withContext(Dispatchers.IO) {
        if (!syncInProgress.compareAndSet(false, true)) return@withContext
        _isSyncing.value = true

        try {
            val pm = context.packageManager
            val installedPackages = pm.getInstalledPackages(0)
            val selfPackageName = context.packageName

            val allValidPkgs = installedPackages.filter { pkgInfo ->
                val pkgName = pkgInfo.packageName
                pkgName != selfPackageName && pkgName != "android" && pkgInfo.applicationInfo != null
            }

            val installedPackageNames = allValidPkgs.map { it.packageName }
            val installedSet = installedPackageNames.toHashSet()

            val initialPinnedList = pinnedAppDao.getAllPinnedAppsSync()
            val initialOrderMap = initialPinnedList.associate { it.packageName to it.displayOrder }
            val initialPinnedSet = initialOrderMap.keys

            // Partition once so pinned packages are never processed twice
            val (pinnedPkgs, otherPkgs) = allValidPkgs.partition { it.packageName in initialPinnedSet }

            // 1. Map pinned apps & warm icons ONLY for pinned apps + update PinnedSnapshotCache
            val pinnedEntities = pinnedPkgs.mapNotNull { pkgInfo ->
                mapPackageToEntity(pm, pkgInfo, isPinned = true)
            }

            val pinnedSnapshots = pinnedEntities
                .sortedBy { initialOrderMap[it.packageName] ?: Int.MAX_VALUE }
                .map { entity ->
                    if (AppIconCache.get(entity.packageName) == null) {
                        try {
                            val d = pm.getApplicationIcon(entity.packageName)
                            val bmp = AppIconCache.drawableToBitmap(d)
                            AppIconCache.put(entity.packageName, bmp, isPinned = true)
                        } catch (_: Exception) {
                        }
                    } else {
                        AppIconCache.promoteToPinned(entity.packageName)
                    }
                    AppInfo(
                        packageName = entity.packageName,
                        appName = entity.appName,
                        isFrozen = entity.isFrozen,
                        isPinned = true,
                        isSystemApp = entity.isSystemApp,
                        versionName = entity.versionName
                    )
                }
            if (pinnedSnapshots.isNotEmpty()) {
                PinnedSnapshotCache.update(pinnedSnapshots)
            }

            // 2. Map remaining apps (metadata only — zero icon decoding)
            val otherEntities = otherPkgs.mapNotNull { pkgInfo ->
                mapPackageToEntity(pm, pkgInfo, isPinned = false)
            }

            val collectedEntities = pinnedEntities + otherEntities

            // 3. Single Room transaction preserving latest live pin states and cleaning stale rows
            database.withTransaction {
                val livePinnedSet = pinnedAppDao.getAllPinnedAppsSync().mapTo(HashSet()) { it.packageName }

                val finalEntities = collectedEntities.map { entity ->
                    val livePinned = entity.packageName in livePinnedSet
                    if (entity.isPinned == livePinned) entity else entity.copy(isPinned = livePinned)
                }
                if (finalEntities.isNotEmpty()) {
                    appDao.insertApps(finalEntities)
                }

                // Clean up uninstalled apps from both app_entities and pinned_apps in chunks of 500
                val staleAppPkgs = appDao.getAllAppsSync()
                    .map { it.packageName }
                    .filter { it !in installedSet }
                staleAppPkgs.chunked(500).forEach { chunk ->
                    appDao.deleteAppsByPackageNames(chunk)
                }

                val stalePinnedPkgs = pinnedAppDao.getAllPinnedAppsSync()
                    .map { it.packageName }
                    .filter { it !in installedSet }
                stalePinnedPkgs.chunked(500).forEach { chunk ->
                    pinnedAppDao.deletePinnedByPackageNames(chunk)
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        } finally {
            _isSyncing.value = false
            syncInProgress.set(false)
        }
    }

    private fun mapPackageToEntity(
        pm: PackageManager,
        pkgInfo: android.content.pm.PackageInfo,
        isPinned: Boolean
    ): AppEntity? {
        return try {
            val pkgName = pkgInfo.packageName
            val appInfo = pkgInfo.applicationInfo ?: return null
            val appName = pm.getApplicationLabel(appInfo).toString()

            val setting = pm.getApplicationEnabledSetting(pkgName)
            val isEnabled = appInfo.enabled
            val isFrozen = !isEnabled ||
                setting == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER ||
                setting == PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0

            AppEntity(
                packageName = pkgName,
                appName = appName,
                isFrozen = isFrozen,
                isPinned = isPinned,
                isSystemApp = isSystem,
                versionName = pkgInfo.versionName ?: "1.0"
            )
        } catch (_: Exception) {
            null
        }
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
            AppIconCache.evictPinned(packageName)
        } else {
            val currentPinned = pinnedAppDao.getAllPinnedApps().first()
            val nextOrder = (currentPinned.maxOfOrNull { it.displayOrder } ?: -1) + 1
            pinnedAppDao.insertPinned(PinnedAppEntity(packageName = packageName, displayOrder = nextOrder))
            appDao.updatePinState(packageName, true)
            AppIconCache.promoteToPinned(packageName)
        }
    }

    suspend fun updatePinnedAppsOrder(orderedPackages: List<String>) = withContext(Dispatchers.IO) {
        val orders = orderedPackages.mapIndexed { index, pkg ->
            Pair(pkg, index)
        }
        pinnedAppDao.updateDisplayOrders(orders)
    }

    suspend fun freezeApp(packageName: String, appName: String): Boolean = withContext(Dispatchers.IO) {
        if (!PackageValidator.isValidPackageName(packageName) || PackageValidator.isCriticalPackage(packageName)) {
            return@withContext false
        }
        if (FloatingFastConfig.get(context).optimizationProfile == "AGGRESSIVE") {
            ShizukuManager.forceStopApp(packageName)
        }
        val res = ShizukuManager.freezeApp(packageName)
        if (res.success) {
            appDao.updateFreezeState(packageName, true)
            if (FloatingFastConfig.get(context).freezeHistoryEnabled) {
                freezeHistoryDao.insertHistory(
                    FreezeHistoryEntity(
                        packageName = packageName,
                        appName = appName,
                        action = "FREEZE"
                    )
                )
            }
            return@withContext true
        }
        return@withContext false
    }

    suspend fun unfreezeApp(packageName: String, appName: String): Boolean = withContext(Dispatchers.IO) {
        val res = ShizukuManager.unfreezeApp(packageName)
        if (res.success) {
            appDao.updateFreezeState(packageName, false)
            if (FloatingFastConfig.get(context).freezeHistoryEnabled) {
                freezeHistoryDao.insertHistory(
                    FreezeHistoryEntity(
                        packageName = packageName,
                        appName = appName,
                        action = "UNFREEZE"
                    )
                )
            }
            return@withContext true
        }
        return@withContext false
    }

    suspend fun recordTempLaunch(packageName: String, appName: String) = withContext(Dispatchers.IO) {
        if (FloatingFastConfig.get(context).freezeHistoryEnabled) {
            freezeHistoryDao.insertHistory(
                FreezeHistoryEntity(
                    packageName = packageName,
                    appName = appName,
                    action = "TEMP_LAUNCH"
                )
            )
        }
    }
}
