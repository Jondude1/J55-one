package com.jondude.j55one.audio

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import kotlinx.coroutines.delay

/**
 * Finds the earbuds and opens their microphone. Earbud mics reach Android through the Bluetooth
 * hands-free link (the same one calls use), so we ask Android to make the earbuds the "communication device".
 */
class AudioRouting(ctx: Context) {
    private val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    var usingEarbuds = false
        private set

    private fun isBtVoice(d: AudioDeviceInfo) =
        d.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO || d.type == AudioDeviceInfo.TYPE_BLE_HEADSET

    /** The connected Bluetooth earbuds, if any (by their speaker side, which is there even when the mic isn't open). */
    fun connectedEarbuds(): AudioDeviceInfo? = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull {
        it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || isBtVoice(it)
    }

    fun earbudsName(): String? = connectedEarbuds()?.productName?.toString()?.takeIf { it.isNotBlank() }

    /** Opens the earbuds' mic. Returns the input device to record from, or null when there is none. */
    suspend fun openEarbudsMic(): AudioDeviceInfo? {
        val comm = am.availableCommunicationDevices.firstOrNull { isBtVoice(it) } ?: return null
        am.mode = AudioManager.MODE_IN_COMMUNICATION
        if (!am.setCommunicationDevice(comm)) {
            am.mode = AudioManager.MODE_NORMAL
            return null
        }
        usingEarbuds = true
        // The link takes a moment to come up; wait for Android to say it's routed.
        repeat(30) {
            if (am.communicationDevice?.let { isBtVoice(it) } == true) {
                val input = am.getDevices(AudioManager.GET_DEVICES_INPUTS).firstOrNull { isBtVoice(it) }
                if (input != null) return input
            }
            delay(100)
        }
        return am.getDevices(AudioManager.GET_DEVICES_INPUTS).firstOrNull { isBtVoice(it) } ?: run { closeEarbudsMic(); null }
    }

    fun earbudsMicStillThere(): Boolean = am.getDevices(AudioManager.GET_DEVICES_INPUTS).any { isBtVoice(it) }

    fun closeEarbudsMic() {
        if (!usingEarbuds) return
        runCatching { am.clearCommunicationDevice() }
        am.mode = AudioManager.MODE_NORMAL
        usingEarbuds = false
    }

    /** Built-in mic, preferring the bottom one, for recording a room. */
    fun phoneMic(): AudioDeviceInfo? = am.getDevices(AudioManager.GET_DEVICES_INPUTS).firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_MIC }
}
