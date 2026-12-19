package com.studio.shizutools.ui.settings

import android.content.Context
import android.os.Build
import android.os.PowerManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.studio.shizutools.data.backup.BackupManager
import com.studio.shizutools.data.db.FreezeHistoryDao
import com.studio.shizutools.data.db.FreezeHistoryEntity
import com.studio.shizutools.data.preferences.UserPreferencesRepository
import com.studio.shizutools.data.preferences.UserSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val userSettings: UserSettings = UserSettings(),
    val freezeHistoryList: List<FreezeHistoryEntity> = emptyList(),
    val latestBackup: BackupManager.BackupSummary? = null,
    val backupMessage: String? = null,
    val isOperationInProgress: Boolean = false,
    val isBatteryOptimizationIgnored: Boolean = false
)

class SettingsViewModel(
    private val preferencesRepository: UserPreferencesRepository,
    private val freezeHistoryDao: FreezeHistoryDao
) : ViewModel() {

    private val _latestBackup = MutableStateFlow<BackupManager.BackupSummary?>(null)
    private val _backupMessage = MutableStateFlow<String?>(null)
    private val _isOperationInProgress = MutableStateFlow(false)
    private val _isBatteryOptimizationIgnored = MutableStateFlow(false)

    @Suppress("UNCHECKED_CAST")
    val uiState: StateFlow<SettingsUiState> = combine(
        listOf(
            preferencesRepository.userSettingsFlow,
            freezeHistoryDao.getRecentHistory(),
            _latestBackup,
            _backupMessage,
            _isOperationInProgress,
            _isBatteryOptimizationIgnored
        )
    ) { args: Array<Any?> ->
        SettingsUiState(
            userSettings = args[0] as? UserSettings ?: UserSettings(),
            freezeHistoryList = args[1] as? List<FreezeHistoryEntity> ?: emptyList(),
            latestBackup = args[2] as? BackupManager.BackupSummary,
            backupMessage = args[3] as? String,
            isOperationInProgress = args[4] as? Boolean ?: false,
            isBatteryOptimizationIgnored = args[5] as? Boolean ?: false
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SettingsUiState()
    )

    fun loadInitialState(context: Context) {
        viewModelScope.launch {
            checkBatteryOptimization(context)
            _latestBackup.value = BackupManager.getLatestSnapshotSummary(context)
        }
    }

    fun checkBatteryOptimization(context: Context) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
                _isBatteryOptimizationIgnored.value = pm.isIgnoringBatteryOptimizations(context.packageName)
            } else {
                _isBatteryOptimizationIgnored.value = true
            }
        } catch (e: Exception) {
            _isBatteryOptimizationIgnored.value = false
        }
    }

    fun createBackup(context: Context) {
        viewModelScope.launch {
            _isOperationInProgress.value = true
            val result = BackupManager.createSnapshotBackup(context)
            _isOperationInProgress.value = false
            result.onSuccess { summary ->
                _latestBackup.value = summary
                _backupMessage.value = "Backup created successfully! (${summary.pinnedCount} pinned apps saved)"
            }.onFailure { err ->
                _backupMessage.value = "Backup failed: ${err.localizedMessage ?: "Unknown error"}"
            }
        }
    }

    fun restoreBackup(context: Context) {
        viewModelScope.launch {
            _isOperationInProgress.value = true
            val result = BackupManager.restoreSnapshotBackup(context)
            _isOperationInProgress.value = false
            result.onSuccess { msg ->
                _backupMessage.value = msg
                _latestBackup.value = BackupManager.getLatestSnapshotSummary(context)
            }.onFailure { err ->
                _backupMessage.value = "Restore failed: ${err.localizedMessage ?: "Unknown error"}"
            }
        }
    }

    fun restoreFromJson(context: Context, json: String) {
        viewModelScope.launch {
            _isOperationInProgress.value = true
            val result = BackupManager.restoreFromJson(context, json)
            _isOperationInProgress.value = false
            result.onSuccess { msg ->
                _backupMessage.value = msg
                _latestBackup.value = BackupManager.getLatestSnapshotSummary(context)
            }.onFailure { err ->
                _backupMessage.value = "JSON Restore failed: ${err.localizedMessage ?: "Invalid format"}"
            }
        }
    }

    private val _dryRunPreview = MutableStateFlow<BackupManager.DryRunRestorePreview?>(null)
    val dryRunPreview: StateFlow<BackupManager.DryRunRestorePreview?> = _dryRunPreview.asStateFlow()

    fun requestDryRunPreview(context: Context, json: String? = null) {
        viewModelScope.launch {
            val preview = BackupManager.previewRestore(context, json)
            _dryRunPreview.value = preview
        }
    }

    fun clearDryRunPreview() {
        _dryRunPreview.value = null
    }

    fun clearBackupMessage() {
        _backupMessage.value = null
    }

    fun setTimeoutMinutes(minutes: Int) {
        viewModelScope.launch {
            preferencesRepository.updateTimeoutMinutes(minutes)
        }
    }

    fun setAutoDisableOnRecentClear(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.updateAutoDisableOnRecentClear(enabled)
        }
    }

    fun setShowPersistentNotification(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.updateShowPersistentNotification(enabled)
        }
    }

    fun setThemeMode(mode: String) {
        viewModelScope.launch {
            preferencesRepository.updateThemeMode(mode)
        }
    }

    fun setOptimizationProfile(profile: String) {
        viewModelScope.launch {
            preferencesRepository.updateOptimizationProfile(profile)
        }
    }

    fun clearFreezeHistory() {
        viewModelScope.launch {
            freezeHistoryDao.clearHistory()
        }
    }

    fun setFloatingThemePreset(presetId: String) {
        viewModelScope.launch {
            preferencesRepository.updateFloatingThemePreset(presetId)
        }
    }

    fun setFloatingCustomBgColor(colorLong: Long) {
        viewModelScope.launch {
            preferencesRepository.updateFloatingCustomBgColor(colorLong)
        }
    }

    fun setFloatingBgOpacity(opacity: Float) {
        viewModelScope.launch {
            preferencesRepository.updateFloatingBgOpacity(opacity)
        }
    }

    fun setFloatingScrimDim(dim: Float) {
        viewModelScope.launch {
            preferencesRepository.updateFloatingScrimDim(dim)
        }
    }

    fun setFloatingWindowWidth(widthDp: Int) {
        viewModelScope.launch {
            preferencesRepository.updateFloatingWindowWidth(widthDp)
        }
    }

    fun setFloatingIconScale(scaleDp: Int) {
        viewModelScope.launch {
            preferencesRepository.updateFloatingIconScale(scaleDp)
        }
    }

    fun setFloatingGridColumns(columns: Int) {
        viewModelScope.launch {
            preferencesRepository.updateFloatingGridColumns(columns)
        }
    }

    fun setFloatingUseDynamicWallpaperColor(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.updateFloatingUseDynamicWallpaperColor(enabled)
        }
    }

    fun setFloatingMaxHeight(maxHeightDp: Int) {
        viewModelScope.launch {
            preferencesRepository.updateFloatingMaxHeight(maxHeightDp)
        }
    }

    fun setFloatingHeaderTitle(title: String) {
        viewModelScope.launch {
            preferencesRepository.updateFloatingHeaderTitle(title)
        }
    }

    fun setFloatingShowSubtitle(show: Boolean) {
        viewModelScope.launch {
            preferencesRepository.updateFloatingShowSubtitle(show)
        }
    }

    fun setFloatingSubtitleText(text: String) {
        viewModelScope.launch {
            preferencesRepository.updateFloatingSubtitleText(text)
        }
    }

    fun setFloatingHeaderLayout(layout: String) {
        viewModelScope.launch {
            preferencesRepository.updateFloatingHeaderLayout(layout)
        }
    }

    fun setFloatingCardPadding(paddingDp: Int) {
        viewModelScope.launch {
            preferencesRepository.updateFloatingCardPadding(paddingDp)
        }
    }

    class Factory(
        private val preferencesRepository: UserPreferencesRepository,
        private val freezeHistoryDao: FreezeHistoryDao
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(preferencesRepository, freezeHistoryDao) as T
        }
    }
}
