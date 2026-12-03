package fr.scodocprime.app.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import fr.scodocprime.app.data.Releve
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// =====================================================================
// Thème SECRET « Divin » : lumière céleste, nuages, plumes, auréole.
// Fond clair crème (#FFFDF5) : tout ce qui est doré reste assez foncé pour se voir.
// =====================================================================

private const val DV_TAU = 6.2831855f
private const val DV_RING_LIFE = 1.2f

private val DvGold = Color(0xFFC9A227)
private val DvGoldDeep = Color(0xFF8A6A10)
private val DvGoldMid = Color(0xFFA8821A)
private val DvGoldLight = Color(0xFFE8C766)
private val DvCream = Color(0xFFFFF6D5)
private val DvRay = Color(0xFFFFD970)
private val DvDust = Color(0xFFCFA21E)

private fun dvFrac(v: Float): Float = v - floor(v)

// ---------------------------------------------------------------------
// Décor plein écran : god rays, nuages, poussière d'or, colonne de lumière, bénédictions
// ---------------------------------------------------------------------

private class DvSky {
    val rnd = Random(7)

    val rayN = 7
    val rayX = FloatArray(rayN) { (it + 0.5f) / rayN + (rnd.nextFloat() - 0.5f) * 0.1f }
    val rayW = FloatArray(rayN) { 0.05f + rnd.nextFloat() * 0.09f }
    val rayPh = FloatArray(rayN) { rnd.nextFloat() * DV_TAU }
    val raySp = FloatArray(rayN) { 0.12f + rnd.nextFloat() * 0.22f }

    val dustN = 56
    val dustX = FloatArray(dustN) { rnd.nextFloat() }
    val dustY = FloatArray(dustN) { rnd.nextFloat() }
    val dustS = FloatArray(dustN) { rnd.nextFloat() }
    val dustPh = FloatArray(dustN) { rnd.nextFloat() * DV_TAU }
    val dustV = FloatArray(dustN) { 0.006f + rnd.nextFloat() * 0.018f }

    val cloudN = 14
    val cloudX = FloatArray(cloudN) { it / cloudN.toFloat() + rnd.nextFloat() * 0.05f }
    val cloudY = FloatArray(cloudN) { rnd.nextFloat() }
    val cloudR = FloatArray(cloudN) { 34f + rnd.nextFloat() * 36f } // dp
    val cloudV = FloatArray(cloudN) { 0.003f + rnd.nextFloat() * 0.005f }
    val cloudPh = FloatArray(cloudN) { rnd.nextFloat() * DV_TAU }

    var t = 0f

    // Colonne de lumière sur le doigt
    var beam = 0f
    var beamX = 0f
    var beamY = 0f

    // Bénédictions (taps)
    val ringN = 6
    val ringX = FloatArray(ringN)
    val ringY = FloatArray(ringN)
    val ringAge = FloatArray(ringN) { 99f }
    var ringNext = 0

    val sparkN = 64
    val sparkX = FloatArray(sparkN)
    val sparkY = FloatArray(sparkN)
    val sparkVx = FloatArray(sparkN)
    val sparkVy = FloatArray(sparkN)
    val sparkAge = FloatArray(sparkN) { 99f }
    val sparkLife = FloatArray(sparkN) { 1f }
    var sparkNext = 0

    var lastTap = 0L
    val path = Path()

    fun bless(x: Float, y: Float, d: Float) {
        val k = ringNext
        ringNext = (ringNext + 1) % ringN
        ringX[k] = x
        ringY[k] = y
        ringAge[k] = 0f
        repeat(11) {
            val s = sparkNext
            sparkNext = (sparkNext + 1) % sparkN
            sparkX[s] = x + (rnd.nextFloat() - 0.5f) * 20f * d
            sparkY[s] = y + (rnd.nextFloat() - 0.5f) * 12f * d
            sparkVx[s] = (rnd.nextFloat() - 0.5f) * 70f * d
            sparkVy[s] = -(40f + rnd.nextFloat() * 90f) * d
            sparkAge[s] = 0f
            sparkLife[s] = 0.9f + rnd.nextFloat() * 0.8f
        }
    }

