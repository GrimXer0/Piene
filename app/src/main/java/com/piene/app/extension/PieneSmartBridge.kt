package com.piene.app.extension

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import com.piene.app.BuildConfig
import com.piene.app.model.PieSliceItem
import com.piene.app.model.SliceKind
import com.piene.app.model.SliderKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * Authenticated bidirectional bridge between Piene (`com.grimxer0.piene`) and Smart (`com.grimxer0.smart`).
 *
 * Security:
 * - Verifies BOTH package name (`com.grimxer0.smart`) AND Smart's pinned SHA-256 signing certificate
 *   before trusting inbound IPC calls or dispatching outbound trigger/state updates.
 * - Zero overhead / zero IPC when Smart is not installed.
 */
object PieneSmartBridge {
    const val SMART_HOST_PACKAGE = "com.grimxer0.smart"
    private const val SMART_BRIDGE_AUTHORITY = "$SMART_HOST_PACKAGE.extension.bridge"
    private val SMART_BRIDGE_URI: Uri = Uri.parse("content://$SMART_BRIDGE_AUTHORITY")

    // Pinned SHA-256 signing certificate digest of Smart (`smart-release.jks`)
    private const val SMART_RELEASE_SIGNER_SHA256 =
        "a9224831747136975c2a4e5a55eec613295e6069698f96e4f9a86b2001b2f999"

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // Live active/toggled visual state for custom Smart Trigger slices (keyed by normalized triggerId and label)
    private val activeTriggerStates = ConcurrentHashMap<String, Boolean>()

    @Volatile
    private var lastSyncedActive: Boolean? = null
    @Volatile
    private var lastSyncedPaused: Boolean? = null

    fun isSmartInstalled(context: Context): Boolean {
        return isVerifiedSmartInstalled(context)
    }

    fun verifySmartCaller(context: Context, callingPackage: String?): Boolean {
        if (callingPackage != SMART_HOST_PACKAGE) return false
        return isVerifiedSmartInstalled(context)
    }

    private fun isVerifiedSmartInstalled(context: Context): Boolean {
        val pm = context.packageManager
        val pkgInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(
                    SMART_HOST_PACKAGE,
                    PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(SMART_HOST_PACKAGE, PackageManager.GET_SIGNING_CERTIFICATES)
            }
        }.getOrNull() ?: return false

        val signingInfo = pkgInfo.signingInfo ?: return false
        val signers = if (signingInfo.hasMultipleSigners()) {
            signingInfo.apkContentsSigners
        } else {
            signingInfo.signingCertificateHistory
        } ?: return false

