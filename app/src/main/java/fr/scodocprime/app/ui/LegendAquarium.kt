package fr.scodocprime.app.ui

import android.os.SystemClock
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import fr.scodocprime.app.data.Releve
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

// =====================================================================
// Thème Légendaire « Aquarium » : récif vivant, poissons qui fuient le doigt,
// nourriture au tap, cartes en verre d'eau, moyenne dans une bulle.
// =====================================================================

private const val AQ_PI = 3.1415927f
private const val AQ_TAU = 6.2831855f

private val AQ_AQUA = Color(0xFF7FDBFF)
private val AQ_CORAL = Color(0xFFFF9F5A)
private val AQ_WHITE = Color(0xFFF2FCFF)

private fun aqLerp(a: Float, b: Float, f: Float) = a + (b - a) * f

// ---------------------------------------------------------------------
// Décor plein écran
// ---------------------------------------------------------------------

/** Espèces de poissons : dos, flanc, ventre, nageoires, rayures blanches, flanc bicolore (gramma). */
private class AquaSpecies(
    val top: Color, val body: Color, val belly: Color, val fin: Color,
    val stripes: Boolean, val bicolor: Color? = null,
)

private val AQ_SPECIES = arrayOf(
    // Poisson-clown
    AquaSpecies(Color(0xFFE0560A), Color(0xFFFF7A1F), Color(0xFFFFB066), Color(0xFFFF8E3C), stripes = true),
    // Chirurgien bleu (queue jaune)
    AquaSpecies(Color(0xFF1A3FA8), Color(0xFF2D7DF6), Color(0xFF6FB6FF), Color(0xFFFFD23F), stripes = false),
    // Chirurgien jaune
    AquaSpecies(Color(0xFFF2B705), Color(0xFFFFD84A), Color(0xFFFFF0A0), Color(0xFFFFE27A), stripes = false),
    // Gramma royal (violet → jaune)
    AquaSpecies(Color(0xFF7A2FD0), Color(0xFFB05CFF), Color(0xFFD9A6FF), Color(0xFFFFB347), stripes = false, bicolor = Color(0xFFFFC23D)),
    // Néon
    AquaSpecies(Color(0xFF1FA3B0), Color(0xFF5CE1E6), Color(0xFFD8FFFF), Color(0xFF8FF3F7), stripes = false),
)

private class AquaSim(val d: Float) {
    val rnd = Random(0xA9A)
    var w = 0f
    var h = 0f
    var t = 0f
    private var inited = false

    // --- Poissons ---
    val nF = 8
    val fx = FloatArray(nF); val fy = FloatArray(nF)
    val fvx = FloatArray(nF); val fvy = FloatArray(nF)
    val fTail = FloatArray(nF); val fLen = FloatArray(nF)
    val fWander = FloatArray(nF); val fTurn = FloatArray(nF)
    val fAng = FloatArray(nF); val fPanic = FloatArray(nF); val fChomp = FloatArray(nF)
    val fSpecies = IntArray(nF)
    val fBody = Array(nF) { Path() }
    val fDorsal = Array(nF) { Path() }
    val fVentral = Array(nF) { Path() }
    val fBrush = arrayOfNulls<Brush>(nF)
    val tailPath = Path()
    val finPath = Path()

    // --- Nourriture ---
    val nG = 36
    val gx = FloatArray(nG); val gy = FloatArray(nG)
    val gvx = FloatArray(nG); val gvy = FloatArray(nG)
    val gAge = FloatArray(nG); val gPh = FloatArray(nG)
    val gAlive = BooleanArray(nG)

    // --- Bulles ---
    val nB = 80
    val bx = FloatArray(nB); val by = FloatArray(nB)
    val bvx = FloatArray(nB); val br = FloatArray(nB)
    val bs = FloatArray(nB); val bPh = FloatArray(nB); val bAmp = FloatArray(nB)
    val bAlive = BooleanArray(nB)
    private var emitAcc = 0f

    // --- Doigt / tap ---
    var lastTapId = 0L
    var fingerX = 0f
    var fingerY = 0f
    var fingerDown = false
    var fingerAmt = 0f // influence lissée du doigt (algues)
    var tilt = 0f
    var tapX = 0f
    var tapY = 0f
    var tapAge = 99f

    // --- Décor statique (recalculé quand la taille change) ---
    private var preparedW = -1f
    private var preparedH = -1f
    var bgBrush: Brush = Brush.verticalGradient(listOf(Color(0xFF0A5A86), Color(0xFF00121F)))
    var rayBrush: Brush = bgBrush
    var sandBrush: Brush = bgBrush
    var vignette: Brush = bgBrush
    val sandPath = Path()
    val rockPaths = Array(3) { Path() }
    val rockBrushes = arrayOfNulls<Brush>(3)
    val starPath = Path()
    val sandDots = FloatArray(70 * 3)
    val rayPath = Path()
    val wavePath = Path()
    val corals: Array<FloatArray> = arrayOf(genCoral(1), genCoral(2))
    val coralX = floatArrayOf(0.30f, 0.80f)
    val coralColor = arrayOf(Color(0xFFFF7F6B), Color(0xFFE85D9E))
    val weedX = floatArrayOf(0.05f, 0.11f, 0.21f, 0.42f, 0.58f, 0.66f, 0.91f)
    val weedH = floatArrayOf(0.26f, 0.19f, 0.30f, 0.17f, 0.24f, 0.33f, 0.22f)

    fun sandTop(x: Float): Float =
        h * 0.885f + sin(x / max(w, 1f) * AQ_PI * 3f) * h * 0.012f + sin(x / max(w, 1f) * AQ_PI * 7f + 1f) * h * 0.006f

