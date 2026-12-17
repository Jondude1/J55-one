package com.jondude.j55one.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Battery5Bar
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jondude.j55one.data.MicSource
import com.jondude.j55one.data.Prefs
import com.jondude.j55one.data.Stats
import com.jondude.j55one.data.Store
import com.jondude.j55one.service.Live
import com.jondude.j55one.service.LiveState

@Composable
fun HomeScreen(store: Store, actions: Actions, nav: Nav) {
    val live by Live.state.collectAsState()
    val recs by store.recordings.collectAsState()
    val buds by UiState.earbuds.collectAsState()
    @Suppress("UNUSED_VARIABLE") val v by Prefs.version.collectAsState()
    val ready = live.mode != LiveState.Mode.IDLE

    Column(Modifier.verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Hi, Jon", style = T.small)
                Spacer(Modifier.height(4.dp))
                Text(
                    when {
                        live.recording -> "Recording ${Fmt.clock(live.elapsedMs)}"
                        ready -> "Your J55 is listening"
                        else -> "Capture every word"
                    },
                    style = T.hero,
                )
            }
            Box(Modifier.size(46.dp).clip(CircleShape).background(violetFill), contentAlignment = Alignment.Center) {
                Text("J", style = T.title.copy(color = Color.White))
            }
        }
        Spacer(Modifier.height(20.dp))

        // Hero: the earbuds and what they're doing.
        GlassCard(Modifier.fillMaxWidth(), padding = PaddingValues(20.dp), corner = 30.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(buds?.name ?: Prefs.earbudName, style = T.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(6.dp))
                    val connected = buds?.connected == true
                    Chip(if (connected) "Connected" else "Not connected", color = if (connected) C.good else C.muted)
                    Spacer(Modifier.height(14.dp))
                    StatLine(Icons.Rounded.Battery5Bar, buds?.battery?.let { "$it% battery" } ?: "Battery not shared")
                    Spacer(Modifier.height(6.dp))
                    StatLine(
                        Icons.Rounded.TouchApp,
                        when {
                            live.recording -> "Tap to stop, double tap to mark"
                            ready -> "Tap an earbud to record"
                            else -> "Turn on Ready to use taps"
                        },
                    )
                }
                EarbudsArt(Modifier.size(130.dp), lit = ready)
            }
        }
        Spacer(Modifier.height(22.dp))

        // Microphone and Ready, as round buttons.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            RoundButton(Icons.Rounded.Headphones, "Earbud mic", Prefs.mic == MicSource.EARBUDS, { actions.setMic(MicSource.EARBUDS) })
            RoundButton(Icons.Rounded.PhoneAndroid, "Phone mic", Prefs.mic == MicSource.PHONE, { actions.setMic(MicSource.PHONE) })
            RoundButton(Icons.Rounded.PowerSettingsNew, if (ready) "Ready" else "Off", ready, { actions.ready(!ready) })
        }
        Spacer(Modifier.height(22.dp))

        if (live.recording) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                VioletButton("Open recording", { nav.open(Page.Live) }, Modifier.weight(1f), icon = Icons.Rounded.FiberManualRecord)
                GlassButton("Stop", { actions.stop() }, Modifier.height(54.dp), icon = Icons.Rounded.Stop, tint = C.bad)
            }
        } else {
            VioletButton("Start recording", { actions.record(); nav.open(Page.Live) }, Modifier.fillMaxWidth(), icon = Icons.Rounded.FiberManualRecord)
        }
        if (live.message.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            Text(live.message, style = T.small.copy(color = C.warn))
        }
        Spacer(Modifier.height(24.dp))

        // This week.
        val week = Stats.week(recs)
        val total = week.sumOf { it.minutes.toDouble() }.toFloat()
        GlassCard(Modifier.fillMaxWidth(), corner = 28.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("This week", style = T.label)
                    Text("${total.toInt()} min recorded", style = T.title)
                }
                Chip("${recs.count { it.startedAt > System.currentTimeMillis() - 7 * 86_400_000L }} recordings")
            }
            Spacer(Modifier.height(10.dp))
            SmoothChart(week.map { it.minutes }, Modifier.fillMaxWidth().height(110.dp))
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                week.forEachIndexed { i, d -> Text(d.label, style = T.label.copy(color = if (i == week.lastIndex) C.text else C.faint)) }
            }
        }
        Spacer(Modifier.height(16.dp))

        // Quick tiles.
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Tile(Icons.Rounded.TouchApp, "Touch controls", tapSummary(), Modifier.weight(1f), onClick = { nav.open(Page.Touch) })
            Tile(Icons.Rounded.Bluetooth, "Ready on connect", if (Prefs.readyWhenConnected) "On" else "Off", Modifier.weight(1f), toggle = Prefs.readyWhenConnected, onToggle = { Prefs.readyWhenConnected = it })
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Tile(Icons.Rounded.DashboardCustomize, "Templates", "${store.allTemplates().size} styles", Modifier.weight(1f), onClick = { nav.open(Page.Templates) })
            Tile(Icons.Rounded.CloudDone, "Save to folder", if (Prefs.exportFolder.isBlank()) "Pick a folder" else if (Prefs.autoExport) "On" else "Off", Modifier.weight(1f), toggle = Prefs.exportFolder.isNotBlank() && Prefs.autoExport, onToggle = { if (Prefs.exportFolder.isBlank()) actions.pickExportFolder() else Prefs.autoExport = it })
        }
        Spacer(Modifier.height(22.dp))

        // Latest recording, like a mini player.
        val latest = recs.maxByOrNull { it.startedAt }
        if (latest != null && latest.id != live.recordingId) {
            SectionTitle("Latest", action = "See all", onAction = { nav.tab = Tab.LIBRARY })
            RecordingCard(latest, onClick = { nav.open(Page.Detail(latest.id)) })
            Spacer(Modifier.height(16.dp))
        }

        // Action items gathered from recent summaries.
        val todo = Stats.openActions(recs, 3)
        if (todo.isNotEmpty()) {
            SectionTitle("To do from your recordings")
            GlassCard(Modifier.fillMaxWidth()) {
                todo.forEachIndexed { i, (r, a) ->
                    if (i > 0) Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.Top, modifier = Modifier.clickable { nav.open(Page.Detail(r.id)) }) {
                        Icon(Icons.Rounded.TaskAlt, contentDescription = null, tint = C.violetLight, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(a.text, style = T.body)
                            Text(listOf(r.title, a.due).filter { it.isNotBlank() }.joinToString(" · "), style = T.small, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        NavSpacer()
    }
}

private fun tapSummary(): String = when (Prefs.singleTap) {
    com.jondude.j55one.data.TapAction.RECORD -> "Tap records"
    com.jondude.j55one.data.TapAction.MARK -> "Tap marks"
    com.jondude.j55one.data.TapAction.PAUSE -> "Tap pauses"
    com.jondude.j55one.data.TapAction.NOTHING -> "Taps off"
}

@Composable
private fun StatLine(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = C.violetLight, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, style = T.small)
    }
}

@Composable
fun Tile(
    icon: ImageVector,
    title: String,
    sub: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    toggle: Boolean? = null,
    onToggle: (Boolean) -> Unit = {},
) {
    GlassCard(modifier.height(118.dp), padding = PaddingValues(16.dp), corner = 24.dp, onClick = onClick ?: toggle?.let { { onToggle(!it) } }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(glassFill), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = C.violetLight, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.weight(1f))
            if (toggle != null) GlassSwitch(toggle, onToggle, title)
            else Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = C.muted)
        }
        Spacer(Modifier.weight(1f))
        Text(title, style = T.head, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(sub, style = T.small, maxLines = 1)
    }
}

