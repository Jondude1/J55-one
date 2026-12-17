package com.jondude.j55one.asr

import com.jondude.j55one.data.Segment
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.SpeakerEmbeddingExtractor
import com.k2fsa.sherpa.onnx.SpeakerEmbeddingExtractorConfig
import com.k2fsa.sherpa.onnx.SpeechSegment
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig
import java.io.File

/**
 * Turns a recording into a transcript with speakers, entirely on the phone:
 * voice activity detection finds each stretch of speech, Whisper writes it down,
 * and a voice print of each stretch sorts it into speakers.
 */
class Transcriber(root: File, threads: Int = defaultThreads()) : AutoCloseable {
    private val f = { name: String -> ModelFiles.file(root, name).absolutePath }

    private val recognizer = OfflineRecognizer(
        null,
        OfflineRecognizerConfig(
            featConfig = FeatureConfig(sampleRate = PcmDecoder.RATE, featureDim = 80, dither = 0f),
            modelConfig = OfflineModelConfig(
                whisper = OfflineWhisperModelConfig(
                    encoder = f("whisper-encoder.onnx"),
                    decoder = f("whisper-decoder.onnx"),
                    language = "en",
                    task = "transcribe",
                ),
                tokens = f("whisper-tokens.txt"),
                numThreads = threads,
                modelType = "whisper",
            ),
            decodingMethod = "greedy_search",
        ),
    )

    private val vad = Vad(
        null,
        VadModelConfig(
            sileroVadModelConfig = SileroVadModelConfig(
                model = f("silero_vad.onnx"),
                threshold = 0.5f,
                minSilenceDuration = 0.5f,
                minSpeechDuration = 0.25f,
                windowSize = WINDOW,
                maxSpeechDuration = 20f,
            ),
            sampleRate = PcmDecoder.RATE,
            numThreads = 1,
        ),
    )

    private val voices = SpeakerEmbeddingExtractor(
        null,
        SpeakerEmbeddingExtractorConfig(model = f("speaker-embedding.onnx"), numThreads = threads),
    )

    private class Piece(val startMs: Long, val endMs: Long, val text: String, val print: FloatArray?)

    /** [onProgress] gets 0..1 and how far into the recording it is. */
    fun run(audio: File, totalMs: Long, isStopped: () -> Boolean, onProgress: (Float, Long) -> Unit): List<Segment> {
        val pieces = mutableListOf<Piece>()
        val pending = FloatArray(WINDOW)
        var filled = 0
        fun drain() {
            while (!vad.empty()) {
                val seg = vad.front()
                vad.pop()
                transcribe(seg)?.let { p ->
                    pieces += p
                    if (totalMs > 0) onProgress((p.endMs.toFloat() / totalMs).coerceIn(0f, 1f), p.endMs)
                }
            }
        }
        PcmDecoder.decode(audio, isStopped) { chunk ->
            var i = 0
            while (i < chunk.size) {
                val n = minOf(WINDOW - filled, chunk.size - i)
                System.arraycopy(chunk, i, pending, filled, n)
                filled += n; i += n
                if (filled == WINDOW) { vad.acceptWaveform(pending.copyOf()); filled = 0; drain() }
            }
        }
        if (isStopped()) return emptyList()
        if (filled > 0) vad.acceptWaveform(pending.copyOf(filled))
        vad.flush()
        drain()

        val withPrint = pieces.withIndex().filter { it.value.print != null }
        val labels = SpeakerClusters.assign(
            withPrint.map { it.value.print!! },
            withPrint.map { it.value.endMs - it.value.startMs },
        )
        val byIndex = HashMap<Int, Int>()
        withPrint.forEachIndexed { k, iv -> byIndex[iv.index] = labels[k] }
        val speakers = SpeakerClusters.fill(pieces.indices.map { byIndex[it] })
        return pieces.mapIndexed { i, p -> Segment(p.startMs, p.endMs, speakers[i], p.text) }
    }

    private fun transcribe(seg: SpeechSegment): Piece? {
        val samples = seg.samples
        if (samples.size < PcmDecoder.RATE / 5) return null
        val startMs = seg.start * 1000 / PcmDecoder.RATE
        val endMs = startMs + samples.size * 1000L / PcmDecoder.RATE
        val stream = recognizer.createStream()
        val text = try {
            stream.acceptWaveform(samples, PcmDecoder.RATE)
            recognizer.decode(stream)
            cleanText(recognizer.getResult(stream).text)
        } finally {
            stream.release()
        }
        if (text.isEmpty()) return null
        val print = if (samples.size >= PcmDecoder.RATE) voicePrint(samples) else null
        return Piece(startMs, endMs, text, print)
    }

    private fun voicePrint(samples: FloatArray): FloatArray? {
        val s = voices.createStream()
        return try {
            s.acceptWaveform(samples, PcmDecoder.RATE)
            s.inputFinished()
            if (voices.isReady(s)) voices.compute(s) else null
        } finally {
            s.release()
        }
    }

    override fun close() {
        recognizer.release()
        vad.release()
        voices.release()
    }

    companion object {
        const val WINDOW = 512

        fun defaultThreads() = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 4)

        private val noise = Regex("""\[[^\]]*]|\([^)]*\)|♪+""")

        /** Whisper writes sound tags like "[BLANK_AUDIO]" or "(music)" for silence; those aren't speech. */
        fun cleanText(raw: String): String = raw.replace(noise, " ").replace(Regex("\\s+"), " ").trim()
    }
}
