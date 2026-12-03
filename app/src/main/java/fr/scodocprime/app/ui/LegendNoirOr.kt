package fr.scodocprime.app.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import fr.scodocprime.app.data.Releve
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

// =====================================================================
// Légendaire « Noir & or » (ScoDoc Privé) : marbre noir, filets d'or, Art déco
// =====================================================================

private val NO_GOLD = Color(0xFFD4AF37)
private val NO_LIGHT = Color(0xFFF5E6B3)
private val NO_DARK = Color(0xFF8A6A1E)
private val NO_CREAM = Color(0xFFFFF8DC)
private val NO_GOLDEN = Color(0xFFB8860B)
private val NO_TAU = (PI * 2.0).toFloat()

private const val NO_DUST = 110
private const val NO_BURSTS = 6
private const val NO_SPARKS = 14
private const val NO_TRAIL = 28

/** État du décor (simulation hors composition, lu dans la phase de dessin). */
private class NoDecorState {
    var w = 0f
    var h = 0f
    val tick = mutableLongStateOf(0L)
    var time = 0f
    var inited = false
    var lastTap = 0L

    // Poussière d'or
    val x = FloatArray(NO_DUST)
    val y = FloatArray(NO_DUST)
    val vx = FloatArray(NO_DUST)
    val vy = FloatArray(NO_DUST)
    val ph = FloatArray(NO_DUST)
    val sp = FloatArray(NO_DUST)
    val sz = FloatArray(NO_DUST)
    val dep = FloatArray(NO_DUST)

    // Éclats d'or (taps)
    val bx = FloatArray(NO_BURSTS)
    val by = FloatArray(NO_BURSTS)
    val bt = FloatArray(NO_BURSTS) { -100f }
    val bAng = FloatArray(NO_BURSTS * NO_SPARKS)
    val bSpd = FloatArray(NO_BURSTS * NO_SPARKS)
    var bNext = 0

    // Traînée scintillante du doigt
    val tx = FloatArray(NO_TRAIL)
    val ty = FloatArray(NO_TRAIL)
    val tt = FloatArray(NO_TRAIL) { -100f }
    var tHead = 0
    var lastTx = -9999f
    var lastTy = -9999f

    private val rnd = Random(1925)

    private fun init(u: Float) {
        for (i in 0 until NO_DUST) {
            x[i] = rnd.nextFloat() * w
            y[i] = rnd.nextFloat() * h
            dep[i] = 0.2f + rnd.nextFloat() * 0.8f
            sz[i] = (0.7f + dep[i] * 1.5f) * u
            sp[i] = 1.2f + rnd.nextFloat() * 2.6f
            ph[i] = rnd.nextFloat()
            vx[i] = 0f
            vy[i] = -(5f + dep[i] * 14f) * u
        }
        inited = true
    }

    private fun spawnBurst(px: Float, py: Float, u: Float) {
        val s = bNext % NO_BURSTS
        bNext++
        bx[s] = px
        by[s] = py
        bt[s] = time
        for (j in 0 until NO_SPARKS) {
            bAng[s * NO_SPARKS + j] = j * NO_TAU / NO_SPARKS + (rnd.nextFloat() - 0.5f) * 0.4f
            bSpd[s * NO_SPARKS + j] = (55f + rnd.nextFloat() * 95f) * u
        }
    }

