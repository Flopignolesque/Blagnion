package fr.scodocprime.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import fr.scodocprime.app.data.Releve
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

// =====================================================================
// Thème Légendaire « Hologramme » : carte de collection holographique.
// Le reflet arc-en-ciel suit le doigt (et l'inclinaison), sur toutes les cartes ;
// la carte de la moyenne pivote en 3D.
// =====================================================================

private val HL_BG = Color(0xFF0D0D14)
private val HL_PINK = Color(0xFFFFA8E8)
private val HL_CYAN = Color(0xFF9CF6FF)
private val HL_YELLOW = Color(0xFFFFF3A0)
private val HL_VIOLET = Color(0xFFC6A8FF)
private val HL_MINT = Color(0xFFA8FFD6)

/** Bande irisée avec un trou transparent : répétée, elle fait les reflets « foil ». */
private val HL_BAND_STOPS: Array<Pair<Float, Color>> = arrayOf(
    0f to HL_PINK.copy(alpha = 0f),
    0.20f to HL_PINK,
    0.36f to HL_YELLOW,
    0.50f to HL_MINT,
    0.62f to HL_CYAN,
    0.76f to HL_VIOLET,
    0.92f to HL_VIOLET.copy(alpha = 0f),
    1f to HL_PINK.copy(alpha = 0f),
)

/** Arc-en-ciel pastel continu (contours, anneaux). */
private val HL_RAINBOW = listOf(HL_PINK, HL_YELLOW, HL_MINT, HL_CYAN, HL_VIOLET, HL_PINK)

/** Arc-en-ciel plus saturé pour le gros chiffre (contraste fort sur fond sombre). */
private val HL_TEXT = listOf(
    Color(0xFFFF8FE0), Color(0xFFFFF08A), Color(0xFF8AFFC8), Color(0xFF8AEFFF), Color(0xFFB79BFF), Color(0xFFFF8FE0),
)

/** Éclat spéculaire sous le doigt. */
private val HL_GLOW = listOf(Color(0xCCFFFFFF), Color(0x55FFF6FF), Color(0x00FFFFFF))

private val HL_TILT_SPRING: SpringSpec<Float> = spring(dampingRatio = 0.5f, stiffness = 260f)
private val HL_PRESS_SPRING: SpringSpec<Float> = spring(dampingRatio = 1f, stiffness = 320f)

