package fr.scodocprime.app.ui

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.scodocprime.app.data.Releve
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

// =====================================================================
// Le Néant (thème SECRET) : poussière, mots chuchotés, lampe torche,
// cartes qui s'effritent, trou noir derrière la moyenne.
// =====================================================================

private const val VD_TWO_PI = (2.0 * PI).toFloat()
private val VD_DUST = Color(0xFF9A9A9A)
private val VD_WORD = Color(0xFFBDBDBD)
private val VD_EDGE = Color(0xFF8C8C8C)
private val VD_FRAG = Color(0xFFC8C8C8)
private val VD_WORDS = listOf("rien", "ici", "tu es seul", "0", "…", "écoute", "vide")

// ---------------------------------------------------------------------
// Décor plein écran : poussière grise + mots chuchotés
// ---------------------------------------------------------------------

private class VdDust(val n: Int, val dens: Float) {
    var w = 0f
    var h = 0f
    var t = 0f
    private var inited = false
    private val rnd = Random(System.nanoTime())
    val x = FloatArray(n)
    val y = FloatArray(n)
    val vx = FloatArray(n)
    val vy = FloatArray(n)
    val rad = FloatArray(n)
    val alpha = FloatArray(n)
    val dis = FloatArray(n) { -1f } // progression de la dissolution (< 0 : intacte)
    val fade = FloatArray(n) { 1f } // apparition après renaissance
    val ang = FloatArray(n)
    val spd = FloatArray(n)

    // Mots chuchotés (3 emplacements)
    val wIdx = IntArray(3) { -1 }
    val wx = FloatArray(3)
    val wy = FloatArray(3)
    val wStart = FloatArray(3)
    val wDur = FloatArray(3) { 1f }

    private fun spawn(i: Int) {
        x[i] = rnd.nextFloat() * w
        y[i] = rnd.nextFloat() * h
        vx[i] = 0f
        vy[i] = 0f
        val s = rnd.nextFloat()
        rad[i] = (0.5f + s * s * 1.4f) * dens
        alpha[i] = 0.06f + rnd.nextFloat() * 0.16f
        ang[i] = rnd.nextFloat() * VD_TWO_PI
        spd[i] = (2f + rnd.nextFloat() * 5f) * dens
        dis[i] = -1f
    }

    private fun newWord(k: Int, widths: FloatArray, heights: FloatArray) {
        var idx: Int
        var guard = 0
        do {
            idx = rnd.nextInt(VD_WORDS.size)
            guard++
        } while (guard < 10 && (idx == wIdx[0] || idx == wIdx[1] || idx == wIdx[2]))
        wIdx[k] = idx
        val margin = 16f * dens
        val maxX = (w - widths[idx] - margin).coerceAtLeast(margin)
        wx[k] = margin + rnd.nextFloat() * (maxX - margin)
        wy[k] = h * 0.08f + rnd.nextFloat() * (h * 0.84f - heights[idx]).coerceAtLeast(0f)
        wStart[k] = t + 1.5f + rnd.nextFloat() * 7f
        wDur[k] = 9f + rnd.nextFloat() * 6f
    }

