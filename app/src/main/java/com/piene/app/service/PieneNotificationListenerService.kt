package com.piene.app.service

import android.content.ComponentName
import android.content.Context
import android.service.notification.NotificationListenerService
import androidx.core.app.NotificationManagerCompat

/**
 * Lightweight NotificationListenerService that enables MediaSessionManager.getActiveSessions()
 * for the Now Playing radial module (MPRIS-like playback controls, custom actions like Like/Heart,
 * album cover artwork, and live wavy seek bar) and the Media seek slider.
 */
class PieneNotificationListenerService : NotificationListenerService() {
    companion object {
        @Volatile
        var isConnected: Boolean = false
            private set

        fun componentName(context: Context): ComponentName =
            ComponentName(context.applicationContext, PieneNotificationListenerService::class.java)

        fun isEnabled(context: Context): Boolean =
            isConnected || NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        isConnected = true
    }

    override fun onListenerDisconnected() {
        isConnected = false
        super.onListenerDisconnected()
    }
}
