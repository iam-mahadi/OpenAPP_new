package com.studio.shizutools.service

import android.app.ActivityManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.ui.platform.ComposeView
import androidx.core.app.NotificationCompat
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.studio.shizutools.R
import com.studio.shizutools.data.preferences.UserPreferencesRepository
import com.studio.shizutools.data.repository.AppInfo
import com.studio.shizutools.shizuku.ShizukuManager
import com.studio.shizutools.ui.components.LightFloatingFolderView
import com.studio.shizutools.util.PinnedFolderActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Foreground Service that displays a System Overlay Floating Window (WindowManager)
 * for instant, 0ms launch of pinned apps without activity startup latency.
 */
class PinnedFolderOverlayService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var windowManager: WindowManager? = null
    private var overlayView: ComposeView? = null
    private var lifecycleOwner: OverlayLifecycleOwner? = null
    private var isOverlayShowing = false

    companion object {
        const val CHANNEL_ID = "pinned_folder_overlay_channel"
        const val NOTIF_ID = 2002
        const val ACTION_SHOW_OVERLAY = "com.studio.shizutools.ACTION_SHOW_OVERLAY"
        const val ACTION_DISMISS_OVERLAY = "com.studio.shizutools.ACTION_DISMISS_OVERLAY"

        fun startOverlay(context: Context) {
            val intent = Intent(context, PinnedFolderOverlayService::class.java).apply {
                action = ACTION_SHOW_OVERLAY
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun dismissOverlay(context: Context) {
            val intent = Intent(context, PinnedFolderOverlayService::class.java).apply {
                action = ACTION_DISMISS_OVERLAY
            }
            context.startService(intent)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_SHOW_OVERLAY

        when (action) {
            ACTION_SHOW_OVERLAY -> {
                val notification = buildNotification()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
                } else {
                    startForeground(NOTIF_ID, notification)
                }

                if (!Settings.canDrawOverlays(this)) {
                    Log.w("PinnedFolderOverlay", "Overlay permission not granted. Falling back to Activity.")
                    val fallbackIntent = Intent(this, PinnedFolderActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    }
                    startActivity(fallbackIntent)
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    return START_NOT_STICKY
                }

                showSystemOverlay()
            }
            ACTION_DISMISS_OVERLAY -> {
                dismissSystemOverlay()
            }
        }

        return START_NOT_STICKY
    }

    private fun showSystemOverlay() {
        if (isOverlayShowing) return

        try {
            windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val owner = OverlayLifecycleOwner()
            lifecycleOwner = owner
            owner.onCreate()

            val layoutParams = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                } else {
                    @Suppress("DEPRECATION")
                    WindowManager.LayoutParams.TYPE_PHONE
                },
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                        WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.CENTER
            }

            // Android 12+ Hardware Window Blur if supported and not a low RAM device
            val am = getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val isLowRam = am?.isLowRamDevice == true
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !isLowRam) {
                try {
                    if (windowManager?.isCrossWindowBlurEnabled == true) {
                        layoutParams.flags = layoutParams.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
                        layoutParams.blurBehindRadius = (18 * resources.displayMetrics.density).toInt()
                    }
                } catch (t: Throwable) {
                    Log.d("PinnedFolderOverlay", "Window blur not available: ${t.message}")
                }
            }

            val composeView = ComposeView(this).apply {
                setViewTreeLifecycleOwner(owner)
                setViewTreeSavedStateRegistryOwner(owner)
                setViewTreeViewModelStoreOwner(owner)
                setContent {
                    LightFloatingFolderView(
                        onDismiss = { dismissSystemOverlay() },
                        onAppClick = { appInfo -> launchAppFromFolder(appInfo) },
                        showPermissionBanner = false
                    )
                }
            }

            overlayView = composeView
            windowManager?.addView(composeView, layoutParams)
            isOverlayShowing = true
        } catch (e: Exception) {
            Log.e("PinnedFolderOverlay", "Failed to add system overlay view", e)
            dismissSystemOverlay()
        }
    }

    private fun launchAppFromFolder(appInfo: AppInfo) {
        serviceScope.launch {
            try {
                val repo = UserPreferencesRepository(applicationContext)
                val settings = repo.userSettingsFlow.first()

                // 1. Unfreeze via Shizuku (safe call)
                try {
                    ShizukuManager.unfreezeApp(appInfo.packageName)
                } catch (e: Exception) {
                    Log.e("PinnedFolderOverlay", "Failed to unfreeze ${appInfo.packageName}", e)
                }

                // 2. Launch target app
                val launchIntent = packageManager.getLaunchIntentForPackage(appInfo.packageName)?.apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                }
                if (launchIntent != null) {
                    startActivity(launchIntent)
                }

                // 3. Start auto-freeze countdown service
                try {
                    TempLaunchService.startService(
                        context = applicationContext,
                        packageName = appInfo.packageName,
                        timeoutMinutes = settings.timeoutMinutes,
                        autoFreezeRecent = settings.autoDisableOnRecentClear,
                        showNotification = settings.showPersistentNotification
                    )
                } catch (e: Exception) {
                    Log.e("PinnedFolderOverlay", "Failed to start TempLaunchService", e)
                }
            } catch (e: Exception) {
                Log.e("PinnedFolderOverlay", "Error launching app from overlay", e)
            } finally {
                withContext(Dispatchers.Main) {
                    dismissSystemOverlay()
                }
            }
        }
    }

    private fun dismissSystemOverlay() {
        if (!isOverlayShowing && overlayView == null) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }

        try {
            overlayView?.let { view ->
                if (view.isAttachedToWindow) {
                    windowManager?.removeViewImmediate(view)
                }
            }
        } catch (e: Exception) {
            Log.e("PinnedFolderOverlay", "Error removing overlay view", e)
        } finally {
            overlayView = null
            isOverlayShowing = false
            lifecycleOwner?.onDestroy()
            lifecycleOwner = null
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    override fun onDestroy() {
        dismissSystemOverlay()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Pinned Folder Overlay",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "System overlay for floating pinned folder"
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Pinned Apps Floating Window")
            .setContentText("Tap anywhere outside to close")
            .setSmallIcon(R.mipmap.ic_launcher)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .build()
    }
}