    fun step(dt: Float, d: Float) {
        for (k in 0 until ringN) if (ringAge[k] < DV_RING_LIFE) ringAge[k] += dt
        val damp = max(0f, 1f - 1.5f * dt)
        for (s in 0 until sparkN) {
            if (sparkAge[s] >= sparkLife[s]) continue
            sparkAge[s] += dt
            sparkX[s] += sparkVx[s] * dt
            sparkY[s] += sparkVy[s] * dt
            sparkVx[s] *= damp
            sparkVy[s] -= 18f * d * dt // les étincelles montent au ciel
        }
    }
}

@Composable
fun DivineDecor() {
    val touch = LocalTouch.current
    val dens = LocalDensity.current.density
    val sim = remember { DvSky().also { s -> s.lastTap = touch.taps.lastOrNull()?.id ?: 0L } }
    val tick = remember { mutableLongStateOf(0L) }

    LaunchedEffect(sim) {
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                val dt = if (last == 0L) 0f else ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f)
                last = now
                sim.t += dt
                for (tp in touch.taps) {
                    if (tp.id > sim.lastTap) {
                        sim.lastTap = tp.id
                        sim.bless(tp.pos.x, tp.pos.y, dens)
                    }
                }
                val p = touch.pos
                val on = touch.down && p != null
                if (on && p != null) {
                    if (sim.beam < 0.02f) {
                        sim.beamX = p.x
                        sim.beamY = p.y
                    } else {
                        val f = min(1f, dt * 14f)
                        sim.beamX += (p.x - sim.beamX) * f
                        sim.beamY += (p.y - sim.beamY) * f
                    }
                }
                val target = if (on) 1f else 0f
                sim.beam += (target - sim.beam) * min(1f, dt * (if (on) 6f else 3f))
                sim.step(dt, dens)
                tick.longValue = now
            }
        }
    }

    Spacer(
        Modifier.fillMaxSize().drawWithCache {
            val w = size.width
            val h = size.height
            val d = density
            val topGlow = Brush.verticalGradient(
                0f to Color(0x80FFF1C2), 0.35f to Color(0x00FFF1C2),
                startY = 0f, endY = h,
            )
            val rayBrush = Brush.verticalGradient(
                0f to DvRay, 0.45f to Color(0x99FFE08A), 0.9f to Color(0x00FFE08A),
                startY = 0f, endY = h,
            )
            val cloudBase = Brush.verticalGradient(
                0f to Color(0x00FFFFFF), 1f to Color(0xE6FFFFFF),
                startY = h * 0.88f, endY = h,
            )
            val cloudShadow = Color(0xFFEADBB4)
            val maxR = 70f * d
            onDrawBehind {
                val t = sim.t
                tick.longValue // lu pour redessiner à chaque frame
                val path = sim.path

                // 1. Ciel : lueur du haut
                drawRect(topGlow)
                val srcX = w * 0.5f + sin(t * 0.05f) * w * 0.12f
                drawCircle(
                    Brush.radialGradient(
                        0f to Color(0x99FFF3C0), 1f to Color(0x00FFF3C0),
                        center = Offset(srcX, 0f), radius = w * 0.75f,
                    ),
                    radius = w * 0.75f, center = Offset(srcX, 0f),
                )

                // 2. Rayons divins qui ondulent
                for (i in 0 until sim.rayN) {
                    val sp = sim.raySp[i]
                    val ph = sim.rayPh[i]
                    val sway = sin(t * sp + ph)
                    val bx = w * (sim.rayX[i] * 1.5f - 0.25f) + sway * w * 0.05f
                    val hw = w * sim.rayW[i] * (1f + 0.25f * sin(t * sp * 1.3f + ph * 2f))
                    val tx = srcX + (bx - srcX) * 0.2f
                    val thw = hw * 0.18f
                    val a = 0.10f + 0.13f * (0.5f + 0.5f * sin(t * sp * 2.1f + ph * 3f))
                    path.reset()
                    path.moveTo(tx - thw, -h * 0.02f)
                    path.lineTo(tx + thw, -h * 0.02f)
                    path.lineTo(bx + hw, h * 0.95f)
                    path.lineTo(bx - hw, h * 0.95f)
                    path.close()
                    drawPath(path, rayBrush, alpha = a)
                }

                // 3. Poussière d'or qui monte en scintillant
                for (i in 0 until sim.dustN) {
                    val s = sim.dustS[i]
                    val ph = sim.dustPh[i]
                    val x = dvFrac(sim.dustX[i] + sin(t * 0.3f + ph) * 0.02f) * w
                    val y = dvFrac(sim.dustY[i] - t * sim.dustV[i]) * h
                    var tw = 0.5f + 0.5f * sin(t * (1.4f + s * 2.2f) + ph)
                    if (sim.beam > 0.01f && abs(x - sim.beamX) < 70f * d && y < sim.beamY) tw = min(1f, tw + sim.beam * 0.6f)
                    val r = (0.8f + s * 1.7f) * d
                    drawCircle(DvRay, r * 3.2f, Offset(x, y), alpha = 0.22f * tw)
                    drawCircle(DvDust, r, Offset(x, y), alpha = 0.25f + 0.6f * tw)
                }

                // 4. Nuages doux en bas
                for (pass in 0..1) {
                    for (i in 0 until sim.cloudN) {
                        val r = sim.cloudR[i] * d
                        val x = dvFrac(sim.cloudX[i] + t * sim.cloudV[i]) * (w + 2f * maxR) - maxR
                        val y = h * (0.87f + sim.cloudY[i] * 0.1f) + sin(t * 0.4f + sim.cloudPh[i]) * 3f * d
                        if (pass == 0) {
                            drawCircle(cloudShadow, r, Offset(x + 2f * d, y + 6f * d), alpha = 0.55f)
                        } else {
                            drawCircle(Color.White, r, Offset(x, y), alpha = 0.95f)
                        }
                    }
                }
                drawRect(cloudBase, topLeft = Offset(0f, h * 0.88f), size = Size(w, h * 0.12f))

                // 5. Colonne de lumière qui descend sur le doigt
                val beam = sim.beam
                if (beam > 0.01f) {
                    val bx = sim.beamX
                    val by = max(sim.beamY, 40f * d)
                    path.reset()
                    path.moveTo(bx - 12f * d, 0f)
                    path.lineTo(bx + 12f * d, 0f)
                    path.lineTo(bx + 44f * d, by)
                    path.lineTo(bx - 44f * d, by)
                    path.close()
                    drawPath(
                        path,
                        Brush.verticalGradient(0f to Color(0x33FFE08A), 1f to Color(0xCCFFD45C), startY = 0f, endY = by),
                        alpha = beam,
                    )
                    path.reset()
                    path.moveTo(bx - 3f * d, 0f)
                    path.lineTo(bx + 3f * d, 0f)
                    path.lineTo(bx + 13f * d, by)
                    path.lineTo(bx - 13f * d, by)
                    path.close()
                    drawPath(
                        path,
                        Brush.verticalGradient(0f to Color(0x44FFF3C4), 1f to Color(0xEEFFE9A8), startY = 0f, endY = by),
                        alpha = beam,
                    )
                    val gr = 80f * d
                    drawCircle(
                        Brush.radialGradient(
                            0f to Color(0xDDFFF3C4), 0.45f to Color(0x66FFD45C), 1f to Color(0x00FFD45C),
                            center = Offset(bx, by), radius = gr,
                        ),
                        radius = gr, center = Offset(bx, by), alpha = beam,
                    )
                    for (k in 0 until 8) {
                        val f = dvFrac(k / 8f + t * 0.45f)
                        val my = f * by
                        val mx = bx + sin(t * 2f + k * 1.7f) * (4f + 26f * f) * d
                        drawCircle(DvDust, (1.2f + f * 1.2f) * d, Offset(mx, my), alpha = beam * (0.3f + 0.6f * f))
                    }
                }

                // 6. Bénédictions : anneau de lumière + éclat en croix
                for (k in 0 until sim.ringN) {
                    val a = sim.ringAge[k]
                    if (a >= DV_RING_LIFE) continue
                    val q = a / DV_RING_LIFE
                    val inv = 1f - q
                    val e = 1f - inv * inv * inv
                    val c = Offset(sim.ringX[k], sim.ringY[k])
                    if (q < 0.35f) {
                        val fr = 60f * d * (0.6f + 0.6f * q)
                        drawCircle(
                            Brush.radialGradient(0f to Color(0xFFFFF3C4), 1f to Color(0x00FFE08A), center = c, radius = fr),
                            radius = fr, center = c, alpha = (1f - q / 0.35f) * 0.9f,
                        )
                    }
                    drawCircle(
                        DvGold, (14f + 110f * e) * d, c, alpha = inv * 0.85f,
                        style = Stroke((1f + 5f * inv) * d),
                    )
                    val q2 = ((a - 0.15f) / (DV_RING_LIFE - 0.15f)).coerceIn(0f, 1f)
                    if (a > 0.15f) {
                        val i2 = 1f - q2
                        val e2 = 1f - i2 * i2 * i2
                        drawCircle(
                            DvGoldLight, (8f + 70f * e2) * d, c, alpha = i2 * 0.9f,
                            style = Stroke((0.6f + 2f * i2) * d),
                        )
                    }
                    if (q < 0.5f) {
                        val g = (1f - q / 0.5f) * 22f * d
                        val ga = 1f - q / 0.5f
                        drawLine(DvGold, Offset(c.x - g, c.y), Offset(c.x + g, c.y), strokeWidth = 1.6f * d, cap = StrokeCap.Round, alpha = ga)
                        drawLine(DvGold, Offset(c.x, c.y - g * 1.4f), Offset(c.x, c.y + g * 1.4f), strokeWidth = 1.6f * d, cap = StrokeCap.Round, alpha = ga)
                    }
                }

                // 7. Étincelles qui montent
                for (s in 0 until sim.sparkN) {
                    val age = sim.sparkAge[s]
                    val life = sim.sparkLife[s]
                    if (age >= life) continue
                    val al = 1f - age / life
                    val p = Offset(sim.sparkX[s], sim.sparkY[s])
                    val l = (1.5f + 3f * al) * d
                    drawCircle(DvRay, 4f * d, p, alpha = 0.35f * al)
                    drawLine(DvGold, Offset(p.x - l, p.y), Offset(p.x + l, p.y), strokeWidth = 1.1f * d, cap = StrokeCap.Round, alpha = al)
                    drawLine(DvGold, Offset(p.x, p.y - l), Offset(p.x, p.y + l), strokeWidth = 1.1f * d, cap = StrokeCap.Round, alpha = al)
                }
            }
        },
    )
}

