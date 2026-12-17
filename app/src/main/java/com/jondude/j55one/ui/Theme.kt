package com.jondude.j55one.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jondude.j55one.R

/** Deep navy, frosted glass and a violet glow. */
object C {
    val bg0 = Color(0xFF05060F)
    val bg1 = Color(0xFF0B0D24)
    val violet = Color(0xFF8B5CF6)
    val violetLight = Color(0xFFB79CFF)
    val violetDeep = Color(0xFF5B3FD6)
    val indigo = Color(0xFF3B3FD8)
    val text = Color(0xFFF4F2FF)
    val muted = Color(0xFFA6A2C6)
    val faint = Color(0xFF6E6A8E)
    val glass = Color(0x14FFFFFF)
    val glassHi = Color(0x24FFFFFF)
    val line = Color(0x1FFFFFFF)
    val good = Color(0xFF5EE6A8)
    val warn = Color(0xFFFFC46B)
    val bad = Color(0xFFFF6B8A)
}

val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
)

object T {
    val hero = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 36.sp, color = C.text, letterSpacing = (-0.5).sp)
    val title = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp, color = C.text)
    val head = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp, color = C.text)
    val body = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp, color = C.text)
    val small = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp, color = C.muted)
    val label = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp, color = C.muted, letterSpacing = 0.3.sp)
    val big = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 52.sp, lineHeight = 58.sp, color = C.text, letterSpacing = (-1).sp)
}

@Composable
fun J55Theme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = C.violet, onPrimary = Color.White, secondary = C.violetLight, background = C.bg0, surface = C.bg1,
            onSurface = C.text, onBackground = C.text, surfaceVariant = C.bg1, onSurfaceVariant = C.muted, outline = C.line, error = C.bad,
        ),
        content = content,
    )
}

/** The dark backdrop with two soft violet glows, like light behind frosted glass. */
@Composable
fun GlowBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(C.bg1, C.bg0, C.bg0)))
            .drawBehind {
                drawCircle(
                    Brush.radialGradient(listOf(C.violet.copy(alpha = 0.42f), Color.Transparent), center = Offset(size.width * 0.92f, size.height * 0.08f), radius = size.width * 0.75f),
                    radius = size.width * 0.75f, center = Offset(size.width * 0.92f, size.height * 0.08f),
                )
                drawCircle(
                    Brush.radialGradient(listOf(C.indigo.copy(alpha = 0.30f), Color.Transparent), center = Offset(size.width * 0.05f, size.height * 0.55f), radius = size.width * 0.7f),
                    radius = size.width * 0.7f, center = Offset(size.width * 0.05f, size.height * 0.55f),
                )
                drawCircle(
                    Brush.radialGradient(listOf(C.violetDeep.copy(alpha = 0.22f), Color.Transparent), center = Offset(size.width * 0.7f, size.height * 1.0f), radius = size.width * 0.8f),
                    radius = size.width * 0.8f, center = Offset(size.width * 0.7f, size.height * 1.0f),
                )
            },
        content = content,
    )
}

val glassBorder = Brush.linearGradient(listOf(Color(0x40FFFFFF), Color(0x0DFFFFFF), Color(0x26B79CFF)))
val glassFill = Brush.verticalGradient(listOf(Color(0x1EFFFFFF), Color(0x0AFFFFFF)))
val violetFill = Brush.linearGradient(listOf(Color(0xFF9D74FF), Color(0xFF6A43E8)))

fun Modifier.glass(shape: Shape = RoundedCornerShape(26.dp), fill: Brush = glassFill): Modifier =
    this.clip(shape).background(fill).border(BorderStroke(1.dp, glassBorder), shape)

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(18.dp),
    corner: Dp = 26.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(corner)
    Column(
        modifier.glass(shape).let { if (onClick != null) it.clickable(onClick = onClick) else it }.padding(padding),
        content = content,
    )
}

/** A round icon button; the chosen one glows with a violet ring. */
@Composable
fun RoundButton(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 62.dp) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(size)
                .drawBehind {
                    if (selected) drawCircle(Brush.radialGradient(listOf(C.violet.copy(alpha = 0.55f), Color.Transparent)), radius = this.size.minDimension * 0.85f)
                }
                .clip(CircleShape)
                .background(if (selected) violetFill else glassFill)
                .border(BorderStroke(if (selected) 2.dp else 1.dp, if (selected) Brush.linearGradient(listOf(C.violetLight, C.violet)) else glassBorder), CircleShape)
                .clickable(role = Role.Button, onClickLabel = label, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, contentDescription = label, tint = if (selected) Color.White else C.muted, modifier = Modifier.size(size * 0.4f)) }
        Spacer(Modifier.height(8.dp))
        Text(label, style = T.label.copy(color = if (selected) C.text else C.muted))
    }
}