    fun step(dt: Float, finger: Offset?, active: Boolean, widths: FloatArray, heights: FloatArray) {
        if (w <= 0f || h <= 0f) return
        if (!inited) {
            inited = true
            for (i in 0 until n) {
                spawn(i)
                fade[i] = 1f
            }
            for (k in 0 until 3) {
                newWord(k, widths, heights)
                wStart[k] = t + 2f + k * 4.5f + rnd.nextFloat() * 2f
            }
        }
        t += dt
        val fr = 110f * dens
        val fr2 = fr * fr
        val margin = 8f * dens
        for (i in 0 until n) {
            if (dis[i] >= 0f) {
                dis[i] += dt / 1.6f
                if (dis[i] >= 1f) {
                    spawn(i)
                    fade[i] = 0f
                }
                continue
            }
            if (fade[i] < 1f) fade[i] = min(1f, fade[i] + dt / 3f)
            // Dérive très lente, presque immobile
            val a = ang[i] + t * 0.05f
            val tx = cos(a) * spd[i]
            val ty = sin(a * 1.3f) * spd[i] - 1.2f * dens
            val k = min(1f, dt * 0.8f)
            vx[i] += (tx - vx[i]) * k
            vy[i] += (ty - vy[i]) * k
            // Près du doigt : la poussière fuit et se désagrège
            if (active && finger != null) {
                val dx = x[i] - finger.x
                val dy = y[i] - finger.y
                val d2 = dx * dx + dy * dy
                if (d2 < fr2) {
                    val d = sqrt(d2).coerceAtLeast(1f)
                    val push = 1f - d / fr
                    vx[i] += dx / d * push * 260f * dens * dt
                    vy[i] += dy / d * push * 260f * dens * dt
                    if (d < fr * 0.55f && rnd.nextFloat() < dt * 3f) dis[i] = 0f
                }
            }
            // De temps en temps, une particule se dissout d'elle-même
            if (rnd.nextFloat() < dt * 0.004f) dis[i] = 0f
            x[i] += vx[i] * dt
            y[i] += vy[i] * dt
            if (x[i] < -margin) x[i] = w + margin
            if (x[i] > w + margin) x[i] = -margin
            if (y[i] < -margin) y[i] = h + margin
            if (y[i] > h + margin) y[i] = -margin
        }
        for (k in 0 until 3) {
            if (t > wStart[k] + wDur[k]) newWord(k, widths, heights)
        }
    }

    fun draw(s: DrawScope, words: List<TextLayoutResult>) {
        if (!inited) return
        for (i in 0 until n) {
            val p = dis[i]
            if (p < 0f) {
                s.drawCircle(VD_DUST, rad[i], Offset(x[i], y[i]), alpha = alpha[i] * fade[i])
            } else {
                val inv = 1f - p
                s.drawCircle(VD_DUST, (rad[i] * inv).coerceAtLeast(0.1f), Offset(x[i], y[i]), alpha = alpha[i] * inv * inv)
                val spread = p * 14f * dens
                val rise = p * 9f * dens
                for (j in 0 until 5) {
                    val aj = ang[i] + j * 1.2566f
                    val dd = spread * (0.6f + 0.12f * j)
                    s.drawCircle(
                        VD_DUST,
                        (rad[i] * 0.45f * inv).coerceAtLeast(0.1f),
                        Offset(x[i] + cos(aj) * dd, y[i] + sin(aj) * dd - rise),
                        alpha = alpha[i] * inv * 0.9f,
                    )
                }
            }
        }
        for (k in 0 until 3) {
            val idx = wIdx[k]
            if (idx < 0) continue
            val u = (t - wStart[k]) / wDur[k]
            if (u <= 0f || u >= 1f) continue
            val e = sin(u * PI.toFloat())
            val a = 0.10f * e * e
            s.drawText(words[idx], color = VD_WORD.copy(alpha = a), topLeft = Offset(wx[k], wy[k] - u * 6f * dens))
        }
    }
}

/** Le Néant : poussière grise quasi invisible, qui se dissout et fuit le doigt ; mots chuchotés. */
@Composable
fun VoidDecor() {
    val touch = LocalTouch.current
    val dens = LocalDensity.current.density
    val sim = remember(dens) { VdDust(90, dens) }
    val measurer = rememberTextMeasurer()
    val words = remember(measurer) {
        val style = TextStyle(
            color = Color.White, fontSize = 15.sp, fontFamily = FontFamily.Serif,
            fontStyle = FontStyle.Italic, letterSpacing = 2.sp,
        )
        VD_WORDS.map { measurer.measure(AnnotatedString(it), style) }
    }
    val widths = remember(words) { FloatArray(words.size) { words[it].size.width.toFloat() } }
    val heights = remember(words) { FloatArray(words.size) { words[it].size.height.toFloat() } }
    var frame by remember { mutableLongStateOf(0L) }
    LaunchedEffect(sim, widths) {
        var last = 0L
        while (true) {
            androidx.compose.runtime.withFrameNanos { now ->
                val dt = if (last == 0L) 0f else ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f)
                last = now
                val ms = SystemClock.uptimeMillis()
                val active = touch.down || ms - touch.lastMove < 600L
                sim.step(dt, touch.pos, active, widths, heights)
                frame = now
            }
        }
    }
    Canvas(Modifier.fillMaxSize()) {
        if (frame < 0L) return@Canvas // lecture du state : redessin à chaque frame
        sim.w = size.width
        sim.h = size.height
        sim.draw(this, words)
    }
}

