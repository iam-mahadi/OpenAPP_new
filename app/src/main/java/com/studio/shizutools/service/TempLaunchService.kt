package com.studio.shizutools.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.core.app.NotificationCompat
import com.studio.shizutools.MainActivity
import com.studio.shizutools.data.db.AppDatabase
import com.studio.shizutools.data.db.FreezeHistoryEntity
import com.studio.shizutools.shizuku.ShizukuManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

@Immutable
data class ActiveTempSession(
    val packageName: String,
    val appName: String,
    val remainingSeconds: Int,
    val totalSeconds: Int,
    val timeoutMinutes: Int,
    val notificationId: Int,
    val expireAtElapsedMs: Long = 0L,
    @Volatile var seenInRecents: Boolean = false,
    @Volatile var missingStreak: Int = 0
)

class TempLaunchService : Service() {

    private val serviceScope = CoroutineScope(Dispatchers.Main + Job())
    private val activeSessions = ConcurrentHashMap<String, ActiveTempSession>()
    private val sessionJobs = ConcurrentHashMap<String, Job>()
    private var recentsMonitorJob: Job? = null
    private var autoFreezeOnRecentClear: Boolean = true

    companion object {
        private const val TAG = "TempLaunchService"
        const val CHANNEL_ID = "temp_launch_channel"
        const val NOTIF_ID_SUMMARY = 2000
        const val NOTIF_ID_BASE = 3000
        const val GROUP_KEY_TEMP_LAUNCH = "com.studio.shizutools.TEMP_LAUNCH_GROUP"

        const val ACTION_START_TEMP_LAUNCH = "action_start_temp_launch"
        const val ACTION_FREEZE_NOW = "action_freeze_now"
        const val ACTION_FREEZE_ALL = "action_freeze_all"
        const val ACTION_EXTEND_TIME = "action_extend_time"
        const val ACTION_KEEP_ACTIVE = "action_keep_active"
        const val ACTION_NOTIFICATION_DISMISSED = "action_notification_dismissed"
        const val ACTION_NOTIFICATION_DISMISSED_ALL = "action_notification_dismissed_all"

        const val EXTRA_PKG_NAME = "extra_pkg_name"
        const val EXTRA_TIMEOUT_MINS = "extra_timeout_mins"
        const val EXTRA_EXTEND_MINS = "extra_extend_mins"
        const val EXTRA_AUTO_FREEZE_RECENT = "extra_auto_freeze_recent"

        private val RECENT_PKG_REGEX = Regex("""(?:A=\d+:|\b)([a-zA-Z0-9_]+(?:\.[a-zA-Z0-9_]+)+)/""")

        private val _activeSessionsFlow = MutableStateFlow<List<ActiveTempSession>>(emptyList())
        val activeSessionsFlow: StateFlow<List<ActiveTempSession>> = _activeSessionsFlow.asStateFlow()

        // Backward compatibility for single-app accessors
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

        fun freezeNow(context: Context, packageName: String? = null) {
            val intent = Intent(context, TempLaunchService::class.java).apply {
                action = if (packageName != null) ACTION_FREEZE_NOW else ACTION_FREEZE_ALL
                if (packageName != null) {
                    putExtra(EXTRA_PKG_NAME, packageName)
                }
            }
            context.startService(intent)
        }

        fun extendTime(context: Context, packageName: String? = null, minutes: Int = 5) {
            val intent = Intent(context, TempLaunchService::class.java).apply {
                action = ACTION_EXTEND_TIME
                if (packageName != null) {
                    putExtra(EXTRA_PKG_NAME, packageName)
                }
                putExtra(EXTRA_EXTEND_MINS, minutes)
            }
            context.startService(intent)
        }

        fun keepActive(context: Context, packageName: String) {
            val intent = Intent(context, TempLaunchService::class.java).apply {
                action = ACTION_KEEP_ACTIVE
                putExtra(EXTRA_PKG_NAME, packageName)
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
                startSessionForPackage(pkg, timeoutMins)
            }

            ACTION_FREEZE_NOW -> {
                val pkg = intent.getStringExtra(EXTRA_PKG_NAME)
                if (pkg != null) {
                    freezeSession(pkg, reason = "USER_FREEZE_ACTION")
                } else {
                    freezeAllSessions()
                }
            }

            ACTION_FREEZE_ALL -> {
                freezeAllSessions()
            }

            ACTION_EXTEND_TIME -> {
                val pkg = intent.getStringExtra(EXTRA_PKG_NAME)
                val extendMins = intent.getIntExtra(EXTRA_EXTEND_MINS, 5)
                if (pkg != null) {
                    extendSession(pkg, extendMins)
                } else {
                    activeSessions.keys.forEach { extendSession(it, extendMins) }
                }
            }

            ACTION_KEEP_ACTIVE -> {
                val pkg = intent.getStringExtra(EXTRA_PKG_NAME)
                if (pkg != null) {
                    keepSessionActive(pkg)
                }
            }

            ACTION_NOTIFICATION_DISMISSED -> {
                val pkg = intent.getStringExtra(EXTRA_PKG_NAME)
                if (pkg != null) {
                    freezeSession(pkg, reason = "NOTIFICATION_SWIPED")
                }
            }

            ACTION_NOTIFICATION_DISMISSED_ALL -> {
                freezeAllSessions()
            }
        }

        return START_NOT_STICKY
    }

