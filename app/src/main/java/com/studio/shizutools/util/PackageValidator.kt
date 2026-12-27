package com.studio.shizutools.util

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

/**
 * Centralized package-name validator and critical-package freeze guard.
 * Prevents shell command injection and accidental freezing of core system or self packages.
 */
object PackageValidator {

    val PKG_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+$")

    private val CRITICAL_PACKAGES = setOf(
        "android",
        "com.android.systemui",
        "com.android.settings",
        "com.android.shell",
        "com.android.providers.settings",
        "com.google.android.gms",
        "com.google.android.gsf",
        "com.google.android.packageinstaller",
        "com.android.packageinstaller",
        "com.android.phone",
        "com.android.dialer",
        "com.android.launcher",
        "com.android.launcher3",
        "com.google.android.apps.nexuslauncher",
        "moe.shizuku.privileged.api",
        "rikka.shizuku.privileged.api",
        "com.studio.shizutools",
        "com.studio.openapp"
    )

    fun isValidPackageName(packageName: String?): Boolean {
        if (packageName.isNullOrBlank()) return false
        return PKG_REGEX.matches(packageName)
    }

    fun isCriticalPackage(packageName: String?): Boolean {
        if (packageName.isNullOrBlank()) return true
        return packageName in CRITICAL_PACKAGES ||
            packageName.startsWith("com.android.systemui")
    }

    fun isValidInstalledPackage(context: Context, packageName: String?): Boolean {
        if (!isValidPackageName(packageName)) return false
        val pkg = packageName!!
        return try {
            val pm = context.packageManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(
                    pkg,
                    PackageManager.PackageInfoFlags.of(PackageManager.MATCH_DISABLED_COMPONENTS.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(pkg, PackageManager.MATCH_DISABLED_COMPONENTS)
            }
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        } catch (_: Exception) {
            false
        }
    }
}
