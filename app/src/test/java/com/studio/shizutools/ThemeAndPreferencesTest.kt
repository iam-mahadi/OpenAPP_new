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
    fun darkSmokeAndPureDark_honorOpacityAndScrimDim_andMeetWcagContrast() {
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

        val pureLow = FloatingThemeConfig.createConfig(
            presetId = FloatingThemeConfig.PRESET_PURE_DARK,
            customOpacity = 0.30f,
            customScrimDim = 0.15f
        )
        val pureHigh = FloatingThemeConfig.createConfig(
            presetId = FloatingThemeConfig.PRESET_PURE_DARK,
            customOpacity = 0.92f,
            customScrimDim = 0.60f
        )
        assertEquals(0.15f, pureLow.scrimColor.alpha, 0.005f)
        assertEquals(0.60f, pureHigh.scrimColor.alpha, 0.005f)
        assertNotEquals(pureLow.backgroundBrush, pureHigh.backgroundBrush)
        assertEquals(Color(0xFF94A3B8), pureHigh.subtitleColor)
        assertTrue(
            FloatingThemeConfig.contrastRatio(pureHigh.subtitleColor, Color(0xFF05070B)) >= 4.5f
        )
    }

    @Test
    fun lightGlowPresets_andCustomPalettes_andStatusColors_meetWcagAaContrast() {
        // Light glow presets on White card face must achieve >= 4.5:1
        val lightGlowIds = listOf(
            FloatingThemeConfig.PRESET_DYNAMIC_MONET,
            FloatingThemeConfig.PRESET_SUNSET_GLOW,
            FloatingThemeConfig.PRESET_AURORA_GLOW,
            FloatingThemeConfig.PRESET_CYBER_GLOW,
            FloatingThemeConfig.PRESET_ROSE_GLOW,
            FloatingThemeConfig.PRESET_VIOLET_GLOW
        )
        lightGlowIds.forEach { presetId ->
            val cfg = FloatingThemeConfig.createConfig(presetId = presetId)
            val accentRatio = FloatingThemeConfig.contrastRatio(cfg.accentColor, Color.White)
            assertTrue("Accent contrast too low for $presetId: $accentRatio", accentRatio >= 4.5f)
            val presetMeta = FloatingThemeConfig.AVAILABLE_PRESETS.first { it.id == presetId }
            val metaRatio = FloatingThemeConfig.contrastRatio(presetMeta.accentColor, Color.White)
            assertTrue("Preset swatch accent contrast too low for $presetId: $metaRatio", metaRatio >= 4.5f)
        }

        // Custom studio palette backgrounds must pair with >= 4.5:1 title, subtitle, and accent colors
        FloatingThemeConfig.CUSTOM_PALETTE_COLORS.forEach { (colorLong, name) ->
            val bg = Color(colorLong)
            val cfg = FloatingThemeConfig.createConfig(
                presetId = FloatingThemeConfig.PRESET_CUSTOM,
                customBgColor = colorLong,
                useDynamicWallpaperColor = false
            )
            assertTrue(
                "Title contrast failed for $name",
                FloatingThemeConfig.contrastRatio(cfg.titleColor, bg) >= 4.5f
            )
            assertTrue(
                "Subtitle contrast failed for $name",
                FloatingThemeConfig.contrastRatio(cfg.subtitleColor, bg) >= 4.5f
            )
            assertTrue(
                "Accent contrast failed for $name",
                FloatingThemeConfig.contrastRatio(cfg.accentColor, bg) >= 4.5f
            )
        }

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
    fun themeMode_syncsToFloatingFastConfig_andSeedsSettingsViewModelInitialState() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = AppDatabase.getInstance(context)
        val repo = UserPreferencesRepository(context)

        repo.updateThemeMode("DARK")
        assertEquals("DARK", FloatingFastConfig.get(context).themeMode)

        val settingsVm = SettingsViewModel(context, repo, db.freezeHistoryDao())
        assertEquals("DARK", settingsVm.uiState.value.userSettings.themeMode)

        // Ensure context-free SettingsViewModel methods execute cleanly
        settingsVm.loadInitialState()
        settingsVm.checkBatteryOptimization()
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
