package com.jondude.j55one.data

import kotlinx.serialization.Serializable

/** Where a recording stands, from the first tap to a finished summary. */
@Serializable
enum class Stage {
    RECORDING,      // still being captured
    SAVED,          // audio is safe on the phone, waiting to be sent to Nexus
    WAITING,        // Nexus couldn't be reached; will try again on its own
    UPLOADING,
    TRANSCRIBING,
    SUMMARIZING,
    DONE,
    FAILED;

    val busy get() = this == UPLOADING || this == TRANSCRIBING || this == SUMMARIZING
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

/** One summary of a recording. A recording can have several, one per template, like Plaud. */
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
    val startedAt: Long,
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
    val jobId: String = "",
    /** A template waiting for a new summary on Nexus (set when you ask for another summary). */
    val pendingSummary: String = "",
    val vaultPath: String = "",
    val imported: Boolean = false,
    val audioFile: String = "audio.aac",
    val titleEdited: Boolean = false,
) {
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
