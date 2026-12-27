package com.studio.shizutools.shizuku

import android.os.Process
import android.util.Log
import com.studio.shizutools.util.PackageValidator
import kotlin.system.exitProcess

/**
 * Privileged UserService executing inside Shizuku's root/shell daemon process.
 * Provides high-speed IPC without the latency of forking a new shell process for each operation.
 */
class OpenAppShellService : IOpenAppShellService.Stub() {

    override fun destroy() {
        Log.d(TAG, "OpenAppShellService destroy called")
        val uid = Process.myUid()
        if (uid == 0 || uid == 2000) {
            exitProcess(0)
        }
    }

    override fun setPackageEnabled(packageName: String, enabled: Boolean): Int {
        if (!PackageValidator.isValidPackageName(packageName)) {
            Log.w(TAG, "Rejected invalid package name in setPackageEnabled")
            return -1
        }
        if (!enabled && PackageValidator.isCriticalPackage(packageName)) {
            Log.w(TAG, "Blocked freezing critical system package: $packageName")
            return -1
        }
        val args = if (enabled) {
            arrayOf("pm", "enable", packageName)
        } else {
            arrayOf("pm", "disable-user", "--user", "0", packageName)
        }
        return executeArgs(args)
    }

    override fun forceStopPackage(packageName: String): Int {
        if (!PackageValidator.isValidPackageName(packageName) || PackageValidator.isCriticalPackage(packageName)) {
            Log.w(TAG, "Rejected forceStopPackage for invalid or critical package")
            return -1
        }
        return executeArgs(arrayOf("am", "force-stop", packageName))
    }

    override fun readRecentsDump(): String {
        var process: java.lang.Process? = null
        return try {
            process = Runtime.getRuntime().exec(arrayOf("dumpsys", "activity", "recents"))
            val proc = process
            val errThread = Thread {
                runCatching { proc.errorStream.bufferedReader().use { it.readText() } }
            }.apply { start() }
            val output = proc.inputStream.bufferedReader().use { it.readText() }
            errThread.join(2_000L)
            proc.waitFor()
            output
        } catch (t: Throwable) {
            Log.e(TAG, "Error reading recents dump", t)
            ""
        } finally {
            runCatching { process?.destroy() }
        }
    }

    private fun executeArgs(args: Array<String>): Int {
        var process: java.lang.Process? = null
        return try {
            process = Runtime.getRuntime().exec(args)
            val proc = process
            val errThread = Thread {
                runCatching { proc.errorStream.bufferedReader().use { it.readText() } }
            }.apply { start() }
            proc.inputStream.bufferedReader().use { it.readText() }
            errThread.join(2_000L)
            proc.waitFor()
        } catch (t: Throwable) {
            Log.e(TAG, "Error executing command: ${args.joinToString(" ")}", t)
            -1
        } finally {
            runCatching { process?.destroy() }
        }
    }

    companion object {
        private const val TAG = "OpenAppShellService"
    }
}
