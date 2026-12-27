package com.studio.shizutools.ui.apps

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.studio.shizutools.data.repository.AppInfo
import com.studio.shizutools.data.repository.AppManagerRepository
import com.studio.shizutools.shizuku.ShizukuManager
import com.studio.shizutools.util.PackageValidator
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AppFilter {
    ALL, ENABLED, FROZEN, PINNED
}

data class AppsUiState(
    val searchQuery: String = "",
    val selectedFilter: AppFilter = AppFilter.ALL,
    val userAppsOnly: Boolean = true,
    val appsList: ImmutableList<AppInfo> = persistentListOf(),
    val totalCount: Int = 0,
    val enabledCount: Int = 0,
    val frozenCount: Int = 0,
    val pinnedCount: Int = 0,
    val isLoading: Boolean = true,
    val processingPackages: Set<String> = emptySet(),
    val actionMessage: String? = null
)

@OptIn(FlowPreview::class)
class AppsViewModel(
    private val repository: AppManagerRepository
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val debouncedSearchQuery: Flow<String> = _searchQuery
        .debounce { query -> if (query.isEmpty()) 0L else 120L }

    private val _selectedFilter = MutableStateFlow(AppFilter.ALL)
    val selectedFilter: StateFlow<AppFilter> = _selectedFilter.asStateFlow()

    private val _userAppsOnly = MutableStateFlow(true)
    val userAppsOnly: StateFlow<Boolean> = _userAppsOnly.asStateFlow()

    private val _pendingPinOverrides = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    private val _processingPackages = MutableStateFlow<Set<String>>(emptySet())
    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    val uiState: StateFlow<AppsUiState> = combine(
        debouncedSearchQuery,
        _selectedFilter,
        _userAppsOnly,
        repository.cachedAppsFlow.map { it to true }.onStart { emit(emptyList<AppInfo>() to false) },
        _pendingPinOverrides,
        _processingPackages,
        repository.isSyncing,
        _actionMessage
    ) { args: Array<Any?> ->
        val query = (args[0] as? String) ?: ""
        val filter = (args[1] as? AppFilter) ?: AppFilter.ALL
        val onlyUser = (args[2] as? Boolean) ?: true
        @Suppress("UNCHECKED_CAST")
        val appsEmission = args[3] as? Pair<List<AppInfo>, Boolean> ?: (emptyList<AppInfo>() to false)
        val rawApps = appsEmission.first
        val hasDbEmitted = appsEmission.second
        @Suppress("UNCHECKED_CAST")
        val pinOverrides = (args[4] as? Map<String, Boolean>) ?: emptyMap()
        @Suppress("UNCHECKED_CAST")
        val processing = (args[5] as? Set<String>) ?: emptySet()
        val isSyncing = (args[6] as? Boolean) ?: false
        val message = args[7] as? String

        val resolvedApps = if (pinOverrides.isEmpty()) {
            rawApps
        } else {
            rawApps.map { app ->
                val override = pinOverrides[app.packageName]
                if (override != null && override != app.isPinned) app.copy(isPinned = override) else app
            }
        }

        val baseApps = if (onlyUser) resolvedApps.filter { !it.isSystemApp || it.isPinned || it.isFrozen } else resolvedApps

        val total = baseApps.size
        val enabled = baseApps.count { !it.isFrozen }
        val frozen = baseApps.count { it.isFrozen }
        val pinned = baseApps.count { it.isPinned }

        val filtered = baseApps.filter { app ->
            val matchesSearch = query.isEmpty() ||
                    app.appName.contains(query, ignoreCase = true) ||
                    app.packageName.contains(query, ignoreCase = true)

            val matchesFilter = when (filter) {
                AppFilter.ALL -> true
                AppFilter.ENABLED -> !app.isFrozen
                AppFilter.FROZEN -> app.isFrozen
                AppFilter.PINNED -> app.isPinned
            }

            matchesSearch && matchesFilter
        }.toImmutableList()

        AppsUiState(
            searchQuery = query,
            selectedFilter = filter,
            userAppsOnly = onlyUser,
            appsList = filtered,
            totalCount = total,
            enabledCount = enabled,
            frozenCount = frozen,
            pinnedCount = pinned,
            isLoading = !hasDbEmitted || (isSyncing && rawApps.isEmpty()),
            processingPackages = processing,
            actionMessage = message
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = AppsUiState()
        )

    init {
        repository.initAndPreloadAppsCache()
    }

    fun onSearchQueryChange(newQuery: String) {
        _searchQuery.value = newQuery
    }

    fun onFilterSelect(filter: AppFilter) {
        _selectedFilter.value = filter
    }

    fun onToggleUserAppsOnly() {
        _userAppsOnly.value = !_userAppsOnly.value
    }

    fun toggleFreeze(app: AppInfo, allowCritical: Boolean = false) {
        if (!app.isFrozen &&
            (app.isCritical || PackageValidator.isCriticalPackage(app.packageName)) &&
            !allowCritical
        ) {
            _actionMessage.value = "${app.appName} is a critical system package. Confirm freeze in the safety dialog."
            return
        }

        if (!ShizukuManager.isServiceRunning.value || !ShizukuManager.hasPermission.value) {
            _actionMessage.value = "Shizuku/Shevery service is not active or permission not granted."
            return
        }

        val pkg = app.packageName
        if (pkg in _processingPackages.value) {
            return
        }

        val targetFrozenState = !app.isFrozen
        _processingPackages.update { it + pkg }

        viewModelScope.launch(Dispatchers.IO) {
            try {
                repository.updateAppFreezeInRam(pkg, targetFrozenState)

                val success = if (targetFrozenState) {
                    repository.freezeApp(app.packageName, app.appName)
                } else {
                    repository.unfreezeApp(app.packageName, app.appName)
                }

                if (success) {
                    val action = if (targetFrozenState) "Frozen" else "Unfrozen"
                    _actionMessage.value = "${app.appName} $action successfully"
                } else {
                    // Revert optimistic change on failure
                    repository.updateAppFreezeInRam(pkg, app.isFrozen)
                    _actionMessage.value = "Failed to update ${app.appName}. Check Shizuku status."
                }
            } finally {
                _processingPackages.update { it - pkg }
            }
        }
    }

    fun togglePin(app: AppInfo) {
        val pkg = app.packageName
        val targetPinnedState = !app.isPinned

        _pendingPinOverrides.update { it + (pkg to targetPinnedState) }

        viewModelScope.launch(Dispatchers.IO) {
            try {
                repository.togglePinApp(pkg, app.isPinned)
                val action = if (targetPinnedState) "pinned to Home" else "unpinned from Home"
                _actionMessage.value = "${app.appName} $action"
            } finally {
                _pendingPinOverrides.update { it - pkg }
            }
        }
    }

    fun clearActionMessage() {
        _actionMessage.value = null
    }

    class Factory(
        private val repository: AppManagerRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AppsViewModel(repository) as T
        }
    }
}
