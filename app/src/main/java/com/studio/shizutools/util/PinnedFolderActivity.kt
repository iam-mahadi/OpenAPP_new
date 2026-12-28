package com.studio.shizutools.util

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.studio.shizutools.OpenAppApplication
import com.studio.shizutools.data.db.FreezeHistoryEntity
import com.studio.shizutools.data.preferences.UserSettings
import com.studio.shizutools.data.repository.AppInfo
import com.studio.shizutools.service.PinnedFolderOverlayService
import com.studio.shizutools.service.TempLaunchService
import com.studio.shizutools.shizuku.ShizukuManager
import com.studio.shizutools.ui.components.LightFloatingFolderView
import com.studio.shizutools.ui.theme.ShizuToolsTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * PinnedFolderActivity acts as the entry point for the "Pinned Folder" home screen shortcut.
 * If SYSTEM_ALERT_WINDOW (display over other apps) permission is granted, it instantly triggers
 * PinnedFolderOverlayService and finishes with 0ms transition delay.
 * If permission is not yet granted, it renders the frosted-glass floating folder
 * locked immediately to the exact user-configured dimensions from FloatingFastConfig.
 */
class PinnedFolderActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // 1. Check if overlay permission is granted
        val canDrawOverlay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(this)
        } else {
            true
        }

        if (canDrawOverlay) {
            // Instant 0ms system overlay launch!
            PinnedFolderOverlayService.startOverlay(this)
            finish()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
            } else {
                @Suppress("DEPRECATION")
                overridePendingTransition(0, 0)
            }
            return
        }

        // 2. Fallback: Full-screen translucent window so scrim fills screen and taps outside dismiss cleanly
        enableEdgeToEdge()
        try {
            window.setBackgroundDrawableResource(android.R.color.transparent)
            window.setLayout(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                window.attributes = window.attributes.apply {
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
        } catch (e: Exception) {
            Log.e("PinnedFolderActivity", "Error setting full-screen window layout", e)
        }

        val initialThemeMode = FloatingFastConfig.get(applicationContext).themeMode
        setContent {
            val repo = remember { OpenAppApplication.preferencesRepository(applicationContext) }
            val userSettings by repo.userSettingsFlow.collectAsStateWithLifecycle(
                initialValue = UserSettings(themeMode = initialThemeMode)
            )
            ShizuToolsTheme(themeMode = userSettings.themeMode) {
                LightFloatingFolderView(
                    onDismiss = { finish() },
                    onAppClick = { appInfo -> launchAppFromFolder(appInfo) },
                    showPermissionBanner = true
                )
            }
        }
    }

    private fun launchAppFromFolder(appInfo: AppInfo) {
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val repo = OpenAppApplication.preferencesRepository(applicationContext)
                val settings = repo.userSettingsFlow.first()
                val db = OpenAppApplication.database(applicationContext)

                // 1. Unfreeze via Shizuku and sync Room state
                try {
                    val unfreezeRes = ShizukuManager.unfreezeApp(appInfo.packageName)
                    if (unfreezeRes.success) {
                        runCatching {
                            db.appDao().updateFreezeState(appInfo.packageName, false)
                        }
                    }
                } catch (e: Exception) {
                    Log.e("PinnedFolderActivity", "Failed to unfreeze app", e)
                }

                // 2. Record TEMP_LAUNCH history (if enabled)
                if (settings.freezeHistoryEnabled) {
                    runCatching {
                        db.freezeHistoryDao().insertHistory(
                            FreezeHistoryEntity(
                                packageName = appInfo.packageName,
                                appName = appInfo.appName,
                                action = "TEMP_LAUNCH"
                            )
                        )
                    }
                }

                // 3. Start auto-freeze service without duplicating unfreeze/launch
                try {
                    TempLaunchService.startService(
                        context = applicationContext,
                        packageName = appInfo.packageName,
                        timeoutMinutes = settings.timeoutMinutes,
                        autoFreezeRecent = settings.autoDisableOnRecentClear,
                        showNotification = settings.showPersistentNotification,
                        alreadyLaunched = true
                    )
                } catch (e: Exception) {
                    Log.e("PinnedFolderActivity", "Failed to start TempLaunchService", e)
                }

                // 4. Launch target app and dismiss immediately without exit animation glow
                val launchIntent = packageManager.getLaunchIntentForPackage(appInfo.packageName)?.apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                }
                withContext(Dispatchers.Main) {
                    if (launchIntent != null) {
                        startActivity(launchIntent)
                    }
                    finish()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
                    } else {
                        @Suppress("DEPRECATION")
                        overridePendingTransition(0, 0)
                    }
                }
            } catch (e: Exception) {
                Log.e("PinnedFolderActivity", "Error in launchAppFromFolder", e)
                withContext(Dispatchers.Main) {
                    finish()
                }
            }
        }
    }
}
