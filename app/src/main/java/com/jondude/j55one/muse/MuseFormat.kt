package com.jondude.j55one.muse

import com.jondude.j55one.data.ActionItem
import com.jondude.j55one.data.Exporter
import com.jondude.j55one.data.MindNode
import com.jondude.j55one.data.Passage
import com.jondude.j55one.data.Recording
import com.jondude.j55one.data.Summary
import com.jondude.j55one.data.Template
import java.util.TimeZone

/**
 * What J55 One hands to the Muse app, and how it reads Muse's answer when you share it back.
 *
 * The request asks Muse to answer under fixed headings and to repeat a short reference, so the answer
 * lands on the right recording. Muse's answer still reads naturally in the Muse app, because the headings
 * are ordinary Markdown. Pure Kotlin, so it's tested without a phone.
 */
object MuseFormat {
    /** Keeps the handoff well under what Android lets one app pass to another. */
    const val MAX_TRANSCRIPT_CHARS = 200_000

    data class Ref(val shortId: String, val templateId: String) {
        override fun toString() = "J55-$shortId-$templateId"
    }

    data class Reply(
        val ref: Ref?,
        val title: String,
        val markdown: String,
        val keyPoints: List<String>,
        val actionItems: List<ActionItem>,
        val mindMap: MindNode?,
    ) {
        /** True when the text looks like an answer to J55 One and not something else that was shared. */
        val looksLikeSummary get() = ref != null || title.isNotBlank() || keyPoints.isNotEmpty() || actionItems.isNotEmpty()

        fun toSummary(templateId: String, now: Long) = Summary(
            template = templateId,
            title = title,
            markdown = markdown,
            keyPoints = keyPoints,
            actionItems = actionItems,
            mindMap = mindMap,
            model = "Muse",
            createdAt = now,
        )
    }

    fun shortId(recordingId: String): String = recordingId.takeLast(6).lowercase()

    fun refFor(r: Recording, templateId: String) = Ref(shortId(r.id), templateId)

    private val refRegex = Regex("""J55-([0-9a-zA-Z]{6})-([A-Za-z0-9_]+(?:-[A-Za-z0-9_]+)*)""")

    fun findRef(text: String): Ref? = refRegex.find(text)?.let { Ref(it.groupValues[1].lowercase(), it.groupValues[2]) }

    /** Finds the recording a reply belongs to. */
    fun match(ref: Ref?, recordings: List<Recording>): Recording? =
        ref?.let { rf -> recordings.firstOrNull { shortId(it.id) == rf.shortId } }

    fun transcript(r: Recording, max: Int = MAX_TRANSCRIPT_CHARS): String {
        val full = Exporter.paragraphs(r).joinToString("\n") { "[${Exporter.clock(it.startMs)}] ${r.speakerName(it.speaker)}: ${it.text}" }
        return if (full.length <= max) full else full.take(max).substringBeforeLast('\n') + "\n[The transcript is cut here because it's very long.]"
    }

    private fun vocabLine(vocabulary: String): String =
        vocabulary.split(',', '\n').map { it.trim() }.filter { it.isNotEmpty() }.joinToString(", ")

    /** The message handed to Muse for one summary. */
    fun summaryRequest(r: Recording, t: Template, vocabulary: String = "", tz: TimeZone = TimeZone.getDefault()): String = buildString {
        val ref = refFor(r, t.id)
        append("$ref\n")
        append("Please summarize this recording from my J55 One recorder.\n\n")
        append("What I want: ").append(t.name).append(". ").append(t.prompt.trim()).append("\n\n")
        append("Please answer in this layout, keeping the headings exactly as written, so my recorder app can file it:\n\n")
        append("$ref\n")
        append("## Title\nA short title, under ten words.\n\n")
        append("## Summary\nThe write-up, in Markdown.\n\n")
        append("## Key points\n- One line each.\n\n")
        append("## Action items\n- [ ] What to do | who | when (leave out who or when if nobody said; write \"None\" if there aren't any)\n\n")
        append("## Mind map\n- Main topic\n  - Subtopic\n    - Detail\n\n")
        append("Only use what's in the transcript. If something is unclear, say so instead of guessing.\n\n")
        append("Recorded: ").append(Exporter.span(r, tz))
        append(". Length: ").append(Exporter.clock(r.durationMs)).append(".\n")
        val named = r.speakers.filter { r.speakerNames[it]?.isNotBlank() == true }
        if (named.isNotEmpty()) append("Speakers: ").append(named.joinToString(", ") { r.speakerName(it) }).append(".\n")
        if (r.speakers.size > 1) append("Speaker labels come from voice matching on my phone and can be off now and then.\n")
        vocabLine(vocabulary).takeIf { it.isNotEmpty() }?.let { append("Spell these the way I do: ").append(it).append(".\n") }
        if (r.highlights.isNotEmpty()) {
            append("Moments I marked as important: ")
            append(r.highlights.joinToString(", ") { Exporter.clock(it.atMs) + if (it.label.isNotBlank()) " (${it.label})" else "" })
            append(".\n")
        }
        if (r.notes.isNotEmpty()) {
            append("Notes I typed while recording:\n")
            r.notes.forEach { append("[").append(Exporter.clock(it.atMs)).append("] ").append(it.text.trim()).append('\n') }
        }
        append("\nTranscript:\n").append(transcript(r)).append('\n')
    }

