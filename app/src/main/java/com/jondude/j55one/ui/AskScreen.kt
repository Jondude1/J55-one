package com.jondude.j55one.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jondude.j55one.data.Passage
import com.jondude.j55one.data.Search
import com.jondude.j55one.data.Store

/**
 * Ask across every recording. J55 One finds the passages that match on the phone, shows them with
 * links back to the moment, and hands the question plus those passages to Muse for the answer.
 */
@Composable
fun AskScreen(store: Store, actions: Actions, nav: Nav) {
    val recs by store.recordings.collectAsState()
    var question by rememberSaveable { mutableStateOf("") }
    var asked by rememberSaveable { mutableStateOf("") }
    val found: List<Passage> = if (asked.isBlank()) emptyList() else Search.rank(asked, recs.filter { it.segments.isNotEmpty() })
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Column(Modifier.statusBarsPadding()) {
                Spacer(Modifier.height(14.dp))
                Text("Ask your recordings", style = T.hero)
                Text("Find what was said, then let Muse answer from it.", style = T.small)
                Spacer(Modifier.height(16.dp))
                GlassField(question, { question = it }, "What did we decide about the door controller?", singleLine = false, minHeight = 80, onDone = { asked = question })
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassButton("Find", { asked = question }, icon = Icons.Rounded.Search)
                    VioletButton("Ask Muse", {
                        asked = question
                        actions.askMuse(question, Search.rank(question, recs.filter { it.segments.isNotEmpty() }))
                    }, icon = Icons.Rounded.AutoAwesome, enabled = question.isNotBlank())
                }
            }
        }
        if (asked.isNotBlank() && found.isEmpty()) item {
            GlassCard(Modifier.fillMaxWidth()) {
                Text("Nothing matched", style = T.head)
                Text("Try the words people would have said out loud.", style = T.small)
            }
        }
        if (found.isNotEmpty()) item { SectionTitle("What was said") }
        items(found, key = { "${it.recordingId}-${it.startMs}" }) { p ->
            GlassCard(Modifier.fillMaxWidth(), onClick = { nav.open(Page.Detail(p.recordingId)) }) {
                Row {
                    Chip("R${p.ref}")
                    Spacer(Modifier.height(0.dp))
                }
                Spacer(Modifier.height(8.dp))
                Text(p.title, style = T.head, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${Fmt.date(p.date)} · at ${Fmt.clock(p.startMs)}", style = T.small)
                Spacer(Modifier.height(6.dp))
                Text(p.text, style = T.body, maxLines = 5, overflow = TextOverflow.Ellipsis)
            }
        }
        item { NavSpacer() }
    }
}
