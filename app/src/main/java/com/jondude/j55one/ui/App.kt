package com.jondude.j55one.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.jondude.j55one.audio.EarbudsInfo
import com.jondude.j55one.data.ActionItem
import com.jondude.j55one.data.MicSource
import com.jondude.j55one.data.Passage
import com.jondude.j55one.data.Recording
import com.jondude.j55one.data.Store
import com.jondude.j55one.update.Updater
import kotlinx.coroutines.flow.MutableStateFlow

/** What a screen asks the app to do. The activity fills these in; screenshot tests leave them empty. */
interface Actions {
    fun record() {}
    fun stop() {}
    fun pause() {}
    fun mark() {}
    fun note(text: String) {}
    fun setMic(mic: MicSource) {}
    fun ready(on: Boolean) {}
    fun share(r: Recording, kind: String) {}
    fun readAloud(r: Recording) {}
    fun stopReading() {}
    fun addToCalendar(r: Recording, item: ActionItem) {}
    /** Picks the template for the next summary; the next handoff to Muse uses it. */
    fun resummarize(id: String, templateId: String) {}
    fun retry(id: String) {}
    /** Opens Muse with this recording's transcript and the template's instructions. */
    fun sendToMuse(id: String, part: Int = 0) {}
    /** Files Muse's answer from the clipboard on this recording. */
    fun pasteFromMuse(id: String) {}
    /** Files an answer that named no recording on the one picked. */
    fun fileAnswer(text: String, id: String) {}
    /** Hands a question and the passages found to Muse. */
    fun askMuse(question: String, passages: List<Passage>) {}
    fun exportNow(id: String) {}
    fun pickExportFolder() {}
    fun delete(id: String) {}
    fun importAudio() {}
    fun downloadModels() {}
    fun pickMuseApp(key: String) {}
    fun checkUpdate() {}
    fun installUpdate() {}
}

/** Small bits of state the activity refreshes and the screens read. */
object UiState {
    val earbuds = MutableStateFlow<EarbudsInfo?>(null)
    val reading = MutableStateFlow(false)
    /** A short line shown at the bottom of the screen, like "Opened Muse with it". */
    val toast = MutableStateFlow("")
    /** Apps that take shared text, for picking where transcripts go, as (label, key, isMuse). */
    val shareTargets = MutableStateFlow<List<Triple<String, String, Boolean>>>(emptyList())
    /** Text shared in that looks like a summary but names no recording. */
    val unmatched = MutableStateFlow<String?>(null)
}

enum class Tab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Rounded.Home),
    LIBRARY("Library", Icons.Rounded.GraphicEq),
    ASK("Ask", Icons.Rounded.AutoAwesome),
    SETTINGS("Settings", Icons.Rounded.Settings),
}

/** A page on top of the tabs. */
sealed class Page {
    data class Detail(val id: String) : Page()
    data object Live : Page()
    data object Touch : Page()
    data object Templates : Page()
}

class Nav(start: Tab = Tab.HOME) {
    var tab by mutableStateOf(start)
    val stack = mutableStateListOf<Page>()
    fun open(p: Page) { if (stack.lastOrNull() != p) stack.add(p) }
    fun back(): Boolean = if (stack.isNotEmpty()) { stack.removeAt(stack.lastIndex); true } else if (tab != Tab.HOME) { tab = Tab.HOME; true } else false
}

@Composable
fun J55Ui(store: Store, actions: Actions, nav: Nav = remember { Nav() }) {
    J55Theme {
        GlowBackground {
            val top = nav.stack.lastOrNull()
            BackHandler(enabled = top != null || nav.tab != Tab.HOME) { nav.back() }
            Column(Modifier.fillMaxSize()) {
                UpdateBanner(actions)
                Box(Modifier.weight(1f)) {
                    AnimatedContent(targetState = top ?: nav.tab, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "page") { target ->
                        when (target) {
                            is Page.Detail -> DetailScreen(store, target.id, actions, onBack = { nav.back() })
                            Page.Live -> LiveScreen(actions, onBack = { nav.back() })
                            Page.Touch -> TouchScreen(onBack = { nav.back() })
                            Page.Templates -> TemplatesScreen(store, onBack = { nav.back() })
                            Tab.HOME -> HomeScreen(store, actions, nav)
                            Tab.LIBRARY -> LibraryScreen(store, actions, nav)
                            Tab.ASK -> AskScreen(store, actions, nav)
                            Tab.SETTINGS -> SettingsScreen(store, actions, nav)
                            else -> Unit
                        }
                    }
                    if (top == null) BottomNav(nav, Modifier.align(Alignment.BottomCenter))
                    Toast(Modifier.align(Alignment.BottomCenter).padding(bottom = if (top == null) 104.dp else 24.dp))
                }
                UnmatchedAnswer(store, actions)
            }
        }
    }
}

