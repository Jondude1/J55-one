package com.jondude.j55one.work

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.BackoffPolicy
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.jondude.j55one.J55App
import com.jondude.j55one.MainActivity
import com.jondude.j55one.R
import com.jondude.j55one.asr.ModelFiles
import com.jondude.j55one.asr.Transcriber
import com.jondude.j55one.data.Exporter
import com.jondude.j55one.data.Prefs
import com.jondude.j55one.data.Recording
import com.jondude.j55one.data.Stage
import com.jondude.j55one.data.Store
import com.jondude.j55one.muse.MuseFormat
import com.jondude.j55one.muse.MuseHandoff
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.concurrent.TimeUnit

/**
 * Takes a recording from audio to a finished note: transcribed on the phone, then handed to the Muse app
 * for the summary, then filed when Muse's answer is shared back.
 */
object Processor {
    private const val KEY_ID = "id"
    const val EXTRA_SEND_TO_MUSE = "send_to_muse"
    const val EXTRA_OPEN = "open_recording"

    /** A transcript that just finished while J55 One is on screen, so it can open Muse right away. */
    val justReady = MutableStateFlow<String?>(null)

    /** Transcribes one recording at a time, in order, so the phone never runs two big models at once. */
    fun enqueue(ctx: Context, id: String) {
        val req = OneTimeWorkRequestBuilder<TranscribeWorker>()
            .setInputData(workDataOf(KEY_ID to id))
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
            .addTag("transcribe")
            .addTag("transcribe-$id")
            .build()
        WorkManager.getInstance(ctx).enqueueUniqueWork("transcribe", ExistingWorkPolicy.APPEND_OR_REPLACE, req)
    }

    fun retry(ctx: Context, store: Store, id: String) {
        val r = store.get(id) ?: return
        if (r.segments.isEmpty()) {
            store.update(id) { it.copy(stage = Stage.SAVED, stageDetail = "", progress = -1f) }
            enqueue(ctx, id)
        } else {
            store.update(id) { it.copy(stage = Stage.MUSE, stageDetail = "", pendingSummary = it.pendingSummary.ifBlank { it.template }) }
        }
    }

    /** Ask for another summary with a different template: the next handoff to Muse uses it. */
    fun requestSummary(store: Store, id: String, templateId: String) {
        store.update(id) { it.copy(pendingSummary = templateId, stage = if (it.segments.isEmpty()) it.stage else Stage.MUSE) }
    }

    /** The messages to hand Muse for this recording's waiting summary. Usually one. */
    fun museMessages(store: Store, r: Recording): List<String> {
        val t = store.template(r.pendingSummary.ifBlank { r.template })
        val req = MuseFormat.summaryRequest(r, t, Prefs.vocabulary)
        val max = Prefs.museMaxChars
        return if (max > 0) MuseFormat.split(req, max) else listOf(req)
    }

    fun sendToMuse(ctx: Context, store: Store, id: String, part: Int = 0): MuseHandoff.Outcome {
        val r = store.get(id) ?: return MuseHandoff.Outcome.FAILED
        val msgs = museMessages(store, r)
        val out = MuseHandoff.send(ctx, msgs[part.coerceIn(0, msgs.lastIndex)])
        if (out != MuseHandoff.Outcome.FAILED) store.update(id) { it.copy(sentToMuseAt = System.currentTimeMillis()) }
        return out
    }

    sealed class Received {
        data class Filed(val recordingId: String) : Received()
        /** Looks like a summary but names no recording: ask which one. */
        data class NeedsRecording(val text: String) : Received()
        object NotASummary : Received()
    }

    /** Files text shared back from Muse. [chosenId] answers "which recording?" when the text has no reference. */
    fun receive(store: Store, text: String, chosenId: String? = null): Received {
        val reply = MuseFormat.parse(text)
        val target = chosenId?.let { store.get(it) } ?: MuseFormat.match(reply.ref, store.recordings.value)
        if (target == null) {
            return if (reply.looksLikeSummary || reply.markdown.length > 200) Received.NeedsRecording(text) else Received.NotASummary
        }
        store.update(target.id) { MuseFormat.apply(it, reply) }
        return Received.Filed(target.id)
    }

    /** Recordings waiting on Muse, newest first: the likely home for an answer with no reference. */
    fun waitingOnMuse(store: Store): List<Recording> =
        store.recordings.value.filter { it.stage == Stage.MUSE }.sortedByDescending { maxOf(it.sentToMuseAt, it.startedAt) }

