package fr.scodocprime.app.ui

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import fr.scodocprime.app.data.Releve
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

private const val RB_N = 36
private const val RB_BANDS = 7
private const val RB_SHOCK_S = 1.4f
private const val RB_TRAIL = 64
private const val RB_TRAIL_MS = 600f
private const val RB_SPARKS = 120
private val HOME_PADDING = 16.dp

private val RB_ARC_HUES = floatArrayOf(0f, 30f, 55f, 120f, 190f, 230f, 280f)

private val RB_TEXT_COLORS = listOf(
    Color(0xFFFF6B6B), Color(0xFFFFB347), Color(0xFFFFF36B), Color(0xFF6BFF9A),
    Color(0xFF6BDCFF), Color(0xFF9AA8FF), Color(0xFFE88BFF), Color(0xFFFF6B6B),
)

private fun rbHsv(h: Float, s: Float, v: Float, a: Float): Color {
    var hh = h % 360f
    if (hh < 0f) hh += 360f
    return Color.hsv(hh, s.coerceIn(0f, 1f), v.coerceIn(0f, 1f), a.coerceIn(0f, 1f))
}

private fun rbSeconds(frameNanos: Long): Float = ((frameNanos / 1_000_000L) % 3_600_000L) / 1000f

@Composable
private fun rbClock(): MutableFloatState {
    val s = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(s) {
        while (true) withFrameNanos { n -> s.floatValue = rbSeconds(n) }
    }
    return s
}

private fun DrawScope.rbStar(c: Offset, r: Float, color: Color) {
    if (r <= 0.2f) return
    val sw = (r * 0.3f).coerceAtLeast(1f)
    drawLine(color, Offset(c.x - r, c.y), Offset(c.x + r, c.y), strokeWidth = sw, cap = StrokeCap.Round)
    drawLine(color, Offset(c.x, c.y - r), Offset(c.x, c.y + r), strokeWidth = sw, cap = StrokeCap.Round)
    drawCircle(color, sw * 0.9f, c)
}

private class RbDecorState {
    val ribbons = List(2) { ElasticRibbon(RB_BANDS + 1, RB_N) }
    val path = Path()
    var ready = false
    var lastTapId = -1L
    val taps = FloatArray(8 * 3)
    var press = 0f
    var lastNs = 0L
}