// ---------------------------------------------------------------------
// Cartes : liseré doré, halo doux qui respire, éclat qui passe de temps en temps
// ---------------------------------------------------------------------

@Composable
fun divineCardModifier(): Modifier {
    val shape = MaterialTheme.shapes.medium
    val off = remember { Random.nextFloat() }
    val tr = rememberInfiniteTransition(label = "dvCard")
    val p = tr.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(8000, easing = LinearEasing)),
        label = "dvCardP",
    )
    return Modifier.drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val path = Path().apply { addOutline(outline) }
        val d = density
        val g1 = Stroke(12f * d)
        val g2 = Stroke(6f * d)
        val g3 = Stroke(2.5f * d)
        val edge = Stroke(1.6f * d)
        val sw = max(size.width * 0.4f, 80f * d)
        onDrawWithContent {
            val q = dvFrac(p.value + off)
            val breath = 0.75f + 0.25f * sin(q * DV_TAU * 2f)
            // Halo doré sous la carte
            drawPath(path, DvRay, alpha = 0.08f * breath, style = g1)
            drawPath(path, DvRay, alpha = 0.14f * breath, style = g2)
            drawPath(path, DvGoldLight, alpha = 0.40f * breath, style = g3)
            drawContent()
            // Éclat qui balaie la carte (~1,8 s toutes les 8 s)
            if (q < 0.22f) {
                val k = q / 0.22f
                val cx = -sw + (size.width + 2f * sw) * k
                val start = Offset(cx - sw * 0.5f, 0f)
                val end = Offset(cx + sw * 0.5f, size.height * 0.35f)
                val band = Brush.linearGradient(
                    0f to Color.Transparent, 0.5f to Color(0x4DFFDF7A), 1f to Color.Transparent,
                    start = start, end = end,
                )
                clipPath(path) { drawRect(band) }
                val edgeBrush = Brush.linearGradient(
                    0f to Color.Transparent, 0.5f to Color(0xFFFFF3C4), 1f to Color.Transparent,
                    start = start, end = end,
                )
                drawPath(path, edgeBrush, style = edge)
            }
        }
    }
}

