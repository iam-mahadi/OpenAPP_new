package com.studio.shizutools.shizuku

import android.content.ComponentName
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.DeadObjectException
import android.os.IBinder
import android.util.Log
import com.studio.shizutools.BuildConfig
import com.studio.shizutools.util.PackageValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku
import java.lang.reflect.Method
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Robust Shizuku / Shevery manager.
 * Binds persistent OpenAppShellService UserService over Binder IPC as the primary path
 * to minimize repeated shell process spawns, with cached Shizuku.newProcess fallback.
 * Fully compatible with Shevery, Sui, standard Shizuku, and all Android chipsets.
 */
object ShizukuManager {

    private const val TAG = "ShizukuManager"
    private const val REQUEST_CODE_SHIZUKU = 1001
    private const val COMMAND_TIMEOUT_MS = 8_000L

    private val _isServiceRunning = MutableStateFlow(false)
    val isServiceRunning: StateFlow<Boolean> = _isServiceRunning.asStateFlow()

    private val _hasPermission = MutableStateFlow(false)
    val hasPermission: StateFlow<Boolean> = _hasPermission.asStateFlow()

    private val _isPreV11Unsupported = MutableStateFlow(false)
    val isPreV11Unsupported: StateFlow<Boolean> = _isPreV11Unsupported.asStateFlow()

    private val toggleMutex = Mutex()

    @Volatile
    private var shellService: IOpenAppShellService? = null
    private val isBindingUserService = AtomicBoolean(false)

    private val userServiceArgs: Shizuku.UserServiceArgs by lazy {
        Shizuku.UserServiceArgs(
            ComponentName(BuildConfig.APPLICATION_ID, OpenAppShellService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("openapp_shell")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
    }

    private val userServiceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            isBindingUserService.set(false)
            if (service != null && service.pingBinder()) {
                shellService = IOpenAppShellService.Stub.asInterface(service)
                Log.d(TAG, "OpenAppShellService connected via Binder IPC")
            } else {
                shellService = null
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            isBindingUserService.set(false)
            shellService = null
            Log.d(TAG, "OpenAppShellService disconnected")
        }
    }

    private fun ensureUserServiceBound() {
        if (shellService?.asBinder()?.isBinderAlive == true) return
        if (!_isServiceRunning.value || !_hasPermission.value || _isPreV11Unsupported.value) return
        if (!isBindingUserService.compareAndSet(false, true)) return
        try {
            Shizuku.bindUserService(userServiceArgs, userServiceConnection)
        } catch (t: Throwable) {
            isBindingUserService.set(false)
            Log.w(TAG, "Unable to bind OpenAppShellService; falling back to Shizuku.newProcess", t)
        }
    }

    private fun resetUserService() {
        shellService = null
        isBindingUserService.set(false)
    }

    private val newProcessMethod: Method? by lazy {
        try {
            Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java
            ).apply {
                isAccessible = true
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to reflect Shizuku.newProcess", t)
            null
        }
    }

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        Log.d(TAG, "Shizuku / Shevery Binder received")
        checkStatus()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        Log.d(TAG, "Shizuku / Shevery Binder dead")
        _isServiceRunning.value = false
        _hasPermission.value = false
        _isPreV11Unsupported.value = false
        resetUserService()
    }