@Composable
fun RainbowDecor() {
    val touch = LocalTouch.current
    val tilt = LocalTilt.current
    val dens = LocalDensity.current.density
    val st = remember { RbDecorState() }
    val time = remember { mutableFloatStateOf(0f) }
    val dust = remember {
        List(36) { floatArrayOf(Random.nextFloat(), Random.nextFloat(), Random.nextFloat(), Random.nextFloat()) }
    }
    LaunchedEffect(st) {
        while (true) withFrameNanos { n ->
            val dt = if (st.lastNs == 0L) 0f else ((n - st.lastNs) / 1e9f).coerceIn(0f, 0.1f)
            st.lastNs = n
            val target = if (touch.down) 1f else 0f
            st.press += (target - st.press) * (1f - exp(-dt * 7f))
            if (st.ready) {
                val p = touch.pos
                if (!touch.down || p == null) st.ribbons.forEach { it.release() }
                else if (st.ribbons.none { it.grabbed >= 0 }) st.ribbons.any { it.tryGrab(p.x, p.y, 26f * dens) }
                val last = touch.taps.lastOrNull()
                if (st.lastTapId < 0L) st.lastTapId = last?.id ?: 0L
                for (tap in touch.taps) if (tap.id > st.lastTapId) st.ribbons.forEach { it.pluck(tap.pos.x, tap.pos.y, 120f * dens, 700f * dens) }
                last?.let { st.lastTapId = it.id }
                st.ribbons.forEach { it.step(dt, p?.x ?: 0f, p?.y ?: 0f) }
            }
            time.floatValue = rbSeconds(n)
        }
    }
    Canvas(Modifier.fillMaxSize()) {
        val t = time.floatValue
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val hue0 = t * 36f
        val now = SystemClock.uptimeMillis()
        val press = st.press
        val finger = touch.pos
        val tx = tilt.x
        val ty = tilt.y

        var nTaps = 0
        for (tap in touch.taps) {
            if (nTaps >= 8) break
            val age = (now - tap.time) / 1000f
            if (age < 0f || age > RB_SHOCK_S) continue
            st.taps[nTaps * 3] = tap.pos.x
            st.taps[nTaps * 3 + 1] = tap.pos.y
            st.taps[nTaps * 3 + 2] = age
            nTaps++
        }

        for (i in 0 until 5) {
            val fx = 0.5f + 0.4f * sin(t * (0.07f + i * 0.023f) + i * 1.7f)
            val fy = 0.5f + 0.42f * cos(t * (0.05f + i * 0.019f) + i * 2.3f)
            val c = Offset(fx * w, fy * h)
            val rad = w * (0.5f + 0.12f * sin(t * 0.3f + i))
            val col = rbHsv(hue0 + i * 72f, 0.85f, 1f, 0.15f)
            drawCircle(Brush.radialGradient(listOf(col, Color.Transparent), center = c, radius = rad), rad, c)
        }

        rbRibbon(st, st.ribbons[0], t, hue0, 0.18f, 0.48f, 0.05f, 5.0f, 0.5f, h * 0.032f, 0.30f, tx, ty)
        rbRibbon(st, st.ribbons[1], t + 37f, hue0 + 180f, 0.82f, 0.62f, 0.04f, 4.0f, -0.4f, h * 0.022f, 0.18f, tx, ty)
        st.ready = true

        if (finger != null && press > 0.01f && st.ribbons.any { it.grabbed >= 0 }) {
            val rr = w * 0.32f
            drawCircle(
                Brush.radialGradient(listOf(rbHsv(hue0 * 2f, 0.7f, 1f, 0.22f * press), Color.Transparent), center = finger, radius = rr),
                rr, finger,
            )
        }

        val ringGap = 9.dp.toPx()
        val ringW = 5.dp.toPx()
        for (k in 0 until nTaps) {
            val c = Offset(st.taps[k * 3], st.taps[k * 3 + 1])
            val age = st.taps[k * 3 + 2]
            val fade = 1f - age / RB_SHOCK_S
            val front = age * size.maxDimension * 0.9f
            if (age < 0.25f) {
                val fr = 70.dp.toPx()
                drawCircle(
                    Brush.radialGradient(listOf(Color.White.copy(alpha = 0.45f * (1f - age / 0.25f)), Color.Transparent), center = c, radius = fr),
                    fr, c,
                )
            }
            for (ring in 0 until 7) {
                val rr = front - ring * ringGap
                if (rr <= 0f) continue
                drawCircle(
                    rbHsv(hue0 + ring * 51.4f, 0.9f, 1f, 0.55f * fade * fade), rr, c,
                    style = Stroke(width = ringW * (0.4f + 0.6f * fade)),
                )
            }
        }

        for (s in dust) {
            val tw = 0.5f + 0.5f * sin(t * (1.5f + s[2] * 2f) + s[3] * 6.283f)
            val x = ((s[0] + t * 0.004f * (0.5f + s[2])) % 1f) * w
            val y = ((s[1] + sin(t * 0.2f + s[3] * 6f) * 0.01f + 1f) % 1f) * h
            val col = rbHsv(hue0 + s[3] * 360f, 0.5f, 1f, 0.12f + 0.45f * tw * tw)
            val rr = (1f + 2f * s[2]) * density * (0.6f + 0.6f * tw)
            if (s[2] > 0.7f) rbStar(Offset(x, y), rr * 2.2f, col) else drawCircle(col, rr, Offset(x, y))
        }
    }
}