@Composable
private fun Toast(modifier: Modifier) {
    val msg by UiState.toast.collectAsState()
    androidx.compose.runtime.LaunchedEffect(msg) {
        if (msg.isNotBlank()) { kotlinx.coroutines.delay(4_500); UiState.toast.value = "" }
    }
    if (msg.isBlank()) return
    Box(
        modifier.navigationBarsPadding().padding(horizontal = 24.dp)
            .glass(RoundedCornerShape(18.dp), fill = androidx.compose.ui.graphics.SolidColor(Color(0xF0211F45)))
            .clickable { UiState.toast.value = "" }
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) { Text(msg, style = T.body) }
}

@Composable
private fun UpdateBanner(actions: Actions) {
    val rel by Updater.available.collectAsState()
    val progress by Updater.progress.collectAsState()
    val r = rel ?: return
    GlassCard(Modifier.statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth(), padding = androidx.compose.foundation.layout.PaddingValues(14.dp), corner = 22.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(38.dp).clip(CircleShape).background(violetFill), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Update available", style = T.head)
                Text(if (progress >= 0f) "Downloading ${(progress * 100).toInt()}%" else "J55 One ${r.tag} is ready to install", style = T.small)
            }
            if (progress < 0f) {
                Text("Later", style = T.small, modifier = Modifier.clickable { Updater.later() }.padding(8.dp))
                Text("Update", style = T.head.copy(color = C.violetLight), modifier = Modifier.clickable { actions.installUpdate() }.padding(8.dp))
            }
        }
    }
}

@Composable
private fun BottomNav(nav: Nav, modifier: Modifier) {
    Row(
        modifier
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 14.dp)
            .fillMaxWidth()
            .height(68.dp)
            .glass(RoundedCornerShape(34.dp), fill = androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xE61A1B36), Color(0xF00E0F22))))
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceAround,
    ) {
        Tab.entries.forEach { t ->
            val on = nav.tab == t
            Column(
                Modifier
                    .clip(RoundedCornerShape(24.dp))
                    .clickable(role = Role.Tab, onClickLabel = t.label) { nav.tab = t }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.size(width = 44.dp, height = 28.dp).clip(RoundedCornerShape(14.dp)).background(if (on) violetFill else androidx.compose.ui.graphics.SolidColor(Color.Transparent)),
                    contentAlignment = Alignment.Center,
                ) { Icon(t.icon, contentDescription = t.label, tint = if (on) Color.White else C.muted, modifier = Modifier.size(20.dp)) }
                Spacer(Modifier.height(3.dp))
                Text(t.label, style = T.label.copy(color = if (on) C.text else C.faint))
            }
        }
    }
}

/** Space at the bottom of a tab so the floating bar never covers the last card. */
@Composable
fun NavSpacer() = Spacer(Modifier.navigationBarsPadding().height(110.dp))

@Composable
fun TopBar(title: String, onBack: () -> Unit, modifier: Modifier = Modifier, trailing: @Composable () -> Unit = {}) {
    Row(modifier.statusBarsPadding().fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(42.dp).glass(CircleShape).clickable(role = Role.Button, onClickLabel = "Back", onClick = onBack),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = C.text, modifier = Modifier.size(20.dp)) }
        Spacer(Modifier.width(14.dp))
        Text(title, style = T.title, modifier = Modifier.weight(1f), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        trailing()
    }
}

@Composable
fun rememberSaveableText(initial: String = "") = rememberSaveable { mutableStateOf(initial) }

/** Muse's answer came back without its reference line: ask which recording it belongs to, waiting ones first. */
@Composable
private fun UnmatchedAnswer(store: Store, actions: Actions) {
    val text by UiState.unmatched.collectAsState()
    val pending = text ?: return
    val recs by store.recordings.collectAsState()
    val choices = remember(recs) {
        val waiting = recs.filter { it.stage == com.jondude.j55one.data.Stage.MUSE }.sortedByDescending { maxOf(it.sentToMuseAt, it.startedAt) }
        (waiting + recs.filter { it !in waiting && it.segments.isNotEmpty() }).take(8)
    }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = { UiState.unmatched.value = null },
        containerColor = C.bg1,
        title = { Text("Which recording is this answer for?", style = T.title) },
        text = {
            Column {
                if (choices.isEmpty()) Text("There are no transcribed recordings to file it on yet.", style = T.body)
                choices.forEach { r ->
                    SettingRow(r.title, sub = Fmt.span(r), onClick = { actions.fileAnswer(pending, r.id) })
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton({ UiState.unmatched.value = null }) { Text("Not now", style = T.body) }
        },
    )
}
