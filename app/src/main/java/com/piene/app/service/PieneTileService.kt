package com.piene.app.service

import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.piene.app.PieneApplication
import com.piene.app.R

class PieneTileService : TileService() {

    companion object {
        fun requestUpdate(context: Context) {
            runCatching {
                requestListeningState(context, ComponentName(context, PieneTileService::class.java))
            }
        }
    }

    override fun onStartListening() {
        super.onStartListening()
        syncTileState()
    }

    override fun onClick() {
        super.onClick()
        val repo = PieneApplication.get(this).repository
        val cfg = repo.config.value
        val currentlyActive = cfg.enabled && !cfg.paused
        if (currentlyActive) {
            repo.update { it.copy(paused = true) }
            PieneOverlayService.syncWithConfig(this, repo.config.value)
            syncTileState()
        } else {
            val enableAction = Runnable {
                repo.update { it.copy(enabled = true, paused = false) }
                PieneOverlayService.syncWithConfig(this, repo.config.value)
                syncTileState()
            }
            if (isLocked) {
                unlockAndRun(enableAction)
            } else {
                enableAction.run()
            }
        }
    }

    private fun syncTileState() {
        val tile = qsTile ?: return
        val cfg = PieneApplication.get(this).repository.config.value
        val active = cfg.enabled && !cfg.paused && PieneAccessibilityService.isRunning()
        tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.app_name)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when {
                !PieneAccessibilityService.isRunning() -> "Service off"
                active -> "On"
                else -> "Off"
            }
        }
        tile.icon = Icon.createWithResource(this, R.drawable.ic_tile_piene)
        tile.updateTile()
    }
}