// ---------------------------------------------------------------------
// Calque par-dessus l'appli : vignette + lampe torche au doigt
// ---------------------------------------------------------------------

private class VdTorch {
    var open by mutableFloatStateOf(0f)
    var dark by mutableFloatStateOf(0f)
    var lx by mutableFloatStateOf(0f)
    var ly by mutableFloatStateOf(0f)
    var flick by mutableFloatStateOf(1f)
}

/** Le Néant : vignette permanente ; doigt posé = l'obscurité gagne, sauf autour du doigt. Ne capte aucun geste. */
@Composable
fun VoidOverlay() {
    val touch = LocalTouch.current
    val st = remember { VdTorch() }
    LaunchedEffect(st) {
        var last = 0L
        var released = 0L
        var wasDown = false
        var time = 0f
        while (true) {
            androidx.compose.runtime.withFrameNanos { now ->
                val dt = if (last == 0L) 0f else ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f)
                last = now
                time += dt
                val ms = SystemClock.uptimeMillis()
                val down = touch.down
                if (wasDown && !down) released = ms
                wasDown = down
                val active = down || (released != 0L && ms - released < 1000L)
                val pos = touch.pos
                // Ouverture du cercle de lumière : vite à l'appui, doucement à la fermeture
                val o = st.open
                val no = if (active) min(1f, o + dt / 0.25f) else (o - dt / 0.7f).coerceAtLeast(0f)
                if (no != o) st.open = no
                // Obscurité : s'installe un peu moins vite, s'en va après la fermeture du cercle
                val d = st.dark
                val nd = if (active) min(1f, d + dt / 0.4f) else (d - dt / 1.3f).coerceAtLeast(0f)
                if (nd != d) st.dark = nd
                if (pos != null && (active || nd > 0f)) {
                    if (o == 0f && active) {
                        st.lx = pos.x
                        st.ly = pos.y
                    } else {
                        val k = min(1f, dt * 18f)
                        val nx = st.lx + (pos.x - st.lx) * k
                        val ny = st.ly + (pos.y - st.ly) * k
                        if (nx != st.lx) st.lx = nx
                        if (ny != st.ly) st.ly = ny
                    }
                }
                if (nd > 0f) st.flick = 1f + 0.018f * sin(time * 23f) + 0.012f * sin(time * 37f + 1f)
            }
        }
    }
    Spacer(
        Modifier
            .fillMaxSize()
            .drawWithCache {
                val vignette = Brush.radialGradient(
                    0f to Color.Transparent,
                    0.55f to Color.Transparent,
                    1f to Color.Black.copy(alpha = 0.32f),
                    center = Offset(size.width / 2f, size.height / 2f),
                    radius = size.maxDimension * 0.72f,
                )
                val holeR = 140.dp.toPx()
                onDrawBehind {
                    drawRect(vignette)
                    val d = st.dark
                    if (d > 0.004f) {
                        val c = Offset(st.lx, st.ly)
                        val r = (holeR * st.open * st.flick).coerceAtLeast(1f)
                        val a = 0.55f * d
                        drawRect(
                            Brush.radialGradient(
                                0f to Color.Transparent,
                                0.45f to Color.Transparent,
                                0.75f to Color.Black.copy(alpha = a * 0.6f),
                                1f to Color.Black.copy(alpha = a),
                                center = c,
                                radius = r,
                            ),
                        )
                        if (st.open > 0.01f) {
                            // Halo à peine perceptible au centre : la lumière de la torche
                            drawCircle(
                                Brush.radialGradient(
                                    listOf(Color.White.copy(alpha = 0.035f * st.open), Color.Transparent),
                                    center = c, radius = r * 0.6f,
                                ),
                                radius = r * 0.6f, center = c,
                            )
                        }
                    }
                }
            },
    )
}