    fun step(dt: Float, touch: TouchState, u: Float) {
        if (w <= 0f || h <= 0f) return
        time += dt
        if (!inited) init(u)

        // Nouveaux taps → éclat d'or
        val taps = touch.taps
        for (i in 0 until taps.size) {
            val tp = taps[i]
            if (tp.id > lastTap) {
                lastTap = tp.id
                spawnBurst(tp.pos.x, tp.pos.y, u)
            }
        }

        val p = touch.pos
        val down = touch.down && p != null
        val fx = p?.x ?: 0f
        val fy = p?.y ?: 0f
        if (down) {
            val ddx = fx - lastTx
            val ddy = fy - lastTy
            if (ddx * ddx + ddy * ddy > 36f * u * u) {
                tx[tHead] = fx + (rnd.nextFloat() - 0.5f) * 10f * u
                ty[tHead] = fy + (rnd.nextFloat() - 0.5f) * 10f * u
                tt[tHead] = time
                tHead = (tHead + 1) % NO_TRAIL
                lastTx = fx
                lastTy = fy
            }
        } else {
            lastTx = -9999f
            lastTy = -9999f
        }

        val range = 340f * u
        val swirl = 1100f * u
        val maxSp = 1100f * u
        val relax = 1f - exp(-dt * 0.9f)
        for (i in 0 until NO_DUST) {
            var pull = 0f
            if (down) {
                val dx = fx - x[i]
                val dy = fy - y[i]
                val d = sqrt(dx * dx + dy * dy).coerceAtLeast(1f)
                pull = (1.5f - d / range).coerceIn(0f, 1f)
                if (pull > 0f) {
                    val nx = dx / d
                    val ny = dy / d
                    val ringR = (30f + dep[i] * 70f) * u
                    val radial = ((d - ringR) * 30f).coerceIn(-1800f * u, 2600f * u)
                    val dir = if (i % 6 == 0) -0.6f else 1f
                    val ax = (nx * radial - ny * swirl * dir) * pull
                    val ay = (ny * radial + nx * swirl * dir) * pull
                    val damp = exp(-dt * (0.4f + 2.6f * pull))
                    vx[i] = vx[i] * damp + ax * dt
                    vy[i] = vy[i] * damp + ay * dt
                }
            }
            if (pull <= 0f) {
                val tvx = sin(time * 0.35f + ph[i] * NO_TAU) * 10f * u
                val tvy = -(5f + dep[i] * 14f) * u
                vx[i] += (tvx - vx[i]) * relax
                vy[i] += (tvy - vy[i]) * relax
            }
            val s2 = vx[i] * vx[i] + vy[i] * vy[i]
            if (s2 > maxSp * maxSp) {
                val k = maxSp / sqrt(s2)
                vx[i] *= k
                vy[i] *= k
            }
            x[i] += vx[i] * dt
            y[i] += vy[i] * dt
            val m = 24f * u
            if (y[i] < -m) { y[i] = h + m; x[i] = rnd.nextFloat() * w }
            else if (y[i] > h + m * 2f) y[i] = -m
            if (x[i] < -m) x[i] = w + m else if (x[i] > w + m) x[i] = -m
        }
    }
}

// ---------------------------------------------------------------------
// Géométrie : veines du marbre, octogones (cartes à coins coupés), cadres en escalier
// ---------------------------------------------------------------------

private fun noWalk(p: Path, rnd: Random, x0: Float, y0: Float, base: Float, steps: Int, u: Float, branch: Boolean) {
    var x = x0
    var y = y0
    var a = base
    p.moveTo(x, y)
    val bxs = FloatArray(4)
    val bys = FloatArray(4)
    val bas = FloatArray(4)
    var nb = 0
    for (i in 0 until steps) {
        a += (rnd.nextFloat() - 0.5f) * 0.7f + (base - a) * 0.12f
        val len = (14f + rnd.nextFloat() * 16f) * u
        val nx = x + cos(a) * len
        val ny = y + sin(a) * len
        p.cubicTo(x, y, x, y, (x + nx) * 0.5f, (y + ny) * 0.5f)
        x = nx
        y = ny
        if (branch && nb < 4 && rnd.nextFloat() < 0.08f) {
            bxs[nb] = x
            bys[nb] = y
            bas[nb] = a + if (rnd.nextBoolean()) 0.6f else -0.6f
            nb++
        }
    }
    p.lineTo(x, y)
    for (k in 0 until nb) noWalk(p, rnd, bxs[k], bys[k], bas[k], 8 + rnd.nextInt(10), u, false)
}

private fun noVein(rnd: Random, w: Float, u: Float, i: Int, steps: Int): Path {
    val p = Path()
    val base = (if (i % 2 == 0) 1.05f else PI.toFloat() - 1.05f) + (rnd.nextFloat() - 0.5f) * 0.3f
    val sx = (rnd.nextFloat() * 1.3f - 0.15f) * w
    noWalk(p, rnd, sx, -10f * u, base, steps, u, true)
    return p
}