/** The main call to action: a glowing violet pill. */
@Composable
fun VioletButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true) {
    Row(
        modifier
            .height(54.dp)
            .clip(RoundedCornerShape(27.dp))
            .background(if (enabled) violetFill else glassFill)
            .border(BorderStroke(1.dp, Color(0x33FFFFFF)), RoundedCornerShape(27.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
        }
        Text(text, style = T.head.copy(color = if (enabled) Color.White else C.faint))
    }
}

/** A quieter glass pill button. */
@Composable
fun GlassButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, tint: Color = C.text) {
    Row(
        modifier
            .height(44.dp)
            .glass(RoundedCornerShape(22.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = T.body.copy(fontWeight = FontWeight.Medium, color = tint), maxLines = 1)
    }
}

/** An on/off switch drawn to match the glass look. */
@Composable
fun GlassSwitch(checked: Boolean, onChange: (Boolean) -> Unit, label: String, modifier: Modifier = Modifier) {
    val x by animateFloatAsState(if (checked) 1f else 0f, label = "switch")
    Box(
        modifier
            .size(width = 50.dp, height = 30.dp)
            .clip(RoundedCornerShape(15.dp))
            .background(if (checked) violetFill else Brush.linearGradient(listOf(Color(0x26FFFFFF), Color(0x14FFFFFF))))
            .clickable(role = Role.Switch, onClickLabel = label) { onChange(!checked) },
    ) {
        Box(
            Modifier
                .padding(3.dp)
                .offset(x = (20 * x).dp)
                .size(24.dp)
                .clip(CircleShape)
                .background(Color.White),
        )
    }
}

@Composable
fun Chip(text: String, selected: Boolean = false, onClick: (() -> Unit)? = null, color: Color = C.violetLight) {
    val shape = RoundedCornerShape(14.dp)
    Text(
        text,
        style = T.label.copy(color = if (selected) Color.White else color),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .clip(shape)
            .background(if (selected) violetFill else Brush.linearGradient(listOf(color.copy(alpha = 0.14f), color.copy(alpha = 0.08f))))
            .border(1.dp, if (selected) Color(0x33FFFFFF) else color.copy(alpha = 0.25f), shape)
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(horizontal = 12.dp, vertical = 7.dp),
    )
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(top = 6.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = T.head, modifier = Modifier.weight(1f))
        if (action != null && onAction != null) Text(action, style = T.small.copy(color = C.violetLight), modifier = Modifier.clickable(onClick = onAction).padding(4.dp))
    }
}

/** Live level bars, newest on the right. */
@Composable
fun Waveform(levels: List<Float>, modifier: Modifier = Modifier, bars: Int = 48, active: Boolean = true) {
    Canvas(modifier) {
        val n = bars
        val gap = size.width / n
        val w = gap * 0.55f
        val shown = levels.takeLast(n)
        for (i in 0 until n) {
            val v = shown.getOrNull(i - (n - shown.size)) ?: 0f
            val h = (0.06f + v.coerceIn(0f, 1f) * 0.94f) * size.height
            val x = i * gap + (gap - w) / 2
            drawRoundRect(
                brush = if (active) Brush.verticalGradient(listOf(C.violetLight, C.violet)) else Brush.verticalGradient(listOf(C.faint, C.faint)),
                topLeft = Offset(x, (size.height - h) / 2),
                size = Size(w, h),
                cornerRadius = CornerRadius(w / 2, w / 2),
                alpha = if (i < n - shown.size) 0.25f else 1f,
            )
        }
    }
}

/** A smooth curved line with a soft glow fill, for the week chart. */
@Composable
fun SmoothChart(values: List<Float>, modifier: Modifier = Modifier, highlight: Int = values.lastIndex) {
    Canvas(modifier) {
        if (values.isEmpty()) return@Canvas
        val max = (values.maxOrNull() ?: 0f).coerceAtLeast(1f)
        val step = if (values.size > 1) size.width / (values.size - 1) else size.width
        val pts = values.mapIndexed { i, v -> Offset(i * step, size.height * 0.88f - (v / max) * size.height * 0.72f) }
        val line = Path().apply {
            moveTo(pts[0].x, pts[0].y)
            for (i in 1 until pts.size) {
                val a = pts[i - 1]
                val b = pts[i]
                val mx = (a.x + b.x) / 2
                cubicTo(mx, a.y, mx, b.y, b.x, b.y)
            }
        }
        val fill = Path().apply {
            addPath(line)
            lineTo(pts.last().x, size.height)
            lineTo(pts.first().x, size.height)
            close()
        }
        drawPath(fill, Brush.verticalGradient(listOf(C.violet.copy(alpha = 0.45f), Color.Transparent)))
        drawPath(line, Brush.horizontalGradient(listOf(C.indigo, C.violetLight)), style = Stroke(width = 3.dp.toPx()))
        pts.getOrNull(highlight)?.let { p ->
            drawLine(Color(0x33FFFFFF), Offset(p.x, p.y), Offset(p.x, size.height), strokeWidth = 1.dp.toPx())
            drawCircle(C.violet.copy(alpha = 0.35f), radius = 11.dp.toPx(), center = p)
            drawCircle(Color.White, radius = 5.dp.toPx(), center = p)
        }
    }
}

/** A thin progress bar in the violet gradient; negative means "working, no number yet". */
@Composable
fun ProgressBar(value: Float, modifier: Modifier = Modifier) {
    Box(modifier.height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color(0x1AFFFFFF))) {
        val v = if (value < 0f) 0.35f else value.coerceIn(0f, 1f)
        Box(Modifier.fillMaxWidth(v).height(6.dp).clip(RoundedCornerShape(3.dp)).background(violetFill))
    }
}
