package com.piene.app.extension

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Manifest discovery anchor for Smart Extension API v1 (`smart.extension.manifest` meta-data).
 *
 * Execution is strictly served through the signature-verified [PieneSmartExtensionProvider]
 * Binder IPC endpoint (avoiding replayable broadcast tokens).
 */
class PieneSmartExtensionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        // Intentionally no-op: execution happens exclusively via PieneSmartExtensionProvider.
    }
}