private fun noOct(p: Path, l: Float, t: Float, r: Float, b: Float, c: Float) {
    p.moveTo(l + c, t)
    p.lineTo(r - c, t)
    p.lineTo(r, t + c)
    p.lineTo(r, b - c)
    p.lineTo(r - c, b)
    p.lineTo(l + c, b)
    p.lineTo(l, b - c)
    p.lineTo(l, t + c)
    p.close()
}

/** Cadre Art déco : 4 bords + coins en escalier (n marches de taille s). */
private fun noStepFrame(p: Path, l: Float, t: Float, r: Float, b: Float, s: Float, n: Int) {
    val ns = n * s
    for (corner in 0 until 4) {
        val flipX = corner == 1 || corner == 2
        val flipY = corner >= 2
        fun mx(v: Float) = if (flipX) l + r - v else v
        fun my(v: Float) = if (flipY) t + b - v else v
        p.moveTo(mx(l), my(t + ns))
        for (k in 0 until n) {
            p.lineTo(mx(l + (k + 1) * s), my(t + (n - k) * s))
            p.lineTo(mx(l + (k + 1) * s), my(t + (n - k - 1) * s))
        }
    }
    p.moveTo(l + ns, t); p.lineTo(r - ns, t)
    p.moveTo(l + ns, b); p.lineTo(r - ns, b)
    p.moveTo(l, t + ns); p.lineTo(l, b - ns)
    p.moveTo(r, t + ns); p.lineTo(r, b - ns)
}

/** Ornements de coin des cartes (escalier + petit éventail), pour les 4 coins. */
private fun noCardOrnaments(p: Path, w: Float, h: Float, a: Float, c: Float, u: Float) {
    val span = c + 7f * u
    val st = span / 3f
    for (corner in 0 until 4) {
        val flipX = corner == 1 || corner == 2
        val flipY = corner >= 2
        fun mx(v: Float) = if (flipX) w - v else v
        fun my(v: Float) = if (flipY) h - v else v
        // Escalier qui suit la coupe du coin
        var x = a + 2f * u
        var y = a + 2f * u + span
        p.moveTo(mx(x), my(y))
        for (k in 0 until 3) {
            y -= st
            p.lineTo(mx(x), my(y))
            x += st
            p.lineTo(mx(x), my(y))
        }
        // Petit éventail tourné vers le coin
        val fc = a + c + 13f * u
        for (k in 0 until 5) {
            val ang = (195f + k * 15f) * (PI.toFloat() / 180f)
            val ca = cos(ang)
            val sa = sin(ang)
            p.moveTo(mx(fc + ca * 1.5f * u), my(fc + sa * 1.5f * u))
            p.lineTo(mx(fc + ca * 6f * u), my(fc + sa * 6f * u))
        }
    }
}

