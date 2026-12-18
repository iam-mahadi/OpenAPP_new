package com.studio.shizutools.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "shizutools_settings")

data class UserSettings(
    val timeoutMinutes: Int = 5,
    val autoDisableOnRecentClear: Boolean = true,
    val showPersistentNotification: Boolean = true,
    val themeMode: String = "SYSTEM", // "SYSTEM", "DARK", "LIGHT"
    val optimizationProfile: String = "BALANCED", // "BALANCED", "AGGRESSIVE", "BATTERY_SAVER"
    val customAdbCommands: List<String> = emptyList(),
    // Floating Window Theme & Customization Settings
    val floatingThemePreset: String = FloatingThemeConfig.PRESET_FROSTED_GLASS,
    val floatingCustomBgColor: Long = 0xFFF1F5F9,
    val floatingBgOpacity: Float = 0.72f,
    val floatingScrimDim: Float = 0.28f,
    val floatingWindowWidthDp: Int = 340,
    val floatingIconScaleDp: Int = 54,
    val floatingGridColumns: Int = 3
)

class UserPreferencesRepository(private val context: Context) {

    private object PreferencesKeys {
        val TIMEOUT_MINUTES = intPreferencesKey("timeout_minutes")
        val AUTO_DISABLE_RECENT_CLEAR = booleanPreferencesKey("auto_disable_recent_clear")
        val SHOW_PERSISTENT_NOTIFICATION = booleanPreferencesKey("show_persistent_notification")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val OPTIMIZATION_PROFILE = stringPreferencesKey("optimization_profile")
        val CUSTOM_ADB_COMMANDS = stringSetPreferencesKey("custom_adb_commands")

        // Floating Window Theme Keys
        val FLOATING_THEME_PRESET = stringPreferencesKey("floating_theme_preset")
        val FLOATING_CUSTOM_BG_COLOR = longPreferencesKey("floating_custom_bg_color")
        val FLOATING_BG_OPACITY = floatPreferencesKey("floating_bg_opacity")
        val FLOATING_SCRIM_DIM = floatPreferencesKey("floating_scrim_dim")
        val FLOATING_WINDOW_WIDTH = intPreferencesKey("floating_window_width")
        val FLOATING_ICON_SCALE = intPreferencesKey("floating_icon_scale")
        val FLOATING_GRID_COLUMNS = intPreferencesKey("floating_grid_columns")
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
                customAdbCommands = prefs[PreferencesKeys.CUSTOM_ADB_COMMANDS]?.toList() ?: emptyList(),
                floatingThemePreset = prefs[PreferencesKeys.FLOATING_THEME_PRESET] ?: FloatingThemeConfig.PRESET_FROSTED_GLASS,
                floatingCustomBgColor = prefs[PreferencesKeys.FLOATING_CUSTOM_BG_COLOR] ?: 0xFFF1F5F9,
                floatingBgOpacity = prefs[PreferencesKeys.FLOATING_BG_OPACITY] ?: 0.72f,
                floatingScrimDim = prefs[PreferencesKeys.FLOATING_SCRIM_DIM] ?: 0.28f,
                floatingWindowWidthDp = prefs[PreferencesKeys.FLOATING_WINDOW_WIDTH] ?: 340,
                floatingIconScaleDp = prefs[PreferencesKeys.FLOATING_ICON_SCALE] ?: 54,
                floatingGridColumns = prefs[PreferencesKeys.FLOATING_GRID_COLUMNS] ?: 3
            )
        }

    val floatingThemeConfigFlow: Flow<FloatingThemeConfig> = userSettingsFlow.map { settings ->
        FloatingThemeConfig.createConfig(
            presetId = settings.floatingThemePreset,
            customBgColor = settings.floatingCustomBgColor,
            customOpacity = settings.floatingBgOpacity,
            customScrimDim = settings.floatingScrimDim,
            customWidthDp = settings.floatingWindowWidthDp,
            customIconTileDp = settings.floatingIconScaleDp,
            customColumns = settings.floatingGridColumns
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

    suspend fun updateFloatingThemePreset(preset: String) {
        context.dataStore.edit { prefs ->
            prefs[PreferencesKeys.FLOATING_THEME_PRESET] = preset
        }
    }

    suspend fun updateFloatingCustomBgColor(colorLong: Long) {
        context.dataStore.edit { prefs ->
            prefs[PreferencesKeys.FLOATING_CUSTOM_BG_COLOR] = colorLong
            prefs[PreferencesKeys.FLOATING_THEME_PRESET] = FloatingThemeConfig.PRESET_CUSTOM
        }
    }

    suspend fun updateFloatingBgOpacity(opacity: Float) {
        context.dataStore.edit { prefs ->
            prefs[PreferencesKeys.FLOATING_BG_OPACITY] = opacity
        }
    }

    suspend fun updateFloatingScrimDim(dim: Float) {
        context.dataStore.edit { prefs ->
            prefs[PreferencesKeys.FLOATING_SCRIM_DIM] = dim
        }
    }

    suspend fun updateFloatingWindowWidth(widthDp: Int) {
        context.dataStore.edit { prefs ->
            prefs[PreferencesKeys.FLOATING_WINDOW_WIDTH] = widthDp
        }
    }

    suspend fun updateFloatingIconScale(scaleDp: Int) {
        context.dataStore.edit { prefs ->
            prefs[PreferencesKeys.FLOATING_ICON_SCALE] = scaleDp
        }
    }

    suspend fun updateFloatingGridColumns(columns: Int) {
        context.dataStore.edit { prefs ->
            prefs[PreferencesKeys.FLOATING_GRID_COLUMNS] = columns
        }
    }
}
