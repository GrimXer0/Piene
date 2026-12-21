package com.piene.app.engine

import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.hamondev.shevery.api.SheveryApiConstants
import com.hamondev.shevery.api.SheveryPrivilege
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

data class SheveryStatus(
    val managerInstalled: Boolean = false,
    val binderConnected: Boolean = false,
    val permissionGranted: Boolean = false,
    val hasShellExec: Boolean = false,
    val serverUid: Int = -1
) {
    val isReady: Boolean get() = binderConnected && permissionGranted
}

object SheveryBridge {
    private const val TAG = "PieneShevery"
    private const val REQ_CODE_SHEVERY = 4091
    private const val SHEVERY_PACKAGE = "com.hamondev.shevery"

    private val _status = MutableStateFlow(SheveryStatus())
    val status: StateFlow<SheveryStatus> = _status.asStateFlow()

    @Volatile
    private var initialized = false

    private val binderReceivedListener = SheveryPrivilege.OnBinderReceivedListener {
        refreshStatusInternal(appContext)
    }

    private val binderDeadListener = SheveryPrivilege.OnBinderDeadListener {
        refreshStatusInternal(appContext)
    }

    private val mainHandler = Handler(Looper.getMainLooper())

    private val permissionResultListener =
        SheveryPrivilege.OnPermissionResultListener { requestCode, grantResult ->
            Log.d(TAG, "Shevery permission result (code=$requestCode): $grantResult")
            refreshStatusInternal(appContext)
            mainHandler.postDelayed({ refreshStatusInternal(appContext) }, 250L)
        }

    @Volatile
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
        if (!initialized) {
            initialized = true
            runCatching {
                SheveryPrivilege.addBinderReceivedListenerSticky(binderReceivedListener)
                SheveryPrivilege.addBinderDeadListener(binderDeadListener)
                SheveryPrivilege.addPermissionResultListener(permissionResultListener)
            }.onFailure {
                Log.w(TAG, "Failed registering Shevery listeners", it)
            }
        }
        connectFast(context)
    }

    fun connectFast(context: Context): Boolean {
        appContext = context.applicationContext
        val connected = runCatching {
            SheveryPrivilege.connectFast(context.applicationContext)
        }.getOrElse {
            Log.w(TAG, "connectFast failed", it)
            false
        }
        refreshStatusInternal(context.applicationContext)
        return connected
    }

    fun refreshStatus(context: Context) {
        appContext = context.applicationContext
        refreshStatusInternal(context.applicationContext)
    }

    private fun refreshStatusInternal(context: Context?) {
        val installed = context?.let { isPackageInstalled(it, SHEVERY_PACKAGE) } ?: false
        val ping = runCatching { SheveryPrivilege.pingBinder() }.getOrDefault(false)
        val granted = ping && runCatching { SheveryPrivilege.isGranted() }.getOrDefault(false)
        val shellCap = granted && runCatching {
            SheveryPrivilege.hasCapability(SheveryApiConstants.CAP_SHELL_EXEC)
        }.getOrDefault(true)
        val uid = if (ping) runCatching { SheveryPrivilege.getUid() }.getOrDefault(-1) else -1

        _status.value = SheveryStatus(
            managerInstalled = installed,
            binderConnected = ping,
            permissionGranted = granted,
            hasShellExec = shellCap,
            serverUid = uid
        )
    }

    fun requestPermission(context: Context): Boolean {
        connectFast(context)
        if (!SheveryPrivilege.pingBinder()) {
            return false
        }
        if (SheveryPrivilege.isGranted()) {
            refreshStatusInternal(context)
            return true
        }
        return runCatching {
            SheveryPrivilege.requestPermission(REQ_CODE_SHEVERY)
            true
        }.getOrElse {
            Log.w(TAG, "requestPermission failed", it)
            false
        }
    }

    suspend fun execFast(context: Context, vararg command: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (!SheveryPrivilege.pingBinder()) {
                    SheveryPrivilege.connectFast(context.applicationContext)
                }
                check(SheveryPrivilege.pingBinder()) {
                    "Shevery service is not running"
                }
                check(SheveryPrivilege.isGranted()) {
                    "Shevery permission not granted"
                }
                val result = SheveryPrivilege.execFast(command.toList().toTypedArray())
                if (result.timedOut) {
                    error("Shevery command timed out")
                }
                if (result.exitCode != 0) {
                    val err = result.errorText.ifBlank { "Exit code ${result.exitCode}" }
                    error(err)
                }
                result.outputText
            }
        }

    suspend fun sendKeyEvent(context: Context, keyCode: Int): Result<String> {
        return execFast(context, "input", "keyevent", keyCode.toString())
    }

    private val PACKAGE_NAME_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+$")
    private val PROTECTED_FORCE_STOP_PACKAGES = setOf(
        "android",
        "com.android.systemui",
        "com.android.phone",
        "com.android.providers.telephony",
        "com.android.settings",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        SHEVERY_PACKAGE
    )

    suspend fun forceStopPackage(context: Context, packageName: String): Result<String> {
        if (!PACKAGE_NAME_REGEX.matches(packageName)) {
            return Result.failure(IllegalArgumentException("Invalid package name"))
        }
        if (packageName == context.packageName || packageName in PROTECTED_FORCE_STOP_PACKAGES) {
            return Result.failure(SecurityException("Refusing to force-stop protected package"))
        }
        return execFast(context, "am", "force-stop", packageName)
    }

    suspend fun clearRecentApps(context: Context): Result<String> {
        // Kill background processes and remove non-home recent tasks
        val script =
            "am kill-all; " +
                "for tid in \$(cmd activity stack list 2>/dev/null | grep -oE 'taskId=[0-9]+' | cut -d= -f2); do " +
                "am task remove \$tid 2>/dev/null || true; " +
                "done"
        return execFast(context, "sh", "-c", script)
    }

    suspend fun toggleAutoRotate(context: Context): Result<String> {
        val script =
            "cur=\$(settings get system accelerometer_rotation); " +
                "if [ \"\$cur\" = \"1\" ]; then settings put system accelerometer_rotation 0; else settings put system accelerometer_rotation 1; fi"
        return execFast(context, "sh", "-c", script)
    }

    suspend fun setBrightnessViaShell(context: Context, brightness0To255: Int): Result<String> {
        val clamped = brightness0To255.coerceIn(1, 255)
        return execFast(
            context,
            "settings",
            "put",
            "system",
            "screen_brightness",
            clamped.toString()
        )
    }

    private fun isPackageInstalled(context: Context, pkg: String): Boolean {
        return runCatching {
            context.packageManager.getPackageInfo(pkg, 0)
            true
        }.getOrDefault(false)
    }
}
