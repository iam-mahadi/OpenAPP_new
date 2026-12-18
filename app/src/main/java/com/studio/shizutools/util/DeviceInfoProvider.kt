package com.studio.shizutools.util

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import java.util.Locale

data class DeviceInfo(
    val modelName: String,
    val androidVersion: String,
    val totalRamGb: Float,
    val availRamGb: Float,
    val ramDisplayString: String
)

object DeviceInfoProvider {

    fun getDeviceInfo(context: Context): DeviceInfo {
        val manufacturer = Build.MANUFACTURER.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }
        val model = Build.MODEL
        val fullModelName = if (model.lowercase().startsWith(manufacturer.lowercase())) {
            model
        } else {
            "$manufacturer $model"
        }

        val androidVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"

        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memoryInfo = ActivityManager.MemoryInfo()
        val (totalRamGb, availRamGb, usedRamGb, ramDisplayString) = if (activityManager != null) {
            activityManager.getMemoryInfo(memoryInfo)
            val total = memoryInfo.totalMem / (1024f * 1024f * 1024f)
            val avail = memoryInfo.availMem / (1024f * 1024f * 1024f)
            val used = (total - avail).coerceAtLeast(0f)
            val str = String.format(Locale.getDefault(), "%.1f GB / %.1f GB", used, total)
            Quadruple(total, avail, used, str)
        } else {
            Quadruple(4.0f, 2.0f, 2.0f, "2.0 GB / 4.0 GB")
        }

        return DeviceInfo(
            modelName = fullModelName,
            androidVersion = androidVersion,
            totalRamGb = totalRamGb,
            availRamGb = availRamGb,
            ramDisplayString = ramDisplayString
        )
    }
}

private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
