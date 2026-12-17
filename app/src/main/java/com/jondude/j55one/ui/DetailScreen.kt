package com.jondude.j55one.ui

import android.media.MediaPlayer
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.StickyNote2
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jondude.j55one.data.Exporter
import com.jondude.j55one.data.MindNode
import com.jondude.j55one.data.Recording
import com.jondude.j55one.data.Stage
import com.jondude.j55one.data.Store
import com.jondude.j55one.muse.MuseFormat
import com.jondude.j55one.data.Prefs
import kotlinx.coroutines.delay
import java.io.File

private enum class DTab(val label: String) { SUMMARY("Summary"), TRANSCRIPT("Transcript"), MIND("Mind map"), MOMENTS("Moments") }

/** Plays the recording and lets the transcript jump around in it. */
class Player(private val file: File) {
    private var mp: MediaPlayer? = null
    var playing by mutableStateOf(false)
    var position by mutableFloatStateOf(0f)

    private fun player(): MediaPlayer? {
        if (mp == null && file.exists() && file.length() > 0) {
            mp = runCatching { MediaPlayer().apply { setDataSource(file.path); prepare(); setOnCompletionListener { this@Player.playing = false } } }.getOrNull()
        }
        return mp
    }

    fun toggle() {
        val p = player() ?: return
        if (p.isPlaying) { p.pause(); playing = false } else { p.start(); playing = true }
    }

    fun seek(ms: Long, play: Boolean = true) {
        val p = player() ?: return
        p.seekTo(ms.toInt())
        position = ms.toFloat()
        if (play && !p.isPlaying) { p.start(); playing = true }
    }

    fun tick() { mp?.let { if (it.isPlaying) position = it.currentPosition.toFloat() } }
    fun release() { mp?.release(); mp = null; playing = false }
}

@Composable
fun DetailScreen(store: Store, id: String, actions: Actions, onBack: () -> Unit) {
    val recs by store.recordings.collectAsState()
    val r = recs.firstOrNull { it.id == id }
    if (r == null) { LaunchedEffect(Unit) { onBack() }; return }
    val player = remember(id) { Player(store.audio(r)) }
    DisposableEffect(id) { onDispose { player.release() } }
    LaunchedEffect(player.playing) { while (player.playing) { player.tick(); delay(250) } }
    var tab by rememberSaveable { mutableStateOf(if (r.summaries.isEmpty()) DTab.TRANSCRIPT else DTab.SUMMARY) }
    var renaming by remember { mutableStateOf<Int?>(null) }
    var picking by remember { mutableStateOf(false) }
    var sharing by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val reading by UiState.reading.collectAsState()

    Column(Modifier.fillMaxSize()) {
        TopBar(r.summary?.title?.takeIf { it.isNotBlank() && !r.titleEdited } ?: r.title, onBack) {
            Box(Modifier.size(42.dp).glass(CircleShape).clickable { sharing = true }, contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Share, contentDescription = "Share", tint = C.text, modifier = Modifier.size(20.dp))
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            TimesRow(r)
            Spacer(Modifier.height(12.dp))
            PlayerCard(r, player)
            Spacer(Modifier.height(14.dp))
            StageCard(store, r, actions) { picking = true }
            ChoiceChips(DTab.entries, tab, { it.label }, { tab = it })
            Spacer(Modifier.height(14.dp))
            when (tab) {
                DTab.SUMMARY -> SummaryTab(store, r, actions, onPick = { picking = true })
                DTab.TRANSCRIPT -> TranscriptTab(r, player, onRename = { renaming = it })
                DTab.MIND -> MindTab(r)
                DTab.MOMENTS -> MomentsTab(r, player)
            }
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassButton(if (reading) "Stop reading" else "Read aloud", { if (reading) actions.stopReading() else actions.readAloud(r) }, icon = Icons.Rounded.VolumeUp)
                GlassButton("Save to folder", { actions.exportNow(r.id) }, icon = Icons.Rounded.Folder)
            }
            Spacer(Modifier.height(10.dp))
            GlassButton("Delete recording", { confirmDelete = true }, icon = Icons.Rounded.Delete, tint = C.bad)
            Spacer(Modifier.navigationBarsPadding().height(30.dp))
        }
    }

    renaming?.let { n ->
        var name by remember(n) { mutableStateOf(r.speakerNames[n].orEmpty()) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            containerColor = C.bg1,
            title = { Text("Name ${r.speakerName(n)}", style = T.title) },
            text = { GlassField(name, { name = it }, "Their name") },
            confirmButton = {
                TextButton({ store.update(r.id) { it.copy(speakerNames = it.speakerNames + (n to name.trim())) }; renaming = null }) { Text("Save", style = T.head.copy(color = C.violetLight)) }
            },
            dismissButton = { TextButton({ renaming = null }) { Text("Cancel", style = T.body) } },
        )
    }
    if (picking) TemplatePicker(store, r.pendingSummary.ifBlank { r.template }, onDismiss = { picking = false }) { t ->
        picking = false
        actions.resummarize(r.id, t)
    }
    if (sharing) AlertDialog(
        onDismissRequest = { sharing = false },
        containerColor = C.bg1,
        title = { Text("Share", style = T.title) },
        text = {
            Column {
                listOf("markdown" to "Notes (Markdown)", "text" to "Plain text", "srt" to "Subtitles (.srt)", "audio" to "Audio file").forEach { (k, label) ->
                    SettingRow(label, onClick = { sharing = false; actions.share(r, k) })
                }
            }
        },
        confirmButton = { TextButton({ sharing = false }) { Text("Close", style = T.body) } },
    )
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        containerColor = C.bg1,
        title = { Text("Delete this recording?", style = T.title) },
        text = { Text("The audio, transcript and summaries are removed from your phone. This can't be undone.", style = T.body) },
        confirmButton = { TextButton({ confirmDelete = false; actions.delete(r.id); onBack() }) { Text("Delete", style = T.head.copy(color = C.bad)) } },
        dismissButton = { TextButton({ confirmDelete = false }) { Text("Keep it", style = T.body) } },
    )
}