    /** Corail branchu en coordonnées dp (y vers le haut négatif) : segments x1,y1,x2,y2,largeur,profondeur. */
    private fun genCoral(seed: Int): FloatArray {
        val r = Random(seed * 7919)
        val out = ArrayList<Float>()
        fun branch(x: Float, y: Float, ang: Float, len: Float, width: Float, depth: Int) {
            val x2 = x + cos(ang) * len
            val y2 = y + sin(ang) * len
            out.add(x); out.add(y); out.add(x2); out.add(y2); out.add(width); out.add(depth.toFloat())
            if (depth >= 4) return
            val n = if (depth == 0) 3 else 2
            for (k in 0 until n) {
                val spread = (k - (n - 1) / 2f) * 0.55f + (r.nextFloat() - 0.5f) * 0.3f
                branch(x2, y2, ang + spread, len * (0.68f + r.nextFloat() * 0.15f), width * 0.7f, depth + 1)
            }
        }
        branch(0f, 0f, -AQ_PI / 2f, 26f + seed * 3f, 7f, 0)
        return out.toFloatArray()
    }

    private fun prepare() {
        if (w == preparedW && h == preparedH) return
        preparedW = w; preparedH = h
        bgBrush = Brush.verticalGradient(
            0f to Color(0xFF0B6A98), 0.35f to Color(0xFF03406B), 0.75f to Color(0xFF012A4A), 1f to Color(0xFF00172A),
            startY = 0f, endY = h,
        )
        rayBrush = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.9f), Color.White.copy(alpha = 0f)), startY = 0f, endY = h * 0.78f)
        sandBrush = Brush.verticalGradient(
            listOf(Color(0xFFB59E6E), Color(0xFF7A6440), Color(0xFF3E3220)), startY = h * 0.87f, endY = h,
        )
        vignette = Brush.radialGradient(
            listOf(Color.Transparent, Color(0x00000000), Color(0x66000A14)),
            center = Offset(w / 2f, h * 0.42f), radius = max(w, h) * 0.75f,
        )
        // Sable
        sandPath.reset()
        sandPath.moveTo(0f, h)
        val steps = 40
        for (i in 0..steps) {
            val x = w * i / steps
            sandPath.lineTo(x, sandTop(x))
        }
        sandPath.lineTo(w, h)
        sandPath.close()
        val r = Random(42)
        for (i in 0 until 70) {
            val x = r.nextFloat() * w
            val top = sandTop(x)
            sandDots[i * 3] = x
            sandDots[i * 3 + 1] = top + 4f * d + r.nextFloat() * (h - top - 4f * d)
            sandDots[i * 3 + 2] = (0.6f + r.nextFloat() * 1.2f) * d
        }
        // Rochers
        val rockXs = floatArrayOf(0.08f, 0.70f, 0.95f)
        val rockRx = floatArrayOf(46f, 34f, 40f)
        val rockRy = floatArrayOf(30f, 22f, 34f)
        for (k in 0 until 3) {
            val p = rockPaths[k]
            p.reset()
            val cx = rockXs[k] * w
            val cy = sandTop(cx) + 6f * d
            val n = 11
            for (i in 0..n) {
                val a = AQ_TAU * (i % n) / n
                val rr = 0.82f + r.nextFloat() * 0.22f
                val x = cx + cos(a) * rockRx[k] * d * rr
                val y = cy + sin(a) * rockRy[k] * d * rr
                if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
            }
            p.close()
            rockBrushes[k] = Brush.verticalGradient(
                listOf(Color(0xFF4F6E7E), Color(0xFF23384A), Color(0xFF14212C)),
                startY = cy - rockRy[k] * d, endY = cy + rockRy[k] * d * 0.4f,
            )
        }
        // Étoile de mer
        starPath.reset()
        val sx = w * 0.52f
        val sy = sandTop(sx) + 14f * d
        for (i in 0 until 10) {
            val a = -AQ_PI / 2f + i * AQ_PI / 5f
            val rr = if (i % 2 == 0) 13f * d else 5.5f * d
            val x = sx + cos(a) * rr
            val y = sy + sin(a) * rr * 0.75f
            if (i == 0) starPath.moveTo(x, y) else starPath.lineTo(x, y)
        }
        starPath.close()
    }

    private fun buildFish(i: Int) {
        val l = fLen[i]
        val sp = AQ_SPECIES[fSpecies[i]]
        fBody[i].apply {
            reset()
            moveTo(0.5f * l, 0f)
            cubicTo(0.42f * l, -0.26f * l, 0.05f * l, -0.30f * l, -0.20f * l, -0.17f * l)
            cubicTo(-0.27f * l, -0.13f * l, -0.31f * l, -0.06f * l, -0.32f * l, 0f)
            cubicTo(-0.31f * l, 0.06f * l, -0.27f * l, 0.11f * l, -0.20f * l, 0.15f * l)
            cubicTo(0.05f * l, 0.28f * l, 0.42f * l, 0.24f * l, 0.5f * l, 0f)
            close()
        }
        fDorsal[i].apply {
            reset()
            moveTo(0.18f * l, -0.20f * l)
            cubicTo(0.08f * l, -0.36f * l, -0.12f * l, -0.40f * l, -0.24f * l, -0.30f * l)
            lineTo(-0.20f * l, -0.12f * l)
            close()
        }
        fVentral[i].apply {
            reset()
            moveTo(0.02f * l, 0.18f * l)
            cubicTo(-0.04f * l, 0.30f * l, -0.14f * l, 0.33f * l, -0.21f * l, 0.27f * l)
            lineTo(-0.18f * l, 0.12f * l)
            close()
        }
        val bi: Color? = sp.bicolor
        fBrush[i] = if (bi != null) {
            Brush.horizontalGradient(
                0f to bi, 0.42f to bi, 0.52f to sp.body, 1f to sp.body,
                startX = -0.32f * l, endX = 0.5f * l,
            )
        } else {
            Brush.verticalGradient(
                0f to sp.top, 0.45f to sp.body, 1f to sp.belly,
                startY = -0.28f * l, endY = 0.26f * l,
            )
        }
    }

    private fun init() {
        inited = true
        for (i in 0 until nF) {
            fSpecies[i] = i % AQ_SPECIES.size
            fLen[i] = (34f + rnd.nextFloat() * 28f) * d
            fx[i] = rnd.nextFloat() * w
            fy[i] = h * (0.12f + rnd.nextFloat() * 0.62f)
            fWander[i] = if (rnd.nextBoolean()) 0f else AQ_PI
            fWander[i] += (rnd.nextFloat() - 0.5f) * 0.6f
            fvx[i] = cos(fWander[i]) * 30f * d
            fvy[i] = 0f
            fTurn[i] = if (fvx[i] >= 0f) 1f else -1f
            fTail[i] = rnd.nextFloat() * AQ_TAU
            buildFish(i)
        }
        // Quelques bulles déjà en route
        for (k in 0 until 18) spawnBubble(rnd.nextFloat() * w, rnd.nextFloat() * h * 0.9f, (1.5f + rnd.nextFloat() * 4f) * d, 0f)
    }

    fun ensureSize(width: Float, height: Float) {
        w = width; h = height
        if (w <= 0f || h <= 0f) return
        prepare()
        if (!inited) init()
    }

    private fun spawnBubble(x: Float, y: Float, r: Float, vx: Float) {
        for (k in 0 until nB) {
            if (!bAlive[k]) {
                bAlive[k] = true
                bx[k] = x; by[k] = y; br[k] = r; bvx[k] = vx
                bs[k] = (32f + r / d * 9f + rnd.nextFloat() * 14f) * d
                bPh[k] = rnd.nextFloat() * AQ_TAU
                bAmp[k] = (2f + rnd.nextFloat() * 5f) * d
                return
            }
        }
    }

    fun onTap(x: Float, y: Float) {
        if (!inited) return
        tapX = x; tapY = y; tapAge = 0f
        for (k in 0 until 12) {
            val a = rnd.nextFloat() * AQ_TAU
            spawnBubble(
                x + cos(a) * 6f * d, y + sin(a) * 6f * d,
                (1.8f + rnd.nextFloat() * 5f) * d, cos(a) * (40f + rnd.nextFloat() * 70f) * d,
            )
        }
        if (y < sandTop(x) - 10f * d) {
            var spawned = 0
            for (k in 0 until nG) {
                if (spawned >= 7) break
                if (!gAlive[k]) {
                    gAlive[k] = true
                    gx[k] = x + (rnd.nextFloat() - 0.5f) * 36f * d
                    gy[k] = y + (rnd.nextFloat() - 0.5f) * 16f * d
                    gvx[k] = (rnd.nextFloat() - 0.5f) * 40f * d
                    gvy[k] = (16f + rnd.nextFloat() * 16f) * d
                    gAge[k] = 0f
                    gPh[k] = rnd.nextFloat() * AQ_TAU
                    spawned++
                }
            }
        }
    }

    fun step(dt: Float, px: Float, py: Float, down: Boolean, tiltX: Float) {
        if (!inited) return
        t += dt
        if (t > 3600f) t -= 3600f
        tilt = tiltX
        fingerX = px; fingerY = py; fingerDown = down
        fingerAmt += ((if (down) 1f else 0f) - fingerAmt) * min(1f, dt * 5f)
        tapAge += dt

        // --- Nourriture ---
        for (k in 0 until nG) {
            if (!gAlive[k]) continue
            gAge[k] += dt
            val floor = sandTop(gx[k]) + 2f * d
            if (gy[k] < floor) {
                gy[k] += gvy[k] * dt
                gx[k] += gvx[k] * dt + sin(gAge[k] * 3f + gPh[k]) * 9f * d * dt
                gvx[k] *= (1f - min(1f, dt * 2f))
                if (gy[k] > floor) gy[k] = floor
            }
            if (gAge[k] > 16f) gAlive[k] = false
        }

        // --- Poissons ---
        val fleeR = 140f * d
        for (i in 0 until nF) {
            val l = fLen[i]
            val sizeN = ((l / d) - 34f) / 28f
            val cruise = (34f + 26f * (1f - sizeN)) * d
            // Errance douce
            fWander[i] += (rnd.nextFloat() - 0.5f) * 5f * dt
            var a = fWander[i]
            val m = 30f * d
            val top = h * 0.10f
            val bot = h * 0.80f
            if ((fx[i] < m && cos(a) < 0f) || (fx[i] > w - m && cos(a) > 0f)) { a = AQ_PI - a; fWander[i] = a }
            if ((fy[i] < top && sin(a) < 0f) || (fy[i] > bot && sin(a) > 0f)) { a = -a; fWander[i] = a }
            var dx = cos(a) * cruise
            var dy = sin(a) * 0.45f * cruise
            var hunting = false

            // Nourriture : on converge vers le grain le plus proche
            var best = -1
            var bestD = Float.MAX_VALUE
            for (k in 0 until nG) {
                if (!gAlive[k]) continue
                val ex = gx[k] - fx[i]
                val ey = gy[k] - fy[i]
                val dd = ex * ex + ey * ey
                if (dd < bestD) { bestD = dd; best = k }
            }
            if (best >= 0) {
                val dist = sqrt(bestD)
                val mouthX = fx[i] + fTurn[i] * l * 0.45f
                if (abs(gx[best] - mouthX) < l * 0.3f && abs(gy[best] - fy[i]) < l * 0.25f || dist < l * 0.3f) {
                    gAlive[best] = false
                    fChomp[i] = 1f
                    spawnBubble(mouthX, fy[i] - l * 0.05f, 1.8f * d, 0f)
                    spawnBubble(mouthX, fy[i] - l * 0.12f, 1.2f * d, 0f)
                } else {
                    val sp = cruise * 2.3f
                    dx = (gx[best] - fx[i]) / dist * sp
                    dy = (gy[best] - fy[i]) / dist * sp
                    hunting = true
                }
            }

            // Fuite devant le doigt
            if (down) {
                val ex = fx[i] - px
                val ey = fy[i] - py
                val dist = sqrt(ex * ex + ey * ey)
                if (dist < fleeR) {
                    val k = 1f - dist / fleeR
                    val nx = if (dist > 1f) ex / dist else 1f
                    val ny = if (dist > 1f) ey / dist else 0f
                    val flee = (180f + 160f * k) * d
                    dx = dx * (1f - k) + nx * flee
                    dy = dy * (1f - k) + ny * flee
                    fPanic[i] = max(fPanic[i], k)
                }
            }

            // Séparation entre poissons
            for (j in 0 until nF) {
                if (j == i) continue
                val ex = fx[i] - fx[j]
                val ey = fy[i] - fy[j]
                val minD = (l + fLen[j]) * 0.5f
                val dd = ex * ex + ey * ey
                if (dd < minD * minD && dd > 0.01f) {
                    val dist = sqrt(dd)
                    val k = (1f - dist / minD) * cruise * 1.4f
                    dx += ex / dist * k
                    dy += ey / dist * k
                }
            }
            dx += tiltX * 24f * d

            // Pilotage (steering)
            val rate = 2.0f + fPanic[i] * 7f + (if (hunting) 1.5f else 0f)
            val f = min(1f, rate * dt)
            fvx[i] += (dx - fvx[i]) * f
            fvy[i] += (dy - fvy[i]) * f
            val sp = sqrt(fvx[i] * fvx[i] + fvy[i] * fvy[i])
            val maxSp = cruise * 2.6f + fPanic[i] * 300f * d
            if (sp > maxSp) { fvx[i] *= maxSp / sp; fvy[i] *= maxSp / sp }
            fx[i] += fvx[i] * dt
            fy[i] += fvy[i] * dt
            // Murs durs
            if (fx[i] < -l * 0.3f) { fx[i] = -l * 0.3f; fvx[i] = abs(fvx[i]) }
            if (fx[i] > w + l * 0.3f) { fx[i] = w + l * 0.3f; fvx[i] = -abs(fvx[i]) }
            val yMin = h * 0.05f
            val yMax = sandTop(fx[i]) - l * 0.3f
            if (fy[i] < yMin) { fy[i] = yMin; fvy[i] = abs(fvy[i]) }
            if (fy[i] > yMax) { fy[i] = yMax; fvy[i] = -abs(fvy[i]) }
            if (fPanic[i] > 0.25f || hunting) fWander[i] = atan2(fvy[i] / 0.45f, fvx[i])

            fPanic[i] = max(0f, fPanic[i] - dt * 0.9f)
            fChomp[i] = max(0f, fChomp[i] - dt * 3f)
            val spd = sqrt(fvx[i] * fvx[i] + fvy[i] * fvy[i])
            fTail[i] += dt * (5f + spd / l * 5f + fPanic[i] * 14f)
            if (fTail[i] > 1000f) fTail[i] -= AQ_TAU * 150f
            // Demi-tour progressif (aplatissement = rotation 3D)
            val target = if (fvx[i] > 6f * d) 1f else if (fvx[i] < -6f * d) -1f else fTurn[i].let { if (it >= 0f) 1f else -1f }
            fTurn[i] += (target - fTurn[i]) * min(1f, dt * (5f + fPanic[i] * 8f))
            val ang = atan2(fvy[i], abs(fvx[i]) + 1f) * 57.29578f
            fAng[i] += (ang.coerceIn(-40f, 40f) - fAng[i]) * min(1f, dt * 6f)
        }

        // --- Bulles ---
        emitAcc += dt * 3.5f
        while (emitAcc >= 1f) {
            emitAcc -= 1f
            val spot = rnd.nextInt(4)
            val x = when (spot) {
                0 -> w * 0.12f
                1 -> w * 0.55f
                2 -> w * 0.86f
                else -> rnd.nextFloat() * w
            } + (rnd.nextFloat() - 0.5f) * 8f * d
            spawnBubble(x, sandTop(x), (1.4f + rnd.nextFloat() * 3.6f) * d, 0f)
        }
        for (k in 0 until nB) {
            if (!bAlive[k]) continue
            by[k] -= bs[k] * dt
            bx[k] += (bvx[k] + tiltX * 22f * d) * dt
            bvx[k] *= (1f - min(1f, dt * 3f))
            bPh[k] += dt * (2.5f + 6f * d / max(br[k], 0.5f))
            if (by[k] < -br[k] * 2f) bAlive[k] = false
        }
    }

    // ---------------- Dessin ----------------

    fun DrawScope.drawAquarium() {
        if (w <= 0f || h <= 0f) return
        drawRect(bgBrush)
        drawRays()
        drawCaustics(top = 0f, bottom = h * 0.55f, rows = 7, alpha = 0.03f, amp = 14f * d)
        for (k in 0 until 3) drawPath(rockPaths[k], rockBrushes[k] ?: bgBrush)
        drawPath(sandPath, sandBrush)
        for (i in 0 until 70) {
            drawCircle(
                color = if (i % 3 == 0) Color(0x33FFF1C8) else Color(0x33201608),
                radius = sandDots[i * 3 + 2], center = Offset(sandDots[i * 3], sandDots[i * 3 + 1]),
            )
        }
        drawCaustics(top = h * 0.87f, bottom = h, rows = 5, alpha = 0.09f, amp = 6f * d)
        drawPath(starPath, Color(0xFFFF8A65), alpha = 0.85f)
        drawPath(starPath, Color(0xFF8A3A22), alpha = 0.6f, style = Stroke(1f * d))
        for (c in corals.indices) drawCoral(c)
        for (i in weedX.indices) drawWeed(i)
        drawFood()
        for (i in 0 until nF) drawFish(i)
        drawBubbles()
        if (tapAge < 0.8f) {
            val p = tapAge / 0.8f
            drawCircle(
                color = Color.White, radius = (8f + p * 46f) * d, center = Offset(tapX, tapY),
                alpha = (1f - p) * 0.35f, style = Stroke((2.5f * (1f - p) + 0.5f) * d),
            )
        }
        drawRect(vignette)
    }

    private fun DrawScope.drawRays() {
        for (k in 0 until 5) {
            val base = w * (0.08f + k * 0.21f) + sin(t * 0.23f + k * 1.7f) * w * 0.05f + tilt * w * 0.06f
            val tw = w * (0.05f + 0.025f * sin(k * 2.3f + 1f))
            val bw = tw * (3.2f + sin(t * 0.4f + k) * 0.6f)
            val skew = w * 0.16f + tilt * w * 0.12f + sin(t * 0.31f + k * 0.9f) * w * 0.03f
            val len = h * 0.78f
            rayPath.reset()
            rayPath.moveTo(base - tw / 2f, 0f)
            rayPath.lineTo(base + tw / 2f, 0f)
            rayPath.lineTo(base + skew + bw / 2f, len)
            rayPath.lineTo(base + skew - bw / 2f, len)
            rayPath.close()
            val a = 0.055f + 0.04f * sin(t * 0.55f + k * 2.1f)
            drawPath(rayPath, rayBrush, alpha = max(0f, a))
        }
    }

    /** Lignes lumineuses entrecroisées qui ondulent : effet de caustiques. */
    private fun DrawScope.drawCaustics(top: Float, bottom: Float, rows: Int, alpha: Float, amp: Float) {
        val segs = 28
        val stroke = Stroke(width = 1.4f * d, cap = StrokeCap.Round)
        for (set in 0 until 2) {
            val k1 = if (set == 0) 0.011f / d else 0.017f / d
            val k2 = if (set == 0) 0.023f / d else 0.007f / d
            val sgn = if (set == 0) 1f else -1f
            for (r in 0 until rows) {
                val y0 = top + (bottom - top) * (r + 0.5f) / rows
                wavePath.reset()
                for (s in 0..segs) {
                    val x = w * s / segs
                    val y = y0 + sin(x * k1 + t * 1.1f * sgn + r * 1.3f) * amp + sin(x * k2 - t * 0.7f + r * 2.0f + set) * amp * 0.6f
                    if (s == 0) wavePath.moveTo(x, y) else wavePath.lineTo(x, y)
                }
                drawPath(wavePath, Color.White, alpha = alpha * (0.6f + 0.4f * sin(t * 0.9f + r + set * 2f)), style = stroke)
            }
        }
    }

    private fun DrawScope.drawCoral(c: Int) {
        val segs = corals[c]
        val baseX = coralX[c] * w
        val baseY = sandTop(baseX) + 3f * d
        val col = coralColor[c]
        val sway = sin(t * 0.8f + c * 1.9f) * 4f
        var i = 0
        while (i < segs.size) {
            val x1 = segs[i]; val y1 = segs[i + 1]; val x2 = segs[i + 2]; val y2 = segs[i + 3]
            val wd = segs[i + 4]; val depth = segs[i + 5]
            val s1 = sway * (-y1) / 80f
            val s2 = sway * (-y2) / 80f
            val shade = lerp(col, Color(0xFFFFD0C0), depth / 6f)
            drawLine(
                shade, Offset(baseX + (x1 + s1) * d, baseY + y1 * d), Offset(baseX + (x2 + s2) * d, baseY + y2 * d),
                strokeWidth = wd * d, cap = StrokeCap.Round, alpha = 0.92f,
            )
            if (depth >= 4f) drawCircle(Color(0xFFFFE3D6), radius = 2.2f * d, center = Offset(baseX + (x2 + s2) * d, baseY + y2 * d), alpha = 0.85f)
            i += 6
        }
    }

    private fun DrawScope.drawWeed(i: Int) {
        val baseX = weedX[i] * w
        val baseY = sandTop(baseX) + 4f * d
        val height = weedH[i] * h
        val n = 12
        var px = baseX
        var py = baseY
        val c1 = Color(0xFF1F6B45)
        val c2 = Color(0xFF6BDB8F)
        // Le doigt écarte les algues
        var push = 0f
        if (fingerAmt > 0.01f) {
            val dx = baseX - fingerX
            val midY = baseY - height * 0.5f
            val dy = midY - fingerY
            val dist = sqrt(dx * dx + dy * dy)
            val r = 150f * d
            if (dist < r) push = (if (dx >= 0f) 1f else -1f) * (1f - dist / r) * 46f * d * fingerAmt
        }
        for (s in 1..n) {
            val f = s.toFloat() / n
            val x = baseX + sin(t * 1.1f + i * 0.9f - f * 2.4f) * f * 22f * d + (push + tilt * 18f * d) * f * f
            val y = baseY - height * f
            drawLine(
                lerp(c1, c2, f), Offset(px, py), Offset(x, y),
                strokeWidth = aqLerp(7f, 1.8f, f) * d, cap = StrokeCap.Round, alpha = 0.9f,
            )
            px = x; py = y
        }
    }

    private fun DrawScope.drawFood() {
        for (k in 0 until nG) {
            if (!gAlive[k]) continue
            val fade = if (gAge[k] > 13f) (16f - gAge[k]) / 3f else 1f
            val c = Offset(gx[k], gy[k])
            drawCircle(Color(0xFF7A4A1A), radius = 2.8f * d, center = c, alpha = 0.9f * fade)
            drawCircle(Color(0xFFE9B56A), radius = 2.0f * d, center = c, alpha = fade)
        }
    }

    private fun DrawScope.drawBubbles() {
        for (k in 0 until nB) {
            if (!bAlive[k]) continue
            val r = br[k]
            val c = Offset(bx[k] + sin(bPh[k]) * bAmp[k], by[k])
            drawCircle(Color.White, radius = r, center = c, alpha = 0.07f)
            drawCircle(Color.White, radius = r, center = c, alpha = 0.5f, style = Stroke(max(1f, 0.9f * d)))
            drawCircle(Color.White, radius = r * 0.28f, center = Offset(c.x - r * 0.38f, c.y - r * 0.38f), alpha = 0.75f)
        }
    }

    private fun DrawScope.drawFish(i: Int) {
        val l = fLen[i]
        val sp = AQ_SPECIES[fSpecies[i]]
        val turn = fTurn[i]
        val sx = if (abs(turn) < 0.12f) (if (turn >= 0f) 0.12f else -0.12f) else turn
        val chomp = 1f + fChomp[i] * 0.12f
        val swing = sin(fTail[i]) * (0.38f + fPanic[i] * 0.2f)
        val brush = fBrush[i] ?: return
        withTransform({
            translate(fx[i], fy[i])
            scale(sx * chomp, chomp, Offset.Zero)
            rotate(fAng[i], Offset.Zero)
        }) {
            // Queue qui bat
            val bxT = -0.29f * l
            val cs = cos(swing)
            val sn = sin(swing)
            fun tx(x: Float, y: Float) = bxT + x * cs - y * sn
            fun ty(x: Float, y: Float) = x * sn + y * cs
            tailPath.reset()
            tailPath.moveTo(bxT, 0f)
            tailPath.lineTo(tx(-0.28f * l, -0.22f * l), ty(-0.28f * l, -0.22f * l))
            tailPath.lineTo(tx(-0.18f * l, 0f), ty(-0.18f * l, 0f))
            tailPath.lineTo(tx(-0.28f * l, 0.22f * l), ty(-0.28f * l, 0.22f * l))
            tailPath.close()
            drawPath(tailPath, sp.fin, alpha = 0.92f)
            drawPath(fDorsal[i], sp.fin, alpha = 0.85f)
            drawPath(fVentral[i], sp.fin, alpha = 0.8f)
            // Corps
            drawPath(fBody[i], brush)
            if (sp.stripes) {
                clipPath(fBody[i]) {
                    drawRect(Color(0xFF2A1205), topLeft = Offset(0.155f * l, -0.4f * l), size = Size(0.13f * l, 0.8f * l), alpha = 0.55f)
                    drawRect(Color.White, topLeft = Offset(0.17f * l, -0.4f * l), size = Size(0.1f * l, 0.8f * l), alpha = 0.95f)
                    drawRect(Color(0xFF2A1205), topLeft = Offset(-0.125f * l, -0.4f * l), size = Size(0.11f * l, 0.8f * l), alpha = 0.55f)
                    drawRect(Color.White, topLeft = Offset(-0.11f * l, -0.4f * l), size = Size(0.08f * l, 0.8f * l), alpha = 0.95f)
                }
            }
            // Reflet sur le dos
            drawOval(Color.White, topLeft = Offset(-0.05f * l, -0.2f * l), size = Size(0.4f * l, 0.07f * l), alpha = 0.18f)
            // Nageoire pectorale qui bat
            val flap = sin(fTail[i] * 1.3f + 1f)
            finPath.reset()
            finPath.moveTo(0.16f * l, 0.03f * l)
            finPath.lineTo(0.09f * l, 0.11f * l)
            finPath.lineTo(-0.02f * l, (0.13f + 0.05f * flap) * l)
            finPath.close()
            drawPath(finPath, sp.fin, alpha = 0.75f)
            // Œil
            val eye = Offset(0.31f * l, -0.06f * l)
            drawCircle(Color.White, radius = 0.075f * l, center = eye)
            drawCircle(Color(0xFF0B0B14), radius = 0.046f * l, center = Offset(eye.x + 0.012f * l, eye.y))
            drawCircle(Color.White, radius = 0.016f * l, center = Offset(eye.x + 0.002f * l, eye.y - 0.018f * l))
        }
    }
}

