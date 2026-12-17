package com.jondude.j55one.service

import android.Manifest
import android.app.PendingIntent
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.jondude.j55one.J55App
import com.jondude.j55one.MainActivity
import com.jondude.j55one.R
import com.jondude.j55one.data.Prefs

/**
 * When the J55 connects, offers to get ready. Android won't let an app open the mic from the background,
 * so one tap on this notification (which opens J55 One for a moment) arms the earbuds.
 */
class EarbudsReceiver : BroadcastReceiver() {

    companion object {
        const val PROMPT_ID = 56
        const val EXTRA_READY = "ready"

        fun matches(name: String?, filter: String): Boolean =
            !name.isNullOrBlank() && filter.isNotBlank() && name.contains(filter.trim(), ignoreCase = true)
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        Prefs.init(ctx)
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) return
        val device = androidx.core.content.IntentCompat.getParcelableExtra(intent, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java) ?: return
        val name = runCatching { device.name }.getOrNull()
        if (!matches(name, Prefs.earbudName)) return
        val nm = NotificationManagerCompat.from(ctx)
        when (intent.action) {
            BluetoothDevice.ACTION_ACL_CONNECTED -> {
                if (!Prefs.readyWhenConnected || Live.state.value.mode != LiveState.Mode.IDLE) return
                if (!nm.areNotificationsEnabled()) return
                val open = PendingIntent.getActivity(
                    ctx, 7,
                    Intent(ctx, MainActivity::class.java).putExtra(EXTRA_READY, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
                val n = NotificationCompat.Builder(ctx, J55App.CHANNEL_PROMPT)
                    .setSmallIcon(R.drawable.ic_stat_j55)
                    .setContentTitle("$name connected")
                    .setContentText("Tap to get ready, then tap an earbud to record.")
                    .setContentIntent(open)
                    .setAutoCancel(true)
                    .setTimeoutAfter(10 * 60_000)
                    .build()
                runCatching { nm.notify(PROMPT_ID, n) }
            }
            BluetoothDevice.ACTION_ACL_DISCONNECTED -> nm.cancel(PROMPT_ID)
        }
    }
}