// ---------------------------------------------------------------------
// En-tête : lévitation, gloire baroque, auréole
// ---------------------------------------------------------------------

@Composable
fun divineHeaderModifier(): Modifier {
    val tr = rememberInfiniteTransition(label = "dvLev")
    val p = tr.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(5200, easing = LinearEasing)),
        label = "dvLevP",
    )
    return Modifier.graphicsLayer {
        translationY = sin(p.value * DV_TAU) * 4.dp.toPx()
    }
}

@Composable
fun DivineHeaderBackdrop(r: Releve, modifier: Modifier) {
    val m = r.moyenne?.numeric
    val power = if (m == null) 0.6f else 0.55f + 0.45f * (m / 20.0).toFloat().coerceIn(0f, 1f)
    val tr = rememberInfiniteTransition(label = "dvHead")
    val p = tr.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(60000, easing = LinearEasing)),
        label = "dvHeadP",
    )
    Spacer(
        modifier.drawWithCache {
            val d = density
            // Centre approximatif du gros chiffre (à gauche, ~40 % de la hauteur)
            val cx = 84f * d
            val cy = min(116f * d, size.height * 0.42f)
            val rays = 24
            val rIn = 34f * d
            val rLong = 150f * d * power
            val rShort = 95f * d * power
            val longPath = Path()
            val shortPath = Path()
            for (i in 0 until rays) {
                val a = i * DV_TAU / rays
                val isLong = i % 2 == 0
                val rr = if (isLong) rLong else rShort
                val half = if (isLong) 0.065f else 0.045f
                val target = if (isLong) longPath else shortPath
                target.moveTo(cos(a - half * 0.35f) * rIn, sin(a - half * 0.35f) * rIn)
                target.lineTo(cos(a - half) * rr, sin(a - half) * rr)
                target.lineTo(cos(a + half) * rr, sin(a + half) * rr)
                target.lineTo(cos(a + half * 0.35f) * rIn, sin(a + half * 0.35f) * rIn)
                target.close()
            }
            val longBrush = Brush.radialGradient(
                0f to Color(0x00E8C766), 0.22f to Color(0xA6E8C766), 0.6f to Color(0x55E8C766), 1f to Color(0x00E8C766),
                center = Offset.Zero, radius = rLong,
            )
            val shortBrush = Brush.radialGradient(
                0f to Color(0x00C9A227), 0.3f to Color(0x80C9A227), 1f to Color(0x00C9A227),
                center = Offset.Zero, radius = rShort,
            )
            val coreR = 90f * d
            val coreBrush = Brush.radialGradient(
                0f to Color(0xEEFFFFFF), 0.5f to Color(0x88FFFDF0), 1f to Color(0x00FFFFFF),
                center = Offset(cx, cy), radius = coreR,
            )
            val haloW = 112f * d
            val haloH = 17f * d
            val sGlow = Stroke(9f * d)
            val sMid = Stroke(4.5f * d)
            val sCore = Stroke(2f * d)
            val sHi = Stroke(1f * d, cap = StrokeCap.Round)
            val starN = 7
            val srnd = Random(3)
            val starX = FloatArray(starN)
            val starY = FloatArray(starN)
            val starPh = FloatArray(starN) { srnd.nextFloat() * DV_TAU }
            for (k in 0 until starN) {
                val a = srnd.nextFloat() * DV_TAU
                val dist = (60f + srnd.nextFloat() * 70f) * d
                starX[k] = cx + cos(a) * dist * 1.3f
                starY[k] = cy + sin(a) * dist * 0.8f
            }
            onDrawBehind {
                val q = p.value
                val deg = q * 360f
                // Gloire : rayons alternés longs/courts qui tournent très lentement
                translate(cx, cy) {
                    rotate(deg, Offset.Zero) { drawPath(longPath, longBrush) }
                    rotate(-deg * 0.6f + 7.5f, Offset.Zero) { drawPath(shortPath, shortBrush) }
                }
                // Lumière blanche derrière le chiffre (contraste du doré)
                drawCircle(coreBrush, coreR, Offset(cx, cy))

                // Auréole en perspective qui flotte au-dessus du chiffre
                val bob = sin(q * DV_TAU * 14f)
                val hy = cy - 34f * d + bob * 2.5f * d
                val tl = Offset(cx - haloW / 2f, hy - haloH / 2f)
                val sz = Size(haloW, haloH)
                drawOval(color = Color(0xFFFFE08A), topLeft = tl, size = sz, alpha = 0.22f, style = sGlow)
                drawOval(color = DvGoldLight, topLeft = tl, size = sz, alpha = 0.45f, style = sMid)
                drawOval(color = DvGold, topLeft = tl, size = sz, alpha = 0.9f, style = sCore)
                drawArc(
                    color = DvCream, startAngle = 25f, sweepAngle = 130f, useCenter = false,
                    topLeft = tl, size = sz, alpha = 0.95f, style = sHi,
                )
                // Reflet qui fait le tour de l'auréole
                val ang = q * DV_TAU * 10f
                val gp = Offset(cx + cos(ang) * haloW / 2f, hy + sin(ang) * haloH / 2f)
                val front = 0.35f + 0.65f * (0.5f + 0.5f * sin(ang))
                drawCircle(Color.White, 3.2f * d, gp, alpha = 0.8f * front)
                drawCircle(DvRay, 7f * d, gp, alpha = 0.35f * front)

                // Petites étoiles qui scintillent autour
                for (k in 0 until starN) {
                    val tw = 0.5f + 0.5f * sin(q * DV_TAU * 20f + starPh[k])
                    if (tw < 0.15f) continue
                    val l = (2f + 5f * tw) * d
                    val c = Offset(starX[k], starY[k])
                    drawLine(DvGold, Offset(c.x - l, c.y), Offset(c.x + l, c.y), strokeWidth = 1.3f * d, cap = StrokeCap.Round, alpha = tw)
                    drawLine(DvGold, Offset(c.x, c.y - l * 1.3f), Offset(c.x, c.y + l * 1.3f), strokeWidth = 1.3f * d, cap = StrokeCap.Round, alpha = tw)
                }
            }
        },
    )
}