@Composable
fun RecordingCard(r: com.jondude.j55one.data.Recording, onClick: () -> Unit, modifier: Modifier = Modifier) {
    GlassCard(modifier.fillMaxWidth(), padding = PaddingValues(16.dp), corner = 24.dp, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(violetFill), contentAlignment = Alignment.Center) {
                Icon(if (r.mic == MicSource.EARBUDS) Icons.Rounded.Headphones else Icons.Rounded.PhoneAndroid, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(r.summary?.title?.takeIf { it.isNotBlank() && !r.titleEdited } ?: r.title, style = T.head, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
                Text("${Fmt.span(r)} · ${Fmt.length(r.durationMs)}", style = T.small, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (r.highlights.isNotEmpty()) {
                Icon(Icons.Rounded.Bookmark, contentDescription = "${r.highlights.size} marks", tint = C.violetLight, modifier = Modifier.size(18.dp))
                Text("${r.highlights.size}", style = T.label.copy(color = C.violetLight, fontWeight = FontWeight.SemiBold))
            }
        }
        val s = r.summary
        if (s != null && s.keyPoints.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text(s.keyPoints.first(), style = T.small, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (r.stage != com.jondude.j55one.data.Stage.DONE) {
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(Fmt.stageColor(r.stage)))
                Spacer(Modifier.width(8.dp))
                Text(Fmt.stage(r), style = T.small.copy(color = Fmt.stageColor(r.stage)))
            }
            if (r.stage.busy) {
                Spacer(Modifier.height(8.dp))
                ProgressBar(r.progress, Modifier.fillMaxWidth())
            }
        }
    }
}