private fun DrawScope.rbRibbon(
    st: RbDecorState, r: ElasticRibbon, t: Float, hue0: Float,
    yA: Float, yB: Float, amp: Float, freq: Float, speed: Float,
    bw: Float, alpha: Float,
    tiltX: Float, tiltY: Float,
) {
    val n = RB_N
    val w = size.width
    val h = size.height
    for (b in 0..RB_BANDS) {
        val off = (b - RB_BANDS / 2f) * bw
        for (j in 0..n) {
            val u = j / n.toFloat()
            val wob = 1f + 0.3f * sin(u * 4f + t * 0.6f + b * 0.15f)
            r.setRest(
                b, j,
                w * (-0.08f + 1.16f * u) + tiltX * w * 0.04f,
                h * (yA + (yB - yA) * u) + tiltY * h * 0.04f +
                    sin(u * freq + t * speed) * amp * h +
                    sin(u * freq * 2.3f - t * speed * 1.7f) * amp * 0.3f * h +
                    off * wob,
            )
        }
    }
    val glow = alpha * (1f + 0.8f * (r.stretch / (w * 0.5f)).coerceAtMost(1f))
    val p = st.path
    for (b in 0 until RB_BANDS) {
        p.reset()
        p.moveTo(r.x(b, 0), r.y(b, 0))
        for (j in 1 until n) p.quadraticTo(r.x(b, j), r.y(b, j), (r.x(b, j) + r.x(b, j + 1)) / 2f, (r.y(b, j) + r.y(b, j + 1)) / 2f)
        p.lineTo(r.x(b, n), r.y(b, n))
        val c = b + 1
        p.lineTo(r.x(c, n), r.y(c, n))
        p.lineTo((r.x(c, n) + r.x(c, n - 1)) / 2f, (r.y(c, n) + r.y(c, n - 1)) / 2f)
        for (j in n - 1 downTo 1) p.quadraticTo(r.x(c, j), r.y(c, j), (r.x(c, j) + r.x(c, j - 1)) / 2f, (r.y(c, j) + r.y(c, j - 1)) / 2f)
        p.lineTo(r.x(c, 0), r.y(c, 0))
        p.close()
        val hb = hue0 + b * (360f / RB_BANDS)
        drawPath(
            p,
            Brush.horizontalGradient(
                listOf(rbHsv(hb, 0.85f, 1f, glow), rbHsv(hb + 70f, 0.85f, 1f, glow), rbHsv(hb + 140f, 0.85f, 1f, glow)),
                startX = 0f, endX = w,
            ),
        )
    }
}

private class RbOverlayState {
    val tx = FloatArray(RB_TRAIL)
    val ty = FloatArray(RB_TRAIL)
    val tt = LongArray(RB_TRAIL)
    val ts = IntArray(RB_TRAIL)
    val tq = IntArray(RB_TRAIL)
    var head = RB_TRAIL - 1
    var count = 0
    var stroke = 0
    var seq = 0
    var wasDown = false
    val p = FloatArray(RB_SPARKS * 6)
    var lastTapId = 0L
    var primed = false
    var lastNs = 0L
    var t = 0f
    var active = false

    fun push(x: Float, y: Float, now: Long) {
        head = (head + 1) % RB_TRAIL
        tx[head] = x
        ty[head] = y
        tt[head] = now
        ts[head] = stroke
        tq[head] = seq++
        if (count < RB_TRAIL) count++
    }

    fun spawn(x: Float, y: Float, hueBase: Float, dens: Float) {
        var made = 0
        for (i in 0 until RB_SPARKS) {
            val o = i * 6
            if (p[o + 4] > 0f) continue
            val ang = Random.nextFloat() * 2f * PI.toFloat()
            val sp = (140f + Random.nextFloat() * 320f) * dens
            p[o] = x
            p[o + 1] = y
            p[o + 2] = cos(ang) * sp
            p[o + 3] = sin(ang) * sp - 60f * dens
            p[o + 4] = 1f
            p[o + 5] = hueBase + made * (360f / 16f) + Random.nextFloat() * 20f
            if (++made >= 16) break
        }
    }
}

