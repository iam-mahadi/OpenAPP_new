package com.studio.shizutools.ui.apps

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.studio.shizutools.data.repository.AppInfo
import com.studio.shizutools.data.repository.AppManagerRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class AppFilter {
    ALL, ENABLED, FROZEN, PINNED
}

data class AppsUiState(
    val searchQuery: String = "",
    val selectedFilter: AppFilter = AppFilter.ALL,
    val userAppsOnly: Boolean = true,
    val appsList: List<AppInfo> = emptyList(),
    val totalCount: Int = 0,
    val enabledCount: Int = 0,
    val frozenCount: Int = 0,
    val pinnedCount: Int = 0,
    val isLoading: Boolean = true,
    val processingPackages: Set<String> = emptySet(),
    val actionMessage: String? = null
)

class AppsViewModel(
    private val repository: AppManagerRepository
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedFilter = MutableStateFlow(AppFilter.ALL)
    val selectedFilter: StateFlow<AppFilter> = _selectedFilter.asStateFlow()

    private val _userAppsOnly = MutableStateFlow(true)
    val userAppsOnly: StateFlow<Boolean> = _userAppsOnly.asStateFlow()

    private val _rawAppsList = MutableStateFlow<List<AppInfo>>(emptyList())
    private val _processingPackages = MutableStateFlow<Set<String>>(emptySet())
    private val _isLoading = MutableStateFlow(true)
    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    val uiState: StateFlow<AppsUiState> = combine(
        _searchQuery,
        _selectedFilter,
        _userAppsOnly,
        _rawAppsList,
        _processingPackages,
        _isLoading,
        _actionMessage
    ) { args: Array<Any?> ->
        val query = (args[0] as? String) ?: ""
        val filter = (args[1] as? AppFilter) ?: AppFilter.ALL
        val onlyUser = (args[2] as? Boolean) ?: true
        @Suppress("UNCHECKED_CAST")
        val apps = (args[3] as? List<AppInfo>) ?: emptyList()
        @Suppress("UNCHECKED_CAST")
        val processing = (args[4] as? Set<String>) ?: emptySet()
        val loading = (args[5] as? Boolean) ?: false
        val message = args[6] as? String

        val baseApps = if (onlyUser) apps.filter { !it.isSystemApp || it.isPinned || it.isFrozen } else apps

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
        }

        AppsUiState(
            searchQuery = query,
            selectedFilter = filter,
            userAppsOnly = onlyUser,
            appsList = filtered,
            totalCount = total,
            enabledCount = enabled,
            frozenCount = frozen,
            pinnedCount = pinned,
            isLoading = loading,
            processingPackages = processing,
            actionMessage = message
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AppsUiState()
    )

    init {
        loadAppsAndObserveCache()
    }

    private fun loadAppsAndObserveCache() {
        viewModelScope.launch(Dispatchers.IO) {
            repository.initAndPreloadAppsCache()
        }
        viewModelScope.launch(Dispatchers.IO) {
            repository.cachedAppsFlow.collect { appsWithState ->
                _rawAppsList.value = appsWithState
                _isLoading.value = false
            }
        }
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

    fun toggleFreeze(app: AppInfo) {
        val pkg = app.packageName
        val targetFrozenState = !app.isFrozen

        // Silently execute freeze update asynchronously in background on Dispatchers.IO
        viewModelScope.launch(Dispatchers.IO) {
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
        }
    }

    fun togglePin(app: AppInfo) {
        val pkg = app.packageName
        val targetPinnedState = !app.isPinned

        // Optimistic update
        _rawAppsList.value = _rawAppsList.value.map {
            if (it.packageName == pkg) it.copy(isPinned = targetPinnedState) else it
        }

        viewModelScope.launch(Dispatchers.IO) {
            repository.togglePinApp(app.packageName, app.isPinned)
            val action = if (targetPinnedState) "pinned to Home" else "unpinned from Home"
            _actionMessage.value = "${app.appName} $action"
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
