package com.jondude.j55one.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jondude.j55one.data.MicSource
import com.jondude.j55one.service.Live

@Composable
fun LiveScreen(actions: Actions, onBack: () -> Unit) {
    val live by Live.state.collectAsState()
    var note by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxSize()) {
        TopBar(if (live.recording) "Recording" else "Ready", onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(12.dp))
            Text(Fmt.clock(live.elapsedMs), style = T.hero.copy(fontSize = 64.sp), textAlign = TextAlign.Center)
            Text(
                listOfNotNull(if (live.startedAt > 0) "Started ${Fmt.time(live.startedAt)}" else null, live.micLabel.ifBlank { null }, if (live.paused) "Paused" else null, if (live.marks > 0) "${live.marks} marked" else null).joinToString(" · "),
                style = T.small,
            )
            Spacer(Modifier.height(22.dp))
            GlassCard(Modifier.fillMaxWidth()) {
                Waveform(live.levels, Modifier.fillMaxWidth().height(120.dp), active = live.recording && !live.paused)
            }
            if (live.message.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(live.message, style = T.small, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(24.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                RoundButton(Icons.Rounded.Headphones, "Earbud mic", live.mic == MicSource.EARBUDS, { actions.setMic(MicSource.EARBUDS) })
                RoundButton(Icons.Rounded.PhoneAndroid, "Phone mic", live.mic == MicSource.PHONE, { actions.setMic(MicSource.PHONE) })
                RoundButton(Icons.Rounded.Bookmark, "Mark", false, { actions.mark() })
            }
            Spacer(Modifier.height(24.dp))
            GlassField(note, { note = it }, "Type a note at this moment", onDone = { if (note.isNotBlank()) { actions.note(note); note = "" } })
            Spacer(Modifier.height(24.dp))
        }
        Row(Modifier.navigationBarsPadding().padding(20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (live.recording) {
                GlassButton(if (live.paused) "Resume" else "Pause", { actions.pause() }, Modifier.weight(1f), icon = if (live.paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause)
                VioletButton("Stop and save", { actions.stop() }, Modifier.weight(1.4f), icon = Icons.Rounded.Stop)
            } else {
                VioletButton("Start recording", { actions.record() }, Modifier.fillMaxWidth(), icon = Icons.Rounded.PlayArrow)
            }
        }
    }
}
