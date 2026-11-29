package tech.exentis.seal

import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/** Quick Settings tile: tap to pause the seal for 15 minutes, tap again to resume. */
class PauseTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        update()
    }

    override fun onClick() {
        super.onClick()
        if (Prefs.isPaused(this)) Prefs.resume(this) else Prefs.pause(this, 15)
        update()
    }

    private fun update() {
        val tile = qsTile ?: return
        val paused = Prefs.isPaused(this)
        tile.state = if (paused) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE
        tile.label = getString(if (paused) R.string.tile_paused else R.string.tile_label)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val mins = ((Prefs.pauseRemainingMs(this) + 59_999L) / 60_000L).toInt()
            tile.subtitle = if (paused) getString(R.string.tile_sub_paused, mins)
            else getString(R.string.tile_sub_active)
        }
        tile.updateTile()
    }
}