/** Peint le marbre noir (fond, nuages, veines grises, éventails Art déco, vignette). Appelé une seule fois. */
private fun DrawScope.noPaintMarble(w: Float, h: Float, u: Float) {
    val rnd = Random(1925)
    val full = Size(w, h)
    drawRect(
        Brush.verticalGradient(listOf(Color(0xFF0E0E0F), Color(0xFF121213), Color(0xFF09090A)), 0f, h),
        size = full,
    )
    // Nuages du marbre
    for (i in 0 until 9) {
        val c = Offset(rnd.nextFloat() * w, rnd.nextFloat() * h)
        val rr = (0.25f + rnd.nextFloat() * 0.45f) * w
        val light = i % 3 != 0
        val col = if (light) Color(0xFF2A2A2C) else Color.Black
        val al = if (light) 0.22f + rnd.nextFloat() * 0.18f else 0.4f
        drawCircle(
            Brush.radialGradient(listOf(col.copy(alpha = al), col.copy(alpha = 0f)), center = c, radius = rr),
            radius = rr, center = c,
        )
    }
    // Éventails Art déco (très discrets, un peu plus présents en haut et en bas)
    val cell = 68f * u
    val rad = cell * 0.46f
    val fanStroke = Stroke(0.9f * u)
    var row = 0
    var fy = cell * 0.5f
    while (fy < h + cell) {
        val off = if (row % 2 == 1) cell * 0.5f else 0f
        val vf = abs(fy / h * 2f - 1f).coerceIn(0f, 1f)
        val al = 0.025f + 0.045f * vf * vf
        var fx = -cell + off
        while (fx < w + cell) {
            for (k in 0 until 3) {
                val rr = rad * (1f - k * 0.28f)
                drawArc(
                    NO_GOLD, 180f, 180f, false,
                    topLeft = Offset(fx - rr, fy - rr), size = Size(rr * 2f, rr * 2f),
                    alpha = al, style = fanStroke,
                )
            }
            for (k in 0 until 5) {
                val ang = PI.toFloat() + PI.toFloat() * (k + 1) / 6f
                val ca = cos(ang)
                val sa = sin(ang)
                drawLine(
                    NO_GOLD, Offset(fx + ca * rad * 0.44f, fy + sa * rad * 0.44f),
                    Offset(fx + ca * rad * 0.72f, fy + sa * rad * 0.72f),
                    strokeWidth = 0.8f * u, alpha = al * 0.8f,
                )
            }
            fx += cell
        }
        fy += cell * 0.5f
        row++
    }
    // Veines grises (3 passes : halo, corps, fil)
    val sHalo = Stroke(8f * u, cap = StrokeCap.Round)
    val sBody = Stroke(2.6f * u, cap = StrokeCap.Round)
    val sCore = Stroke(1.1f * u, cap = StrokeCap.Round)
    for (i in 0 until 8) {
        val v = noVein(rnd, w, u, i, 75)
        drawPath(v, Color(0xFFBDBDBD), alpha = 0.03f, style = sHalo)
        drawPath(v, Color(0xFFBDBDBD), alpha = 0.06f, style = sBody)
        drawPath(v, Color(0xFFDADADA), alpha = 0.15f, style = sCore)
    }
    // Vignette
    drawRect(
        Brush.radialGradient(
            0f to Color.Transparent, 0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.6f),
            center = Offset(w * 0.5f, h * 0.45f), radius = max(w, h) * 0.75f,
        ),
        size = full,
    )
    // Double filet d'or autour de l'écran
    drawRect(NO_GOLD, Offset(10f * u, 10f * u), Size(w - 20f * u, h - 20f * u), alpha = 0.16f, style = Stroke(1f * u))
    drawRect(NO_GOLD, Offset(14f * u, 14f * u), Size(w - 28f * u, h - 28f * u), alpha = 0.09f, style = Stroke(0.7f * u))
}

// ---------------------------------------------------------------------
// Décor plein écran
// ---------------------------------------------------------------------

