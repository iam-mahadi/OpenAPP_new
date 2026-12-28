package com.studio.shizutools

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import androidx.compose.ui.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.studio.shizutools.data.db.AppDatabase
import com.studio.shizutools.data.preferences.FloatingThemeConfig
import com.studio.shizutools.data.preferences.UserPreferencesRepository
import com.studio.shizutools.data.repository.AppInfo
import com.studio.shizutools.data.repository.AppManagerRepository
import com.studio.shizutools.service.TempLaunchService
import com.studio.shizutools.ui.apps.AppsViewModel
import com.studio.shizutools.ui.settings.SettingsViewModel
import com.studio.shizutools.ui.theme.DarkSurface
import com.studio.shizutools.ui.theme.LightSurface
import com.studio.shizutools.ui.theme.StatusDotActiveDark
import com.studio.shizutools.ui.theme.StatusDotActiveLight
import com.studio.shizutools.ui.theme.StatusDotFrozenDark
import com.studio.shizutools.ui.theme.StatusDotFrozenLight
import com.studio.shizutools.ui.theme.StatusGreen
import com.studio.shizutools.ui.theme.StatusGreenDark
import com.studio.shizutools.ui.theme.StatusRed
import com.studio.shizutools.ui.theme.StatusRedDark
import com.studio.shizutools.util.FloatingFastConfig
import com.studio.shizutools.util.FloatingFastSnapshot
import com.studio.shizutools.util.ShortcutHelper
import com.studio.shizutools.util.ShortcutLauncherActivity
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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
class ThemeAndPreferencesTest {

    @Test
    fun wallpaperDarkAndBottomDrawer_honorOpacityAndScrimDim_andMeetWcagContrast() {
        val smokeLow = FloatingThemeConfig.createConfig(
            presetId = FloatingThemeConfig.PRESET_DARK_SMOKE,
            customOpacity = 0.25f,
            customScrimDim = 0.10f
        )
        val smokeHigh = FloatingThemeConfig.createConfig(
            presetId = FloatingThemeConfig.PRESET_DARK_SMOKE,
            customOpacity = 0.95f,
            customScrimDim = 0.55f
        )
        assertEquals(0.10f, smokeLow.scrimColor.alpha, 0.005f)
        assertEquals(0.55f, smokeHigh.scrimColor.alpha, 0.005f)
        assertNotEquals(smokeLow.backgroundBrush, smokeHigh.backgroundBrush)
        assertEquals(0, smokeHigh.cardElevationDp)
        assertTrue(smokeHigh.isDark)

        val bottomDrawer = FloatingThemeConfig.createConfig(
            presetId = FloatingThemeConfig.PRESET_BOTTOM_SHEET,
            customOpacity = 0.85f,
            customScrimDim = 0.40f
        )
        assertEquals(androidx.compose.ui.Alignment.BottomCenter, bottomDrawer.windowAlignment)
        assertTrue(bottomDrawer.showDragHandle)
        assertTrue(bottomDrawer.isDark)
        assertTrue(
            FloatingThemeConfig.contrastRatio(bottomDrawer.subtitleColor, Color(0xFF05070B)) >= 4.5f
        )
        assertTrue(
            FloatingThemeConfig.contrastRatio(bottomDrawer.accentColor, Color(0xFF05070B)) >= 4.5f
        )
    }

    @Test
    fun wallpaperPresets_andDistinctDesigns_andStatusColors_meetWcagAaContrast() {
        assertEquals(5, FloatingThemeConfig.AVAILABLE_PRESETS.size)

        val lightPresetIds = listOf(
            FloatingThemeConfig.PRESET_DYNAMIC_MONET,
            FloatingThemeConfig.PRESET_TOP_DOCK,
            FloatingThemeConfig.PRESET_COMPACT_HALO
        )
        lightPresetIds.forEach { presetId ->
            val cfg = FloatingThemeConfig.createConfig(presetId = presetId)
            assertFalse(cfg.isDark)
            assertEquals(0, cfg.cardElevationDp)
            val accentRatio = FloatingThemeConfig.contrastRatio(cfg.accentColor, Color.White)
            assertTrue("Accent contrast too low for $presetId: $accentRatio", accentRatio >= 4.5f)
            val presetMeta = FloatingThemeConfig.AVAILABLE_PRESETS.first { it.id == presetId }
            val metaRatio = FloatingThemeConfig.contrastRatio(presetMeta.accentColor, Color.White)
            assertTrue("Preset swatch accent contrast too low for $presetId: $metaRatio", metaRatio >= 4.5f)
        }

        // Verify distinct layout styles
        val topDock = FloatingThemeConfig.createConfig(FloatingThemeConfig.PRESET_TOP_DOCK)
        assertEquals(androidx.compose.ui.Alignment.TopCenter, topDock.windowAlignment)

        val capsule = FloatingThemeConfig.createConfig(FloatingThemeConfig.PRESET_COMPACT_HALO)
        assertEquals(androidx.compose.ui.Alignment.Center, capsule.windowAlignment)
        assertTrue(capsule.showHeaderBand)
        assertEquals(50, capsule.tileCornerRadiusDp)

        // Legacy removed preset IDs migrate cleanly to Wallpaper Light / Dark
        assertEquals(
            FloatingThemeConfig.PRESET_DARK_SMOKE,
            FloatingThemeConfig.createConfig(FloatingThemeConfig.PRESET_PURE_DARK).presetId
        )
        assertEquals(
            FloatingThemeConfig.PRESET_DYNAMIC_MONET,
            FloatingThemeConfig.createConfig("SUNSET_GLOW").presetId
        )

        // Status dots and light/dark StatusGreen & StatusRed must meet WCAG AA >= 4.5:1
        assertTrue(FloatingThemeConfig.contrastRatio(StatusGreen, LightSurface) >= 4.5f)
        assertTrue(FloatingThemeConfig.contrastRatio(StatusRed, LightSurface) >= 4.5f)
        assertTrue(FloatingThemeConfig.contrastRatio(StatusGreenDark, DarkSurface) >= 4.5f)
        assertTrue(FloatingThemeConfig.contrastRatio(StatusRedDark, DarkSurface) >= 4.5f)
        assertTrue(FloatingThemeConfig.contrastRatio(StatusDotFrozenLight, LightSurface) >= 4.5f)
        assertTrue(FloatingThemeConfig.contrastRatio(StatusDotActiveLight, LightSurface) >= 4.5f)
        assertTrue(FloatingThemeConfig.contrastRatio(StatusDotFrozenDark, DarkSurface) >= 4.5f)
        assertTrue(FloatingThemeConfig.contrastRatio(StatusDotActiveDark, DarkSurface) >= 4.5f)
    }

