package fr.scodocprime.app.ui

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
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.LinearGradientShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.scodocprime.app.data.Releve
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

// =====================================================================
// Thème Légendaire « Cosmos » (Station ScoDoc) :
// tes UE en orbite autour de ta moyenne.
// =====================================================================

private const val COSMOS_TAU = 6.2831855f

private val CosmosBlue = Color(0xFF9DB4FF)
private val CosmosPink = Color(0xFFFF7EB6)
private val CosmosOrange = Color(0xFFFFB86B)
private val CosmosWarmWhite = Color(0xFFFFF4E0)

// ---------------------------------------------------------------------
// Décor plein écran
// ---------------------------------------------------------------------

private const val COSMOS_STARS = 120
private const val COSMOS_MAX_BURSTS = 6
private const val COSMOS_SHARDS = 14

/** État de la simulation (champs simples, mis à jour dans la boucle de frame, lus au dessin). */
private class CosmosSim {
    // Étoiles : 3 couches de parallaxe (0 = lointaine, 2 = proche)
    val sx = FloatArray(COSMOS_STARS)
    val sy = FloatArray(COSMOS_STARS)
    val sSize = FloatArray(COSMOS_STARS)
    val sTw = FloatArray(COSMOS_STARS)
    val sPh = FloatArray(COSMOS_STARS)
    val sLayer = IntArray(COSMOS_STARS)
    val sColor: Array<Color>

    var time = 0f

    // Puits de gravité (doigt)
    var well = 0f
    var wellX = 0f
    var wellY = 0f
    var wellInit = false

    // Supernovas (taps)
    var lastTapId = -1L
    val bX = FloatArray(COSMOS_MAX_BURSTS)
    val bY = FloatArray(COSMOS_MAX_BURSTS)
    val bAge = FloatArray(COSMOS_MAX_BURSTS) { 99f }
    val shardAng = FloatArray(COSMOS_MAX_BURSTS * COSMOS_SHARDS)
    val shardSpd = FloatArray(COSMOS_MAX_BURSTS * COSMOS_SHARDS)
    var nextBurst = 0

    // Étoile filante
    var shootAge = 99f
    var shootWait = 3f
    var shootX = 0f
    var shootY = 0f
    var shootDx = 0f
    var shootDy = 0f

    private val rnd = Random(4242)

    init {
        val palette = arrayOf(Color.White, Color.White, Color(0xFFDCE4FF), Color(0xFFBFD0FF), Color(0xFFFFE9C7), Color(0xFFFFD1E6))
        sColor = Array(COSMOS_STARS) { palette[rnd.nextInt(palette.size)] }
        for (i in 0 until COSMOS_STARS) {
            sLayer[i] = when {
                i < 66 -> 0
                i < 102 -> 1
                else -> 2
            }
            sx[i] = rnd.nextFloat()
            sy[i] = rnd.nextFloat()
            sSize[i] = rnd.nextFloat()
            sTw[i] = 0.6f + rnd.nextFloat() * 2.6f
            sPh[i] = rnd.nextFloat() * COSMOS_TAU
        }
    }

    fun step(dt: Float, touch: TouchState) {
        time += dt
        // Doigt posé = puits de gravité qui se creuse en douceur
        val p = touch.pos
        val target = if (touch.down && p != null) 1f else 0f
        well += (target - well) * min(1f, dt * if (target > well) 5f else 3f)
        if (p != null) {
            if (!wellInit) {
                wellX = p.x; wellY = p.y; wellInit = true
            } else {
                val k = min(1f, dt * 14f)
                wellX += (p.x - wellX) * k
                wellY += (p.y - wellY) * k
            }
        }
        // Nouveaux taps → supernova
        val taps = touch.taps
        if (lastTapId < 0L) {
            lastTapId = taps.lastOrNull()?.id ?: 0L
        } else {
            for (i in taps.indices) {
                val tp = taps[i]
                if (tp.id > lastTapId) {
                    lastTapId = tp.id
                    spawnBurst(tp.pos.x, tp.pos.y)
                }
            }
        }
        for (b in 0 until COSMOS_MAX_BURSTS) if (bAge[b] < 50f) bAge[b] += dt
        // Étoile filante de temps en temps
        if (shootAge < 50f) shootAge += dt
        if (shootAge > 1.1f) {
            shootWait -= dt
            if (shootWait <= 0f) {
                shootWait = 4f + rnd.nextFloat() * 6f
                shootAge = 0f
                shootX = 0.1f + rnd.nextFloat() * 0.8f
                shootY = rnd.nextFloat() * 0.45f
                val a = (0.15f + rnd.nextFloat() * 0.35f) * PI.toFloat()
                val dir = if (rnd.nextBoolean()) 1f else -1f
                shootDx = cos(a) * dir
                shootDy = sin(a)
            }
        }
    }