/** Or lumineux avec un reflet qui glisse ; extrémités foncées pour rester lisible sur le crème. */
@Composable
fun divineMoyenneBrush(): Brush {
    val tr = rememberInfiniteTransition(label = "dvMoy")
    val p by tr.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing)),
        label = "dvMoyP",
    )
    val x = -500f + 1400f * p
    return Brush.linearGradient(
        0f to DvGoldDeep,
        0.40f to DvGoldMid,
        0.47f to DvGoldLight,
        0.50f to DvCream,
        0.53f to DvGoldLight,
        0.60f to DvGoldMid,
        1f to DvGoldDeep,
        start = Offset(x - 300f, 0f),
        end = Offset(x + 300f, 160f),
    )
}

// ---------------------------------------------------------------------
// Calque par-dessus : plumes blanches qui tombent en se balançant
// ---------------------------------------------------------------------

private class DvFeatherPaths(val vane: Path, val barbs: Path, val rachis: Path)

private fun dvBuildFeather(len: Float): DvFeatherPaths {
    val l = len
    val vane = Path().apply {
        moveTo(0f, l * 0.3f)
        cubicTo(-l * 0.24f, l * 0.18f, -l * 0.2f, -l * 0.32f, 0f, -l * 0.5f)
        cubicTo(l * 0.17f, -l * 0.3f, l * 0.21f, l * 0.14f, 0f, l * 0.3f)
        close()
    }
    val barbs = Path()
    val n = 7
    for (k in 1..n) {
        val y = l * 0.26f - k * (l * 0.68f / (n + 1))
        val f = (l * 0.3f - y) / (l * 0.8f)
        val wv = l * 0.18f * sin(PI.toFloat() * f)
        barbs.moveTo(0f, y)
        barbs.lineTo(-wv * 0.9f, y - l * 0.07f)
        barbs.moveTo(0f, y)
        barbs.lineTo(wv * 0.82f, y - l * 0.07f)
    }
    val rachis = Path().apply {
        moveTo(0f, l * 0.5f)
        quadraticBezierTo(l * 0.05f, 0f, 0f, -l * 0.48f)
    }
    return DvFeatherPaths(vane, barbs, rachis)
}

