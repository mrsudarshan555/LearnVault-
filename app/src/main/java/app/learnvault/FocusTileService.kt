package app.learnvault

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import app.learnvault.data.FocusStore

/**
 * Quick Settings tile (like Mindful's): shows whether a Focus session runs, and a tap opens LearnVault on the Focus screen.
 * Same path as the Focus widget, so it uses the same action token.
 */
class FocusTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        refresh()
    }

    override fun onTileAdded() {
        super.onTileAdded()
        refresh()
    }

    private fun refresh() {
        val t = qsTile ?: return
        val on = try { FocusStore.running(applicationContext) } catch (e: Throwable) { false }
        t.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= 29) t.subtitle = if (on) "Focus is running" else "Start focus"
        t.updateTile()
    }

    private fun open(): Intent =
        Intent(this, NativeShellActivity::class.java).setAction(LvWidget.ACT_FOCUS)
            .putExtra(LvWidget.EXTRA_ACTION_TOKEN, Store(applicationContext).actionToken)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

    @Suppress("DEPRECATION")
    override fun onClick() {
        super.onClick()
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startActivityAndCollapse(PendingIntent.getActivity(this, 4431, open(), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            } else startActivityAndCollapse(open())
        } catch (e: Throwable) { RLog.add("focus tile: open failed") }
    }
}
