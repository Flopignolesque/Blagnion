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
import androidx.compose.runtime.setValue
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
        Deco.Rainbow -> Rainbow(modifier)
        Deco.Void -> VoidParticles(modifier)
        Deco.Divine -> Divine(modifier)
        Deco.PixelGrid -> PixelGrid(modifier)
        Deco.Aurora -> Aurora(modifier)
        Deco.Vapor -> Vapor(modifier)
        Deco.Cosmos -> Cosmos(modifier)
        Deco.Aquarium -> Aquarium(modifier)
        Deco.Marble -> Marble(modifier)
        Deco.Holo -> Holo(modifier)
        Deco.Hearts -> Hearts(modifier)
        Deco.Steam -> Steam(modifier)
        Deco.Footprints -> Footprints(modifier)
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

// =====================================================================
// Décors des thèmes de la boutique
// =====================================================================

/** Pixel console : grille de pixels discrète. */
@Composable
private fun PixelGrid(modifier: Modifier) {
    Canvas(modifier) {
        val step = 6f * density
        val c = Color(0x140F380F)
        var x = 0f
        while (x < size.width) {
            drawLine(c, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
            x += step
        }
        var y = 0f
        while (y < size.height) {
            drawLine(c, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
            y += step
        }
    }
}

/** Aurore boréale : rubans lumineux qui ondulent + étoiles. */
@Composable
private fun Aurora(modifier: Modifier) {
    val p = phase(14000, "aurora")
    val stars = remember { List(70) { Triple(Random.nextFloat(), Random.nextFloat() * 0.7f, Random.nextFloat()) } }
    Canvas(modifier) {
        stars.forEach { (x, y, s) -> drawCircle(Color.White.copy(alpha = 0.25f + 0.5f * s), 0.8f + s * 1.6f, Offset(x * size.width, y * size.height)) }
        val ribbons = listOf(Color(0xFF5CFFC8) to 0.22f, Color(0xFF6EC8FF) to 0.32f, Color(0xFFB18CFF) to 0.42f)
        ribbons.forEachIndexed { k, (col, base) ->
            val path = androidx.compose.ui.graphics.Path()
            val n = 40
            for (i in 0..n) {
                val x = size.width * i / n
                val y = size.height * base + sin((i / n.toFloat()) * 6f + (p * 6.283f) + k) * size.height * 0.06f
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            for (i in n downTo 0) {
                val x = size.width * i / n
                val y = size.height * (base + 0.12f) + sin((i / n.toFloat()) * 5f + (p * 6.283f) * 1.3f + k) * size.height * 0.05f
                path.lineTo(x, y)
            }
            path.close()
            drawPath(path, Brush.verticalGradient(listOf(col.copy(alpha = 0.45f), Color.Transparent), startY = size.height * base, endY = size.height * (base + 0.2f)))
        }
    }
}

/** Vaporwave : coucher de soleil pastel, grille, palmiers. */
@Composable
private fun Vapor(modifier: Modifier) {
    val p = phase(3000, "vapor")
    Canvas(modifier) {
        drawRect(Brush.verticalGradient(listOf(Color(0xFF2B1055), Color(0xFF7597DE), Color(0xFFFF71CE))))
        val horizon = size.height * 0.6f
        val cx = size.width / 2
        val r = size.width * 0.3f
        drawCircle(Brush.verticalGradient(listOf(Color(0xFFFFFB96), Color(0xFFFF71CE)), startY = horizon - 2 * r, endY = horizon), r, Offset(cx, horizon - r * 0.3f))
        for (k in 0 until 5) drawRect(Color(0xFF7597DE), Offset(cx - r, horizon - r * 0.3f + k * r * 0.13f), Size(2 * r, 2f + k * 2f))
        drawRect(Color(0xFF2B1055), Offset(0f, horizon), Size(size.width, size.height - horizon))
        val grid = Color(0xAA01CDFE)
        for (i in 0 until 12) {
            val t = (i + p) / 12f
            val y = horizon + (size.height - horizon) * t * t
            drawLine(grid, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.5f)
        }
        for (i in -8..8) drawLine(grid, Offset(cx + i * 5f, horizon), Offset(cx + i * size.width * 0.2f, size.height), strokeWidth = 1.5f)
        // Palmiers (silhouettes)
        listOf(0.12f, 0.88f).forEach { px ->
            val bx = size.width * px
            drawLine(Color(0xFF14092E), Offset(bx, horizon), Offset(bx + 8f, horizon - size.height * 0.2f), strokeWidth = 10f)
            val top = Offset(bx + 8f, horizon - size.height * 0.2f)
            for (a in listOf(-2.6f, -2.0f, -1.2f, -0.6f, 0f)) {
                drawLine(Color(0xFF14092E), top, Offset(top.x + cos(a) * 60f, top.y + sin(a) * 30f + 20f), strokeWidth = 7f)
            }
        }
    }
}

/** Cosmos : étoiles en parallaxe et planètes. */
@Composable
private fun Cosmos(modifier: Modifier) {
    val p = phase(60000, "cosmos")
    val layers = remember { List(3) { l -> List(60) { Triple(Random.nextFloat(), Random.nextFloat(), Random.nextFloat()) } to (l + 1) } }
    Canvas(modifier) {
        layers.forEach { (stars, depth) ->
            stars.forEach { (x, y, s) ->
                val xx = ((x + p * 0.05f * depth) % 1f) * size.width
                drawCircle(Color.White.copy(alpha = 0.2f + 0.25f * depth * s), 0.5f + depth * 0.6f * s + 0.4f, Offset(xx, y * size.height))
            }
        }
        // Planète avec anneau
        val pc = Offset(size.width * 0.82f, size.height * 0.18f)
        drawCircle(Brush.radialGradient(listOf(Color(0xFFFFB86B), Color(0xFF8A4B1F)), center = pc, radius = 70f), 60f, pc)
        drawOval(Color(0x99FFE3B8), Offset(pc.x - 100f, pc.y - 14f), Size(200f, 28f), style = Stroke(4f))
        // Petite lune en orbite
        val a = p * 6.283f * 4
        drawCircle(Color(0xFF9DB4FF), 14f, Offset(size.width * 0.2f + cos(a) * 40f, size.height * 0.75f + sin(a) * 18f))
        drawCircle(Color(0x339DB4FF), 40f, Offset(size.width * 0.2f, size.height * 0.75f), style = Stroke(1f))
    }
}

/** Aquarium : poissons qui nagent et bulles qui montent. */
@Composable
private fun Aquarium(modifier: Modifier) {
    val p = phase(20000, "aqua")
    val fish = remember { List(7) { listOf(Random.nextFloat(), 0.1f + Random.nextFloat() * 0.8f, 0.5f + Random.nextFloat(), Random.nextFloat()) } }
    val bubbles = remember { List(25) { Triple(Random.nextFloat(), Random.nextFloat(), 0.5f + Random.nextFloat()) } }
    val colors = listOf(Color(0xFFFF9F5A), Color(0xFFFFD166), Color(0xFF7FDBFF), Color(0xFFFF6B9A))
    Canvas(modifier) {
        drawRect(Brush.verticalGradient(listOf(Color(0x3329B6F6), Color.Transparent)))
        bubbles.forEach { (x, y0, s) ->
            val y = ((y0 - p * s * 2f) % 1f + 1f) % 1f
            drawCircle(Color.White.copy(alpha = 0.35f), 3f + s * 5f, Offset(x * size.width + sin(p * 40f + x * 9f) * 6f, y * size.height), style = Stroke(1.5f))
        }
        fish.forEachIndexed { i, f ->
            val dir = if (i % 2 == 0) 1f else -1f
            val t = ((f[0] + p * f[2] * dir) % 1f + 1f) % 1f
            val x = t * (size.width + 120f) - 60f
            val y = f[1] * size.height + sin(p * 30f + i) * 10f
            val w = 34f + f[3] * 30f
            val col = colors[i % colors.size].copy(alpha = 0.8f)
            drawOval(col, Offset(x - w / 2, y - w / 4), Size(w, w / 2))
            val tail = androidx.compose.ui.graphics.Path().apply {
                val tx = x - dir * w / 2
                moveTo(tx, y)
                lineTo(tx - dir * w * 0.35f, y - w * 0.22f)
                lineTo(tx - dir * w * 0.35f, y + w * 0.22f)
                close()
            }
            drawPath(tail, col)
            drawCircle(Color.Black, 2.5f, Offset(x + dir * w * 0.28f, y - 2f))
        }
        // Sable au fond
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0x55C2A878)), startY = size.height * 0.85f, endY = size.height))
    }
}

