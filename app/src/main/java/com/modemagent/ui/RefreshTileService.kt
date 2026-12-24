package com.modemagent.ui

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.modemagent.core.AgentLog
import com.modemagent.core.AgentService
import com.modemagent.core.AgentState

/** Quick Settings tile (API 24+): tap to queue a manual refresh. */
class RefreshTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        updateTile()
    }

    private fun updateTile() {
        try {
            val tile = qsTile ?: return
            tile.label = "Pulihkan"
            tile.state = if (AgentState.serviceRunning) Tile.STATE_INACTIVE else Tile.STATE_UNAVAILABLE
            tile.updateTile()
        } catch (_: Throwable) {
        }
    }

    override fun onClick() {
        super.onClick()
        try {
            AgentLog.init(this)
            AgentLog.i("TILE", "quick settings tile -> refresh")
            AgentService.start(this, AgentService.ACTION_REFRESH)
            val tile = qsTile
            if (tile != null) {
                tile.state = Tile.STATE_ACTIVE
                tile.updateTile()
            }
        } catch (_: Throwable) {
        }
    }
}
