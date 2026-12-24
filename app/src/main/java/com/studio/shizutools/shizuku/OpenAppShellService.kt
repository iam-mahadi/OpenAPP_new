package com.studio.shizutools.shizuku

import android.util.Log
import java.io.BufferedReader
import java.io.InputStreamReader
import kotlin.system.exitProcess

/**
 * Privileged UserService executing inside Shizuku's root/shell daemon process.
 * Provides high-speed IPC without the latency of forking a new shell process for each operation.
 */
class OpenAppShellService : IOpenAppShellService.Stub() {

    override fun destroy() {
        Log.d(TAG, "OpenAppShellService destroying process")
        exitProcess(0)
    }

    override fun setPackageEnabled(packageName: String, enabled: Boolean): Int {
        val cmd = if (enabled) {
            "pm enable $packageName"
        } else {
            "pm disable-user --user 0 $packageName"
        }
        return executeCommand(cmd)
    }

    override fun forceStopPackage(packageName: String): Int {
        return executeCommand("am force-stop $packageName")
    }

    override fun readRecentsDump(): String {
        return try {
            val process = Runtime.getRuntime().exec(arrayOf("sh", "-c", "dumpsys activity recents"))
            val reader = BufferedReader(InputStreamReader(process.inputStream))
            val sb = StringBuilder()
            var line: String?
            while (reader.readLine().also { line = it } != null) {
                sb.append(line).append('\n')
            }
            process.waitFor()
            reader.close()
            sb.toString()
        } catch (t: Throwable) {
            Log.e(TAG, "Error reading recents dump", t)
            ""
        }
    }

    private fun executeCommand(command: String): Int {
        return try {
            val process = Runtime.getRuntime().exec(arrayOf("sh", "-c", command))
            val exitCode = process.waitFor()
            exitCode
        } catch (t: Throwable) {
            Log.e(TAG, "Error executing command: $command", t)
            -1
        }
    }

    companion object {
        private const val TAG = "OpenAppShellService"
    }
}
