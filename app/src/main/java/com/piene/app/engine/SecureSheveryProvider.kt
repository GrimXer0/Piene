package com.piene.app.engine

import android.os.Binder
import android.os.Bundle
import android.os.Process
import com.hamondev.shevery.api.SheveryProvider

/**
 * Hardened subclass of [SheveryProvider] that enforces caller UID and package checks
 * to prevent local apps from hijacking (`sendBinder`) or reading (`getBinder`) Piene's
 * privileged Shevery binder handle.
 */
class SecureSheveryProvider : SheveryProvider() {

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val callingUid = Binder.getCallingUid()
        val myUid = Process.myUid()

        when (method) {
            "getBinder", "requestBinder" -> {
                if (callingUid != myUid) {
                    throw SecurityException("Unauthorized caller for $method: uid=$callingUid")
                }
            }
            "sendBinder" -> {
                if (!isAuthorizedBinderSender(callingUid, myUid)) {
                    throw SecurityException("Unauthorized caller for sendBinder: uid=$callingUid")
                }
            }
            else -> {
                if (!isAuthorizedBinderSender(callingUid, myUid)) {
                    throw SecurityException("Unauthorized SheveryProvider caller for $method: uid=$callingUid")
                }
            }
        }
        return super.call(method, arg, extras)
    }

    private fun isAuthorizedBinderSender(callingUid: Int, myUid: Int): Boolean {
        if (callingUid == myUid ||
            callingUid == ROOT_UID ||
            callingUid == SHELL_UID ||
            callingUid == Process.SYSTEM_UID
        ) {
            return true
        }
        val pm = context?.packageManager ?: return false
        val packages = runCatching { pm.getPackagesForUid(callingUid) }.getOrNull() ?: return false
        return SHEVERY_PACKAGE in packages
    }

    companion object {
        private const val SHEVERY_PACKAGE = "com.hamondev.shevery"
        private const val ROOT_UID = 0
        private const val SHELL_UID = 2000
    }
}