private class DvFeathers {
    val rnd = Random(11)
    val n = 12
    val ambient = 5
    val x0 = FloatArray(n)
    val y = FloatArray(n)
    val vy = FloatArray(n)
    val amp = FloatArray(n)
    val freq = FloatArray(n)
    val ph = FloatArray(n)
    val sc = FloatArray(n)
    val rot0 = FloatArray(n)
    val bx = FloatArray(n)
    val by = FloatArray(n)
    val age = FloatArray(n)
    val alive = BooleanArray(n)
    var tapNext = ambient
    var inited = false
    var w = 0f
    var h = 0f
    var t = 0f
    var lastTap = 0L

    fun setup(i: Int, d: Float) {
        vy[i] = (18f + rnd.nextFloat() * 14f) * d
        amp[i] = (14f + rnd.nextFloat() * 16f) * d
        freq[i] = 0.9f + rnd.nextFloat() * 0.6f
        ph[i] = rnd.nextFloat() * DV_TAU
        sc[i] = 0.75f + rnd.nextFloat() * 0.4f
        rot0[i] = (rnd.nextFloat() - 0.5f) * 80f
        bx[i] = 0f
        by[i] = 0f
        alive[i] = true
    }

    fun init(d: Float) {
        for (i in 0 until ambient) {
            setup(i, d)
            x0[i] = rnd.nextFloat() * w
            y[i] = rnd.nextFloat() * h
            age[i] = 2f
        }
        inited = true
    }

