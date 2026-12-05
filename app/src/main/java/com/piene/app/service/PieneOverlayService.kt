package com.piene.app.service

import android.content.Context
import com.piene.app.model.PieneConfig
import kotlinx.coroutines.flow.StateFlow

/**
 * Facade delegating overlay lifecycle to [PieneAccessibilityService],
 * which draws directly via TYPE_ACCESSIBILITY_OVERLAY without requiring
 * SYSTEM_ALERT_WINDOW or a foreground service notification.
 */
object PieneOverlayService {
    val activeHandlesCount: StateFlow<Int>
        get() = PieneAccessibilityService.activeHandlesCount

    val isRunning: Boolean
        get() = PieneAccessibilityService.isRunning()

    fun syncWithConfig(context: Context, config: PieneConfig) {
        PieneAccessibilityService.syncWithConfig(config)
        PieneTileService.requestUpdate(context)
    }
}
