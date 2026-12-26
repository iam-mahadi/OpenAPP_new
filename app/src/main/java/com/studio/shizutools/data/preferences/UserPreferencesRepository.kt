package com.studio.shizutools.data.preferences

import android.content.Context
import android.os.Build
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
    val floatingThemePreset: String = FloatingThemeConfig.PRESET_DYNAMIC_MONET,
    val floatingUseDynamicWallpaperColor: Boolean = true,
    val floatingCustomBgColor: Long = 0xFFF1F5F9,
    val floatingBgOpacity: Float = 0.72f,
    val floatingScrimDim: Float = 0.28f,
    val floatingWindowWidthDp: Int = 340,
    val floatingMaxHeightDp: Int = 390,
    val floatingIconScaleDp: Int = 54,
    val floatingGridColumns: Int = 3,
    val floatingHeaderTitle: String = "Pinned Apps",
    val floatingShowSubtitle: Boolean = false,
    val floatingSubtitleText: String = "Auto-freezes after launch",
    val floatingHeaderLayout: String = "STANDARD",
    val floatingCardPaddingDp: Int = 16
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
        val FLOATING_USE_DYNAMIC_WALLPAPER = booleanPreferencesKey("floating_use_dynamic_wallpaper")
        val FLOATING_CUSTOM_BG_COLOR = longPreferencesKey("floating_custom_bg_color")
        val FLOATING_BG_OPACITY = floatPreferencesKey("floating_bg_opacity")
        val FLOATING_SCRIM_DIM = floatPreferencesKey("floating_scrim_dim")
        val FLOATING_WINDOW_WIDTH = intPreferencesKey("floating_window_width")
        val FLOATING_MAX_HEIGHT = intPreferencesKey("floating_max_height")
        val FLOATING_ICON_SCALE = intPreferencesKey("floating_icon_scale")
        val FLOATING_GRID_COLUMNS = intPreferencesKey("floating_grid_columns")
        val FLOATING_HEADER_TITLE = stringPreferencesKey("floating_header_title")
        val FLOATING_SHOW_SUBTITLE = booleanPreferencesKey("floating_show_subtitle")
        val FLOATING_SUBTITLE_TEXT = stringPreferencesKey("floating_subtitle_text")
        val FLOATING_HEADER_LAYOUT = stringPreferencesKey("floating_header_layout")
        val FLOATING_CARD_PADDING = intPreferencesKey("floating_card_padding")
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
            val defaultPreset = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                FloatingThemeConfig.PRESET_DYNAMIC_MONET
            } else {
                FloatingThemeConfig.PRESET_FROSTED_GLASS
            }
            UserSettings(
                timeoutMinutes = prefs[PreferencesKeys.TIMEOUT_MINUTES] ?: 5,
                autoDisableOnRecentClear = prefs[PreferencesKeys.AUTO_DISABLE_RECENT_CLEAR] ?: true,
                showPersistentNotification = prefs[PreferencesKeys.SHOW_PERSISTENT_NOTIFICATION] ?: true,
                themeMode = prefs[PreferencesKeys.THEME_MODE] ?: "SYSTEM",
                optimizationProfile = prefs[PreferencesKeys.OPTIMIZATION_PROFILE] ?: "BALANCED",
                customAdbCommands = prefs[PreferencesKeys.CUSTOM_ADB_COMMANDS]?.toList() ?: emptyList(),
                floatingThemePreset = prefs[PreferencesKeys.FLOATING_THEME_PRESET] ?: defaultPreset,
                floatingUseDynamicWallpaperColor = prefs[PreferencesKeys.FLOATING_USE_DYNAMIC_WALLPAPER] ?: (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S),
                floatingCustomBgColor = prefs[PreferencesKeys.FLOATING_CUSTOM_BG_COLOR] ?: 0xFFF1F5F9,
                floatingBgOpacity = prefs[PreferencesKeys.FLOATING_BG_OPACITY] ?: 0.72f,
                floatingScrimDim = prefs[PreferencesKeys.FLOATING_SCRIM_DIM] ?: 0.28f,
                floatingWindowWidthDp = prefs[PreferencesKeys.FLOATING_WINDOW_WIDTH] ?: 340,
                floatingMaxHeightDp = prefs[PreferencesKeys.FLOATING_MAX_HEIGHT] ?: 390,
                floatingIconScaleDp = prefs[PreferencesKeys.FLOATING_ICON_SCALE] ?: 54,
                floatingGridColumns = prefs[PreferencesKeys.FLOATING_GRID_COLUMNS] ?: 3,
                floatingHeaderTitle = prefs[PreferencesKeys.FLOATING_HEADER_TITLE] ?: "Pinned Apps",
                floatingShowSubtitle = prefs[PreferencesKeys.FLOATING_SHOW_SUBTITLE] ?: false,
                floatingSubtitleText = prefs[PreferencesKeys.FLOATING_SUBTITLE_TEXT] ?: "Auto-freezes after launch",
                floatingHeaderLayout = prefs[PreferencesKeys.FLOATING_HEADER_LAYOUT] ?: "STANDARD",
                floatingCardPaddingDp = prefs[PreferencesKeys.FLOATING_CARD_PADDING] ?: 16
            )
        }

    val floatingThemeConfigFlow: Flow<FloatingThemeConfig> = userSettingsFlow.map { settings ->
        FloatingThemeConfig.createConfig(
            presetId = settings.floatingThemePreset,
            context = context,
            useDynamicWallpaperColor = settings.floatingUseDynamicWallpaperColor,
            customBgColor = settings.floatingCustomBgColor,
            customOpacity = settings.floatingBgOpacity,
            customScrimDim = settings.floatingScrimDim,
            customWidthDp = settings.floatingWindowWidthDp,
            customMaxHeightDp = settings.floatingMaxHeightDp,
            customIconTileDp = settings.floatingIconScaleDp,
            customColumns = settings.floatingGridColumns,
            headerTitle = settings.floatingHeaderTitle,
            showSubtitle = settings.floatingShowSubtitle,
            subtitleText = settings.floatingSubtitleText,
            headerLayout = settings.floatingHeaderLayout,
            cardPaddingDp = settings.floatingCardPaddingDp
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

    private fun syncFastConfig(prefs: Preferences) {
        val defaultPreset = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            FloatingThemeConfig.PRESET_DYNAMIC_MONET
        } else {
            FloatingThemeConfig.PRESET_FROSTED_GLASS
        }
        com.studio.shizutools.util.FloatingFastConfig.save(
            context,
            com.studio.shizutools.util.FloatingFastSnapshot(
                presetId = prefs[PreferencesKeys.FLOATING_THEME_PRESET] ?: defaultPreset,
                widthDp = prefs[PreferencesKeys.FLOATING_WINDOW_WIDTH] ?: 340,
                maxHeightDp = prefs[PreferencesKeys.FLOATING_MAX_HEIGHT] ?: 390,
                iconTileDp = prefs[PreferencesKeys.FLOATING_ICON_SCALE] ?: 54,
                columns = prefs[PreferencesKeys.FLOATING_GRID_COLUMNS] ?: 3,
                opacity = prefs[PreferencesKeys.FLOATING_BG_OPACITY] ?: 0.72f,
                scrimDim = prefs[PreferencesKeys.FLOATING_SCRIM_DIM] ?: 0.28f,
                headerTitle = prefs[PreferencesKeys.FLOATING_HEADER_TITLE] ?: "Pinned Apps",
                showSubtitle = prefs[PreferencesKeys.FLOATING_SHOW_SUBTITLE] ?: false,
                subtitleText = prefs[PreferencesKeys.FLOATING_SUBTITLE_TEXT] ?: "Auto-freezes after launch",
                headerLayout = prefs[PreferencesKeys.FLOATING_HEADER_LAYOUT] ?: "STANDARD",
                cardPaddingDp = prefs[PreferencesKeys.FLOATING_CARD_PADDING] ?: 16,
                useDynamicColor = prefs[PreferencesKeys.FLOATING_USE_DYNAMIC_WALLPAPER] ?: (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S),
                customBgColor = prefs[PreferencesKeys.FLOATING_CUSTOM_BG_COLOR] ?: 0xFFF1F5F9
            )
        )
    }

    suspend fun updateFloatingThemePreset(preset: String) {
        val updated = context.dataStore.edit { prefs ->
            prefs[PreferencesKeys.FLOATING_THEME_PRESET] = preset
        }
        syncFastConfig(updated)
    }

    suspend fun updateFloatingUseDynamicWallpaperColor(enabled: Boolean) {
        val updated = context.dataStore.edit { prefs ->
            prefs[PreferencesKeys.FLOATING_USE_DYNAMIC_WALLPAPER] = enabled
        }
        syncFastConfig(updated)
    }

    suspend fun updateFloatingCustomBgColor(colorLong: Long) {
        val updated = context.dataStore.edit { prefs ->
            prefs[PreferencesKeys.FLOATING_CUSTOM_BG_COLOR] = colorLong
            prefs[PreferencesKeys.FLOATING_THEME_PRESET] = FloatingThemeConfig.PRESET_CUSTOM
        }
        syncFastConfig(updated)
    }

    suspend fun updateFloatingBgOpacity(opacity: Float) {
        val updated = context.dataStore.edit { prefs ->
            prefs[PreferencesKeys.FLOATING_BG_OPACITY] = opacity
        }
        syncFastConfig(updated)
    }

    suspend fun updateFloatingScrimDim(dim: Float) {
        val updated = context.dataStore.edit { prefs ->
            prefs[PreferencesKeys.FLOATING_SCRIM_DIM] = dim
        }
        syncFastConfig(updated)
    }

    suspend fun updateFloatingWindowWidth(widthDp: Int) {
        val updated = context.dataStore.edit { prefs ->
            prefs[PreferencesKeys.FLOATING_WINDOW_WIDTH] = widthDp
        }
        syncFastConfig(updated)
    }

    suspend fun updateFloatingMaxHeight(maxHeightDp: Int) {
        val updated = context.dataStore.edit { prefs ->
            prefs[PreferencesKeys.FLOATING_MAX_HEIGHT] = maxHeightDp
        }
        syncFastConfig(updated)
    }

    suspend fun updateFloatingIconScale(scaleDp: Int) {
        val updated = context.dataStore.edit { prefs ->
            prefs[PreferencesKeys.FLOATING_ICON_SCALE] = scaleDp
        }
        syncFastConfig(updated)
    }

    suspend fun updateFloatingGridColumns(columns: Int) {
        val updated = context.dataStore.edit { prefs ->
            prefs[PreferencesKeys.FLOATING_GRID_COLUMNS] = columns
        }
        syncFastConfig(updated)
    }

    suspend fun updateFloatingHeaderTitle(title: String) {
        val updated = context.dataStore.edit { prefs ->
            prefs[PreferencesKeys.FLOATING_HEADER_TITLE] = title
        }
        syncFastConfig(updated)
    }

    suspend fun updateFloatingShowSubtitle(show: Boolean) {
        val updated = context.dataStore.edit { prefs ->
            prefs[PreferencesKeys.FLOATING_SHOW_SUBTITLE] = show
        }
        syncFastConfig(updated)
    }

    suspend fun updateFloatingSubtitleText(text: String) {
        val updated = context.dataStore.edit { prefs ->
            prefs[PreferencesKeys.FLOATING_SUBTITLE_TEXT] = text
        }
        syncFastConfig(updated)
    }

    suspend fun updateFloatingHeaderLayout(layout: String) {
        val updated = context.dataStore.edit { prefs ->
            prefs[PreferencesKeys.FLOATING_HEADER_LAYOUT] = layout
        }
        syncFastConfig(updated)
    }

    suspend fun updateFloatingCardPadding(paddingDp: Int) {
        val updated = context.dataStore.edit { prefs ->
            prefs[PreferencesKeys.FLOATING_CARD_PADDING] = paddingDp
        }
        syncFastConfig(updated)
    }

    suspend fun restoreAll(settings: UserSettings) {
        context.dataStore.edit { prefs ->
            prefs[PreferencesKeys.TIMEOUT_MINUTES] = settings.timeoutMinutes
            prefs[PreferencesKeys.AUTO_DISABLE_RECENT_CLEAR] = settings.autoDisableOnRecentClear
            prefs[PreferencesKeys.SHOW_PERSISTENT_NOTIFICATION] = settings.showPersistentNotification
            prefs[PreferencesKeys.THEME_MODE] = settings.themeMode
            prefs[PreferencesKeys.OPTIMIZATION_PROFILE] = settings.optimizationProfile
            prefs[PreferencesKeys.CUSTOM_ADB_COMMANDS] = settings.customAdbCommands.toSet()

            prefs[PreferencesKeys.FLOATING_THEME_PRESET] = settings.floatingThemePreset
            prefs[PreferencesKeys.FLOATING_USE_DYNAMIC_WALLPAPER] = settings.floatingUseDynamicWallpaperColor
            prefs[PreferencesKeys.FLOATING_CUSTOM_BG_COLOR] = settings.floatingCustomBgColor
            prefs[PreferencesKeys.FLOATING_BG_OPACITY] = settings.floatingBgOpacity
            prefs[PreferencesKeys.FLOATING_SCRIM_DIM] = settings.floatingScrimDim
            prefs[PreferencesKeys.FLOATING_WINDOW_WIDTH] = settings.floatingWindowWidthDp
            prefs[PreferencesKeys.FLOATING_MAX_HEIGHT] = settings.floatingMaxHeightDp
            prefs[PreferencesKeys.FLOATING_ICON_SCALE] = settings.floatingIconScaleDp
            prefs[PreferencesKeys.FLOATING_GRID_COLUMNS] = settings.floatingGridColumns
            prefs[PreferencesKeys.FLOATING_HEADER_TITLE] = settings.floatingHeaderTitle
            prefs[PreferencesKeys.FLOATING_SHOW_SUBTITLE] = settings.floatingShowSubtitle
            prefs[PreferencesKeys.FLOATING_SUBTITLE_TEXT] = settings.floatingSubtitleText
            prefs[PreferencesKeys.FLOATING_HEADER_LAYOUT] = settings.floatingHeaderLayout
            prefs[PreferencesKeys.FLOATING_CARD_PADDING] = settings.floatingCardPaddingDp
        }

        com.studio.shizutools.util.FloatingFastConfig.save(
            context,
            com.studio.shizutools.util.FloatingFastSnapshot(
                presetId = settings.floatingThemePreset,
                widthDp = settings.floatingWindowWidthDp,
                maxHeightDp = settings.floatingMaxHeightDp,
                iconTileDp = settings.floatingIconScaleDp,
                columns = settings.floatingGridColumns,
                opacity = settings.floatingBgOpacity,
                scrimDim = settings.floatingScrimDim,
                headerTitle = settings.floatingHeaderTitle,
                showSubtitle = settings.floatingShowSubtitle,
                subtitleText = settings.floatingSubtitleText,
                headerLayout = settings.floatingHeaderLayout,
                cardPaddingDp = settings.floatingCardPaddingDp,
                useDynamicColor = settings.floatingUseDynamicWallpaperColor,
                customBgColor = settings.floatingCustomBgColor
            )
        )
    }
}