@Composable
private fun PlayerCard(r: Recording, player: Player) {
    GlassCard(Modifier.fillMaxWidth(), padding = androidx.compose.foundation.layout.PaddingValues(14.dp), corner = 24.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(46.dp).clip(CircleShape).background(violetFill).clickable { player.toggle() }, contentAlignment = Alignment.Center) {
                Icon(if (player.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = if (player.playing) "Pause" else "Play", tint = Color.White)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Slider(
                    value = player.position.coerceIn(0f, r.durationMs.toFloat().coerceAtLeast(1f)),
                    onValueChange = { player.seek(it.toLong(), play = player.playing) },
                    valueRange = 0f..r.durationMs.toFloat().coerceAtLeast(1f),
                    colors = SliderDefaults.colors(thumbColor = C.violetLight, activeTrackColor = C.violet, inactiveTrackColor = C.line),
                )
                Row {
                    Text(Fmt.clock(player.position.toLong()), style = T.label)
                    Spacer(Modifier.weight(1f))
                    Text(Fmt.clock(r.durationMs), style = T.label)
                }
            }
        }
    }
}

/** What's happening with this recording, and the Muse handoff when it's the next step. */
@Composable
private fun StageCard(store: Store, r: Recording, actions: Actions, onPick: () -> Unit) {
    when {
        r.stage.busy || r.stage == Stage.SAVED -> {
            GlassCard(Modifier.fillMaxWidth()) {
                Text(Fmt.stage(r), style = T.head)
                if (r.stageDetail.isNotBlank()) Text(r.stageDetail, style = T.small)
                Spacer(Modifier.height(10.dp))
                ProgressBar(r.progress, Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(14.dp))
        }
        r.stage == Stage.FAILED -> {
            GlassCard(Modifier.fillMaxWidth()) {
                Text("This one needs a look", style = T.head.copy(color = C.bad))
                Text(r.stageDetail.ifBlank { "Something went wrong." }, style = T.small)
                Spacer(Modifier.height(10.dp))
                GlassButton("Try again", { actions.retry(r.id) }, icon = Icons.Rounded.Refresh)
            }
            Spacer(Modifier.height(14.dp))
        }
        r.stage == Stage.MUSE -> {
            val t = store.template(r.pendingSummary.ifBlank { r.template })
            val parts = if (Prefs.museMaxChars > 0) MuseFormat.split(MuseFormat.summaryRequest(r, t, Prefs.vocabulary), Prefs.museMaxChars).size else 1
            GlassCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = C.violetLight)
                    Spacer(Modifier.width(10.dp))
                    Text(if (r.sentToMuseAt > 0) "Waiting for Muse's answer" else "Ready for Muse", style = T.head, modifier = Modifier.weight(1f))
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    if (r.sentToMuseAt > 0) "Send it in Muse, then share Muse's answer to J55 One, or copy it and tap Paste."
                    else "Muse writes the summary on your Muse plan. J55 One opens it with the transcript ready to send.",
                    style = T.small,
                )
                Spacer(Modifier.height(10.dp))
                Chip("Style: ${t.name}", onClick = onPick)
                Spacer(Modifier.height(12.dp))
                if (parts <= 1) {
                    VioletButton("Send to Muse", { actions.sendToMuse(r.id) }, Modifier.fillMaxWidth(), icon = Icons.Rounded.Send)
                } else {
                    Text("Long recording: send these $parts messages in order.", style = T.small)
                    Spacer(Modifier.height(8.dp))
                    PartButtons(parts) { actions.sendToMuse(r.id, it) }
                }
                Spacer(Modifier.height(10.dp))
                GlassButton("Paste Muse's answer", { actions.pasteFromMuse(r.id) }, Modifier.fillMaxWidth(), icon = Icons.Rounded.ContentPaste)
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PartButtons(n: Int, onSend: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        (0 until n).forEach { i -> GlassButton("Part ${i + 1}", { onSend(i) }, icon = Icons.Rounded.Send) }
    }
}

@Composable
private fun SummaryTab(store: Store, r: Recording, actions: Actions, onPick: () -> Unit) {
    val s = r.summary
    if (s == null) {
        GlassCard(Modifier.fillMaxWidth()) {
            Text("No summary yet", style = T.head)
            Text(if (r.segments.isEmpty()) "The transcript comes first." else "Send it to Muse above, then share the answer back.", style = T.small)
        }
        return
    }
    if (r.summaries.size > 1) {
        ChoiceChips(r.summaries.indices.toList(), r.summaries.indexOf(s), { store.template(r.summaries[it].template).name }, { i ->
            store.update(r.id) { it.copy(selectedSummary = i) }
        })
        Spacer(Modifier.height(12.dp))
    }
    if (s.keyPoints.isNotEmpty()) {
        GlassCard(Modifier.fillMaxWidth()) {
            Text("Key points", style = T.head)
            Spacer(Modifier.height(8.dp))
            MarkdownText(s.keyPoints.joinToString("\n") { "- $it" })
        }
        Spacer(Modifier.height(12.dp))
    }
    if (s.actionItems.isNotEmpty()) {
        GlassCard(Modifier.fillMaxWidth()) {
            Text("Action items", style = T.head)
            s.actionItems.forEach { a ->
                SettingRow(a.text, listOf(a.owner, a.due).filter { it.isNotBlank() }.joinToString(" · ")) {
                    Box(Modifier.size(38.dp).glass(CircleShape).clickable { actions.addToCalendar(r, a) }, contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Event, contentDescription = "Add to calendar", tint = C.violetLight, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
    GlassCard(Modifier.fillMaxWidth()) { MarkdownText(s.markdown) }
    Spacer(Modifier.height(12.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Written by ${s.model.ifBlank { "Muse" }} · ${store.template(s.template).name}", style = T.label, modifier = Modifier.weight(1f))
        Chip("Another style", onClick = onPick)
    }
}

@Composable
private fun TranscriptTab(r: Recording, player: Player, onRename: (Int) -> Unit) {
    if (r.segments.isEmpty()) {
        GlassCard(Modifier.fillMaxWidth()) { Text(if (r.stage.busy || r.stage == Stage.SAVED) "The transcript is on its way." else "No transcript.", style = T.body) }
        return
    }
    if (r.speakers.size > 1) {
        Text("Tap a name to rename that speaker everywhere.", style = T.small)
        Spacer(Modifier.height(10.dp))
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Exporter.paragraphs(r).forEach { p ->
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { player.seek(p.startMs) }.padding(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Chip(r.speakerName(p.speaker), color = speakerColor(p.speaker), onClick = { onRename(p.speaker) })
                    Spacer(Modifier.width(8.dp))
                    Text(Fmt.clock(p.startMs), style = T.label)
                }
                Spacer(Modifier.height(6.dp))
                Text(p.text, style = T.body)
            }
        }
    }
}

fun speakerColor(n: Int): Color = listOf(C.violetLight, Color(0xFF7DD3FC), C.good, C.warn, Color(0xFFF0ABFC), Color(0xFFFCA5A5))[n % 6]

@Composable
private fun MindTab(r: Recording) {
    val m = r.summary?.mindMap
    GlassCard(Modifier.fillMaxWidth()) {
        if (m == null) Text("Muse adds a mind map with the summary.", style = T.small) else MindBranch(m, 0)
    }
}

@Composable
private fun MindBranch(n: MindNode, depth: Int) {
    Row(Modifier.padding(start = (depth * 18).dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(if (depth == 0) 12.dp else 8.dp).clip(CircleShape).background(if (depth == 0) violetFill else androidx.compose.ui.graphics.SolidColor(speakerColor(depth))))
        Spacer(Modifier.width(10.dp))
        Text(n.label, style = if (depth == 0) T.head else T.body.copy(fontWeight = if (depth == 1) FontWeight.Medium else FontWeight.Normal))
    }
    n.children.forEach { MindBranch(it, depth + 1) }
}

@Composable
private fun MomentsTab(r: Recording, player: Player) {
    if (r.highlights.isEmpty() && r.notes.isEmpty()) {
        GlassCard(Modifier.fillMaxWidth()) { Text("Double tap an earbud while recording to mark a moment.", style = T.small) }
        return
    }
    val items = r.highlights.map { Triple(it.atMs, true, it.label) } + r.notes.map { Triple(it.atMs, false, it.text) }
    GlassCard(Modifier.fillMaxWidth()) {
        items.sortedBy { it.first }.forEach { (at, mark, text) ->
            val near = r.segments.firstOrNull { it.endMs >= at - 3_000 }?.text.orEmpty()
            SettingRow(
                if (mark) "Marked at ${Fmt.clock(at)}" else text,
                if (mark) text.ifBlank { near.take(120) } else "Note at ${Fmt.clock(at)}",
                onClick = { player.seek((at - 5_000).coerceAtLeast(0)) },
            ) { Icon(if (mark) Icons.Rounded.Bookmark else Icons.Rounded.StickyNote2, contentDescription = null, tint = C.violetLight) }
        }
    }
}

@Composable
fun TemplatePicker(store: Store, current: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val custom by store.customTemplates.collectAsState()
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = C.bg1,
        title = { Text("Summary style", style = T.title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                (com.jondude.j55one.data.Templates.builtIn + custom).forEach { t ->
                    SettingRow(t.name, t.description, onClick = { onPick(t.id) }) {
                        if (t.id == current) Text("✓", style = T.head.copy(color = C.violetLight))
                    }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text("Close", style = T.body) } },
    )
}


/** When the recording started and stopped, each with its own clock time, plus how long it ran. */
@Composable
private fun TimesRow(r: Recording) {
    val stopped = r.stoppedAt
    val sameDay = stopped <= 0 || Exporter.date(r.startedAt, "yyyyMMdd") == Exporter.date(stopped, "yyyyMMdd")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        TimeTile("Started", Fmt.time(r.startedAt), Exporter.date(r.startedAt, "EEE, MMM d"), Modifier.weight(1f))
        TimeTile(
            "Stopped",
            if (stopped > 0) Fmt.time(stopped) else "Still going",
            if (stopped > 0 && !sameDay) Exporter.date(stopped, "EEE, MMM d") else Fmt.length(r.durationMs),
            Modifier.weight(1f),
        )
    }
}

@Composable
private fun TimeTile(label: String, time: String, sub: String, modifier: Modifier) {
    Column(modifier.glass(RoundedCornerShape(18.dp)).padding(horizontal = 14.dp, vertical = 10.dp)) {
        Text(label, style = T.label)
        Text(time, style = T.head)
        Text(sub, style = T.small, maxLines = 1)
    }
}
