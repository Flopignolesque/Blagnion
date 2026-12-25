package fr.scodocprime.app.ui

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationBarItemColors
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.LinearGradientShader
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import fr.scodocprime.app.data.Releve
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.flow.first

private const val RB_SHOCK_S = 0.45f
private const val RB_TRAIL = 64
private const val RB_TRAIL_MS = 600f
private const val RB_SPARKS = 120
private val HOME_PADDING = 16.dp

private val RB_ARC_HUES = floatArrayOf(0f, 30f, 55f, 120f, 190f, 230f, 280f)

private val RB_TEXT_COLORS = listOf(
    Color(0xFFFF6B6B), Color(0xFFFFB347), Color(0xFFFFF36B), Color(0xFF6BFF9A),
    Color(0xFF6BDCFF), Color(0xFF9AA8FF), Color(0xFFE88BFF), Color(0xFFFF6B6B),
)

private val RB_TEXT_LIGHT = listOf(
    Color(0xFFE0245E), Color(0xFFD65A10), Color(0xFF9C7400), Color(0xFF138A4A),
    Color(0xFF0B78B5), Color(0xFF4A55E0), Color(0xFFA22FD0), Color(0xFFE0245E),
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
    val moving = LocalMotion.current.on
    LaunchedEffect(s, moving) {
        do withFrameNanos { n -> s.floatValue = rbSeconds(n) } while (moving)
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

private val RB_PASTELS = listOf(
    Triple(0.10f, 0.07f, Color(0xFFFFAABE)), Triple(0.95f, 0.21f, Color(0xFFFFD68C)), Triple(0.05f, 0.47f, Color(0xFFA0E1FF)),
    Triple(0.98f, 0.60f, Color(0xFFB9F5C8)), Triple(0.22f, 0.88f, Color(0xFFCDAFFF)), Triple(0.95f, 0.98f, Color(0xFFFFB4E1)),
)

@Composable
fun RainbowDecor() {
    val light = rainbowIsLight()
    val neon = LocalRainbowNeon.current
    val touch = LocalTouch.current
    val tilt = LocalTilt.current
    val time = rbClock()
    Canvas(Modifier.fillMaxSize()) {
        val t = time.floatValue
        val w = size.width
        if (w <= 0f || size.height <= 0f) return@Canvas
        if (light) RB_PASTELS.forEachIndexed { i, (x, y, c) ->
            val drift = 26.dp.toPx()
            val o = Offset(x * w + drift * sin(i.toFloat()) + tilt.x * drift, y * size.height + drift * cos(i * 2f) + tilt.y * drift)
            val r = w * 0.62f
            drawCircle(Brush.radialGradient(listOf(c.copy(alpha = 0.85f), c.copy(alpha = 0f)), center = o, radius = r), r, o)
        }
        if (neon) for (i in 0 until 5) {
            val o = Offset(
                w * (0.5f + 0.4f * sin(t * (0.07f + i * 0.023f) + i * 1.7f) + tilt.x * 0.06f),
                size.height * (0.5f + 0.42f * cos(t * (0.05f + i * 0.019f) + i * 2.3f) + tilt.y * 0.04f),
            )
            val c = rbHsv(t * 36f + i * 72f, 0.85f, 1f, 0.30f)
            val r = w * 0.62f
            drawCircle(Brush.radialGradient(listOf(c, c.copy(alpha = 0f)), center = o, radius = r), r, o)
        }
        val now = SystemClock.uptimeMillis()
        for (tap in touch.taps) {
            val age = (now - tap.time) / 1000f
            if (age < 0f || age > RB_SHOCK_S) continue
            val k = age / RB_SHOCK_S
            for (ring in RB_SPECTRUM.indices) {
                val r = (34f * (1f - (1f - k) * (1f - k)) - ring * 3f).dp.toPx()
                if (r > 0f) drawCircle(RB_SPECTRUM[ring].copy(alpha = 0.5f * (1f - k)), r, tap.pos, style = Stroke(2.dp.toPx()))
            }
        }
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
            val sp = (40f + Random.nextFloat() * 60f) * dens
            p[o] = x
            p[o + 1] = y
            p[o + 2] = cos(ang) * sp
            p[o + 3] = sin(ang) * sp - 20f * dens
            p[o + 4] = 1f
            p[o + 5] = hueBase + made * (360f / 7f) + Random.nextFloat() * 20f
            if (++made >= 7) break
        }
    }
}

@Composable
fun RainbowOverlay() {
    val touch = LocalTouch.current
    val dens = LocalDensity.current.density
    val st = remember { RbOverlayState() }
    val tick = remember { mutableIntStateOf(0) }
    val moving = LocalMotion.current.on
    LaunchedEffect(st, moving) {
        while (moving) {
            if (st.primed && !st.active) {
                snapshotFlow { touch.down || (touch.taps.lastOrNull()?.id ?: 0L) > st.lastTapId }.first { it }
                st.lastNs = 0L
            }
            withFrameNanos { n ->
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
                st.p[o + 4] -= dt / 0.45f
                st.p[o] += st.p[o + 2] * dt
                st.p[o + 1] += st.p[o + 3] * dt
                st.p[o + 2] *= drag
                st.p[o + 3] = st.p[o + 3] * drag + 80f * dens * dt
                if (st.p[o + 4] > 0f) alive = true
            }
            val trailAlive = st.count > 0 && (now - st.tt[st.head]) < RB_TRAIL_MS + 50f
            val nowActive = alive || trailAlive || down
            if (nowActive || st.active) tick.intValue++
            st.active = nowActive
            }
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
            rbStar(c, 3.dp.toPx() * (0.3f + 0.7f * life), col)
        }
    }
}