    private fun spawnBurst(x: Float, y: Float) {
        val b = nextBurst
        nextBurst = (nextBurst + 1) % COSMOS_MAX_BURSTS
        bX[b] = x; bY[b] = y; bAge[b] = 0f
        for (k in 0 until COSMOS_SHARDS) {
            shardAng[b * COSMOS_SHARDS + k] = (k + rnd.nextFloat() * 0.8f) / COSMOS_SHARDS * COSMOS_TAU
            shardSpd[b * COSMOS_SHARDS + k] = 0.55f + rnd.nextFloat() * 0.6f
        }
    }
}

@Composable
fun CosmosDecor() {
    val sim = remember { CosmosSim() }
    val frame = remember { mutableLongStateOf(0L) }
    val touch = LocalTouch.current
    val tilt = LocalTilt.current
    LaunchedEffect(sim, touch) {
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                val dt = if (last == 0L) 0.016f else ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f)
                last = now
                sim.step(dt, touch)
                frame.longValue = now
            }
        }
    }
    val planetPath = remember { Path() }
    val planetR = remember { floatArrayOf(-1f) }
    Canvas(Modifier.fillMaxSize()) {
        frame.longValue // abonne le dessin à chaque frame (pas de recomposition)
        val w = size.width
        val h = size.height
        val t = sim.time
        val tx = tilt.x
        val ty = tilt.y
        val unit = 1.dp.toPx()

        // Espace profond
        drawRect(Brush.verticalGradient(listOf(Color(0xFF02030A), Color(0xFF060A1E), Color(0xFF03040D))))

        // Nébuleuses qui dérivent lentement
        cosmosNebula(w * (0.22f + 0.08f * sin(t * 0.031f)) - tx * 6f * unit, h * (0.28f + 0.05f * cos(t * 0.027f)) - ty * 6f * unit, max(w, h) * 0.55f, Color(0x403A1C8C))
        cosmosNebula(w * (0.85f + 0.06f * cos(t * 0.022f + 1f)) - tx * 6f * unit, h * (0.62f + 0.06f * sin(t * 0.019f)) - ty * 6f * unit, max(w, h) * 0.5f, Color(0x33FF4F9A))
        cosmosNebula(w * (0.4f + 0.1f * sin(t * 0.017f + 2f)) - tx * 6f * unit, h * (0.88f + 0.04f * cos(t * 0.024f)) - ty * 6f * unit, max(w, h) * 0.45f, Color(0x332A5BD8))
        cosmosNebula(w * (0.65f + 0.07f * cos(t * 0.013f + 3f)) - tx * 6f * unit, h * (0.15f + 0.04f * sin(t * 0.021f)) - ty * 6f * unit, max(w, h) * 0.35f, Color(0x22FFB86B))

        // Puits de gravité
        val s = sim.well
        val einstein = 34f * unit * s
        val fx = sim.wellX
        val fy = sim.wellY
        val lensOn = s > 0.01f

        // Champ d'étoiles (3 couches de parallaxe), lentille gravitationnelle autour du doigt
        for (i in 0 until COSMOS_STARS) {
            val layer = sim.sLayer[i]
            val depth = layer + 1f
            val par = depth * 9f * unit
            var x = (sim.sx[i] + t * 0.0016f * depth) * w + tx * par
            var y = sim.sy[i] * h + ty * par
            x = ((x % w) + w) % w
            y = ((y % h) + h) % h
            var boost = 1f
            if (lensOn) {
                val dx = x - fx
                val dy = y - fy
                val r = sqrt(dx * dx + dy * dy) + 0.01f
                if (r < einstein * 9f) {
                    // Équation de lentille : l'image s'écarte vers l'anneau d'Einstein, avec un léger tourbillon
                    val nr = (r + sqrt(r * r + 4f * einstein * einstein)) * 0.5f
                    val m = nr / r
                    val swirl = (einstein * einstein) / (r * r + einstein * einstein) * 0.9f * s
                    val cs = cos(swirl)
                    val sn = sin(swirl)
                    val rx = (dx * cs - dy * sn) * m
                    val ry = (dx * sn + dy * cs) * m
                    x = fx + rx
                    y = fy + ry
                    boost = min(2.2f, 1f + (m - 1f) * 1.4f)
                }
            }
            val tw = 0.55f + 0.45f * sin(t * sim.sTw[i] + sim.sPh[i])
            val baseA = when (layer) { 0 -> 0.35f; 1 -> 0.55f; else -> 0.8f }
            val a = (baseA * tw * boost).coerceIn(0f, 1f)
            val rad = (0.5f + layer * 0.55f + sim.sSize[i] * (0.4f + layer * 0.5f)) * unit
            val c = sim.sColor[i]
            if (layer == 2 && sim.sSize[i] > 0.55f) {
                drawCircle(c.copy(alpha = a * 0.18f), rad * 3.2f, Offset(x, y))
            }
            drawCircle(c.copy(alpha = a), rad, Offset(x, y))
        }

        // Planète à anneaux (coin haut droit), légère parallaxe
        val pr = min(w, h) * 0.105f
        if (planetR[0] != pr) {
            planetR[0] = pr
            planetPath.reset()
            planetPath.addOval(Rect(Offset.Zero, pr))
        }
        val pc = Offset(w * 0.82f + tx * 14f * unit, h * 0.15f + ty * 14f * unit)
        cosmosPlanet(pc, pr, planetPath, t)

        // Étoile filante
        if (sim.shootAge < 1.1f) {
            val p = sim.shootAge / 1.1f
            val travel = max(w, h) * 0.55f
            val hx = sim.shootX * w + sim.shootDx * travel * p
            val hy = sim.shootY * h + sim.shootDy * travel * p
            val len = 110f * unit * (if (p < 0.2f) p / 0.2f else 1f)
            val fade = if (p > 0.7f) (1f - p) / 0.3f else 1f
            val tail = Offset(hx - sim.shootDx * len, hy - sim.shootDy * len)
            drawLine(
                Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.85f * fade)), start = tail, end = Offset(hx, hy)),
                tail, Offset(hx, hy), strokeWidth = 1.6f * unit, cap = StrokeCap.Round,
            )
            drawCircle(Color.White.copy(alpha = 0.25f * fade), 4f * unit, Offset(hx, hy))
            drawCircle(Color.White.copy(alpha = fade), 1.4f * unit, Offset(hx, hy))
        }

        // Halo du puits de gravité : disque d'accrétion, anneau de photons, cœur sombre
        if (lensOn) {
            val wc = Offset(fx, fy)
            drawCircle(
                Brush.radialGradient(
                    0f to CosmosBlue.copy(alpha = 0.22f * s),
                    0.45f to CosmosPink.copy(alpha = 0.08f * s),
                    1f to Color.Transparent,
                    center = wc, radius = einstein * 3.2f + 1f,
                ),
                einstein * 3.2f + 1f, wc,
            )
            rotate(t * 40f, wc) {
                drawCircle(
                    Brush.sweepGradient(listOf(CosmosOrange.copy(alpha = 0.0f), CosmosOrange.copy(alpha = 0.55f * s), CosmosPink.copy(alpha = 0.35f * s), CosmosBlue.copy(alpha = 0.0f), CosmosOrange.copy(alpha = 0.0f)), center = wc),
                    einstein * 1.25f, wc, style = Stroke(3f * unit),
                )
            }
            drawCircle(Color.White.copy(alpha = 0.35f * s), einstein, wc, style = Stroke(1f * unit))
            drawCircle(
                Brush.radialGradient(
                    0f to Color.Black.copy(alpha = 0.95f * s),
                    0.7f to Color.Black.copy(alpha = 0.8f * s),
                    1f to Color.Transparent,
                    center = wc, radius = einstein * 0.62f + 0.5f,
                ),
                einstein * 0.62f + 0.5f, wc,
            )
        }

        // Supernovas
        for (b in 0 until COSMOS_MAX_BURSTS) {
            val age = sim.bAge[b]
            if (age > 1.4f) continue
            val p = age / 1.4f
            val e = 1f - (1f - p) * (1f - p) * (1f - p)
            val fade = 1f - p
            val bc = Offset(sim.bX[b], sim.bY[b])
            val maxR = 95f * unit
            if (p < 0.35f) {
                val f = 1f - p / 0.35f
                drawCircle(
                    Brush.radialGradient(listOf(Color.White.copy(alpha = f), CosmosOrange.copy(alpha = 0.5f * f), Color.Transparent), center = bc, radius = 26f * unit),
                    26f * unit, bc,
                )
            }
            drawCircle(CosmosBlue.copy(alpha = 0.7f * fade), e * maxR, bc, style = Stroke((3.5f * fade + 0.5f) * unit))
            drawCircle(CosmosPink.copy(alpha = 0.35f * fade), e * maxR * 0.82f, bc, style = Stroke((1.5f * fade + 0.3f) * unit))
            for (k in 0 until COSMOS_SHARDS) {
                val ang = sim.shardAng[b * COSMOS_SHARDS + k]
                val spd = sim.shardSpd[b * COSMOS_SHARDS + k]
                val dx = cos(ang)
                val dy = sin(ang)
                val d = e * maxR * 1.1f * spd
                val l = 7f * unit * fade + 1f
                val col = when (k % 3) { 0 -> CosmosBlue; 1 -> CosmosPink; else -> CosmosOrange }
                drawLine(
                    col.copy(alpha = fade),
                    Offset(bc.x + dx * d, bc.y + dy * d), Offset(bc.x + dx * (d + l), bc.y + dy * (d + l)),
                    strokeWidth = 1.8f * unit, cap = StrokeCap.Round,
                )
            }
        }
    }
}

