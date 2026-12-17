package com.jondude.j55one.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.jondude.j55one.data.Search
import com.jondude.j55one.data.Stage
import com.jondude.j55one.data.Store

private enum class Filter(val label: String) { ALL("All"), MARKED("Marked"), MUSE("For Muse"), TODO("Has to-dos") }

@Composable
fun LibraryScreen(store: Store, actions: Actions, nav: Nav) {
    val recs by store.recordings.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(Filter.ALL) }
    val shown = Search.filter(query, recs).filter {
        when (filter) {
            Filter.ALL -> true
            Filter.MARKED -> it.highlights.isNotEmpty()
            Filter.MUSE -> it.stage == Stage.MUSE
            Filter.TODO -> it.summaries.any { s -> s.actionItems.isNotEmpty() }
        }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Column(Modifier.statusBarsPadding()) {
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Library", style = T.hero)
                        Text("${recs.size} recordings · ${Fmt.length(recs.sumOf { it.durationMs })}", style = T.small)
                    }
                    GlassButton("Import", onClick = { actions.importAudio() }, icon = Icons.Rounded.FileUpload)
                }
                Spacer(Modifier.height(16.dp))
                GlassField(query, { query = it }, "Search titles and anything that was said")
                Spacer(Modifier.height(12.dp))
                ChoiceChips(Filter.entries, filter, { it.label }, { filter = it })
                Spacer(Modifier.height(4.dp))
            }
        }
        if (shown.isEmpty()) item {
            GlassCard(Modifier.fillMaxWidth()) {
                Text(if (recs.isEmpty()) "Nothing recorded yet" else "No matches", style = T.head)
                Text(if (recs.isEmpty()) "Tap an earbud or the Record button on Home to start." else "Try other words or another filter.", style = T.small)
            }
        }
        items(shown, key = { it.id }) { r -> RecordingCard(r, onClick = { nav.open(Page.Detail(r.id)) }) }
        item { NavSpacer() }
    }
}
