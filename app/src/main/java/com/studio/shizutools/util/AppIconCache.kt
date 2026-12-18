package com.studio.shizutools.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.collection.LruCache

object AppIconCache {
    private val maxMemory = (Runtime.getRuntime().maxMemory() / 1024).toInt()
    private val cacheSize = (maxMemory / 8).coerceAtLeast(2048)

    private val lruCache = object : LruCache<String, Bitmap>(cacheSize) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return value.byteCount / 1024
        }
    }

    fun get(packageName: String): Bitmap? = lruCache.get(packageName)

    fun put(packageName: String, bitmap: Bitmap) {
        if (!bitmap.isRecycled && lruCache.get(packageName) == null) {
            lruCache.put(packageName, bitmap)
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
