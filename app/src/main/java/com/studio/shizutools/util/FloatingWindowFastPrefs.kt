package com.studio.shizutools.util

import android.content.Context
import kotlin.math.min

/**
 * Synchronous SharedPreferences reader for instant (<1ms) window sizing calculation.
 * Ensures PinnedFolderActivity locks exact window dimensions before setContent,
 * eliminating the visual "size-jump" or height bouncing on launch.
 */
object FloatingWindowFastPrefs {

    private const val PREFS_NAME = "floating_window_fast_prefs"
    private const val KEY_HEIGHT_FRACTION = "height_fraction"

    fun getTargetDimensions(context: Context): Pair<Int, Int> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val heightFraction = prefs.getFloat(KEY_HEIGHT_FRACTION, 0.58f).coerceIn(0.35f, 0.85f)
        val metrics = context.resources.displayMetrics

        val targetWidth = min(
            (metrics.widthPixels * 0.92f).toInt(),
            (440 * metrics.density).toInt()
        )
        val targetHeight = (metrics.heightPixels * heightFraction).toInt()
        return Pair(targetWidth, targetHeight)
    }

    fun saveHeightFraction(context: Context, fraction: Float) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putFloat(KEY_HEIGHT_FRACTION, fraction.coerceIn(0.35f, 0.85f)).apply()
    }
}