/** Noir & or : veines de marbre + reflet doré qui passe. */
@Composable
private fun Marble(modifier: Modifier) {
    val p = phase(7000, "marble")
    val veins = remember { List(9) { List(5) { Random.nextFloat() } } }
    Canvas(modifier) {
        veins.forEach { v ->
            val path = androidx.compose.ui.graphics.Path().apply {
                moveTo(v[0] * size.width, 0f)
                cubicTo(v[1] * size.width, size.height * 0.3f, v[2] * size.width, size.height * 0.6f, v[3] * size.width, size.height)
            }
            drawPath(path, Color.White.copy(alpha = 0.04f + v[4] * 0.05f), style = Stroke(1f + v[4] * 2f))
        }
        val x = (p * 1.6f - 0.3f) * size.width
        drawRect(
            Brush.linearGradient(
                listOf(Color.Transparent, Color(0x33D4AF37), Color(0x66F5E6B3), Color(0x33D4AF37), Color.Transparent),
                start = Offset(x - 200f, 0f), end = Offset(x + 200f, size.height * 0.3f),
            ),
        )
        drawRect(Color(0xFFD4AF37), Offset(14f, 14f), Size(size.width - 28f, size.height - 28f), style = Stroke(1.5f))
    }
}

/** Hologramme : irisé qui suit l'inclinaison du téléphone (accéléromètre). */
@Composable
private fun Holo(modifier: Modifier) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var tilt by remember { androidx.compose.runtime.mutableStateOf(Offset.Zero) }
    androidx.compose.runtime.DisposableEffect(Unit) {
        val sm = ctx.getSystemService(android.content.Context.SENSOR_SERVICE) as android.hardware.SensorManager
        val sensor = sm.getDefaultSensor(android.hardware.Sensor.TYPE_ACCELEROMETER)
        val l = object : android.hardware.SensorEventListener {
            override fun onSensorChanged(e: android.hardware.SensorEvent) {
                tilt = Offset((tilt.x * 0.85f + e.values[0] * 0.15f), (tilt.y * 0.85f + e.values[1] * 0.15f))
            }
            override fun onAccuracyChanged(s: android.hardware.Sensor?, a: Int) {}
        }
        if (sensor != null) sm.registerListener(l, sensor, android.hardware.SensorManager.SENSOR_DELAY_UI)
        onDispose { sm.unregisterListener(l) }
    }
    val p = phase(9000, "holo")
    Canvas(modifier) {
        val shift = (tilt.x / 10f) * size.width + p * size.width * 0.2f
        val shiftY = (tilt.y / 10f) * size.height * 0.5f
        drawRect(
            Brush.linearGradient(
                listOf(Color(0x66FFC2F0), Color(0x66B2FFF2), Color(0x66E0E0FF), Color(0x66FFF5B2), Color(0x66FFC2F0)),
                start = Offset(-shift, shiftY), end = Offset(size.width - shift + size.width, size.height + shiftY),
            ),
        )
        var y = 0f
        while (y < size.height) {
            drawRect(Color(0x0DFFFFFF), Offset(0f, y), Size(size.width, 1f))
            y += 3f
        }
    }
}