private val RB_CARD = Color(0xFF17171D)

class SpectrumOrder(var next: Int = 0)

val LocalSpectrumOrder = staticCompositionLocalOf { SpectrumOrder() }
val LocalAppTile = staticCompositionLocalOf { false }
val LocalCardSlot = staticCompositionLocalOf<Int?> { null }

@Composable
fun CardSlot(index: Int, content: @Composable () -> Unit) = CompositionLocalProvider(LocalCardSlot provides index, content = content)

fun <T> LazyListScope.cardItems(list: List<T>, first: Int, key: (T) -> Any, content: @Composable (T) -> Unit) =
    itemsIndexed(list, key = { _, it -> key(it) }) { i, it -> CardSlot(first + i) { content(it) } }

val LocalCardColor = staticCompositionLocalOf { RB_SPECTRUM[0] }

@Composable
fun rainbowIsLight(): Boolean = LocalRootBackground.current.luminance() > 0.5f

private val RB_SPECTRUM = listOf(
    Color(0xFFFF5C5C), Color(0xFFFF9F43), Color(0xFFFFE14D), Color(0xFF4DDF86),
    Color(0xFF46BDF5), Color(0xFF7C8CFF), Color(0xFFD077FF),
)

const val NO_COLOR = -1

fun cardColor(index: Int): Color = if (index == NO_COLOR) Color.Transparent else RB_SPECTRUM[index.mod(RB_SPECTRUM.size)]

@Composable
fun rainbowCardModifier(): Modifier {
    if (rainbowIsLight()) return Modifier.drawBehind {
        val cr = CornerRadius(14.dp.toPx())
        val sw = 1.dp.toPx()
        drawRoundRect(Color.White.copy(alpha = 0.72f), cornerRadius = cr)
        drawRoundRect(Color.White.copy(alpha = 0.95f), Offset(sw / 2f, sw / 2f), Size(size.width - sw, size.height - sw), cr, Stroke(sw))
    }
    if (LocalRainbowNeon.current) {
        val time = rbClock()
        return Modifier.drawBehind {
            val cr = CornerRadius(14.dp.toPx())
            val sw = 1.5.dp.toPx()
            drawRoundRect(Color(0x75181826), cornerRadius = cr)
            drawRoundRect(
                Brush.sweepGradient(List(7) { rbHsv(time.floatValue * 36f + it * 60f, 0.75f, 1f, 0.85f) }, center = center),
                Offset(sw / 2f, sw / 2f), Size(size.width - sw, size.height - sw), cr, style = Stroke(sw),
            )
        }
    }
    val c = LocalCardColor.current
    val tile = LocalAppTile.current
    return Modifier.clip(RoundedCornerShape(14.dp)).drawBehind {
        if (tile) drawRect(Brush.horizontalGradient(listOf(c.copy(alpha = 0.42f), c.copy(alpha = 0.17f)))) else drawRect(RB_CARD)
        if (size.width > 120.dp.toPx()) drawRect(c, size = Size(5.dp.toPx(), size.height))
    }
}

@Composable
fun rainbowPillInk(): Color = when {
    rainbowIsLight() -> Color(0xFF2A2440)
    LocalRainbowNeon.current -> Color(0xFF08080C)
    else -> LocalCardColor.current
}

private val RB_HOLO = listOf(Color(0xFFFFC2F0), Color(0xFFB2FFF2), Color(0xFFE0E0FF), Color(0xFFFFF5B2))

fun Modifier.rainbowPill(): Modifier = composed {
    if (rainbowIsLight()) return@composed Modifier.background(Color.White.copy(alpha = 0.85f))
    if (LocalRainbowNeon.current) return@composed Modifier.background(Brush.linearGradient(RB_HOLO))
    Modifier.background(lerp(RB_CARD, LocalCardColor.current, 0.2f))
}

@Composable
fun ueInk(color: Color): Color = if (LocalAppTheme.current.id == "arcenciel") MaterialTheme.colorScheme.onSurface else readable(color, cardSurface())