    private val permissionResultListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode == REQUEST_CODE_SHIZUKU) {
            val granted = grantResult == PackageManager.PERMISSION_GRANTED
            _hasPermission.value = granted
            Log.d(TAG, "Shizuku / Shevery permission result: $granted")
            if (granted) {
                ensureUserServiceBound()
            } else {
                resetUserService()
            }
        }
    }

    fun init() {
        try {
            Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
            Shizuku.addBinderDeadListener(binderDeadListener)
            Shizuku.addRequestPermissionResultListener(permissionResultListener)
            checkStatus()
        } catch (t: Throwable) {
            Log.e(TAG, "Error initializing Shizuku listeners", t)
        }
    }

    fun checkStatus(): Boolean {
        return try {
            val isPingOk = Shizuku.pingBinder()
            _isServiceRunning.value = isPingOk
            if (!isPingOk) {
                _hasPermission.value = false
                _isPreV11Unsupported.value = false
                return false
            }

            if (Shizuku.isPreV11()) {
                Log.w(TAG, "Shizuku server is pre-v11; unsupported by API v13 client.")
                _isPreV11Unsupported.value = true
                _hasPermission.value = false
                return false
            }

            _isPreV11Unsupported.value = false
            val hasPerm = try {
                Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
            } catch (t: Throwable) {
                false
            }
            _hasPermission.value = hasPerm
            if (hasPerm) {
                ensureUserServiceBound()
            } else {
                resetUserService()
            }
            hasPerm
        } catch (t: Throwable) {
            _isServiceRunning.value = false
            _hasPermission.value = false
            _isPreV11Unsupported.value = false
            resetUserService()
            false
        }
    }

    val isPermissionGrantedCache: Boolean
        get() = _hasPermission.value

    fun requestPermission() {
        try {
            if (!Shizuku.pingBinder()) {
                _isServiceRunning.value = false
                _isPreV11Unsupported.value = false
                return
            }
            if (Shizuku.isPreV11()) {
                Log.w(TAG, "Cannot request Shizuku permission: server is pre-v11 (unsupported).")
                _isPreV11Unsupported.value = true
                _hasPermission.value = false
                return
            }
            _isPreV11Unsupported.value = false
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
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to request Shizuku permission", t)
        }
    }

    /**
     * Executes a pre-tokenized command argument array directly via Shizuku.newProcess
     * without spawning an intermediate shell ("sh -c"), eliminating command-injection risk.
     */
    suspend fun executeAdbArgs(args: Array<String>): AdbResult = withContext(Dispatchers.IO) {
        val binderAlive = _isServiceRunning.value || try {
            Shizuku.pingBinder().also { alive ->
                _isServiceRunning.value = alive
            }
        } catch (t: Throwable) {
            _isServiceRunning.value = false
            false
        }

        if (!binderAlive) {
            return@withContext AdbResult(
                success = false,
                output = "",
                error = "Shizuku/Shevery service is not running. Please start the service."
            )
        }

        if (Shizuku.isPreV11()) {
            _isPreV11Unsupported.value = true
            _hasPermission.value = false
            return@withContext AdbResult(
                success = false,
                output = "",
                error = "Unsupported pre-v11 Shizuku version. Please update Shizuku/Shevery to v11+."
            )
        }
        _isPreV11Unsupported.value = false

        val permissionGranted = _hasPermission.value || try {
            (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED).also { granted ->
                _hasPermission.value = granted
            }
        } catch (t: Throwable) {
            _hasPermission.value = false
            false
        }

        if (!permissionGranted) {
            return@withContext AdbResult(
                success = false,
                output = "",
                error = "Permission not granted in Shizuku/Shevery."
            )
        }

        val method = newProcessMethod ?: return@withContext AdbResult(
            success = false,
            output = "",
            error = "Shizuku.newProcess method unavailable"
        )

        var process: Process? = null
        return@withContext try {
            val timedResult = withTimeoutOrNull(COMMAND_TIMEOUT_MS) {
                val proc = method.invoke(null, args, null, null) as Process
                process = proc

                // Read stdout and stderr concurrently to prevent pipe buffer deadlock
                val (output, errorOutput, exitCode) = coroutineScope {
                    val outDeferred = async(Dispatchers.IO) {
                        proc.inputStream.bufferedReader().use { it.readText() }
                    }
                    val errDeferred = async(Dispatchers.IO) {
                        proc.errorStream.bufferedReader().use { it.readText() }
                    }
                    val outText = outDeferred.await()
                    val errText = errDeferred.await()
                    val code = proc.waitFor()
                    Triple(outText, errText, code)
                }

                if (exitCode == 0) {
                    AdbResult(success = true, output = output.trim(), error = "")
                } else {
                    AdbResult(
                        success = false,
                        output = output.trim(),
                        error = errorOutput.trim().ifEmpty { "Exit code $exitCode" }
                    )
                }
            }
            timedResult ?: AdbResult(
                success = false,
                output = "",
                error = "Command timed out after ${COMMAND_TIMEOUT_MS / 1000}s"
            )
        } catch (e: Throwable) {
            Log.e(TAG, "Execution error for args: ${args.joinToString(" ")}", e)
            AdbResult(success = false, output = "", error = e.localizedMessage ?: "Unknown error")
        } finally {
            runCatching { process?.destroy() }
        }
    }

    suspend fun freezeApp(packageName: String): AdbResult = withContext(Dispatchers.IO) {
        if (!PackageValidator.isValidPackageName(packageName)) {
            return@withContext AdbResult(success = false, output = "", error = "Invalid package name")
        }
        if (PackageValidator.isCriticalPackage(packageName)) {
            return@withContext AdbResult(success = false, output = "", error = "Cannot freeze critical system package")
        }
        toggleMutex.withLock {
            val userServiceRes = tryUserService { service ->
                val code = service.setPackageEnabled(packageName, false)
                if (code == 0) {
                    AdbResult(success = true, output = "", error = "")
                } else {
                    AdbResult(success = false, output = "", error = "Exit code $code")
                }
            }
            if (userServiceRes != null && userServiceRes.success) {
                userServiceRes
            } else {
                executeAdbArgs(arrayOf("pm", "disable-user", "--user", "0", packageName))
            }
        }
    }

    suspend fun unfreezeApp(packageName: String): AdbResult = withContext(Dispatchers.IO) {
        if (!PackageValidator.isValidPackageName(packageName)) {
            return@withContext AdbResult(success = false, output = "", error = "Invalid package name")
        }
        toggleMutex.withLock {
            val userServiceRes = tryUserService { service ->
                val code = service.setPackageEnabled(packageName, true)
                if (code == 0) {
                    AdbResult(success = true, output = "", error = "")
                } else {
                    AdbResult(success = false, output = "", error = "Exit code $code")
                }
            }
            if (userServiceRes != null && userServiceRes.success) {
                userServiceRes
            } else {
                executeAdbArgs(arrayOf("pm", "enable", packageName))
            }
        }
    }

    suspend fun forceStopApp(packageName: String): AdbResult = withContext(Dispatchers.IO) {
        if (!PackageValidator.isValidPackageName(packageName)) {
            return@withContext AdbResult(success = false, output = "", error = "Invalid package name")
        }
        if (PackageValidator.isCriticalPackage(packageName)) {
            return@withContext AdbResult(success = false, output = "", error = "Cannot force-stop critical system package")
        }
        toggleMutex.withLock {
            val userServiceRes = tryUserService { service ->
                val code = service.forceStopPackage(packageName)
                if (code == 0) {
                    AdbResult(success = true, output = "", error = "")
                } else {
                    AdbResult(success = false, output = "", error = "Exit code $code")
                }
            }
            if (userServiceRes != null && userServiceRes.success) {
                userServiceRes
            } else {
                executeAdbArgs(arrayOf("am", "force-stop", packageName))
            }
        }
    }

    suspend fun readRecentsDump(): String = withContext(Dispatchers.IO) {
        tryUserService { service ->
            service.readRecentsDump() ?: ""
        } ?: executeAdbArgs(arrayOf("dumpsys", "activity", "recents")).output
    }

    private fun <T> tryUserService(block: (IOpenAppShellService) -> T): T? {
        ensureUserServiceBound()
        val service = shellService ?: return null
        if (!service.asBinder().isBinderAlive) {
            resetUserService()
            return null
        }
        return try {
            block(service)
        } catch (e: DeadObjectException) {
            Log.w(TAG, "OpenAppShellService binder died, clearing handle", e)
            resetUserService()
            null
        } catch (t: Throwable) {
            Log.w(TAG, "OpenAppShellService IPC call failed, falling back to newProcess", t)
            null
        }
    }
}

data class AdbResult(
    val success: Boolean,
    val output: String,
    val error: String
)
