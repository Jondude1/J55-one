package com.jondude.j55one.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Turns a recording into text people can keep: Markdown, plain text, subtitles, and the vault note. */
object Exporter {

    fun clock(ms: Long): String {
        val s = (ms / 1000).coerceAtLeast(0)
        val h = s / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
    }

    /**
     * Start and stop on one line, like "Thu, Dec 17 2026, 11:50 AM to 12:42 PM".
     * The stop carries its own date when it's on a later day. Still recording reads "started at …".
     */
    fun span(r: Recording, tz: TimeZone = TimeZone.getDefault(), dateFmt: String = "EEE, MMM d yyyy", timeFmt: String = "h:mm a"): String {
        val start = date(r.startedAt, "$dateFmt, $timeFmt", tz)
        val end = r.stoppedAt
        if (end <= 0) return "started $start"
        val sameDay = date(r.startedAt, "yyyyMMdd", tz) == date(end, "yyyyMMdd", tz)
        return start + " to " + if (sameDay) date(end, timeFmt, tz) else date(end, "$dateFmt, $timeFmt", tz)
    }

    fun srtTime(ms: Long): String {
        val t = ms.coerceAtLeast(0)
        return "%02d:%02d:%02d,%03d".format(t / 3_600_000, (t / 60_000) % 60, (t / 1000) % 60, t % 1000)
    }

    fun srt(r: Recording): String = buildString {
        r.segments.forEachIndexed { i, s ->
            append(i + 1).append('\n')
            append(srtTime(s.startMs)).append(" --> ").append(srtTime(s.endMs)).append('\n')
            append(r.speakerName(s.speaker)).append(": ").append(s.text.trim()).append("\n\n")
        }
    }

    /** Consecutive lines from the same speaker read better as one paragraph. */
    fun paragraphs(r: Recording): List<Segment> {
        val out = mutableListOf<Segment>()
        for (s in r.segments) {
            val last = out.lastOrNull()
            if (last != null && last.speaker == s.speaker && s.startMs - last.endMs < 4_000 && last.text.length < 900) {
                out[out.lastIndex] = last.copy(endMs = s.endMs, text = last.text.trim() + " " + s.text.trim())
            } else out += s.copy(text = s.text.trim())
        }
        return out
    }

    fun transcriptText(r: Recording): String = paragraphs(r).joinToString("\n\n") {
        "[${clock(it.startMs)}] ${r.speakerName(it.speaker)}: ${it.text}"
    }

    fun date(ms: Long, pattern: String = "yyyy-MM-dd HH:mm", tz: TimeZone = TimeZone.getDefault()): String =
        SimpleDateFormat(pattern, Locale.US).apply { timeZone = tz }.format(Date(ms))

    private fun mindLines(n: MindNode, depth: Int, sb: StringBuilder) {
        sb.append("  ".repeat(depth)).append("- ").append(n.label).append('\n')
        n.children.forEach { mindLines(it, depth + 1, sb) }
    }

