package com.studio.shizutools.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.annotation.VisibleForTesting
import androidx.compose.runtime.Immutable
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.room.withTransaction
import com.studio.shizutools.MainActivity
import com.studio.shizutools.OpenAppApplication
import com.studio.shizutools.R
import com.studio.shizutools.data.db.AppEntity
import com.studio.shizutools.data.db.FreezeHistoryEntity
import com.studio.shizutools.shizuku.ShizukuManager
import com.studio.shizutools.util.FloatingFastConfig
import com.studio.shizutools.util.PackageValidator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

@Immutable
data class ActiveTempSession(
    val packageName: String,
    val appName: String,
    val remainingSeconds: Int,
    val totalSeconds: Int,
    val timeoutMinutes: Int,
    val notificationId: Int,
    val expireAtElapsedMs: Long = 0L
)

private data class RecentsState(
    var seenInRecents: Boolean = false,
    var missingStreak: Int = 0
)

class TempLaunchService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val activeSessions = ConcurrentHashMap<String, ActiveTempSession>()
    private val recentsTrackers = ConcurrentHashMap<String, RecentsState>()
    private val sessionJobs = ConcurrentHashMap<String, Job>()
    private val launchJobs = ConcurrentHashMap<String, Job>()
    private val inFlightFreezes = AtomicInteger(0)
    private val recentsWakeupChannel = Channel<Unit>(Channel.CONFLATED)
    private var uiTickerJob: Job? = null
    private var recentsMonitorJob: Job? = null
    private var autoFreezeOnRecentClear: Boolean = true
    private var showPersistentNotification: Boolean = true

    @VisibleForTesting
    internal var recentsPollIntervalMs: Long = 1500L

    @VisibleForTesting
    internal var recentsConfirmIntervalMs: Long = 500L

    @VisibleForTesting
    internal var recentsDumpProvider: suspend () -> String = { ShizukuManager.readRecentsDump() }

    @VisibleForTesting
    internal var freezeExecutor: suspend (String, Boolean) -> Boolean = { pkg, isAggressive ->
        if (isAggressive) {
            ShizukuManager.forceStopApp(pkg)
        }
        val freezeRes = ShizukuManager.freezeApp(pkg)
        freezeRes.success || isPackageEffectivelyFrozen(pkg)
    }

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

        const val EXTRA_PKG_NAME = "extra_pkg_name"
        const val EXTRA_TIMEOUT_MINS = "extra_timeout_mins"
        const val EXTRA_EXTEND_MINS = "extra_extend_mins"
        const val EXTRA_AUTO_FREEZE_RECENT = "extra_auto_freeze_recent"
        const val EXTRA_SHOW_NOTIFICATION = "extra_show_notification"
        const val EXTRA_ALREADY_LAUNCHED = "extra_already_launched"
        const val EXTRA_FREEZE_REASON = "extra_freeze_reason"

        private val nextNotificationId = AtomicInteger(NOTIF_ID_BASE)

        private val RECENT_TASK_REGEX =
            Regex("""(?:A|affinity)=(?:u\d+:)?\d+:([a-zA-Z0-9_]+(?:\.[a-zA-Z0-9_]+)+)(?=[\s/},]|$)""")
        private val RECENT_COMPONENT_REGEX =
            Regex("""(?:I=|cmp=|realActivity=|mActivityComponent=|origActivity=|baseActivity=|topActivity=)\{?([a-zA-Z0-9_]+(?:\.[a-zA-Z0-9_]+)+)/""")

        internal fun parseRecentsVisiblePackages(
            recentsDump: String,
            trackedPackages: Set<String>
        ): Set<String> {
            if (recentsDump.isBlank() || trackedPackages.isEmpty()) return emptySet()
            val found = HashSet<String>()
            RECENT_TASK_REGEX.findAll(recentsDump).forEach { match ->
                val pkg = match.groupValues[1]
                if (pkg in trackedPackages) {
                    found.add(pkg)
                }
            }
            RECENT_COMPONENT_REGEX.findAll(recentsDump).forEach { match ->
                val pkg = match.groupValues[1]
                if (pkg in trackedPackages) {
                    found.add(pkg)
                }
            }
            return found
        }

        @Volatile
        var isRunning: Boolean = false
            private set

        private val _activeSessionsFlow = MutableStateFlow<List<ActiveTempSession>>(emptyList())
        val activeSessionsFlow: StateFlow<List<ActiveTempSession>> = _activeSessionsFlow.asStateFlow()

        // Backward compatibility for single-app accessors
        private val _activeTempPackage = MutableStateFlow<String?>(null)
        val activeTempPackage: StateFlow<String?> = _activeTempPackage.asStateFlow()

        private val _remainingSeconds = MutableStateFlow(0)
        val remainingSeconds: StateFlow<Int> = _remainingSeconds.asStateFlow()

        @VisibleForTesting
        internal fun setActiveSessionsForTesting(sessions: List<ActiveTempSession>) {
            val sorted = sessions.sortedBy { it.remainingSeconds }
            _activeSessionsFlow.value = sorted
            val primary = sorted.firstOrNull()
            _activeTempPackage.value = primary?.packageName
            _remainingSeconds.value = primary?.remainingSeconds ?: 0
        }

        fun startService(
            context: Context,
            packageName: String,
            timeoutMinutes: Int,
            autoFreezeRecent: Boolean,
            showNotification: Boolean = true,
            alreadyLaunched: Boolean = false
        ) {
            if (!PackageValidator.isValidInstalledPackage(context, packageName) ||
                PackageValidator.isCriticalPackage(packageName)
            ) {
                Log.w(TAG, "Blocked TempLaunchService start for invalid/critical package: $packageName")
                return
            }
            val intent = Intent(context, TempLaunchService::class.java).apply {
                action = ACTION_START_TEMP_LAUNCH
                putExtra(EXTRA_PKG_NAME, packageName)
                putExtra(EXTRA_TIMEOUT_MINS, timeoutMinutes)
                putExtra(EXTRA_AUTO_FREEZE_RECENT, autoFreezeRecent)
                putExtra(EXTRA_SHOW_NOTIFICATION, showNotification)
                putExtra(EXTRA_ALREADY_LAUNCHED, alreadyLaunched)
            }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (e: IllegalStateException) {
                Log.w(TAG, "Cannot start TempLaunchService from current state: ${e.message}")
            }
        }

        fun freezeNow(context: Context, packageName: String? = null) {
            if (!isRunning) return
            val intent = Intent(context, TempLaunchService::class.java).apply {
                action = if (packageName != null) ACTION_FREEZE_NOW else ACTION_FREEZE_ALL
                if (packageName != null) {
                    putExtra(EXTRA_PKG_NAME, packageName)
                }
            }
            try {
                context.startService(intent)
            } catch (e: IllegalStateException) {
                Log.w(TAG, "Cannot deliver freezeNow to background service: ${e.message}")
            }
        }

        fun extendTime(context: Context, packageName: String? = null, minutes: Int = 5) {
            if (!isRunning) return
            val intent = Intent(context, TempLaunchService::class.java).apply {
                action = ACTION_EXTEND_TIME
                if (packageName != null) {
                    putExtra(EXTRA_PKG_NAME, packageName)
                }
                putExtra(EXTRA_EXTEND_MINS, minutes)
            }
            try {
                context.startService(intent)
            } catch (e: IllegalStateException) {
                Log.w(TAG, "Cannot deliver extendTime to background service: ${e.message}")
            }
        }

        fun keepActive(context: Context, packageName: String) {
            if (!isRunning) return
            val intent = Intent(context, TempLaunchService::class.java).apply {
                action = ACTION_KEEP_ACTIVE
                putExtra(EXTRA_PKG_NAME, packageName)
            }
            try {
                context.startService(intent)
            } catch (e: IllegalStateException) {
                Log.w(TAG, "Cannot deliver keepActive to background service: ${e.message}")
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (action == null) {
            if (activeSessions.isEmpty()) {
                stopForegroundSafely()
            } else {
                startForegroundWithSummary()
            }
            return START_NOT_STICKY
        }

        when (action) {
            ACTION_START_TEMP_LAUNCH -> {
                val pkg = intent.getStringExtra(EXTRA_PKG_NAME)
                if (pkg.isNullOrBlank() ||
                    !PackageValidator.isValidInstalledPackage(applicationContext, pkg) ||
                    PackageValidator.isCriticalPackage(pkg)
                ) {
                    Log.w(TAG, "Ignoring ACTION_START_TEMP_LAUNCH with missing/invalid/critical package: $pkg")
                    if (activeSessions.isEmpty()) {
                        stopForegroundSafely()
                    } else {
                        startForegroundWithSummary()
                    }
                    return START_NOT_STICKY
                }
                val timeoutMins = intent.getIntExtra(EXTRA_TIMEOUT_MINS, 5)
                val alreadyLaunched = intent.getBooleanExtra(EXTRA_ALREADY_LAUNCHED, false)
                autoFreezeOnRecentClear = intent.getBooleanExtra(EXTRA_AUTO_FREEZE_RECENT, true)
                showPersistentNotification = intent.getBooleanExtra(EXTRA_SHOW_NOTIFICATION, true)
                startSessionForPackage(pkg, timeoutMins, alreadyLaunched)
            }

            ACTION_FREEZE_NOW -> {
                val pkg = intent.getStringExtra(EXTRA_PKG_NAME)
                val reason = intent.getStringExtra(EXTRA_FREEZE_REASON) ?: "USER_FREEZE_ACTION"
                if (pkg != null) {
                    if (PackageValidator.isValidPackageName(pkg)) {
                        freezeSession(pkg, reason = reason)
                    }
                } else {
                    freezeAllSessions(reason = reason)
                }
            }

            ACTION_FREEZE_ALL -> {
                val reason = intent.getStringExtra(EXTRA_FREEZE_REASON) ?: "FREEZE_ALL"
                freezeAllSessions(reason = reason)
            }

            ACTION_EXTEND_TIME -> {
                val pkg = intent.getStringExtra(EXTRA_PKG_NAME)
                val extendMins = intent.getIntExtra(EXTRA_EXTEND_MINS, 5)
                if (pkg != null) {
                    if (PackageValidator.isValidPackageName(pkg)) {
                        extendSession(pkg, extendMins)
                    }
                } else {
                    activeSessions.keys.forEach { extendSession(it, extendMins) }
                }
            }

            ACTION_KEEP_ACTIVE -> {
                val pkg = intent.getStringExtra(EXTRA_PKG_NAME)
                if (pkg != null && PackageValidator.isValidPackageName(pkg)) {
                    keepSessionActive(pkg)
                }
            }

            else -> {
                if (activeSessions.isEmpty()) {
                    stopForegroundSafely()
                }
            }
        }

        return START_NOT_STICKY
    }

    private fun startForegroundWithSummary() {
        val summaryNotification = buildSummaryNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID_SUMMARY, summaryNotification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID_SUMMARY, summaryNotification)
        }
    }

    private fun stopForegroundSafely() {
        val minimalNotification = buildMinimalFallbackNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID_SUMMARY, minimalNotification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID_SUMMARY, minimalNotification)
        }
        isRunning = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.cancel(NOTIF_ID_SUMMARY)
        stopSelf()
    }

    private fun startSessionForPackage(
        pkg: String,
        timeoutMinutes: Int,
        alreadyLaunched: Boolean = false
    ) {
        val appName = try {
            val appInfo = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(appInfo).toString()
        } catch (e: Exception) {
            pkg
        }

        val notifId = activeSessions[pkg]?.notificationId ?: nextNotificationId.getAndIncrement()
        // Support timeout range up to 720 minutes (12 hours)
        val safeMinutes = timeoutMinutes.coerceIn(1, 720)
        val totalSecs = safeMinutes * 60
        val expireAt = SystemClock.elapsedRealtime() + (safeMinutes * 60_000L)

        val session = ActiveTempSession(
            packageName = pkg,
            appName = appName,
            remainingSeconds = totalSecs,
            totalSeconds = totalSecs,
            timeoutMinutes = safeMinutes,
            notificationId = notifId,
            expireAtElapsedMs = expireAt
        )

        activeSessions[pkg] = session
        recentsTrackers[pkg] = RecentsState(seenInRecents = false, missingStreak = 0)
        publishStateFlows()

        // 1. Maintain Foreground status with Summary Notification
        val summaryNotification = buildSummaryNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID_SUMMARY, summaryNotification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID_SUMMARY, summaryNotification)
        }

        // 2. Publish individual chronometer notification (posted once, no 1s IPC loops!)
        if (showPersistentNotification) {
            postIndividualChronometerNotification(session)
        }

        launchJobs[pkg]?.cancel()
        val job = serviceScope.launch {
            if (!alreadyLaunched) {
                // Unfreeze target app via Shizuku and sync Room state
                try {
                    val unfreezeRes = ShizukuManager.unfreezeApp(pkg)
                    if (unfreezeRes.success && activeSessions.containsKey(pkg)) {
                        withContext(Dispatchers.IO) {
                            runCatching {
                                OpenAppApplication.database(applicationContext).appDao().updateFreezeState(pkg, false)
                            }
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to unfreeze $pkg", e)
                }

                if (!activeSessions.containsKey(pkg)) return@launch

                // Launch target app intent once
                val launchIntent = packageManager.getLaunchIntentForPackage(pkg)?.apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                }
                if (launchIntent != null) {
                    startActivity(launchIntent)
                }
            }

            if (!activeSessions.containsKey(pkg)) return@launch

            // Dedicated sleep/timeout countdown job for this package
            launchCountdownJob(pkg, expireAt)

            // Ensure in-app UI ticker is running
            startUiTicker()

            // Start Seen-Gate Recents Poller and schedule an early seen-gate check
            startRecentsMonitor()
            serviceScope.launch {
                delay(500L)
                if (activeSessions.containsKey(pkg)) {
                    recentsWakeupChannel.trySend(Unit)
                }
            }
        }
        launchJobs[pkg] = job
    }

    /**
     * Precise sleep-based countdown timer that does not drift during Doze mode
     * and avoids unnecessary 1-second busy loops for timeouts.
     */
    private fun launchCountdownJob(pkg: String, expireAtElapsedMs: Long) {
        sessionJobs[pkg]?.cancel()
        val job = serviceScope.launch {
            val remainMs = (expireAtElapsedMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
            delay(remainMs)
            if (activeSessions.containsKey(pkg)) {
                freezeSession(pkg, reason = "AUTO_TIMEOUT")
            }
        }
        sessionJobs[pkg] = job
    }

    /**
     * Lightweight in-app UI ticker:
     * Only updates StateFlow for open Compose screens. Does NOT make NotificationManager IPC calls.
     */
    private fun startUiTicker() {
        if (uiTickerJob?.isActive == true) return
        uiTickerJob = serviceScope.launch {
            while (activeSessions.isNotEmpty()) {
                delay(1000L)
                val now = SystemClock.elapsedRealtime()
                for (pkg in activeSessions.keys) {
                    activeSessions.computeIfPresent(pkg) { _, current ->
                        val rem = ((current.expireAtElapsedMs - now) / 1000L).toInt().coerceAtLeast(0)
                        current.copy(remainingSeconds = rem)
                    }
                }
                publishStateFlows()
            }
        }
    }

    /**
     * Seen-Gate Recents Scanner:
     * Periodically inspects dumpsys activity recents while active sessions exist.
     * Uses decoupled RecentsState to prevent race conditions with countdown state.
     * Polls every 1.5s while active, switches to a 500ms confirmation poll once any seen app disappears,
     * and freezes all cleared apps together in one sequential batch.
     */
    private fun startRecentsMonitor() {
        if (recentsMonitorJob?.isActive == true) return

        recentsMonitorJob = serviceScope.launch(Dispatchers.IO) {
            val powerManager = getSystemService(PowerManager::class.java)
            var nextDelayMs = recentsPollIntervalMs
            while (activeSessions.isNotEmpty()) {
                if (powerManager != null && !powerManager.isInteractive) {
                    delay(5000L)
                    nextDelayMs = recentsPollIntervalMs
                    continue
                }
                val wokenUpEarly = withTimeoutOrNull(nextDelayMs) {
                    recentsWakeupChannel.receive()
                } != null
                if (wokenUpEarly) {
                    delay(350L)
                }
                if (!autoFreezeOnRecentClear || activeSessions.isEmpty()) {
                    nextDelayMs = recentsPollIntervalMs
                    continue
                }
                if (powerManager != null && !powerManager.isInteractive) {
                    nextDelayMs = recentsPollIntervalMs
                    continue
                }

                try {
                    val recentsDump = recentsDumpProvider()
                    if (recentsDump.isBlank()) {
                        nextDelayMs = recentsPollIntervalMs
                        continue
                    }

                    val visiblePackages = parseRecentsVisiblePackages(
                        recentsDump = recentsDump,
                        trackedPackages = activeSessions.keys.toSet()
                    )

                    val toFreeze = mutableListOf<String>()
                    var hasFirstMiss = false

                    for (pkg in activeSessions.keys) {
                        val tracker = recentsTrackers.getOrPut(pkg) { RecentsState() }
                        if (pkg in visiblePackages) {
                            tracker.seenInRecents = true
                            tracker.missingStreak = 0
                        } else if (tracker.seenInRecents) {
                            tracker.missingStreak += 1
                            if (tracker.missingStreak >= 2) {
                                toFreeze.add(pkg)
                            } else {
                                hasFirstMiss = true
                            }
                        }
                    }

                    if (toFreeze.isNotEmpty()) {
                        withContext(Dispatchers.Main.immediate) {
                            Log.d(TAG, "Packages cleared from Recents: $toFreeze. Auto-freezing batch.")
                            freezePackagesBatch(toFreeze, reason = "RECENTS_CLEARED")
                        }
                        nextDelayMs = recentsPollIntervalMs
                    } else {
                        nextDelayMs = if (hasFirstMiss) recentsConfirmIntervalMs else recentsPollIntervalMs
                    }
                } catch (t: Throwable) {
                    Log.w(TAG, "Error checking recents dump", t)
                    nextDelayMs = recentsPollIntervalMs
                }
            }
        }
    }

    private fun extendSession(pkg: String, extendMinutes: Int) {
        val extendMs = extendMinutes * 60_000L
        val now = SystemClock.elapsedRealtime()
        val updated = activeSessions.computeIfPresent(pkg) { _, existing ->
            val newExpireAt = existing.expireAtElapsedMs + extendMs
            val newTotalSecs = existing.totalSeconds + (extendMinutes * 60)
            val newRemSecs = ((newExpireAt - now) / 1000L).toInt().coerceAtLeast(0)
            existing.copy(
                remainingSeconds = newRemSecs,
                totalSeconds = newTotalSecs,
                expireAtElapsedMs = newExpireAt
            )
        } ?: return
        publishStateFlows()

        // Re-post notification with new Chronometer baseline
        if (showPersistentNotification) {
            postIndividualChronometerNotification(updated)
        }
        launchCountdownJob(pkg, updated.expireAtElapsedMs)
    }

    private fun keepSessionActive(pkg: String) {
        launchJobs.remove(pkg)?.cancel()
        sessionJobs.remove(pkg)?.cancel()
        val session = activeSessions.remove(pkg)
        recentsTrackers.remove(pkg)
        publishStateFlows()

        if (session != null) {
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.cancel(session.notificationId)
        }

        if (PackageValidator.isValidPackageName(pkg)) {
            serviceScope.launch(Dispatchers.IO) {
                runCatching {
                    OpenAppApplication.database(applicationContext).appDao().updateFreezeState(pkg, false)
                }
            }
        }

        checkIfEmptyAndStop()
    }

    private fun isPackageEffectivelyFrozen(pkg: String): Boolean {
        return try {
            val appInfo = packageManager.getApplicationInfo(pkg, 0)
            val setting = packageManager.getApplicationEnabledSetting(pkg)
            !appInfo.enabled ||
                setting == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER ||
                setting == PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        } catch (_: Exception) {
            false
        }
    }

    private suspend fun persistFreezeSuccess(pkg: String, appName: String) {
        withContext(NonCancellable) {
            val db = OpenAppApplication.database(applicationContext)
            db.withTransaction {
                val existing = db.appDao().getAppByPackageName(pkg)
                if (existing != null) {
                    db.appDao().updateFreezeState(pkg, true)
                } else {
                    val (isSystem, versionName) = try {
                        val pkgInfo = packageManager.getPackageInfo(pkg, 0)
                        val isSys = ((pkgInfo.applicationInfo?.flags ?: 0) and ApplicationInfo.FLAG_SYSTEM) != 0
                        isSys to (pkgInfo.versionName ?: "1.0")
                    } catch (_: Exception) {
                        false to "1.0"
                    }
                    db.appDao().insertApp(
                        AppEntity(
                            packageName = pkg,
                            appName = appName,
                            isFrozen = true,
                            isPinned = false,
                            isSystemApp = isSystem,
                            versionName = versionName
                        )
                    )
                }
                if (com.studio.shizutools.util.FloatingFastConfig.get(applicationContext).freezeHistoryEnabled) {
                    db.freezeHistoryDao().insertHistory(
                        FreezeHistoryEntity(
                            packageName = pkg,
                            appName = appName,
                            action = "AUTO_FREEZE",
                            timestamp = System.currentTimeMillis()
                        )
                    )
                }
            }
        }
    }

    private fun freezeSession(pkg: String, reason: String = "MANUAL_FREEZE") {
        freezePackagesBatch(listOf(pkg), reason)
    }

    private fun freezeAllSessions(reason: String = "FREEZE_ALL") {
        freezePackagesBatch(activeSessions.keys.toList(), reason = reason)
    }

    private fun freezePackagesBatch(packages: List<String>, reason: String) {
        if (packages.isEmpty()) {
            checkIfEmptyAndStop()
            return
        }

        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val sessionsToFreeze = mutableListOf<Pair<String, ActiveTempSession>>()

        for (pkg in packages) {
            launchJobs.remove(pkg)?.cancel()
            sessionJobs.remove(pkg)?.cancel()
            recentsTrackers.remove(pkg)
            val session = activeSessions.remove(pkg) ?: continue
            notificationManager.cancel(session.notificationId)

            if (!PackageValidator.isValidPackageName(pkg) || PackageValidator.isCriticalPackage(pkg)) {
                Log.w(TAG, "Blocked freezing invalid/critical package ($reason): $pkg")
            } else {
                sessionsToFreeze.add(pkg to session)
            }
        }

        publishStateFlows()

        if (sessionsToFreeze.isEmpty()) {
            checkIfEmptyAndStop()
            return
        }

        inFlightFreezes.addAndGet(sessionsToFreeze.size)
        checkIfEmptyAndStop()

        serviceScope.launch(Dispatchers.IO) {
            try {
                withContext(NonCancellable) {
                    val isAggressive = FloatingFastConfig.get(applicationContext).optimizationProfile == "AGGRESSIVE"
                    for ((pkg, session) in sessionsToFreeze) {
                        try {
                            val frozen = freezeExecutor(pkg, isAggressive)
                            if (frozen) {
                                Log.d(TAG, "Auto-froze $pkg ($reason)")
                                persistFreezeSuccess(pkg, session.appName)
                            } else {
                                Log.w(TAG, "Skipped AUTO_FREEZE sync/history for $pkg ($reason)")
                            }
                        } catch (e: Exception) {
                            Log.e(TAG, "Failed to freeze $pkg ($reason)", e)
                        }
                    }
                }
            } finally {
                inFlightFreezes.addAndGet(-sessionsToFreeze.size)
                withContext(Dispatchers.Main.immediate + NonCancellable) {
                    checkIfEmptyAndStop()
                }
            }
        }
    }

    private fun checkIfEmptyAndStop() {
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (activeSessions.isEmpty()) {
            _activeTempPackage.value = null
            _remainingSeconds.value = 0
            uiTickerJob?.cancel()
            uiTickerJob = null
            recentsMonitorJob?.cancel()
            recentsMonitorJob = null
            val inFlight = inFlightFreezes.get()
            if (inFlight > 0) {
                notificationManager.notify(NOTIF_ID_SUMMARY, buildFreezingNotification(inFlight))
                return
            }
            isRunning = false
            stopForeground(STOP_FOREGROUND_REMOVE)
            notificationManager.cancel(NOTIF_ID_SUMMARY)
            stopSelf()
        } else {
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
        if (autoFreezeOnRecentClear && activeSessions.isNotEmpty()) {
            startRecentsMonitor()
            recentsWakeupChannel.trySend(Unit)
        }
    }

    override fun onDestroy() {
        isRunning = false
        super.onDestroy()
        launchJobs.values.forEach { it.cancel() }
        launchJobs.clear()
        sessionJobs.values.forEach { it.cancel() }
        sessionJobs.clear()
        activeSessions.clear()
        recentsTrackers.clear()
        publishStateFlows()
        uiTickerJob?.cancel()
        uiTickerJob = null
        recentsMonitorJob?.cancel()
        recentsMonitorJob = null
        serviceScope.cancel()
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
            action = Intent.ACTION_MAIN
            addCategory(Intent.CATEGORY_LAUNCHER)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingMainIntent = PendingIntent.getActivity(
            this, NOTIF_ID_SUMMARY, mainIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val freezeAllIntent = Intent(this, TempLaunchService::class.java).apply {
            action = ACTION_FREEZE_ALL
            data = Uri.parse("openapp://summary/$ACTION_FREEZE_ALL")
        }
        val pendingFreezeAll = PendingIntent.getService(
            this,
            NOTIF_ID_SUMMARY * 10 + 1,
            freezeAllIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val summaryDeleteIntent = Intent(this, TempLaunchService::class.java).apply {
            action = ACTION_FREEZE_ALL
            data = Uri.parse("openapp://summary/delete/$ACTION_FREEZE_ALL")
            putExtra(EXTRA_FREEZE_REASON, "NOTIF_SHADE_CLEARED")
        }
        val pendingSummaryDelete = PendingIntent.getService(
            this,
            NOTIF_ID_SUMMARY * 10 + 2,
            summaryDeleteIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Temporary Auto-Freeze Mode")
            .setContentText(countText)
            .setSmallIcon(R.drawable.ic_stat_openapp)
            .setOngoing(true)
            .setGroup(GROUP_KEY_TEMP_LAUNCH)
            .setGroupSummary(true)
            .setContentIntent(pendingMainIntent)
            .setDeleteIntent(pendingSummaryDelete)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Freeze All ($count)", pendingFreezeAll)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun buildMinimalFallbackNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Open App")
            .setContentText("Checking temporary session")
            .setSmallIcon(R.drawable.ic_stat_openapp)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun buildFreezingNotification(count: Int = 1): Notification {
        val text = if (count > 1) {
            "Freezing $count apps and syncing status..."
        } else {
            "Freezing app and syncing status..."
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Open App")
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_stat_openapp)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    /**
     * Posts native Android Chronometer notification once per session.
     * System UI handles countdown ticking with ZERO IPC overhead!
     * Uses distinct Intent data URIs and requestCodes per (package, action) so PendingIntents never collide.
     * Attaches deleteIntent so swiping or clearing the notification freezes the app automatically.
     */
    private fun postIndividualChronometerNotification(session: ActiveTempSession) {
        val remainMs = (session.expireAtElapsedMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
        val remainMins = ((remainMs + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
        val encodedPkg = Uri.encode(session.packageName)
        val baseRequestCode = session.notificationId * 10

        val mainIntent = Intent(this, MainActivity::class.java).apply {
            action = Intent.ACTION_MAIN
            addCategory(Intent.CATEGORY_LAUNCHER)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                identifier = "session_${session.packageName}_main"
            }
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingMainIntent = PendingIntent.getActivity(
            this, session.notificationId, mainIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val extendIntent = Intent(this, TempLaunchService::class.java).apply {
            action = ACTION_EXTEND_TIME
            data = Uri.parse("openapp://session/$encodedPkg/$ACTION_EXTEND_TIME")
            putExtra(EXTRA_PKG_NAME, session.packageName)
            putExtra(EXTRA_EXTEND_MINS, 5)
        }
        val pendingExtendIntent = PendingIntent.getService(
            this, baseRequestCode + 1, extendIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val freezeIntent = Intent(this, TempLaunchService::class.java).apply {
            action = ACTION_FREEZE_NOW
            data = Uri.parse("openapp://session/$encodedPkg/$ACTION_FREEZE_NOW")
            putExtra(EXTRA_PKG_NAME, session.packageName)
            putExtra(EXTRA_FREEZE_REASON, "USER_FREEZE_ACTION")
        }
        val pendingFreezeIntent = PendingIntent.getService(
            this, baseRequestCode + 2, freezeIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val keepIntent = Intent(this, TempLaunchService::class.java).apply {
            action = ACTION_KEEP_ACTIVE
            data = Uri.parse("openapp://session/$encodedPkg/$ACTION_KEEP_ACTIVE")
            putExtra(EXTRA_PKG_NAME, session.packageName)
        }
        val pendingKeepIntent = PendingIntent.getService(
            this, baseRequestCode + 3, keepIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val deleteIntent = Intent(this, TempLaunchService::class.java).apply {
            action = ACTION_FREEZE_NOW
            data = Uri.parse("openapp://session/$encodedPkg/delete/$ACTION_FREEZE_NOW")
            putExtra(EXTRA_PKG_NAME, session.packageName)
            putExtra(EXTRA_FREEZE_REASON, "NOTIF_CLEARED")
        }
        val pendingDeleteIntent = PendingIntent.getService(
            this, baseRequestCode + 4, deleteIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(session.appName)
            .setContentText("Auto-freeze countdown active")
            .setSmallIcon(R.drawable.ic_stat_openapp)
            .setOngoing(true)
            .setWhen(System.currentTimeMillis() + remainMs)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setGroup(GROUP_KEY_TEMP_LAUNCH)
            .setContentIntent(pendingMainIntent)
            .setDeleteIntent(pendingDeleteIntent)
            .addAction(android.R.drawable.ic_input_add, "+5m", pendingExtendIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Freeze", pendingFreezeIntent)
            .addAction(android.R.drawable.ic_menu_save, "Keep Active", pendingKeepIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)

        // Android 16 Live Updates opt-in with short critical text chip & promotability validation
        if (Build.VERSION.SDK_INT >= 36) {
            builder.setShortCriticalText("${remainMins}m")
            builder.setRequestPromotedOngoing(true)
        }

        val notification = builder.build()
        if (Build.VERSION.SDK_INT >= 36) {
            val canPromote = NotificationManagerCompat.from(this).canPostPromotedNotifications()
            val hasPromotable = notification.hasPromotableCharacteristics()
            if (canPromote && !hasPromotable) {
                Log.w(TAG, "Live Update notification for ${session.packageName} lacks promotable characteristics")
            }
        }

        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(session.notificationId, notification)
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