/** 18+ Hentai : cœurs qui tombent. */
@Composable
private fun Hearts(modifier: Modifier) {
    val p = phase(8000, "hearts")
    val hearts = remember { List(18) { Triple(Random.nextFloat(), Random.nextFloat(), 0.5f + Random.nextFloat()) } }
    Canvas(modifier) {
        hearts.forEach { (x0, y0, s) ->
            val y = ((y0 + p * s) % 1f) * (size.height + 60f) - 30f
            val x = x0 * size.width + sin(p * 12f + x0 * 10f) * 16f
            val r = 7f + s * 9f
            val path = androidx.compose.ui.graphics.Path().apply {
                moveTo(x, y + r * 0.9f)
                cubicTo(x - r * 1.6f, y - r * 0.2f, x - r * 0.6f, y - r * 1.3f, x, y - r * 0.4f)
                cubicTo(x + r * 0.6f, y - r * 1.3f, x + r * 1.6f, y - r * 0.2f, x, y + r * 0.9f)
                close()
            }
            drawPath(path, Color(0xFFFF5FA2).copy(alpha = 0.35f + 0.25f * (s - 0.5f)))
        }
    }
}

/** 18+ Armpit : petites bouffées de vapeur. */
@Composable
private fun Steam(modifier: Modifier) {
    val p = phase(6000, "steam")
    val puffs = remember { List(14) { Triple(Random.nextFloat(), Random.nextFloat(), 0.5f + Random.nextFloat()) } }
    Canvas(modifier) {
        puffs.forEach { (x0, y0, s) ->
            val t = ((y0 + p * s) % 1f)
            val y = size.height * (1f - t)
            val x = x0 * size.width + sin(t * 12f + x0 * 6f) * 20f
            val r = 10f + t * 40f * s
            drawCircle(Color.White.copy(alpha = (1f - t) * 0.18f), r, Offset(x, y))
        }
    }
}