// ---------------------------------------------------------------------
// Cartes : contour qui respire ; tap = le bord s'effrite puis se reforme
// ---------------------------------------------------------------------

private class VdCardFx {
    var bounds = Rect.Zero
    val n = 34
    private val rnd = Random(System.nanoTime())
    val t = FloatArray(n) { rnd.nextFloat() }
    val delay = FloatArray(n) { rnd.nextFloat() * 0.35f }
    val cj: FloatArray
    val sj: FloatArray
    val dist = FloatArray(n) { 0.5f + rnd.nextFloat() }
    val sz = FloatArray(n) { 0.6f + rnd.nextFloat() * 0.9f }
    val tmp = FloatArray(4)
    var stroke: Stroke? = null

    init {
        val j = FloatArray(n) { (rnd.nextFloat() - 0.5f) * 1.2f }
        cj = FloatArray(n) { cos(j[it]) }
        sj = FloatArray(n) { sin(j[it]) }
    }
}

/** Point du périmètre (paramètre 0..1) d'un rectangle w×h et sa normale sortante, dans out[0..3]. */
private fun vdPerimeter(t: Float, w: Float, h: Float, out: FloatArray) {
    var d = t * 2f * (w + h)
    if (d < w) {
        out[0] = d; out[1] = 0f; out[2] = 0f; out[3] = -1f; return
    }
    d -= w
    if (d < h) {
        out[0] = w; out[1] = d; out[2] = 1f; out[3] = 0f; return
    }
    d -= h
    if (d < w) {
        out[0] = w - d; out[1] = h; out[2] = 0f; out[3] = 1f; return
    }
    d -= w
    out[0] = 0f; out[1] = (h - d).coerceAtLeast(0f); out[2] = -1f; out[3] = 0f
}

/** Le Néant : à placer sur le Modifier de chaque carte. */
@Composable
fun voidCardModifier(): Modifier {
    val touch = LocalTouch.current
    val fx = remember { VdCardFx() }
    val crumble = remember { Animatable(1f) }
    val breath = rememberInfiniteTransition(label = "voidCard").animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(7000, easing = LinearEasing)),
        label = "breath",
    )
    LaunchedEffect(touch) {
        var seen = touch.taps.lastOrNull()?.id ?: 0L
        snapshotFlow { touch.taps.lastOrNull() }.collect { tap ->
            if (tap != null && tap.id > seen) {
                seen = tap.id
                if (fx.bounds.contains(tap.pos) && SystemClock.uptimeMillis() - tap.time < 700L) {
                    launch {
                        crumble.snapTo(0f)
                        crumble.animateTo(1f, tween(1300, easing = LinearEasing))
                    }
                }
            }
        }
    }
    return Modifier
        .onGloballyPositioned { fx.bounds = it.boundsInRoot() }
        .drawWithContent {
            drawContent()
            val sw = 0.8f.dp.toPx()
            val stroke = fx.stroke?.takeIf { it.width == sw } ?: Stroke(width = sw).also { fx.stroke = it }
            val w = size.width
            val h = size.height
            val b = breath.value
            val base = 0.10f + 0.16f * (0.5f - 0.5f * cos(b * VD_TWO_PI))
            val p = crumble.value
            val mul = when {
                p >= 1f -> 1f
                p < 0.15f -> 1f - p / 0.15f
                p < 0.55f -> 0f
                else -> (p - 0.55f) / 0.45f
            }
            if (mul > 0.001f) {
                drawRoundRect(
                    color = VD_EDGE,
                    topLeft = Offset(sw / 2f, sw / 2f),
                    size = Size(w - sw, h - sw),
                    cornerRadius = CornerRadius(12.dp.toPx()),
                    style = stroke,
                    alpha = base * mul,
                )
            }
            if (p < 1f) {
                val out = fx.tmp
                val fly = 28.dp.toPx()
                val up = 18.dp.toPx()
                val back = 16.dp.toPx()
                val dotR = 1.1f.dp.toPx()
                val q = p / 0.75f
                for (i in 0 until fx.n) {
                    vdPerimeter(fx.t[i], w, h, out)
                    val dx = out[2] * fx.cj[i] - out[3] * fx.sj[i]
                    val dy = out[2] * fx.sj[i] + out[3] * fx.cj[i]
                    // Effritement : chaque grain se détache à son tour et s'envole
                    if (q < 1f) {
                        val local = ((q - fx.delay[i]) / (1f - fx.delay[i])).coerceIn(0f, 1f)
                        val inv = 1f - local
                        val a = 0.55f * inv * inv
                        if (a > 0.003f) {
                            val dd = local * fx.dist[i] * fly
                            drawCircle(
                                VD_FRAG,
                                fx.sz[i] * dotR * (1f - 0.4f * local),
                                Offset(out[0] + dx * dd, out[1] + dy * dd - local * local * up),
                                alpha = a,
                            )
                        }
                    }
                    // Reformation : les grains reviennent se coller au bord
                    if (p > 0.6f) {
                        val rem = 1f - (p - 0.6f) / 0.4f
                        val a = (0.35f * rem * (1f - rem) * 4f).coerceIn(0f, 0.35f)
                        if (a > 0.003f) {
                            val dd = rem * fx.dist[i] * back
                            drawCircle(
                                VD_FRAG,
                                fx.sz[i] * dotR * 0.8f,
                                Offset(out[0] + dx * dd, out[1] + dy * dd),
                                alpha = a,
                            )
                        }
                    }
                }
            }
        }
        // Le contenu de la carte dans sa propre couche : redessiner le contour ne redessine pas le texte.
        .graphicsLayer {}
}

