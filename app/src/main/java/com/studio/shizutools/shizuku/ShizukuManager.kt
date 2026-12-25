package com.studio.shizutools.shizuku

import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import java.io.BufferedReader
import java.io.InputStreamReader

/**
 * Robust Shizuku / Shevery manager.
 * Uses reflection-based ADB shell execution (Shizuku.newProcess) as the primary engine.
 * Fully compatible with Shevery, Sui, standard Shizuku, and all Android chipsets.
 */
object ShizukuManager {

    private const val TAG = "ShizukuManager"
    private const val REQUEST_CODE_SHIZUKU = 1001

    private val _isServiceRunning = MutableStateFlow(false)
    val isServiceRunning: StateFlow<Boolean> = _isServiceRunning.asStateFlow()

    private val _hasPermission = MutableStateFlow(false)
    val hasPermission: StateFlow<Boolean> = _hasPermission.asStateFlow()

    private var appContext: Context? = null

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        Log.d(TAG, "Shizuku / Shevery Binder received")
        checkStatus()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        Log.d(TAG, "Shizuku / Shevery Binder dead")
        _isServiceRunning.value = false
        _hasPermission.value = false
    }

    private val permissionResultListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode == REQUEST_CODE_SHIZUKU) {
            val granted = grantResult == PackageManager.PERMISSION_GRANTED
            _hasPermission.value = granted
            Log.d(TAG, "Shizuku / Shevery permission result: $granted")
        }
    }

    fun init(context: Context? = null) {
        if (context != null) {
            appContext = context.applicationContext
        }
        try {
            Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
            Shizuku.addBinderDeadListener(binderDeadListener)
            Shizuku.addRequestPermissionResultListener(permissionResultListener)
            checkStatus()
        } catch (t: Throwable) {
            Log.e(TAG, "Error initializing Shizuku listeners", t)
        }
    }

    fun cleanup() {
        try {
            Shizuku.removeBinderReceivedListener(binderReceivedListener)
            Shizuku.removeBinderDeadListener(binderDeadListener)
            Shizuku.removeRequestPermissionResultListener(permissionResultListener)
        } catch (t: Throwable) {
            Log.e(TAG, "Error cleaning up Shizuku listeners", t)
        }
    }

    fun checkStatus(): Boolean {
        return try {
            val isPingOk = Shizuku.pingBinder()
            _isServiceRunning.value = isPingOk
            if (isPingOk) {
                val hasPerm = try {
                    Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
                } catch (t: Throwable) {
                    false
                }
                _hasPermission.value = hasPerm
                hasPerm
            } else {
                _hasPermission.value = false
                false
            }
        } catch (t: Throwable) {
            _isServiceRunning.value = false
            _hasPermission.value = false
            false
        }
    }

    val isPermissionGrantedCache: Boolean
        get() = _hasPermission.value

    fun requestPermission() {
        try {
            if (Shizuku.pingBinder()) {
                if (_hasPermission.value) {
                    return
                }
                val isGranted = try {
                    Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
                } catch (t: Throwable) {
                    false
                }
                if (!isGranted) {
                    Shizuku.requestPermission(REQUEST_CODE_SHIZUKU)
                } else {
                    _hasPermission.value = true
                }
            } else {
                _isServiceRunning.value = false
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to request Shizuku permission", t)
        }
    }

    /**
     * Executes ADB Shell command via Shizuku process safely offloaded to Dispatchers.IO.
     * Fully compatible with Shevery, Sui, Shizuku, and custom ROMs without multi-process binder dependencies.
     */
    suspend fun executeAdbCommand(command: String): AdbResult = withContext(Dispatchers.IO) {
        if (!_isServiceRunning.value && !Shizuku.pingBinder()) {
            return@withContext AdbResult(
                success = false,
                output = "",
                error = "Shizuku/Shevery service is not running. Please start the service."
            )
        }

        if (!_hasPermission.value && Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            return@withContext AdbResult(
                success = false,
                output = "",
                error = "Permission not granted in Shizuku/Shevery."
            )
        }

        return@withContext try {
            val newProcessMethod = Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java
            )
            newProcessMethod.isAccessible = true
            val process = newProcessMethod.invoke(null, arrayOf("sh", "-c", command), null, null) as Process
            val reader = BufferedReader(InputStreamReader(process.inputStream))
            val errorReader = BufferedReader(InputStreamReader(process.errorStream))

            val output = StringBuilder()
            val errorOutput = StringBuilder()

            var line: String?
            while (reader.readLine().also { line = it } != null) {
                output.append(line).append("\n")
            }
            while (errorReader.readLine().also { line = it } != null) {
                errorOutput.append(line).append("\n")
            }

            val exitCode = process.waitFor()
            reader.close()
            errorReader.close()

            if (exitCode == 0) {
                AdbResult(success = true, output = output.toString().trim(), error = "")
            } else {
                AdbResult(
                    success = false,
                    output = output.toString().trim(),
                    error = errorOutput.toString().trim().ifEmpty { "Exit code $exitCode" }
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Execution error for command: $command", e)
            AdbResult(success = false, output = "", error = e.localizedMessage ?: "Unknown error")
        }
    }

    suspend fun freezeApp(packageName: String): AdbResult = withContext(Dispatchers.IO) {
        val command = "pm disable-user --user 0 $packageName"
        executeAdbCommand(command)
    }

    suspend fun unfreezeApp(packageName: String): AdbResult = withContext(Dispatchers.IO) {
        val command = "pm enable $packageName"
        executeAdbCommand(command)
    }

    suspend fun forceStopApp(packageName: String): AdbResult = withContext(Dispatchers.IO) {
        val command = "am force-stop $packageName"
        executeAdbCommand(command)
    }

    suspend fun readRecentsDump(): String = withContext(Dispatchers.IO) {
        val res = executeAdbCommand("dumpsys activity recents")
        res.output
    }
}

data class AdbResult(
    val success: Boolean,
    val output: String,
    val error: String
)
