package com.jondude.j55one.net

import com.jondude.j55one.data.ActionItem
import com.jondude.j55one.data.MindNode
import com.jondude.j55one.data.Passage
import com.jondude.j55one.data.Prefs
import com.jondude.j55one.data.Recording
import com.jondude.j55one.data.Segment
import com.jondude.j55one.data.Summary
import com.jondude.j55one.data.Template
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Thrown when Nexus answers with an error. [code] 0 means it couldn't be reached at all. */
class NexusError(val code: Int, message: String) : IOException(message)

/**
 * The J55 One service on Nexus (nexus/j55_server.py in this repo, port 8767). It transcribes on the GPU,
 * tells speakers apart, writes summaries with the local model, and answers questions. No API keys on the phone.
 */
object Nexus {
    val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; explicitNulls = false }

    private val http = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.MINUTES)
        .writeTimeout(10, TimeUnit.MINUTES)
        .build()

    /** Where Nexus might answer on the tailnet: its address, then its MagicDNS names. */
    val CANDIDATES = listOf(Prefs.DEFAULT_NEXUS, "nexus", "obelisk")

    @Serializable
    data class Status(
        val ok: Boolean = false,
        val version: String = "",
        val whisper: String = "",
        val device: String = "",
        val speakers: Boolean = false,
        val llm: String = "",
        val engines: List<String> = emptyList(),
        val vault: String = "",
        @SerialName("vault_exists") val vaultExists: Boolean = false,
        val queue: Int = 0,
    )

    @Serializable
    data class JobMeta(
        @SerialName("recording_id") val recordingId: String,
        val title: String,
        @SerialName("started_at") val startedAt: Long,
        val template: TemplateDto,
        val highlights: List<Long> = emptyList(),
        val notes: List<NoteDto> = emptyList(),
        val language: String = "",
        val vocabulary: String = "",
        val engine: String = Prefs.engine,
    )

    @Serializable data class TemplateDto(val id: String, val name: String, val prompt: String)
    @Serializable data class NoteDto(@SerialName("at_ms") val atMs: Long, val text: String)

    @Serializable
    data class SegmentDto(@SerialName("start_ms") val startMs: Long, @SerialName("end_ms") val endMs: Long, val speaker: Int = 0, val text: String)

    @Serializable data class ActionDto(val text: String, val owner: String = "", val due: String = "")
    @Serializable data class MindDto(val label: String = "", val children: List<MindDto> = emptyList())

    @Serializable
    data class SummaryDto(
        val title: String = "",
        val markdown: String = "",
        @SerialName("key_points") val keyPoints: List<String> = emptyList(),
        @SerialName("action_items") val actionItems: List<ActionDto> = emptyList(),
        val mindmap: MindDto? = null,
        val model: String = "",
    )

    @Serializable
    data class JobResult(
        val language: String = "",
        @SerialName("duration_ms") val durationMs: Long = 0,
        val segments: List<SegmentDto> = emptyList(),
        val summary: SummaryDto? = null,
    )

    @Serializable
    data class Job(
        val id: String = "",
        val kind: String = "",
        val status: String = "",
        val progress: Float = -1f,
        val detail: String = "",
        val error: String = "",
        val result: JobResult? = null,
    )

    @Serializable
    data class SummaryRequest(
        @SerialName("recording_id") val recordingId: String,
        val title: String,
        @SerialName("started_at") val startedAt: Long,
        val template: TemplateDto,
        val segments: List<SegmentDto>,
        @SerialName("speaker_names") val speakerNames: Map<String, String> = emptyMap(),
        val highlights: List<Long> = emptyList(),
        val notes: List<NoteDto> = emptyList(),
        val engine: String = Prefs.engine,
    )

    @Serializable data class PassageDto(val ref: Int, val title: String, val date: String, @SerialName("start_ms") val startMs: Long, val text: String)
    @Serializable data class AskRequest(val question: String, val passages: List<PassageDto>, val engine: String = Prefs.engine)
    @Serializable data class AskAnswer(val answer: String = "", val used: List<Int> = emptyList(), val model: String = "")
    @Serializable data class VaultNote(@SerialName("file_name") val fileName: String, val markdown: String, @SerialName("old_path") val oldPath: String = "")
    @Serializable data class VaultSaved(val path: String = "")
    @Serializable data class JobCreated(val id: String = "")

    private fun req(path: String, base: String = Prefs.baseUrl): Request.Builder {
        val b = Request.Builder().url(base + path)
        if (Prefs.token.isNotBlank()) b.header("Authorization", "Bearer ${Prefs.token}")
        return b
    }

    private suspend fun call(r: Request): String = withContext(Dispatchers.IO) {
        try {
            http.newCall(r).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val detail = Regex("\"detail\"\\s*:\\s*\"([^\"]+)\"").find(body)?.groupValues?.get(1)
                    throw NexusError(resp.code, detail ?: "Nexus answered ${resp.code}")
                }
                body
            }
        } catch (e: NexusError) {
            throw e
        } catch (e: IOException) {
            throw NexusError(0, "Couldn't reach Nexus")
        }
    }

    suspend fun status(base: String = Prefs.baseUrl): Status =
        json.decodeFromString(Status.serializer(), call(req("/j55/status", base).get().build()))

    /** Finds Nexus with nothing typed: tries each likely tailnet address and keeps the first that answers. */
    suspend fun discover(): Status? {
        runCatching { return status() }
        if (Prefs.nexusHostTyped) return null
        for (h in CANDIDATES) {
            val base = "http://$h:${Prefs.PORT}"
            val s = runCatching { status(base) }.getOrNull() ?: continue
            if (Prefs.nexusHost != h) Prefs.nexusHost = h
            return s
        }
        return null
    }

    fun templateDto(t: Template) = TemplateDto(t.id, t.name, t.prompt)

    suspend fun submit(r: Recording, audio: File, template: Template): String {
        val meta = JobMeta(
            recordingId = r.id, title = r.title, startedAt = r.startedAt, template = templateDto(template),
            highlights = r.highlights.map { it.atMs }, notes = r.notes.map { NoteDto(it.atMs, it.text) },
            language = Prefs.language, vocabulary = Prefs.vocabulary,
        )
        val body = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("meta", json.encodeToString(meta))
            .addFormDataPart("audio", audio.name, audio.asRequestBody("audio/aac".toMediaType()))
            .build()
        return json.decodeFromString(JobCreated.serializer(), call(req("/j55/jobs").post(body).build())).id
    }

    suspend fun job(id: String): Job = json.decodeFromString(Job.serializer(), call(req("/j55/jobs/$id").get().build()))

    private val JSON_TYPE = "application/json".toMediaType()

    suspend fun summarize(r: Recording, template: Template): String {
        val body = SummaryRequest(
            recordingId = r.id, title = r.title, startedAt = r.startedAt, template = templateDto(template),
            segments = r.segments.map { SegmentDto(it.startMs, it.endMs, it.speaker, it.text) },
            speakerNames = r.speakers.associate { it.toString() to r.speakerName(it) },
            highlights = r.highlights.map { it.atMs }, notes = r.notes.map { NoteDto(it.atMs, it.text) },
        )
        val text = json.encodeToString(body).toRequestBody(JSON_TYPE)
        return json.decodeFromString(JobCreated.serializer(), call(req("/j55/summaries").post(text).build())).id
    }

    suspend fun ask(question: String, passages: List<Passage>, dateOf: (Long) -> String): AskAnswer {
        val body = AskRequest(question, passages.map { PassageDto(it.ref, it.title, dateOf(it.date), it.startMs, it.text) })
        return json.decodeFromString(AskAnswer.serializer(), call(req("/j55/ask").post(json.encodeToString(body).toRequestBody(JSON_TYPE)).build()))
    }

    suspend fun saveToVault(fileName: String, markdown: String, oldPath: String): String {
        val body = json.encodeToString(VaultNote(fileName, markdown, oldPath)).toRequestBody(JSON_TYPE)
        return json.decodeFromString(VaultSaved.serializer(), call(req("/j55/vault-note").put(body).build())).path
    }

    // ---- Mapping to the app's own types ----

    fun MindDto.toNode(): MindNode = MindNode(label, children.map { it.toNode() })

    fun SummaryDto.toSummary(templateId: String, now: Long = System.currentTimeMillis()) = Summary(
        template = templateId, title = title, markdown = markdown, keyPoints = keyPoints,
        actionItems = actionItems.map { ActionItem(it.text, it.owner, it.due) },
        mindMap = mindmap?.takeIf { it.label.isNotBlank() }?.toNode(), model = model, createdAt = now,
    )

    fun SegmentDto.toSegment() = Segment(startMs, endMs, speaker, text)

    /** Plain words for what went wrong, for the card on the recording. */
    fun explain(e: Throwable): String = when {
        e is NexusError && e.code == 0 -> "Waiting for Nexus. It'll send as soon as Nexus can be reached on your tailnet."
        e is NexusError && e.code == 404 -> "The J55 One service on Nexus is missing or older than this app. Set it up from the repo's nexus folder."
        e is NexusError && e.code == 403 -> "Nexus didn't recognise this phone. It lets in your own devices on your tailnet."
        e is NexusError -> e.message ?: "Nexus had a problem (${e.code})."
        else -> e.message ?: "Something went wrong."
    }
}
