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
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.annotation.VisibleForTesting
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.app.NotificationCompat
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.studio.shizutools.OpenAppApplication
import com.studio.shizutools.R
import com.studio.shizutools.data.db.FreezeHistoryEntity
import com.studio.shizutools.data.repository.AppInfo
import com.studio.shizutools.shizuku.ShizukuManager
import com.studio.shizutools.ui.components.LightFloatingFolderView
import com.studio.shizutools.util.PackageValidator
import com.studio.shizutools.util.PinnedFolderActivity
import com.studio.shizutools.util.ShortcutHelper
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
    private var overlayView: View? = null
    private var lifecycleOwner: OverlayLifecycleOwner? = null
    private var isOverlayShowing = false

    companion object {
        const val CHANNEL_ID = "pinned_folder_overlay_channel"
        const val NOTIF_ID = 2002
        const val ACTION_SHOW_OVERLAY = "com.studio.shizutools.ACTION_SHOW_OVERLAY"
        const val ACTION_DISMISS_OVERLAY = "com.studio.shizutools.ACTION_DISMISS_OVERLAY"

        @Volatile
        var isRunning: Boolean = false
            private set

        fun startOverlay(context: Context) {
            val intent = Intent(context, PinnedFolderOverlayService::class.java).apply {
                action = ACTION_SHOW_OVERLAY
            }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (e: IllegalStateException) {
                Log.w("PinnedFolderOverlay", "Failed to start overlay service: ${e.message}")
            }
        }

        fun dismissOverlay(context: Context) {
            if (!isRunning) return
            val intent = Intent(context, PinnedFolderOverlayService::class.java).apply {
                action = ACTION_DISMISS_OVERLAY
            }
            try {
                context.startService(intent)
            } catch (e: IllegalStateException) {
                Log.w("PinnedFolderOverlay", "Failed to dismiss overlay from background: ${e.message}")
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isRunning = true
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
                        this.action = ShortcutHelper.ACTION_OPEN_FOLDER
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    }
                    startActivity(fallbackIntent)
                    isRunning = false
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    return START_NOT_STICKY
                }

                showSystemOverlay()
            }
            ACTION_DISMISS_OVERLAY -> {
                if (!isOverlayShowing) {
                    val notification = buildNotification()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
                    } else {
                        startForeground(NOTIF_ID, notification)
                    }
                }
                dismissAndStop()
            }
            else -> {
                if (!isOverlayShowing) {
                    val notification = buildNotification()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
                    } else {
                        startForeground(NOTIF_ID, notification)
                    }
                    dismissAndStop()
                }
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
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.CENTER
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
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
                setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
                setViewTreeLifecycleOwner(owner)
                setViewTreeSavedStateRegistryOwner(owner)
                setViewTreeViewModelStoreOwner(owner)
                setContent {
                    LightFloatingFolderView(
                        onDismiss = { dismissAndStop() },
                        onAppClick = { appInfo -> launchAppFromFolder(appInfo) },
                        showPermissionBanner = false
                    )
                }
            }

            val container = object : FrameLayout(this) {
                private var backCallback: OnBackInvokedCallback? = null

                override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                    if (event.keyCode == KeyEvent.KEYCODE_BACK) {
                        if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) {
                            dismissAndStop()
                        }
                        return true
                    }
                    return super.dispatchKeyEvent(event)
                }

                override fun onAttachedToWindow() {
                    super.onAttachedToWindow()
                    requestFocus()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        val callback = OnBackInvokedCallback { dismissAndStop() }
                        backCallback = callback
                        findOnBackInvokedDispatcher()?.registerOnBackInvokedCallback(
                            OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                            callback
                        )
                    }
                }

                override fun onDetachedFromWindow() {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        backCallback?.let { cb ->
                            findOnBackInvokedDispatcher()?.unregisterOnBackInvokedCallback(cb)
                        }
                        backCallback = null
                    }
                    super.onDetachedFromWindow()
                }
            }.apply {
                isFocusable = true
                isFocusableInTouchMode = true
                setViewTreeLifecycleOwner(owner)
                setViewTreeSavedStateRegistryOwner(owner)
                setViewTreeViewModelStoreOwner(owner)
                addView(
                    composeView,
                    FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT
                    )
                )
            }

            overlayView = container
            windowManager?.addView(container, layoutParams)
            isOverlayShowing = true
        } catch (e: Exception) {
            Log.e("PinnedFolderOverlay", "Failed to add system overlay view, falling back to Activity", e)
            runCatching {
                val fallbackIntent = Intent(this, PinnedFolderActivity::class.java).apply {
                    this.action = ShortcutHelper.ACTION_OPEN_FOLDER
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
                startActivity(fallbackIntent)
            }
            dismissAndStop()
        }
    }

    private fun launchAppFromFolder(appInfo: AppInfo) {
        if (!PackageValidator.isValidInstalledPackage(applicationContext, appInfo.packageName)) {
            dismissAndStop()
            return
        }
        serviceScope.launch {
            try {
                val repo = OpenAppApplication.preferencesRepository(applicationContext)
                val settings = repo.userSettingsFlow.first()
                val db = OpenAppApplication.database(applicationContext)

                // 1. Unfreeze via Shizuku and sync Room state
                try {
                    val unfreezeRes = ShizukuManager.unfreezeApp(appInfo.packageName)
                    if (unfreezeRes.success) {
                        withContext(Dispatchers.IO) {
                            runCatching {
                                db.appDao().updateFreezeState(appInfo.packageName, false)
                            }
                        }
                    }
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

                // 3. Record TEMP_LAUNCH history
                withContext(Dispatchers.IO) {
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

                // 4. Start auto-freeze countdown service without duplicating unfreeze/launch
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
                    Log.e("PinnedFolderOverlay", "Failed to start TempLaunchService", e)
                }
            } catch (e: Exception) {
                Log.e("PinnedFolderOverlay", "Error launching app from overlay", e)
            } finally {
                withContext(Dispatchers.Main) {
                    dismissAndStop()
                }
            }
        }
    }

    private fun cleanupView() {
        isRunning = false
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
        }
    }

    private fun dismissAndStop() {
        cleanupView()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        cleanupView()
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

    @VisibleForTesting
    internal fun buildNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Pinned Apps Floating Window")
            .setContentText("Tap anywhere outside to close")
            .setSmallIcon(R.drawable.ic_stat_openapp)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .build()
    }
}