    private fun startSessionForPackage(pkg: String, timeoutMinutes: Int) {
        val appName = try {
            val appInfo = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(appInfo).toString()
        } catch (e: Exception) {
            pkg
        }

        val notifId = NOTIF_ID_BASE + (pkg.hashCode() and 0xFFFF)
        val safeMinutes = timeoutMinutes.coerceIn(1, 180)
        val totalSecs = safeMinutes * 60
        val expireAt = SystemClock.elapsedRealtime() + (safeMinutes * 60_000L)

        val session = ActiveTempSession(
            packageName = pkg,
            appName = appName,
            remainingSeconds = totalSecs,
            totalSeconds = totalSecs,
            timeoutMinutes = safeMinutes,
            notificationId = notifId,
            expireAtElapsedMs = expireAt,
            seenInRecents = false,
            missingStreak = 0
        )

        activeSessions[pkg] = session
        publishStateFlows()

        // 1. Maintain Foreground status with Summary Notification
        val summaryNotification = buildSummaryNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID_SUMMARY, summaryNotification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID_SUMMARY, summaryNotification)
        }

        // 2. Publish individual notification for this app
        postIndividualNotification(session)

        serviceScope.launch {
            // Unfreeze target app via Shizuku
            try {
                ShizukuManager.unfreezeApp(pkg)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to unfreeze $pkg", e)
            }

            // Launch target app intent
            val launchIntent = packageManager.getLaunchIntentForPackage(pkg)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            }
            if (launchIntent != null) {
                startActivity(launchIntent)
            }

            // Start dedicated countdown timer for this package
            launchCountdownJob(pkg, totalSecs)

            // Start Seen-Gate Recents Poller
            startRecentsMonitor()
        }
    }

    private fun launchCountdownJob(pkg: String, initialSeconds: Int) {
        sessionJobs[pkg]?.cancel()
        val job = serviceScope.launch {
            var currentSecs = initialSeconds
            while (currentSecs > 0) {
                val existing = activeSessions[pkg] ?: break
                val updated = existing.copy(remainingSeconds = currentSecs)
                activeSessions[pkg] = updated
                publishStateFlows()
                postIndividualNotification(updated)
                delay(1000L)
                currentSecs--
            }

            // Auto-freeze when time expires
            if (activeSessions.containsKey(pkg)) {
                freezeSession(pkg, reason = "AUTO_TIMEOUT")
            }
        }
        sessionJobs[pkg] = job
    }

    /**
     * Seen-Gate Recents Scanner:
     * Periodically inspects dumpsys activity recents while active sessions exist.
     * Only flags an app as swiped if it was previously seen in recents and is absent for >= 2 consecutive polls.
     * Navigating to the Home screen leaves the task in Recents, entirely preventing premature freezes.
     */
    private fun startRecentsMonitor() {
        if (recentsMonitorJob?.isActive == true) return

        recentsMonitorJob = serviceScope.launch(Dispatchers.IO) {
            while (activeSessions.isNotEmpty()) {
                delay(2500L)
                if (!autoFreezeOnRecentClear || activeSessions.isEmpty()) continue

                try {
                    val recentsDump = ShizukuManager.readRecentsDump()
                    if (recentsDump.isBlank()) continue

                    val visiblePackages = RECENT_PKG_REGEX.findAll(recentsDump)
                        .map { it.groupValues[1] }
                        .toSet()

                    val toFreeze = mutableListOf<String>()

                    for ((pkg, session) in activeSessions) {
                        if (pkg in visiblePackages) {
                            session.seenInRecents = true
                            session.missingStreak = 0
                        } else if (session.seenInRecents) {
                            session.missingStreak += 1
                            if (session.missingStreak >= 2) {
                                toFreeze.add(pkg)
                            }
                        }
                    }

                    for (pkg in toFreeze) {
                        Log.d(TAG, "Package $pkg cleared from Recents. Auto-freezing.")
                        freezeSession(pkg, reason = "RECENTS_CLEARED")
                    }
                } catch (t: Throwable) {
                    Log.w(TAG, "Error checking recents dump", t)
                }
            }
        }
    }

    private fun extendSession(pkg: String, extendMinutes: Int) {
        val existing = activeSessions[pkg] ?: return
        val newSecs = existing.remainingSeconds + (extendMinutes * 60)
        val updated = existing.copy(
            remainingSeconds = newSecs,
            totalSeconds = existing.totalSeconds + (extendMinutes * 60)
        )
        activeSessions[pkg] = updated
        publishStateFlows()
        launchCountdownJob(pkg, newSecs)
    }

    private fun keepSessionActive(pkg: String) {
        sessionJobs[pkg]?.cancel()
        sessionJobs.remove(pkg)
        val session = activeSessions.remove(pkg)
        publishStateFlows()

        if (session != null) {
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.cancel(session.notificationId)
        }

        checkIfEmptyAndStop()
    }

    private fun freezeSession(pkg: String, reason: String = "MANUAL_FREEZE") {
        sessionJobs[pkg]?.cancel()
        sessionJobs.remove(pkg)
        val session = activeSessions.remove(pkg)
        publishStateFlows()

        if (session != null) {
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.cancel(session.notificationId)

            serviceScope.launch(Dispatchers.IO) {
                try {
                    ShizukuManager.freezeApp(pkg)
                    // Record in Freeze History
                    val db = AppDatabase.getInstance(applicationContext)
                    db.freezeHistoryDao().insertHistory(
                        FreezeHistoryEntity(
                            packageName = pkg,
                            appName = session.appName,
                            action = "AUTO_FREEZE",
                            timestamp = System.currentTimeMillis()
                        )
                    )
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to freeze $pkg", e)
                }
            }
        }

        checkIfEmptyAndStop()
    }

    private fun freezeAllSessions() {
        val pkgs = activeSessions.keys.toList()
        pkgs.forEach { pkg ->
            freezeSession(pkg, reason = "FREEZE_ALL")
        }
    }

    private fun checkIfEmptyAndStop() {
        if (activeSessions.isEmpty()) {
            _activeTempPackage.value = null
            _remainingSeconds.value = 0
            recentsMonitorJob?.cancel()
            recentsMonitorJob = null
            stopForeground(STOP_FOREGROUND_REMOVE)
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.cancel(NOTIF_ID_SUMMARY)
            stopSelf()
        } else {
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.notify(NOTIF_ID_SUMMARY, buildSummaryNotification())
        }
    }

    private fun publishStateFlows() {
        val list = activeSessions.values.toList().sortedBy { it.remainingSeconds }
        _activeSessionsFlow.value = list
        val primary = list.firstOrNull()
        _activeTempPackage.value = primary?.packageName
        _remainingSeconds.value = primary?.remainingSeconds ?: 0
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        // If the OpenApp service task itself is dismissed from recents, respect user setting
        if (autoFreezeOnRecentClear && activeSessions.isNotEmpty()) {
            Log.d(TAG, "Open App task swiped. Auto-freezing ${activeSessions.size} active sessions.")
            freezeAllSessions()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        sessionJobs.values.forEach { it.cancel() }
        sessionJobs.clear()
        recentsMonitorJob?.cancel()
        recentsMonitorJob = null
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = "Open App Temporary Launch"
            val descriptionText = "Displays status and controls for temporarily launched apps"
            val importance = NotificationManager.IMPORTANCE_LOW
            val channel = NotificationChannel(CHANNEL_ID, name, importance).apply {
                description = descriptionText
                setShowBadge(false)
            }
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun buildSummaryNotification(): Notification {
        val count = activeSessions.size
        val countText = if (count == 1) "1 app currently active" else "$count apps currently active"

        val mainIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingMainIntent = PendingIntent.getActivity(
            this, 0, mainIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val freezeAllIntent = Intent(this, TempLaunchService::class.java).apply {
            action = ACTION_FREEZE_ALL
        }
        val pendingFreezeAll = PendingIntent.getService(
            this, 99, freezeAllIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val summaryDismissIntent = Intent(this, TempLaunchService::class.java).apply {
            action = ACTION_NOTIFICATION_DISMISSED_ALL
        }
        val pendingSummaryDismiss = PendingIntent.getService(
            this, 98, summaryDismissIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Temporary Auto-Freeze Mode")
            .setContentText(countText)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setOngoing(false)
            .setDeleteIntent(pendingSummaryDismiss)
            .setGroup(GROUP_KEY_TEMP_LAUNCH)
            .setGroupSummary(true)
            .setContentIntent(pendingMainIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Freeze All ($count)", pendingFreezeAll)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun postIndividualNotification(session: ActiveTempSession) {
        val minutes = session.remainingSeconds / 60
        val secs = session.remainingSeconds % 60
        val timeString = String.format("%02d:%02d", minutes, secs)

        val mainIntent = Intent(this, MainActivity::class.java)
        val pendingMainIntent = PendingIntent.getActivity(
            this, session.notificationId, mainIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val freezeIntent = Intent(this, TempLaunchService::class.java).apply {
            action = ACTION_FREEZE_NOW
            putExtra(EXTRA_PKG_NAME, session.packageName)
        }
        val pendingFreezeIntent = PendingIntent.getService(
            this, session.notificationId + 1, freezeIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val extendIntent = Intent(this, TempLaunchService::class.java).apply {
            action = ACTION_EXTEND_TIME
            putExtra(EXTRA_PKG_NAME, session.packageName)
            putExtra(EXTRA_EXTEND_MINS, 5)
        }
        val pendingExtendIntent = PendingIntent.getService(
            this, session.notificationId + 2, extendIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val keepIntent = Intent(this, TempLaunchService::class.java).apply {
            action = ACTION_KEEP_ACTIVE
            putExtra(EXTRA_PKG_NAME, session.packageName)
        }
        val pendingKeepIntent = PendingIntent.getService(
            this, session.notificationId + 3, keepIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val dismissIntent = Intent(this, TempLaunchService::class.java).apply {
            action = ACTION_NOTIFICATION_DISMISSED
            putExtra(EXTRA_PKG_NAME, session.packageName)
        }
        val pendingDismissIntent = PendingIntent.getService(
            this, session.notificationId + 4, dismissIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(session.appName)
            .setContentText("Auto-freezing in $timeString")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setOngoing(false)
            .setDeleteIntent(pendingDismissIntent)
            .setGroup(GROUP_KEY_TEMP_LAUNCH)
            .setContentIntent(pendingMainIntent)
            .addAction(android.R.drawable.ic_input_add, "+5m", pendingExtendIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Freeze", pendingFreezeIntent)
            .addAction(android.R.drawable.ic_menu_save, "Keep Active", pendingKeepIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(session.notificationId, notification)
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