    fun burst(px: Float, py: Float, d: Float) {
        val count = if (rnd.nextBoolean()) 3 else 4
        repeat(count) {
            val i = tapNext
            tapNext++
            if (tapNext >= n) tapNext = ambient
            setup(i, d)
            vy[i] = (22f + rnd.nextFloat() * 12f) * d
            amp[i] = (10f + rnd.nextFloat() * 12f) * d
            sc[i] = 0.6f + rnd.nextFloat() * 0.35f
            ph[i] = -t * freq[i] + if (rnd.nextBoolean()) 0f else PI.toFloat()
            x0[i] = px
            y[i] = py
            bx[i] = (rnd.nextFloat() - 0.5f) * 140f * d
            by[i] = -(50f + rnd.nextFloat() * 70f) * d
            age[i] = 0f
        }
    }

    fun step(dt: Float, d: Float) {
        val dampY = max(0f, 1f - 2.2f * dt)
        val dampX = max(0f, 1f - 1.8f * dt)
        for (i in 0 until n) {
            if (!alive[i]) continue
            val c = cos(t * freq[i] + ph[i])
            val fall = vy[i] * (0.45f + 0.55f * abs(c))
            y[i] += (fall + by[i]) * dt
            by[i] *= dampY
            x0[i] += bx[i] * dt
            bx[i] *= dampX
            age[i] += dt
            if (i < ambient) {
                if (y[i] > h + 40f * d) {
                    setup(i, d)
                    x0[i] = rnd.nextFloat() * w
                    y[i] = -30f * d - rnd.nextFloat() * h * 0.3f
                    age[i] = 0f
                }
            } else if (y[i] > h + 40f * d || age[i] > 9f) {
                alive[i] = false
            }
        }
    }
}

