package com.jondude.j55one.asr

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.File
import java.io.IOException
import java.nio.ByteOrder

/** Decodes a recording (AAC or any audio Android can play) into 16 kHz mono floats, a chunk at a time. */
object PcmDecoder {
    const val RATE = 16_000

    fun decode(file: File, isStopped: () -> Boolean = { false }, onChunk: (FloatArray) -> Unit) {
        val ex = MediaExtractor()
        ex.setDataSource(file.path)
        val track = (0 until ex.trackCount).firstOrNull {
            ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
        } ?: run { ex.release(); throw IOException("No audio in ${file.name}") }
        ex.selectTrack(track)
        val fmt = ex.getTrackFormat(track)
        val codec = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME)!!)
        try {
            codec.configure(fmt, null, null, 0)
            codec.start()
            var channels = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var floatPcm = false
            var rs = Resampler(fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE), RATE)
            val info = MediaCodec.BufferInfo()
            var inDone = false
            while (!isStopped()) {
                if (!inDone) {
                    val i = codec.dequeueInputBuffer(10_000)
                    if (i >= 0) {
                        val buf = codec.getInputBuffer(i)!!
                        val n = ex.readSampleData(buf, 0)
                        if (n < 0) {
                            codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inDone = true
                        } else {
                            codec.queueInputBuffer(i, 0, n, ex.sampleTime, 0)
                            ex.advance()
                        }
                    }
                }
                val o = codec.dequeueOutputBuffer(info, 10_000)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val f = codec.outputFormat
                    channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    floatPcm = f.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                        f.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                    rs = Resampler(f.getInteger(MediaFormat.KEY_SAMPLE_RATE), RATE)
                } else if (o >= 0) {
                    val b = codec.getOutputBuffer(o)!!.order(ByteOrder.LITTLE_ENDIAN)
                    b.position(info.offset)
                    b.limit(info.offset + info.size)
                    val mono = if (floatPcm) {
                        val fb = b.asFloatBuffer()
                        FloatArray(fb.remaining() / channels) { f -> var s = 0f; for (c in 0 until channels) s += fb.get(f * channels + c); s / channels }
                    } else {
                        val sb = b.asShortBuffer()
                        FloatArray(sb.remaining() / channels) { f -> var s = 0f; for (c in 0 until channels) s += sb.get(f * channels + c); s / channels / 32768f }
                    }
                    codec.releaseOutputBuffer(o, false)
                    if (mono.isNotEmpty()) onChunk(rs.process(mono))
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
            }
        } finally {
            runCatching { codec.stop() }
            codec.release()
            ex.release()
        }
    }
}
