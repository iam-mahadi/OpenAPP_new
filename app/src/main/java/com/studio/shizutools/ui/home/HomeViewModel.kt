package com.studio.shizutools.ui.home

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.studio.shizutools.data.preferences.UserPreferencesRepository
import com.studio.shizutools.data.preferences.UserSettings
import com.studio.shizutools.data.repository.AppInfo
import com.studio.shizutools.data.repository.AppManagerRepository
import com.studio.shizutools.service.TempLaunchService
import com.studio.shizutools.shizuku.ShizukuManager
import com.studio.shizutools.util.DeviceInfo
import com.studio.shizutools.util.DeviceInfoProvider
import com.studio.shizutools.util.ShortcutHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AdbTerminalResult(
    val command: String,
    val success: Boolean,
    val output: String,
    val error: String,
    val timestamp: Long = System.currentTimeMillis()
)

data class HomeUiState(
    val deviceInfo: DeviceInfo? = null,
    val isShizukuRunning: Boolean = false,
    val hasShizukuPermission: Boolean = false,
    val pinnedApps: List<AppInfo> = emptyList(),
    val totalFrozenAppsCount: Int = 0,
    val totalFreezeActionsCount: Int = 0,
    val estimatedRamSavedMb: Int = 0,
    val activeTempLaunchPkg: String? = null,
    val remainingSeconds: Int = 0,
    val activeSessions: List<com.studio.shizutools.service.ActiveTempSession> = emptyList(),
    val isLoading: Boolean = true,
    val userSettings: UserSettings = UserSettings()
)

class HomeViewModel(
    private val context: Context,
    private val repository: AppManagerRepository,
    private val preferencesRepository: UserPreferencesRepository
) : ViewModel() {

    private val _terminalResult = MutableStateFlow<AdbTerminalResult?>(null)
    val terminalResult: StateFlow<AdbTerminalResult?> = _terminalResult.asStateFlow()

    private val _isExecutingCommand = MutableStateFlow(false)
    val isExecutingCommand: StateFlow<Boolean> = _isExecutingCommand.asStateFlow()

    private val _deviceInfo = MutableStateFlow<DeviceInfo?>(null)
    val deviceInfo: StateFlow<DeviceInfo?> = _deviceInfo.asStateFlow()

    private val _allApps = MutableStateFlow<List<AppInfo>>(emptyList())

    // Tracks transient drag order without permanently masking live DB updates
    private val _pendingOrderPkgs = MutableStateFlow<List<String>?>(null)

    val uiState: StateFlow<HomeUiState> = combine(
        _deviceInfo,
        ShizukuManager.isServiceRunning,
        ShizukuManager.hasPermission,
        _allApps,
        repository.pinnedAppsFlow,
        repository.totalFreezeCount,
        TempLaunchService.activeTempPackage,
        TempLaunchService.remainingSeconds,
        TempLaunchService.activeSessionsFlow,
        preferencesRepository.userSettingsFlow,
        _pendingOrderPkgs
    ) { args: Array<Any?> ->
        val devInfo = args[0] as? DeviceInfo
        val shizukuRunning = (args[1] as? Boolean) ?: false
        val shizukuPerm = (args[2] as? Boolean) ?: false
        @Suppress("UNCHECKED_CAST")
        val appsList = (args[3] as? List<AppInfo>) ?: emptyList()
        @Suppress("UNCHECKED_CAST")
        val dbPinnedList = (args[4] as? List<AppInfo>) ?: emptyList()
        val freezeCount = (args[5] as? Int) ?: 0
        val tempPkg = args[6] as? String
        val remSecs = (args[7] as? Int) ?: 0
        @Suppress("UNCHECKED_CAST")
        val sessionsList = (args[8] as? List<com.studio.shizutools.service.ActiveTempSession>) ?: emptyList()
        val settings = (args[9] as? UserSettings) ?: UserSettings()
        @Suppress("UNCHECKED_CAST")
        val pendingOrder = args[10] as? List<String>

        // Preserve live DB state updates; only order by pending drag list when active
        val pinnedAppsList = pendingOrder?.let { order ->
            val map = dbPinnedList.associateBy { it.packageName }
            order.mapNotNull { map[it] } + dbPinnedList.filter { it.packageName !in order }
        } ?: dbPinnedList

        val frozenAppsCount = appsList.count { it.isFrozen }
        val ramSaved = frozenAppsCount * 145 // ~145MB saved per frozen app estimate

        HomeUiState(
            deviceInfo = devInfo,
            isShizukuRunning = shizukuRunning,
            hasShizukuPermission = shizukuPerm,
            pinnedApps = pinnedAppsList,
            totalFrozenAppsCount = frozenAppsCount,
            totalFreezeActionsCount = freezeCount,
            estimatedRamSavedMb = ramSaved,
            activeTempLaunchPkg = tempPkg,
            remainingSeconds = remSecs,
            activeSessions = sessionsList,
            isLoading = appsList.isEmpty() && pinnedAppsList.isEmpty(),
            userSettings = settings
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = HomeUiState()
    )

    init {
        loadDeviceInfo()
        loadAppsAndPreloadCache()
    }

    fun refresh() {
        viewModelScope.launch(Dispatchers.IO) {
            loadDeviceInfo()
            loadAppsAndPreloadCache()
            ShizukuManager.checkStatus()
        }
    }

    private fun loadDeviceInfo() {
        viewModelScope.launch(Dispatchers.IO) {
            _deviceInfo.value = DeviceInfoProvider.getDeviceInfo(context)
        }
    }

    private fun loadAppsAndPreloadCache() {
        viewModelScope.launch(Dispatchers.IO) {
            repository.initAndPreloadAppsCache()
        }
        viewModelScope.launch(Dispatchers.IO) {
            repository.cachedAppsFlow.collect { appsWithState ->
                _allApps.value = appsWithState
            }
        }
    }

    fun requestShizukuPermission() {
        ShizukuManager.requestPermission()
    }

    fun launchTemporaryMode(appInfo: AppInfo) {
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
            appIcon = appInfo.icon,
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

    fun addCustomAdbCommand(command: String) {
        viewModelScope.launch(Dispatchers.IO) {
            preferencesRepository.addCustomAdbCommand(command)
        }
    }

    fun removeCustomAdbCommand(command: String) {
        viewModelScope.launch(Dispatchers.IO) {
            preferencesRepository.removeCustomAdbCommand(command)
        }
    }

    fun executeTerminalCommand(command: String) {
        if (command.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            _isExecutingCommand.value = true
            val res = ShizukuManager.executeAdbCommand(command.trim())
            _terminalResult.value = AdbTerminalResult(
                command = command.trim(),
                success = res.success,
                output = res.output,
                error = res.error
            )
            _isExecutingCommand.value = false
        }
    }

    fun clearTerminalResult() {
        _terminalResult.value = null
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
