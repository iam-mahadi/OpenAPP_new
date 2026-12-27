package com.studio.shizutools.ui.home

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.studio.shizutools.data.preferences.UserPreferencesRepository
import com.studio.shizutools.data.preferences.UserSettings
import com.studio.shizutools.data.repository.AppInfo
import com.studio.shizutools.data.repository.AppManagerRepository
import com.studio.shizutools.service.ActiveTempSession
import com.studio.shizutools.service.TempLaunchService
import com.studio.shizutools.shizuku.ShizukuManager
import com.studio.shizutools.util.PackageValidator
import com.studio.shizutools.util.ShortcutHelper
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
    val isShizukuRunning: Boolean = false,
    val hasShizukuPermission: Boolean = false,
    val pinnedApps: ImmutableList<AppInfo> = persistentListOf(),
    val totalFreezeActionsCount: Int = 0,
    val activeTempLaunchPkg: String? = null,
    val remainingSeconds: Int = 0,
    val activeSessions: ImmutableList<ActiveTempSession> = persistentListOf(),
    val isLoading: Boolean = true,
    val userSettings: UserSettings = UserSettings()
)

class HomeViewModel(
    private val context: Context,
    private val repository: AppManagerRepository,
    private val preferencesRepository: UserPreferencesRepository
) : ViewModel() {

    // Tracks transient drag order without permanently masking live DB updates
    private val _pendingOrderPkgs = MutableStateFlow<List<String>?>(null)

    val uiState: StateFlow<HomeUiState> = combine(
        ShizukuManager.isServiceRunning,
        ShizukuManager.hasPermission,
        repository.pinnedAppsFlow.map { it to true }.onStart { emit(emptyList<AppInfo>() to false) },
        repository.totalFreezeCount,
        TempLaunchService.activeTempPackage,
        TempLaunchService.remainingSeconds,
        TempLaunchService.activeSessionsFlow,
        preferencesRepository.userSettingsFlow,
        _pendingOrderPkgs,
        repository.isSyncing
    ) { args: Array<Any?> ->
        val shizukuRunning = (args[0] as? Boolean) ?: false
        val shizukuPerm = (args[1] as? Boolean) ?: false
        @Suppress("UNCHECKED_CAST")
        val pinnedEmission = args[2] as? Pair<List<AppInfo>, Boolean> ?: (emptyList<AppInfo>() to false)
        val dbPinnedList = pinnedEmission.first
        val hasPinnedEmitted = pinnedEmission.second
        val freezeCount = (args[3] as? Int) ?: 0
        val tempPkg = args[4] as? String
        val remSecs = (args[5] as? Int) ?: 0
        @Suppress("UNCHECKED_CAST")
        val sessionsList = ((args[6] as? List<ActiveTempSession>) ?: emptyList()).toImmutableList()
        val settings = (args[7] as? UserSettings) ?: UserSettings()
        @Suppress("UNCHECKED_CAST")
        val pendingOrder = args[8] as? List<String>
        val isSyncing = (args[9] as? Boolean) ?: false

        // Preserve live DB state updates; only order by pending drag list when active
        val pinnedAppsList = (pendingOrder?.let { order ->
            val map = dbPinnedList.associateBy { it.packageName }
            order.mapNotNull { map[it] } + dbPinnedList.filter { it.packageName !in order }
        } ?: dbPinnedList).toImmutableList()

        HomeUiState(
            isShizukuRunning = shizukuRunning,
            hasShizukuPermission = shizukuPerm,
            pinnedApps = pinnedAppsList,
            totalFreezeActionsCount = freezeCount,
            activeTempLaunchPkg = tempPkg,
            remainingSeconds = remSecs,
            activeSessions = sessionsList,
            isLoading = !hasPinnedEmitted || (isSyncing && pinnedAppsList.isEmpty()),
            userSettings = settings
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = HomeUiState()
        )

    init {
        repository.initAndPreloadAppsCache()
    }

    fun refresh() {
        viewModelScope.launch(Dispatchers.IO) {
            repository.initAndPreloadAppsCache()
            ShizukuManager.checkStatus()
        }
    }

    fun requestShizukuPermission() {
        ShizukuManager.requestPermission()
    }

    fun launchTemporaryMode(appInfo: AppInfo) {
        if (!PackageValidator.isValidInstalledPackage(context, appInfo.packageName) ||
            PackageValidator.isCriticalPackage(appInfo.packageName)
        ) {
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val settings = uiState.value.userSettings
            TempLaunchService.startService(
                context = context,
                packageName = appInfo.packageName,
                timeoutMinutes = settings.timeoutMinutes,
                autoFreezeRecent = settings.autoDisableOnRecentClear,
                showNotification = settings.showPersistentNotification
            )
            repository.recordTempLaunch(appInfo.packageName, appInfo.appName)
        }
    }

    fun freezeNow(packageName: String? = null) {
        TempLaunchService.freezeNow(context, packageName)
    }

    fun freezeAllActive() {
        TempLaunchService.freezeNow(context, null)
    }

    fun extendTempTime(minutes: Int = 5, packageName: String? = null) {
        TempLaunchService.extendTime(context, packageName, minutes)
    }

    fun keepSessionActive(packageName: String) {
        TempLaunchService.keepActive(context, packageName)
    }

    fun createHomeShortcut(appInfo: AppInfo): Boolean {
        val settings = uiState.value.userSettings
        return ShortcutHelper.createHomeShortcut(
            context = context,
            packageName = appInfo.packageName,
            appName = appInfo.appName,
            timeoutMinutes = settings.timeoutMinutes
        )
    }

    fun createPinnedFolderShortcut(): Boolean {
        return ShortcutHelper.createPinnedFolderShortcut(context)
    }

    fun togglePin(appInfo: AppInfo) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.togglePinApp(appInfo.packageName, appInfo.isPinned)
        }
    }

    fun movePinnedApp(fromIndex: Int, toIndex: Int) {
        val current = uiState.value.pinnedApps.map { it.packageName }.toMutableList()
        if (fromIndex in current.indices && toIndex in current.indices && fromIndex != toIndex) {
            current.add(toIndex, current.removeAt(fromIndex))
            _pendingOrderPkgs.value = current
        }
    }

    fun onDragFinished() {
        val finalOrder = _pendingOrderPkgs.value ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repository.updatePinnedAppsOrder(finalOrder)
            _pendingOrderPkgs.value = null
        }
    }

    class Factory(
        private val context: Context,
        private val repository: AppManagerRepository,
        private val preferencesRepository: UserPreferencesRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return HomeViewModel(context, repository, preferencesRepository) as T
        }
    }
}