@Composable
fun NoirOrDecor() {
    val touch = LocalTouch.current
    val tilt = LocalTilt.current
    val st = remember { NoDecorState() }
    val dens = LocalDensity.current.density
    LaunchedEffect(st, touch) {
        st.lastTap = touch.taps.lastOrNull()?.id ?: 0L
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                val dt = if (last == 0L) 0.016f else ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f)
                last = now
                st.step(dt, touch, dens)
                st.tick.longValue = now
            }
        }
    }
    Spacer(
        Modifier
            .fillMaxSize()
            .drawWithCache {
                val u = density
                val w = size.width
                val h = size.height
                st.w = w
                st.h = h
                // Marbre précalculé à mi-résolution (doux, et 4× moins de mémoire)
                val bw = max(1, (w * 0.5f).roundToInt())
                val bh = max(1, (h * 0.5f).roundToInt())
                val marble = ImageBitmap(bw, bh)
                CanvasDrawScope().draw(
                    Density(u), LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(marble),
                    Size(bw.toFloat(), bh.toFloat()),
                ) {
                    scale(bw / max(w, 1f), bh / max(h, 1f), pivot = Offset.Zero) { noPaintMarble(w, h, u) }
                }
                val dst = IntSize(max(1, w.roundToInt()), max(1, h.roundToInt()))
                // Veines dorées : dessinées en direct (elles s'illuminent au passage du reflet)
                val vr = Random(77)
                val goldVeins = List(3) { noVein(vr, w, u, it + 1, 70) }
                val veinGlow = Stroke(4f * u, cap = StrokeCap.Round)
                val veinCore = Stroke(1f * u, cap = StrokeCap.Round)
                val veinShine = Stroke(1.8f * u, cap = StrokeCap.Round)
                val diag = (w + h) * 0.7071f
                val n = Offset(0.7071f, 0.7071f)
                val fingerR = 80f * u

                onDrawBehind {
                    st.tick.longValue // invalide le dessin à chaque image
                    val t = st.time
                    drawImage(marble, dstSize = dst, filterQuality = FilterQuality.Low)
                    for (v in goldVeins) {
                        drawPath(v, NO_GOLD, alpha = 0.07f, style = veinGlow)
                        drawPath(v, NO_LIGHT, alpha = 0.24f, style = veinCore)
                    }

                    // Reflet doré qui balaie l'écran en diagonale toutes les 8 s
                    val k = ((t % 8f) - 0.4f) / 2.2f
                    if (k in 0f..1f) {
                        val bwid = 170f * u
                        val s = -bwid + (diag + 2f * bwid) * k
                        val sheen = Brush.linearGradient(
                            0f to Color.Transparent,
                            0.3f to NO_GOLD.copy(alpha = 0.05f),
                            0.45f to NO_LIGHT.copy(alpha = 0.11f),
                            0.5f to NO_CREAM.copy(alpha = 0.15f),
                            0.55f to NO_LIGHT.copy(alpha = 0.11f),
                            0.7f to NO_GOLD.copy(alpha = 0.05f),
                            1f to Color.Transparent,
                            start = n * (s - bwid), end = n * (s + bwid),
                        )
                        drawRect(sheen)
                        val shine = Brush.linearGradient(
                            0f to Color.Transparent, 0.4f to NO_GOLD.copy(alpha = 0.5f),
                            0.5f to NO_CREAM.copy(alpha = 0.9f), 0.6f to NO_GOLD.copy(alpha = 0.5f), 1f to Color.Transparent,
                            start = n * (s - bwid * 0.6f), end = n * (s + bwid * 0.6f),
                        )
                        for (v in goldVeins) drawPath(v, shine, style = veinShine)
                    }

                    // Halo doré sous le doigt
                    val fp = touch.pos
                    if (touch.down && fp != null) {
                        drawCircle(
                            Brush.radialGradient(
                                listOf(NO_LIGHT.copy(alpha = 0.16f), NO_GOLD.copy(alpha = 0.06f), Color.Transparent),
                                center = fp, radius = fingerR,
                            ),
                            radius = fingerR, center = fp,
                        )
                    }

                    // Poussière d'or
                    if (st.inited) {
                        val tiltX = tilt.x * 14f * u
                        val tiltY = tilt.y * 14f * u
                        val streakMin = 90f * u
                        for (i in 0 until NO_DUST) {
                            val tw = 0.5f + 0.5f * sin(t * st.sp[i] + st.ph[i] * NO_TAU)
                            val d = st.dep[i]
                            val px = st.x[i] + tiltX * d
                            val py = st.y[i] + tiltY * d
                            val c = Offset(px, py)
                            val col = if (i % 3 == 0) NO_GOLD else NO_LIGHT
                            val a = (0.25f + 0.6f * tw) * (0.45f + 0.55f * d)
                            val r = st.sz[i]
                            val vx = st.vx[i]
                            val vy = st.vy[i]
                            if (vx * vx + vy * vy > streakMin * streakMin) {
                                drawLine(
                                    col, Offset(px - vx * 0.05f, py - vy * 0.05f), c,
                                    strokeWidth = r * 1.2f, cap = StrokeCap.Round, alpha = a * 0.5f,
                                )
                            }
                            if (d > 0.65f) drawCircle(col, r * 3.2f, c, alpha = a * 0.12f)
                            drawCircle(col, r, c, alpha = a)
                            if (tw > 0.94f && d > 0.5f) {
                                val l = r * 5f * ((tw - 0.94f) / 0.06f)
                                drawLine(NO_CREAM, Offset(px - l, py), Offset(px + l, py), strokeWidth = 0.7f * u, alpha = a)
                                drawLine(NO_CREAM, Offset(px, py - l), Offset(px, py + l), strokeWidth = 0.7f * u, alpha = a)
                            }
                        }
                    }

                    // Traînée scintillante du doigt
                    for (j in 0 until NO_TRAIL) {
                        val age = t - st.tt[j]
                        if (age < 0f || age > 0.7f) continue
                        val a = 1f - age / 0.7f
                        val rr = (1.5f + 2.5f * a) * u * (0.6f + 0.4f * sin(t * 30f + j * 1.7f))
                        val c = Offset(st.tx[j], st.ty[j] + age * 18f * u)
                        drawCircle(NO_CREAM, rr * 0.6f, c, alpha = a * 0.85f)
                        val l = rr * 2.2f
                        drawLine(NO_LIGHT, Offset(c.x - l, c.y), Offset(c.x + l, c.y), strokeWidth = 0.7f * u, alpha = a * 0.6f)
                        drawLine(NO_LIGHT, Offset(c.x, c.y - l), Offset(c.x, c.y + l), strokeWidth = 0.7f * u, alpha = a * 0.6f)
                    }

                    // Éclats d'or (taps) : flash, anneaux, étoile, étincelles
                    for (b in 0 until NO_BURSTS) {
                        val age = t - st.bt[b]
                        if (age < 0f || age > 1f) continue
                        val q = age
                        val inv = 1f - q
                        val e = 1f - inv * inv * inv
                        val c = Offset(st.bx[b], st.by[b])
                        if (q < 0.35f) {
                            val fr = 42f * u
                            drawCircle(
                                Brush.radialGradient(
                                    listOf(NO_CREAM.copy(alpha = 0.6f * (1f - q / 0.35f)), Color.Transparent),
                                    center = c, radius = fr,
                                ),
                                radius = fr, center = c,
                            )
                        }
                        drawCircle(NO_GOLD, 8f * u + 80f * u * e, c, alpha = inv * 0.8f, style = Stroke(2.2f * u * inv + 0.4f * u))
                        val q2 = (q * 1.3f).coerceAtMost(1f)
                        val e2 = 1f - (1f - q2) * (1f - q2) * (1f - q2)
                        drawCircle(NO_LIGHT, 6f * u + 52f * u * e2, c, alpha = (1f - q2) * 0.5f, style = Stroke(0.8f * u))
                        for (kk in 0 until 8) {
                            val ang = kk * (PI.toFloat() / 4f)
                            val len = (if (kk % 2 == 0) 46f else 24f) * u
                            val r1 = 4f * u + 14f * u * e
                            val r2 = r1 + len * inv * (0.6f + 0.4f * e)
                            val ca = cos(ang)
                            val sa = sin(ang)
                            drawLine(
                                NO_CREAM, Offset(c.x + ca * r1, c.y + sa * r1), Offset(c.x + ca * r2, c.y + sa * r2),
                                strokeWidth = 1.6f * u * inv + 0.3f * u, cap = StrokeCap.Round, alpha = inv,
                            )
                        }
                        for (j in 0 until NO_SPARKS) {
                            val idx = b * NO_SPARKS + j
                            val dist = st.bSpd[idx] * e
                            val ang = st.bAng[idx]
                            val sc = Offset(c.x + cos(ang) * dist, c.y + sin(ang) * dist + 30f * u * q * q)
                            drawCircle(if (j % 2 == 0) NO_LIGHT else NO_GOLD, 1.6f * u * inv + 0.5f * u, sc, alpha = inv)
                        }
                    }
                }
            },
    )
}

