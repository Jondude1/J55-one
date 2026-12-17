package com.jondude.j55one.data

import kotlin.math.ln

/** A piece of a transcript that can back up an answer. */
data class Passage(
    val ref: Int,
    val recordingId: String,
    val title: String,
    val date: Long,
    val startMs: Long,
    val text: String,
)

/**
 * Finds the parts of your recordings that best match a question, so Ask can answer from them
 * (and so the library search box finds words that were said, not just titles).
 */
object Search {
    private val stop = setOf(
        "the", "a", "an", "and", "or", "but", "of", "to", "in", "on", "for", "with", "at", "by", "from", "is", "are",
        "was", "were", "be", "been", "it", "this", "that", "what", "which", "who", "whom", "when", "where", "why", "how",
        "did", "do", "does", "i", "you", "we", "they", "he", "she", "my", "our", "your", "me", "us", "about", "any",
        "there", "said", "say", "tell", "can", "could", "would", "should", "have", "has", "had", "so", "if", "all",
    )

    fun words(s: String): List<String> =
        Regex("[\\p{L}\\p{N}']+").findAll(s.lowercase()).map { it.value.trim('\'') }.filter { it.length > 1 && it !in stop }.toList()

    /** Splits a transcript into overlapping windows of about [size] characters, each starting at a segment. */
    fun chunks(r: Recording, size: Int = 900): List<Pair<Long, String>> {
        val out = mutableListOf<Pair<Long, String>>()
        val segs = r.segments
        var i = 0
        while (i < segs.size) {
            val start = segs[i].startMs
            val sb = StringBuilder()
            var j = i
            while (j < segs.size && sb.length < size) {
                sb.append(r.speakerName(segs[j].speaker)).append(": ").append(segs[j].text.trim()).append('\n')
                j++
            }
            out += start to sb.toString().trim()
            if (j >= segs.size) break
            i = maxOf(i + 1, i + (j - i) * 2 / 3)
        }
        val s = r.summary
        if (s != null && s.markdown.isNotBlank()) out += -1L to ("Summary: " + Exporter.stripMarkdown(s.markdown)).take(size * 2)
        return out
    }

    /** BM25 over every chunk of every finished recording; returns the best [limit], numbered for citing. */
    fun rank(question: String, recordings: List<Recording>, limit: Int = 12): List<Passage> {
        val q = words(question).distinct()
        data class Doc(val r: Recording, val start: Long, val text: String, val terms: List<String>)
        val docs = recordings.filter { it.segments.isNotEmpty() || it.summary != null }.flatMap { r ->
            chunks(r).map { (st, t) -> Doc(r, st, t, words(t)) }
        }
        if (docs.isEmpty()) return emptyList()
        val scored: List<Pair<Doc, Double>> = if (q.isEmpty()) {
            docs.map { it to 0.0 }
        } else {
            val n = docs.size.toDouble()
            val avg = docs.sumOf { it.terms.size }.toDouble() / n
            val df = q.associateWith { term -> docs.count { term in it.terms }.toDouble() }
            docs.map { d ->
                val len = d.terms.size.toDouble()
                val tf = d.terms.groupingBy { it }.eachCount()
                var score = 0.0
                for (term in q) {
                    val f = (tf[term] ?: 0).toDouble()
                    if (f == 0.0) continue
                    val idf = ln(1 + (n - df[term]!! + 0.5) / (df[term]!! + 0.5))
                    score += idf * (f * 2.2) / (f + 1.2 * (0.25 + 0.75 * len / avg))
                }
                if (d.r.title.lowercase().let { t -> q.any { it in t } }) score += 0.5
                d to score
            }
        }
        val picked = if (q.isEmpty()) {
            // No useful words (e.g. "what happened?"): take the newest summaries.
            scored.filter { it.first.start == -1L }.sortedByDescending { it.first.r.startedAt }.take(limit)
        } else scored.filter { it.second > 0 }.sortedByDescending { it.second }.take(limit)
        return picked.mapIndexed { i, (d, _) -> Passage(i + 1, d.r.id, d.r.title, d.r.startedAt, d.start.coerceAtLeast(0), d.text) }
    }

    /** Library search: title, summary and transcript, newest first. */
    fun filter(query: String, recordings: List<Recording>): List<Recording> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return recordings
        return recordings.filter { r ->
            r.title.lowercase().contains(q) ||
                r.summary?.markdown?.lowercase()?.contains(q) == true ||
                r.segments.any { it.text.lowercase().contains(q) } ||
                r.notes.any { it.text.lowercase().contains(q) }
        }
    }
}