private fun DrawScope.cosmosNebula(x: Float, y: Float, r: Float, c: Color) {
    val center = Offset(x, y)
    drawCircle(
        Brush.radialGradient(0f to c, 0.5f to c.copy(alpha = c.alpha * 0.45f), 1f to Color.Transparent, center = center, radius = r),
        r, center,
    )
}

/** Planète gazeuse avec anneaux (moitié arrière / moitié avant) et ombre réaliste. */
private fun DrawScope.cosmosPlanet(pc: Offset, r: Float, unitPath: Path, t: Float) {
    val ringTilt = -18f
    val bands = floatArrayOf(1.42f, 0.10f, 1.62f, 0.20f, 1.9f, 0.07f)
    val bandCol = arrayOf(Color(0x99F2D7B0), Color(0x77D9B38C), Color(0x55C9A27A))
    fun DrawScope.ring() {
        for (i in 0 until 3) {
            val rx = r * bands[i * 2]
            val ry = rx * 0.26f
            drawOval(
                bandCol[i], Offset(pc.x - rx, pc.y - ry), Size(rx * 2f, ry * 2f),
                style = Stroke(r * bands[i * 2 + 1]),
            )
        }
    }
    // Lueur atmosphérique
    drawCircle(
        Brush.radialGradient(listOf(CosmosOrange.copy(alpha = 0.18f), Color.Transparent), center = pc, radius = r * 1.6f),
        r * 1.6f, pc,
    )
    // Anneau, moitié arrière
    rotate(ringTilt, pc) {
        clipRect(pc.x - r * 3f, pc.y - r * 3f, pc.x + r * 3f, pc.y) { ring() }
    }
    // Corps de la planète
    translate(pc.x, pc.y) {
        clipPath(unitPath) {
            drawCircle(
                Brush.radialGradient(listOf(Color(0xFFFFE2B5), Color(0xFFE39A55), Color(0xFF8A4A22)), center = Offset(-r * 0.35f, -r * 0.4f), radius = r * 1.6f),
                r, Offset.Zero,
            )
            // Bandes nuageuses qui glissent
            rotate(ringTilt, Offset.Zero) {
                for (k in 0 until 5) {
                    val yy = -r + (k + 0.5f) * r * 0.4f + sin(t * 0.3f + k) * r * 0.03f
                    drawRect(
                        if (k % 2 == 0) Color(0x22FFFFFF) else Color(0x267A3410),
                        Offset(-r * 1.5f, yy), Size(r * 3f, r * 0.14f + k * r * 0.02f),
                    )
                }
            }
            // Ombre (terminateur doux, lumière venant du haut gauche)
            drawCircle(
                Brush.radialGradient(
                    0f to Color(0xF2020309), 0.5f to Color(0xD9020309), 1f to Color.Transparent,
                    center = Offset(r * 0.75f, r * 0.7f), radius = r * 1.35f,
                ),
                r * 1.35f, Offset(r * 0.75f, r * 0.7f),
            )
        }
    }
    drawCircle(Color(0x40FFD9A8), r, pc, style = Stroke(r * 0.04f))
    // Anneau, moitié avant (avec l'ombre de la planète portée sur l'anneau, côté droit)
    rotate(ringTilt, pc) {
        clipRect(pc.x - r * 3f, pc.y, pc.x + r * 3f, pc.y + r * 3f) {
            ring()
            drawRect(
                Brush.horizontalGradient(listOf(Color.Transparent, Color(0x99020309)), startX = pc.x + r * 0.2f, endX = pc.x + r * 1.1f),
                Offset(pc.x + r * 0.2f, pc.y), Size(r * 0.9f, r * 0.6f),
            )
        }
    }
}

