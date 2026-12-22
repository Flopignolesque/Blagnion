package fr.scodocprime.app.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import fr.scodocprime.app.R
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun KawaiiBackground(modifier: Modifier = Modifier) {
    val base = MaterialTheme.colorScheme.surfaceVariant
    val dark = base.luminance() < 0.5f
    val seeds = remember {
        val random = Random(22)
        List(22) { Triple(random.nextFloat(), random.nextFloat(), random.nextFloat()) }
    }
    val p = rememberInfiniteTransition(label = "kawaii").animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(48_000, easing = LinearEasing)),
        label = "kawaii",
    )
    val colors = if (dark) listOf(Color(0x2E9B5DE5), Color(0x29FF8CC6)) else listOf(Color(0x1AFF2E93), Color(0x1A00B7F0))
    val heartColor = if (dark) Color(0xFFFF8CC6) else Color(0xFFFF5FAF)
    val starColor = if (dark) Color(0xFFFFF59D) else Color(0xFFFFC233)
    Canvas(modifier.background(base)) {
        drawRect(Brush.linearGradient(colors))
        val t = p.value
        for ((x, y0, s) in seeds) {
            val cycles = 2 + (s * 3).toInt()
            val y = (y0 - t * cycles).mod(1f) * size.height
            val r = (3 + s * 6).dp.toPx()
            val alpha = 0.25f + 0.45f * abs(sin((t * 12 + s) * 2 * PI.toFloat()))
            if (s > 0.5f) drawPath(star(x * size.width, y, r * 0.7f), starColor, alpha)
            else drawPath(heart(x * size.width, y, r), heartColor, alpha)
        }
    }
}

private fun heart(x: Float, y: Float, r: Float) = Path().apply {
    moveTo(x, y + r * 0.9f)
    cubicTo(x - r * 1.6f, y - r * 0.2f, x - r * 0.6f, y - r * 1.3f, x, y - r * 0.4f)
    cubicTo(x + r * 0.6f, y - r * 1.3f, x + r * 1.6f, y - r * 0.2f, x, y + r * 0.9f)
    close()
}

private fun star(x: Float, y: Float, r: Float) = Path().apply {
    moveTo(x, y - r * 1.6f)
    lineTo(x + r * 0.4f, y - r * 0.4f)
    lineTo(x + r * 1.6f, y)
    lineTo(x + r * 0.4f, y + r * 0.4f)
    lineTo(x, y + r * 1.6f)
    lineTo(x - r * 0.4f, y + r * 0.4f)
    lineTo(x - r * 1.6f, y)
    lineTo(x - r * 0.4f, y - r * 0.4f)
    close()
}

@Composable
fun KawaiiPortrait(modifier: Modifier = Modifier) {
    Image(painterResource(R.drawable.kawaii_mascot), null, modifier)
}
