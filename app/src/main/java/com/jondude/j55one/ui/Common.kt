package com.jondude.j55one.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp

/** A text box in the glass style, with a hint when empty. */
@Composable
fun GlassField(
    value: String,
    onChange: (String) -> Unit,
    hint: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    minHeight: Int = 48,
    onDone: (() -> Unit)? = null,
) {
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = singleLine,
        textStyle = T.body.copy(color = C.text),
        cursorBrush = SolidColor(C.violetLight),
        keyboardOptions = KeyboardOptions(imeAction = if (onDone != null) ImeAction.Done else ImeAction.Default),
        keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
        modifier = modifier,
        decorationBox = { inner ->
            Box(
                Modifier.fillMaxWidth().heightIn(min = minHeight.dp).glass(RoundedCornerShape(18.dp)).padding(horizontal = 16.dp, vertical = 13.dp),
                contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart,
            ) {
                if (value.isEmpty()) Text(hint, style = T.body.copy(color = C.faint))
                inner()
            }
        },
    )
}

/** A row in a settings card: title, a line under it, and a control on the right. */
@Composable
fun SettingRow(title: String, sub: String = "", onClick: (() -> Unit)? = null, trailing: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().let { if (onClick != null) it.clickable(onClick = onClick) else it }.padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = T.body.copy(fontWeight = FontWeight.Medium))
            if (sub.isNotBlank()) Text(sub, style = T.small)
        }
        Spacer(Modifier.width(12.dp))
        trailing()
    }
}

/** Chips that pick one of several choices. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> ChoiceChips(options: List<T>, selected: T, label: (T) -> String, onPick: (T) -> Unit, modifier: Modifier = Modifier) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { o -> Chip(label(o), selected = o == selected, onClick = { onPick(o) }) }
    }
}

/** A thin line between rows in a card. */
@Composable
fun Hairline() = Box(Modifier.fillMaxWidth().padding(vertical = 2.dp).heightIn(min = 1.dp, max = 1.dp).background(C.line))

/** Draws simple Markdown (headings, bullets, bold) the way Muse writes it, without a library. */
@Composable
fun MarkdownText(md: String, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        md.lines().forEach { raw ->
            val line = raw.trimEnd()
            val t = line.trimStart()
            val indent = (line.length - t.length).coerceAtMost(12)
            when {
                t.isEmpty() -> Spacer(Modifier.padding(1.dp))
                t.startsWith("#") -> Text(t.trimStart('#').trim().replace("**", ""), style = T.head, modifier = Modifier.padding(top = 6.dp))
                Regex("^([-*•+]|\\d+[.)])\\s+").containsMatchIn(t) -> Row(Modifier.padding(start = (indent * 4).dp)) {
                    val num = Regex("^(\\d+)[.)]").find(t)?.groupValues?.get(1)
                    Text(if (num != null) "$num." else "•", style = T.body.copy(color = C.violetLight), modifier = Modifier.width(22.dp))
                    Text(inline(t.replaceFirst(Regex("^([-*•+]|\\d+[.)])\\s+"), "").replace(Regex("^\\[[ xX]?]\\s*"), "")), style = T.body)
                }
                else -> Text(inline(t), style = T.body)
            }
        }
    }
}

private fun inline(s: String) = androidx.compose.ui.text.buildAnnotatedString {
    val parts = s.split("**")
    parts.forEachIndexed { i, p ->
        if (i % 2 == 1) pushStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.SemiBold, color = C.text))
        append(p.replace("`", ""))
        if (i % 2 == 1) pop()
    }
}