    /** The message handed to Muse for a question across recordings, with the passages J55 One found. */
    fun askRequest(question: String, passages: List<Passage>, tz: TimeZone = TimeZone.getDefault()): String = buildString {
        append("Please answer my question using only these passages from my recordings. ")
        append("Cite the passages you used like [R1]. If they don't hold the answer, say so.\n\n")
        append("Question: ").append(question.trim()).append("\n\n")
        passages.forEach { p ->
            append("[R").append(p.ref).append("] ").append(p.title).append(", ")
            append(Exporter.date(p.date, "MMM d yyyy", tz)).append(", at ").append(Exporter.clock(p.startMs)).append(":\n")
            append(p.text.trim()).append("\n\n")
        }
    }

    /**
     * Splits a long request into messages of at most [maxChars], for a chat box that takes less than a whole
     * transcript. Each part says which part it is; only the last asks for the answer.
     */
    fun split(request: String, maxChars: Int): List<String> {
        if (request.length <= maxChars) return listOf(request)
        val head = request.substringBefore("\nTranscript:\n", request)
        val body = request.substringAfter("\nTranscript:\n", "")
        val room = (maxChars - 400).coerceAtLeast(2_000)
        val chunks = mutableListOf<String>()
        var rest = body
        while (rest.isNotEmpty()) {
            if (rest.length <= room) { chunks += rest; break }
            val cut = rest.lastIndexOf('\n', room).takeIf { it > room / 2 } ?: room
            chunks += rest.substring(0, cut)
            rest = rest.substring(cut).trimStart('\n')
        }
        val n = chunks.size + 1
        val ref = findRef(request)?.toString().orEmpty()
        val parts = chunks.mapIndexed { i, c ->
            "$ref part ${i + 1} of $n. This is part of a transcript I'll ask you to summarize at the end. " +
                "Just reply \"got it\" for now.\n\nTranscript (part ${i + 1}):\n$c"
        }
        return parts + "$ref part $n of $n. That's the whole transcript. Now please do this:\n\n$head"
    }

    // ---- Reading Muse's answer --------------------------------------------------------------------

    private enum class Part { TITLE, SUMMARY, KEY_POINTS, ACTIONS, MIND }

    private fun headingOf(line: String): Part? {
        val t = line.trim().trimStart('#').trim().trim('*', '_').trim().trimEnd(':').trim().trim('*', '_').trim().lowercase()
        if (t.length > 20) return null
        return when (t) {
            "title" -> Part.TITLE
            "summary", "overview", "write-up", "write up" -> Part.SUMMARY
            "key points", "main points", "highlights", "key takeaways", "takeaways" -> Part.KEY_POINTS
            "action items", "actions", "to-dos", "to dos", "todo", "to do", "next steps" -> Part.ACTIONS
            "mind map", "mindmap" -> Part.MIND
            else -> null
        }
    }

    /** "Title: …" or "**Title:** …" on one line. */
    private val inlineTitle = Regex("""^[#*_\s]*title[*_\s]*:[*_\s]*(\S.*)$""", RegexOption.IGNORE_CASE)

    private val bullet = Regex("""^(\s*)(?:[-*•+]|\d+[.)])\s+(.*)$""")

    private fun clean(s: String) = s.replace("**", "").replace("__", "").replace("\\", "").trim()