@Composable
fun RainbowOverlay() {
    val touch = LocalTouch.current
    val dens = LocalDensity.current.density
    val st = remember { RbOverlayState() }
    val tick = remember { mutableIntStateOf(0) }
    LaunchedEffect(st) {
        while (true) withFrameNanos { n ->
            val dt = if (st.lastNs == 0L) 0f else ((n - st.lastNs) / 1e9f).coerceIn(0f, 0.1f)
            st.lastNs = n
            st.t = rbSeconds(n)
            val now = SystemClock.uptimeMillis()
            val pos = touch.pos
            val down = touch.down
            if (down && pos != null) {
                if (!st.wasDown) {
                    st.stroke++
                    st.push(pos.x, pos.y, now)
                } else {
                    val dx = pos.x - st.tx[st.head]
                    val dy = pos.y - st.ty[st.head]
                    if (dx * dx + dy * dy > 4f * dens * dens) st.push(pos.x, pos.y, now)
                }
            }
            st.wasDown = down
            if (!st.primed) {
                st.lastTapId = touch.taps.lastOrNull()?.id ?: 0L
                st.primed = true
            } else {
                for (tap in touch.taps) {
                    if (tap.id > st.lastTapId) {
                        st.lastTapId = tap.id
                        st.spawn(tap.pos.x, tap.pos.y, st.t * 36f, dens)
                    }
                }
            }
            var alive = false
            val drag = (1f - 2.5f * dt).coerceIn(0f, 1f)
            for (i in 0 until RB_SPARKS) {
                val o = i * 6
                if (st.p[o + 4] <= 0f) continue
                st.p[o + 4] -= dt / 0.6f
                st.p[o] += st.p[o + 2] * dt
                st.p[o + 1] += st.p[o + 3] * dt
                st.p[o + 2] *= drag
                st.p[o + 3] = st.p[o + 3] * drag + 420f * dens * dt
                if (st.p[o + 4] > 0f) alive = true
            }
            val trailAlive = st.count > 0 && (now - st.tt[st.head]) < RB_TRAIL_MS + 50f
            val nowActive = alive || trailAlive || down
            if (nowActive || st.active) tick.intValue++
            st.active = nowActive
        }
    }
    Canvas(Modifier.fillMaxSize()) {
        tick.intValue
        if (!st.active) return@Canvas
        val now = SystemClock.uptimeMillis()
        val t = st.t
        val maxW = 6.dp.toPx()
        for (k in 1 until st.count) {
            val i0 = (st.head - (st.count - k) + RB_TRAIL * 2) % RB_TRAIL
            val i1 = (st.head - (st.count - 1 - k) + RB_TRAIL * 2) % RB_TRAIL
            if (st.ts[i0] != st.ts[i1]) continue
            val age = (now - st.tt[i1]) / RB_TRAIL_MS
            if (age >= 1f || age < 0f) continue
            val a = 1f - age
            val hue = st.tq[i1] * 9f - t * 240f
            val p0 = Offset(st.tx[i0], st.ty[i0])
            val p1 = Offset(st.tx[i1], st.ty[i1])
            drawLine(rbHsv(hue, 0.8f, 1f, 0.14f * a), p0, p1, strokeWidth = maxW * a * 2.4f, cap = StrokeCap.Round)
            drawLine(rbHsv(hue, 0.75f, 1f, 0.55f * a), p0, p1, strokeWidth = (maxW * a).coerceAtLeast(0.5f), cap = StrokeCap.Round)
        }
        for (i in 0 until RB_SPARKS) {
            val o = i * 6
            val life = st.p[o + 4]
            if (life <= 0f) continue
            val c = Offset(st.p[o], st.p[o + 1])
            val col = rbHsv(st.p[o + 5] + t * 120f, 0.7f, 1f, 0.9f * life)
            rbStar(c, 5.dp.toPx() * (0.3f + 0.7f * life), col)
        }
    }
}

@Composable
fun rainbowCardModifier(): Modifier {
    val time = rbClock()
    return Modifier.drawWithContent {
        drawContent()
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@drawWithContent
        val hue0 = time.floatValue * 36f
        val cr = 12.dp.toPx()
        drawRoundRect(
            Brush.linearGradient(
                listOf(rbHsv(hue0, 0.8f, 1f, 0.06f), Color.Transparent, rbHsv(hue0 + 180f, 0.8f, 1f, 0.05f)),
                start = Offset.Zero, end = Offset(w, h),
            ),
            cornerRadius = CornerRadius(cr),
        )
        val sw = 1.5.dp.toPx()
        val colors = List(7) { k -> rbHsv(hue0 + k * 60f, 0.8f, 1f, 0.85f) }
        drawRoundRect(
            Brush.sweepGradient(colors, center = Offset(w / 2f, h / 2f)),
            topLeft = Offset(sw / 2f, sw / 2f),
            size = Size(w - sw, h - sw),
            cornerRadius = CornerRadius((cr - sw / 2f).coerceAtLeast(0f)),
            style = Stroke(sw),
        )
    }
}