    const val NOTIFY_READY = 7100

    /** Each recording gets its own "Transcript ready" notification, so several can wait at once. */
    fun readyNotificationId(id: String) = NOTIFY_READY + (id.hashCode() and 0xfff)
}

class TranscribeWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    private val app get() = applicationContext as J55App

    override suspend fun doWork(): Result {
        Prefs.init(applicationContext)
        val store = app.store
        val id = inputData.getString("id") ?: return Result.failure()
        val r = store.get(id) ?: return Result.success()
        if (r.stage == Stage.RECORDING || r.segments.isNotEmpty()) return Result.success()
        val audio = store.audio(r)
        if (!audio.exists() || audio.length() == 0L) {
            store.update(id) { it.copy(stage = Stage.FAILED, stageDetail = "The audio file is missing.") }
            return Result.failure()
        }
        runCatching { setForeground(foreground("Getting ready", r.title, -1f)) }

        val root = applicationContext.filesDir
        if (!ModelFiles.allReady(root)) {
            store.update(id) { it.copy(stage = Stage.PREPARING, stageDetail = "Downloading the speech models (one time)", progress = -1f) }
            if (!ModelFiles.ensure(root)) {
                store.update(id) {
                    it.copy(stage = Stage.SAVED, stageDetail = "Waiting for internet to download the speech models, one time only.")
                }
                return Result.retry()
            }
        }

        store.update(id) { it.copy(stage = Stage.TRANSCRIBING, stageDetail = "Transcribing", progress = 0f) }
        var lastSave = 0L
        val segments = try {
            Transcriber(root).use { tr ->
                tr.run(audio, r.durationMs, isStopped = { isStopped }) { p, at ->
                    val now = System.currentTimeMillis()
                    if (now - lastSave > 1_500) {
                        lastSave = now
                        store.update(id) { it.copy(progress = p, stageDetail = "Transcribing · ${Exporter.clock(at)} of ${Exporter.clock(r.durationMs)}") }
                        runCatching { setForegroundAsync(foreground("Transcribing", r.title, p)) }
                    }
                }
            }
        } catch (e: Throwable) {
            if (isStopped) return Result.retry()
            store.update(id) { it.copy(stage = Stage.FAILED, stageDetail = "Couldn't transcribe it: ${e.message ?: e.javaClass.simpleName}", progress = -1f) }
            return Result.failure()
        }
        if (isStopped) {
            store.update(id) { it.copy(stage = Stage.SAVED, stageDetail = "Paused; it'll pick up again on its own", progress = -1f) }
            return Result.retry()
        }
        if (segments.isEmpty()) {
            store.update(id) { it.copy(stage = Stage.DONE, stageDetail = "No speech was found in this recording.", progress = -1f) }
            return Result.success()
        }
        store.update(id) {
            it.copy(segments = segments, stage = Stage.MUSE, stageDetail = "", progress = -1f, pendingSummary = it.pendingSummary.ifBlank { it.template })
        }
        Processor.justReady.value = id
        notifyReady(id, store.get(id)?.title ?: r.title)
        return Result.success()
    }

    private fun foreground(title: String, text: String, p: Float): ForegroundInfo {
        val n = NotificationCompat.Builder(applicationContext, J55App.CHANNEL_WORK)
            .setSmallIcon(R.drawable.ic_stat_j55)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setSilent(true)
            .apply { if (p >= 0) setProgress(1000, (p * 1000).toInt(), false) else setProgress(0, 0, true) }
            .build()
        return ForegroundInfo(NOTIFY_WORK, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
    }

    private fun notifyReady(id: String, title: String) {
        val ctx = applicationContext
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        fun open(code: Int, send: Boolean) = PendingIntent.getActivity(
            ctx, id.hashCode() * 2 + code,
            Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(Processor.EXTRA_OPEN, id).putExtra(Processor.EXTRA_SEND_TO_MUSE, send),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(ctx, J55App.CHANNEL_READY)
            .setSmallIcon(R.drawable.ic_stat_j55)
            .setContentTitle("Transcript ready")
            .setContentText("$title · tap Send to Muse for the summary")
            .setContentIntent(open(0, false))
            .addAction(0, "Send to Muse", open(1, true))
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(Processor.readyNotificationId(id), n) }
    }

    companion object { const val NOTIFY_WORK = 7001 }
}
