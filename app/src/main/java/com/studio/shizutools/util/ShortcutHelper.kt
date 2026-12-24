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
    const val ACTION_OPEN_FOLDER = "com.studio.shizutools.ACTION_OPEN_FOLDER"
    const val EXTRA_PACKAGE_NAME = "extra_package_name"
    const val EXTRA_TIMEOUT_MINUTES = "extra_timeout_minutes"

    fun createHomeShortcut(
        context: Context,
        packageName: String,
        appName: String,
        appIcon: Drawable? = null,
        timeoutMinutes: Int = 5
    ): Boolean {
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
            return false
        }

        val launchIntent = Intent(context, ShortcutLauncherActivity::class.java).apply {
            action = "moe.shizutools.action.LAUNCH_TEMP"
            putExtra(EXTRA_PACKAGE_NAME, packageName)
            putExtra(EXTRA_TIMEOUT_MINUTES, timeoutMinutes)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

        val resolvedIcon: Drawable? = appIcon ?: run {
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

        val shortcutInfo = ShortcutInfoCompat.Builder(context, "shortcut_pinned_folder_openapp_v9")
            .setShortLabel(appTitle)
            .setLongLabel(appTitle)
            .setIcon(appIconCompat)
            .setIntent(launchIntent)
            .build()

        return ShortcutManagerCompat.requestPinShortcut(context, shortcutInfo, null)
    }

    /**
     * Converts an app icon Drawable into an unzoomed, perfectly proportioned IconCompat.
     * Uses createWithBitmap instead of createWithAdaptiveBitmap so the Android system launcher
     * does not crop the outer 25% or aggressively zoom into the icon.
     */
    private fun drawableToIconCompat(drawable: Drawable): IconCompat {
        val size = 256
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, size, size)
        drawable.draw(canvas)

        return IconCompat.createWithBitmap(bitmap)
    }
}