@Composable
fun RainbowHeaderBackdrop(r: Releve, modifier: Modifier) {
    val time = rbClock()
    val drawIn = remember { Animatable(0f) }
    LaunchedEffect(drawIn) { drawIn.animateTo(1f, tween(1800, easing = FastOutSlowInEasing)) }
    val m = r.moyenne?.numeric
    val glow = if (m == null) 0.5f else (m / 20.0).toFloat().coerceIn(0f, 1f)
    val stars = remember {
        List(22) { floatArrayOf(Random.nextFloat(), Random.nextFloat(), Random.nextFloat(), Random.nextFloat()) }
    }
    Canvas(modifier.drawWithContent {
        val edge = HOME_PADDING.toPx()
        clipRect(left = -edge, right = size.width + edge) { this@drawWithContent.drawContent() }
    }) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val t = time.floatValue
        val p = drawIn.value
        val hue0 = t * 36f
        val band = 7.dp.toPx()
        val rIn = 80.dp.toPx()
        val cx = minOf(w * 0.30f, 96.dp.toPx())
        val cy = minOf(146.dp.toPx(), h * 0.62f)
        val center = Offset(cx, cy)
        val rMid = rIn + band * 3.5f

        val haloR = rMid * 1.3f
        drawCircle(
            Brush.radialGradient(listOf(Color.White.copy(alpha = 0.06f * p), Color.Transparent), center = center, radius = haloR),
            haloR, center,
        )
        drawArc(
            rbHsv(hue0 + 120f, 0.6f, 1f, 0.09f * p), 180f, 180f * p, false,
            topLeft = Offset(cx - rMid, cy - rMid), size = Size(rMid * 2f, rMid * 2f),
            style = Stroke(band * 7f + 14.dp.toPx(), cap = StrokeCap.Round),
        )
        for (k in 0 until 7) {
            val pk = (p * 1.35f - k * 0.05f).coerceIn(0f, 1f)
            if (pk <= 0f) continue
            val rk = rIn + band * (6 - k + 0.5f)
            drawArc(
                rbHsv(RB_ARC_HUES[k] + hue0, 0.85f, 1f, 0.48f), 180f, 180f * pk, false,
                topLeft = Offset(cx - rk, cy - rk), size = Size(rk * 2f, rk * 2f),
                style = Stroke(band * 1.04f),
            )
        }
        if (p >= 1f) {
            val sh = (t * 45f) % 260f - 40f
            if (sh > -20f && sh < 162f) {
                drawArc(
                    Color.White.copy(alpha = 0.13f), 180f + sh.coerceAtLeast(0f), 18f, false,
                    topLeft = Offset(cx - rMid, cy - rMid), size = Size(rMid * 2f, rMid * 2f),
                    style = Stroke(band * 7f),
                )
            }
        } else {
            val ang = ((180f + 180f * (p * 1.35f).coerceAtMost(1f)) * PI / 180.0).toFloat()
            val tip = Offset(cx + cos(ang) * rMid, cy + sin(ang) * rMid)
            val tr = 26.dp.toPx()
            drawCircle(
                Brush.radialGradient(listOf(Color.White.copy(alpha = 0.7f * (1f - p)), Color.Transparent), center = tip, radius = tr),
                tr, tip,
            )
        }
        val cf = ((p - 0.8f) / 0.2f).coerceIn(0f, 1f)
        if (cf > 0f) {
            val bob = sin(t * 0.8f) * 3.dp.toPx()
            rbCloud(Offset(cx - rMid, cy + 4.dp.toPx() + bob), cf)
            rbCloud(Offset(cx + rMid, cy + 4.dp.toPx() - bob), cf)
        }
        val shown = 10 + (glow * 12f).toInt()
        for (i in 0 until shown.coerceAtMost(stars.size)) {
            val s = stars[i]
            val tw = 0.5f + 0.5f * sin(t * (1.2f + s[3] * 2.5f) + s[2] * 6.283f)
            val c = Offset(s[0] * w, s[1] * h)
            rbStar(c, (2f + 3f * s[3]).dp.toPx() * (0.5f + 0.5f * tw), rbHsv(hue0 + s[2] * 360f, 0.55f, 1f, 0.65f * tw * p))
        }
    }
}

private fun DrawScope.rbCloud(c: Offset, a: Float) {
    val col = Color.White.copy(alpha = 0.2f * a)
    val u = 1.dp.toPx()
    drawCircle(col, 10f * u, Offset(c.x - 14f * u, c.y))
    drawCircle(col, 13f * u, Offset(c.x, c.y - 6f * u))
    drawCircle(col, 10f * u, Offset(c.x + 14f * u, c.y))
    drawCircle(col, 11f * u, Offset(c.x, c.y + 4f * u))
}

@Composable
fun rainbowMoyenneBrush(): Brush {
    val tr = rememberInfiniteTransition(label = "rbMoy")
    val p by tr.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing)),
        label = "rbMoyP",
    )
    val len = with(LocalDensity.current) { 220.dp.toPx() }
    val s = p * len
    return Brush.linearGradient(RB_TEXT_COLORS, start = Offset(s, 0f), end = Offset(s + len, 0f), tileMode = TileMode.Repeated)
}
