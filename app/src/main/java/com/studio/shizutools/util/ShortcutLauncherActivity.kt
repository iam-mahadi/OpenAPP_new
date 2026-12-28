package com.studio.shizutools.util

import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.studio.shizutools.OpenAppApplication
import com.studio.shizutools.data.db.FreezeHistoryEntity
import com.studio.shizutools.service.TempLaunchService
import com.studio.shizutools.shizuku.ShizukuManager
import com.studio.shizutools.ui.theme.ShizuToolsTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ShortcutLauncherActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            window.setBackgroundDrawableResource(android.R.color.transparent)
        } catch (e: Exception) {
            Log.e("ShortcutLauncher", "Error setting window background", e)
        }

        val pkg = intent.getStringExtra(ShortcutHelper.EXTRA_PACKAGE_NAME)
            ?: intent.getStringExtra(TempLaunchService.EXTRA_PKG_NAME)

        if (!PackageValidator.isValidInstalledPackage(this, pkg) || PackageValidator.isCriticalPackage(pkg)) {
            Log.w("ShortcutLauncher", "Blocked invalid, uninstalled, or critical package: $pkg")
            finish()
            return
        }
        val validPkg = pkg!!

        val appName = try {
            val appInfo = packageManager.getApplicationInfo(validPkg, 0)
            packageManager.getApplicationLabel(appInfo).toString()
        } catch (e: Exception) {
            validPkg
        }

        val themeMode = FloatingFastConfig.get(applicationContext).themeMode

        setContent {
            ShizuToolsTheme(themeMode = themeMode) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.25f)),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 6.dp,
                        shadowElevation = 10.dp,
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.5.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Text(
                                text = "Opening $appName...",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val repo = OpenAppApplication.preferencesRepository(applicationContext)
                val settings = repo.userSettingsFlow.first()
                val db = OpenAppApplication.database(applicationContext)
                // Always use live settings timeout so updated settings apply to all shortcuts
                val timeoutMins = settings.timeoutMinutes

                // 1. Unfreeze app via Shizuku and sync Room freeze state
                try {
                    val unfreezeRes = ShizukuManager.unfreezeApp(validPkg)
                    if (unfreezeRes.success) {
                        runCatching {
                            db.appDao().updateFreezeState(validPkg, false)
                        }
                    }
                } catch (e: Exception) {
                    Log.e("ShortcutLauncher", "Failed to unfreeze app", e)
                }

                // 2. Start target app
                val launchIntent = packageManager.getLaunchIntentForPackage(validPkg)?.apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                }
                if (launchIntent != null) {
                    startActivity(launchIntent)
                }

                // 3. Record TEMP_LAUNCH history (if enabled)
                if (settings.freezeHistoryEnabled) {
                    runCatching {
                        db.freezeHistoryDao().insertHistory(
                            FreezeHistoryEntity(
                                packageName = validPkg,
                                appName = appName,
                                action = "TEMP_LAUNCH"
                            )
                        )
                    }
                }

                // 4. Start auto-freeze service without duplicating unfreeze/launch
                try {
                    TempLaunchService.startService(
                        context = applicationContext,
                        packageName = validPkg,
                        timeoutMinutes = timeoutMins,
                        autoFreezeRecent = settings.autoDisableOnRecentClear,
                        showNotification = settings.showPersistentNotification,
                        alreadyLaunched = true
                    )
                } catch (e: Exception) {
                    Log.e("ShortcutLauncher", "Failed to start service", e)
                }
            } catch (e: Exception) {
                Log.e("ShortcutLauncher", "Error launching shortcut app", e)
            } finally {
                withContext(Dispatchers.Main) {
                    finish()
                }
            }
        }
    }
}
