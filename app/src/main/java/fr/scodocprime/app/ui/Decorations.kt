package fr.scodocprime.app.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Fond décoratif du thème, dessiné derrière toute l'appli. */
@Composable
fun ThemeDecoration(deco: Deco, modifier: Modifier = Modifier.fillMaxSize()) {
    when (deco) {
        Deco.None -> {}
        Deco.Paper -> PaperLines(modifier)
        Deco.Matrix -> MatrixRain(modifier)
        Deco.Synth -> SynthGrid(modifier)
        Deco.Grain -> FilmGrain(modifier)
        Deco.Clouds -> Clouds(modifier)
        Deco.Casino -> CasinoCoins(modifier)
        Deco.Doily -> Doily(modifier)
        Deco.Kawaii -> KawaiiBackground(modifier)
        Deco.Glitch -> GlitchNoise(modifier)
    }
}

@Composable
private fun phase(durationMs: Int, label: String): Float {
    val t = rememberInfiniteTransition(label = label)
    val p by t.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMs, easing = LinearEasing)),
        label = label,
    )
    return p
}

/** Copie double : lignes bleues + marge rouge. */
@Composable
private fun PaperLines(modifier: Modifier) {
    Canvas(modifier) {
        val step = 30.dp2px(density)
        var y = step * 3
        while (y < size.height) {
            drawLine(Color(0x552196F3), Offset(0f, y), Offset(size.width, y), strokeWidth = 1.5f)
            y += step
        }
        val x = 36.dp2px(density)
        drawLine(Color(0x88E53935), Offset(x, 0f), Offset(x, size.height), strokeWidth = 2.5f)
    }
}

private fun Int.dp2px(density: Float) = this * density

/** Terminal : pluie de caractères verts. */
@Composable
private fun MatrixRain(modifier: Modifier) {
    val p = phase(9000, "matrix")
    val measurer = rememberTextMeasurer()
    val cols = remember {
        val chars = "01アイウエオカキクケコ<>/{}#$%&*+=ScoDoc"
        List(18) {
            Triple(
                Random.nextFloat(),
                0.4f + Random.nextFloat() * 0.8f,
                (0 until 14).map { chars[Random.nextInt(chars.length)] }.joinToString("\n"),
            )
        }
    }
    val style = TextStyle(color = Color(0x3333FF66), fontSize = 14.sp, fontFamily = FontFamily.Monospace, lineHeight = 16.sp)
    Canvas(modifier) {
        val colW = size.width / cols.size
        cols.forEachIndexed { i, (offset, speed, text) ->
            val total = size.height + 300f
            val y = ((offset + p * speed) % 1f) * total - 300f
            drawText(measurer, text, Offset(i * colW, y), style)
        }
    }
}

/** Synthwave : soleil rayé + grille en perspective qui défile. */
@Composable
private fun SynthGrid(modifier: Modifier) {
    val p = phase(2500, "synth")
    Canvas(modifier) {
        val horizon = size.height * 0.62f
        val cx = size.width / 2
        val r = size.width * 0.32f
        // Soleil
        drawCircle(
            Brush.verticalGradient(listOf(Color(0xFFFFE259), Color(0xFFFF2BD6)), startY = horizon - 2 * r, endY = horizon),
            radius = r, center = Offset(cx, horizon - r * 0.35f), alpha = 0.45f,
        )
        // Rayures du soleil
        for (k in 0 until 6) {
            val y = horizon - r * 0.35f + k * r * 0.12f
            drawRect(Color(0xFF14002B), Offset(cx - r, y), Size(2 * r, 3f + k * 1.6f))
        }
        drawRect(Color(0xFF14002B), Offset(0f, horizon), Size(size.width, size.height - horizon))
        val grid = Color(0x99FF2BD6)
        drawLine(Color(0xCC00E5FF), Offset(0f, horizon), Offset(size.width, horizon), strokeWidth = 3f)
        // Lignes horizontales (perspective, défilent vers le bas)
        for (i in 0 until 14) {
            val t = ((i + p) / 14f)
            val y = horizon + (size.height - horizon) * t * t
            drawLine(grid, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.5f)
        }
        // Lignes de fuite
        for (i in -10..10) {
            val xb = cx + i * size.width * 0.18f
            drawLine(grid, Offset(cx + i * 6f, horizon), Offset(xb, size.height), strokeWidth = 1.5f)
        }
    }
}

/** Film noir : grain de pellicule + vignettage. */
@Composable
private fun FilmGrain(modifier: Modifier) {
    val p = phase(400, "grain")
    Canvas(modifier) {
        val rnd = Random((p * 8).toInt())
        repeat(260) {
            drawCircle(
                Color.White.copy(alpha = 0.05f + rnd.nextFloat() * 0.07f),
                radius = 0.8f + rnd.nextFloat() * 1.6f,
                center = Offset(rnd.nextFloat() * size.width, rnd.nextFloat() * size.height),
            )
        }
        drawRect(
            Brush.radialGradient(
                listOf(Color.Transparent, Color(0xCC000000)),
                center = Offset(size.width / 2, size.height / 2), radius = size.maxDimension * 0.75f,
            ),
        )
    }
}