/** Étoile ✦ à 4 branches, rayon 1, centrée sur l'origine (à mettre à l'échelle). */
private fun hlStarPath(): Path = Path().apply {
    for (i in 0 until 8) {
        val a = (-PI / 2 + i * PI / 4)
        val rr = if (i % 2 == 0) 1f else 0.26f
        val x = (cos(a) * rr).toFloat()
        val y = (sin(a) * rr).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

/** Motif holo : fines diagonales croisées (losanges). */
private fun hlDiamondPath(w: Float, h: Float, step: Float): Path {
    val p = Path()
    if (w <= 0f || h <= 0f || step <= 0f) return p
    var c = -h
    while (c < w) {
        p.moveTo(c, 0f); p.lineTo(c + h, h)
        p.moveTo(c, h); p.lineTo(c + h, 0f)
        c += step
    }
    return p
}

private fun hlHue(h: Float): Float = ((h % 360f) + 360f) % 360f

private fun hlParseColor(hex: String?): Color = try {
    if (hex.isNullOrBlank()) HL_CYAN else Color(android.graphics.Color.parseColor(hex.trim()))
} catch (e: IllegalArgumentException) {
    HL_CYAN
}

private fun DrawScope.hlStar(star: Path, x: Float, y: Float, s: Float, deg: Float, color: Color, alpha: Float) {
    if (alpha <= 0.01f || s <= 0.1f) return
    withTransform({
        translate(x, y)
        rotate(deg, Offset.Zero)
        scale(s, s, Offset.Zero)
    }) {
        drawPath(star, color, alpha = alpha.coerceIn(0f, 1f))
    }
}

// ---------------------------------------------------------------------
// Décor plein écran
// ---------------------------------------------------------------------

private const val HL_SPARKS = 112
private const val HL_RINGS = 8
private const val HL_TRAIL = 40
private const val HL_AMBIENT = 18

private val HL_BLOB_X = floatArrayOf(0.15f, 0.85f, 0.55f, 0.3f)
private val HL_BLOB_Y = floatArrayOf(0.2f, 0.35f, 0.8f, 0.6f)
private val HL_BLOB_DEPTH = floatArrayOf(1f, 0.6f, 1.3f, 0.8f)

private class HlFx {
    // Étincelles ✦ (éclats de prisme au tap)
    val sx = FloatArray(HL_SPARKS)
    val sy = FloatArray(HL_SPARKS)
    val dirX = FloatArray(HL_SPARKS)
    val dirY = FloatArray(HL_SPARKS)
    val dist = FloatArray(HL_SPARKS)
    val born = FloatArray(HL_SPARKS) { -100f }
    val life = FloatArray(HL_SPARKS) { 1f }
    val hue = FloatArray(HL_SPARKS)
    val size = FloatArray(HL_SPARKS)
    val spin = FloatArray(HL_SPARKS)
    var next = 0

    // Anneaux arc-en-ciel
    val rx = FloatArray(HL_RINGS)
    val ry = FloatArray(HL_RINGS)
    val rBorn = FloatArray(HL_RINGS) { -100f }
    var rNext = 0

    // Traînée sous le doigt
    val tx = FloatArray(HL_TRAIL)
    val ty = FloatArray(HL_TRAIL)
    val tt = FloatArray(HL_TRAIL) { -100f }
    var tHead = 0
    var tCount = 0

    // Étoiles d'ambiance (positions 0..1)
    val ax = FloatArray(HL_AMBIENT)
    val ay = FloatArray(HL_AMBIENT)
    val aPh = FloatArray(HL_AMBIENT)
    val aSp = FloatArray(HL_AMBIENT)
    val aSz = FloatArray(HL_AMBIENT)
    val aDepth = FloatArray(HL_AMBIENT)

    var lastTapId = -1L

    init {
        val rnd = Random(42)
        for (i in 0 until HL_AMBIENT) {
            ax[i] = rnd.nextFloat()
            ay[i] = rnd.nextFloat()
            aPh[i] = rnd.nextFloat()
            aSp[i] = 0.25f + rnd.nextFloat() * 0.5f
            aSz[i] = 0.6f + rnd.nextFloat() * 0.8f
            aDepth[i] = 0.3f + rnd.nextFloat()
        }
    }

    fun burst(x: Float, y: Float, t: Float, dens: Float) {
        val n = 16
        val off = Random.nextFloat() * 360f
        for (k in 0 until n) {
            val i = next
            next = (next + 1) % HL_SPARKS
            val a = (k.toFloat() / n) * 2f * PI.toFloat() + (Random.nextFloat() - 0.5f) * 0.35f
            sx[i] = x; sy[i] = y
            dirX[i] = cos(a); dirY[i] = sin(a)
            dist[i] = (40f + Random.nextFloat() * 95f) * dens
            born[i] = t
            life[i] = 0.7f + Random.nextFloat() * 0.45f
            hue[i] = hlHue(off + k * 360f / n)
            size[i] = (3.5f + Random.nextFloat() * 5f) * dens
            spin[i] = (Random.nextFloat() - 0.5f) * 540f
        }
        val r = rNext
        rNext = (rNext + 1) % HL_RINGS
        rx[r] = x; ry[r] = y; rBorn[r] = t
    }

    fun pushTrail(x: Float, y: Float, t: Float, minDist: Float) {
        if (tCount > 0) {
            val last = (tHead - 1 + HL_TRAIL) % HL_TRAIL
            val dx = x - tx[last]
            val dy = y - ty[last]
            if (dx * dx + dy * dy < minDist * minDist && t - tt[last] < 0.4f) return
        }
        tx[tHead] = x; ty[tHead] = y; tt[tHead] = t
        tHead = (tHead + 1) % HL_TRAIL
        if (tCount < HL_TRAIL) tCount++
    }
}

/** Décor plein écran : fond sombre irisé, lignes de balayage, prismes au tap, traînée sous le doigt. */
@Composable
fun HoloDecor() {
    val touch = LocalTouch.current
    val tilt = LocalTilt.current
    val dens = LocalDensity.current.density
    val fx = remember { HlFx() }
    val star = remember { hlStarPath() }
    var frameT by remember { mutableFloatStateOf(0f) }
    val blobs = remember {
        listOf(
            listOf(HL_PINK.copy(alpha = 0.20f), HL_PINK.copy(alpha = 0f)),
            listOf(HL_CYAN.copy(alpha = 0.18f), HL_CYAN.copy(alpha = 0f)),
            listOf(HL_VIOLET.copy(alpha = 0.20f), HL_VIOLET.copy(alpha = 0f)),
            listOf(HL_YELLOW.copy(alpha = 0.10f), HL_YELLOW.copy(alpha = 0f)),
        )
    }
    val scanCols = remember { listOf(HL_CYAN.copy(alpha = 0f), HL_CYAN.copy(alpha = 0.07f), HL_PINK.copy(alpha = 0.05f), HL_PINK.copy(alpha = 0f)) }
    val fingerCols = remember { listOf(Color.White.copy(alpha = 0.16f), HL_PINK.copy(alpha = 0.10f), HL_CYAN.copy(alpha = 0.05f), HL_CYAN.copy(alpha = 0f)) }

    LaunchedEffect(fx, touch) {
        var t0 = 0L
        fx.lastTapId = touch.taps.lastOrNull()?.id ?: 0L
        while (true) {
            withFrameNanos { now ->
                if (t0 == 0L) t0 = now
                val t = (now - t0) / 1_000_000_000f
                for (tp in touch.taps) {
                    if (tp.id > fx.lastTapId) {
                        fx.lastTapId = tp.id
                        fx.burst(tp.pos.x, tp.pos.y, t, dens)
                    }
                }
                val p = touch.pos
                if (touch.down && p != null) fx.pushTrail(p.x, p.y, t, 5f * dens)
                frameT = t
            }
        }
    }

    Canvas(Modifier.fillMaxSize()) {
        val t = frameT
        val w = size.width
        val h = size.height
        val tx = tilt.x
        val ty = tilt.y
        drawRect(HL_BG)

        // Reflets irisés doux qui glissent avec l'inclinaison (parallaxe).
        val bxs = HL_BLOB_X
        val bys = HL_BLOB_Y
        val depth = HL_BLOB_DEPTH
        for (i in 0 until 4) {
            val c = Offset(
                w * (bxs[i] + tx * 0.18f * depth[i]) + sin(t * 0.21f + i * 2f) * w * 0.06f,
                h * (bys[i] + ty * 0.12f * depth[i]) + cos(t * 0.17f + i * 1.3f) * h * 0.04f,
            )
            val rad = w * (0.55f + 0.1f * (i % 2))
            drawCircle(Brush.radialGradient(blobs[i], center = c, radius = rad), radius = rad, center = c)
        }

        // Voile holographique en bandes, qui suit l'inclinaison.
        val ang = 0.9f + tx * 0.4f
        val per = w * 0.9f
        val sx = w * 0.5f + tx * w * 0.8f + t * 18f * dens
        val sy = h * 0.5f + ty * h * 0.3f
        val dx = cos(ang) * per * 0.5f
        val dy = sin(ang) * per * 0.5f
        drawRect(
            Brush.linearGradient(*HL_BAND_STOPS, start = Offset(sx - dx, sy - dy), end = Offset(sx + dx, sy + dy), tileMode = TileMode.Repeated),
            alpha = 0.07f, blendMode = BlendMode.Screen,
        )

        // Grille de balayage subtile.
        val step = 4f * dens
        var y = 0f
        while (y < h) {
            drawLine(Color.White, Offset(0f, y), Offset(w, y), strokeWidth = 1f, alpha = 0.028f)
            y += step
        }
        val gx = 36f * dens
        var x = (tx * 12f * dens) % gx
        if (x < 0f) x += gx
        while (x < w) {
            drawLine(HL_VIOLET, Offset(x, 0f), Offset(x, h), strokeWidth = 1f, alpha = 0.035f)
            x += gx
        }
        val barH = 110f * dens
        val barY = ((t / 6f) % 1f) * (h + barH * 2f) - barH
        drawRect(Brush.verticalGradient(scanCols, startY = barY, endY = barY + barH), topLeft = Offset(0f, barY), size = Size(w, barH))

        // Étoiles d'ambiance qui scintillent (parallaxe avec l'inclinaison).
        for (i in 0 until HL_AMBIENT) {
            val v = sin((t * fx.aSp[i] + fx.aPh[i]) * 2f * PI.toFloat())
            if (v <= 0f) continue
            val px = (fx.ax[i] + tx * 0.04f * fx.aDepth[i]) * w
            val py = (fx.ay[i] + ty * 0.03f * fx.aDepth[i]) * h
            val c = Color.hsv(hlHue(fx.aPh[i] * 360f + t * 40f), 0.3f, 1f)
            hlStar(star, px, py, fx.aSz[i] * 6f * dens * (0.4f + 0.6f * v), t * 20f, c, 0.55f * v)
        }

        // Lueur sous le doigt posé.
        val fp = touch.pos
        if (touch.down && fp != null) {
            val rr = 80f * dens
            drawCircle(Brush.radialGradient(fingerCols, center = fp, radius = rr), radius = rr, center = fp, blendMode = BlendMode.Screen)
        }

        // Traînée irisée.
        val trailLife = 0.5f
        if (fx.tCount > 1) {
            for (k in 1 until fx.tCount) {
                val i0 = (fx.tHead - fx.tCount + k - 1 + HL_TRAIL * 2) % HL_TRAIL
                val i1 = (fx.tHead - fx.tCount + k + HL_TRAIL * 2) % HL_TRAIL
                val age = t - fx.tt[i1]
                if (age >= trailLife || t - fx.tt[i0] >= trailLife + 0.1f) continue
                val q = 1f - age / trailLife
                val a = Offset(fx.tx[i0], fx.ty[i0])
                val b = Offset(fx.tx[i1], fx.ty[i1])
                val c = Color.hsv(hlHue(k * 14f + t * 90f), 0.45f, 1f)
                val wd = (3f + 9f * q) * dens
                drawLine(c, a, b, strokeWidth = wd * 2.2f, cap = StrokeCap.Round, alpha = 0.16f * q)
                drawLine(c, a, b, strokeWidth = wd, cap = StrokeCap.Round, alpha = 0.55f * q)
                drawLine(Color.White, a, b, strokeWidth = wd * 0.3f, cap = StrokeCap.Round, alpha = 0.5f * q)
            }
        }

        // Anneaux arc-en-ciel des taps.
        for (i in 0 until HL_RINGS) {
            val age = t - fx.rBorn[i]
            if (age < 0f || age > 0.8f) continue
            val k = age / 0.8f
            val e = 1f - (1f - k) * (1f - k)
            val c = Offset(fx.rx[i], fx.ry[i])
            val rad = (10f + 80f * e) * dens
            drawCircle(
                Brush.sweepGradient(HL_RAINBOW, center = c), radius = rad, center = c,
                alpha = 0.75f * (1f - k), style = Stroke(width = (3.5f * (1f - k) + 0.6f) * dens),
            )
            if (k < 0.3f) {
                val fr = (24f + 30f * k) * dens
                drawCircle(Brush.radialGradient(HL_GLOW, center = c, radius = fr), radius = fr, center = c, alpha = 1f - k / 0.3f)
            }
        }

        // Éclats de prisme ✦.
        for (i in 0 until HL_SPARKS) {
            val age = t - fx.born[i]
            val lf = fx.life[i]
            if (age < 0f || age >= lf) continue
            val k = age / lf
            val e = 1f - (1f - k) * (1f - k)
            val px = fx.sx[i] + fx.dirX[i] * fx.dist[i] * e
            val py = fx.sy[i] + fx.dirY[i] * fx.dist[i] * e + 26f * dens * k * k
            val grow = if (k < 0.12f) k / 0.12f else 1f
            val s = fx.size[i] * grow * (1f - 0.45f * k)
            val c = Color.hsv(fx.hue[i], 0.45f, 1f)
            val al = 1f - k
            drawCircle(c, radius = s * 1.7f, center = Offset(px, py), alpha = 0.22f * al)
            hlStar(star, px, py, s, fx.spin[i] * age, c, al)
            hlStar(star, px, py, s * 0.45f, fx.spin[i] * age, Color.White, al * 0.9f)
        }
    }
}

// ---------------------------------------------------------------------
// Effet de carte : carte à collectionner holographique
// ---------------------------------------------------------------------

private class HlCardState {
    var bounds by mutableStateOf(Rect.Zero)
    val rx = Animatable(0f)
    val ry = Animatable(0f)
    val press = Animatable(0f)
}

private data class HlCardTarget(val rx: Float, val ry: Float, val press: Float)

private val HL_REST = HlCardTarget(0f, 0f, 0f)

private fun hlCardTarget(st: HlCardState, touch: TouchState): HlCardTarget {
    val p = touch.pos
    val b = st.bounds
    if (!touch.down || p == null || b.width <= 0f || b.height <= 0f || !b.contains(p)) return HL_REST
    val nx = ((p.x - b.center.x) / (b.width / 2f)).coerceIn(-1f, 1f)
    val ny = ((p.y - b.center.y) / (b.height / 2f)).coerceIn(-1f, 1f)
    // Quantifié pour ne pas relancer les ressorts à chaque pixel.
    val qx = (nx * 10f).roundToInt() / 10f
    val qy = (ny * 10f).roundToInt() / 10f
    return HlCardTarget(-qy * 8f, qx * 6f, 1f)
}

/** Chaque carte : reflet irisé qui suit le doigt/l'inclinaison, éclat sous le doigt, motif holo, bascule 3D quand on appuie. */
@Composable
fun holoCardModifier(): Modifier {
    val touch = LocalTouch.current
    val tilt = LocalTilt.current
    val shape = MaterialTheme.shapes.medium
    val screenH = LocalConfiguration.current.screenHeightDp * LocalDensity.current.density
    val st = remember { HlCardState() }

    LaunchedEffect(st, touch) {
        snapshotFlow { hlCardTarget(st, touch) }.collectLatest { tg ->
            coroutineScope {
                launch { st.rx.animateTo(tg.rx, HL_TILT_SPRING) }
                launch { st.ry.animateTo(tg.ry, HL_TILT_SPRING) }
                launch { st.press.animateTo(tg.press, HL_PRESS_SPRING) }
            }
        }
    }

    return Modifier
        .onGloballyPositioned { st.bounds = it.boundsInRoot() }
        .graphicsLayer {
            rotationX = st.rx.value
            rotationY = st.ry.value
            val s = 1f - 0.012f * st.press.value
            scaleX = s
            scaleY = s
            cameraDistance = 16f * density
        }
        .drawWithCache {
            val clip = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
            val tex = hlDiamondPath(size.width, size.height, 13.dp.toPx())
            val texStroke = Stroke(width = 0.7.dp.toPx())
            val edge = Stroke(width = 1.3.dp.toPx())
            val glowR = 95.dp.toPx()
            onDrawWithContent {
                drawContent()
                val w = size.width
                val h = size.height
                if (w <= 0f || h <= 0f) return@onDrawWithContent
                val b = st.bounds
                val fp = touch.pos
                val tx = tilt.x
                val ty = tilt.y
                val scroll = if (screenH > 0f) (b.center.y / screenH - 0.5f) else 0f
                // Ancre des reflets : le doigt (où qu'il soit à l'écran) + inclinaison + place de la carte à l'écran.
                val ax = if (fp != null) fp.x - b.left else w * 0.5f
                val ay = if (fp != null) fp.y - b.top else h * 0.5f
                val bx = ax + tx * w * 0.5f + scroll * w * 0.6f
                val by = ay + ty * h * 0.8f
                val fing = if (fp != null && b.width > 0f) ((fp.x - b.center.x) / b.width).coerceIn(-1f, 1f) * 0.35f else 0f
                val ang = 0.55f + tx * 0.45f + fing
                val period = w * 0.7f
                val dx = cos(ang) * period * 0.5f
                val dy = sin(ang) * period * 0.5f
                val start = Offset(bx - dx, by - dy)
                val end = Offset(bx + dx, by + dy)
                val g = st.press.value
                clipPath(clip) {
                    drawRect(
                        Brush.linearGradient(*HL_BAND_STOPS, start = start, end = end, tileMode = TileMode.Repeated),
                        alpha = 0.28f + 0.08f * g, blendMode = BlendMode.Screen,
                    )
                    drawPath(tex, Color.White, alpha = 0.05f + 0.03f * g, style = texStroke)
                    if (g > 0.01f && fp != null) {
                        val c = Offset(fp.x - b.left, fp.y - b.top)
                        drawCircle(
                            Brush.radialGradient(HL_GLOW, center = c, radius = glowR), radius = glowR, center = c,
                            alpha = (0.5f * g).coerceIn(0f, 1f), blendMode = BlendMode.Screen,
                        )
                    }
                }
                drawPath(
                    clip, Brush.linearGradient(HL_RAINBOW, start = start, end = end, tileMode = TileMode.Mirror),
                    alpha = 0.55f, style = edge,
                )
            }
        }
}

// ---------------------------------------------------------------------
// En-tête : grande carte holo qui pivote en 3D
// ---------------------------------------------------------------------

private class HlHeaderState {
    var bounds = Rect.Zero
    var rx by mutableFloatStateOf(0f)
    var ry by mutableFloatStateOf(0f)
    var vx = 0f
    var vy = 0f
}

/** Pivot 3D de tout l'en-tête : inclinaison + doigt qui glisse dessus, retour élastique. */
@Composable
fun holoHeaderModifier(): Modifier {
    val touch = LocalTouch.current
    val tilt = LocalTilt.current
    val st = remember { HlHeaderState() }

    LaunchedEffect(st, touch, tilt) {
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                val dt = if (last == 0L) 0.016f else ((now - last) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                last = now
                var tgx = -tilt.y * 9f
                var tgy = tilt.x * 9f
                val p = touch.pos
                val b = st.bounds
                if (touch.down && p != null && b.width > 0f && b.height > 0f && b.contains(p)) {
                    tgy += ((p.x - b.center.x) / (b.width / 2f)).coerceIn(-1f, 1f) * 10f
                    tgx -= ((p.y - b.center.y) / (b.height / 2f)).coerceIn(-1f, 1f) * 10f
                }
                tgx = tgx.coerceIn(-12f, 12f)
                tgy = tgy.coerceIn(-12f, 12f)
                // Ressort amorti (rebond élastique).
                val k = 110f
                val c = 8f
                st.vx += (k * (tgx - st.rx) - c * st.vx) * dt
                st.vy += (k * (tgy - st.ry) - c * st.vy) * dt
                st.rx = (st.rx + st.vx * dt).coerceIn(-16f, 16f)
                st.ry = (st.ry + st.vy * dt).coerceIn(-16f, 16f)
            }
        }
    }

    return Modifier
        .onGloballyPositioned { st.bounds = it.boundsInRoot() }
        .graphicsLayer {
            rotationX = st.rx
            rotationY = st.ry
            cameraDistance = 18f * density
        }
}

private class HlBackdropState {
    var bounds = Rect.Zero
    var ax = Float.NaN
    var ay = Float.NaN
}

private const val HL_HSTARS = 14

/** Grande carte holo translucide derrière l'en-tête : contour irisé, reflet qui suit doigt/inclinaison, étoiles ✦. */
@Composable
fun HoloHeaderBackdrop(r: Releve, modifier: Modifier) {
    val touch = LocalTouch.current
    val tilt = LocalTilt.current
    val gems = remember(r.ues) { r.ues.take(6).map { hlParseColor(it.color) } }
    val moy = r.moyenne?.numeric
    val boost = if (moy == null) 0.85f else 0.75f + (moy.toFloat() / 20f).coerceIn(0f, 1f) * 0.5f
    val star = remember { hlStarPath() }
    val bs = remember { HlBackdropState() }
    val stars = remember {
        val rnd = Random(7)
        // x, y, phase, vitesse, taille (en dp), teinte
        Array(HL_HSTARS) { i ->
            val left = i < 4
            floatArrayOf(
                if (left) 0.02f + rnd.nextFloat() * 0.06f else 0.55f + rnd.nextFloat() * 0.42f,
                0.05f + rnd.nextFloat() * 0.9f,
                rnd.nextFloat(),
                1.5f + rnd.nextFloat() * 2.5f,
                4f + rnd.nextFloat() * 5f,
                rnd.nextFloat() * 360f,
            )
        }
    }
    val fillCols = remember { listOf(Color(0x1FFFFFFF), Color(0x0AFFFFFF), Color(0x17C6A8FF)) }
    val inf = rememberInfiniteTransition(label = "hlHead")
    val ph by inf.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(12000, easing = LinearEasing)),
        label = "hlHeadPh",
    )

    Spacer(
        modifier
            .onGloballyPositioned { bs.bounds = it.boundsInRoot() }
            .drawWithCache {
                val w = size.width
                val h = size.height
                val ins = 3.dp.toPx()
                val rad = 22.dp.toPx()
                val card = Path().apply {
                    addRoundRect(RoundRect(ins, ins, w - ins, h - ins, CornerRadius(rad)))
                }
                val innerIns = 9.dp.toPx()
                val innerTl = Offset(innerIns, innerIns)
                val innerSize = Size((w - innerIns * 2f).coerceAtLeast(0f), (h - innerIns * 2f).coerceAtLeast(0f))
                val innerR = CornerRadius(rad - 6.dp.toPx())
                val tex = hlDiamondPath(w, h, 16.dp.toPx())
                val texStroke = Stroke(width = 0.7.dp.toPx())
                val border = Stroke(width = 2.dp.toPx())
                val halo = Stroke(width = 7.dp.toPx())
                val inner = Stroke(width = 0.8.dp.toPx())
                val glowR = 140.dp.toPx()
                val dp1 = 1.dp.toPx()
                onDrawBehind {
                    if (w <= 0f || h <= 0f) return@onDrawBehind
                    val p = ph
                    val twoPi = 2f * PI.toFloat()
                    val tx = tilt.x
                    val ty = tilt.y
                    val fp = touch.pos
                    val b = bs.bounds
                    val on = touch.down && fp != null && b.width > 0f && b.contains(fp)
                    // Point de reflet : le doigt s'il est posé sur l'en-tête, sinon l'inclinaison (+ lente dérive).
                    val tgx = if (on && fp != null) fp.x - b.left else w * (0.5f + tx * 0.45f) + sin(p * twoPi) * w * 0.15f
                    val tgy = if (on && fp != null) fp.y - b.top else h * (0.5f + ty * 0.5f)
                    if (bs.ax.isNaN()) { bs.ax = tgx; bs.ay = tgy }
                    bs.ax += (tgx - bs.ax) * 0.18f
                    bs.ay += (tgy - bs.ay) * 0.18f
                    val lx = bs.ax
                    val ly = bs.ay

                    // Verre translucide.
                    drawPath(card, Brush.verticalGradient(fillCols))

                    clipPath(card) {
                        // Reflet arc-en-ciel en bandes.
                        val ang = 0.6f + tx * 0.5f + (lx / w - 0.5f) * 0.6f
                        val per = w * 0.55f
                        val dx = cos(ang) * per * 0.5f
                        val dy = sin(ang) * per * 0.5f
                        drawRect(
                            Brush.linearGradient(*HL_BAND_STOPS, start = Offset(lx - dx, ly - dy), end = Offset(lx + dx, ly + dy), tileMode = TileMode.Repeated),
                            alpha = (0.20f * boost).coerceIn(0f, 1f), blendMode = BlendMode.Screen,
                        )
                        drawPath(tex, Color.White, alpha = 0.055f, style = texStroke)
                        // Éclat spéculaire.
                        val c = Offset(lx, ly)
                        drawCircle(
                            Brush.radialGradient(HL_GLOW, center = c, radius = glowR), radius = glowR, center = c,
                            alpha = if (on) 0.30f else 0.14f, blendMode = BlendMode.Screen,
                        )
                    }

                    // Contour irisé qui tourne avec l'inclinaison.
                    val ba = p * twoPi + tx * 1.2f
                    val cx = w / 2f
                    val cy = h / 2f
                    val bl = w * 0.35f
                    val bstart = Offset(cx - cos(ba) * bl, cy - sin(ba) * bl)
                    val bend = Offset(cx + cos(ba) * bl, cy + sin(ba) * bl)
                    val edgeBrush = Brush.linearGradient(HL_RAINBOW, start = bstart, end = bend, tileMode = TileMode.Mirror)
                    drawPath(card, edgeBrush, alpha = 0.18f, style = halo)
                    drawPath(card, edgeBrush, alpha = 0.9f, style = border)
                    drawRoundRect(Color.White, topLeft = innerTl, size = innerSize, cornerRadius = innerR, style = inner, alpha = 0.16f)

                    // Étoiles ✦ scintillantes.
                    for (i in 0 until HL_HSTARS) {
                        val s = stars[i]
                        val v = sin((p * s[3] + s[2]) * twoPi * 3f)
                        if (v <= 0f) continue
                        val col = Color.hsv(hlHue(s[5] + p * 360f), 0.35f, 1f)
                        hlStar(star, s[0] * w, s[1] * h, s[4] * dp1 * (0.35f + 0.65f * v), p * 360f * 2f + i * 25f, col, 0.85f * v)
                    }

                    // Pierres d'énergie (couleurs des UE), coin haut droit.
                    val gr = 4.5f * dp1
                    for (i in gems.indices) {
                        val gc = Offset(w - ins - 18f * dp1 - i * 13f * dp1, ins + 16f * dp1)
                        drawCircle(gems[i], radius = gr, center = gc, alpha = 0.9f)
                        drawCircle(Color.White, radius = gr, center = gc, alpha = 0.5f, style = Stroke(width = dp1))
                        drawCircle(Color.White, radius = gr * 0.35f, center = Offset(gc.x - gr * 0.35f, gc.y - gr * 0.35f), alpha = 0.75f)
                    }
                }
            },
    )
}

