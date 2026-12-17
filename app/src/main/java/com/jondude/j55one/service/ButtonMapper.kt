package com.jondude.j55one.service

import android.view.KeyEvent
import com.jondude.j55one.data.TapAction

/**
 * The J55 has no app of its own: its taps reach the phone as ordinary media keys.
 * Single tap = play/pause (or the headset hook while the mic is open), right double tap = next track,
 * left double tap = previous track. This turns those keys into what Jon set them to do.
 */
object ButtonMapper {
    enum class Tap(val label: String) { SINGLE("Single tap"), DOUBLE("Double tap (right)"), LEFT_DOUBLE("Double tap (left)") }

    fun tapFor(keyCode: Int): Tap? = when (keyCode) {
        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_HEADSETHOOK,
        KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE, KeyEvent.KEYCODE_MEDIA_STOP -> Tap.SINGLE
        KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> Tap.DOUBLE
        KeyEvent.KEYCODE_MEDIA_PREVIOUS, KeyEvent.KEYCODE_MEDIA_REWIND -> Tap.LEFT_DOUBLE
        else -> null
    }

    fun action(tap: Tap, single: TapAction, double: TapAction, leftDouble: TapAction): TapAction = when (tap) {
        Tap.SINGLE -> single
        Tap.DOUBLE -> double
        Tap.LEFT_DOUBLE -> leftDouble
    }

    /**
     * Some earbuds send both a key down and an up, and a few send the same key twice in a burst.
     * Presses closer together than this are one press.
     */
    const val DEBOUNCE_MS = 350L

    fun keyName(code: Int): String = KeyEvent.keyCodeToString(code).removePrefix("KEYCODE_").lowercase().replace('_', ' ')
}
