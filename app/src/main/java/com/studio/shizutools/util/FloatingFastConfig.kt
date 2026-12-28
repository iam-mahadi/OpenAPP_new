package com.studio.shizutools.util

import android.content.Context
import android.content.SharedPreferences

data class FloatingFastSnapshot(
    val presetId: String = "DYNAMIC_MONET",
    val widthDp: Int = 340,
    val maxHeightDp: Int = 390,
    val iconTileDp: Int = 54,
    val columns: Int = 3,
    val opacity: Float = 0.72f,
    val scrimDim: Float = 0.28f,
    val headerTitle: String = "Pinned Apps",
    val showSubtitle: Boolean = false,
    val subtitleText: String = "Auto-freezes after launch",
    val headerLayout: String = "STANDARD",
    val cardPaddingDp: Int = 16,
    val useDynamicColor: Boolean = true,
    val customBgColor: Long = 0xFFF1F5F9,
    val themeMode: String = "SYSTEM",
    val optimizationProfile: String = "BALANCED",
    val freezeHistoryEnabled: Boolean = true
)

/**
 * Synchronous frame-0 configuration cache for floating window dimensions and styling.
 * Eliminates size jump and color flash on floating window launch.
 */
object FloatingFastConfig {
    private const val PREFS = "floating_fast_config"

    @Volatile
    private var cached: FloatingFastSnapshot? = null

    fun warmUp(context: Context) {
        if (cached != null) return
        val p = context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        cached = read(p)
    }

    fun get(context: Context): FloatingFastSnapshot {
        cached?.let { return it }
        warmUp(context)
        return cached ?: FloatingFastSnapshot()
    }

    fun save(context: Context, snap: FloatingFastSnapshot) {
        cached = snap
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString("preset", snap.presetId)
            .putInt("w", snap.widthDp)
            .putInt("h", snap.maxHeightDp)
            .putInt("icon", snap.iconTileDp)
            .putInt("col", snap.columns)
            .putFloat("op", snap.opacity)
            .putFloat("scrim", snap.scrimDim)
            .putString("title", snap.headerTitle)
            .putBoolean("showSub", snap.showSubtitle)
            .putString("sub", snap.subtitleText)
            .putString("layout", snap.headerLayout)
            .putInt("pad", snap.cardPaddingDp)
            .putBoolean("dyn", snap.useDynamicColor)
            .putLong("bg", snap.customBgColor)
            .putString("themeMode", snap.themeMode)
            .putString("optProfile", snap.optimizationProfile)
            .putBoolean("hist", snap.freezeHistoryEnabled)
            .apply()
    }

    private fun read(p: SharedPreferences) = FloatingFastSnapshot(
        presetId = p.getString("preset", "DYNAMIC_MONET") ?: "DYNAMIC_MONET",
        widthDp = p.getInt("w", 340).coerceIn(280, 420),
        maxHeightDp = p.getInt("h", 390).coerceIn(260, 600),
        iconTileDp = p.getInt("icon", 54).coerceIn(44, 64),
        columns = p.getInt("col", 3).coerceIn(3, 4),
        opacity = p.getFloat("op", 0.72f).coerceIn(0.20f, 1.0f),
        scrimDim = p.getFloat("scrim", 0.28f).coerceIn(0.0f, 0.65f),
        headerTitle = p.getString("title", "Pinned Apps") ?: "Pinned Apps",
        showSubtitle = p.getBoolean("showSub", false),
        subtitleText = p.getString("sub", "Auto-freezes after launch") ?: "Auto-freezes after launch",
        headerLayout = p.getString("layout", "STANDARD") ?: "STANDARD",
        cardPaddingDp = p.getInt("pad", 16).coerceIn(10, 24),
        useDynamicColor = p.getBoolean("dyn", true),
        customBgColor = p.getLong("bg", 0xFFF1F5F9),
        themeMode = p.getString("themeMode", "SYSTEM") ?: "SYSTEM",
        optimizationProfile = p.getString("optProfile", "BALANCED") ?: "BALANCED",
        freezeHistoryEnabled = p.getBoolean("hist", true)
    )
}
