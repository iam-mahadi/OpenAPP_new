package com.studio.shizutools.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.studio.shizutools.MainActivity
import com.studio.shizutools.shizuku.ShizukuManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class TempLaunchService : Service() {

    private val serviceScope = CoroutineScope(Dispatchers.Main + Job())
    private var timerJob: Job? = null

    private var targetPackage: String? = null
    private var targetAppName: String? = null
    private var autoFreezeOnRecentClear: Boolean = true

    companion object {
        const val CHANNEL_ID = "temp_launch_channel"
        const val NOTIF_ID = 2001

        const val ACTION_START_TEMP_LAUNCH = "action_start_temp_launch"
        const val ACTION_FREEZE_NOW = "action_freeze_now"
        const val ACTION_EXTEND_TIME = "action_extend_time"

        const val EXTRA_PKG_NAME = "extra_pkg_name"
        const val EXTRA_TIMEOUT_MINS = "extra_timeout_mins"
        const val EXTRA_EXTEND_MINS = "extra_extend_mins"
        const val EXTRA_AUTO_FREEZE_RECENT = "extra_auto_freeze_recent"

        private val _activeTempPackage = MutableStateFlow<String?>(null)
        val activeTempPackage: StateFlow<String?> = _activeTempPackage.asStateFlow()

        private val _remainingSeconds = MutableStateFlow(0)
        val remainingSeconds: StateFlow<Int> = _remainingSeconds.asStateFlow()

        fun startService(context: Context, packageName: String, timeoutMinutes: Int, autoFreezeRecent: Boolean) {
            val intent = Intent(context, TempLaunchService::class.java).apply {
                action = ACTION_START_TEMP_LAUNCH
                putExtra(EXTRA_PKG_NAME, packageName)
                putExtra(EXTRA_TIMEOUT_MINS, timeoutMinutes)
                putExtra(EXTRA_AUTO_FREEZE_RECENT, autoFreezeRecent)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun freezeNow(context: Context) {
            val intent = Intent(context, TempLaunchService::class.java).apply {
                action = ACTION_FREEZE_NOW
            }
            context.startService(intent)
        }

        fun extendTime(context: Context, minutes: Int = 5) {
            val intent = Intent(context, TempLaunchService::class.java).apply {
                action = ACTION_EXTEND_TIME
                putExtra(EXTRA_EXTEND_MINS, minutes)
            }
            context.startService(intent)
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: return START_NOT_STICKY

        when (action) {
            ACTION_START_TEMP_LAUNCH -> {
                val pkg = intent.getStringExtra(EXTRA_PKG_NAME) ?: return START_NOT_STICKY
                val timeoutMins = intent.getIntExtra(EXTRA_TIMEOUT_MINS, 5)
                autoFreezeOnRecentClear = intent.getBooleanExtra(EXTRA_AUTO_FREEZE_RECENT, true)

                targetPackage = pkg
                targetAppName = try {
                    val appInfo = packageManager.getApplicationInfo(pkg, 0)
                    packageManager.getApplicationLabel(appInfo).toString()
                } catch (e: Exception) {
                    pkg
                }

                _activeTempPackage.value = pkg

                val totalSeconds = timeoutMins * 60
                _remainingSeconds.value = totalSeconds

                val notification = buildNotification(targetAppName ?: pkg, totalSeconds)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
                } else {
                    startForeground(NOTIF_ID, notification)
                }

                serviceScope.launch {
                    // 1. Unfreeze app via Shizuku
                    ShizukuManager.unfreezeApp(pkg)

                    // 2. Launch target app
                    val launchIntent = packageManager.getLaunchIntentForPackage(pkg)
                    if (launchIntent != null) {
                        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        startActivity(launchIntent)
                    }

                    // 3. Start timer
                    startCountdownTimer(totalSeconds)
                }
            }

            ACTION_FREEZE_NOW -> {
                performFreezeAndStop()
            }

            ACTION_EXTEND_TIME -> {
                val extendMins = intent.getIntExtra(EXTRA_EXTEND_MINS, 5)
                val currentSecs = _remainingSeconds.value
                val newSecs = currentSecs + (extendMins * 60)
                _remainingSeconds.value = newSecs
                startCountdownTimer(newSecs)
            }
        }

        return START_NOT_STICKY
    }

    private fun startCountdownTimer(seconds: Int) {
        timerJob?.cancel()
        timerJob = serviceScope.launch {
            var currentSecs = seconds
            while (currentSecs > 0) {
                _remainingSeconds.value = currentSecs
                updateNotification(targetAppName ?: targetPackage ?: "", currentSecs)
                delay(1000L)
                currentSecs--
            }
            _remainingSeconds.value = 0
            performFreezeAndStop()
        }
    }

    private fun performFreezeAndStop() {
        timerJob?.cancel()
        val pkg = targetPackage
        serviceScope.launch {
            if (pkg != null) {
                ShizukuManager.freezeApp(pkg)
            }
            _activeTempPackage.value = null
            _remainingSeconds.value = 0
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        if (autoFreezeOnRecentClear && targetPackage != null) {
            Log.d("TempLaunchService", "App swiped away from recents, auto-freezing $targetPackage")
            performFreezeAndStop()
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = "Open App Temporary Launch"
            val descriptionText = "Displays status and controls for temporarily launched apps"
            val importance = NotificationManager.IMPORTANCE_LOW
            val channel = NotificationChannel(CHANNEL_ID, name, importance).apply {
                description = descriptionText
            }
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(appName: String, secondsLeft: Int): Notification {
        val minutes = secondsLeft / 60
        val secs = secondsLeft % 60
        val timeString = String.format("%02d:%02d", minutes, secs)

        val mainIntent = Intent(this, MainActivity::class.java)
        val pendingMainIntent = PendingIntent.getActivity(
            this, 0, mainIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val freezeIntent = Intent(this, TempLaunchService::class.java).apply {
            action = ACTION_FREEZE_NOW
        }
        val pendingFreezeIntent = PendingIntent.getService(
            this, 1, freezeIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val extendIntent = Intent(this, TempLaunchService::class.java).apply {
            action = ACTION_EXTEND_TIME
            putExtra(EXTRA_EXTEND_MINS, 5)
        }
        val pendingExtendIntent = PendingIntent.getService(
            this, 2, extendIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Temporary Mode: $appName")
            .setContentText("Auto-freezing in $timeString")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setOngoing(true)
            .setContentIntent(pendingMainIntent)
            .addAction(android.R.drawable.ic_input_add, "+5 Mins", pendingExtendIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Freeze Now", pendingFreezeIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun updateNotification(appName: String, secondsLeft: Int) {
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(NOTIF_ID, buildNotification(appName, secondsLeft))
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
