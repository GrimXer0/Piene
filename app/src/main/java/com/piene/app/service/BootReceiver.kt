package com.piene.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.piene.app.PieneApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            val pendingResult = goAsync()
            val app = PieneApplication.get(context)
            CoroutineScope(Dispatchers.Main).launch {
                try {
                    val cfg = app.repository.loadInitial()
                    if (cfg.enabled && !cfg.paused) {
                        PieneOverlayService.syncWithConfig(context, cfg)
                    }
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }
}
