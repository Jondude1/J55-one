package com.jondude.j55one.service

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaRecorder
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.SystemClock
import android.view.KeyEvent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.jondude.j55one.J55App
import com.jondude.j55one.MainActivity
import com.jondude.j55one.R
import com.jondude.j55one.audio.AudioRouting
import com.jondude.j55one.audio.SegmentRecorder
import com.jondude.j55one.audio.Voice
import com.jondude.j55one.data.Exporter
import com.jondude.j55one.data.Highlight
import com.jondude.j55one.data.MicSource
import com.jondude.j55one.data.Note
import com.jondude.j55one.data.Prefs
import com.jondude.j55one.data.Recording
import com.jondude.j55one.data.Stage
import com.jondude.j55one.data.TapAction
import com.jondude.j55one.work.Processor
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

/**
 * Keeps J55 One listening for earbud taps ("ready") and does the recording.
 * Runs as a foreground service so it keeps going with the screen off and the app closed.
 */
class RecorderService : LifecycleService() {

    companion object {
        const val ACTION_READY = "com.jondude.j55one.READY"
        const val ACTION_OFF = "com.jondude.j55one.OFF"
        const val ACTION_START = "com.jondude.j55one.START"
        const val ACTION_STOP = "com.jondude.j55one.STOP"
        const val ACTION_TOGGLE = "com.jondude.j55one.TOGGLE"
        const val ACTION_PAUSE = "com.jondude.j55one.PAUSE"
        const val ACTION_MARK = "com.jondude.j55one.MARK"
        const val ACTION_NOTE = "com.jondude.j55one.NOTE"
        const val ACTION_MIC = "com.jondude.j55one.MIC"
        const val EXTRA_TEXT = "text"
        const val EXTRA_MIC = "mic"
        private const val NOTIF_ID = 55

        /** From a screen (app in front): may start the service. */
        fun send(ctx: Context, action: String, extras: Intent.() -> Unit = {}) {
            val i = Intent(ctx, RecorderService::class.java).setAction(action).apply(extras)
            if (Live.state.value.mode == LiveState.Mode.IDLE && action != ACTION_OFF) ContextCompat.startForegroundService(ctx, i)
            else ctx.startService(i)
        }
    }

