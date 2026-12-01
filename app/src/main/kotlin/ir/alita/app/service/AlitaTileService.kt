package ir.alita.app.service

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import ir.alita.app.MainActivity

/** Quick Settings tile «آلیتا»: on/off. Turning on goes through the activity (mic while-in-use rule). */
class AlitaTileService : TileService() {
    override fun onStartListening() = refresh()

    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        if (AssistantService.isRunning.value) {
            startService(Intent(this, AssistantService::class.java).setAction(AssistantService.ACTION_STOP))
        } else {
            val intent = Intent(this, MainActivity::class.java).setAction(MainActivity.ACTION_START_LISTENING).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (Build.VERSION.SDK_INT >= 34) {
                startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE))
            } else {
                @Suppress("DEPRECATION")
                startActivityAndCollapse(intent)
            }
        }
        refresh()
    }

    private fun refresh() {
        qsTile?.apply {
            state = if (AssistantService.isRunning.value) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            label = "آلیتا"
            if (Build.VERSION.SDK_INT >= 29) subtitle = if (AssistantService.isRunning.value) "گوش‌به‌زنگ" else "خاموش"
            updateTile()
        }
    }
}
