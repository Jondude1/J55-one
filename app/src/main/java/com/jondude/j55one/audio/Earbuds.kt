package com.jondude.j55one.audio

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.jondude.j55one.service.EarbudsReceiver

/** What the phone can tell us about the J55 right now. */
data class EarbudsInfo(val name: String, val connected: Boolean, val battery: Int?)

object Earbuds {
    /**
     * Looks through paired Bluetooth devices for the earbuds. Android shares the battery level that
     * earbuds report over the hands-free link; it isn't a public call, so this asks politely and
     * shows nothing when the phone won't say.
     */
    @SuppressLint("MissingPermission")
    fun find(ctx: Context, filter: String): EarbudsInfo? {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) return null
        val adapter = ctx.getSystemService(BluetoothManager::class.java)?.adapter ?: return null
        val bonded = runCatching { adapter.bondedDevices }.getOrNull().orEmpty()
        val matches = bonded.filter { EarbudsReceiver.matches(runCatching { it.name }.getOrNull(), filter) }
        val best = matches.firstOrNull { connected(it) } ?: matches.firstOrNull() ?: return null
        val on = connected(best)
        return EarbudsInfo(runCatching { best.name }.getOrNull() ?: filter, on, if (on) battery(best) else null)
    }

    private fun connected(d: BluetoothDevice): Boolean =
        runCatching { d.javaClass.getMethod("isConnected").invoke(d) as Boolean }.getOrDefault(false)

    private fun battery(d: BluetoothDevice): Int? =
        runCatching { d.javaClass.getMethod("getBatteryLevel").invoke(d) as Int }.getOrNull()?.takeIf { it in 0..100 }
}