/** Météo : nuages qui passent. */
@Composable
private fun Clouds(modifier: Modifier) {
    val p = phase(60000, "clouds")
    val clouds = remember { List(6) { Triple(Random.nextFloat(), 0.05f + Random.nextFloat() * 0.7f, 0.6f + Random.nextFloat() * 0.9f) } }
    Canvas(modifier) {
        clouds.forEach { (x0, y0, s) ->
            val w = 140f * s * density / 2
            val x = ((x0 + p * (0.5f + s / 2)) % 1.3f) * (size.width + 2 * w) - w
            val y = y0 * size.height
            val c = Color.White.copy(alpha = 0.55f)
            drawCircle(c, w * 0.35f, Offset(x, y))
            drawCircle(c, w * 0.45f, Offset(x + w * 0.4f, y - w * 0.15f))
            drawCircle(c, w * 0.32f, Offset(x + w * 0.85f, y))
            drawRect(c, Offset(x, y - w * 0.05f), Size(w * 0.85f, w * 0.33f))
        }
    }
}

/** Casino : tapis vert + pièces d'or qui tombent. */
@Composable
private fun CasinoCoins(modifier: Modifier) {
    val p = phase(7000, "coins")
    val coins = remember { List(16) { Triple(Random.nextFloat(), Random.nextFloat(), 0.5f + Random.nextFloat()) } }
    Canvas(modifier) {
        // Motif losanges du tapis
        val step = 48f * density / 2
        var y = 0f
        var row = 0
        while (y < size.height) {
            var x = if (row % 2 == 0) 0f else step / 2
            while (x < size.width) {
                drawCircle(Color(0x14FFC94A), 2.5f, Offset(x, y))
                x += step
            }
            y += step / 2
            row++
        }
        coins.forEach { (x0, y0, s) ->
            val cy = ((y0 + p * s) % 1f) * (size.height + 80f) - 40f
            val cx = x0 * size.width
            val r = 9f * s * density / 2
            val squash = kotlin.math.abs(cos((p * 6 + x0 * 10) * PI.toFloat()))
            drawOval(Color(0x99FFC94A), Offset(cx - r * squash, cy - r), Size(2 * r * squash + 1f, 2 * r))
            drawOval(Color(0xCCB8860B), Offset(cx - r * squash, cy - r), Size(2 * r * squash + 1f, 2 * r), style = Stroke(2f))
        }
    }
}

/** Mamie : napperon en dentelle. */
@Composable
private fun Doily(modifier: Modifier) {
    Canvas(modifier) {
        val c = Color(0x339C4F7A)
        val step = 120f * density / 2
        var y = step / 2
        var row = 0
        while (y < size.height + step) {
            var x = if (row % 2 == 0) step / 2 else step
            while (x < size.width + step) {
                val r = step * 0.32f
                drawCircle(c, r, Offset(x, y), style = Stroke(2f))
                for (k in 0 until 12) {
                    val a = k * (2 * PI / 12)
                    drawCircle(c, r * 0.22f, Offset(x + (r * 1.15f * cos(a)).toFloat(), y + (r * 1.15f * sin(a)).toFloat()), style = Stroke(1.5f))
                }
                x += step
            }
            y += step * 0.87f
            row++
        }
    }
}

/** Glitch : lignes de balayage + barres colorées qui « buggent » par moments. */
@Composable
private fun GlitchNoise(modifier: Modifier) {
    val p = phase(2400, "glitch")
    Canvas(modifier) {
        // Lignes de balayage façon vieil écran
        var y = 0f
        while (y < size.height) {
            drawRect(Color(0x10FFFFFF), Offset(0f, y), Size(size.width, 1.5f))
            y += 4f
        }
        // Une « crise » de glitch environ un tiers du temps
        val frame = (p * 20).toInt()
        val rnd = Random(frame * 7919)
        if (rnd.nextFloat() < 0.35f) {
            repeat(3 + rnd.nextInt(5)) {
                val by = rnd.nextFloat() * size.height
                val bh = 2f + rnd.nextFloat() * 18f
                val bx = rnd.nextFloat() * size.width * 0.6f
                val bw = size.width * (0.2f + rnd.nextFloat() * 0.7f)
                val c = if (rnd.nextBoolean()) Color(0x55FF2BD6) else Color(0x5500F0FF)
                drawRect(c, Offset(bx, by), Size(bw, bh))
            }
        }
        // Bord légèrement teinté RVB
        drawRect(Color(0x18FF2BD6), Offset(0f, 0f), Size(3f, size.height))
        drawRect(Color(0x1800F0FF), Offset(size.width - 3f, 0f), Size(3f, size.height))
    }
}
