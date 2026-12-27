package com.studio.shizutools.ui.components

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.studio.shizutools.util.AppIconCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Retrieves an app icon Bitmap with zero main-thread Binder IPC:
 * - Returns cached RAM Bitmap immediately on frame 0 when present in AppIconCache.
 * - On cache miss, loads, scales, and caches on Dispatchers.IO via produceState.
 */
@Composable
fun rememberAppIconBitmap(
    packageName: String,
    isPinned: Boolean = false
): Bitmap? {
    val context = LocalContext.current
    val cached = remember(packageName) { AppIconCache.get(packageName) }
    val iconBitmap by produceState<Bitmap?>(
        initialValue = cached,
        key1 = packageName,
        key2 = isPinned
    ) {
        val currentCached = AppIconCache.get(packageName)
        if (currentCached != null) {
            if (isPinned) {
                AppIconCache.promoteToPinned(packageName)
            }
            value = currentCached
        } else {
            value = null
            value = withContext(Dispatchers.IO) {
                AppIconCache.get(packageName)?.also {
                    if (isPinned) AppIconCache.promoteToPinned(packageName)
                } ?: try {
                    val drawable = context.packageManager.getApplicationIcon(packageName)
                    val bmp = AppIconCache.drawableToBitmap(drawable)
                    AppIconCache.put(packageName, bmp, isPinned = isPinned)
                    bmp
                } catch (_: Exception) {
                    null
                }
            }
        }
    }
    return cached ?: iconBitmap
}