    private fun isNone(s: String) = s.trim().trimEnd('.').lowercase() in setOf("none", "n/a", "no action items", "nothing")

    fun parse(text: String): Reply {
        val lines = text.replace("\r\n", "\n").replace('\r', '\n').lines()
        val ref = findRef(text)
        val parts = linkedMapOf<Part, MutableList<String>>()
        var cur: Part? = null
        val loose = mutableListOf<String>()
        for (line in lines) {
            val inline = inlineTitle.find(line)
            if (inline != null) {
                parts.getOrPut(Part.TITLE) { mutableListOf() }.add(0, inline.groupValues[1])
                cur = null
                continue
            }
            val h = headingOf(line)
            if (h != null) { cur = h; parts.getOrPut(h) { mutableListOf() }; continue }
            if (ref != null && line.trim().trim('*', '`', '_').trim() == ref.toString()) continue
            if (cur == null) loose += line else parts.getValue(cur) += line
        }
        if (parts.isEmpty()) {
            return Reply(ref, "", loose.joinToString("\n").trim(), emptyList(), emptyList(), null)
        }
        val title = parts[Part.TITLE].orEmpty().firstOrNull { it.isNotBlank() }?.let { clean(it.trim().trimStart('#')).trim('"') }.orEmpty()
        val summary = parts[Part.SUMMARY].orEmpty().joinToString("\n").trim()
        val points = parts[Part.KEY_POINTS].orEmpty().mapNotNull { bullet.find(it)?.groupValues?.get(2)?.let(::clean) }
            .filter { it.isNotEmpty() && !isNone(it) }
        val actions = parts[Part.ACTIONS].orEmpty().mapNotNull { line ->
            val body = bullet.find(line)?.groupValues?.get(2) ?: return@mapNotNull null
            val noBox = body.replace(Regex("""^\[[ xX]?]\s*"""), "")
            if (isNone(noBox)) return@mapNotNull null
            val cells = noBox.split('|').map { clean(it) }
            ActionItem(cells[0], cells.getOrElse(1) { "" }.takeUnless { isNone(it) || it == "who" }.orEmpty(),
                cells.getOrElse(2) { "" }.takeUnless { isNone(it) || it == "when" }.orEmpty())
        }.filter { it.text.isNotEmpty() }
        val mind = mindMap(parts[Part.MIND].orEmpty(), title)
        val md = summary.ifEmpty { loose.joinToString("\n").trim() }
        return Reply(ref, title, md, points, actions, mind)
    }

    private class Node(val label: String, val depth: Int) { val kids = mutableListOf<Node>() }

    private fun Node.toMind(): MindNode = MindNode(label, kids.map { it.toMind() })

    /** Reads an indented bullet list into a tree. Several top-level bullets hang off the title. */
    fun mindMap(lines: List<String>, title: String = ""): MindNode? {
        val roots = mutableListOf<Node>()
        val stack = ArrayDeque<Node>()
        for (line in lines) {
            val m = bullet.find(line.replace("\t", "    ")) ?: continue
            val depth = m.groupValues[1].length
            val label = clean(m.groupValues[2])
            if (label.isEmpty()) continue
            val n = Node(label, depth)
            while (stack.isNotEmpty() && stack.last().depth >= depth) stack.removeLast()
            if (stack.isEmpty()) roots += n else stack.last().kids += n
            stack.addLast(n)
        }
        return when {
            roots.isEmpty() -> null
            roots.size == 1 -> roots[0].toMind()
            else -> MindNode(title.ifBlank { "Overview" }, roots.map { it.toMind() })
        }
    }

    /** Files Muse's answer on its recording: a new summary, and a better title unless you named it yourself. */
    fun apply(r: Recording, reply: Reply, now: Long = System.currentTimeMillis()): Recording {
        val templateId = reply.ref?.templateId ?: r.pendingSummary.ifBlank { r.template }
        val sum = reply.toSummary(templateId, now)
        val list = r.summaries.filterNot { it.template == templateId && it.model == "Muse" && it.markdown == sum.markdown } + sum
        var next = r.copy(summaries = list, selectedSummary = list.lastIndex, pendingSummary = "", sentToMuseAt = 0)
        if (!r.titleEdited && reply.title.isNotBlank()) next = next.copy(title = reply.title.take(90))
        return next.copy(stage = com.jondude.j55one.data.Stage.DONE, stageDetail = "", progress = -1f)
    }
}