// ---------------------------------------------------------------------
// En-tête : trou noir discret derrière le chiffre
// ---------------------------------------------------------------------

private class VdSpecks(val n: Int) {
    private val rnd = Random(System.nanoTime())
    val a0 = FloatArray(n) { rnd.nextFloat() * VD_TWO_PI }
    val off = FloatArray(n) { rnd.nextFloat() }
    val speed = FloatArray(n) { 0.03f + rnd.nextFloat() * 0.04f }
    val sz = FloatArray(n) { 0.6f + rnd.nextFloat() * 0.8f }
}

/** Le Néant : trou noir (disque noir, anneau d'accrétion gris pâle qui tourne, lentille) derrière la moyenne. */
@Composable
fun VoidHeaderBackdrop(r: Releve, modifier: Modifier) {
    val m = r.moyenne?.numeric
    // Plus la moyenne est basse, plus le trou est gros.
    val holeScale = remember(m) { if (m == null) 1f else (1f + ((20.0 - m.coerceIn(0.0, 20.0)) / 20.0).toFloat() * 0.3f) }
    val specks = remember { VdSpecks(16) }
    val phase = rememberInfiniteTransition(label = "voidHole").animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(60000, easing = LinearEasing)),
        label = "p",
    )
    Spacer(
        modifier.drawWithCache {
            val c = Offset(min(84.dp.toPx(), size.width * 0.3f), size.height * 0.40f)
            val rr = 40.dp.toPx() * holeScale
            val halo = Brush.radialGradient(
                0f to Color.Transparent,
                0.30f to Color(0x16FFFFFF),
                0.45f to Color(0x0AFFFFFF),
                1f to Color.Transparent,
                center = c, radius = rr * 3.2f,
            )
            val disk = Brush.sweepGradient(
                listOf(
                    Color(0x00FFFFFF), Color(0x38E6E6E6), Color(0x10FFFFFF), Color(0x48F0F0F0),
                    Color(0x06FFFFFF), Color(0x30DCDCDC), Color(0x00FFFFFF),
                ),
                center = c,
            )
            val lens = Brush.sweepGradient(
                listOf(Color(0x10FFFFFF), Color(0x40FFFFFF), Color(0x14FFFFFF), Color(0x34FFFFFF), Color(0x10FFFFFF)),
                center = c,
            )
            val diskStroke = Stroke(width = rr * 0.55f)
            val lensStroke = Stroke(width = rr * 0.16f)
            val photon = Stroke(width = 1.2.dp.toPx())
            val tilt = -14f
            val squash = 0.28f
            val dotR = 1.dp.toPx()
            val tiltRad = tilt * PI.toFloat() / 180f
            val ct = cos(tiltRad)
            val stl = sin(tiltRad)
            onDrawBehind {
                val t = phase.value * 60f
                val spin = t * 12f // 720° en 60 s : boucle parfaite
                drawCircle(halo, rr * 3.2f, c)
                // Moitié arrière du disque d'accrétion (passe derrière le trou)
                withTransform({
                    rotate(tilt, c)
                    scale(1f, squash, c)
                }) {
                    clipRect(left = -size.width, top = c.y - rr * 8f, right = size.width * 2f, bottom = c.y) {
                        rotate(spin, c) { drawCircle(disk, rr * 1.9f, c, style = diskStroke) }
                    }
                }
                // Image lentillée du disque, autour du trou
                rotate(-spin * 0.5f, c) { drawCircle(lens, rr * 1.18f, c, style = lensStroke) }
                // Grains de poussière qui spiralent vers l'horizon
                for (i in 0 until specks.n) {
                    val u = (specks.off[i] + t * specks.speed[i]) % 1f
                    val dist = rr * (3.2f - u * 2.2f)
                    val ang = specks.a0[i] + t * 0.9f * (rr * 3f / dist)
                    val ex = cos(ang) * dist
                    val ey = sin(ang) * dist * squash
                    val px = c.x + ex * ct - ey * stl
                    val py = c.y + ex * stl + ey * ct
                    val a = 0.35f * sin(u * PI.toFloat())
                    drawCircle(VD_FRAG, specks.sz[i] * dotR * (1f - 0.5f * u), Offset(px, py), alpha = a)
                }
                // L'horizon : disque noir + anneau de photons
                drawCircle(Color.Black, rr, c)
                drawCircle(Color(0xFFE0E0E0), rr * 1.04f, c, style = photon, alpha = 0.22f + 0.06f * sin(t * 0.8f))
                // Moitié avant du disque (passe devant le trou)
                withTransform({
                    rotate(tilt, c)
                    scale(1f, squash, c)
                }) {
                    clipRect(left = -size.width, top = c.y, right = size.width * 2f, bottom = c.y + rr * 8f) {
                        rotate(spin, c) { drawCircle(disk, rr * 1.9f, c, style = diskStroke) }
                    }
                }
            }
        },
    )
}

