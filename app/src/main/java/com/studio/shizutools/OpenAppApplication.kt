package com.studio.shizutools

import android.app.Application
import android.content.Context
import android.util.Log
import com.studio.shizutools.data.db.AppDatabase
import com.studio.shizutools.data.preferences.UserPreferencesRepository
import com.studio.shizutools.data.repository.AppInfo
import com.studio.shizutools.data.repository.AppManagerRepository
import com.studio.shizutools.shizuku.ShizukuManager
import com.studio.shizutools.util.AppIconCache
import com.studio.shizutools.util.FloatingFastConfig
import com.studio.shizutools.util.PinnedSnapshotCache
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class OpenAppApplication : Application() {

    val database: AppDatabase by lazy { AppDatabase.getInstance(this) }
    val preferencesRepository: UserPreferencesRepository by lazy { UserPreferencesRepository(this) }
    val appManagerRepository: AppManagerRepository by lazy {
        AppManagerRepository(
            context = applicationContext,
            appDao = database.appDao(),
            pinnedAppDao = database.pinnedAppDao(),
            freezeHistoryDao = database.freezeHistoryDao(),
            database = database
        )
    }

    private val coroutineExceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Log.w("OpenAppApplication", "Caught background exception in applicationScope", throwable)
    }

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + coroutineExceptionHandler)

    override fun onCreate() {
        super.onCreate()

        // 1. Safe Uncaught Exception Handler
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            Log.e("OpenAppApplication", "Uncaught exception on thread: ${thread.name}", throwable)
            defaultHandler?.uncaughtException(thread, throwable)
        }

        // 2. Initialize Low-RAM aware Icon Cache & Frame-0 Fast Config
        AppIconCache.init(this)
        FloatingFastConfig.warmUp(this)

        // 3. Initialize ShizukuManager once at application scope
        try {
            ShizukuManager.init()
        } catch (t: Throwable) {
            Log.e("OpenAppApplication", "Failed to initialize ShizukuManager", t)
        }

        // 4. Pre-warm PinnedSnapshotCache asynchronously on IO dispatcher
        applicationScope.launch {
            try {
                val pinnedEntities = database.pinnedAppDao().getAllPinnedAppsSync()
                val allApps = database.appDao().getAllAppsSync().associateBy { it.packageName }
                val pm = packageManager

                val pinnedList = pinnedEntities.map { entity ->
                    val pkg = entity.packageName
                    val appEntity = allApps[pkg]
                    val label = appEntity?.appName ?: try {
                        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
                    } catch (e: Exception) {
                        pkg
                    }

                    if (AppIconCache.get(pkg) == null) {
                        try {
                            val iconDrawable = pm.getApplicationIcon(pkg)
                            val bmp = AppIconCache.drawableToBitmap(iconDrawable)
                            AppIconCache.put(pkg, bmp, isPinned = true)
                        } catch (ignored: Exception) {
                        }
                    }

                    AppInfo(
                        packageName = pkg,
                        appName = label,
                        isFrozen = appEntity?.isFrozen ?: false,
                        isPinned = true,
                        isSystemApp = appEntity?.isSystemApp ?: false,
                        versionName = appEntity?.versionName ?: "1.0"
                    )
                }

                PinnedSnapshotCache.update(pinnedList)
                Log.d("OpenAppApplication", "Pre-warmed PinnedSnapshotCache with ${pinnedList.size} apps")
            } catch (t: Throwable) {
                Log.w("OpenAppApplication", "Error pre-warming pinned snapshot cache", t)
            }
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        AppIconCache.onTrimMemory(level)
    }

    override fun onLowMemory() {
        super.onLowMemory()
        AppIconCache.onLowMemory()
    }

    companion object {
        fun preferencesRepository(context: Context): UserPreferencesRepository {
            val app = context.applicationContext as? OpenAppApplication
            return app?.preferencesRepository ?: UserPreferencesRepository(context.applicationContext)
        }

        fun database(context: Context): AppDatabase {
            val app = context.applicationContext as? OpenAppApplication
            return app?.database ?: AppDatabase.getInstance(context.applicationContext)
        }
    }
}
