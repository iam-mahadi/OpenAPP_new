package com.studio.shizutools

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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

        // 1. Obtain shared lazy singletons from OpenAppApplication / AppDatabase.getInstance
        val app = application as? OpenAppApplication
        database = app?.database ?: AppDatabase.getInstance(applicationContext)
        preferencesRepository = app?.preferencesRepository ?: UserPreferencesRepository(applicationContext)
        appManagerRepository = app?.appManagerRepository ?: AppManagerRepository(
            context = applicationContext,
            appDao = database.appDao(),
            pinnedAppDao = database.pinnedAppDao(),
            freezeHistoryDao = database.freezeHistoryDao(),
            database = database
        )

        // 2. Initialize ViewModels (Shizuku check runs asynchronously in onResume)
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
            SettingsViewModel.Factory(applicationContext, preferencesRepository, database.freezeHistoryDao())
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

            val notificationPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { _ -> }
            var hasRequestedNotifPermission by rememberSaveable { mutableStateOf(false) }

            LaunchedEffect(Unit) {
                if (!hasRequestedNotifPermission &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(
                        this@MainActivity,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) != PackageManager.PERMISSION_GRANTED
                ) {
                    hasRequestedNotifPermission = true
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }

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
        val action = intent?.action
        if (action == ShortcutHelper.ACTION_TEMP_LAUNCH || action == ShortcutHelper.LEGACY_ACTION_TEMP_LAUNCH) {
            val pkgName = intent.getStringExtra(ShortcutHelper.EXTRA_PACKAGE_NAME)
                ?: intent.getStringExtra(com.studio.shizutools.service.TempLaunchService.EXTRA_PKG_NAME)
            if (!com.studio.shizutools.util.PackageValidator.isValidInstalledPackage(applicationContext, pkgName) ||
                com.studio.shizutools.util.PackageValidator.isCriticalPackage(pkgName)
            ) {
                android.util.Log.w("MainActivity", "Blocked invalid, uninstalled, or critical shortcut package: $pkgName")
                return
            }
            val validPkg = pkgName!!
            val label = try {
                val ai = packageManager.getApplicationInfo(validPkg, 0)
                packageManager.getApplicationLabel(ai).toString()
            } catch (_: Exception) {
                validPkg
            }
            val dummyApp = AppInfo(
                packageName = validPkg,
                appName = label,
                isFrozen = false,
                isPinned = true,
                isSystemApp = false,
                versionName = "1.0"
            )
            homeViewModel.launchTemporaryMode(dummyApp)
        }
    }

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                ShizukuManager.checkStatus()
                if (ShizukuManager.isServiceRunning.value && !ShizukuManager.hasPermission.value) {
                    withContext(Dispatchers.Main) {
                        ShizukuManager.requestPermission()
                    }
                }
            } catch (t: Throwable) {
                android.util.Log.e("MainActivity", "Error in onResume Shizuku check", t)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        // Do NOT cleanup ShizukuManager here; it is application-scoped to keep background services and shortcuts alive
    }
}
