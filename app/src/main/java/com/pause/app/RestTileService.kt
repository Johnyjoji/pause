package com.pause.app

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/**
 * A Quick Settings tile (swipe down, tap "Rest Pause"): Pause leaves your guarded apps alone for an hour,
 * for example while Instagram is in a floating window. Tap it again to turn Pause back on.
 */
class RestTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        paint()
    }

    override fun onClick() {
        super.onClick()
        if (Prefs.resting(this)) {
            Prefs.setRestUntil(this, 0L)
        } else {
            Prefs.setRestUntil(this, System.currentTimeMillis() + 60 * 60_000L)
        }
        paint()
    }

    private fun paint() {
        val t = qsTile ?: return
        val resting = Prefs.resting(this)
        t.state = if (resting) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        t.label = "Rest Pause"
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            t.subtitle = if (resting) "Resting · tap to end" else "Tap to rest 1 hour"
        }
        t.updateTile()
    }
}
