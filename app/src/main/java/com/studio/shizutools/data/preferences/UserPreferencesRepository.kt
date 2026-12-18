package com.studio.shizutools.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringSetPreferencesKey
import kotlinx.coroutines.flow.catch
import java.io.IOException

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "shizutools_settings")

data class UserSettings(
    val timeoutMinutes: Int = 5,
    val autoDisableOnRecentClear: Boolean = true,
    val showPersistentNotification: Boolean = true,
    val themeMode: String = "SYSTEM", // "SYSTEM", "DARK", "LIGHT"
    val optimizationProfile: String = "BALANCED", // "BALANCED", "AGGRESSIVE", "BATTERY_SAVER"
    val customAdbCommands: List<String> = emptyList()
)

class UserPreferencesRepository(private val context: Context) {

    private object PreferencesKeys {
        val TIMEOUT_MINUTES = intPreferencesKey("timeout_minutes")
        val AUTO_DISABLE_RECENT_CLEAR = booleanPreferencesKey("auto_disable_recent_clear")
        val SHOW_PERSISTENT_NOTIFICATION = booleanPreferencesKey("show_persistent_notification")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val OPTIMIZATION_PROFILE = stringPreferencesKey("optimization_profile")
        val CUSTOM_ADB_COMMANDS = stringSetPreferencesKey("custom_adb_commands")
    }

    val userSettingsFlow: Flow<UserSettings> = context.dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            UserSettings(
                timeoutMinutes = prefs[PreferencesKeys.TIMEOUT_MINUTES] ?: 5,
                autoDisableOnRecentClear = prefs[PreferencesKeys.AUTO_DISABLE_RECENT_CLEAR] ?: true,
                showPersistentNotification = prefs[PreferencesKeys.SHOW_PERSISTENT_NOTIFICATION] ?: true,
                themeMode = prefs[PreferencesKeys.THEME_MODE] ?: "SYSTEM",
                optimizationProfile = prefs[PreferencesKeys.OPTIMIZATION_PROFILE] ?: "BALANCED",
                customAdbCommands = prefs[PreferencesKeys.CUSTOM_ADB_COMMANDS]?.toList() ?: emptyList()
            )
        }

    suspend fun addCustomAdbCommand(command: String) {
        if (command.isBlank()) return
        context.dataStore.edit { prefs ->
            val current = prefs[PreferencesKeys.CUSTOM_ADB_COMMANDS]?.toMutableSet() ?: mutableSetOf()
            current.add(command.trim())
            prefs[PreferencesKeys.CUSTOM_ADB_COMMANDS] = current
        }
    }

    suspend fun removeCustomAdbCommand(command: String) {
        context.dataStore.edit { prefs ->
            val current = prefs[PreferencesKeys.CUSTOM_ADB_COMMANDS]?.toMutableSet() ?: mutableSetOf()
            current.remove(command.trim())
            prefs[PreferencesKeys.CUSTOM_ADB_COMMANDS] = current
        }
    }

    suspend fun updateTimeoutMinutes(minutes: Int) {
        context.dataStore.edit { prefs ->
            prefs[PreferencesKeys.TIMEOUT_MINUTES] = minutes
        }
    }

    suspend fun updateAutoDisableOnRecentClear(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[PreferencesKeys.AUTO_DISABLE_RECENT_CLEAR] = enabled
        }
    }

    suspend fun updateShowPersistentNotification(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[PreferencesKeys.SHOW_PERSISTENT_NOTIFICATION] = enabled
        }
    }

    suspend fun updateThemeMode(themeMode: String) {
        context.dataStore.edit { prefs ->
            prefs[PreferencesKeys.THEME_MODE] = themeMode
        }
    }

    suspend fun updateOptimizationProfile(profile: String) {
        context.dataStore.edit { prefs ->
            prefs[PreferencesKeys.OPTIMIZATION_PROFILE] = profile
        }
    }
}
