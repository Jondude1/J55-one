package com.jondude.j55one.audio

import java.io.File
import java.io.InputStream

/**
 * Recordings are AAC in ADTS frames. Every frame stands on its own, so a file cut short by a crash still plays,
 * and pieces recorded on different microphones join by simply putting one after the other.
 */
object Adts {
    private val RATES = intArrayOf(96000, 88200, 64000, 48000, 44100, 32000, 24000, 22050, 16000, 12000, 11025, 8000, 7350)

    data class Info(val frames: Long, val sampleRate: Int, val durationMs: Long, val validBytes: Long)

    /** Walks the frames and reports how long the audio is. Stops at the first broken frame. */
    fun scan(input: InputStream): Info {
        val header = ByteArray(7)
        var frames = 0L
        var rate = 0
        var valid = 0L
        val buf = input.buffered(64 * 1024)
        while (true) {
            if (!readFully(buf, header, 7)) break
            val b0 = header[0].toInt() and 0xFF
            val b1 = header[1].toInt() and 0xFF
            if (b0 != 0xFF || (b1 and 0xF0) != 0xF0) break
            val rateIdx = (header[2].toInt() and 0x3C) shr 2
            if (rateIdx >= RATES.size) break
            val len = ((header[3].toInt() and 0x03) shl 11) or ((header[4].toInt() and 0xFF) shl 3) or ((header[5].toInt() and 0xE0) shr 5)
            if (len < 7) break
            val rest = len - 7L
            if (skipFully(buf, rest) != rest) break
            val blocks = (header[6].toInt() and 0x03) + 1
            frames += blocks
            rate = RATES[rateIdx]
            valid += len
        }
        val ms = if (rate > 0) frames * 1024L * 1000L / rate else 0L
        return Info(frames, rate, ms, valid)
    }

    fun scan(f: File): Info = if (f.exists()) f.inputStream().use { scan(it) } else Info(0, 0, 0, 0)

    /** Joins pieces into [out], keeping only whole frames from each. Returns the total length in ms. */
    fun concat(parts: List<File>, out: File): Long {
        val tmp = File(out.parentFile, out.name + ".joining")
        tmp.outputStream().buffered().use { o ->
            for (p in parts) {
                if (!p.exists() || p.length() == 0L) continue
                val ok = scan(p).validBytes
                p.inputStream().buffered().use { input ->
                    var left = ok
                    val b = ByteArray(64 * 1024)
                    while (left > 0) {
                        val n = input.read(b, 0, minOf(b.size.toLong(), left).toInt())
                        if (n < 0) break
                        o.write(b, 0, n)
                        left -= n
                    }
                }
            }
        }
        if (!tmp.renameTo(out)) { out.delete(); tmp.renameTo(out) }
        return scan(out).durationMs
    }

    private fun readFully(i: InputStream, b: ByteArray, n: Int): Boolean {
        var off = 0
        while (off < n) {
            val r = i.read(b, off, n - off)
            if (r < 0) return false
            off += r
        }
        return true
    }

    private fun skipFully(i: InputStream, n: Long): Long {
        var left = n
        val tmp = ByteArray(8192)
        while (left > 0) {
            val r = i.read(tmp, 0, minOf(tmp.size.toLong(), left).toInt())
            if (r < 0) break
            left -= r
        }
        return n - left
    }
}
