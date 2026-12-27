package com.studio.shizutools.util

import android.app.ActivityManager
import android.content.ComponentCallbacks2
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.collection.LruCache

/**
 * Two-tier RAM icon cache:
 * - pinnedIconCache: small fixed-capacity cache (up to 24 pinned apps ≈ 864 KB) preserved across background trims.
 * - allAppsCache: larger dynamic cache trimmed on TRIM_MEMORY_UI_HIDDEN / evicted on TRIM_MEMORY_BACKGROUND.
 */
object AppIconCache {
    private const val MAX_PINNED_ICONS = 24

    @Volatile
    private var allAppsCache: LruCache<String, Bitmap>? = null

    @Volatile
    private var pinnedIconCache: LruCache<String, Bitmap>? = null

    @Synchronized
    fun init(context: Context) {
        if (allAppsCache != null && pinnedIconCache != null) return

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val isLowRam = am?.isLowRamDevice == true
        val maxKb = (Runtime.getRuntime().maxMemory() / 1024).toInt()
        val divisor = if (isLowRam) 16 else 10
        val cacheKb = (maxKb / divisor).coerceIn(2048, 16 * 1024)

        if (allAppsCache == null) {
            allAppsCache = object : LruCache<String, Bitmap>(cacheKb) {
                override fun sizeOf(key: String, value: Bitmap): Int {
                    return (value.byteCount / 1024).coerceAtLeast(1)
                }
            }
        }
        if (pinnedIconCache == null) {
            pinnedIconCache = LruCache<String, Bitmap>(MAX_PINNED_ICONS)
        }
    }

    fun get(packageName: String): Bitmap? {
        val pinnedHit = pinnedIconCache?.get(packageName)
        if (pinnedHit != null && !pinnedHit.isRecycled) return pinnedHit
        val generalHit = allAppsCache?.get(packageName)
        return if (generalHit != null && !generalHit.isRecycled) generalHit else null
    }

    fun put(packageName: String, bitmap: Bitmap?, isPinned: Boolean = false) {
        if (bitmap == null || bitmap.isRecycled) return
        if (isPinned) {
            pinnedIconCache?.put(packageName, bitmap)
        } else {
            // Keep pinned tier fresh if this package is already pinned
            if (pinnedIconCache?.get(packageName) != null) {
                pinnedIconCache?.put(packageName, bitmap)
            }
            allAppsCache?.put(packageName, bitmap)
        }
    }

    fun promoteToPinned(packageName: String) {
        val bmp = allAppsCache?.get(packageName)
        if (bmp != null && !bmp.isRecycled) {
            pinnedIconCache?.put(packageName, bmp)
        }
    }

    fun evictPinned(packageName: String) {
        pinnedIconCache?.remove(packageName)
    }

    fun onTrimMemory(level: Int) {
        val general = allAppsCache ?: return
        when {
            // Android 14-17 caps background trim at TRIM_MEMORY_BACKGROUND (40);
            // evict general list icons while keeping pinnedIconCache intact for instant floating folder launch.
            level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND -> general.evictAll()
            level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> general.trimToSize(general.size() / 2)
        }
    }

    fun onLowMemory() {
        allAppsCache?.evictAll()
        pinnedIconCache?.evictAll()
    }

    fun drawableToBitmap(drawable: Drawable, targetSizePx: Int = 96): Bitmap? {
        return try {
            val target = targetSizePx.coerceAtLeast(1)
            if (drawable is BitmapDrawable && drawable.bitmap != null && !drawable.bitmap.isRecycled) {
                val bmp = drawable.bitmap
                if (bmp.width == target && bmp.height == target) {
                    return bmp
                }
            }
            val intrinsicW = drawable.intrinsicWidth.takeIf { it > 0 } ?: target
            val intrinsicH = drawable.intrinsicHeight.takeIf { it > 0 } ?: target
            val scale = minOf(target.toFloat() / intrinsicW, target.toFloat() / intrinsicH)
            val scaledW = (intrinsicW * scale).toInt().coerceIn(1, target)
            val scaledH = (intrinsicH * scale).toInt().coerceIn(1, target)
            val left = (target - scaledW) / 2
            val top = (target - scaledH) / 2

            val bitmap = Bitmap.createBitmap(target, target, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawable.setBounds(left, top, left + scaledW, top + scaledH)
            drawable.draw(canvas)
            bitmap
        } catch (_: Throwable) {
            null
        }
    }
}
