package com.studio.shizutools.shizuku

import android.content.Context
import android.content.pm.PackageManager
import android.os.IBinder
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import java.io.BufferedReader
import java.io.InputStreamReader

object ShizukuManager {

    private const val REQUEST_CODE_SHIZUKU = 1001

    private val _isServiceRunning = MutableStateFlow(false)
    val isServiceRunning: StateFlow<Boolean> = _isServiceRunning.asStateFlow()

    private val _hasPermission = MutableStateFlow(false)
    val hasPermission: StateFlow<Boolean> = _hasPermission.asStateFlow()

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        Log.d("ShizukuManager", "Shizuku Binder received")
        checkStatus()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        Log.d("ShizukuManager", "Shizuku Binder dead")
        _isServiceRunning.value = false
        _hasPermission.value = false
    }

    private val permissionResultListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode == REQUEST_CODE_SHIZUKU) {
            val granted = grantResult == PackageManager.PERMISSION_GRANTED
            _hasPermission.value = granted
            Log.d("ShizukuManager", "Shizuku permission result: $granted")
        }
    }

    fun init() {
        try {
            Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
            Shizuku.addBinderDeadListener(binderDeadListener)
            Shizuku.addRequestPermissionResultListener(permissionResultListener)
            checkStatus()
        } catch (t: Throwable) {
            Log.e("ShizukuManager", "Error initializing Shizuku listeners", t)
        }
    }

    fun cleanup() {
        try {
            Shizuku.removeBinderReceivedListener(binderReceivedListener)
            Shizuku.removeBinderDeadListener(binderDeadListener)
            Shizuku.removeRequestPermissionResultListener(permissionResultListener)
        } catch (t: Throwable) {
            Log.e("ShizukuManager", "Error cleaning up Shizuku listeners", t)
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
            Log.e("ShizukuManager", "Failed to request Shizuku permission", t)
        }
    }

    /**
     * Executes ADB Shell command via Shizuku process safely offloaded to Dispatchers.IO
     */
    suspend fun executeAdbCommand(command: String): AdbResult = withContext(Dispatchers.IO) {
        if (!_isServiceRunning.value && !Shizuku.pingBinder()) {
            return@withContext AdbResult(
                success = false,
                output = "",
                error = "Shizuku service is not running. Please start Shizuku service."
            )
        }

        if (!_hasPermission.value && Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            return@withContext AdbResult(
                success = false,
                output = "",
                error = "Shizuku permission not granted."
            )
        }

        return@withContext try {
            // Execute command using Shizuku newProcess via reflection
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
            Log.e("ShizukuManager", "Execution error for command: $command", e)
            AdbResult(success = false, output = "", error = e.localizedMessage ?: "Unknown error")
        }
    }

    suspend fun freezeApp(packageName: String): AdbResult {
        val command = "pm disable-user --user 0 $packageName"
        return executeAdbCommand(command)
    }

    suspend fun unfreezeApp(packageName: String): AdbResult {
        val command = "pm enable $packageName"
        return executeAdbCommand(command)
    }
}

data class AdbResult(
    val success: Boolean,
    val output: String,
    val error: String
)
