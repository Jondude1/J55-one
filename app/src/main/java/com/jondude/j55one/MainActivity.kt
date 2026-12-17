package com.jondude.j55one

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.CalendarContract
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.work.WorkManager
import com.jondude.j55one.asr.ModelFiles
import com.jondude.j55one.audio.Earbuds
import com.jondude.j55one.audio.Voice
import com.jondude.j55one.data.ActionItem
import com.jondude.j55one.data.Exporter
import com.jondude.j55one.data.FolderExport
import com.jondude.j55one.data.MicSource
import com.jondude.j55one.data.Passage
import com.jondude.j55one.data.Prefs
import com.jondude.j55one.data.Recording
import com.jondude.j55one.data.Stage
import com.jondude.j55one.muse.MuseFormat
import com.jondude.j55one.muse.MuseHandoff
import com.jondude.j55one.service.EarbudsReceiver
import com.jondude.j55one.service.Live
import com.jondude.j55one.service.RecordTile
import com.jondude.j55one.service.RecorderService
import com.jondude.j55one.ui.Actions
import com.jondude.j55one.ui.J55Ui
import com.jondude.j55one.ui.Nav
import com.jondude.j55one.ui.Page
import com.jondude.j55one.ui.UiState
import com.jondude.j55one.update.Updater
import com.jondude.j55one.work.Processor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** The one screen. It shows the app and does what the screens ask: record, hand off to Muse, file answers. */
class MainActivity : ComponentActivity(), Actions {

    private val app get() = application as J55App
    private val store get() = app.store
    private val nav = Nav()
    private lateinit var voice: Voice
    private var lastUpdateCheck = 0L
    /** A recording to save once a folder has been picked. */
    private var exportAfterPick: String? = null