// ---------------------------------------------------------------------
// Effet de carte : liseré lumineux tournant + micro-étoiles
// ---------------------------------------------------------------------

@Composable
fun cosmosCardModifier(): Modifier {
    val tr = rememberInfiniteTransition(label = "cosmosCard")
    val phase = tr.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(9000, easing = LinearEasing)),
        label = "cosmosCardPhase",
    )
    return Modifier.drawWithCache {
        val corner = 12.dp.toPx()
        val sw = 1.3.dp.toPx()
        val ringPath = Path().apply {
            fillType = PathFillType.EvenOdd
            addRoundRect(RoundRect(Rect(Offset.Zero, size), CornerRadius(corner)))
            addRoundRect(
                RoundRect(
                    Rect(sw, sw, max(sw, size.width - sw), max(sw, size.height - sw)),
                    CornerRadius(max(0f, corner - sw)),
                ),
            )
        }
        val c = Offset(size.width / 2f, size.height / 2f)
        val sweep = Brush.sweepGradient(
            0f to CosmosBlue.copy(alpha = 0.18f),
            0.12f to CosmosBlue.copy(alpha = 0.95f),
            0.22f to CosmosPink.copy(alpha = 0.95f),
            0.32f to CosmosOrange.copy(alpha = 0.9f),
            0.45f to CosmosOrange.copy(alpha = 0.18f),
            0.62f to CosmosBlue.copy(alpha = 0.14f),
            0.72f to CosmosPink.copy(alpha = 0.35f),
            0.82f to CosmosBlue.copy(alpha = 0.14f),
            1f to CosmosBlue.copy(alpha = 0.18f),
            center = c,
        )
        val radius = sqrt(size.width * size.width + size.height * size.height) / 2f + 2f
        val u = 1.dp.toPx()
        // Micro-étoiles du coin haut droit : (dx depuis le bord droit, dy, taille, vitesse de scintillement)
        val spark = floatArrayOf(
            14f, 11f, 3.2f, 3f,
            27f, 6f, 2.0f, 5f,
            22f, 20f, 1.6f, 4f,
            36f, 14f, 1.3f, 7f,
        )
        onDrawWithContent {
            drawContent()
            val p = phase.value
            clipPath(ringPath) {
                rotate(p * 360f, c) { drawCircle(sweep, radius, c) }
            }
            if (size.width > 60f * u && size.height > 30f * u) {
                for (k in 0 until 4) {
                    val x = size.width - spark[k * 4] * u
                    val y = spark[k * 4 + 1] * u
                    val sz = spark[k * 4 + 2] * u
                    val tw = sin(p * COSMOS_TAU * spark[k * 4 + 3] + k * 1.7f)
                    val a = (0.15f + 0.6f * (tw * 0.5f + 0.5f)).coerceIn(0f, 1f)
                    val col = if (k == 1) CosmosPink else if (k == 3) CosmosOrange else Color.White
                    drawLine(col.copy(alpha = a), Offset(x - sz, y), Offset(x + sz, y), strokeWidth = 0.8f * u, cap = StrokeCap.Round)
                    drawLine(col.copy(alpha = a), Offset(x, y - sz), Offset(x, y + sz), strokeWidth = 0.8f * u, cap = StrokeCap.Round)
                    drawCircle(col.copy(alpha = a * 0.35f), sz * 0.7f, Offset(x, y))
                }
            }
        }
    }
}

