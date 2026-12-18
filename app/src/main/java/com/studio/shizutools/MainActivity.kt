package com.studio.shizutools

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.Room
import com.studio.shizutools.data.db.AppDatabase
import com.studio.shizutools.data.preferences.UserPreferencesRepository
import com.studio.shizutools.data.repository.AppInfo
import com.studio.shizutools.data.repository.AppManagerRepository
import com.studio.shizutools.shizuku.ShizukuManager
import com.studio.shizutools.ui.apps.AppsViewModel
import com.studio.shizutools.ui.home.HomeViewModel
import com.studio.shizutools.ui.navigation.MainContainer
import com.studio.shizutools.ui.settings.SettingsViewModel
import com.studio.shizutools.ui.theme.ShizuToolsTheme
import com.studio.shizutools.util.ShortcutHelper

class MainActivity : ComponentActivity() {

    private lateinit var database: AppDatabase
    private lateinit var preferencesRepository: UserPreferencesRepository
    private lateinit var appManagerRepository: AppManagerRepository

    private lateinit var homeViewModel: HomeViewModel
    private lateinit var appsViewModel: AppsViewModel
    private lateinit var settingsViewModel: SettingsViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // 1. Initialize DB & Repositories safely
        try {
            database = AppDatabase.getInstance(applicationContext)
            preferencesRepository = UserPreferencesRepository(applicationContext)
            appManagerRepository = AppManagerRepository(
                context = applicationContext,
                appDao = database.appDao(),
                pinnedAppDao = database.pinnedAppDao(),
                freezeHistoryDao = database.freezeHistoryDao()
            )
        } catch (t: Throwable) {
            android.util.Log.e("MainActivity", "Error initializing repositories", t)
        }

        // 2. Initialize Shizuku Manager & Auto Permission Request
        try {
            ShizukuManager.init()
            if (ShizukuManager.isServiceRunning.value && !ShizukuManager.hasPermission.value) {
                ShizukuManager.requestPermission()
            }
        } catch (t: Throwable) {
            android.util.Log.e("MainActivity", "Error checking Shizuku", t)
        }

        // 3. Initialize ViewModels
        homeViewModel = ViewModelProvider(
            this,
            HomeViewModel.Factory(applicationContext, appManagerRepository, preferencesRepository)
        )[HomeViewModel::class.java]

        appsViewModel = ViewModelProvider(
            this,
            AppsViewModel.Factory(appManagerRepository)
        )[AppsViewModel::class.java]

        settingsViewModel = ViewModelProvider(
            this,
            SettingsViewModel.Factory(preferencesRepository, database.freezeHistoryDao())
        )[SettingsViewModel::class.java]

        // 4. Handle Shortcut Deep-link
        try {
            handleShortcutIntent(intent)
        } catch (t: Throwable) {
            android.util.Log.e("MainActivity", "Error handling shortcut intent", t)
        }

        setContent {
            val settingsState by settingsViewModel.uiState.collectAsStateWithLifecycle()
            val themeMode = settingsState.userSettings.themeMode

            ShizuToolsTheme(themeMode = themeMode) {
                MainContainer(
                    homeViewModel = homeViewModel,
                    appsViewModel = appsViewModel,
                    settingsViewModel = settingsViewModel
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShortcutIntent(intent)
    }

    private fun handleShortcutIntent(intent: Intent?) {
        if (intent?.action == ShortcutHelper.ACTION_TEMP_LAUNCH) {
            val pkgName = intent.getStringExtra(ShortcutHelper.EXTRA_PACKAGE_NAME)
            if (!pkgName.isNullOrEmpty()) {
                val dummyApp = AppInfo(
                    packageName = pkgName,
                    appName = pkgName,
                    icon = null,
                    isFrozen = false,
                    isPinned = true,
                    isSystemApp = false,
                    versionName = "1.0"
                )
                homeViewModel.launchTemporaryMode(dummyApp)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        try {
            ShizukuManager.checkStatus()
            if (ShizukuManager.isServiceRunning.value && !ShizukuManager.hasPermission.value) {
                ShizukuManager.requestPermission()
            }
        } catch (t: Throwable) {
            android.util.Log.e("MainActivity", "Error in onResume Shizuku check", t)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            ShizukuManager.cleanup()
        } catch (t: Throwable) {
            android.util.Log.e("MainActivity", "Error in onDestroy Shizuku cleanup", t)
        }
    }
}
