package com.piene.app.extension

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Bundle

/**
 * Primary synchronous Binder IPC endpoint for Smart Extension API v1
 * (`content://com.grimxer0.piene.smart.extension`).
 *
 * Security:
 * - Verifies BOTH kernel-supplied `callingPackage == "com.grimxer0.smart"` AND Smart's pinned
 *   SHA-256 signing certificate digest via [PieneSmartBridge.verifySmartCaller].
 */
class PieneSmartExtensionProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val ctx = context?.applicationContext
            ?: return Bundle().apply {
                putBoolean("ok", false)
                putString("message", "Piene extension context unavailable")
            }

        if (!PieneSmartBridge.verifySmartCaller(ctx, callingPackage)) {
            throw SecurityException("Unauthorized Smart extension caller: $callingPackage")
        }

        return when (method) {
            "ping" -> Bundle().apply {
                putBoolean("ok", true)
                putString("message", "pong")
            }

            "execute" -> {
                val actionId = arg?.takeIf { it.isNotBlank() }
                    ?: extras?.getString("action_id").orEmpty()
                val paramsJson = extras?.getString("params_json").orEmpty()
                val res = PieneSmartActionDispatcher.dispatch(ctx, actionId, paramsJson)
                Bundle().apply {
                    putBoolean("ok", res.ok)
                    putString("message", res.message)
                    if (!res.diagnostics.isNullOrBlank()) {
                        putString("diagnostics", res.diagnostics)
                    }
                    if (!res.variables.isEmpty) {
                        putBundle("variables", res.variables)
                    }
                    if (res.options != null) {
                        putStringArrayList("options", res.options)
                    }
                }
            }

            else -> Bundle().apply {
                putBoolean("ok", false)
                putString("message", "Unsupported method: $method")
            }
        }
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? = null

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
}