        val md = MessageDigest.getInstance("SHA-256")
        val digests = signers.map { sig ->
            md.digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
        }
        if (digests.any { it.equals(SMART_RELEASE_SIGNER_SHA256, ignoreCase = true) }) {
            return true
        }
        // Allow debug-signed Smart ONLY when Piene itself is a debug build
        if (BuildConfig.DEBUG) {
            return pm.checkSignatures(context.packageName, SMART_HOST_PACKAGE) == PackageManager.SIGNATURE_MATCH
        }
        return false
    }

    fun isTriggerActive(triggerId: String?, label: String?): Boolean {
        val idKey = triggerId?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        if (idKey != null && activeTriggerStates[idKey] == true) return true
        val labelKey = label?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        return labelKey != null && activeTriggerStates[labelKey] == true
    }

    fun setTriggerState(triggerId: String?, label: String?, mode: String): Boolean {
        val idKey = triggerId?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        val labelKey = label?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        val current = isTriggerActive(triggerId, label)
        val next = when (mode.trim().lowercase()) {
            "on", "true", "1" -> true
            "off", "false", "0" -> false
            "toggle" -> !current
            else -> current
        }
        if (idKey != null) activeTriggerStates[idKey] = next
        if (labelKey != null) activeTriggerStates[labelKey] = next
        return next
    }

    fun emitCustomTrigger(context: Context, label: String, triggerId: String) {
        val appCtx = context.applicationContext
        ioScope.launch {
            if (!isVerifiedSmartInstalled(appCtx)) return@launch
            val payload = JSONObject().apply {
                put("trigger_name", label)
                put("trigger_id", triggerId)
            }
            val vars = Bundle().apply {
                putString("piene_last_trigger", label)
                putString("piene_last_trigger_id", triggerId)
                putString("piene_last_slice", label)
                putString("piene_last_slice_kind", "Smart trigger")
                putString("piene_last_action", triggerId)
            }
            callBridge(appCtx, "emit_trigger", "custom_trigger", Bundle().apply {
                putString("payload_json", payload.toString())
                putBundle("variables", vars)
            })
        }
    }

    fun emitPieOpened(context: Context, isRightEdge: Boolean) {
        val appCtx = context.applicationContext
        val side = if (isRightEdge) "Right" else "Left"
        ioScope.launch {
            if (!isVerifiedSmartInstalled(appCtx)) return@launch
            val vars = Bundle().apply {
                putString("piene_last_side", side)
                putString("piene_pie_open", "true")
            }
            callBridge(appCtx, "update_state", "pie_open", Bundle().apply {
                putBoolean("active", true)
                putBundle("variables", vars)
            })
            val payload = JSONObject().apply { put("side", side) }
            callBridge(appCtx, "emit_trigger", "pie_opened", Bundle().apply {
                putString("payload_json", payload.toString())
                putBundle("variables", vars)
            })
        }
    }

    fun emitPieClosed(context: Context) {
        val appCtx = context.applicationContext
        ioScope.launch {
            if (!isVerifiedSmartInstalled(appCtx)) return@launch
            val vars = Bundle().apply {
                putString("piene_pie_open", "false")
            }
            callBridge(appCtx, "update_state", "pie_open", Bundle().apply {
                putBoolean("active", false)
                putBundle("variables", vars)
            })
            callBridge(appCtx, "emit_trigger", "pie_closed", Bundle().apply {
                putBundle("variables", vars)
            })
        }
    }

    fun emitSliceSelected(context: Context, slice: PieSliceItem) {
        if (slice.kind == SliceKind.SMART_TRIGGER) {
            // Handled via emitCustomTrigger (which also updates piene_last_slice vars)
            return
        }
        val appCtx = context.applicationContext
        val kindLabel = when (slice.kind) {
            SliceKind.ACTION -> "Action"
            SliceKind.APP -> "App"
            SliceKind.SHORTCUT -> "Shortcut"
            SliceKind.RING -> "Ring"
            SliceKind.MODULE -> "Module"
            SliceKind.SMART_TRIGGER -> "Smart trigger"
        }
        val actionId = slice.action?.name ?: slice.appPackage ?: slice.id
        ioScope.launch {
            if (!isVerifiedSmartInstalled(appCtx)) return@launch
            val payload = JSONObject().apply {
                put("slice_label", slice.label)
                put("slice_kind", kindLabel)
                put("action_id", actionId)
            }
            val vars = Bundle().apply {
                putString("piene_last_slice", slice.label)
                putString("piene_last_slice_kind", kindLabel)
                putString("piene_last_action", actionId)
            }
            callBridge(appCtx, "emit_trigger", "slice_selected", Bundle().apply {
                putString("payload_json", payload.toString())
                putBundle("variables", vars)
            })
        }
    }

    fun emitSliderChanged(context: Context, kind: SliderKind, fraction: Float) {
        if (kind == SliderKind.OFF) return
        val appCtx = context.applicationContext
        val pct = (fraction.coerceIn(0f, 1f) * 100f).toInt().toString()
        ioScope.launch {
            if (!isVerifiedSmartInstalled(appCtx)) return@launch
            val payload = JSONObject().apply {
                put("slider_kind", kind.label)
                put("value", pct)
            }
            val vars = Bundle().apply {
                putString("piene_last_slider", kind.label)
                putString("piene_last_slider_value", pct)
            }
            callBridge(appCtx, "emit_trigger", "slider_changed", Bundle().apply {
                putString("payload_json", payload.toString())
                putBundle("variables", vars)
            })
        }
    }

    fun syncActiveState(
        context: Context,
        active: Boolean,
        paused: Boolean,
        handlesCount: Int,
        outerRingName: String
    ) {
        val statusChanged = lastSyncedActive != active || lastSyncedPaused != paused
        if (!statusChanged) return
        lastSyncedActive = active
        lastSyncedPaused = paused

        val appCtx = context.applicationContext
        ioScope.launch {
            if (!isVerifiedSmartInstalled(appCtx)) return@launch
            val vars = Bundle().apply {
                putString("piene_active", active.toString())
                putString("piene_paused", paused.toString())
                putString("piene_handles_count", handlesCount.toString())
                putString("piene_outer_ring", outerRingName)
            }
            callBridge(appCtx, "update_state", "piene_active", Bundle().apply {
                putBoolean("active", active)
                putBundle("variables", vars)
            })
            val statusStr = if (active) "Active" else "Paused"
            val payload = JSONObject().apply { put("status", statusStr) }
            callBridge(appCtx, "emit_trigger", "status_changed", Bundle().apply {
                putString("payload_json", payload.toString())
                putBundle("variables", vars)
            })
        }
    }

    private fun callBridge(context: Context, method: String, arg: String?, extras: Bundle?) {
        runCatching {
            context.contentResolver.call(SMART_BRIDGE_URI, method, arg, extras)
        }
    }
}