// ---------------------------------------------------------------------
// En-tête : la moyenne est l'astre central, les UE gravitent autour
// ---------------------------------------------------------------------

private val CosmosOrbitTilt = floatArrayOf(-10f, 7f, -16f, 12f, -4f, 18f, -20f, 3f)
private val CosmosOrbitFlat = floatArrayOf(0.3f, 0.26f, 0.34f, 0.24f, 0.32f, 0.28f, 0.3f, 0.26f)
private val CosmosOrbitTurns = intArrayOf(9, 7, 5, 4, 3, 3, 2, 2)

@Composable
fun CosmosHeaderBackdrop(r: Releve, modifier: Modifier) {
    val ues = r.ues
    val measurer = rememberTextMeasurer()
    val tr = rememberInfiniteTransition(label = "cosmosOrbit")
    val clock = tr.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(120_000, easing = LinearEasing)),
        label = "cosmosOrbitClock",
    )
    val colors = remember(ues) { ues.map { noteColor(it.moyenne?.numeric) } }
    val codes = remember(ues) { ues.map { it.code } }
    val phases = remember(ues) { FloatArray(ues.size) { i -> (i * 0.37f + 0.11f) % 1f } }
    Spacer(
        modifier.clipToBounds().drawWithCache {
            val u = 1.dp.toPx()
            val labelStyle = TextStyle(color = Color(0xFFDDE3FF), fontSize = 8.sp, fontWeight = FontWeight.SemiBold)
            val labels: List<TextLayoutResult> = codes.map { measurer.measure(it, labelStyle) }
            val n = colors.size
            val cx = 78f * u
            val cy = size.height * 0.40f
            val c = Offset(cx, cy)
            val minRx = 104f * u
            val maxRx = max(minRx, size.width * 0.66f)
            val step = if (n > 1) min(30f * u, (maxRx - minRx) / (n - 1)) else 0f
            val rxs = FloatArray(n) { i -> minRx + i * step }
            val dash = PathEffect.dashPathEffect(floatArrayOf(3f * u, 5f * u), 0f)
            val orbitStroke = Stroke(width = 0.8f * u, pathEffect = dash)
            val coronaR = 92f * u
            val px = FloatArray(n)
            val py = FloatArray(n)
            val pDepth = FloatArray(n)
            onDrawBehind {
                val tc = clock.value
                // Position de chaque planète
                for (i in 0 until n) {
                    val k = i % CosmosOrbitTilt.size
                    val rx = rxs[i]
                    val ry = rx * CosmosOrbitFlat[k]
                    val th = COSMOS_TAU * (CosmosOrbitTurns[k] * tc + phases[i])
                    val ex = rx * cos(th)
                    val ey = ry * sin(th)
                    val phi = CosmosOrbitTilt[k] * (PI.toFloat() / 180f)
                    px[i] = cx + ex * cos(phi) - ey * sin(phi)
                    py[i] = cy + ex * sin(phi) + ey * cos(phi)
                    pDepth[i] = sin(th) // > 0 : devant, < 0 : derrière
                }
                // Orbites en pointillés
                for (i in 0 until n) {
                    val k = i % CosmosOrbitTilt.size
                    val rx = rxs[i]
                    val ry = rx * CosmosOrbitFlat[k]
                    rotate(CosmosOrbitTilt[k], c) {
                        drawOval(
                            CosmosBlue.copy(alpha = 0.22f), Offset(cx - rx, cy - ry), Size(rx * 2f, ry * 2f),
                            style = orbitStroke,
                        )
                    }
                }
                // Planètes derrière l'astre
                for (i in 0 until n) if (pDepth[i] < 0f) cosmosUePlanet(i, px[i], py[i], pDepth[i], colors[i], labels[i], c, coronaR, u)
                // L'astre : couronne solaire qui respire + éclat horizontal
                val pulse = 1f + 0.05f * sin(tc * COSMOS_TAU * 30f)
                val cr = coronaR * pulse
                drawCircle(
                    Brush.radialGradient(
                        0f to CosmosWarmWhite.copy(alpha = 0.30f),
                        0.35f to CosmosOrange.copy(alpha = 0.14f),
                        0.7f to CosmosPink.copy(alpha = 0.05f),
                        1f to Color.Transparent,
                        center = c, radius = cr,
                    ),
                    cr, c,
                )
                val flare = 170f * u
                drawLine(
                    Brush.horizontalGradient(
                        listOf(Color.Transparent, CosmosBlue.copy(alpha = 0.35f), Color.White.copy(alpha = 0.45f), CosmosBlue.copy(alpha = 0.35f), Color.Transparent),
                        startX = cx - flare, endX = cx + flare,
                    ),
                    Offset(cx - flare, cy), Offset(cx + flare, cy), strokeWidth = 1f * u,
                )
                // Planètes devant
                for (i in 0 until n) if (pDepth[i] >= 0f) cosmosUePlanet(i, px[i], py[i], pDepth[i], colors[i], labels[i], c, coronaR, u)
            }
        },
    )
}

