package com.jondude.j55one.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.jondude.j55one.data.Prefs
import com.jondude.j55one.data.TapAction
import com.jondude.j55one.service.Live
import com.jondude.j55one.service.LiveState

/** What each earbud tap does, and a live test that shows what the phone heard. */
@Composable
fun TouchScreen(onBack: () -> Unit) {
    @Suppress("UNUSED_VARIABLE") val v by Prefs.version.collectAsState()
    val live by Live.state.collectAsState()
    Column(Modifier.fillMaxSize()) {
        TopBar("Touch controls", onBack)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Text("Your J55 sends a tap to the phone like a media button. Pick what each one does.", style = T.small)
            Spacer(Modifier.height(16.dp))
            TapCard("Single tap", "Either earbud", Prefs.singleTap) { Prefs.singleTap = it }
            Spacer(Modifier.height(12.dp))
            TapCard("Double tap, right", "Usually sent as Next track", Prefs.doubleTap) { Prefs.doubleTap = it }
            Spacer(Modifier.height(12.dp))
            TapCard("Double tap, left", "Usually sent as Previous track", Prefs.leftDoubleTap) { Prefs.leftDoubleTap = it }
            Spacer(Modifier.height(16.dp))
            GlassCard(Modifier.fillMaxWidth()) {
                Text("Tap test", style = T.head)
                Spacer(Modifier.height(6.dp))
                val recent = live.lastKey.isNotBlank() && System.currentTimeMillis() - live.lastKeyAt < 60_000
                Text(
                    when {
                        live.mode == LiveState.Mode.IDLE -> "Turn on Ready on Home, then tap an earbud. The tap you make shows here."
                        recent -> "Last heard: ${live.lastKey}"
                        else -> "Tap an earbud now."
                    },
                    style = T.body,
                )
            }
            Spacer(Modifier.navigationBarsPadding().height(30.dp))
        }
    }
}

@Composable
private fun TapCard(title: String, sub: String, value: TapAction, onPick: (TapAction) -> Unit) {
    GlassCard(Modifier.fillMaxWidth()) {
        Text(title, style = T.head)
        Text(sub, style = T.small)
        Spacer(Modifier.height(10.dp))
        ChoiceChips(TapAction.entries, value, { it.label }, onPick)
    }
}
