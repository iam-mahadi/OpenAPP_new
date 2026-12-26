package com.studio.shizutools.util

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.lifecycleScope
import com.studio.shizutools.data.preferences.UserPreferencesRepository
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

        // 2. Fallback: Lock window to exact target dimensions BEFORE setContent (frame-0 zero jump)
        try {
            window.setBackgroundDrawableResource(android.R.color.transparent)
            val snap = FloatingFastConfig.get(this)
            val dm = resources.displayMetrics
            val horizontalPaddingPx = (40 * dm.density).toInt()
            val targetWidth = ((snap.widthDp * dm.density).toInt() + horizontalPaddingPx)
                .coerceAtMost(dm.widthPixels)
            val targetHeight = (snap.maxHeightDp * dm.density).toInt()
                .coerceAtMost((dm.heightPixels * 0.90f).toInt())
            window.setLayout(targetWidth, targetHeight)
            window.setGravity(Gravity.CENTER)
        } catch (e: Exception) {
            Log.e("PinnedFolderActivity", "Error setting window layout", e)
        }

        setContent {
            ShizuToolsTheme {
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
                val repo = UserPreferencesRepository(applicationContext)
                val settings = repo.userSettingsFlow.first()

                // 1. Unfreeze via Shizuku (safe call)
                try {
                    ShizukuManager.unfreezeApp(appInfo.packageName)
                } catch (e: Exception) {
                    Log.e("PinnedFolderActivity", "Failed to unfreeze app", e)
                }

                // 2. Launch target app
                val launchIntent = packageManager.getLaunchIntentForPackage(appInfo.packageName)?.apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                }
                if (launchIntent != null) {
                    startActivity(launchIntent)
                }

                // 3. Start auto-freeze service (safe call)
                try {
                    TempLaunchService.startService(
                        context = applicationContext,
                        packageName = appInfo.packageName,
                        timeoutMinutes = settings.timeoutMinutes,
                        autoFreezeRecent = settings.autoDisableOnRecentClear,
                        showNotification = settings.showPersistentNotification
                    )
                } catch (e: Exception) {
                    Log.e("PinnedFolderActivity", "Failed to start TempLaunchService", e)
                }
            } catch (e: Exception) {
                Log.e("PinnedFolderActivity", "Error in launchAppFromFolder", e)
            } finally {
                withContext(Dispatchers.Main) {
                    finish()
                }
            }
        }
    }
}