private fun DrawScope.cosmosUePlanet(
    i: Int, x: Float, y: Float, depth: Float, col: Color, label: TextLayoutResult,
    star: Offset, coronaR: Float, u: Float,
) {
    val scale = 0.72f + 0.28f * depth
    var a = 0.4f + 0.6f * (depth * 0.5f + 0.5f)
    if (depth < 0f) {
        // Éclipsée par l'astre quand elle passe derrière
        val dx = x - star.x
        val dy = y - star.y
        val d = sqrt(dx * dx + dy * dy)
        if (d < coronaR * 0.55f) a *= 0.35f + 0.65f * (d / (coronaR * 0.55f))
    }
    val pr = 5.5f * u * scale
    val p = Offset(x, y)
    drawCircle(col.copy(alpha = 0.22f * a), pr * 2.3f, p)
    drawCircle(
        Brush.radialGradient(
            listOf(Color.White.copy(alpha = a), col.copy(alpha = a), Color.Black.copy(alpha = a)),
            center = Offset(x - pr * 0.45f, y - pr * 0.45f), radius = pr * 2.1f,
        ),
        pr, p,
    )
    // Petit anneau sur une planète sur trois
    if (i % 3 == 1) {
        drawOval(
            Color.White.copy(alpha = 0.45f * a), Offset(x - pr * 1.8f, y - pr * 0.5f), Size(pr * 3.6f, pr),
            style = Stroke(0.8f * u),
        )
    }
    val la = ((a - 0.55f) / 0.45f).coerceIn(0f, 1f)
    if (la > 0.05f) {
        drawText(label, topLeft = Offset(x + pr + 3f * u, y - label.size.height / 2f), alpha = la * 0.9f)
    }
}