    /** The full write-up: summary, action items, marks, notes and the transcript. Also what goes in the vault. */
    fun markdown(r: Recording, templateName: String = "", tz: TimeZone = TimeZone.getDefault(), frontMatter: Boolean = false): String =
        buildString {
            val s = r.summary
            if (frontMatter) {
                append("---\n")
                append("title: \"").append(r.title.replace("\"", "'")).append("\"\n")
                append("date: ").append(date(r.startedAt, "yyyy-MM-dd'T'HH:mm", tz)).append('\n')
                append("started: ").append(date(r.startedAt, "yyyy-MM-dd'T'HH:mm:ss", tz)).append('\n')
                if (r.stoppedAt > 0) append("stopped: ").append(date(r.stoppedAt, "yyyy-MM-dd'T'HH:mm:ss", tz)).append('\n')
                append("duration: ").append(clock(r.durationMs)).append('\n')
                if (r.speakers.isNotEmpty()) append("speakers: [").append(r.speakers.joinToString(", ") { "\"" + r.speakerName(it).replace("\"", "'") + "\"" }).append("]\n")
                if (templateName.isNotBlank()) append("template: \"").append(templateName).append("\"\n")
                append("source: J55 One\n")
                append("tags: [j55-one, recording]\n")
                append("---\n\n")
            }
            append("# ").append(r.title).append("\n\n")
            append("*").append(span(r, tz, "EEEE, MMMM d, yyyy")).append(" · ").append(clock(r.durationMs)).append("*\n\n")
            if (s != null) {
                if (s.markdown.isNotBlank()) append(s.markdown.trim()).append("\n\n")
                if (s.actionItems.isNotEmpty()) {
                    append("## Action items\n\n")
                    s.actionItems.forEach { a ->
                        append("- [ ] ").append(a.text)
                        val extra = listOf(a.owner, a.due).filter { it.isNotBlank() }
                        if (extra.isNotEmpty()) append(" (").append(extra.joinToString(", ")).append(")")
                        append('\n')
                    }
                    append('\n')
                }
                if (s.keyPoints.isNotEmpty() && !s.markdown.contains("Key points", ignoreCase = true)) {
                    append("## Key points\n\n")
                    s.keyPoints.forEach { append("- ").append(it).append('\n') }
                    append('\n')
                }
                s.mindMap?.let { m ->
                    append("## Mind map\n\n")
                    val sb = StringBuilder(); mindLines(m, 0, sb); append(sb).append('\n')
                }
            }
            if (r.highlights.isNotEmpty()) {
                append("## Marked moments\n\n")
                r.highlights.forEach { h ->
                    append("- ").append(clock(h.atMs))
                    val said = r.segments.firstOrNull { h.atMs in it.startMs..(it.endMs + 1500) }
                        ?: r.segments.lastOrNull { it.startMs <= h.atMs }
                    if (h.label.isNotBlank()) append(" ").append(h.label)
                    if (said != null) append(" — \"").append(said.text.trim().take(160)).append("\"")
                    append('\n')
                }
                append('\n')
            }
            if (r.notes.isNotEmpty()) {
                append("## Notes taken during\n\n")
                r.notes.forEach { append("- ").append(clock(it.atMs)).append(" ").append(it.text).append('\n') }
                append('\n')
            }
            if (r.segments.isNotEmpty()) {
                append("## Transcript\n\n")
                paragraphs(r).forEach {
                    append("**").append(r.speakerName(it.speaker)).append("** `").append(clock(it.startMs)).append("`  \n")
                    append(it.text).append("\n\n")
                }
            }
        }.trimEnd() + "\n"

    fun plainText(r: Recording): String = buildString {
        append(r.title).append('\n')
        append(span(r)).append(" · ").append(clock(r.durationMs)).append("\n\n")
        r.summary?.let { s ->
            append(stripMarkdown(s.markdown)).append("\n\n")
            if (s.actionItems.isNotEmpty()) {
                append("Action items\n")
                s.actionItems.forEach { append("• ").append(it.text).append('\n') }
                append('\n')
            }
        }
        if (r.segments.isNotEmpty()) append("Transcript\n\n").append(transcriptText(r)).append('\n')
    }

    fun stripMarkdown(md: String): String = md.lines().joinToString("\n") { line ->
        line.replace(Regex("^#{1,6}\\s*"), "")
            .replace(Regex("\\*\\*(.+?)\\*\\*"), "$1")
            .replace(Regex("(?<![*\\w])\\*(?!\\s)(.+?)(?<!\\s)\\*"), "$1")
            .replace(Regex("^\\s*[-*]\\s+\\[[ xX]\\]\\s+"), "• ")
            .replace(Regex("^(\\s*)[-*]\\s+"), "$1• ")
            .replace("`", "")
    }.trim()

    /** A safe vault file name: date, time and title. */
    fun vaultFileName(r: Recording, tz: TimeZone = TimeZone.getDefault()): String {
        val clean = r.title.replace(Regex("[\\\\/:*?\"<>|#^\\[\\]]"), " ").replace(Regex("\\s+"), " ").trim().take(80)
        return date(r.startedAt, "yyyy-MM-dd HHmm", tz) + " " + clean.ifBlank { "Recording" } + ".md"
    }

    /** What the earbuds read back when asked: the point first, then what to do. */
    fun spoken(r: Recording): String = buildString {
        val s = r.summary ?: run { append("${r.title}. There's no summary yet."); return@buildString }
        append(r.title).append(". ")
        val body = s.keyPoints.ifEmpty {
            stripMarkdown(s.markdown).lines().map { it.trim().removePrefix("• ") }.filter { it.length > 3 }.take(6)
        }
        body.take(6).forEach { append(it.trimEnd('.')).append(". ") }
        if (s.actionItems.isNotEmpty()) {
            append("Action items. ")
            s.actionItems.take(8).forEachIndexed { i, a -> append("${i + 1}. ").append(a.text.trimEnd('.')).append(". ") }
        }
    }.trim()
}
