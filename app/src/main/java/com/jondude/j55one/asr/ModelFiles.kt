package com.jondude.j55one.asr

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.TimeUnit

/**
 * The speech models that run on the phone. They come from the sherpa-onnx project's own releases on
 * GitHub the first time they're needed, and live in the app's private storage after that.
 */
object ModelFiles {
    private const val BASE = "https://github.com/k2-fsa/sherpa-onnx/releases/download"

    /** One download. [files] maps a name inside the archive (or "" for a plain file) to the name it's kept under. */
    data class Pack(val id: String, val label: String, val url: String, val bytes: Long, val files: Map<String, String>) {
        val archive get() = url.endsWith(".tar.bz2")
    }

    val WHISPER = Pack(
        "whisper-base.en", "Speech to text (Whisper base, English)",
        "$BASE/asr-models/sherpa-onnx-whisper-base.en.tar.bz2", 208_576_005L,
        mapOf(
            "sherpa-onnx-whisper-base.en/base.en-encoder.int8.onnx" to "whisper-encoder.onnx",
            "sherpa-onnx-whisper-base.en/base.en-decoder.int8.onnx" to "whisper-decoder.onnx",
            "sherpa-onnx-whisper-base.en/base.en-tokens.txt" to "whisper-tokens.txt",
        ),
    )
    val VAD = Pack("silero-vad", "Speech finder", "$BASE/asr-models/silero_vad.onnx", 643_854L, mapOf("" to "silero_vad.onnx"))
    val SPEAKERS = Pack(
        "speakers", "Voice matcher (who's talking)",
        "$BASE/speaker-recongition-models/3dspeaker_speech_eres2net_base_sv_zh-cn_3dspeaker_16k.onnx", 39_593_762L,
        mapOf("" to "speaker-embedding.onnx"),
    )
    val ALL = listOf(VAD, WHISPER, SPEAKERS)

    /** Total download for everything, for the setup card. */
    val totalBytes = ALL.sumOf { it.bytes }

    data class Progress(val pack: String = "", val done: Long = 0, val total: Long = 0, val error: String = "")
    val progress = MutableStateFlow<Progress?>(null)

    fun dir(root: File) = File(root, "models").apply { mkdirs() }
    fun file(root: File, name: String) = File(dir(root), name)
    fun ready(root: File, pack: Pack) = pack.files.values.all { file(root, it).let { f -> f.exists() && f.length() > 0 } }
    fun allReady(root: File) = ALL.all { ready(root, it) }

    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(2, TimeUnit.MINUTES)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    /** Downloads whatever is missing. Safe to call again after a failure; finished packs are skipped. */
    suspend fun ensure(root: File): Boolean = withContext(Dispatchers.IO) {
        val missing = ALL.filterNot { ready(root, it) }
        if (missing.isEmpty()) return@withContext true
        val total = missing.sumOf { it.bytes }
        var before = 0L
        try {
            for (p in missing) {
                fetch(root, p) { n -> progress.value = Progress(p.label, before + n, total) }
                before += p.bytes
            }
            progress.value = null
            true
        } catch (e: IOException) {
            progress.value = Progress(error = "Couldn't download the speech models: ${e.message ?: "no connection"}. It'll try again next time.")
            false
        }
    }

    private fun fetch(root: File, p: Pack, onBytes: (Long) -> Unit) {
        val resp = http.newCall(Request.Builder().url(p.url).build()).execute()
        resp.use {
            if (!it.isSuccessful) throw IOException("GitHub answered ${it.code}")
            val body = it.body ?: throw IOException("empty download")
            val counted = Counting(BufferedInputStream(body.byteStream(), 1 shl 16), onBytes)
            if (p.archive) extract(counted, p.files, dir(root)) else save(counted, File(dir(root), p.files.getValue("")))
        }
    }

    /** Pulls just the wanted files out of a .tar.bz2 stream, without keeping the archive. */
    fun extract(input: InputStream, wanted: Map<String, String>, into: File) {
        var found = 0
        TarArchiveInputStream(BZip2CompressorInputStream(input)).use { tar ->
            while (true) {
                val e = tar.nextEntry ?: break
                val keep = wanted[e.name.removePrefix("./")] ?: continue
                save(tar, File(into, keep), close = false)
                found++
                if (found == wanted.size) break
            }
        }
        if (found < wanted.size) throw IOException("the download was missing files")
    }

    private fun save(input: InputStream, out: File, close: Boolean = true) {
        val tmp = File(out.parentFile, out.name + ".part")
        tmp.outputStream().use { o -> input.copyTo(o, 1 shl 16) }
        if (close) input.close()
        if (!tmp.renameTo(out)) throw IOException("couldn't save ${out.name}")
    }

    private class Counting(inner: InputStream, val onBytes: (Long) -> Unit) : FilterInputStream(inner) {
        var n = 0L
        private var last = 0L
        private fun tick(k: Int) {
            if (k > 0) n += k
            if (n - last > 256 * 1024) { last = n; onBytes(n) }
        }
        override fun read(): Int = super.read().also { if (it >= 0) tick(1) }
        override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { tick(it) }
    }
}
