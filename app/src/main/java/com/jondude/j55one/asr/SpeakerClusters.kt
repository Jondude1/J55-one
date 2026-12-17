package com.jondude.j55one.asr

import kotlin.math.sqrt

/**
 * Groups voice prints into speakers. Each stretch of speech gives one voice print; stretches whose prints
 * point the same way belong to the same person. Pure Kotlin, so it's tested without a phone.
 */
object SpeakerClusters {
    const val THRESHOLD = 0.5f

    fun unit(v: FloatArray): FloatArray {
        val n = sqrt(v.fold(0f) { a, x -> a + x * x }).takeIf { it > 0f } ?: 1f
        return FloatArray(v.size) { v[it] / n }
    }

    fun cosine(a: FloatArray, b: FloatArray): Float {
        var d = 0f; var na = 0f; var nb = 0f
        for (i in a.indices) { d += a[i] * b[i]; na += a[i] * a[i]; nb += b[i] * b[i] }
        return if (na == 0f || nb == 0f) 0f else d / sqrt(na * nb)
    }

    private class Cluster(val sum: FloatArray, var weight: Float, var ms: Long, val members: MutableList<Int>) {
        fun centroid() = unit(sum)
        fun absorb(o: Cluster) { for (i in sum.indices) sum[i] += o.sum[i]; weight += o.weight; ms += o.ms; members += o.members }
    }

    /**
     * Returns a speaker number for each voice print, numbered in the order people first speak.
     * [durationsMs] weighs longer stretches more. Tiny groups (under [minSpeakerMs]) join the closest real speaker.
     */
    fun assign(
        prints: List<FloatArray>,
        durationsMs: List<Long>,
        threshold: Float = THRESHOLD,
        maxSpeakers: Int = 8,
        minSpeakerMs: Long = 4_000,
    ): IntArray {
        require(prints.size == durationsMs.size)
        if (prints.isEmpty()) return IntArray(0)
        val clusters = mutableListOf<Cluster>()
        prints.forEachIndexed { idx, raw ->
            val v = unit(raw)
            val w = (durationsMs[idx] / 1000f).coerceIn(0.5f, 20f)
            val best = clusters.withIndex().maxByOrNull { cosine(it.value.centroid(), v) }
            val sim = best?.let { cosine(it.value.centroid(), v) } ?: -1f
            if (best != null && (sim >= threshold || clusters.size >= maxSpeakers)) {
                val c = best.value
                for (i in v.indices) c.sum[i] += v[i] * w
                c.weight += w; c.ms += durationsMs[idx]; c.members += idx
            } else {
                clusters += Cluster(FloatArray(v.size) { v[it] * w }, w, durationsMs[idx], mutableListOf(idx))
            }
        }
        // Centroids drift as people keep talking, so join groups that ended up sounding alike.
        while (clusters.size > 1) {
            var bi = -1; var bj = -1; var bs = -1f
            for (i in clusters.indices) for (j in i + 1 until clusters.size) {
                val s = cosine(clusters[i].centroid(), clusters[j].centroid())
                if (s > bs) { bs = s; bi = i; bj = j }
            }
            if (bs < threshold) break
            clusters[bi].absorb(clusters.removeAt(bj))
        }
        // A few seconds of a "new voice" is nearly always noise or a cough: give it to the closest real speaker.
        val real = clusters.filter { it.ms >= minSpeakerMs }
        if (real.isNotEmpty()) {
            clusters.filter { it.ms < minSpeakerMs }.forEach { small ->
                val c = small.centroid()
                real.maxBy { cosine(it.centroid(), c) }.absorb(small)
                clusters.remove(small)
            }
        }
        val label = IntArray(prints.size)
        clusters.forEachIndexed { k, c -> c.members.forEach { label[it] = k } }
        // Renumber by who spoke first.
        val order = LinkedHashMap<Int, Int>()
        label.forEach { if (it !in order) order[it] = order.size }
        return IntArray(label.size) { order.getValue(label[it]) }
    }

    /** Stretches too short to fingerprint (null) take the speaker before them, or after them at the start. */
    fun fill(labels: List<Int?>): List<Int> {
        val firstKnown = labels.firstOrNull { it != null } ?: 0
        var last = firstKnown
        return labels.map { l -> (l ?: last).also { last = it } }
    }
}
