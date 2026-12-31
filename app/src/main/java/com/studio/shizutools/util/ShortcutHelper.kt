package com.studio.shizutools.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.studio.shizutools.R

object ShortcutHelper {

    const val ACTION_TEMP_LAUNCH = "com.studio.shizutools.ACTION_TEMP_LAUNCH"
    const val LEGACY_ACTION_TEMP_LAUNCH = "moe.shizutools.action.LAUNCH_TEMP"
    const val ACTION_OPEN_FOLDER = "com.studio.shizutools.ACTION_OPEN_FOLDER"
    const val EXTRA_PACKAGE_NAME = "extra_package_name"
    const val EXTRA_TIMEOUT_MINUTES = "extra_timeout_minutes"

    fun createHomeShortcut(
        context: Context,
        packageName: String,
        appName: String,
        timeoutMinutes: Int = 5
    ): Boolean {
        if (!PackageValidator.isValidPackageName(packageName) || PackageValidator.isCriticalPackage(packageName)) {
            return false
        }
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
            return false
        }

        val launchIntent = Intent(context, ShortcutLauncherActivity::class.java).apply {
            action = ACTION_TEMP_LAUNCH
            putExtra(EXTRA_PACKAGE_NAME, packageName)
            putExtra(EXTRA_TIMEOUT_MINUTES, timeoutMinutes)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

        val resolvedIcon: Drawable? = run {
            try {
                context.packageManager.getApplicationIcon(packageName)
            } catch (e: Exception) {
                null
            }
        } ?: AppIconCache.get(packageName)?.let { BitmapDrawable(context.resources, it) }

        val iconCompat = if (resolvedIcon != null) {
            drawableToIconCompat(resolvedIcon)
        } else {
            IconCompat.createWithResource(context, android.R.drawable.sym_def_app_icon)
        }

        val shortcutInfo = ShortcutInfoCompat.Builder(context, "shortcut_temp_$packageName")
            .setShortLabel(appName)
            .setLongLabel("Temporary Launch $appName")
            .setIcon(iconCompat)
            .setIntent(launchIntent)
            .build()

        return ShortcutManagerCompat.requestPinShortcut(context, shortcutInfo, null)
    }

    fun createPinnedFolderShortcut(context: Context): Boolean {
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
            return false
        }

        val launchIntent = Intent(context, PinnedFolderActivity::class.java).apply {
            action = ACTION_OPEN_FOLDER
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

        val appIconCompat = IconCompat.createWithResource(context, R.mipmap.ic_launcher)
        val appTitle = context.getString(R.string.app_name)

        val shortcutInfo = ShortcutInfoCompat.Builder(context, "shortcut_pinned_folder_openapp_v11")
            .setShortLabel(appTitle)
            .setLongLabel(appTitle)
            .setIcon(appIconCompat)
            .setIntent(launchIntent)
            .build()

        return ShortcutManagerCompat.requestPinShortcut(context, shortcutInfo, null)
    }

    /**
     * Converts an app icon Drawable into an unzoomed, aspect-ratio-preserving (fitCenter) IconCompat.
     * Uses createWithBitmap instead of createWithAdaptiveBitmap so the Android system launcher
     * does not crop the outer 25% or distort non-square icons.
     */
    internal fun drawableToIconCompat(drawable: Drawable): IconCompat {
        val targetSize = 192
        val bitmap = Bitmap.createBitmap(targetSize, targetSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val intrinsicW = drawable.intrinsicWidth
        val intrinsicH = drawable.intrinsicHeight
        if (intrinsicW > 0 && intrinsicH > 0) {
            val scale = minOf(
                targetSize.toFloat() / intrinsicW.toFloat(),
                targetSize.toFloat() / intrinsicH.toFloat()
            )
            val drawW = (intrinsicW * scale).toInt().coerceAtLeast(1)
            val drawH = (intrinsicH * scale).toInt().coerceAtLeast(1)
            val left = (targetSize - drawW) / 2
            val top = (targetSize - drawH) / 2
            drawable.setBounds(left, top, left + drawW, top + drawH)
        } else {
            drawable.setBounds(0, 0, targetSize, targetSize)
        }
        drawable.draw(canvas)

        return IconCompat.createWithBitmap(bitmap)
    }
}
