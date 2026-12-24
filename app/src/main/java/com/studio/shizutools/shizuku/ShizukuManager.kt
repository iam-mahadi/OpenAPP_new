package com.studio.shizutools.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import android.util.Log
import com.studio.shizutools.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import java.io.BufferedReader
import java.io.InputStreamReader

object ShizukuManager {

    private const val TAG = "ShizukuManager"
    private const val REQUEST_CODE_SHIZUKU = 1001

    private val _isServiceRunning = MutableStateFlow(false)
    val isServiceRunning: StateFlow<Boolean> = _isServiceRunning.asStateFlow()

    private val _hasPermission = MutableStateFlow(false)
    val hasPermission: StateFlow<Boolean> = _hasPermission.asStateFlow()

    private var appContext: Context? = null
    private var shellService: IOpenAppShellService? = null
    private var isBindingService = false

    private val userServiceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            Log.d(TAG, "OpenAppShellService connected via AIDL")
            shellService = IOpenAppShellService.Stub.asInterface(service)
            isBindingService = false
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            Log.d(TAG, "OpenAppShellService disconnected")
            shellService = null
            isBindingService = false
        }
    }

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        Log.d(TAG, "Shizuku Binder received")
        checkStatus()
        tryBindUserService()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        Log.d(TAG, "Shizuku Binder dead")
        _isServiceRunning.value = false
        _hasPermission.value = false
        shellService = null
        isBindingService = false
    }

    private val permissionResultListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode == REQUEST_CODE_SHIZUKU) {
            val granted = grantResult == PackageManager.PERMISSION_GRANTED
            _hasPermission.value = granted
            Log.d(TAG, "Shizuku permission result: $granted")
            if (granted) {
                tryBindUserService()
            }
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
            tryBindUserService()
        } catch (t: Throwable) {
            Log.e(TAG, "Error initializing Shizuku listeners", t)
        }
    }

    /**
     * Tries to bind privileged UserService for 0-latency execution.
     * If UserService cannot bind (e.g. MediaTek chipset issue or ROM constraint),
     * operations automatically fall back to reflection commands.
     */
    fun tryBindUserService() {
        val context = appContext ?: return
        if (shellService != null || isBindingService) return
        if (!_isServiceRunning.value || !_hasPermission.value) return

        try {
            isBindingService = true
            val args = Shizuku.UserServiceArgs(
                ComponentName(context.packageName, OpenAppShellService::class.java.name)
            )
                .daemon(false)
                .processNameSuffix("shell_service")
                .debuggable(BuildConfig.DEBUG)
                .version(1)

            Shizuku.bindUserService(args, userServiceConnection)
            Log.d(TAG, "Requested bindUserService for OpenAppShellService")
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to bind UserService, will use reflection fallback", t)
            isBindingService = false
        }
    }

    fun cleanup() {
        try {
            if (shellService != null) {
                try {
                    val context = appContext
                    if (context != null) {
                        val args = Shizuku.UserServiceArgs(
                            ComponentName(context.packageName, OpenAppShellService::class.java.name)
                        )
                        Shizuku.unbindUserService(args, userServiceConnection, true)
                    }
                } catch (t: Throwable) {
                    Log.w(TAG, "Error unbinding user service", t)
                }
                shellService = null
            }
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
                if (hasPerm) {
                    tryBindUserService()
                }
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
                    tryBindUserService()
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
                    tryBindUserService()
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
     * Serves as reliable fallback if AIDL UserService is unavailable.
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
        val service = shellService
        if (service != null) {
            try {
                val exitCode = service.setPackageEnabled(packageName, false)
                if (exitCode == 0) {
                    return@withContext AdbResult(success = true, output = "Package disabled via AIDL", error = "")
                }
            } catch (t: Throwable) {
                Log.w(TAG, "AIDL freezeApp failed, falling back to reflection", t)
            }
        }
        val command = "pm disable-user --user 0 $packageName"
        executeAdbCommand(command)
    }

    suspend fun unfreezeApp(packageName: String): AdbResult = withContext(Dispatchers.IO) {
        val service = shellService
        if (service != null) {
            try {
                val exitCode = service.setPackageEnabled(packageName, true)
                if (exitCode == 0) {
                    return@withContext AdbResult(success = true, output = "Package enabled via AIDL", error = "")
                }
            } catch (t: Throwable) {
                Log.w(TAG, "AIDL unfreezeApp failed, falling back to reflection", t)
            }
        }
        val command = "pm enable $packageName"
        executeAdbCommand(command)
    }

    suspend fun forceStopApp(packageName: String): AdbResult = withContext(Dispatchers.IO) {
        val service = shellService
        if (service != null) {
            try {
                val exitCode = service.forceStopPackage(packageName)
                if (exitCode == 0) {
                    return@withContext AdbResult(success = true, output = "Package force-stopped via AIDL", error = "")
                }
            } catch (t: Throwable) {
                Log.w(TAG, "AIDL forceStopPackage failed, falling back to reflection", t)
            }
        }
        val command = "am force-stop $packageName"
        executeAdbCommand(command)
    }

    suspend fun readRecentsDump(): String = withContext(Dispatchers.IO) {
        val service = shellService
        if (service != null) {
            try {
                val dump = service.readRecentsDump()
                if (dump.isNotBlank()) {
                    return@withContext dump
                }
            } catch (t: Throwable) {
                Log.w(TAG, "AIDL readRecentsDump failed, falling back to reflection", t)
            }
        }
        val res = executeAdbCommand("dumpsys activity recents")
        res.output
    }
}

data class AdbResult(
    val success: Boolean,
    val output: String,
    val error: String
)