/** Décor plein écran du thème Aquarium : récif, rayons de lumière, poissons vivants, nourriture au tap. */
@Composable
fun AquariumDecor() {
    val d = LocalDensity.current.density
    val touch = LocalTouch.current
    val tilt = LocalTilt.current
    val sim = remember(d) { AquaSim(d) }
    val frame = remember { mutableLongStateOf(0L) }
    LaunchedEffect(sim) {
        sim.lastTapId = touch.taps.lastOrNull()?.id ?: 0L
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                val dt = if (last == 0L) 0.016f else ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f)
                last = now
                val taps = touch.taps
                for (k in taps.indices) {
                    val tp = taps[k]
                    if (tp.id > sim.lastTapId) {
                        sim.lastTapId = tp.id
                        sim.onTap(tp.pos.x, tp.pos.y)
                    }
                }
                val p = touch.pos
                sim.step(dt, p?.x ?: 0f, p?.y ?: 0f, touch.down && p != null, tilt.x)
                frame.longValue = now
            }
        }
    }
    Canvas(Modifier.fillMaxSize()) {
        frame.longValue // lu ici : redessin à chaque frame sans recomposition
        sim.ensureSize(size.width, size.height)
        with(sim) { drawAquarium() }
    }
}

// ---------------------------------------------------------------------
// Cartes : verre d'eau (caustiques légères + onde au tap)
// ---------------------------------------------------------------------

