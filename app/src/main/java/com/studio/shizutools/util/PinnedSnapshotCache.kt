package com.studio.shizutools.util

import com.studio.shizutools.data.repository.AppInfo
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * High-speed in-memory cache for pinned applications.
 * Pre-hydrated in background so floating window opens with 0ms query latency on frame 1.
 */
object PinnedSnapshotCache {

    private val _pinnedApps = MutableStateFlow<ImmutableList<AppInfo>>(persistentListOf())
    val pinnedApps: StateFlow<ImmutableList<AppInfo>> = _pinnedApps.asStateFlow()

    private val _isHydrated = MutableStateFlow(false)
    val isHydrated: StateFlow<Boolean> = _isHydrated.asStateFlow()

    fun update(apps: List<AppInfo>) {
        _pinnedApps.value = apps.toImmutableList()
        _isHydrated.value = true
    }

    fun getImmediate(): ImmutableList<AppInfo> = _pinnedApps.value
}
