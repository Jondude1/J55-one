package com.jondude.j55one.work

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.jondude.j55one.J55App
import com.jondude.j55one.data.Exporter
import com.jondude.j55one.data.Prefs
import com.jondude.j55one.data.Recording
import com.jondude.j55one.data.Stage
import com.jondude.j55one.data.Store
import com.jondude.j55one.net.Nexus
import com.jondude.j55one.net.Nexus.toSegment
import com.jondude.j55one.net.Nexus.toSummary
import com.jondude.j55one.net.NexusError
import kotlinx.coroutines.delay
import java.util.concurrent.TimeUnit

/** Sends recordings to Nexus and brings back transcripts and summaries, retrying until Nexus can be reached. */
object Processor {
    private const val KEY_ID = "id"

    fun enqueue(ctx: Context, id: String, delaySeconds: Long = 0) {
        val req = OneTimeWorkRequestBuilder<ProcessWorker>()
            .setInputData(workDataOf(KEY_ID to id))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .apply { if (delaySeconds > 0) setInitialDelay(delaySeconds, TimeUnit.SECONDS) }
            .addTag("process")
            .build()
        WorkManager.getInstance(ctx).enqueueUniqueWork("process-$id", ExistingWorkPolicy.REPLACE, req)
    }

    /** Ask for another summary of a finished recording with a different template. */
    fun resummarize(ctx: Context, store: Store, id: String, templateId: String) {
        store.update(id) { it.copy(pendingSummary = templateId, stage = Stage.SUMMARIZING, stageDetail = "Writing a new summary", progress = -1f) }
        enqueue(ctx, id)
    }

    fun retry(ctx: Context, store: Store, id: String) {
        store.update(id) { it.copy(stage = Stage.SAVED, stageDetail = "", jobId = "") }
        enqueue(ctx, id)
    }

    fun id(params: WorkerParameters) = params.inputData.getString(KEY_ID)

    /** Saves the write-up as a note in the Obsidian vault on Nexus. Quiet if Nexus is away; it's saved next time. */
    suspend fun saveToVault(store: Store, id: String): String? {
        val r = store.get(id) ?: return null
        if (r.stage != Stage.DONE) return null
        val tname = store.template(r.summary?.template ?: r.template).name
        val md = Exporter.markdown(r, tname, frontMatter = true)
        val path = Nexus.saveToVault(Exporter.vaultFileName(r), md, r.vaultPath)
        store.update(id) { it.copy(vaultPath = path) }
        return path
    }

    /** Applies a finished job to the recording. Pure, so it's tested without Android. */
    fun apply(r: Recording, job: Nexus.Job, templateId: String, now: Long = System.currentTimeMillis()): Recording {
        val res = job.result ?: return r
        var next = r
        if (res.segments.isNotEmpty()) {
            next = next.copy(segments = res.segments.map { it.toSegment() }, language = res.language.ifBlank { r.language })
            if (r.durationMs <= 0 && res.durationMs > 0) next = next.copy(durationMs = res.durationMs)
        }
        res.summary?.let { s ->
            val sum = s.toSummary(templateId, now)
            val list = next.summaries + sum
            next = next.copy(summaries = list, selectedSummary = list.lastIndex)
            if (!r.titleEdited && s.title.isNotBlank()) next = next.copy(title = s.title.trim().take(90))
        }
        return next.copy(stage = Stage.DONE, stageDetail = "", progress = -1f, jobId = "", pendingSummary = "")
    }

    fun stageOf(status: String): Stage = when (status) {
        "queued", "uploading" -> Stage.UPLOADING
        "transcribing", "speakers" -> Stage.TRANSCRIBING
        "summarizing" -> Stage.SUMMARIZING
        "done" -> Stage.DONE
        "error" -> Stage.FAILED
        else -> Stage.TRANSCRIBING
    }

    fun detailOf(job: Nexus.Job): String = job.detail.ifBlank {
        when (job.status) {
            "queued" -> "Waiting its turn on Nexus"
            "transcribing" -> "Transcribing"
            "speakers" -> "Telling speakers apart"
            "summarizing" -> "Writing the summary"
            else -> ""
        }
    }
}

class ProcessWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        Prefs.init(applicationContext)
        val store = (applicationContext as J55App).store
        val id = Processor.id(params = workerParams) ?: return Result.failure()
        var r = store.get(id) ?: return Result.failure()
        if (r.stage == Stage.RECORDING) return Result.success()
        val needsTranscript = r.segments.isEmpty()
        val templateId = r.pendingSummary.ifBlank { r.template }
        if (!needsTranscript && r.pendingSummary.isBlank() && r.jobId.isBlank()) {
            if (r.stage != Stage.DONE) store.update(id) { it.copy(stage = Stage.DONE, stageDetail = "") }
            return Result.success()
        }
        try {
            if (Nexus.discover() == null) throw NexusError(0, "unreachable")
            if (r.jobId.isBlank()) {
                val template = store.template(templateId)
                val jobId = if (needsTranscript) {
                    val audio = store.audio(r)
                    if (!audio.exists() || audio.length() == 0L) {
                        store.update(id) { it.copy(stage = Stage.FAILED, stageDetail = "The audio file is missing.") }
                        return Result.failure()
                    }
                    store.update(id) { it.copy(stage = Stage.UPLOADING, stageDetail = "Sending to Nexus", progress = -1f) }
                    Nexus.submit(r, audio, template)
                } else {
                    Nexus.summarize(r, template)
                }
                r = store.update(id) { it.copy(jobId = jobId) } ?: return Result.failure()
            }
            // Follow the job for up to eight minutes, then hand over to a fresh worker (Android caps each at ten).
            val until = System.currentTimeMillis() + 8 * 60_000
            while (System.currentTimeMillis() < until) {
                val job = try {
                    Nexus.job(r.jobId)
                } catch (e: NexusError) {
                    if (e.code == 404) {
                        // Nexus restarted and forgot the job: send it again.
                        store.update(id) { it.copy(jobId = "") }
                        Processor.enqueue(applicationContext, id, 5)
                        return Result.success()
                    }
                    throw e
                }
                when (job.status) {
                    "done" -> {
                        val done = store.update(id) { Processor.apply(it, job, templateId) }
                        if (done != null && Prefs.saveToVault) runCatching { Processor.saveToVault(store, id) }
                        return Result.success()
                    }
                    "error" -> {
                        store.update(id) { it.copy(stage = Stage.FAILED, stageDetail = job.error.ifBlank { "Nexus couldn't finish this one." }, jobId = "", pendingSummary = "") }
                        return Result.failure()
                    }
                    else -> store.update(id) {
                        it.copy(stage = Processor.stageOf(job.status), stageDetail = Processor.detailOf(job), progress = job.progress)
                    }
                }
                delay(4_000)
            }
            Processor.enqueue(applicationContext, id, 15)
            return Result.success()
        } catch (e: NexusError) {
            return if (e.code == 0) {
                store.update(id) { it.copy(stage = Stage.WAITING, stageDetail = Nexus.explain(e)) }
                Result.retry()
            } else {
                store.update(id) { it.copy(stage = Stage.FAILED, stageDetail = Nexus.explain(e), jobId = "", pendingSummary = "") }
                Result.failure()
            }
        }
    }

    private val workerParams = params
}
