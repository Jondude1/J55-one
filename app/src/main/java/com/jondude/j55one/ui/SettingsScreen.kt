package com.jondude.j55one.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.jondude.j55one.BuildConfig
import com.jondude.j55one.asr.ModelFiles
import com.jondude.j55one.data.Prefs
import com.jondude.j55one.data.Store
import com.jondude.j55one.update.Updater

@Composable
fun SettingsScreen(store: Store, actions: Actions, nav: Nav) {
    @Suppress("UNUSED_VARIABLE") val v by Prefs.version.collectAsState()
    val targets by UiState.shareTargets.collectAsState()
    val dl by ModelFiles.progress.collectAsState()
    val status by Updater.status.collectAsState()
    val ctx = LocalContext.current
    val modelsReady = remember(dl) { ModelFiles.allReady(ctx.filesDir) }
    var vocab by remember { mutableStateOf(Prefs.vocabulary) }
    var budName by remember { mutableStateOf(Prefs.earbudName) }
    var showAllApps by remember { mutableStateOf(false) }

    Column(Modifier.verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(14.dp))
        Text("Settings", style = T.hero)
        Spacer(Modifier.height(18.dp))

        SectionTitle("Muse")
        GlassCard(Modifier.fillMaxWidth()) {
            val muse = targets.firstOrNull { it.third }
            Text(
                if (muse != null) "Transcripts go to ${muse.first} on your Muse plan." else "Muse isn't showing as a share target. Pick the app to send to, or install Muse.",
                style = T.small,
            )
            Spacer(Modifier.height(10.dp))
            val chosen = Prefs.museTarget.ifBlank { muse?.second.orEmpty() }
            val list = if (showAllApps) targets else targets.filter { it.third || it.second == chosen }.ifEmpty { targets.take(4) }
            list.forEach { (label, key, _) ->
                SettingRow(label, onClick = { actions.pickMuseApp(key) }) {
                    if (key == chosen) Text("✓", style = T.head.copy(color = C.violetLight))
                }
            }
            if (!showAllApps && targets.size > list.size) Chip("Show other apps", onClick = { showAllApps = true })
            Hairline()
            SettingRow("Open Muse as soon as a transcript is ready", "When J55 One is on screen") {
                GlassSwitch(Prefs.openMuseWhenReady, { Prefs.openMuseWhenReady = it }, "Open Muse when ready")
            }
            Hairline()
            Text("Long recordings", style = T.body)
            Text("If Muse can't take a whole transcript in one message, split it into parts.", style = T.small)
            Spacer(Modifier.height(8.dp))
            ChoiceChips(listOf(0, 100_000, 50_000, 20_000), Prefs.museMaxChars, { if (it == 0) "One message" else "Parts of ${it / 1000}k" }, { Prefs.museMaxChars = it })
        }
        Spacer(Modifier.height(18.dp))

        SectionTitle("Transcribing on this phone")
        GlassCard(Modifier.fillMaxWidth()) {
            val p = dl
            when {
                p != null && p.error.isBlank() -> {
                    Text("Downloading ${p.pack}", style = T.body)
                    Spacer(Modifier.height(8.dp))
                    ProgressBar(if (p.total > 0) p.done.toFloat() / p.total else -1f, Modifier.fillMaxWidth())
                }
                modelsReady -> Text("Speech models are on your phone. Transcripts are written here, with no internet and no minute limits.", style = T.small)
                else -> {
                    Text("The speech models download once (about ${ModelFiles.totalBytes / 1_000_000} MB) from the sherpa-onnx project on GitHub. Wi-Fi is best.", style = T.small)
                    if (p != null && p.error.isNotBlank()) Text(p.error, style = T.small.copy(color = C.bad))
                    Spacer(Modifier.height(10.dp))
                    VioletButton("Download now", { actions.downloadModels() }, icon = Icons.Rounded.CloudDownload)
                }
            }
            Hairline()
            Text("Names and words to spell right", style = T.body)
            Text("Muse gets these with every transcript.", style = T.small)
            Spacer(Modifier.height(8.dp))
            GlassField(vocab, { vocab = it; Prefs.vocabulary = it }, "Vertiv, rPDU, dormakaba, Tanlock, Jenna", singleLine = false, minHeight = 70)
            Hairline()
            SettingRow("Transcribe when a recording stops") { GlassSwitch(Prefs.autoProcess, { Prefs.autoProcess = it }, "Transcribe automatically") }
            SettingRow("Summary style", store.template(Prefs.defaultTemplate).name, onClick = { nav.open(Page.Templates) })
        }
        Spacer(Modifier.height(18.dp))

        SectionTitle("Earbuds")
        GlassCard(Modifier.fillMaxWidth()) {
            Text("Earbuds name", style = T.body)
            Text("Part of the Bluetooth name, used to spot them.", style = T.small)
            Spacer(Modifier.height(8.dp))
            GlassField(budName, { budName = it; Prefs.earbudName = it }, "J55")
            Hairline()
            SettingRow("Get ready when they connect") { GlassSwitch(Prefs.readyWhenConnected, { Prefs.readyWhenConnected = it }, "Ready on connect") }
            SettingRow("Tones in your ear", "Start, stop and mark sounds") { GlassSwitch(Prefs.earcons, { Prefs.earcons = it }, "Tones") }
            SettingRow("Say it out loud", "Like \"Saved, 42 minutes\"") { GlassSwitch(Prefs.spokenConfirm, { Prefs.spokenConfirm = it }, "Spoken confirmations") }
            SettingRow("Touch controls", "What each tap does", onClick = { nav.open(Page.Touch) })
        }
        Spacer(Modifier.height(18.dp))

        SectionTitle("Save to a folder")
        GlassCard(Modifier.fillMaxWidth()) {
            Text(
                if (Prefs.exportFolder.isBlank()) "Pick a folder, like your Obsidian vault, and finished notes are saved there as Markdown."
                else "Notes are saved to the folder you picked.",
                style = T.small,
            )
            Spacer(Modifier.height(10.dp))
            GlassButton(if (Prefs.exportFolder.isBlank()) "Pick a folder" else "Change folder", { actions.pickExportFolder() }, icon = Icons.Rounded.Folder)
            if (Prefs.exportFolder.isNotBlank()) {
                SettingRow("Save each note when it's done") { GlassSwitch(Prefs.autoExport, { Prefs.autoExport = it }, "Save automatically") }
            }
        }
        Spacer(Modifier.height(18.dp))

        SectionTitle("Updates")
        GlassCard(Modifier.fillMaxWidth()) {
            Text("J55 One ${BuildConfig.VERSION_NAME}", style = T.head)
            Text(status.ifBlank { "Checks for new versions on its own." }, style = T.small)
            Spacer(Modifier.height(10.dp))
            GlassButton("Check for updates", { actions.checkUpdate() }, icon = Icons.Rounded.SystemUpdate)
        }
        NavSpacer()
    }
}
