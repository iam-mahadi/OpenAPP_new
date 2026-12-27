package com.studio.shizutools

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import android.provider.Settings
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.test.core.app.ApplicationProvider
import com.studio.shizutools.data.preferences.UserPreferencesRepository
import com.studio.shizutools.service.PinnedFolderOverlayService
import com.studio.shizutools.service.TempLaunchService
import com.studio.shizutools.shizuku.ShizukuManager
import com.studio.shizutools.ui.home.formatRemainingDuration
import com.studio.shizutools.util.FloatingFastConfig
import com.studio.shizutools.util.PinnedFolderActivity
import com.studio.shizutools.util.ShortcutHelper
import kotlinx.coroutines.runBlocking
import java.util.Locale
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
class CompatibilityAndIntentsTest {

    @Test
    fun tempLaunchService_usesMonochromeIcon_setsLiveUpdateCharacteristics_andUsesActionMainContentIntent() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pm = shadowOf(context.packageManager)
        pm.installPackage(
            PackageInfo().apply {
                packageName = "com.test.liveupdate"
                applicationInfo = ApplicationInfo().apply {
                    packageName = "com.test.liveupdate"
                    nonLocalizedLabel = "Live App"
                }
            }
        )

        val controller = Robolectric.buildService(TempLaunchService::class.java)
        val service = controller.create().get()
        try {
            service.onStartCommand(
                Intent(context, TempLaunchService::class.java).apply {
                    action = TempLaunchService.ACTION_START_TEMP_LAUNCH
                    putExtra(TempLaunchService.EXTRA_PKG_NAME, "com.test.liveupdate")
                    putExtra(TempLaunchService.EXTRA_TIMEOUT_MINS, 5)
                    putExtra(TempLaunchService.EXTRA_SHOW_NOTIFICATION, true)
                    putExtra(TempLaunchService.EXTRA_ALREADY_LAUNCHED, true)
                },
                0,
                1
            )

            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val childNotif = shadowOf(nm).allNotifications
                .firstOrNull { it.extras.getString("android.title") == "Live App" }
            assertNotNull(childNotif)
            childNotif!!

            assertEquals(R.drawable.ic_stat_openapp, childNotif.smallIcon.resId)
            assertTrue((childNotif.flags and Notification.FLAG_ONGOING_EVENT) != 0)
            assertTrue((childNotif.flags and Notification.FLAG_GROUP_SUMMARY) == 0)
            assertTrue(childNotif.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
            assertTrue(childNotif.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN))
            if (Build.VERSION.SDK_INT >= 36) {
                assertEquals("5m", childNotif.shortCriticalText?.toString())
                assertTrue(NotificationCompat.isRequestPromotedOngoing(childNotif))
                // Verify hasPromotableCharacteristics() executes cleanly on SDK 36 without throwing
                childNotif.hasPromotableCharacteristics()
            }

            // ContentIntent targeting MainActivity must include ACTION_MAIN + CATEGORY_LAUNCHER
            // and no custom data URI so it complies with enforceIntentFilter
            val contentIntent = shadowOf(childNotif.contentIntent).savedIntent
            assertEquals(Intent.ACTION_MAIN, contentIntent.action)
            assertTrue(contentIntent.categories?.contains(Intent.CATEGORY_LAUNCHER) == true)
            assertNull(contentIntent.data)

            val summaryNotif = shadowOf(nm).getNotification(TempLaunchService.NOTIF_ID_SUMMARY)
            assertNotNull(summaryNotif)
            assertEquals(R.drawable.ic_stat_openapp, summaryNotif.smallIcon.resId)
            val summaryIntent = shadowOf(summaryNotif.contentIntent).savedIntent
            assertEquals(Intent.ACTION_MAIN, summaryIntent.action)
            assertTrue(summaryIntent.categories?.contains(Intent.CATEGORY_LAUNCHER) == true)
            assertNull(summaryIntent.data)
        } finally {
            service.onStartCommand(
                Intent(context, TempLaunchService::class.java).apply {
                    action = TempLaunchService.ACTION_KEEP_ACTIVE
                    putExtra(TempLaunchService.EXTRA_PKG_NAME, "com.test.liveupdate")
                },
                0,
                2
            )
            controller.destroy()
            TempLaunchService.setActiveSessionsForTesting(emptyList())
        }
    }

    @Test
    fun pinnedFolderOverlayService_usesMonochromeIcon_andSetsActionOpenFolderOnFallbackIntent() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val app = context as Application
        shadowOf(app).clearStartedServices()
        shadowOf(app).clearNextStartedActivities()

        val controller = Robolectric.buildService(PinnedFolderOverlayService::class.java)
        val service = controller.create().get()
        try {
            assertFalse(Settings.canDrawOverlays(context))
            service.onStartCommand(
                Intent(context, PinnedFolderOverlayService::class.java).apply {
                    action = PinnedFolderOverlayService.ACTION_SHOW_OVERLAY
                },
                0,
                1
            )

            val startedActivity = shadowOf(app).nextStartedActivity
            assertNotNull(startedActivity)
            assertEquals(PinnedFolderActivity::class.java.name, startedActivity.component?.className)
            assertEquals(ShortcutHelper.ACTION_OPEN_FOLDER, startedActivity.action)

            val foregroundNotif = service.buildNotification()
            assertNotNull(foregroundNotif)
            assertEquals(R.drawable.ic_stat_openapp, foregroundNotif.smallIcon.resId)
        } finally {
            controller.destroy()
        }
    }

    @Test
    fun shortcutHelper_usesUnifiedActionTempLaunch_andMainActivityHandlesShortcutWithLabel() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pm = shadowOf(context.packageManager)
        pm.installPackage(
            PackageInfo().apply {
                packageName = "com.test.shortcutapp"
                applicationInfo = ApplicationInfo().apply {
                    packageName = "com.test.shortcutapp"
                    nonLocalizedLabel = "Resolved Shortcut Label"
                }
            }
        )

        val shortcutManager = context.getSystemService(ShortcutManager::class.java)
        shadowOf(shortcutManager).setIsRequestPinShortcutSupported(true)

        val requested = ShortcutHelper.createHomeShortcut(
            context = context,
            packageName = "com.test.shortcutapp",
            appName = "Resolved Shortcut Label",
            timeoutMinutes = 5
        )
        assertTrue(requested)

        // Check via platform ShortcutManager for exact pinned intent action
        val platformTarget = shortcutManager.pinnedShortcuts
            .firstOrNull { it.id == "shortcut_temp_com.test.shortcutapp" }
        assertNotNull(platformTarget)
        assertEquals(ShortcutHelper.ACTION_TEMP_LAUNCH, platformTarget?.intent?.action)
        assertEquals("com.test.shortcutapp", platformTarget?.intent?.getStringExtra(ShortcutHelper.EXTRA_PACKAGE_NAME))

        // MainActivity handles unified ACTION_TEMP_LAUNCH without crashing and resolves real label
        val mainIntent = Intent(context, MainActivity::class.java).apply {
            action = ShortcutHelper.ACTION_TEMP_LAUNCH
            putExtra(ShortcutHelper.EXTRA_PACKAGE_NAME, "com.test.shortcutapp")
        }
        val mainController = Robolectric.buildActivity(MainActivity::class.java, mainIntent)
        mainController.create().start().resume()
        assertNotNull(mainController.get())
    }

    @Test
    fun pinnedFolderActivity_usesMatchParentFullScreenWindowWhenOverlayNotGranted() {
        val controller = Robolectric.buildActivity(PinnedFolderActivity::class.java)
        val activity = controller.create().get()
        assertFalse(activity.isFinishing)
        assertEquals(WindowManager.LayoutParams.MATCH_PARENT, activity.window.attributes.width)
        assertEquals(WindowManager.LayoutParams.MATCH_PARENT, activity.window.attributes.height)
    }

    @Test
    fun formatRemainingDuration_formatsHoursMinutesSecondsWithUsLocale() {
        val prevLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("bn-BD"))
            assertEquals("00:00", formatRemainingDuration(-5))
            assertEquals("05:09", formatRemainingDuration(309))
            assertEquals("59:59", formatRemainingDuration(3599))
            assertEquals("01:00:00", formatRemainingDuration(3600))
            assertEquals("11:59:59", formatRemainingDuration(43199))
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun manifest_declaresLeanbackLauncherAndTvBannerForAndroidTv() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val leanbackIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
            setPackage(context.packageName)
        }
        val resolved = context.packageManager.queryIntentActivities(leanbackIntent, 0)
        assertTrue(resolved.any { it.activityInfo.name == MainActivity::class.java.name })
        assertTrue(context.applicationInfo.banner != 0)
    }

    @Test
    fun shizukuStatus_andAggressiveOptimizationProfileSync_workSafely() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertFalse(ShizukuManager.checkStatus())
        assertFalse(ShizukuManager.isPreV11Unsupported.value)

        val prefRepo = UserPreferencesRepository(context)
        prefRepo.updateOptimizationProfile("AGGRESSIVE")
        assertEquals("AGGRESSIVE", FloatingFastConfig.get(context).optimizationProfile)
    }

    @Test
    fun parseRecentsVisiblePackages_recognizesAllAndroid12To16DumpsysFormats() {
        val dumpsysOutput = """
            * Recent #0: Task{abc #101 type=standard A=10123:com.test.alpha U=0 visible=true}
              intent={flg=0x10800000 cmp=com.test.delta/com.test.delta.HomeActivity}
            * Recent #1: Task{def #102 type=standard affinity=10124:com.test.bravo U=0}
              I=com.test.charlie/.MainActivity
            * Recent #2: Task{ghi #103 realActivity=com.test.echo/.SplashActivity origActivity=com.test.golf/.Launcher}
              mActivityComponent=com.test.foxtrot/.Entry
            * Recent #3: Task{jkl #104 A=10999:com.untracked.noise cmp=com.untracked.noise/.Main}
        """.trimIndent()

        val tracked = setOf(
            "com.test.alpha",
            "com.test.bravo",
            "com.test.charlie",
            "com.test.delta",
            "com.test.echo",
            "com.test.foxtrot",
            "com.test.golf",
            "com.test.missing"
        )

        val visible = TempLaunchService.parseRecentsVisiblePackages(dumpsysOutput, tracked)
        assertEquals(
            setOf(
                "com.test.alpha",
                "com.test.bravo",
                "com.test.charlie",
                "com.test.delta",
                "com.test.echo",
                "com.test.foxtrot",
                "com.test.golf"
            ),
            visible
        )
        assertFalse("com.test.missing" in visible)
        assertFalse("com.untracked.noise" in visible)
    }

    @Test
    fun shortcutHelper_drawableToIconCompat_preservesAspectRatioWithFitCenter() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val wideBitmap = Bitmap.createBitmap(200, 100, Bitmap.Config.ARGB_8888)
        val drawable = BitmapDrawable(context.resources, wideBitmap)

        val iconCompat = ShortcutHelper.drawableToIconCompat(drawable)
        assertEquals(IconCompat.TYPE_BITMAP, iconCompat.type)
        // 200x100 scaled uniformly to fit 192x192 -> 192x96 centered vertically (top=48, bottom=144)
        assertEquals(0, drawable.bounds.left)
        assertEquals(48, drawable.bounds.top)
        assertEquals(192, drawable.bounds.right)
        assertEquals(144, drawable.bounds.bottom)
    }
}
