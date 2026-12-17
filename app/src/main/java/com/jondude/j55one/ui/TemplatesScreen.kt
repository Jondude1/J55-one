package com.jondude.j55one.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.jondude.j55one.data.Prefs
import com.jondude.j55one.data.Store
import com.jondude.j55one.data.Template
import com.jondude.j55one.data.Templates

/** Summary styles: the built-in ones and your own. Each is the instruction handed to Muse. */
@Composable
fun TemplatesScreen(store: Store, onBack: () -> Unit) {
    val custom by store.customTemplates.collectAsState()
    @Suppress("UNUSED_VARIABLE") val v by Prefs.version.collectAsState()
    var editing by remember { mutableStateOf<Template?>(null) }
    Column(Modifier.fillMaxSize()) {
        TopBar("Summary styles", onBack)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            val e = editing
            if (e != null) {
                TemplateEditor(e, onSave = { store.saveTemplate(it); editing = null }, onCancel = { editing = null },
                    onDelete = if (custom.any { it.id == e.id }) ({ store.deleteTemplate(e.id); editing = null }) else null)
                Spacer(Modifier.height(16.dp))
            } else {
                VioletButton("New style", { editing = Template("custom-${System.currentTimeMillis() % 1_000_000}", "", "", "", builtIn = false) }, Modifier.fillMaxWidth(), icon = Icons.Rounded.Add)
                Spacer(Modifier.height(16.dp))
            }
            (Templates.builtIn + custom).forEach { t ->
                GlassCard(Modifier.fillMaxWidth(), onClick = { editing = t }) {
                    Row {
                        Column(Modifier.weight(1f)) {
                            Text(t.name, style = T.head)
                            Text(t.description, style = T.small)
                        }
                        Spacer(Modifier.width(8.dp))
                        if (Prefs.defaultTemplate == t.id) Chip("Default") else Chip("Make default", onClick = { Prefs.defaultTemplate = t.id })
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
            Spacer(Modifier.navigationBarsPadding().height(30.dp))
        }
    }
}

@Composable
private fun TemplateEditor(t: Template, onSave: (Template) -> Unit, onCancel: () -> Unit, onDelete: (() -> Unit)?) {
    var name by remember(t.id) { mutableStateOf(t.name) }
    var desc by remember(t.id) { mutableStateOf(t.description) }
    var prompt by remember(t.id) { mutableStateOf(t.prompt) }
    GlassCard(Modifier.fillMaxWidth()) {
        Text(if (t.builtIn) "Make your own from ${t.name}" else if (t.name.isBlank()) "New style" else "Edit ${t.name}", style = T.head)
        Spacer(Modifier.height(10.dp))
        GlassField(name, { name = it }, "Name, like Vertiv support call")
        Spacer(Modifier.height(8.dp))
        GlassField(desc, { desc = it }, "One line on what it's for")
        Spacer(Modifier.height(8.dp))
        GlassField(prompt, { prompt = it }, "What Muse should write, in your words", singleLine = false, minHeight = 140)
        Spacer(Modifier.height(12.dp))
        Row {
            VioletButton("Save", {
                val id = if (t.builtIn) "custom-${System.currentTimeMillis() % 1_000_000}" else t.id
                onSave(Template(id, name.trim().ifBlank { "My style" }, desc.trim(), prompt.trim(), builtIn = false))
            }, enabled = prompt.isNotBlank())
            Spacer(Modifier.width(10.dp))
            GlassButton("Cancel", onCancel)
            if (onDelete != null) { Spacer(Modifier.width(10.dp)); GlassButton("Delete", onDelete, tint = C.bad) }
        }
    }
}
