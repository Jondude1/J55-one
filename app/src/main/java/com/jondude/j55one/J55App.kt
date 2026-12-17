package com.jondude.j55one

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.jondude.j55one.audio.SegmentRecorder
import com.jondude.j55one.data.Prefs
import com.jondude.j55one.data.Stage
import com.jondude.j55one.data.Store
import com.jondude.j55one.service.Live
import com.jondude.j55one.work.Processor
import java.io.File

class J55App : Application() {
    lateinit var store: Store
        private set

    companion object {
        const val CHANNEL_LIVE = "live"
        const val CHANNEL_PROMPT = "prompt"
        const val CHANNEL_WORK = "work"
        const val CHANNEL_READY = "ready"
    }

    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
        store = Store(filesDir)
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_LIVE, "Recording", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Shows while J55 One is ready for your earbuds or recording"
                setShowBadge(false)
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_PROMPT, "Earbuds connected", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Offers to get ready when your J55 earbuds connect"
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_WORK, "Transcribing", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Shows while a recording is being transcribed on your phone"
                setShowBadge(false)
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_READY, "Transcript ready", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Tells you when a transcript is ready to send to Muse"
            },
        )
        recover()
    }

    /** A recording cut off by the app closing keeps what it captured, and gets processed like any other. */
    private fun recover() {
        if (Live.state.value.recording) return
        store.recordings.value.filter { it.stage == Stage.RECORDING }.forEach { r ->
            val dir = store.dir(r.id)
            val ms = SegmentRecorder.partsIn(dir).let { parts ->
                val out = File(dir, "audio.aac")
                if (parts.isEmpty()) com.jondude.j55one.audio.Adts.scan(out).durationMs
                else com.jondude.j55one.audio.Adts.concat(parts, out).also { if (out.length() > 0) parts.forEach { it.delete() } }
            }
            if (ms <= 0) {
                store.delete(r.id)
            } else {
                store.update(r.id) { it.copy(stage = Stage.SAVED, durationMs = ms, stageDetail = "Recovered after the app closed") }
                if (Prefs.autoProcess) Processor.enqueue(this, r.id)
            }
        }
    }
}