@Composable
fun ueGradeStyle(v: Double?, plain: Color): TextStyle {
    if (LocalAppTheme.current.id != "arcenciel" || v == null) return TextStyle(color = plain)
    if (v >= 10) return TextStyle(brush = rainbowMoyenneBrush(90.dp))
    val light = rainbowIsLight()
    val c = when {
        v >= 8 -> if (light) Color(0xFFE85D00) else Color(0xFFFF9124)
        else -> if (light) Color(0xFFE8002F) else Color(0xFFFF3B55)
    }
    return TextStyle(color = c, shadow = if (light) null else Shadow(c.copy(alpha = 0.8f), blurRadius = 14f))
}

@Composable
fun onCard(c: Color, min: Float = 4.5f): Color =
    if (LocalAppTheme.current.id == "arcenciel" && !rainbowIsLight()) lerp(c, Color.White, 0.55f) else readable(c, cardSurface(), min)

private fun spectrumAt(f: Float): Color {
    val p = f.coerceIn(0f, 1f) * (RB_SPECTRUM.size - 1)
    val i = p.toInt().coerceAtMost(RB_SPECTRUM.size - 2)
    return lerp(RB_SPECTRUM[i], RB_SPECTRUM[i + 1], p - i)
}

@Composable
fun navItemColors(index: Int, count: Int): NavigationBarItemColors {
    if (LocalAppTheme.current.id != "arcenciel" || LocalRainbowNeon.current || rainbowIsLight()) {
        return NavigationBarItemDefaults.colors(selectedTextColor = MaterialTheme.colorScheme.onSurface)
    }
    val c = spectrumAt(index / (count - 1f).coerceAtLeast(1f))
    return NavigationBarItemDefaults.colors(
        selectedIconColor = c, selectedTextColor = c, unselectedIconColor = c, unselectedTextColor = c, indicatorColor = c.copy(alpha = 0.25f),
    )
}

@Composable
fun navBarColor(): Color = when {
    LocalAppTheme.current.id != "arcenciel" -> NavigationBarDefaults.containerColor
    rainbowIsLight() -> Color.White.copy(alpha = 0.5f)
    LocalRainbowNeon.current -> Color(0x990B0B12)
    else -> Color.Black
}

@Composable
fun RainbowHeaderBackdrop(r: Releve, modifier: Modifier) {
    val light = rainbowIsLight()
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
        val band = 5.dp.toPx()
        val rIn = 42.dp.toPx()
        val cx = minOf(w - 88.dp.toPx(), 290.dp.toPx())
        val cy = minOf(146.dp.toPx(), h * 0.62f)
        val center = Offset(cx, cy)
        val rMid = rIn + band * 3.5f

        val haloR = rMid * 1.3f
        drawCircle(
            Brush.radialGradient(listOf(Color.White.copy(alpha = 0.06f * p), Color.Transparent), center = center, radius = haloR),
            haloR, center,
        )
        for (k in 0 until 7) {
            val pk = (p * 1.35f - k * 0.05f).coerceIn(0f, 1f)
            if (pk <= 0f) continue
            val rk = rIn + band * (6 - k + 0.5f)
            drawArc(
                rbHsv(RB_ARC_HUES[k], if (light) 0.62f else 0.85f, 1f, if (light) 0.62f else 0.6f), 180f, 180f * pk, false,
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
            rbCloud(Offset(cx - rMid, cy + 4.dp.toPx() + bob), cf, light)
            rbCloud(Offset(cx + rMid, cy + 4.dp.toPx() - bob), cf, light)
        }
        val shown = 10 + (glow * 12f).toInt()
        for (i in 0 until shown.coerceAtMost(stars.size)) {
            val s = stars[i]
            val tw = 0.5f + 0.5f * sin(t * (1.2f + s[3] * 2.5f) + s[2] * 6.283f)
            val c = Offset(s[0] * w, s[1] * h)
            rbStar(c, (2f + 3f * s[3]).dp.toPx() * (0.5f + 0.5f * tw), rbHsv(hue0 + s[2] * 360f, if (light) 0.8f else 0.55f, 1f, 0.65f * tw * p))
        }
    }
}

private fun DrawScope.rbCloud(c: Offset, a: Float, light: Boolean) {
    val col = Color.White.copy(alpha = (if (light) 0.8f else 0.2f) * a)
    val u = 1.dp.toPx()
    drawCircle(col, 10f * u, Offset(c.x - 14f * u, c.y))
    drawCircle(col, 13f * u, Offset(c.x, c.y - 6f * u))
    drawCircle(col, 10f * u, Offset(c.x + 14f * u, c.y))
    drawCircle(col, 11f * u, Offset(c.x, c.y + 4f * u))
}

@Composable
fun rainbowMoyenneBrush(length: Dp = 220.dp): Brush {
    val at = loop(2600, "rbMoy")
    val len = with(LocalDensity.current) { length.toPx() }
    val colors = if (rainbowIsLight()) RB_TEXT_LIGHT else RB_TEXT_COLORS
    return remember(at, len, colors) {
        MovingBrush(at) { p -> LinearGradientShader(Offset(p * len, 0f), Offset(p * len + len, 0f), colors, tileMode = TileMode.Repeated) }
    }
}