// ---------------------------------------------------------------------
// Effet de carte : double filet doré, coins Art déco, reflet en vague
// ---------------------------------------------------------------------

private class NoCardPos {
    var y = 0f
}

@Composable
fun noirOrCardModifier(): Modifier {
    val pos = remember { NoCardPos() }
    val tr = rememberInfiniteTransition(label = "noCard")
    val ph = tr.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(7000, easing = LinearEasing)),
        label = "noCardPh",
    )
    val screenH = (LocalConfiguration.current.screenHeightDp * LocalDensity.current.density).coerceAtLeast(1f)
    return Modifier
        .onGloballyPositioned { pos.y = it.positionInRoot().y }
        .drawWithCache {
            val u = density
            val w = size.width
            val h = size.height
            // Forme de la carte : coins coupés de 10 dp (CardKind.Ticket)
            val cut = 10f * u
            val clip = Path().also { noOct(it, 0f, 0f, w, h, cut) }
            val d1 = 4f * u
            val d2 = 6.5f * u
            val f1 = Path().also { noOct(it, d1, d1, w - d1, h - d1, cut - 0.586f * d1) }
            val f2 = Path().also { noOct(it, d2, d2, w - d2, h - d2, cut - 0.586f * d2) }
            val orn = if (h >= 64f * u && w >= 120f * u) Path().also { noCardOrnaments(it, w, h, d2, cut - 0.586f * d2, u) } else null
            val s1 = Stroke(0.8f * u)
            val s2 = Stroke(0.6f * u)
            val sOrn = Stroke(0.8f * u, cap = StrokeCap.Round)
            val diag = (w + h) * 0.7071f
            val n = Offset(0.7071f, 0.7071f)
            val bwid = 60f * u
            onDrawWithContent {
                drawContent()
                drawPath(f1, NO_GOLD, alpha = 0.5f, style = s1)
                drawPath(f2, NO_GOLD, alpha = 0.28f, style = s2)
                if (orn != null) drawPath(orn, NO_GOLD, alpha = 0.6f, style = sOrn)
                // Reflet : décalé selon la hauteur de la carte à l'écran (effet de vague)
                val yN = (pos.y / screenH).coerceIn(-0.5f, 1.5f)
                val local = ((ph.value - yN * 0.22f) % 1f + 1f) % 1f
                if (local < 0.24f) {
                    val k = local / 0.24f
                    val s = -bwid + (diag + 2f * bwid) * k
                    drawPath(
                        clip,
                        Brush.linearGradient(
                            0f to Color.Transparent,
                            0.35f to NO_LIGHT.copy(alpha = 0.08f),
                            0.5f to NO_CREAM.copy(alpha = 0.18f),
                            0.65f to NO_LIGHT.copy(alpha = 0.08f),
                            1f to Color.Transparent,
                            start = n * (s - bwid), end = n * (s + bwid),
                        ),
                    )
                }
            }
        }
}

