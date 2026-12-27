package com.studio.shizutools

import android.content.ComponentCallbacks2
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import androidx.test.core.app.ApplicationProvider
import com.studio.shizutools.data.db.AppDatabase
import com.studio.shizutools.data.db.AppEntity
import com.studio.shizutools.data.db.PinnedAppEntity
import com.studio.shizutools.data.repository.AppInfo
import com.studio.shizutools.data.repository.AppManagerRepository
import com.studio.shizutools.service.ActiveTempSession
import com.studio.shizutools.service.TempLaunchService
import com.studio.shizutools.util.AppIconCache
import com.studio.shizutools.util.PinnedSnapshotCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.CopyOnWriteArrayList

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PerformanceAndSyncTest {

    @Test
    fun syncInstalledAppsChunked_cleansStaleAppsInChunksOf500_preservesPins_andSkipsNonPinnedIconDecode() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = AppDatabase.getInstance(context)
        db.appDao().clearAllApps()
        db.pinnedAppDao().clearAllPinned()
        AppIconCache.init(context)
        AppIconCache.onLowMemory()

        val pm = shadowOf(context.packageManager)
        pm.installPackage(
            PackageInfo().apply {
                packageName = "com.test.pinned"
                applicationInfo = ApplicationInfo().apply {
                    packageName = "com.test.pinned"
                    name = "Pinned App"
                    enabled = true
                }
            }
        )
        pm.installPackage(
            PackageInfo().apply {
                packageName = "com.test.user"
                applicationInfo = ApplicationInfo().apply {
                    packageName = "com.test.user"
                    name = "User App"
                    enabled = true
                }
            }
        )

        // Seed 650 stale uninstalled packages (>500 chunk boundary) in both tables
        val staleEntities = (1..650).map { idx ->
            AppEntity(
                packageName = "com.stale.app$idx",
                appName = "Stale $idx",
                isFrozen = false,
                isPinned = idx == 1,
                isSystemApp = false,
                versionName = "1.0"
            )
        }
        db.appDao().insertApps(staleEntities)
        db.pinnedAppDao().insertAllPinned(
            listOf(
                PinnedAppEntity(packageName = "com.test.pinned", displayOrder = 0),
                PinnedAppEntity(packageName = "com.stale.app1", displayOrder = 1)
            )
        )

        val repo = AppManagerRepository(
            context = context,
            appDao = db.appDao(),
            pinnedAppDao = db.pinnedAppDao(),
            freezeHistoryDao = db.freezeHistoryDao(),
            database = db
        )

        repo.syncInstalledAppsChunked()

        val remainingApps = db.appDao().getAllAppsSync()
        val remainingAppPkgs = remainingApps.map { it.packageName }.toSet()
        assertTrue("com.test.pinned" in remainingAppPkgs)
        assertTrue("com.test.user" in remainingAppPkgs)
        assertTrue(remainingAppPkgs.none { it.startsWith("com.stale.") })

        val remainingPinned = db.pinnedAppDao().getAllPinnedAppsSync().map { it.packageName }
        assertEquals(listOf("com.test.pinned"), remainingPinned)

        // Non-pinned app icon must NOT have been eagerly decoded during sync or cachedAppsFlow
        assertNull(AppIconCache.get("com.test.user"))
        val cachedFlowList = repo.cachedAppsFlow.first()
        assertTrue(cachedFlowList.any { it.packageName == "com.test.user" })

        // PinnedSnapshotCache updated cleanly
        assertEquals(listOf("com.test.pinned"), PinnedSnapshotCache.getImmediate().map { it.packageName })
    }

    @Test
    fun repositoryFlows_deduplicateCountdownTicks_andEmitOnlyOnActivePackageSetChanges() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = AppDatabase.getInstance(context)
        db.appDao().clearAllApps()
        db.pinnedAppDao().clearAllPinned()
        TempLaunchService.setActiveSessionsForTesting(emptyList())

        db.appDao().insertApps(
            listOf(
                AppEntity(
                    packageName = "com.test.pinned",
                    appName = "Pinned App",
                    isFrozen = true,
                    isPinned = true,
                    isSystemApp = false,
                    versionName = "1.0"
                )
            )
        )
        db.pinnedAppDao().insertPinned(PinnedAppEntity(packageName = "com.test.pinned", displayOrder = 0))

        val repo = AppManagerRepository(
            context = context,
            appDao = db.appDao(),
            pinnedAppDao = db.pinnedAppDao(),
            freezeHistoryDao = db.freezeHistoryDao(),
            database = db
        )

        val pinnedEmissions = CopyOnWriteArrayList<List<AppInfo>>()
        val cachedEmissions = CopyOnWriteArrayList<List<AppInfo>>()

        val pinnedJob = launch(Dispatchers.Default) {
            repo.pinnedAppsFlow.collect { pinnedEmissions.add(it) }
        }
        val cachedJob = launch(Dispatchers.Default) {
            repo.cachedAppsFlow.collect { cachedEmissions.add(it) }
        }

        // Wait for initial DB emission (isFrozen = true)
        delay(200L)
        val initialPinnedCount = pinnedEmissions.size
        val initialCachedCount = cachedEmissions.size
        assertTrue(initialPinnedCount >= 1)
        assertTrue(initialCachedCount >= 1)
        assertTrue(pinnedEmissions.last().first { it.packageName == "com.test.pinned" }.isFrozen)

        // Start active temp session -> package set changes from {} to {"com.test.pinned"}
        TempLaunchService.setActiveSessionsForTesting(
            listOf(
                ActiveTempSession(
                    packageName = "com.test.pinned",
                    appName = "Pinned App",
                    remainingSeconds = 300,
                    totalSeconds = 300,
                    timeoutMinutes = 5,
                    notificationId = 3001
                )
            )
        )
        delay(200L)
        val afterStartPinnedCount = pinnedEmissions.size
        val afterStartCachedCount = cachedEmissions.size
        assertEquals(initialPinnedCount + 1, afterStartPinnedCount)
        assertEquals(initialCachedCount + 1, afterStartCachedCount)
        assertFalse(pinnedEmissions.last().first { it.packageName == "com.test.pinned" }.isFrozen)
        assertFalse(cachedEmissions.last().first { it.packageName == "com.test.pinned" }.isFrozen)

        // Emit 5 consecutive 1s countdown ticks with the SAME package set -> MUST deduplicate (0 extra emissions)
        for (sec in listOf(299, 298, 297, 296, 295)) {
            TempLaunchService.setActiveSessionsForTesting(
                listOf(
                    ActiveTempSession(
                        packageName = "com.test.pinned",
                        appName = "Pinned App",
                        remainingSeconds = sec,
                        totalSeconds = 300,
                        timeoutMinutes = 5,
                        notificationId = 3001
                    )
                )
            )
            delay(30L)
        }
        delay(150L)
        assertEquals(afterStartPinnedCount, pinnedEmissions.size)
        assertEquals(afterStartCachedCount, cachedEmissions.size)

        // Stop session -> package set changes back to {} -> emits once with DB frozen state restored
        TempLaunchService.setActiveSessionsForTesting(emptyList())
        delay(200L)
        assertEquals(afterStartPinnedCount + 1, pinnedEmissions.size)
        assertEquals(afterStartCachedCount + 1, cachedEmissions.size)
        assertTrue(pinnedEmissions.last().first { it.packageName == "com.test.pinned" }.isFrozen)
        assertTrue(cachedEmissions.last().first { it.packageName == "com.test.pinned" }.isFrozen)

        pinnedJob.cancel()
        cachedJob.cancel()
    }

    @Test
    fun togglePinApp_promotesAndEvictsTwoTierIconCache() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = AppDatabase.getInstance(context)
        AppIconCache.init(context)
        AppIconCache.onLowMemory()

        val repo = AppManagerRepository(
            context = context,
            appDao = db.appDao(),
            pinnedAppDao = db.pinnedAppDao(),
            freezeHistoryDao = db.freezeHistoryDao(),
            database = db
        )

        val pkg = "com.test.togglepin"
        db.appDao().insertApp(
            AppEntity(pkg, "Toggle Pin", isFrozen = false, isPinned = false, isSystemApp = false, versionName = "1.0")
        )
        val bmp = android.graphics.Bitmap.createBitmap(48, 48, android.graphics.Bitmap.Config.ARGB_8888)
        AppIconCache.put(pkg, bmp, isPinned = false)

        // Pinning promotes cached icon to protected pinnedIconCache tier
        repo.togglePinApp(pkg, isCurrentlyPinned = false)
        AppIconCache.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_BACKGROUND)
        assertNotNull(AppIconCache.get(pkg))

        // Unpinning evicts from pinnedIconCache tier cleanly
        repo.togglePinApp(pkg, isCurrentlyPinned = true)
        assertNull(AppIconCache.get(pkg))
    }
}
