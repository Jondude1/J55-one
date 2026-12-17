package com.jondude.j55one.data

import kotlinx.serialization.Serializable

/** Where a recording stands, from the first tap to a finished summary. */
@Serializable
enum class Stage {
    RECORDING,      // still being captured
    SAVED,          // audio is safe on the phone, waiting its turn to be transcribed
    PREPARING,      // fetching the speech models the first time
    TRANSCRIBING,   // turning speech into text on the phone
    MUSE,           // the transcript is ready; the summary waits on the Muse app
    DONE,
    FAILED;

    val busy get() = this == PREPARING || this == TRANSCRIBING
}

@Serializable
enum class MicSource { EARBUDS, PHONE }

/** A moment marked during recording, by a double tap on the earbuds or the Mark button. */
@Serializable
data class Highlight(val atMs: Long, val label: String = "")

/** A typed note added while recording. */
@Serializable
data class Note(val atMs: Long, val text: String)

/** One stretch of speech, with who said it. */
@Serializable
data class Segment(val startMs: Long, val endMs: Long, val speaker: Int, val text: String)

@Serializable
data class ActionItem(val text: String, val owner: String = "", val due: String = "")

/** A node of the mind map: a label and what hangs off it. */
@Serializable
data class MindNode(val label: String, val children: List<MindNode> = emptyList())

/** One summary of a recording. A recording can have several, one per template, like Plaud. [model] says who wrote it. */
@Serializable
data class Summary(
    val template: String,
    val title: String = "",
    val markdown: String = "",
    val keyPoints: List<String> = emptyList(),
    val actionItems: List<ActionItem> = emptyList(),
    val mindMap: MindNode? = null,
    val model: String = "",
    val createdAt: Long = 0,
)

@Serializable
data class Recording(
    val id: String,
    val title: String,
    /** Wall-clock time the recording started. */
    val startedAt: Long,
    /** Wall-clock time it stopped. 0 while it's still recording. Pauses count, so this can be later than start plus length. */
    val endedAt: Long = 0,
    val durationMs: Long = 0,
    val mic: MicSource = MicSource.EARBUDS,
    val stage: Stage = Stage.RECORDING,
    val stageDetail: String = "",
    val progress: Float = -1f,
    val template: String = Templates.DEFAULT_ID,
    val highlights: List<Highlight> = emptyList(),
    val notes: List<Note> = emptyList(),
    val language: String = "",
    val segments: List<Segment> = emptyList(),
    /** Names given to speakers, by speaker number. Speaker 0 is "Speaker 1" until named. */
    val speakerNames: Map<Int, String> = emptyMap(),
    val summaries: List<Summary> = emptyList(),
    val selectedSummary: Int = 0,
    /** The template whose summary waits on Muse's answer. Blank when nothing waits. */
    val pendingSummary: String = "",
    /** When the transcript was last handed to Muse, so the app can tell you it's waiting there. */
    val sentToMuseAt: Long = 0,
    /** Where the Markdown note was saved in your chosen folder, so a new summary updates the same file. */
    val exportedUri: String = "",
    val imported: Boolean = false,
    val audioFile: String = "audio.aac",
    val titleEdited: Boolean = false,
) {
    /** When it stopped: the saved stop time, or start plus length for recordings made before stop times were kept. 0 if still going. */
    val stoppedAt: Long get() = when {
        endedAt > 0 -> endedAt
        stage != Stage.RECORDING && durationMs > 0 -> startedAt + durationMs
        else -> 0
    }

    val summary: Summary? get() = summaries.getOrNull(selectedSummary) ?: summaries.lastOrNull()

    fun speakerName(n: Int): String = speakerNames[n]?.takeIf { it.isNotBlank() } ?: "Speaker ${n + 1}"

    val speakers: List<Int> get() = segments.map { it.speaker }.distinct().sorted()

    val transcriptText: String
        get() = segments.joinToString("\n") { "${speakerName(it.speaker)}: ${it.text.trim()}" }
}

/** A summary template: a name and the instructions the AI follows. */
@Serializable
data class Template(
    val id: String,
    val name: String,
    val description: String,
    val prompt: String,
    val builtIn: Boolean = true,
)
