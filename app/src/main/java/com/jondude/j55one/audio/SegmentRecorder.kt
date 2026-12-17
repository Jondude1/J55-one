package com.jondude.j55one.audio

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.MediaRecorder
import java.io.File

/**
 * Records AAC into numbered pieces. A new piece starts whenever the microphone changes
 * (earbuds drop out, so the phone takes over); at the end the pieces are joined into one file.
 */
class SegmentRecorder(private val ctx: Context, private val dir: File) {
    private var mr: MediaRecorder? = null
    val parts = mutableListOf<File>()

    companion object {
        // One rate for every piece so they join cleanly. Plenty for speech; about 22 MB an hour.
        const val SAMPLE_RATE = 24_000
        const val BIT_RATE = 48_000

        fun partsIn(dir: File): List<File> =
            dir.listFiles { f -> f.name.startsWith("part_") && f.name.endsWith(".aac") }?.sortedBy { it.name }.orEmpty()
    }

    val active get() = mr != null

    fun startPart(source: Int, preferred: AudioDeviceInfo?) {
        stopPart()
        val existing = partsIn(dir)
        if (parts.isEmpty()) parts += existing
        val f = File(dir, "part_%03d.aac".format(parts.size))
        val r = MediaRecorder(ctx)
        try {
            r.setAudioSource(source)
            r.setOutputFormat(MediaRecorder.OutputFormat.AAC_ADTS)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioChannels(1)
            r.setAudioSamplingRate(SAMPLE_RATE)
            r.setAudioEncodingBitRate(BIT_RATE)
            r.setOutputFile(f.absolutePath)
            if (preferred != null) r.setPreferredDevice(preferred)
            r.prepare()
            r.start()
        } catch (e: Exception) {
            r.release()
            f.delete()
            throw e
        }
        mr = r
        parts += f
    }

    fun pause() { runCatching { mr?.pause() } }
    fun resume() { runCatching { mr?.resume() } }

    fun stopPart() {
        val r = mr ?: return
        runCatching { r.stop() }
        r.release()
        mr = null
    }

    /** 0..1, loudness since the last call. */
    fun level(): Float {
        val a = runCatching { mr?.maxAmplitude ?: 0 }.getOrDefault(0)
        if (a <= 0) return 0f
        val db = 20 * kotlin.math.log10(a / 32767.0)
        return ((db + 50) / 50).toFloat().coerceIn(0f, 1f)
    }

    /** Joins every piece into [out] and removes the pieces. Returns the length in ms. */
    fun finish(out: File): Long {
        stopPart()
        val all = (parts + partsIn(dir)).distinct().sortedBy { it.name }
        val ms = Adts.concat(all, out)
        if (out.exists() && out.length() > 0) all.forEach { it.delete() }
        parts.clear()
        return ms
    }
}