// ---------------------------------------------------------------------
// Remplissage du gros chiffre : lumière blanche → bleu pâle → orange solaire
// ---------------------------------------------------------------------

/** Dégradé qui glisse ; l'état est lu dans createShader (phase de dessin du texte), sans recomposition. */
private class CosmosSlideBrush(private val shift: State<Float>) : ShaderBrush() {
    override fun createShader(size: Size): Shader {
        val w = max(size.width, 1f)
        val h = max(size.height, 1f)
        val dx = w * 0.9f
        val dy = h * 0.35f
        val o = shift.value * 2f
        val from = Offset(-dx * o, -dy * o)
        return LinearGradientShader(
            from = from,
            to = Offset(from.x + dx, from.y + dy),
            colors = listOf(Color.White, Color(0xFFD3DEFF), Color(0xFFAFC3FF), Color(0xFFFFD9A0), Color(0xFFFFA54F)),
            colorStops = listOf(0f, 0.3f, 0.5f, 0.78f, 1f),
            tileMode = TileMode.Mirror,
        )
    }
}

@Composable
fun cosmosMoyenneBrush(): Brush {
    val tr = rememberInfiniteTransition(label = "cosmosMoy")
    val shift = tr.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(7000, easing = LinearEasing)),
        label = "cosmosMoyShift",
    )
    return remember(shift) { CosmosSlideBrush(shift) }
}
