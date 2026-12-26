package com.studio.shizutools.util

import android.app.ActivityManager
import android.content.ComponentCallbacks2
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.collection.LruCache

object AppIconCache {
    @Volatile
    private var lruCache: LruCache<String, Bitmap>? = null

    fun init(context: Context) {
        if (lruCache != null) return
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val isLowRam = am?.isLowRamDevice == true
        val maxKb = (Runtime.getRuntime().maxMemory() / 1024).toInt()
        val divisor = if (isLowRam) 16 else 10
        val cacheKb = (maxKb / divisor).coerceIn(2048, 16 * 1024)

        lruCache = object : LruCache<String, Bitmap>(cacheKb) {
            override fun sizeOf(key: String, value: Bitmap): Int {
                return value.byteCount / 1024
            }
        }
    }

    fun get(packageName: String): Bitmap? = lruCache?.get(packageName)

    fun put(packageName: String, bitmap: Bitmap) {
        if (!bitmap.isRecycled) {
            lruCache?.put(packageName, bitmap)
        }
    }

    fun onTrimMemory(level: Int) {
        val cache = lruCache ?: return
        when {
            level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND -> cache.evictAll()
            level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> cache.trimToSize(cache.size() / 2)
        }
    }

    fun drawableToBitmap(drawable: Drawable, targetSizePx: Int = 96): Bitmap {
        return try {
            if (drawable is BitmapDrawable && drawable.bitmap != null && !drawable.bitmap.isRecycled) {
                val bmp = drawable.bitmap
                if (bmp.width == targetSizePx && bmp.height == targetSizePx) {
                    return bmp
                }
            }
            val size = targetSizePx.coerceAtLeast(1)
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, size, size)
            drawable.draw(canvas)
            bitmap
        } catch (e: Exception) {
            Bitmap.createBitmap(targetSizePx, targetSizePx, Bitmap.Config.ARGB_8888)
        }
    }
}