// ---------------------------------------------------------------------
// Remplissage du gros chiffre : blanc → gris → blanc, ondule, scintille,
// et parfois semble aspiré
// ---------------------------------------------------------------------

/** Le Néant : dégradé blanc/gris qui ondule lentement, scintille et, parfois, s'assombrit comme aspiré. */
@Composable
fun voidMoyenneBrush(): Brush {
    val p by rememberInfiniteTransition(label = "voidBrush").animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(24000, easing = LinearEasing)),
        label = "p",
    )
    val wave = sin(p * VD_TWO_PI * 4f) // ondulation, période 6 s
    val wave2 = sin(p * VD_TWO_PI * 3f + 1f)
    val flick = 0.6f * sin(p * VD_TWO_PI * 37f) + 0.4f * sin(p * VD_TWO_PI * 53f + 2f)
    // Aspiration : une fois par cycle (~2,5 s), le chiffre se ternit et le dégradé se resserre vers la gauche.
    val sx = ((p - 0.80f) / 0.11f).coerceIn(0f, 1f)
    val suck = sin(sx * PI.toFloat())
    val hi = (0.97f + 0.03f * flick).coerceIn(0f, 1f)
    val mid = (0.62f - 0.22f * suck + 0.03f * flick).coerceIn(0.3f, 1f)
    val hiC = Color(hi, hi, hi, 1f)
    val midC = Color(mid, mid, mid, 1f)
    val x0 = -40f + 160f * wave2 - 120f * suck
    val span = 300f - 170f * suck
    return Brush.linearGradient(
        0f to hiC,
        (0.5f + 0.15f * wave) to midC,
        1f to hiC,
        start = Offset(x0, 0f),
        end = Offset(x0 + span, 60f),
        tileMode = TileMode.Mirror,
    )
}
