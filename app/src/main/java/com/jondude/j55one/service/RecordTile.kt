package com.jondude.j55one.service

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.jondude.j55one.MainActivity
import com.jondude.j55one.data.Exporter

/** A Quick Settings tile: one swipe down and a tap starts or stops a recording. */
class RecordTile : TileService() {

    companion object { const val EXTRA_TOGGLE = "toggle" }

    override fun onStartListening() {
        val st = Live.state.value
        qsTile?.apply {
            state = if (st.recording) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            label = if (st.recording) "Stop recording" else "J55 record"
            subtitle = if (st.recording) Exporter.clock(st.elapsedMs) else if (st.mode == LiveState.Mode.READY) "Ready" else null
            updateTile()
        }
    }

    // The PendingIntent form only exists from Android 14; older phones still need the Intent form.
    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        if (Live.state.value.mode != LiveState.Mode.IDLE) {
            // Already running in the foreground: it can take the order directly.
            startService(Intent(this, RecorderService::class.java).setAction(RecorderService.ACTION_TOGGLE))
            onStartListening()
            return
        }
        // Android only lets the mic start from the app itself, so open it briefly to start.
        val i = Intent(this, MainActivity::class.java).putExtra(EXTRA_TOGGLE, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 9, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(i)
        }
    }
}