    private val askPermissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        refreshEarbuds()
    }

    private val pickAudio = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) lifecycleScope.launch { importFrom(uri) }
    }

    private val pickFolder = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri == null) return@registerForActivityResult
        runCatching {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
        Prefs.exportFolder = uri.toString()
        toast("Notes will be saved in that folder.")
        exportAfterPick?.let { exportAfterPick = null; exportNow(it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        voice = Voice(this)
        setContent { J55Ui(store, this, nav) }
        requestMissingPermissions()
        if (savedInstanceState == null) handle(intent)

        lifecycleScope.launch { voice.speaking.collect { UiState.reading.value = it } }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                Processor.justReady.collect { id ->
                    if (id == null) return@collect
                    Processor.justReady.value = null
                    if (Prefs.openMuseWhenReady) sendToMuse(id)
                    else toast("A transcript is ready. Open it and tap Send to Muse.")
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handle(intent)
    }

    override fun onResume() {
        super.onResume()
        refreshEarbuds()
        refreshTargets()
        val now = System.currentTimeMillis()
        if (now - lastUpdateCheck > 30 * 60_000L) {
            lastUpdateCheck = now
            lifecycleScope.launch { Updater.check() }
        }
    }

    override fun onDestroy() {
        voice.shutdown()
        super.onDestroy()
    }

    // ---- Where the app was opened from ----

    private fun handle(i: Intent?) {
        i ?: return
        val nm = getSystemService(NotificationManager::class.java)
        if (i.action == Intent.ACTION_SEND && i.type?.startsWith("text/") == true) {
            val text = i.getStringExtra(Intent.EXTRA_TEXT)
            if (!text.isNullOrBlank()) receiveText(text, null)
        }
        if (i.getBooleanExtra(EarbudsReceiver.EXTRA_READY, false)) {
            nm.cancel(EarbudsReceiver.PROMPT_ID)
            ready(true)
        }
        if (i.getBooleanExtra(RecordTile.EXTRA_TOGGLE, false)) {
            if (Live.state.value.recording) stop() else record()
            nav.open(Page.Live)
        }
        i.getStringExtra(Processor.EXTRA_OPEN)?.let { id ->
            nm.cancel(Processor.readyNotificationId(id))
            if (store.get(id) != null) {
                nav.open(Page.Detail(id))
                if (i.getBooleanExtra(Processor.EXTRA_SEND_TO_MUSE, false)) sendToMuse(id)
            }
        }
        // Handled once: turning the phone shouldn't repeat it.
        i.replaceExtras(Bundle())
        i.action = null
    }

    private fun requestMissingPermissions() {
        val want = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            add(Manifest.permission.BLUETOOTH_CONNECT)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (want.isNotEmpty()) askPermissions.launch(want.toTypedArray())
    }

    private fun refreshEarbuds() {
        UiState.earbuds.value = Earbuds.find(this, Prefs.earbudName)
    }

    private fun refreshTargets() {
        UiState.shareTargets.value = MuseHandoff.targets(this).map { Triple(it.label, it.key, MuseHandoff.looksLikeMuse(it)) }
    }

    private fun toast(msg: String) { UiState.toast.value = msg }

    // ---- Muse's answers coming back ----

    private fun receiveText(text: String, chosenId: String?) {
        when (val got = Processor.receive(store, text, chosenId)) {
            is Processor.Received.Filed -> {
                UiState.unmatched.value = null
                val r = store.get(got.recordingId)
                toast("Filed Muse's answer on \"${r?.summary?.title?.ifBlank { null } ?: r?.title ?: "the recording"}\".")
                nav.stack.clear()
                nav.open(Page.Detail(got.recordingId))
                autoExport(got.recordingId)
            }
            is Processor.Received.NeedsRecording -> UiState.unmatched.value = got.text
            Processor.Received.NotASummary -> toast("That doesn't look like a summary from Muse, so it wasn't filed.")
        }
    }

    override fun fileAnswer(text: String, id: String) = receiveText(text, id)

    private fun autoExport(id: String) {
        if (Prefs.autoExport && Prefs.exportFolder.isNotBlank()) exportNow(id)
    }

    // ---- Recording ----

    override fun record() = RecorderService.send(this, RecorderService.ACTION_START)
    override fun stop() = RecorderService.send(this, RecorderService.ACTION_STOP)
    override fun pause() = RecorderService.send(this, RecorderService.ACTION_PAUSE)
    override fun mark() = RecorderService.send(this, RecorderService.ACTION_MARK)
    override fun note(text: String) = RecorderService.send(this, RecorderService.ACTION_NOTE) { putExtra(RecorderService.EXTRA_TEXT, text) }

    override fun setMic(mic: MicSource) {
        Prefs.mic = mic
        if (Live.state.value.recording) RecorderService.send(this, RecorderService.ACTION_MIC) { putExtra(RecorderService.EXTRA_MIC, mic.name) }
    }

    override fun ready(on: Boolean) = RecorderService.send(this, if (on) RecorderService.ACTION_READY else RecorderService.ACTION_OFF)

    // ---- A recording's page ----

    override fun share(r: Recording, kind: String) {
        val dir = File(cacheDir, "exports").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        val base = Exporter.vaultFileName(r).removeSuffix(".md")
        val intent = Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_SUBJECT, r.title)
        when (kind) {
            "markdown" -> {
                val text = Exporter.markdown(r, store.template(r.summary?.template ?: r.template).name)
                val f = File(dir, "$base.md").apply { writeText(text) }
                intent.setType("text/markdown").putExtra(Intent.EXTRA_TEXT, text).putExtra(Intent.EXTRA_STREAM, uriFor(f))
            }
            "srt" -> {
                val f = File(dir, "$base.srt").apply { writeText(Exporter.srt(r)) }
                intent.setType("application/x-subrip").putExtra(Intent.EXTRA_STREAM, uriFor(f))
            }
            "audio" -> {
                val src = store.audio(r)
                if (!src.exists()) { toast("The audio file is missing."); return }
                val f = File(dir, base + "." + src.extension.ifBlank { "aac" })
                src.copyTo(f, overwrite = true)
                intent.setType(audioType(f.extension)).putExtra(Intent.EXTRA_STREAM, uriFor(f))
            }
            else -> intent.setType("text/plain").putExtra(Intent.EXTRA_TEXT, Exporter.plainText(r))
        }
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        runCatching { startActivity(Intent.createChooser(intent, "Share \"${r.title}\"")) }
            .onFailure { toast("Nothing on this phone can take that.") }
    }

    private fun uriFor(f: File): Uri = FileProvider.getUriForFile(this, "$packageName.updates", f)

    private fun audioType(ext: String) = when (ext.lowercase()) {
        "m4a", "mp4" -> "audio/mp4"
        "mp3" -> "audio/mpeg"
        "wav" -> "audio/wav"
        "ogg", "opus" -> "audio/ogg"
        else -> "audio/aac"
    }

    override fun readAloud(r: Recording) = voice.say(Exporter.spoken(r), Live.state.value.recording)
    override fun stopReading() = voice.stopSpeaking()

    override fun addToCalendar(r: Recording, item: ActionItem) {
        val desc = buildString {
            if (item.owner.isNotBlank()) append("Who: ").append(item.owner).append('\n')
            if (item.due.isNotBlank()) append("When: ").append(item.due).append('\n')
            append("From \"").append(r.title).append("\", recorded ").append(Exporter.span(r)).append(", in J55 One.")
        }
        val i = Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
            .putExtra(CalendarContract.Events.TITLE, item.text)
            .putExtra(CalendarContract.Events.DESCRIPTION, desc)
        runCatching { startActivity(i) }.onFailure { toast("No calendar app on this phone takes new events.") }
    }

    override fun resummarize(id: String, templateId: String) {
        Processor.requestSummary(store, id, templateId)
        toast("Next summary uses ${store.template(templateId).name}. Tap Send to Muse when you're ready.")
    }

    override fun retry(id: String) = Processor.retry(this, store, id)

    override fun sendToMuse(id: String, part: Int) {
        val out = Processor.sendToMuse(this, store, id, part)
        toast(MuseHandoff.explain(out))
    }

    override fun pasteFromMuse(id: String) {
        val text = MuseHandoff.clipboardText(this)
        if (text.isNullOrBlank()) toast("Your clipboard is empty. Copy Muse's answer first.")
        else receiveText(text, id)
    }

    override fun askMuse(question: String, passages: List<Passage>) {
        val out = MuseHandoff.send(this, MuseFormat.askRequest(question, passages))
        toast(
            when (out) {
                MuseHandoff.Outcome.SENT -> "Opened Muse with your question and the passages found."
                else -> MuseHandoff.explain(out)
            },
        )
    }

    override fun exportNow(id: String) {
        if (Prefs.exportFolder.isBlank()) {
            exportAfterPick = id
            pickExportFolder()
            return
        }
        lifecycleScope.launch {
            val saved = withContext(Dispatchers.IO) { runCatching { FolderExport.save(this@MainActivity, store, id) }.getOrNull() }
            toast(if (saved != null) "Saved the note to your folder." else "Couldn't save to that folder. Pick it again in Settings.")
        }
    }

    override fun pickExportFolder() {
        runCatching { pickFolder.launch(Prefs.exportFolder.takeIf { it.isNotBlank() }?.let(Uri::parse)) }
            .onFailure { toast("This phone has no folder picker.") }
    }

    override fun delete(id: String) {
        WorkManager.getInstance(this).cancelAllWorkByTag("transcribe-$id")
        store.delete(id)
        toast("Deleted.")
    }

    // ---- Bringing in audio from elsewhere ----

    override fun importAudio() {
        runCatching { pickAudio.launch(arrayOf("audio/*", "video/mp4")) }.onFailure { toast("This phone has no file picker.") }
    }

    /**
     * Copies a picked audio file in and transcribes it like a recording. The file's last-changed time is
     * taken as when it stopped, and its length gives when it started.
     */
    private suspend fun importFrom(uri: Uri) {
        val made = withContext(Dispatchers.IO) {
            runCatching {
                var name = "Imported audio"
                var modified = 0L
                contentResolver.query(uri, null, null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        c.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 }?.let { name = c.getString(it) ?: name }
                        c.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED).takeIf { it >= 0 }?.let { modified = c.getLong(it) }
                    }
                }
                val ext = name.substringAfterLast('.', "").lowercase().takeIf { it.length in 2..4 } ?: "m4a"
                val now = System.currentTimeMillis()
                val id = store.newId(now)
                val out = File(store.dir(id), "audio.$ext")
                contentResolver.openInputStream(uri)!!.use { input -> out.outputStream().use { input.copyTo(it) } }
                val ms = MediaMetadataRetriever().run {
                    try {
                        setDataSource(out.absolutePath)
                        extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                    } finally { release() }
                }
                val end = if (modified > 0) modified else 0L
                val start = if (end > 0 && ms > 0) end - ms else now
                store.save(
                    Recording(
                        id = id,
                        title = name.substringBeforeLast('.').ifBlank { "Imported audio" },
                        startedAt = start,
                        endedAt = end,
                        durationMs = ms,
                        mic = MicSource.PHONE,
                        stage = Stage.SAVED,
                        template = Prefs.defaultTemplate,
                        imported = true,
                        audioFile = out.name,
                    ),
                )
                id
            }.getOrNull()
        }
        if (made == null) { toast("Couldn't read that audio file."); return }
        Processor.enqueue(this, made)
        toast("Imported. Transcribing it now.")
        nav.open(Page.Detail(made))
    }

    // ---- Settings ----

    override fun downloadModels() {
        lifecycleScope.launch {
            toast("Downloading the transcription files. This happens once.")
            val ok = ModelFiles.ensure(filesDir)
            toast(if (ok) "Transcription is ready on this phone." else "The download stopped. Try again on Wi-Fi.")
        }
    }

    override fun pickMuseApp(key: String) {
        Prefs.museTarget = key
        refreshTargets()
    }

    override fun checkUpdate() {
        lastUpdateCheck = System.currentTimeMillis()
        lifecycleScope.launch { Updater.check(force = true) }
    }

    override fun installUpdate() {
        val rel = Updater.available.value ?: return
        lifecycleScope.launch { Updater.downloadAndInstall(this@MainActivity, rel) }
    }
}
