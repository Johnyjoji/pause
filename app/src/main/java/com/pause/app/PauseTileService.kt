package com.pause.app

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/**
 * A Quick Settings tile (swipe down, tap "Pause") to switch the guard off before you pay.
 *
 * Google Pay and some banking apps refuse to run while a sideloaded app has Accessibility switched on.
 * Pause only needs that switch on while you are scrolling, so: tap the tile before paying, and tap it
 * again afterwards. Android does not let an app switch an Accessibility service on by itself, so the
 * second tap opens the Accessibility screen where you switch Pause back on.
 */
class PauseTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        paint(PauseService.instance != null)
    }

    override fun onClick() {
        super.onClick()
        val s = PauseService.instance
        if (s != null) {
            s.disableSelf()
            paint(false)
            // The service needs a moment to shut down; look again after that.
            Handler(Looper.getMainLooper()).postDelayed({ paint(PauseService.instance != null) }, 800)
        } else {
            openAccessibilitySettings()
        }
    }

    private fun paint(on: Boolean) {
        val t = qsTile ?: return
        t.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        t.label = "Pause"
        if (Build.VERSION.SDK_INT >= 29) {
            t.subtitle = if (on) "On · tap to switch off" else "Off · tap to switch on"
        }
        t.updateTile()
    }

    @Suppress("DEPRECATION")
    private fun openAccessibilitySettings() {
        val i = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_IMMUTABLE))
        } else {
            startActivityAndCollapse(i)
        }
    }
}
