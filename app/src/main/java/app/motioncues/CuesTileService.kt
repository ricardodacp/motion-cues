package app.motioncues

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/** The Control Center button: opens the On / Off / Automatic chooser. */
class CuesTileService : TileService() {
    override fun onStartListening() {
        Cues.load(this)
        val mode = Cues.state.value.mode
        qsTile?.apply {
            state = if (mode == Mode.OFF) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE
            subtitle = getString(mode.label)
            updateTile()
        }
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        val intent = Intent(this, ModeDialogActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 2, intent, PendingIntent.FLAG_IMMUTABLE))
        } else {
            @Suppress("DEPRECATION") startActivityAndCollapse(intent)
        }
    }
}