@Composable
fun DivineOverlay() {
    val touch = LocalTouch.current
    val dens = LocalDensity.current.density
    val fp = remember(dens) { dvBuildFeather(28f * dens) }
    val sim = remember { DvFeathers().also { s -> s.lastTap = touch.taps.lastOrNull()?.id ?: 0L } }
    val tick = remember { mutableLongStateOf(0L) }

    LaunchedEffect(sim) {
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                val dt = if (last == 0L) 0f else ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f)
                last = now
                sim.t += dt
                if (!sim.inited && sim.w > 0f) sim.init(dens)
                for (tp in touch.taps) {
                    if (tp.id > sim.lastTap) {
                        sim.lastTap = tp.id
                        if (sim.inited) sim.burst(tp.pos.x, tp.pos.y, dens)
                    }
                }
                if (sim.inited) sim.step(dt, dens)
                tick.longValue = now
            }
        }
    }

    val shadowColor = Color(0xFF6B5018)
    val edgeStroke = remember(dens) { Stroke(0.7f * dens) }
    val barbStroke = remember(dens) { Stroke(0.6f * dens) }
    val rachisStroke = remember(dens) { Stroke(1.1f * dens, cap = StrokeCap.Round) }

    Canvas(Modifier.fillMaxSize()) {
        tick.longValue // lu pour redessiner à chaque frame
        sim.w = size.width
        sim.h = size.height
        if (!sim.inited) return@Canvas
        val d = density
        val t = sim.t
        for (i in 0 until sim.n) {
            if (!sim.alive[i]) continue
            val phase = t * sim.freq[i] + sim.ph[i]
            val x = sim.x0[i] + sim.amp[i] * sin(phase)
            val y = sim.y[i]
            val rot = sim.rot0[i] + 32f * cos(phase)
            val s = sim.sc[i]
            val age = sim.age[i]
            val a = if (i < sim.ambient) {
                min(1f, age / 1.5f)
            } else {
                min(1f, age / 0.2f) * (if (age > 7.5f) max(0f, (9f - age) / 1.5f) else 1f)
            }
            if (a <= 0f) continue
            withTransform({
                translate(x + 1.5f * d, y + 2.5f * d)
                rotate(rot, Offset.Zero)
                scale(s, s, Offset.Zero)
            }) {
                drawPath(fp.vane, shadowColor, alpha = 0.16f * a)
            }
            withTransform({
                translate(x, y)
                rotate(rot, Offset.Zero)
                scale(s, s, Offset.Zero)
            }) {
                drawPath(fp.vane, Color.White, alpha = 0.95f * a)
                drawPath(fp.vane, Color(0xFFB8A070), alpha = 0.40f * a, style = edgeStroke)
                drawPath(fp.barbs, Color(0xFFA08850), alpha = 0.25f * a, style = barbStroke)
                drawPath(fp.rachis, DvGold, alpha = 0.7f * a, style = rachisStroke)
            }
        }
    }
}
