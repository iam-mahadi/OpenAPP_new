package com.studio.shizutools

import android.app.NotificationManager
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.graphics.drawable.ShapeDrawable
import androidx.test.core.app.ApplicationProvider
import com.studio.shizutools.data.db.AppDatabase
import com.studio.shizutools.data.db.AppEntity
import com.studio.shizutools.data.db.FreezeHistoryEntity
import com.studio.shizutools.data.repository.AppInfo
import com.studio.shizutools.data.repository.AppManagerRepository
import com.studio.shizutools.service.TempLaunchService
import com.studio.shizutools.shizuku.ShizukuManager
import com.studio.shizutools.ui.apps.AppsViewModel
import com.studio.shizutools.util.AppIconCache
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LauncherAndCacheTest {

    @Test
    fun parseRecentsVisiblePackages_matchesAllAndroid12To16FormatsAndFiltersTracked() {
        val recentsDump = """
            * Recent #0: Task{a1b2c3 #45 type=standard A=10234:com.whatsapp U=0 visible=false}
              I=com.instagram.android/.activity.MainTabActivity
              realActivity=com.spotify.music/.MainActivity
              origActivity=com.example.alias/.LauncherAlias
            * Recent #1: Task{d4e5f6 #46 type=standard affinity=10235:org.telegram.messenger}
              cmp=org.telegram.messenger/.DefaultIcon
              mActivityComponent=com.discord/.MainActivity
            * Recent #2: Task{999 #47 type=standard A=10100:com.android.settings U=0}
        """.trimIndent()

        val tracked = setOf(
            "com.whatsapp",
            "org.telegram.messenger",
            "com.instagram.android",
            "com.spotify.music",
            "com.example.alias",
            "com.discord",
            "com.frozen.unseen"
        )

        val matched = TempLaunchService.parseRecentsVisiblePackages(recentsDump, tracked)
        assertTrue("com.whatsapp" in matched)
        assertTrue("org.telegram.messenger" in matched)
        assertTrue("com.instagram.android" in matched)
        assertTrue("com.spotify.music" in matched)
        assertTrue("com.example.alias" in matched)
        assertTrue("com.discord" in matched)
        assertFalse("com.android.settings" in matched)
        assertFalse("com.frozen.unseen" in matched)
    }

    @Test
    fun freezeHistoryDao_countsFreezeAndAutoFreezeOnly() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = AppDatabase.getInstance(context)
        db.freezeHistoryDao().clearHistory()

        db.freezeHistoryDao().insertAllHistory(
            listOf(
                FreezeHistoryEntity(packageName = "com.a", appName = "A", action = "FREEZE", timestamp = 1L),
                FreezeHistoryEntity(packageName = "com.b", appName = "B", action = "AUTO_FREEZE", timestamp = 2L),
                FreezeHistoryEntity(packageName = "com.c", appName = "C", action = "UNFREEZE", timestamp = 3L),
                FreezeHistoryEntity(packageName = "com.d", appName = "D", action = "TEMP_LAUNCH", timestamp = 4L)
            )
        )

        val total = db.freezeHistoryDao().getTotalFreezeCount().first()
        assertEquals(2, total)
    }

    @Test
    fun appDao_batchQueryReturnsRequestedPackagesOnly() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = AppDatabase.getInstance(context)
        db.appDao().clearAllApps()
        db.appDao().insertApps(
            listOf(
                AppEntity("com.one", "One", isFrozen = true, isPinned = true, isSystemApp = false, versionName = "1.0"),
                AppEntity("com.two", "Two", isFrozen = false, isPinned = true, isSystemApp = false, versionName = "1.0"),
                AppEntity("com.three", "Three", isFrozen = false, isPinned = false, isSystemApp = false, versionName = "1.0")
            )
        )

        val batch = db.appDao().getAppsByPackageNames(listOf("com.one", "com.three"))
        assertEquals(setOf("com.one", "com.three"), batch.map { it.packageName }.toSet())
    }

    @Test
    fun appIconCache_retainsPinnedAcrossTrimMemory_clearsOnLowMemory_andHandlesNonSquareAndErrors() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        AppIconCache.init(context)
        AppIconCache.onLowMemory()

        val pinnedBmp = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888)
        val regularBmp = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888)

        AppIconCache.put("com.pinned.keep", pinnedBmp, isPinned = true)
        AppIconCache.put("com.regular.drop", regularBmp, isPinned = false)

        // Background trim evicts allAppsCache but preserves pinnedIconCache
        AppIconCache.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_BACKGROUND)
        assertNotNull(AppIconCache.get("com.pinned.keep"))
        assertNull(AppIconCache.get("com.regular.drop"))

        // Low memory clears both tiers
        AppIconCache.onLowMemory()
        assertNull(AppIconCache.get("com.pinned.keep"))

        // Broken drawable returns null rather than a blank bitmap
        val throwingDrawable = object : Drawable() {
            override fun draw(canvas: Canvas) {
                throw IllegalStateException("broken drawable")
            }
            override fun setAlpha(alpha: Int) {}
            override fun setColorFilter(colorFilter: ColorFilter?) {}
            @Deprecated("Deprecated in Java")
            override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
            override fun getIntrinsicWidth(): Int = 64
            override fun getIntrinsicHeight(): Int = 64
        }
        assertNull(AppIconCache.drawableToBitmap(throwingDrawable, targetSizePx = 96))

        // Non-square drawable produces ARGB_8888 square target without distortion
        val wideDrawable = ShapeDrawable().apply {
            intrinsicWidth = 200
            intrinsicHeight = 100
        }
        val rendered = AppIconCache.drawableToBitmap(wideDrawable, targetSizePx = 96)
        assertNotNull(rendered)
        assertEquals(96, rendered!!.width)
        assertEquals(96, rendered.height)
        assertEquals(Bitmap.Config.ARGB_8888, rendered.config)
    }

    @Test
    fun tempLaunchService_alreadyLaunchedExtraPropagatedToServiceIntent() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pm = shadowOf(context.packageManager)
        pm.installPackage(
            PackageInfo().apply {
                packageName = "com.example.launched"
                applicationInfo = ApplicationInfo().apply {
                    packageName = "com.example.launched"
                    name = "Launched App"
                }
            }
        )

        TempLaunchService.startService(
            context = context,
            packageName = "com.example.launched",
            timeoutMinutes = 10,
            autoFreezeRecent = true,
            showNotification = true,
            alreadyLaunched = true
        )

        val startedIntent: Intent? =
            shadowOf(ApplicationProvider.getApplicationContext<android.app.Application>()).nextStartedService
        assertNotNull(startedIntent)
        assertTrue(startedIntent!!.getBooleanExtra(TempLaunchService.EXTRA_ALREADY_LAUNCHED, false))
    }

    @Test
    fun appsViewModel_guardsToggleFreezeWhenShizukuInactive_andProducesImmutableList() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = AppDatabase.getInstance(context)
        val repo = AppManagerRepository(
            context = context,
            appDao = db.appDao(),
            pinnedAppDao = db.pinnedAppDao(),
            freezeHistoryDao = db.freezeHistoryDao(),
            database = db
        )
        val vm = AppsViewModel(repo)
        val state = vm.uiState.value
        val immutableCheck: ImmutableList<AppInfo> = state.appsList
        assertTrue(immutableCheck.isEmpty())

        // With Shizuku binder not running, toggleFreeze rejects cleanly with message
        val dummyApp = AppInfo(
            packageName = "com.example.test",
            appName = "Test App",
            isFrozen = false,
            isPinned = false,
            isSystemApp = false,
            versionName = "1.0"
        )
        if (!ShizukuManager.isServiceRunning.value) {
            vm.toggleFreeze(dummyApp)
            assertNotNull(vm.actionMessage.value)
        }
    }

    @Test
    fun tempLaunchService_assignsUniqueNotificationIdsAndDistinctPendingIntentsAcrossPackages() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pm = shadowOf(context.packageManager)
        listOf("com.alpha.app", "com.beta.app").forEach { pkg ->
            pm.installPackage(
                PackageInfo().apply {
                    packageName = pkg
                    applicationInfo = ApplicationInfo().apply {
                        packageName = pkg
                        name = pkg
                    }
                }
            )
        }

        val controller = Robolectric.buildService(TempLaunchService::class.java)
        val service = controller.create().get()
        try {
            service.onStartCommand(
                Intent(context, TempLaunchService::class.java).apply {
                    action = TempLaunchService.ACTION_START_TEMP_LAUNCH
                    putExtra(TempLaunchService.EXTRA_PKG_NAME, "com.alpha.app")
                    putExtra(TempLaunchService.EXTRA_TIMEOUT_MINS, 5)
                    putExtra(TempLaunchService.EXTRA_SHOW_NOTIFICATION, true)
                    putExtra(TempLaunchService.EXTRA_ALREADY_LAUNCHED, true)
                },
                0,
                1
            )
            service.onStartCommand(
                Intent(context, TempLaunchService::class.java).apply {
                    action = TempLaunchService.ACTION_START_TEMP_LAUNCH
                    putExtra(TempLaunchService.EXTRA_PKG_NAME, "com.beta.app")
                    putExtra(TempLaunchService.EXTRA_TIMEOUT_MINS, 5)
                    putExtra(TempLaunchService.EXTRA_SHOW_NOTIFICATION, true)
                    putExtra(TempLaunchService.EXTRA_ALREADY_LAUNCHED, true)
                },
                0,
                2
            )

            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val posted = shadowOf(nm).allNotifications
                .filter { it.extras.getString("android.title") in setOf("com.alpha.app", "com.beta.app") }
            assertEquals(2, posted.size)

            val freezeIntents = posted.mapNotNull { notif ->
                notif.actions?.firstOrNull { it.title == "Freeze" }?.actionIntent
            }
            assertEquals(2, freezeIntents.size)
            assertFalse(freezeIntents[0] == freezeIntents[1])

            val ids = TempLaunchService.activeSessionsFlow.value.map { it.notificationId }.toSet()
            assertEquals(2, ids.size)
        } finally {
            // Stop service sessions so TempLaunchService.isRunning resets cleanly for subsequent tests
            service.onStartCommand(
                Intent(context, TempLaunchService::class.java).apply {
                    action = TempLaunchService.ACTION_KEEP_ACTIVE
                    putExtra(TempLaunchService.EXTRA_PKG_NAME, "com.alpha.app")
                },
                0,
                3
            )
            service.onStartCommand(
                Intent(context, TempLaunchService::class.java).apply {
                    action = TempLaunchService.ACTION_KEEP_ACTIVE
                    putExtra(TempLaunchService.EXTRA_PKG_NAME, "com.beta.app")
                },
                0,
                4
            )
            controller.destroy()
            TempLaunchService.setActiveSessionsForTesting(emptyList())
        }
    }
}
