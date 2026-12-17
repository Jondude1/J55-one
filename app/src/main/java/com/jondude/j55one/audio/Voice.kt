package com.jondude.j55one.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.ToneGenerator
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.Locale

/** The sounds you hear in your ears: confirmation tones, spoken confirmations and summaries read aloud. */
class Voice(private val ctx: Context) {
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pending: Pair<String, Boolean>? = null
    val speaking = MutableStateFlow(false)

    enum class Cue { START, STOP, MARK, PAUSE, READY, ERROR }

    /** [inCall] is true while the earbuds' mic is open; sounds then go down the same link so you hear them. */
    fun cue(c: Cue, inCall: Boolean) {
        val stream = if (inCall) AudioManager.STREAM_VOICE_CALL else AudioManager.STREAM_MUSIC
        val tone = when (c) {
            Cue.START -> ToneGenerator.TONE_PROP_ACK
            Cue.STOP -> ToneGenerator.TONE_PROP_PROMPT
            Cue.MARK -> ToneGenerator.TONE_PROP_BEEP
            Cue.PAUSE -> ToneGenerator.TONE_PROP_BEEP2
            Cue.READY -> ToneGenerator.TONE_PROP_BEEP
            Cue.ERROR -> ToneGenerator.TONE_SUP_ERROR
        }
        runCatching {
            val g = ToneGenerator(stream, 85)
            g.startTone(tone, if (c == Cue.ERROR) 400 else 220)
            Thread { Thread.sleep(600); g.release() }.start()
        }
    }

    fun say(text: String, inCall: Boolean = false) {
        val t = tts
        if (t == null) {
            pending = text to inCall
            tts = TextToSpeech(ctx) { status ->
                ttsReady = status == TextToSpeech.SUCCESS
                if (ttsReady) {
                    tts?.language = Locale.getDefault()
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(id: String?) { speaking.value = true }
                        override fun onDone(id: String?) { speaking.value = false }
                        @Deprecated("Deprecated in Java")
                        override fun onError(id: String?) { speaking.value = false }
                    })
                    pending?.let { (p, c) -> pending = null; say(p, c) }
                }
            }
            return
        }
        if (!ttsReady) { pending = text to inCall; return }
        t.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(if (inCall) AudioAttributes.USAGE_VOICE_COMMUNICATION else AudioAttributes.USAGE_ASSISTANT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build(),
        )
        t.speak(text, TextToSpeech.QUEUE_FLUSH, Bundle(), "j55-" + System.nanoTime())
    }

    fun stopSpeaking() { tts?.stop(); speaking.value = false }

    fun shutdown() { tts?.shutdown(); tts = null; ttsReady = false }

    /**
     * Android sends earbud taps to whichever app played sound last. A breath of silence makes that us,
     * without interrupting anything you can hear.
     */
    fun claimMediaKeys() {
        runCatching {
            val rate = 16_000
            val samples = rate / 4
            val track = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_UNKNOWN).build())
                .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(samples * 2)
                .build()
            track.write(ShortArray(samples), 0, samples)
            track.play()
            Thread { Thread.sleep(400); runCatching { track.stop() }; track.release() }.start()
        }
    }
}