    @Test
    fun themeMode_andFreezeHistoryEnabled_syncToFloatingFastConfig_andSettingsViewModel() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = AppDatabase.getInstance(context)
        val repo = UserPreferencesRepository(context)

        repo.updateThemeMode("DARK")
        assertEquals("DARK", FloatingFastConfig.get(context).themeMode)

        repo.updateFreezeHistoryEnabled(false)
        assertFalse(FloatingFastConfig.get(context).freezeHistoryEnabled)
        repo.updateFreezeHistoryEnabled(true)
        assertTrue(FloatingFastConfig.get(context).freezeHistoryEnabled)

        val settingsVm = SettingsViewModel(context, repo, db.freezeHistoryDao())
        assertEquals("DARK", settingsVm.uiState.value.userSettings.themeMode)

        // Ensure context-free SettingsViewModel methods execute cleanly
        settingsVm.loadInitialState()
        settingsVm.checkBatteryOptimization()
        settingsVm.createPinnedFolderShortcut()
        delay(50L)
        assertFalse(settingsVm.uiState.value.isOperationInProgress)
    }

    @Test
    fun appsViewModel_blocksCriticalPackageFreezeUnlessExplicitlyAllowed() {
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
        val criticalApp = AppInfo(
            packageName = "com.android.systemui",
            appName = "System UI",
            isFrozen = false,
            isPinned = false,
            isSystemApp = true,
            versionName = "16",
            isCritical = true
        )

        vm.toggleFreeze(criticalApp)
        val msg = vm.actionMessage.value
        assertNotNull(msg)
        assertTrue(msg!!.contains("critical", ignoreCase = true))

        // With allowCritical = true, it bypasses the critical guard and hits the Shizuku check
        vm.clearActionMessage()
        vm.toggleFreeze(criticalApp, allowCritical = true)
        val afterConfirmMsg = vm.actionMessage.value
        assertNotNull(afterConfirmMsg)
        assertFalse(afterConfirmMsg!!.contains("safety dialog", ignoreCase = true))
    }

    @Test
    fun shortcutLauncherActivity_alwaysUsesLiveSettingsTimeoutInsteadOfStaleExtra() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val app = context as Application
        shadowOf(app).clearStartedServices()

        val pm = shadowOf(context.packageManager)
        pm.installPackage(
            PackageInfo().apply {
                packageName = "com.test.livetimeout"
                applicationInfo = ApplicationInfo().apply {
                    packageName = "com.test.livetimeout"
                    nonLocalizedLabel = "Live Timeout App"
                }
            }
        )

        val repo = UserPreferencesRepository(context)
        repo.updateTimeoutMinutes(25)
        FloatingFastConfig.save(context, FloatingFastSnapshot(themeMode = "DARK"))

        val launchIntent = Intent(context, ShortcutLauncherActivity::class.java).apply {
            action = ShortcutHelper.ACTION_TEMP_LAUNCH
            putExtra(ShortcutHelper.EXTRA_PACKAGE_NAME, "com.test.livetimeout")
            // Stale 12m extra baked into an old shortcut must be ignored
            putExtra(ShortcutHelper.EXTRA_TIMEOUT_MINUTES, 12)
        }
        val controller = Robolectric.buildActivity(ShortcutLauncherActivity::class.java, launchIntent)
        controller.create()

        // Wait for Dispatchers.IO coroutine inside ShortcutLauncherActivity to start TempLaunchService
        var startedServiceIntent: Intent? = null
        repeat(40) {
            val next = shadowOf(app).nextStartedService
            if (next != null) {
                startedServiceIntent = next
                return@repeat
            }
            delay(25L)
        }
        assertNotNull(startedServiceIntent)
        assertEquals(TempLaunchService::class.java.name, startedServiceIntent!!.component?.className)
        assertEquals(25, startedServiceIntent!!.getIntExtra(TempLaunchService.EXTRA_TIMEOUT_MINS, -1))
    }
}
