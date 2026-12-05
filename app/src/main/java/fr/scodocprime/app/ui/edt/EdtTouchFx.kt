package fr.scodocprime.app.ui.edt

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import fr.scodocprime.app.ui.LocalTouch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private const val BURST_MS = 600L
private const val MAX_PARTICLES = 12

private class Burst(val pos: Offset, val start: Long, val seed: Int)

/** Arc-en-ciel et Divin réagissent déjà au doigt partout (LegendOverlay) : rien de plus ici. */
private val NO_FX = setOf("arcenciel", "divin")

/**
 * Seul effet de thème sur l'emploi du temps : une lueur douce sous le doigt et une petite gerbe
 * de ~600 ms au tap. Dessin seul (aucune gestion de gestes) : ne bloque ni les taps ni les glissements.
 */
@Composable
fun EdtTouchFx(themeId: String, modifier: Modifier) {
    if (themeId in NO_FX) return
    val touch = LocalTouch.current
    val primary = MaterialTheme.colorScheme.primary
    var origin by remember { mutableStateOf(Offset.Zero) }
    val bursts = remember { mutableStateListOf<Burst>() }
    var frame by remember { mutableLongStateOf(0L) }
    val trail = remember { ArrayDeque<Pair<Offset, Long>>() }

    val lastTap = touch.taps.lastOrNull()
    LaunchedEffect(lastTap?.id) {
        val t = lastTap ?: return@LaunchedEffect
        if (SystemClock.uptimeMillis() - t.time < 300) bursts.add(Burst(t.pos, t.time, t.id.toInt()))
    }
    val animating = touch.down || bursts.isNotEmpty() || trail.isNotEmpty()
    LaunchedEffect(animating) {
        while (animating) {
            withFrameNanos { frame = it }
            val now = SystemClock.uptimeMillis()
            bursts.removeAll { now - it.start > BURST_MS }
            if (themeId == "bureau98") {
                touch.pos?.let { p -> if (touch.down && (trail.lastOrNull()?.first != p)) trail.addLast(p to now) }
                while (trail.isNotEmpty() && now - trail.first().second > 400) trail.removeFirst()
                while (trail.size > 10) trail.removeFirst()
            }
            if (!touch.down && bursts.isEmpty() && trail.isEmpty()) break
        }
    }

    Canvas(modifier.clipToBounds().onGloballyPositioned { origin = it.positionInRoot() }) {
        if (frame < 0) return@Canvas // lit `frame` pour redessiner à chaque image
        val now = SystemClock.uptimeMillis()
        val pos = touch.pos
        if (touch.down && pos != null) glow(themeId, pos - origin, primary)
        if (themeId == "bureau98") for ((p, t) in trail) {
            val a = 1f - (now - t) / 400f
            val s = 6.dp(this)
            drawRect(Color.Black.copy(alpha = 0.5f * a), topLeft = p - origin - Offset(s / 2, s / 2), size = Size(s, s))
        }
        for (b in bursts) burst(themeId, b, ((now - b.start) / BURST_MS.toFloat()).coerceIn(0f, 1f), origin, primary)
    }
}

private fun Int.dp(d: DrawScope) = this * d.density

private fun DrawScope.glow(themeId: String, c: Offset, primary: Color) {
    val color = when (themeId) {
        "kawaii" -> Color(0xFFFF6FB5)
        "casino", "noiror" -> Color(0xFFD4AF37)
        "aquarium" -> Color(0xFF4FC3F7)
        "cosmos" -> Color(0xFFB39DDB)
        "bureau98" -> null
        "neant" -> null
        else -> primary
    } ?: return
    val r = 48.dp(this).toFloat()
    drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.18f), Color.Transparent), center = c, radius = r), radius = r, center = c)
}

private fun DrawScope.emoji(text: String, at: Offset, sizePx: Float, alpha: Float) {
    drawIntoCanvas {
        val paint = android.graphics.Paint().apply {
            textSize = sizePx
            textAlign = android.graphics.Paint.Align.CENTER
            this.alpha = (alpha * 255).toInt().coerceIn(0, 255)
        }
        it.nativeCanvas.drawText(text, at.x, at.y + sizePx / 3, paint)
    }
}

private fun DrawScope.burst(themeId: String, b: Burst, t: Float, origin: Offset, primary: Color) {
    val c = b.pos - origin
    val fade = 1f - t
    val rnd = Random(b.seed)
    val d = density
    when (themeId) {
        "kawaii", "casino" -> {
            val glyphs = if (themeId == "kawaii") listOf("💖", "✨") else listOf("🪙", "♠️")
            repeat(8) { i ->
                val ang = rnd.nextFloat() * 2 * PI.toFloat()
                val dist = (30 + rnd.nextFloat() * 40) * d * t
                val fall = if (themeId == "casino") 60 * d * t * t else -30 * d * t
                emoji(glyphs[i % 2], c + Offset(cos(ang) * dist, sin(ang) * dist + fall), 16 * d, fade)
            }
        }
        "noiror" -> repeat(MAX_PARTICLES) {
            val ang = rnd.nextFloat() * 2 * PI.toFloat()
            val dist = (20 + rnd.nextFloat() * 40) * d
            val a = c + Offset(cos(ang), sin(ang)) * (dist * t)
            val bEnd = c + Offset(cos(ang), sin(ang)) * (dist * t + 6 * d)
            drawLine(Color(0xFFE8C766).copy(alpha = fade), a, bEnd, strokeWidth = 2 * d)
        }
        "aquarium" -> repeat(8) {
            val x = (rnd.nextFloat() - 0.5f) * 40 * d + sin(t * 8 + it) * 4 * d
            val y = -(rnd.nextFloat() * 30 + 40) * d * t
            val r = (3 + rnd.nextFloat() * 5) * d
            drawCircle(Color(0xFF81D4FA).copy(alpha = 0.8f * fade), radius = r, center = c + Offset(x, y), style = Stroke(1.5f * d))
        }
        "cosmos" -> repeat(10) {
            val ang = rnd.nextFloat() * 2 * PI.toFloat()
            val dist = (15 + rnd.nextFloat() * 45) * d * t
            val p = c + Offset(cos(ang) * dist, sin(ang) * dist)
            val s = (2 + rnd.nextFloat() * 2) * d * (0.6f + 0.4f * sin(t * 20 + it))
            val col = if (it % 3 == 0) Color(0xFFFFF59D) else Color.White
            drawLine(col.copy(alpha = fade), p - Offset(s, 0f), p + Offset(s, 0f), strokeWidth = 1.2f * d)
            drawLine(col.copy(alpha = fade), p - Offset(0f, s), p + Offset(0f, s), strokeWidth = 1.2f * d)
        }
        "bureau98" -> {
            val s = 14 * d
            val col = Color.Black.copy(alpha = fade)
            drawLine(col, c - Offset(s, 0f), c + Offset(s, 0f), strokeWidth = 2 * d)
            drawLine(col, c - Offset(0f, s), c + Offset(0f, s), strokeWidth = 2 * d)
            drawRect(col, topLeft = c - Offset(s * 0.5f, s * 0.5f), size = Size(s, s), style = Stroke(1 * d))
        }
        "neant" -> drawCircle(Color.Black.copy(alpha = 0.35f * fade), radius = (8 + 50 * t) * d, center = c, style = Stroke(2 * d))
        else -> {
            drawCircle(primary.copy(alpha = 0.35f * fade), radius = (8 + 44 * t) * d, center = c, style = Stroke(2.5f * d))
            drawCircle(primary.copy(alpha = 0.12f * fade), radius = (8 + 44 * t) * d, center = c)
        }
    }
}
