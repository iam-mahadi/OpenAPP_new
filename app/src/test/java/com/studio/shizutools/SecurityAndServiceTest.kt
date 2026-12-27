package com.studio.shizutools

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import androidx.test.core.app.ApplicationProvider
import com.studio.shizutools.service.PinnedFolderOverlayService
import com.studio.shizutools.service.TempLaunchService
import com.studio.shizutools.shizuku.OpenAppShellService
import com.studio.shizutools.shizuku.ShizukuManager
import com.studio.shizutools.util.PackageValidator
import com.studio.shizutools.util.ShortcutHelper
import com.studio.shizutools.util.ShortcutLauncherActivity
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
}