/** 18+ Feet lover : traces de pas qui apparaissent et s'effacent. */
@Composable
private fun Footprints(modifier: Modifier) {
    val p = phase(10000, "feet")
    Canvas(modifier) {
        val steps = 14
        for (i in 0 until steps) {
            val t = i / steps.toFloat()
            val age = ((p - t) % 1f + 1f) % 1f
            val alpha = (1f - age * 2.2f).coerceIn(0f, 1f) * 0.35f
            if (alpha <= 0f) continue
            val x = size.width * (0.15f + 0.7f * t) + if (i % 2 == 0) -22f else 22f
            val y = size.height * (0.9f - 0.8f * t) + sin(t * 6f) * 30f
            val c = Color(0xFFD9627A).copy(alpha = alpha)
            drawOval(c, Offset(x - 10f, y - 18f), Size(20f, 34f))
            for (k in 0 until 5) drawCircle(c, 3.2f - k * 0.3f, Offset(x - 9f + k * 4.5f, y - 24f + kotlin.math.abs(k - 1.5f) * 1.2f))
        }
    }
}

// =====================================================================
// Décors des thèmes secrets
// =====================================================================

/** Arc-en-ciel : teintes qui tournent en continu sur tout l'écran. */
@Composable
private fun Rainbow(modifier: Modifier) {
    val p = phase(8000, "rainbow")
    Canvas(modifier) {
        val colors = (0..6).map { k -> Color.hsv(((p * 360f) + k * 60f) % 360f, 0.75f, 1f, 0.32f) }
        drawRect(Brush.linearGradient(colors, start = Offset(0f, 0f), end = Offset(size.width, size.height)))
    }
}

/** Le Néant : quelques particules qui dérivent dans le noir. */
@Composable
private fun VoidParticles(modifier: Modifier) {
    val p = phase(40000, "void")
    val dots = remember { List(40) { listOf(Random.nextFloat(), Random.nextFloat(), Random.nextFloat()) } }
    Canvas(modifier) {
        dots.forEach { (x0, y0, s) ->
            val x = ((x0 + p * (0.05f + s * 0.1f)) % 1f) * size.width
            val y = ((y0 + sin(p * 6.283f + s * 10f) * 0.02f) % 1f) * size.height
            drawCircle(Color.White.copy(alpha = 0.05f + 0.2f * s), 0.6f + s * 1.4f, Offset(x, y))
        }
    }
}

/** Divin : rayons de lumière dorés qui tournent lentement. */
@Composable
private fun Divine(modifier: Modifier) {
    val p = phase(30000, "divine")
    Canvas(modifier) {
        val c = Offset(size.width / 2, size.height * 0.18f)
        val r = size.maxDimension * 1.2f
        val rays = 14
        for (i in 0 until rays) {
            val a = (i * 2 * PI / rays + p * 2 * PI).toFloat()
            val a2 = a + 0.12f
            val path = androidx.compose.ui.graphics.Path().apply {
                moveTo(c.x, c.y)
                lineTo(c.x + cos(a) * r, c.y + sin(a) * r)
                lineTo(c.x + cos(a2) * r, c.y + sin(a2) * r)
                close()
            }
            drawPath(path, Brush.radialGradient(listOf(Color(0x55FFE9A8), Color.Transparent), center = c, radius = r * 0.7f))
        }
        drawCircle(Brush.radialGradient(listOf(Color(0xAAFFFFFF), Color.Transparent), center = c, radius = 220f), 220f, c)
    }
}

/** Mode ON FIRE : flammes qui lèchent les bords de l'écran, plus hautes à chaque palier (×2 à ×5). */
@Composable
fun FireOverlay(level: Int, modifier: Modifier = Modifier.fillMaxSize()) {
    if (level < 2) return
    val p = phase(1200, "fire")
    val sparks = remember { List(60) { listOf(Random.nextFloat(), Random.nextFloat(), Random.nextFloat()) } }
    Canvas(modifier) {
        val reach = size.width * (0.05f + 0.035f * (level - 1)) // largeur des flammes
        // Lueur sur les bords
        drawRect(Brush.horizontalGradient(listOf(Color(0x99FF5A00), Color.Transparent), startX = 0f, endX = reach * 1.6f))
        drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color(0x99FF5A00)), startX = size.width - reach * 1.6f, endX = size.width))
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0x66FF3D00)), startY = size.height * 0.75f, endY = size.height))
        // Langues de feu qui montent le long des bords
        sparks.forEachIndexed { i, (x0, y0, s) ->
            val left = i % 2 == 0
            val t = ((y0 + p * (0.8f + s)) % 1f)
            val y = size.height * (1f - t)
            val wobble = sin((p * 6.283f * 2) + i) * reach * 0.25f
            val x = if (left) x0 * reach + wobble else size.width - x0 * reach - wobble
            val r = (reach * 0.35f) * (1f - t) * (0.6f + s)
            val col = when {
                t < 0.3f -> Color(0xFFFFE066)
                t < 0.6f -> Color(0xFFFF8A00)
                else -> Color(0xFFFF3D00)
            }
            drawCircle(col.copy(alpha = (1f - t) * 0.75f), r.coerceAtLeast(1f), Offset(x, y))
        }
    }
}