// ---------------------------------------------------------------------
// Gros chiffre de la moyenne
// ---------------------------------------------------------------------

/** Arc-en-ciel holographique dont l'angle suit l'inclinaison et le doigt (valeurs quantifiées pour limiter les recompositions). */
@Composable
fun holoMoyenneBrush(): Brush {
    val touch = LocalTouch.current
    val tilt = LocalTilt.current
    val dens = LocalDensity.current.density
    val sw = LocalConfiguration.current.screenWidthDp * dens
    val inf = rememberInfiniteTransition(label = "hlMoy")
    val ph = inf.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(6000, easing = LinearEasing)),
        label = "hlMoyPh",
    )
    val key by remember(touch, tilt, sw) {
        derivedStateOf {
            val fx = touch.pos?.x
            val fing = if (fx != null && sw > 0f) (fx / sw - 0.5f) * 1.4f else 0f
            val ang = 0.35f + tilt.x * 0.8f + tilt.y * 0.4f + fing
            IntOffset((ang / 0.06f).roundToInt(), (ph.value * 60f).toInt())
        }
    }
    return remember(key, dens) {
        val ang = key.x * 0.06f
        val period = 110f * dens
        val shift = key.y / 60f * period * 2f
        val ux = cos(ang)
        val uy = sin(ang)
        val cx = 90f * dens + ux * shift
        val cy = 30f * dens + uy * shift
        Brush.linearGradient(
            HL_TEXT,
            start = Offset(cx - ux * period * 0.5f, cy - uy * period * 0.5f),
            end = Offset(cx + ux * period * 0.5f, cy + uy * period * 0.5f),
            tileMode = TileMode.Mirror,
        )
    }
}