private class AquaCardFx(var seen: Long) {
    var bounds: Rect? = null
    var rx = 0f
    var ry = 0f
    var rt = 0L
    val wave = Path()
    val clip = Path()
    var clipSize = Size.Zero
    var sheen: Brush? = null

    fun prepare(s: Size, radius: Float) {
        if (s == clipSize && sheen != null) return
        clipSize = s
        clip.reset()
        clip.addRoundRect(RoundRect(Rect(Offset.Zero, s), CornerRadius(radius, radius)))
        sheen = Brush.linearGradient(
            0f to Color.Transparent, 0.45f to Color.Transparent, 0.5f to Color.White.copy(alpha = 0.07f),
            0.55f to Color.Transparent, 1f to Color.Transparent,
            start = Offset(0f, 0f), end = Offset(s.width * 0.6f, s.height * 1.4f),
        )
    }
}

/** Effet appliqué à chaque carte du thème Aquarium. */
@Composable
fun aquariumCardModifier(): Modifier {
    val touch = LocalTouch.current
    val d = LocalDensity.current.density
    val fx = remember { AquaCardFx(touch.taps.lastOrNull()?.id ?: 0L) }
    val tr = rememberInfiniteTransition(label = "aquaCard")
    val ph = tr.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(16000, easing = LinearEasing)),
        label = "aquaCardPh",
    )
    return Modifier
        .onGloballyPositioned { fx.bounds = it.boundsInRoot() }
        .drawWithContent {
            drawContent()
            val p = ph.value
            val a = p * AQ_TAU
            fx.prepare(size, 26f * d)
            // Nouveau tap dans la carte ?
            val last = touch.taps.lastOrNull()
            if (last != null && last.id != fx.seen) {
                fx.seen = last.id
                val b = fx.bounds
                if (b != null && b.contains(last.pos)) {
                    fx.rx = last.pos.x - b.left
                    fx.ry = last.pos.y - b.top
                    fx.rt = last.time
                }
            }
            clipPath(fx.clip) {
                // Reflets de caustiques qui dérivent
                val segs = 20
                for (r in 0 until 3) {
                    val y0 = size.height * (0.2f + r * 0.32f) + sin(a + r * 2f) * size.height * 0.08f
                    fx.wave.reset()
                    for (s in 0..segs) {
                        val x = size.width * s / segs
                        val y = y0 + sin(x / (38f * d) + a * 2f + r * 1.7f) * 5f * d + sin(x / (17f * d) - a * 3f + r) * 2.5f * d
                        if (s == 0) fx.wave.moveTo(x, y) else fx.wave.lineTo(x, y)
                    }
                    drawPath(fx.wave, Color.White, alpha = 0.045f + 0.025f * sin(a * 4f + r * 2.2f), style = Stroke(1.6f * d, cap = StrokeCap.Round))
                }
                // Reflet qui passe en diagonale
                val sheen = fx.sheen
                if (sheen != null) {
                    val dx = (p * 2.4f - 1.2f) * size.width
                    translate(left = dx) { drawRect(sheen, topLeft = Offset(-size.width, 0f), size = Size(size.width * 3f, size.height)) }
                }
                // Onde au tap
                if (fx.rt > 0L) {
                    val age = (SystemClock.uptimeMillis() - fx.rt) / 1000f
                    if (age in 0f..1.4f) {
                        val life = 1f - age / 1.4f
                        val c = Offset(fx.rx, fx.ry)
                        drawCircle(AQ_AQUA, radius = age * 300f * d, center = c, alpha = 0.08f * life)
                        for (k in 0 until 3) {
                            val rad = (age - k * 0.12f) * 320f * d
                            if (rad <= 0f) continue
                            drawCircle(
                                Color.White, radius = rad, center = c,
                                alpha = 0.38f * life * life * (1f - k * 0.28f),
                                style = Stroke((2.2f * life + 0.6f) * d),
                            )
                        }
                    }
                }
            }
        }
}

