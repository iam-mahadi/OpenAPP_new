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
import com.studio.shizutools.data.preferences.UserPreferencesRepository
import com.studio.shizutools.service.TempLaunchService
import com.studio.shizutools.shizuku.ShizukuManager
import com.studio.shizutools.ui.theme.ShizuToolsTheme
import kotlinx.coroutines.CoroutineScope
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

        val intentTimeout = intent.getIntExtra(ShortcutHelper.EXTRA_TIMEOUT_MINUTES, -1)

        if (pkg.isNullOrBlank()) {
            finish()
            return
        }

        val appName = try {
            val appInfo = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(appInfo).toString()
        } catch (e: Exception) {
            pkg
        }

        val appIconDrawable = try {
            val appInfo = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationIcon(appInfo)
        } catch (e: Exception) {
            null
        }

        setContent {
            ShizuToolsTheme {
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

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = UserPreferencesRepository(applicationContext)
                val settings = repo.userSettingsFlow.first()
                val timeoutMins = if (intentTimeout > 0) intentTimeout else settings.timeoutMinutes

                // 1. Unfreeze app via Shizuku (safe async call)
                try {
                    ShizukuManager.unfreezeApp(pkg)
                } catch (e: Exception) {
                    Log.e("ShortcutLauncher", "Failed to unfreeze app", e)
                }

                // 2. Start target app
                val launchIntent = packageManager.getLaunchIntentForPackage(pkg)?.apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                }
                if (launchIntent != null) {
                    startActivity(launchIntent)
                }

                // 3. Start auto-freeze service with user's configured timeout concurrently
                try {
                    TempLaunchService.startService(
                        context = applicationContext,
                        packageName = pkg,
                        timeoutMinutes = timeoutMins,
                        autoFreezeRecent = settings.autoDisableOnRecentClear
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
