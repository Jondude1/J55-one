package com.jondude.j55one.service

import com.jondude.j55one.data.MicSource
import kotlinx.coroutines.flow.MutableStateFlow

/** What the recorder is doing right now, for the screens, the tile and the notification. */
data class LiveState(
    val mode: Mode = Mode.IDLE,
    val recordingId: String? = null,
    /** Wall-clock time this recording started, shown on the live screen. */
    val startedAt: Long = 0,
    val elapsedMs: Long = 0,
    val paused: Boolean = false,
    val mic: MicSource = MicSource.EARBUDS,
    val micLabel: String = "",
    val levels: List<Float> = emptyList(),
    val marks: Int = 0,
    val lastKey: String = "",
    val lastKeyAt: Long = 0,
    val message: String = "",
) {
    enum class Mode { IDLE, READY, RECORDING }
    val recording get() = mode == Mode.RECORDING
}

object Live {
    val state = MutableStateFlow(LiveState())
    const val LEVELS = 96
}