// ---------------------------------------------------------------------
// En-tête : soleil Art déco derrière la moyenne + cadre à coins en escalier
// ---------------------------------------------------------------------

private const val NO_RAYS = 48

@Composable
fun NoirOrHeaderBackdrop(r: Releve, modifier: Modifier) {
    val tr = rememberInfiniteTransition(label = "noHead")
    val rot = tr.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(140_000, easing = LinearEasing)),
        label = "noRot",
    )
    val pulse = tr.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(3800, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "noPulse",
    )
    val m = r.moyenne?.numeric
    val glow = when {
        m == null -> 0.75f
        m >= 14.0 -> 1f
        m >= 10.0 -> 0.88f
        else -> 0.72f
    }
    val dirs = remember {
        FloatArray(NO_RAYS * 2).also {
            for (k in 0 until NO_RAYS) {
                val a = k * NO_TAU / NO_RAYS
                it[k * 2] = cos(a)
                it[k * 2 + 1] = sin(a)
            }
        }
    }
    Spacer(
        modifier
            .clipToBounds()
            .drawWithCache {
                val u = density
                val w = size.width
                val h = size.height
                val c = Offset(78f * u, min(118f * u, h * 0.5f))
                val maxR = max(hypot(max(c.x, w - c.x), max(c.y, h - c.y)), 1f)
                val r0 = 58f * u
                val st1 = (52f * u / maxR).coerceIn(0f, 0.3f)
                val st2 = (72f * u / maxR).coerceIn(st1 + 0.01f, 0.45f)
                val rayBrush = Brush.radialGradient(
                    0f to Color.Transparent,
                    st1 to Color.Transparent,
                    st2 to NO_GOLD.copy(alpha = 0.42f),
                    0.6f to NO_GOLD.copy(alpha = 0.16f),
                    1f to Color.Transparent,
                    center = c, radius = maxR,
                )
                val haloR = 140f * u
                val halo = Brush.radialGradient(
                    listOf(NO_GOLD.copy(alpha = 0.13f), NO_DARK.copy(alpha = 0.05f), Color.Transparent),
                    center = c, radius = haloR,
                )
                val outer = Path().also { noStepFrame(it, 1f * u, 1f * u, w - 1f * u, h - 1f * u, 5f * u, 3) }
                val inner = Path().also { noStepFrame(it, 4.5f * u, 4.5f * u, w - 4.5f * u, h - 4.5f * u, 5f * u, 3) }
                val dia = Path().apply {
                    val ds = 4f * u
                    for (cy in floatArrayOf(2.75f * u, h - 2.75f * u)) {
                        moveTo(w * 0.5f, cy - ds)
                        lineTo(w * 0.5f + ds, cy)
                        lineTo(w * 0.5f, cy + ds)
                        lineTo(w * 0.5f - ds, cy)
                        close()
                    }
                }
                val sOuter = Stroke(1f * u)
                val sInner = Stroke(0.6f * u)
                val sArc = Stroke(0.7f * u)
                val wide = 1.4f * u
                val thin = 0.8f * u
                onDrawBehind {
                    val p = pulse.value
                    drawCircle(halo, haloR, c, alpha = glow * (0.8f + 0.2f * p))
                    rotate(rot.value, c) {
                        val a = glow * (0.75f + 0.25f * p)
                        for (k in 0 until NO_RAYS) {
                            val long = k % 2 == 0
                            val lenF = if (long) 1f else 0.62f
                            val r2 = r0 + (maxR - r0) * lenF * (0.9f + 0.1f * p)
                            val dx = dirs[k * 2]
                            val dy = dirs[k * 2 + 1]
                            drawLine(
                                rayBrush, Offset(c.x + dx * r0, c.y + dy * r0), Offset(c.x + dx * r2, c.y + dy * r2),
                                strokeWidth = if (long) wide else thin, alpha = a,
                            )
                        }
                    }
                    for (i in 0 until 3) {
                        val rr = (74f + i * 24f) * u * (1f + 0.015f * p)
                        drawCircle(NO_GOLD, rr, c, alpha = 0.16f * glow * (1f - i * 0.25f), style = sArc)
                    }
                    drawPath(outer, NO_GOLD, alpha = 0.55f + 0.1f * p, style = sOuter)
                    drawPath(inner, NO_GOLDEN, alpha = 0.35f, style = sInner)
                    drawPath(dia, NO_GOLD, alpha = 0.75f)
                }
            },
    )
}

// ---------------------------------------------------------------------
// Remplissage du gros chiffre : or métallique avec reflet qui glisse
// ---------------------------------------------------------------------

@Composable
fun noirOrMoyenneBrush(): Brush {
    val tr = rememberInfiniteTransition(label = "noMoy")
    val s by tr.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(3600, easing = LinearEasing)),
        label = "noMoyS",
    )
    val span = with(LocalDensity.current) { 150.dp.toPx() }
    val x = s * span * 2f
    return Brush.linearGradient(
        0f to NO_DARK,
        0.28f to NO_LIGHT,
        0.5f to NO_GOLD,
        0.62f to NO_CREAM,
        0.72f to NO_GOLD,
        1f to NO_GOLDEN,
        start = Offset(x, 0f), end = Offset(x + span, span * 0.45f),
        tileMode = TileMode.Mirror,
    )
}
