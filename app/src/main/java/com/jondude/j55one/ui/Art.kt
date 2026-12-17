package com.jondude.j55one.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import com.jondude.j55one.data.Stage
import com.jondude.j55one.data.Recording
import com.jondude.j55one.data.Exporter

/** A pair of glossy earbuds floating in a violet glow, drawn rather than pictured. */
@Composable
fun EarbudsArt(modifier: Modifier = Modifier, lit: Boolean = true) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        drawCircle(
            Brush.radialGradient(listOf(C.violet.copy(alpha = if (lit) 0.55f else 0.2f), Color.Transparent), center = Offset(w * 0.5f, h * 0.55f), radius = w * 0.55f),
            radius = w * 0.55f, center = Offset(w * 0.5f, h * 0.55f),
        )
        bud(Offset(w * 0.36f, h * 0.42f), w * 0.26f, -18f, lit)
        bud(Offset(w * 0.66f, h * 0.50f), w * 0.26f, 14f, lit)
    }
}

private fun DrawScope.bud(center: Offset, s: Float, angle: Float, lit: Boolean) {
    rotate(angle, center) {
        // Stem
        drawRoundRect(
            Brush.verticalGradient(listOf(Color(0xFF2A2B45), Color(0xFF111226)), startY = center.y, endY = center.y + s * 1.5f),
            topLeft = Offset(center.x - s * 0.17f, center.y + s * 0.1f),
            size = Size(s * 0.34f, s * 1.25f),
            cornerRadius = CornerRadius(s * 0.17f, s * 0.17f),
        )
        // Head
        drawCircle(Brush.radialGradient(listOf(Color(0xFF3A3B5E), Color(0xFF14152B)), center = Offset(center.x - s * 0.15f, center.y - s * 0.15f), radius = s * 0.7f), radius = s * 0.5f, center = center)
        // Ear tip
        drawCircle(Brush.radialGradient(listOf(Color(0xFF4A4B70), Color(0xFF22233F)), center = Offset(center.x + s * 0.32f, center.y - s * 0.2f), radius = s * 0.3f), radius = s * 0.24f, center = Offset(center.x + s * 0.34f, center.y - s * 0.18f))
        // Shine
        drawCircle(Color.White.copy(alpha = 0.16f), radius = s * 0.16f, center = Offset(center.x - s * 0.2f, center.y - s * 0.22f))
        // Status light
        drawCircle(if (lit) C.violetLight else C.faint, radius = s * 0.05f, center = Offset(center.x, center.y + s * 0.95f))
        if (lit) drawCircle(C.violet.copy(alpha = 0.4f), radius = s * 0.13f, center = Offset(center.x, center.y + s * 0.95f))
    }
}

object Fmt {
    fun length(ms: Long): String {
        val m = ms / 60_000
        val s = (ms / 1000) % 60
        return when {
            m >= 60 -> "${m / 60} h ${m % 60} min"
            m > 0 -> "$m min"
            else -> "$s sec"
        }
    }

    fun clock(ms: Long) = Exporter.clock(ms)

    fun date(ms: Long) = Exporter.date(ms, "EEE, MMM d · h:mm a")

    fun time(ms: Long) = Exporter.date(ms, "h:mm a")

    /** "Thu, Dec 17, 11:50 AM to 12:42 PM" for lists. */
    fun span(r: Recording) = Exporter.span(r, dateFmt = "MMM d")

    fun stage(r: Recording): String = when (r.stage) {
        Stage.RECORDING -> "Recording"
        Stage.SAVED -> "Saved, waiting its turn"
        Stage.PREPARING -> "Getting speech models"
        Stage.TRANSCRIBING -> if (r.progress >= 0f) "Transcribing ${(r.progress * 100).toInt()}%" else "Transcribing"
        Stage.MUSE -> if (r.sentToMuseAt > 0) "Waiting for Muse's answer" else "Ready for Muse"
        Stage.DONE -> "Ready"
        Stage.FAILED -> "Needs a look"
    }

    fun stageColor(s: Stage): Color = when (s) {
        Stage.DONE -> C.good
        Stage.FAILED -> C.bad
        Stage.SAVED -> C.warn
        Stage.MUSE -> C.violetLight
        else -> C.violetLight
    }
}