    private val app get() = application as J55App
    private lateinit var routing: AudioRouting
    private lateinit var voice: Voice
    private lateinit var session: MediaSession
    private var recorder: SegmentRecorder? = null
    private var ticker: Job? = null
    private var current: String? = null
    private var accumulated = 0L
    private var resumedAt = 0L
    private var lastTap = 0L
    private val levels = ArrayDeque<Float>()

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) {
            val st = Live.state.value
            if (st.recording && st.mic == MicSource.EARBUDS && !routing.earbudsMicStillThere()) {
                lifecycleScope.launch { switchMic(MicSource.PHONE, "Earbuds disconnected, so the phone's mic took over. Nothing was lost.") }
            } else if (st.mode == LiveState.Mode.READY && routing.connectedEarbuds() == null) {
                goIdle()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
        routing = AudioRouting(this)
        voice = Voice(this)
        session = MediaSession(this, "J55One").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onMediaButtonEvent(mediaButtonIntent: Intent): Boolean {
                    val ev = androidx.core.content.IntentCompat.getParcelableExtra(mediaButtonIntent, Intent.EXTRA_KEY_EVENT, KeyEvent::class.java) ?: return false
                    if (ev.action == KeyEvent.ACTION_DOWN && ev.repeatCount == 0) onKey(ev.keyCode)
                    return true
                }
            })
            setSessionActivity(openAppIntent())
        }
        (getSystemService(AUDIO_SERVICE) as AudioManager).registerAudioDeviceCallback(deviceCallback, null)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (!goForeground()) return START_NOT_STICKY
        when (intent?.action) {
            ACTION_READY -> if (!Live.state.value.recording) becomeReady(announce = true)
            ACTION_OFF -> if (!Live.state.value.recording) goIdle() else refresh()
            ACTION_START -> lifecycleScope.launch { start(intent.getStringExtra(EXTRA_MIC)?.let { runCatching { MicSource.valueOf(it) }.getOrNull() }) }
            ACTION_STOP -> lifecycleScope.launch { stop() }
            ACTION_TOGGLE -> lifecycleScope.launch { if (Live.state.value.recording) stop() else start(null) }
            ACTION_PAUSE -> togglePause()
            ACTION_MARK -> mark()
            ACTION_NOTE -> intent.getStringExtra(EXTRA_TEXT)?.let { note(it) }
            ACTION_MIC -> intent.getStringExtra(EXTRA_MIC)?.let { m ->
                runCatching { MicSource.valueOf(m) }.getOrNull()?.let { lifecycleScope.launch { switchMic(it, "") } }
            }
            null -> if (Live.state.value.mode == LiveState.Mode.IDLE) becomeReady(announce = false)
        }
        return START_NOT_STICKY
    }

    // ---- Earbud taps --------------------------------------------------------------------------

    private fun onKey(code: Int) {
        val now = SystemClock.elapsedRealtime()
        Live.state.value = Live.state.value.copy(lastKey = ButtonMapper.keyName(code), lastKeyAt = System.currentTimeMillis())
        if (now - lastTap < ButtonMapper.DEBOUNCE_MS) return
        lastTap = now
        val tap = ButtonMapper.tapFor(code) ?: return
        when (ButtonMapper.action(tap, Prefs.singleTap, Prefs.doubleTap, Prefs.leftDoubleTap)) {
            TapAction.RECORD -> lifecycleScope.launch { if (Live.state.value.recording) stop() else start(null) }
            TapAction.MARK -> if (Live.state.value.recording) mark()
            TapAction.PAUSE -> if (Live.state.value.recording) togglePause() else lifecycleScope.launch { start(null) }
            TapAction.NOTHING -> Unit
        }
    }

    private fun setPlayback(recording: Boolean) {
        val actions = PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or
            PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or PlaybackState.ACTION_STOP
        session.setPlaybackState(
            PlaybackState.Builder().setActions(actions)
                .setState(if (recording) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED, 0, 1f).build(),
        )
        session.isActive = true
    }

    // ---- Ready / idle -------------------------------------------------------------------------

    private fun becomeReady(announce: Boolean) {
        setPlayback(false)
        voice.claimMediaKeys()
        Live.state.value = Live.state.value.copy(mode = LiveState.Mode.READY, message = "")
        refresh()
        if (announce && Prefs.earcons) voice.cue(Voice.Cue.READY, false)
    }

    private fun goIdle() {
        session.isActive = false
        Live.state.value = LiveState(lastKey = Live.state.value.lastKey, lastKeyAt = Live.state.value.lastKeyAt)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    // ---- Recording ----------------------------------------------------------------------------

    private suspend fun start(requested: MicSource?) {
        if (Live.state.value.recording) return
        val store = app.store
        val now = System.currentTimeMillis()
        val id = store.newId(now)
        val dir = store.dir(id)
        val rec = SegmentRecorder(this, dir)
        val want = requested ?: Prefs.mic
        val used = openMic(rec, want) ?: run {
            Live.state.value = Live.state.value.copy(message = "Couldn't open a microphone. Check the mic permission in Settings.")
            if (Prefs.earcons) voice.cue(Voice.Cue.ERROR, false)
            refresh()
            return
        }
        recorder = rec
        current = id
        accumulated = 0
        resumedAt = SystemClock.elapsedRealtime()
        levels.clear()
        store.save(
            Recording(
                id = id,
                title = "Recording · " + Exporter.date(now, "MMM d, h:mm a"),
                startedAt = now,
                mic = used,
                stage = Stage.RECORDING,
                template = Prefs.defaultTemplate,
            ),
        )
        val fellBack = used != want
        Live.state.value = Live.state.value.copy(
            mode = LiveState.Mode.RECORDING, recordingId = id, startedAt = now, elapsedMs = 0, paused = false, mic = used,
            micLabel = micLabel(used), levels = emptyList(), marks = 0,
            message = if (fellBack) "Earbuds' mic wasn't available, so the phone's mic is recording." else "",
        )
        setPlayback(true)
        voice.claimMediaKeys()
        if (Prefs.earcons) voice.cue(Voice.Cue.START, routing.usingEarbuds)
        if (Prefs.spokenConfirm) voice.say("Recording", routing.usingEarbuds)
        startTicker()
        refresh()
    }

    /** Opens [want], falling back to the phone's mic. Returns what's actually recording, or null. */
    private suspend fun openMic(rec: SegmentRecorder, want: MicSource): MicSource? {
        if (want == MicSource.EARBUDS) {
            val input = routing.openEarbudsMic()
            if (input != null) {
                val ok = runCatching { rec.startPart(MediaRecorder.AudioSource.VOICE_COMMUNICATION, input) }.isSuccess
                if (ok) return MicSource.EARBUDS
                routing.closeEarbudsMic()
            }
        }
        val ok = runCatching { rec.startPart(MediaRecorder.AudioSource.MIC, routing.phoneMic()) }.isSuccess
        return if (ok) MicSource.PHONE else null
    }

    private fun micLabel(m: MicSource) = when (m) {
        MicSource.EARBUDS -> routing.earbudsName() ?: "Earbuds"
        MicSource.PHONE -> "Phone mic"
    }

    private suspend fun switchMic(to: MicSource, why: String) {
        val rec = recorder ?: return
        if (!Live.state.value.recording) return
        rec.stopPart()
        routing.closeEarbudsMic()
        val used = openMic(rec, to) ?: return
        if (Live.state.value.paused) rec.pause()
        app.store.update(current ?: return) { it.copy(mic = used) }
        Live.state.value = Live.state.value.copy(mic = used, micLabel = micLabel(used), message = why)
        refresh()
    }

    private fun elapsed(): Long = accumulated + if (Live.state.value.paused || !Live.state.value.recording) 0 else SystemClock.elapsedRealtime() - resumedAt

    private fun startTicker() {
        ticker?.cancel()
        ticker = lifecycleScope.launch {
            var n = 0
            while (isActive) {
                val lv = if (Live.state.value.paused) 0f else recorder?.level() ?: 0f
                levels.addLast(lv)
                while (levels.size > Live.LEVELS) levels.removeFirst()
                Live.state.value = Live.state.value.copy(elapsedMs = elapsed(), levels = levels.toList())
                if (++n % 10 == 0) refresh()
                delay(100)
            }
        }
    }

    private fun togglePause() {
        val st = Live.state.value
        if (!st.recording) return
        if (st.paused) {
            recorder?.resume(); resumedAt = SystemClock.elapsedRealtime()
            Live.state.value = st.copy(paused = false)
            if (Prefs.earcons) voice.cue(Voice.Cue.START, routing.usingEarbuds)
        } else {
            accumulated = elapsed(); recorder?.pause()
            Live.state.value = st.copy(paused = true, elapsedMs = accumulated)
            if (Prefs.earcons) voice.cue(Voice.Cue.PAUSE, routing.usingEarbuds)
        }
        setPlayback(!Live.state.value.paused)
        refresh()
    }

    private fun mark() {
        val id = current ?: return
        val at = elapsed()
        app.store.update(id) { it.copy(highlights = it.highlights + Highlight(at)) }
        Live.state.value = Live.state.value.copy(marks = Live.state.value.marks + 1)
        if (Prefs.earcons) voice.cue(Voice.Cue.MARK, routing.usingEarbuds)
        refresh()
    }

    private fun note(text: String) {
        val id = current ?: return
        if (text.isBlank()) return
        app.store.update(id) { it.copy(notes = it.notes + Note(elapsed(), text.trim())) }
    }

    private suspend fun stop() {
        val id = current ?: return
        val rec = recorder ?: return
        ticker?.cancel()
        val wasEarbuds = routing.usingEarbuds
        if (Prefs.earcons) voice.cue(Voice.Cue.STOP, wasEarbuds)
        val out = File(app.store.dir(id), "audio.aac")
        val ms = rec.finish(out)
        routing.closeEarbudsMic()
        recorder = null
        current = null
        val saved = app.store.update(id) { it.copy(stage = Stage.SAVED, durationMs = ms, endedAt = System.currentTimeMillis(), stageDetail = "") }
        if (Prefs.spokenConfirm) voice.say("Saved. ${spokenLength(ms)}.")
        if (saved != null && Prefs.autoProcess) Processor.enqueue(this, id)
        Live.state.value = Live.state.value.copy(
            mode = LiveState.Mode.READY, recordingId = null, startedAt = 0, paused = false, levels = emptyList(), elapsedMs = 0,
            message = "Saved ${Exporter.clock(ms)}, stopped at ${Exporter.date(System.currentTimeMillis(), "h:mm a")}",
        )
        setPlayback(false)
        refresh()
    }

    private fun spokenLength(ms: Long): String {
        val m = ms / 60_000
        return when {
            m < 1 -> "${ms / 1000} seconds"
            m == 1L -> "1 minute"
            else -> "$m minutes"
        }
    }

    // ---- Notification -------------------------------------------------------------------------

    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun actionIntent(action: String, code: Int): PendingIntent = PendingIntent.getService(
        this, code, Intent(this, RecorderService::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun buildNotification(): Notification {
        val st = Live.state.value
        val b = NotificationCompat.Builder(this, J55App.CHANNEL_LIVE)
            .setSmallIcon(R.drawable.ic_stat_j55)
            .setContentIntent(openAppIntent())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        if (st.recording) {
            b.setContentTitle(if (st.paused) "Paused · ${Exporter.clock(st.elapsedMs)}" else "Recording · ${Exporter.clock(st.elapsedMs)}")
                .setContentText(listOfNotNull(st.micLabel, if (st.marks > 0) "${st.marks} marked" else null).joinToString(" · "))
                .addAction(0, "Mark", actionIntent(ACTION_MARK, 1))
                .addAction(0, if (st.paused) "Resume" else "Pause", actionIntent(ACTION_PAUSE, 2))
                .addAction(0, "Stop", actionIntent(ACTION_STOP, 3))
            if (st.message.isNotBlank()) b.setStyle(NotificationCompat.BigTextStyle().bigText(st.message))
        } else {
            b.setContentTitle("Ready for your earbuds")
                .setContentText(st.message.ifBlank { "Tap an earbud to start recording." })
                .addAction(0, "Record", actionIntent(ACTION_START, 4))
                .addAction(0, "Turn off", actionIntent(ACTION_OFF, 5))
        }
        return b.build()
    }

    private fun refresh() {
        if (Live.state.value.mode == LiveState.Mode.IDLE) return
        if (ContextCompat.checkSelfPermission(this, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) return
        runCatching { NotificationManagerCompat.from(this).notify(NOTIF_ID, buildNotification()) }
    }

    private fun goForeground(): Boolean = try {
        val type = ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        ServiceCompat.startForeground(this, NOTIF_ID, buildNotification(), type)
        true
    } catch (e: Exception) {
        // Android only lets the mic start while the app is on screen. Say so instead of failing quietly.
        Live.state.value = Live.state.value.copy(message = "Open J55 One once to get ready, then the earbuds work in the background.")
        stopSelf()
        false
    }

    override fun onDestroy() {
        ticker?.cancel()
        val id = current
        if (id != null) {
            // Asked to stop mid-recording (rare): keep everything recorded so far.
            recorder?.let { r -> runCatching { r.finish(File(app.store.dir(id), "audio.aac")) } }
            app.store.update(id) { it.copy(stage = Stage.SAVED, durationMs = elapsed(), endedAt = System.currentTimeMillis()) }
            Processor.enqueue(this, id)
        }
        routing.closeEarbudsMic()
        (getSystemService(AUDIO_SERVICE) as AudioManager).unregisterAudioDeviceCallback(deviceCallback)
        session.release()
        voice.shutdown()
        Live.state.value = LiveState(lastKey = Live.state.value.lastKey, lastKeyAt = Live.state.value.lastKeyAt)
        super.onDestroy()
    }
}