// ---------------------------------------------------------------------
// En-tête : la moyenne dans une grosse bulle qui respire
// ---------------------------------------------------------------------

private class AquaHeaderFx {
    var bounds: Rect? = null
    var seen = 0L
    var jig = 0f
    val bubble = Path()
    var cachedSize = Size.Zero
    var cachedTint = Color.Unspecified
    var glow: Brush? = null
    var fill: Brush? = null
    var rim: Brush? = null
    val bx = FloatArray(16)
    val bOff = FloatArray(16)
    val bSpd = FloatArray(16)
    val bRad = FloatArray(16)

    init {
        val r = Random(77)
        for (i in 0 until 16) {
            bx[i] = r.nextFloat()
            bOff[i] = r.nextFloat()
            bSpd[i] = 0.08f + r.nextFloat() * 0.12f
            bRad[i] = 1.5f + r.nextFloat() * 4f
        }
    }
}

/** Décor derrière l'en-tête de l'accueil (thème Aquarium). */
@Composable
fun AquariumHeaderBackdrop(r: Releve, modifier: Modifier) {
    val d = LocalDensity.current.density
    val touch = LocalTouch.current
    val fx = remember { AquaHeaderFx() }
    val time = remember { mutableFloatStateOf(0f) }
    val tint = noteColor(r.moyenne?.numeric).takeIf { r.moyenne?.numeric != null } ?: AQ_AQUA
    LaunchedEffect(fx) {
        fx.seen = touch.taps.lastOrNull()?.id ?: 0L
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                val dt = if (last == 0L) 0.016f else ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f)
                last = now
                val tp = touch.taps.lastOrNull()
                if (tp != null && tp.id != fx.seen) {
                    fx.seen = tp.id
                    val b = fx.bounds
                    if (b != null && b.contains(tp.pos)) fx.jig = 1f
                }
                fx.jig = max(0f, fx.jig - dt * 0.8f)
                var t = time.floatValue + dt
                if (t > 3600f) t -= 3600f
                time.floatValue = t
            }
        }
    }
    Canvas(modifier.onGloballyPositioned { fx.bounds = it.boundsInRoot() }) {
        val t = time.floatValue
        val w = size.width
        val h = size.height
        val cx = min(6f * d + 82f * d, w * 0.3f)
        val cy = h * 0.40f
        val rad = min(88f * d, h * 0.36f)
        if (size != fx.cachedSize || tint != fx.cachedTint || fx.fill == null) {
            fx.cachedSize = size
            fx.cachedTint = tint
            val c = Offset(cx, cy)
            fx.glow = Brush.radialGradient(listOf(tint.copy(alpha = 0.16f), AQ_AQUA.copy(alpha = 0.05f), Color.Transparent), center = c, radius = rad * 1.6f)
            fx.fill = Brush.radialGradient(
                0f to Color.Transparent, 0.68f to AQ_AQUA.copy(alpha = 0.025f), 0.9f to AQ_AQUA.copy(alpha = 0.11f),
                1f to Color.White.copy(alpha = 0.2f),
                center = c, radius = rad * 1.08f,
            )
            fx.rim = Brush.sweepGradient(
                listOf(AQ_AQUA, Color(0xFFFF8FD8), Color(0xFFFFE08A), AQ_AQUA, Color(0xFFB4F0FF), AQ_AQUA),
                center = c,
            )
        }
        // Halo teinté par la moyenne
        fx.glow?.let { drawCircle(it, radius = rad * 1.6f, center = Offset(cx, cy)) }

        // Petites bulles qui remontent autour
        for (i in 0 until 16) {
            val spanL = max(0f, cx - rad * 1.5f)
            val spanR = min(w, cx + rad * 2.4f)
            val x0 = if (i < 11) aqLerp(spanL, spanR, fx.bx[i]) else fx.bx[i] * w
            val prog = ((fx.bOff[i] + t * fx.bSpd[i]) % 1f)
            val y = h + 10f * d - prog * (h + 20f * d)
            val x = x0 + sin(t * 2.2f + i * 1.3f) * 5f * d
            val rr = fx.bRad[i] * d
            val fade = min(1f, min(prog * 5f, (1f - prog) * 5f))
            drawCircle(Color.White, radius = rr, center = Offset(x, y), alpha = 0.06f * fade)
            drawCircle(Color.White, radius = rr, center = Offset(x, y), alpha = 0.45f * fade, style = Stroke(max(1f, 0.9f * d)))
            drawCircle(Color.White, radius = rr * 0.3f, center = Offset(x - rr * 0.35f, y - rr * 0.35f), alpha = 0.7f * fade)
        }

        // Grosse bulle déformée qui respire
        val breathe = 1f + 0.035f * sin(t * 1.3f)
        val jig = fx.jig * fx.jig
        val n = 72
        fx.bubble.reset()
        for (k in 0..n) {
            val th = AQ_TAU * (k % n) / n
            val def = 1f + 0.022f * sin(3f * th + 1.1f * t) + 0.015f * sin(5f * th - 1.7f * t + 1f) +
                0.010f * sin(2f * th + 0.6f * t) + jig * 0.07f * sin(6f * th - 12f * t) * exp(-0.5f * (1f - fx.jig))
            val rr = rad * breathe * def
            val x = cx + cos(th) * rr
            val y = cy + sin(th) * rr * (1f - 0.02f * sin(t * 1.3f))
            if (k == 0) fx.bubble.moveTo(x, y) else fx.bubble.lineTo(x, y)
        }
        fx.bubble.close()
        fx.fill?.let { drawPath(fx.bubble, it) }
        fx.rim?.let { drawPath(fx.bubble, it, alpha = 0.55f, style = Stroke(2.2f * d)) }
        withTransform({ scale(0.95f, 0.95f, Offset(cx, cy)) }) {
            drawPath(fx.bubble, Color.White, alpha = 0.12f, style = Stroke(1f * d))
        }
        // Reflets spéculaires
        val rb = rad * breathe
        drawArc(
            Color.White, startAngle = 198f, sweepAngle = 52f, useCenter = false,
            topLeft = Offset(cx - rb * 0.8f, cy - rb * 0.8f), size = Size(rb * 1.6f, rb * 1.6f),
            alpha = 0.5f, style = Stroke(rb * 0.06f, cap = StrokeCap.Round),
        )
        rotate(-35f, Offset(cx - rb * 0.5f, cy - rb * 0.58f)) {
            drawOval(Color.White, topLeft = Offset(cx - rb * 0.6f, cy - rb * 0.63f), size = Size(rb * 0.2f, rb * 0.1f), alpha = 0.5f)
        }
        drawArc(
            Color.White, startAngle = 15f, sweepAngle = 55f, useCenter = false,
            topLeft = Offset(cx - rb * 0.86f, cy - rb * 0.86f), size = Size(rb * 1.72f, rb * 1.72f),
            alpha = 0.16f, style = Stroke(rb * 0.04f, cap = StrokeCap.Round),
        )
    }
}

// ---------------------------------------------------------------------
// Remplissage du gros chiffre : aqua → blanc → corail qui ondule
// ---------------------------------------------------------------------

@Composable
fun aquariumMoyenneBrush(): Brush {
    val d = LocalDensity.current.density
    val tr = rememberInfiniteTransition(label = "aquaMoy")
    val ph = tr.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(6000, easing = LinearEasing)),
        label = "aquaMoyPh",
    )
    // ~20 mises à jour par seconde : évite de recomposer l'en-tête à chaque frame.
    val step by remember { derivedStateOf { (ph.value * 120f).toInt() % 120 } }
    return remember(step, d) {
        val f = step / 120f
        val len = 120f * d
        val sx = f * 2f * len
        val wob = sin(f * AQ_TAU) * len * 0.35f
        Brush.linearGradient(
            listOf(AQ_AQUA, AQ_WHITE, AQ_CORAL, AQ_WHITE, AQ_AQUA),
            start = Offset(sx - len, -wob),
            end = Offset(sx + len, len * 0.5f + wob),
            tileMode = TileMode.Mirror,
        )
    }
}
