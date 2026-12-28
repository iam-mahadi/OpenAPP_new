package com.studio.shizutools

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import androidx.test.core.app.ApplicationProvider
import com.studio.shizutools.data.db.AppDatabase
import com.studio.shizutools.data.db.AppEntity
import com.studio.shizutools.data.db.PinnedAppEntity
import com.studio.shizutools.service.PinnedFolderOverlayService
import com.studio.shizutools.service.TempLaunchService
import com.studio.shizutools.shizuku.OpenAppShellService
import com.studio.shizutools.shizuku.ShizukuManager
import com.studio.shizutools.util.PackageValidator
import com.studio.shizutools.util.ShortcutHelper
import com.studio.shizutools.util.ShortcutLauncherActivity
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SecurityAndServiceTest {

    @Test
    fun packageValidator_rejectsShellInjectionPayloads() {
        assertFalse(PackageValidator.isValidPackageName("com.a; id"))
        assertFalse(PackageValidator.isValidPackageName("com.a; rm -rf /sdcard/*"))
        assertFalse(PackageValidator.isValidPackageName("com.app with space"))
        assertFalse(PackageValidator.isValidPackageName("../etc/passwd"))
        assertFalse(PackageValidator.isValidPackageName("com.app && id"))
        assertFalse(PackageValidator.isValidPackageName("com.app | cat /etc/passwd"))
        assertFalse(PackageValidator.isValidPackageName("com.app\$(whoami)"))
        assertFalse(PackageValidator.isValidPackageName("com.app\nid"))
        assertFalse(PackageValidator.isValidPackageName("singleword"))
        assertFalse(PackageValidator.isValidPackageName(""))
        assertFalse(PackageValidator.isValidPackageName(null))

        assertTrue(PackageValidator.isValidPackageName("com.whatsapp"))
        assertTrue(PackageValidator.isValidPackageName("moe.shizuku.privileged.api"))
        assertTrue(PackageValidator.isValidPackageName("com.example_1.app2"))
    }

    @Test
    fun packageValidator_blocksCriticalPackagesAndChecksInstallation() {
        assertTrue(PackageValidator.isCriticalPackage("android"))
        assertTrue(PackageValidator.isCriticalPackage("com.android.systemui"))
        assertTrue(PackageValidator.isCriticalPackage("com.android.settings"))
        assertTrue(PackageValidator.isCriticalPackage("moe.shizuku.privileged.api"))
        assertTrue(PackageValidator.isCriticalPackage("com.studio.shizutools"))
        assertFalse(PackageValidator.isCriticalPackage("com.example.userapp"))

        val context = ApplicationProvider.getApplicationContext<Context>()
        assertFalse(PackageValidator.isValidInstalledPackage(context, "com.nonexistent.fakeapp"))
        assertFalse(PackageValidator.isValidInstalledPackage(context, "com.a; rm -rf /"))

        val pm = shadowOf(context.packageManager)
        val pkgInfo = PackageInfo().apply {
            packageName = "com.example.userapp"
            applicationInfo = ApplicationInfo().apply {
                packageName = "com.example.userapp"
            }
        }
        pm.installPackage(pkgInfo)
        assertTrue(PackageValidator.isValidInstalledPackage(context, "com.example.userapp"))
    }

    @Test
    fun shizukuAndShellService_rejectInvalidAndCriticalPackages() = runBlocking {
        val malicious = ShizukuManager.freezeApp("com.a; rm -rf /sdcard/*")
        assertFalse(malicious.success)
        assertEquals("Invalid package name", malicious.error)

        val unfreezeMalicious = ShizukuManager.unfreezeApp("com.a && echo pwned")
        assertFalse(unfreezeMalicious.success)
        assertEquals("Invalid package name", unfreezeMalicious.error)

        val forceStopMalicious = ShizukuManager.forceStopApp("com.a | ls")
        assertFalse(forceStopMalicious.success)
        assertEquals("Invalid package name", forceStopMalicious.error)

        val freezeCritical = ShizukuManager.freezeApp("com.android.systemui")
        assertFalse(freezeCritical.success)
        assertTrue(freezeCritical.error.contains("critical", ignoreCase = true))

        val shellService = OpenAppShellService()
        assertEquals(-1, shellService.setPackageEnabled("com.a; rm -rf /", true))
        assertEquals(-1, shellService.setPackageEnabled("com.android.systemui", false))
        assertEquals(-1, shellService.forceStopPackage("com.a; id"))
        assertEquals(-1, shellService.forceStopPackage("com.android.systemui"))
    }

    @Test
    fun tempLaunchService_guardsBackgroundCallsAndMissingExtrasSafely() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        // Should safely no-op without throwing IllegalStateException when service is not running
        assertFalse(TempLaunchService.isRunning)
        TempLaunchService.freezeNow(context, "com.example.userapp")
        TempLaunchService.extendTime(context, "com.example.userapp", 5)
        TempLaunchService.keepActive(context, "com.example.userapp")

        assertFalse(PinnedFolderOverlayService.isRunning)
        PinnedFolderOverlayService.dismissOverlay(context)

        // Missing EXTRA_PKG_NAME must call startForeground before stopForeground/stopSelf
        val controller = Robolectric.buildService(TempLaunchService::class.java)
        val service = controller.create().get()
        assertTrue(TempLaunchService.isRunning)

        val missingExtraIntent = Intent(context, TempLaunchService::class.java).apply {
            action = TempLaunchService.ACTION_START_TEMP_LAUNCH
        }
        service.onStartCommand(missingExtraIntent, 0, 1)

        val shadowService = shadowOf(service)
        assertTrue(shadowService.isForegroundStopped)
        assertFalse(TempLaunchService.isRunning)
        assertTrue(shadowService.isStoppedBySelf)

        // Null intent must also call startForeground before stopForeground/stopSelf
        val controller2 = Robolectric.buildService(TempLaunchService::class.java)
        val service2 = controller2.create().get()
        service2.onStartCommand(null, 0, 2)

        val shadowService2 = shadowOf(service2)
        assertTrue(shadowService2.isForegroundStopped)
        assertFalse(TempLaunchService.isRunning)
        assertTrue(shadowService2.isStoppedBySelf)

        // PinnedFolderOverlayService dismiss when not showing must safely startForeground & stopSelf
        val overlayController = Robolectric.buildService(PinnedFolderOverlayService::class.java)
        val overlayService = overlayController.create().get()
        assertTrue(PinnedFolderOverlayService.isRunning)
        overlayService.onStartCommand(
            Intent(context, PinnedFolderOverlayService::class.java).apply {
                action = PinnedFolderOverlayService.ACTION_DISMISS_OVERLAY
            },
            0,
            1
        )
        val shadowOverlay = shadowOf(overlayService)
        assertTrue(shadowOverlay.isForegroundStopped)
        assertFalse(PinnedFolderOverlayService.isRunning)
        assertTrue(shadowOverlay.isStoppedBySelf)
    }

    @Test
    fun shortcutLauncherActivity_finishesImmediatelyOnMaliciousOrCriticalIntent() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val maliciousIntent = Intent(context, ShortcutLauncherActivity::class.java).apply {
            action = ShortcutHelper.ACTION_TEMP_LAUNCH
            putExtra(ShortcutHelper.EXTRA_PACKAGE_NAME, "com.a; rm -rf /sdcard/*")
        }
        val maliciousController = Robolectric.buildActivity(ShortcutLauncherActivity::class.java, maliciousIntent)
        maliciousController.create()
        assertTrue(maliciousController.get().isFinishing)

        val criticalIntent = Intent(context, ShortcutLauncherActivity::class.java).apply {
            action = ShortcutHelper.ACTION_TEMP_LAUNCH
            putExtra(ShortcutHelper.EXTRA_PACKAGE_NAME, "com.android.systemui")
        }
        val criticalController = Robolectric.buildActivity(ShortcutLauncherActivity::class.java, criticalIntent)
        criticalController.create()
        assertTrue(criticalController.get().isFinishing)
    }

    @Test
    fun tempLaunchService_freezeAllFreezesAllActiveAppsAndSyncsDb() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = AppDatabase.getInstance(context)
        db.pinnedAppDao().clearAllPinned()
        db.appDao().clearAllApps()
        db.freezeHistoryDao().clearHistory()

        val testPackages = listOf(
            "com.example.tempone",
            "com.example.temptwo",
            "com.example.tempthree",
            "com.example.tempfour"
        )
        val shadowPm = shadowOf(context.packageManager)
        testPackages.forEachIndexed { idx, pkg ->
            val pkgInfo = PackageInfo().apply {
                packageName = pkg
                applicationInfo = ApplicationInfo().apply {
                    packageName = pkg
                    name = "Temp App $idx"
                }
            }
            shadowPm.installPackage(pkgInfo)
            db.appDao().insertApp(
                AppEntity(
                    packageName = pkg,
                    appName = "Temp App $idx",
                    isFrozen = false,
                    isPinned = true,
                    isSystemApp = false,
                    versionName = "1.0"
                )
            )
            db.pinnedAppDao().insertPinned(PinnedAppEntity(packageName = pkg, displayOrder = idx))
        }

        val controller = Robolectric.buildService(TempLaunchService::class.java)
        val service = controller.create().get()
        val frozenPackages = mutableListOf<String>()
        service.freezeExecutor = { pkg, _ ->
            delay(25L)
            frozenPackages.add(pkg)
            true
        }

        try {
            testPackages.forEach { pkg ->
                val startIntent = Intent(context, TempLaunchService::class.java).apply {
                    action = TempLaunchService.ACTION_START_TEMP_LAUNCH
                    putExtra(TempLaunchService.EXTRA_PKG_NAME, pkg)
                    putExtra(TempLaunchService.EXTRA_TIMEOUT_MINS, 5)
                    putExtra(TempLaunchService.EXTRA_ALREADY_LAUNCHED, true)
                }
                service.onStartCommand(startIntent, 0, 1)
            }

            assertEquals(4, TempLaunchService.activeSessionsFlow.value.size)

            val freezeAllIntent = Intent(context, TempLaunchService::class.java).apply {
                action = TempLaunchService.ACTION_FREEZE_ALL
            }
            service.onStartCommand(freezeAllIntent, 0, 2)

            assertTrue(TempLaunchService.activeSessionsFlow.value.isEmpty())

            // Wait for background sequential batch + NonCancellable DB commits to finish
            val deadline = System.currentTimeMillis() + 5_000L
            while (frozenPackages.size < 4 && System.currentTimeMillis() < deadline) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                delay(20L)
            }
            // Allow final Main.immediate checkIfEmptyAndStop() to execute
            val stopDeadline = System.currentTimeMillis() + 2_000L
            while (TempLaunchService.isRunning && System.currentTimeMillis() < stopDeadline) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                delay(20L)
            }

            assertEquals(testPackages.toSet(), frozenPackages.toSet())
            testPackages.forEach { pkg ->
                val entity = db.appDao().getAppByPackageName(pkg)
                assertNotNull(entity)
                assertTrue("Expected $pkg to be marked frozen in DB", entity!!.isFrozen)
            }
            val autoFreezeHistory = db.freezeHistoryDao().getAllHistorySync().filter { it.action == "AUTO_FREEZE" }
            assertEquals(testPackages.toSet(), autoFreezeHistory.map { it.packageName }.toSet())
            assertFalse(TempLaunchService.isRunning)
            assertTrue(shadowOf(service).isStoppedBySelf)
        } finally {
            controller.destroy()
        }
    }

    @Test
    fun tempLaunchService_parseRecentsVisiblePackagesHandlesOemAndAospFormats() {
        val tracked = setOf(
            "com.example.one",
            "com.example.two",
            "com.example.three",
            "com.example.four"
        )
        val dump = """
            * Recent #0: Task{a1 #10 type=standard A=10201:com.example.one U=0 visible=true}
              baseIntent={act=android.intent.action.MAIN cmp=com.example.two/.MainActivity}
            * Recent #1: Task{b2 #11 type=standard A=u0:10202:com.example.three}
              topActivity={com.example.four/com.example.four.EntryActivity}
        """.trimIndent()

        val found = TempLaunchService.parseRecentsVisiblePackages(dump, tracked)
        assertEquals(tracked, found)
        assertTrue(TempLaunchService.parseRecentsVisiblePackages("ACTIVITY MANAGER RECENT TASKS", tracked).isEmpty())
    }

    @Test
    fun tempLaunchService_recentsCloseAllFreezesAllTrackedAppsAndSyncsDb() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = AppDatabase.getInstance(context)
        db.pinnedAppDao().clearAllPinned()
        db.appDao().clearAllApps()
        db.freezeHistoryDao().clearHistory()

        val testPackages = listOf(
            "com.example.recents1",
            "com.example.recents2",
            "com.example.recents3",
            "com.example.recents4"
        )
        val shadowPm = shadowOf(context.packageManager)
        testPackages.forEachIndexed { idx, pkg ->
            val pkgInfo = PackageInfo().apply {
                packageName = pkg
                applicationInfo = ApplicationInfo().apply {
                    packageName = pkg
                    name = "Recents App $idx"
                }
            }
            shadowPm.installPackage(pkgInfo)
            db.appDao().insertApp(
                AppEntity(
                    packageName = pkg,
                    appName = "Recents App $idx",
                    isFrozen = false,
                    isPinned = true,
                    isSystemApp = false,
                    versionName = "1.0"
                )
            )
            db.pinnedAppDao().insertPinned(PinnedAppEntity(packageName = pkg, displayOrder = idx))
        }

        val controller = Robolectric.buildService(TempLaunchService::class.java)
        val service = controller.create().get()
        val frozenPackages = mutableListOf<String>()
        val recentsCleared = java.util.concurrent.atomic.AtomicBoolean(false)

        service.recentsPollIntervalMs = 40L
        service.recentsConfirmIntervalMs = 30L
        service.recentsDumpProvider = {
            if (!recentsCleared.get()) {
                testPackages.mapIndexed { idx, pkg ->
                    "* Recent #$idx: Task{t$idx #$idx type=standard A=1020$idx:$pkg}"
                }.joinToString("\n")
            } else {
                "ACTIVITY MANAGER RECENT TASKS (dumpsys activity recents)\n  (nothing)"
            }
        }
        service.freezeExecutor = { pkg, _ ->
            delay(20L)
            frozenPackages.add(pkg)
            true
        }

        try {
            testPackages.forEach { pkg ->
                val startIntent = Intent(context, TempLaunchService::class.java).apply {
                    action = TempLaunchService.ACTION_START_TEMP_LAUNCH
                    putExtra(TempLaunchService.EXTRA_PKG_NAME, pkg)
                    putExtra(TempLaunchService.EXTRA_TIMEOUT_MINS, 5)
                    putExtra(TempLaunchService.EXTRA_AUTO_FREEZE_RECENT, true)
                    putExtra(TempLaunchService.EXTRA_ALREADY_LAUNCHED, true)
                }
                service.onStartCommand(startIntent, 0, 1)
            }

            // Allow initial poll(s) to mark all 4 apps as seen in recents
            delay(180L)
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            assertEquals(4, TempLaunchService.activeSessionsFlow.value.size)

            // Simulate user tapping "Close All" in Recents (also triggers onTaskRemoved when Open App is in Recents)
            recentsCleared.set(true)
            service.onTaskRemoved(null)

            val deadline = System.currentTimeMillis() + 5_000L
            while (frozenPackages.size < 4 && System.currentTimeMillis() < deadline) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                delay(20L)
            }
            val stopDeadline = System.currentTimeMillis() + 2_000L
            while (TempLaunchService.isRunning && System.currentTimeMillis() < stopDeadline) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                delay(20L)
            }

            assertEquals(testPackages.toSet(), frozenPackages.toSet())
            assertTrue(TempLaunchService.activeSessionsFlow.value.isEmpty())
            testPackages.forEach { pkg ->
                val entity = db.appDao().getAppByPackageName(pkg)
                assertNotNull(entity)
                assertTrue("Expected $pkg to be marked frozen in DB after Recents Close All", entity!!.isFrozen)
            }
            val autoFreezeHistory = db.freezeHistoryDao().getAllHistorySync().filter { it.action == "AUTO_FREEZE" }
            assertEquals(testPackages.toSet(), autoFreezeHistory.map { it.packageName }.toSet())
            assertFalse(TempLaunchService.isRunning)
            assertTrue(shadowOf(service).isStoppedBySelf)
        } finally {
            controller.destroy()
        }
    }

    @Test
    fun tempLaunchService_notificationClearAndCloseAllTriggersFreezeAndSyncsDb() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = AppDatabase.getInstance(context)
        db.pinnedAppDao().clearAllPinned()
        db.appDao().clearAllApps()
        db.freezeHistoryDao().clearHistory()

        val testPackages = listOf(
            "com.example.notif1",
            "com.example.notif2",
            "com.example.notif3",
            "com.example.notif4"
        )
        val shadowPm = shadowOf(context.packageManager)
        testPackages.forEachIndexed { idx, pkg ->
            val pkgInfo = PackageInfo().apply {
                packageName = pkg
                applicationInfo = ApplicationInfo().apply {
                    packageName = pkg
                    name = "Notif App $idx"
                }
            }
            shadowPm.installPackage(pkgInfo)
            db.appDao().insertApp(
                AppEntity(
                    packageName = pkg,
                    appName = "Notif App $idx",
                    isFrozen = false,
                    isPinned = true,
                    isSystemApp = false,
                    versionName = "1.0"
                )
            )
            db.pinnedAppDao().insertPinned(PinnedAppEntity(packageName = pkg, displayOrder = idx))
        }

        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        val shadowNotifMgr = shadowOf(notificationManager)
        notificationManager.cancelAll()

        val controller = Robolectric.buildService(TempLaunchService::class.java)
        val service = controller.create().get()
        val frozenPackages = mutableListOf<String>()
        service.freezeExecutor = { pkg, _ ->
            delay(20L)
            frozenPackages.add(pkg)
            true
        }

        try {
            testPackages.forEach { pkg ->
                val startIntent = Intent(context, TempLaunchService::class.java).apply {
                    action = TempLaunchService.ACTION_START_TEMP_LAUNCH
                    putExtra(TempLaunchService.EXTRA_PKG_NAME, pkg)
                    putExtra(TempLaunchService.EXTRA_TIMEOUT_MINS, 5)
                    putExtra(TempLaunchService.EXTRA_SHOW_NOTIFICATION, true)
                    putExtra(TempLaunchService.EXTRA_ALREADY_LAUNCHED, true)
                }
                service.onStartCommand(startIntent, 0, 1)
            }

            val sessions = TempLaunchService.activeSessionsFlow.value
            assertEquals(4, sessions.size)

            val summaryNotif = shadowNotifMgr.getNotification(TempLaunchService.NOTIF_ID_SUMMARY)
            assertNotNull("Expected summary notification", summaryNotif)
            assertNotNull("Summary notification must have deleteIntent for Close All", summaryNotif.deleteIntent)

            // 1. Simulate swiping/clearing 1 individual app notification
            val firstSession = sessions.first { it.packageName == "com.example.notif1" }
            val firstChildNotif = shadowNotifMgr.getNotification(firstSession.notificationId)
            assertNotNull("Expected child notification for notif1", firstChildNotif)
            assertNotNull("Child notification must have deleteIntent", firstChildNotif.deleteIntent)

            val childDeleteIntent = shadowOf(firstChildNotif.deleteIntent).savedIntent
            assertEquals(TempLaunchService.ACTION_FREEZE_NOW, childDeleteIntent.action)
            assertEquals("com.example.notif1", childDeleteIntent.getStringExtra(TempLaunchService.EXTRA_PKG_NAME))
            service.onStartCommand(childDeleteIntent, 0, 2)

            val firstDeadline = System.currentTimeMillis() + 3_000L
            while ("com.example.notif1" !in frozenPackages && System.currentTimeMillis() < firstDeadline) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                delay(20L)
            }
            assertTrue("Expected notif1 to freeze when its notification is cleared", "com.example.notif1" in frozenPackages)
            assertEquals(3, TempLaunchService.activeSessionsFlow.value.size)

            // 2. Simulate tapping "Close All" in the notification shade (summary deleteIntent)
            val updatedSummaryNotif = shadowNotifMgr.getNotification(TempLaunchService.NOTIF_ID_SUMMARY)
            val summaryDeleteIntent = shadowOf(updatedSummaryNotif.deleteIntent).savedIntent
            assertEquals(TempLaunchService.ACTION_FREEZE_ALL, summaryDeleteIntent.action)
            service.onStartCommand(summaryDeleteIntent, 0, 3)

            val allDeadline = System.currentTimeMillis() + 5_000L
            while (frozenPackages.size < 4 && System.currentTimeMillis() < allDeadline) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                delay(20L)
            }
            val stopDeadline = System.currentTimeMillis() + 2_000L
            while (TempLaunchService.isRunning && System.currentTimeMillis() < stopDeadline) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                delay(20L)
            }

            assertEquals(testPackages.toSet(), frozenPackages.toSet())
            assertTrue(TempLaunchService.activeSessionsFlow.value.isEmpty())
            testPackages.forEach { pkg ->
                val entity = db.appDao().getAppByPackageName(pkg)
                assertNotNull(entity)
                assertTrue("Expected $pkg to be marked frozen in DB after notification clear", entity!!.isFrozen)
            }
            val autoFreezeHistory = db.freezeHistoryDao().getAllHistorySync().filter { it.action == "AUTO_FREEZE" }
            assertEquals(testPackages.toSet(), autoFreezeHistory.map { it.packageName }.toSet())
            assertFalse(TempLaunchService.isRunning)
            assertTrue(shadowOf(service).isStoppedBySelf)
        } finally {
            controller.destroy()
        }
    }
}
