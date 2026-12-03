package fr.scodocprime.app.ui

import android.os.SystemClock
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableLongState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.scodocprime.app.data.Releve
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

// =====================================================================
// Thèmes Légendaires 18+ (hentai / armpit / feet) : décors dessinés,
// abstraits et humoristiques (cœurs, vapeur, empreintes, paillettes).
// Les images de l'utilisateur sont gérées ailleurs (UserImages.kt).
// =====================================================================

private val NsfwPink = Color(0xFFFF5FA2)
private val NsfwViolet = Color(0xFFB86BFF)
private val NsfwPinkLight = Color(0xFFFFC2DD)
private val NsfwPeach = Color(0xFFFFB38A)
private val NsfwPeachLight = Color(0xFFFFD2B8)
private val NsfwWarm = Color(0xFFFF8A4C)
private val NsfwCream = Color(0xFFFFF1E8)
private val NsfwDropBlue = Color(0xFF9FD8FF)
private val NsfwRose = Color(0xFFD9627A)
private val NsfwRoseDeep = Color(0xFFC9486C)
private val NsfwCoral = Color(0xFFE5664E)

private const val NSFW_TAU = 6.2831855f
private const val NSFW_DEG = 57.29578f
private const val NSFW_PI = 3.1415927f

// ---------------------------------------------------------------------
// Formes unitaires (dessinées ensuite avec translate / rotate / scale)
// ---------------------------------------------------------------------

private fun nsfwMakeHeart(k: Float): Path = Path().apply {
    moveTo(0f, 0.9f * k)
    cubicTo(-1.6f * k, -0.2f * k, -0.6f * k, -1.3f * k, 0f, -0.4f * k)
    cubicTo(0.6f * k, -1.3f * k, 1.6f * k, -0.2f * k, 0f, 0.9f * k)
    close()
}

/** Cœur unitaire (largeur ~ 2). */
private val nsfwHeart: Path by lazy { nsfwMakeHeart(1f) }

/** Halo du cœur (même forme, plus grande). */
private val nsfwHeartHalo: Path by lazy { nsfwMakeHeart(1.45f) }

/** Goutte unitaire : rond en bas (rayon 1), pointe vers -y. */
private val nsfwDrop: Path by lazy {
    Path().apply {
        moveTo(0f, -1.8f)
        cubicTo(0.35f, -1.15f, 1f, -0.6f, 1f, 0.1f)
        cubicTo(1f, 0.65f, 0.55f, 1f, 0f, 1f)
        cubicTo(-0.55f, 1f, -1f, 0.65f, -1f, 0.1f)
        cubicTo(-1f, -0.6f, -0.35f, -1.15f, 0f, -1.8f)
        close()
    }
}

/** Empreinte de pied DROIT unitaire (orteils vers -y, longueur ~ 2,1). Pied gauche = miroir en x. */
private val nsfwFoot: Path by lazy {
    Path().apply {
        moveTo(0.05f, -0.75f)
        cubicTo(0.45f, -0.78f, 0.55f, -0.35f, 0.42f, -0.05f)
        cubicTo(0.32f, 0.2f, 0.36f, 0.5f, 0.34f, 0.72f)
        cubicTo(0.30f, 1.02f, -0.30f, 1.02f, -0.32f, 0.72f)
        cubicTo(-0.34f, 0.45f, -0.18f, 0.15f, -0.30f, -0.1f)
        cubicTo(-0.45f, -0.45f, -0.35f, -0.75f, 0.05f, -0.75f)
        close()
        addOval(Rect(Offset(-0.28f, -1.0f), 0.17f))
        addOval(Rect(Offset(-0.02f, -1.06f), 0.11f))
        addOval(Rect(Offset(0.16f, -1.01f), 0.095f))
        addOval(Rect(Offset(0.31f, -0.92f), 0.085f))
        addOval(Rect(Offset(0.43f, -0.79f), 0.075f))
    }
}

/** Nuage de vapeur unitaire (rayon 1), bords très doux. */
private val nsfwSteamBrush: Brush = Brush.radialGradient(
    0f to NsfwCream,
    0.35f to NsfwCream.copy(alpha = 0.75f),
    0.7f to NsfwPeachLight.copy(alpha = 0.25f),
    1f to Color.Transparent,
    center = Offset.Zero,
    radius = 1f,
)

/** Gomme douce unitaire (pour essuyer la buée). */
private val nsfwWipeBrush: Brush = Brush.radialGradient(
    0f to Color.Black,
    0.55f to Color.Black.copy(alpha = 0.85f),
    1f to Color.Transparent,
    center = Offset.Zero,
    radius = 1f,
)

private val nsfwUnitStroke = Stroke(width = 0.12f)

// ---------------------------------------------------------------------
// Petits outils
// ---------------------------------------------------------------------

/** Rebond « easeOutBack » : 0 → 1 avec léger dépassement. */
private fun nsfwBack(p: Float): Float {
    val c1 = 1.70158f
    val c3 = c1 + 1f
    val q = p - 1f
    return 1f + c3 * q * q * q + c1 * q * q
}

/** Battement de cœur « poum-poum » pour une phase dans [0, 1). Pic ~ 1. */
private fun nsfwBeat(ph: Float): Float {
    val a = (ph - 0.06f) / 0.055f
    val b = (ph - 0.27f) / 0.065f
    return exp(-a * a) + 0.6f * exp(-b * b)
}

/** Horloge de frame (nanosecondes) : la lire dans la phase de dessin. */
@Composable
private fun rememberNsfwClock(): MutableLongState {
    val s = remember { mutableLongStateOf(0L) }
    LaunchedEffect(s) {
        while (true) withFrameNanos { s.longValue = it }
    }
    return s
}

/** Base commune des simulations : pas de temps et taps déjà traités. */
private open class NsfwSimBase {
    var last = 0L
    var t = 0f
    var lastTap = -1L

    /** Avance l'horloge, renvoie dt en secondes (borné). */
    fun tick(now: Long): Float {
        val dt = if (last == 0L || now <= last) 0f else ((now - last) / 1e9f).coerceAtMost(0.05f)
        last = now
        t += dt
        return dt
    }
}

/** Appelle [onTap] pour chaque nouveau tap depuis le dernier passage (les anciens sont ignorés au premier appel). */
private inline fun NsfwSimBase.nsfwNewTaps(touch: TouchState, onTap: (Offset) -> Unit) {
    val taps = touch.taps
    if (lastTap < 0L) {
        lastTap = taps.lastOrNull()?.id ?: 0L
        return
    }
    var maxId = lastTap
    for (i in taps.indices) {
        val tp = taps[i]
        if (tp.id > lastTap) {
            onTap(tp.pos)
            if (tp.id > maxId) maxId = tp.id
        }
    }
    lastTap = maxId
}

private fun DrawScope.nsfwHeartAt(x: Float, y: Float, r: Float, rot: Float, c: Color, a: Float, halo: Boolean) {
    if (a <= 0.01f || r <= 0.3f) return
    withTransform({
        translate(x, y)
        rotate(rot, Offset.Zero)
        scale(r, r, Offset.Zero)
    }) {
        if (halo) drawPath(nsfwHeartHalo, c, alpha = a * 0.25f)
        drawPath(nsfwHeart, c, alpha = a)
        drawCircle(Color.White, radius = 0.2f, center = Offset(-0.5f, -0.55f), alpha = a * 0.55f)
    }
}

private fun DrawScope.nsfwSparkle(x: Float, y: Float, len: Float, c: Color, a: Float) {
    if (a <= 0.01f || len <= 0.5f) return
    val sw = len * 0.22f
    drawLine(c, Offset(x - len, y), Offset(x + len, y), strokeWidth = sw, cap = StrokeCap.Round, alpha = a)
    drawLine(c, Offset(x, y - len), Offset(x, y + len), strokeWidth = sw, cap = StrokeCap.Round, alpha = a)
    drawCircle(c, radius = sw * 1.3f, center = Offset(x, y), alpha = a)
}

private fun DrawScope.nsfwFootAt(x: Float, y: Float, unit: Float, side: Float, angDeg: Float, c: Color, a: Float, outline: Boolean) {
    if (a <= 0.01f || unit <= 0.3f) return
    withTransform({
        translate(x, y)
        rotate(angDeg, Offset.Zero)
        scale(unit * side, unit, Offset.Zero)
    }) {
        drawPath(nsfwFoot, c, alpha = a)
        if (outline) drawPath(nsfwFoot, NsfwRoseDeep, alpha = a, style = nsfwUnitStroke)
    }
}

private fun DrawScope.nsfwSteamBlob(x: Float, y: Float, r: Float, a: Float) {
    if (a <= 0.004f || r <= 1f) return
    withTransform({
        translate(x, y)
        scale(r, r, Offset.Zero)
    }) {
        drawCircle(nsfwSteamBrush, radius = 1f, center = Offset.Zero, alpha = a)
    }
}

// =====================================================================
// API publique
// =====================================================================

/** Décor plein écran des thèmes 18+, interactif au doigt. */
@Composable
fun NsfwDecor(id: String) {
    when (id) {
        "hentai" -> NsfwHeartsDecor()
        "armpit" -> NsfwSteamDecor()
        "feet" -> NsfwFeetDecor()
    }
}

/** Effet léger appliqué à chaque carte du thème. */
@Composable
fun nsfwCardModifier(id: String): Modifier = when (id) {
    "hentai" -> nsfwHentaiCard()
    "armpit" -> nsfwArmpitCard()
    "feet" -> nsfwFeetCard()
    else -> Modifier
}

/** Décor derrière le contenu de l'en-tête de l'accueil (carte de la moyenne). */
@Composable
fun NsfwHeaderBackdrop(id: String, r: Releve, modifier: Modifier) {
    when (id) {
        "hentai" -> NsfwHentaiHeader(r, modifier)
        "armpit" -> NsfwArmpitHeader(modifier)
        "feet" -> NsfwFeetHeader(modifier)
    }
}

/** Remplissage animé du gros chiffre de la moyenne. */
@Composable
fun nsfwMoyenneBrush(id: String): Brush {
    val tr = rememberInfiniteTransition(label = "nsfwMoy")
    val beatPh by tr.animateFloat(
        0f, 1f, infiniteRepeatable(tween(1150, easing = LinearEasing)), label = "nsfwMoyBeat",
    )
    val shiftPh by tr.animateFloat(
        0f, 1f, infiniteRepeatable(tween(if (id == "hentai") 3600 else 4800, easing = LinearEasing)), label = "nsfwMoyShift",
    )
    val span = with(LocalDensity.current) { 120.dp.toPx() }
    // Motif symétrique + TileMode.Mirror : période 2 * span, donc le défilement boucle sans saut.
    val shift = shiftPh * span * 2f
    return when (id) {
        "hentai" -> {
            val hi = lerp(NsfwPink, NsfwPinkLight, (nsfwBeat(beatPh) * 0.55f).coerceAtMost(0.6f))
            Brush.linearGradient(
                listOf(hi, NsfwViolet, hi),
                start = Offset(shift, 0f), end = Offset(shift + span, span * 0.35f), tileMode = TileMode.Mirror,
            )
        }
        "armpit" -> Brush.linearGradient(
            listOf(NsfwPeachLight, NsfwPeach, NsfwWarm),
            start = Offset(shift, 0f), end = Offset(shift + span, span * 0.4f), tileMode = TileMode.Mirror,
        )
        else -> Brush.linearGradient(
            // Fond clair : rose et corail un peu plus soutenus pour garder le contraste.
            listOf(NsfwRoseDeep, NsfwCoral),
            start = Offset(shift, 0f), end = Offset(shift + span, span * 0.4f), tileMode = TileMode.Mirror,
        )
    }
}

// =====================================================================
// HENTAI : cœurs qui tombent, attirés par le doigt, explosion au tap
// =====================================================================

private class NsfwHeartSim : NsfwSimBase() {
    var ready = false
    val n = 34
    val x = FloatArray(n)
    val y = FloatArray(n)
    val vx = FloatArray(n)
    val vy = FloatArray(n)
    val sz = FloatArray(n)
    val fall = FloatArray(n)
    val ph = FloatArray(n)
    val mix = FloatArray(n)

    // éclats (cœurs + étincelles) après un tap
    val bn = 60
    val bx = FloatArray(bn)
    val by = FloatArray(bn)
    val bvx = FloatArray(bn)
    val bvy = FloatArray(bn)
    val bl = FloatArray(bn)
    val bm = FloatArray(bn) { 1f }
    val bs = FloatArray(bn)
    val bk = IntArray(bn)
    val bmix = FloatArray(bn)
    var bNext = 0

    // petits « ♡ » qui montent
    val fn = 5
    val fx = FloatArray(fn)
    val fy = FloatArray(fn)
    val fa = FloatArray(fn) { -1f }
    var fNext = 0

    // onde de choc
    val rn = 4
    val rx = FloatArray(rn)
    val ry = FloatArray(rn)
    val ra = FloatArray(rn) { -1f }
    var rNext = 0

    // paillettes
    val gn = 34
    val gx = FloatArray(gn)
    val gy = FloatArray(gn)
    val gph = FloatArray(gn)
    val gsp = FloatArray(gn)
    val gs = FloatArray(gn)
}

@Composable
private fun NsfwHeartsDecor() {
    val touch = LocalTouch.current
    val tilt = LocalTilt.current
    val clock = rememberNsfwClock()
    val sim = remember { NsfwHeartSim() }
    val tm = rememberTextMeasurer()
    val glyph = remember(tm) {
        tm.measure("♡", TextStyle(color = NsfwPink, fontSize = 30.sp, fontWeight = FontWeight.Bold))
    }
    Spacer(
        Modifier.fillMaxSize().drawWithCache {
            onDrawBehind { nsfwRenderHearts(sim, clock.longValue, touch, tilt.x, glyph) }
        },
    )
}

private fun DrawScope.nsfwRenderHearts(s: NsfwHeartSim, now: Long, touch: TouchState, tiltX: Float, glyph: TextLayoutResult) {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return
    val d = density
    val dt = s.tick(now)
    val t = s.t
    if (!s.ready) {
        s.ready = true
        for (i in 0 until s.n) {
            val k = Random.nextFloat()
            s.x[i] = Random.nextFloat() * w
            s.y[i] = Random.nextFloat() * h
            s.sz[i] = (6f + 10f * k) * d
            s.fall[i] = (24f + 34f * k) * d
            s.vy[i] = s.fall[i]
            s.ph[i] = Random.nextFloat() * NSFW_TAU
            s.mix[i] = Random.nextFloat()
        }
        for (i in 0 until s.gn) {
            s.gx[i] = Random.nextFloat()
            s.gy[i] = Random.nextFloat()
            s.gph[i] = Random.nextFloat() * NSFW_TAU
            s.gsp[i] = 1.2f + Random.nextFloat() * 2.5f
            s.gs[i] = (3f + Random.nextFloat() * 4f) * d
        }
    }

    // --- Nouveaux taps : explosion de cœurs + « ♡ » qui monte ---
    s.nsfwNewTaps(touch) { p ->
        for (j in 0 until 16) {
            val i = s.bNext
            s.bNext = (s.bNext + 1) % s.bn
            val heart = j < 11
            val a = j / 16f * NSFW_TAU + Random.nextFloat() * 0.4f
            val sp = (if (heart) 140f + Random.nextFloat() * 220f else 260f + Random.nextFloat() * 260f) * d
            s.bx[i] = p.x
            s.by[i] = p.y
            s.bvx[i] = cos(a) * sp
            s.bvy[i] = sin(a) * sp - 50f * d
            s.bm[i] = if (heart) 1.1f + Random.nextFloat() * 0.6f else 0.6f + Random.nextFloat() * 0.3f
            s.bl[i] = s.bm[i]
            s.bs[i] = (if (heart) 5f + Random.nextFloat() * 7f else 3f + Random.nextFloat() * 3f) * d
            s.bk[i] = if (heart) 0 else 1
            s.bmix[i] = Random.nextFloat()
        }
        val f = s.fNext
        s.fNext = (s.fNext + 1) % s.fn
        s.fx[f] = p.x
        s.fy[f] = p.y
        s.fa[f] = 0f
        val r = s.rNext
        s.rNext = (s.rNext + 1) % s.rn
        s.rx[r] = p.x
        s.ry[r] = p.y
        s.ra[r] = 0f
    }

    // --- Paillettes (fond) ---
    val glitter = lerp(Color.White, NsfwPink, 0.35f)
    for (i in 0 until s.gn) {
        val tw = sin(t * s.gsp[i] + s.gph[i])
        if (tw < 0.35f) continue
        val a = (tw - 0.35f) / 0.65f
        nsfwSparkle(s.gx[i] * w + tiltX * 10f * d, s.gy[i] * h, s.gs[i] * a, glitter, a * 0.7f)
    }

    // --- Cœurs qui tombent en se balançant, attirés par le doigt posé ---
    val fp = touch.pos
    val attract = touch.down && fp != null
    val reach = 240f * d
    val relax = (dt * 1.4f).coerceAtMost(1f)
    for (i in 0 until s.n) {
        var glow = 0f
        if (attract && fp != null) {
            val dx = fp.x - s.x[i]
            val dy = fp.y - s.y[i]
            val dist = sqrt(dx * dx + dy * dy) + 1f
            if (dist < reach) {
                val f = (1f - dist / reach) * 1100f * d
                s.vx[i] += dx / dist * f * dt
                s.vy[i] += dy / dist * f * dt
                glow = 1f - dist / reach
            }
        }
        s.vx[i] -= s.vx[i] * relax
        s.vy[i] += (s.fall[i] - s.vy[i]) * relax
        s.x[i] += s.vx[i] * dt
        s.y[i] += s.vy[i] * dt
        if (s.y[i] > h + 30f * d) {
            s.y[i] = -30f * d
            s.x[i] = Random.nextFloat() * w
            s.vx[i] = 0f
        }
        if (s.x[i] < -40f * d) s.x[i] += w + 80f * d else if (s.x[i] > w + 40f * d) s.x[i] -= w + 80f * d
        val sway = sin(t * 1.3f + s.ph[i]) * 14f * d * (1f - glow)
        val rot = sin(t * 1.1f + s.ph[i] * 1.7f) * 24f
        val k = (s.sz[i] / d - 6f) / 10f
        val a = (0.22f + 0.3f * k + 0.4f * glow).coerceAtMost(0.9f)
        nsfwHeartAt(s.x[i] + sway, s.y[i], s.sz[i] * (1f + 0.25f * glow), rot, lerp(NsfwPink, NsfwViolet, s.mix[i]), a, true)
    }

    // --- Éclats ---
    val drag = (dt * 2.4f).coerceAtMost(1f)
    for (i in 0 until s.bn) {
        if (s.bl[i] <= 0f) continue
        s.bl[i] -= dt
        s.bvx[i] -= s.bvx[i] * drag
        s.bvy[i] -= s.bvy[i] * drag
        s.bvy[i] -= 30f * d * dt
        s.bx[i] += s.bvx[i] * dt
        s.by[i] += s.bvy[i] * dt
        val life = (s.bl[i] / s.bm[i]).coerceIn(0f, 1f)
        if (s.bk[i] == 0) {
            nsfwHeartAt(
                s.bx[i], s.by[i], s.bs[i] * (0.5f + 0.5f * life), s.bvx[i] / d * 0.05f,
                lerp(NsfwPink, NsfwViolet, s.bmix[i]), life * 0.9f, true,
            )
        } else {
            nsfwSparkle(s.bx[i], s.by[i], s.bs[i] * 1.6f * life, glitter, life)
        }
    }

    // --- Ondes ---
    for (i in 0 until s.rn) {
        if (s.ra[i] < 0f) continue
        s.ra[i] += dt
        val p = s.ra[i] / 0.6f
        if (p >= 1f) {
            s.ra[i] = -1f
            continue
        }
        drawCircle(
            NsfwPink, radius = (8f + 80f * p) * d, center = Offset(s.rx[i], s.ry[i]),
            alpha = (1f - p) * 0.55f, style = Stroke(width = (3f * (1f - p) + 0.5f) * d),
        )
    }

    // --- « ♡ » qui monte ---
    val gw = glyph.size.width.toFloat()
    val gh = glyph.size.height.toFloat()
    for (i in 0 until s.fn) {
        if (s.fa[i] < 0f) continue
        s.fa[i] += dt
        val p = s.fa[i] / 1.4f
        if (p >= 1f) {
            s.fa[i] = -1f
            continue
        }
        val cx = s.fx[i] + sin(p * 9f) * 6f * d
        val cy = s.fy[i] - 18f * d - p * 90f * d
        val sc = 0.6f + 0.5f * nsfwBack((p * 3f).coerceAtMost(1f))
        withTransform({
            translate(cx, cy)
            scale(sc, sc, Offset.Zero)
        }) {
            drawText(glyph, topLeft = Offset(-gw / 2f, -gh / 2f), alpha = 1f - p)
        }
    }
}

// =====================================================================
// ARMPIT : volutes de vapeur, le doigt souffle, tap = bouffée + gouttes
// =====================================================================

private class NsfwSteamSim : NsfwSimBase() {
    var ready = false
    val n = 22
    val x = FloatArray(n)
    val y = FloatArray(n)
    val vx = FloatArray(n)
    val vy = FloatArray(n)
    val r = FloatArray(n)
    val grow = FloatArray(n)
    val age = FloatArray(n)
    val max = FloatArray(n) { 1f }
    val amax = FloatArray(n)
    val rise = FloatArray(n)
    val seed = FloatArray(n)
    var tapNext = 0

    val dn = 30
    val dx = FloatArray(dn)
    val dy = FloatArray(dn)
    val dvx = FloatArray(dn)
    val dvy = FloatArray(dn)
    val dl = FloatArray(dn)
    val ds = FloatArray(dn)
    var dNext = 0
    var drip = 0f
}

private fun nsfwSteamRespawn(s: NsfwSteamSim, i: Int, w: Float, h: Float, d: Float, initial: Boolean) {
    val rr = (38f + Random.nextFloat() * 36f) * d
    s.grow[i] = (6f + Random.nextFloat() * 7f) * d
    s.max[i] = 7f + Random.nextFloat() * 5f
    s.rise[i] = -(28f + Random.nextFloat() * 30f) * d
    s.amax[i] = 0.07f + Random.nextFloat() * 0.07f
    s.x[i] = Random.nextFloat() * w
    s.vx[i] = 0f
    s.vy[i] = s.rise[i]
    s.seed[i] = Random.nextFloat() * NSFW_TAU
    if (initial) {
        s.age[i] = Random.nextFloat() * s.max[i]
        s.y[i] = h + rr * 0.3f + s.rise[i] * s.age[i]
        s.r[i] = rr + s.grow[i] * s.age[i]
    } else {
        s.age[i] = 0f
        s.y[i] = h + rr * 0.4f
        s.r[i] = rr
    }
}

private fun nsfwSpawnDrop(s: NsfwSteamSim, x: Float, y: Float, vx: Float, vy: Float, size: Float, life: Float) {
    val i = s.dNext
    s.dNext = (s.dNext + 1) % s.dn
    s.dx[i] = x
    s.dy[i] = y
    s.dvx[i] = vx
    s.dvy[i] = vy
    s.ds[i] = size
    s.dl[i] = life
}

@Composable
private fun NsfwSteamDecor() {
    val touch = LocalTouch.current
    val clock = rememberNsfwClock()
    val sim = remember { NsfwSteamSim() }
    Spacer(
        Modifier.fillMaxSize().drawWithCache {
            val warm = Brush.radialGradient(
                listOf(NsfwWarm.copy(alpha = 0.16f), NsfwPeach.copy(alpha = 0.05f), Color.Transparent),
                center = Offset(size.width / 2f, size.height * 1.05f),
                radius = size.width.coerceAtLeast(1f),
            )
            onDrawBehind {
                drawRect(warm)
                nsfwRenderSteam(sim, clock.longValue, touch)
            }
        },
    )
}

private fun DrawScope.nsfwRenderSteam(s: NsfwSteamSim, now: Long, touch: TouchState) {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return
    val d = density
    val dt = s.tick(now)
    val t = s.t
    if (!s.ready) {
        s.ready = true
        for (i in 0 until s.n) nsfwSteamRespawn(s, i, w, h, d, true)
    }

    // --- Tap : bouffée de vapeur + gouttes ---
    s.nsfwNewTaps(touch) { p ->
        for (j in 0 until 6) {
            val i = s.tapNext
            s.tapNext = (s.tapNext + 1) % s.n
            val a = j / 6f * NSFW_TAU + Random.nextFloat() * 0.5f
            val sp = (90f + Random.nextFloat() * 80f) * d
            s.x[i] = p.x + cos(a) * 10f * d
            s.y[i] = p.y + sin(a) * 10f * d
            s.r[i] = (16f + Random.nextFloat() * 10f) * d
            s.grow[i] = (60f + Random.nextFloat() * 30f) * d
            s.vx[i] = cos(a) * sp
            s.vy[i] = sin(a) * sp - 30f * d
            s.rise[i] = -(30f + Random.nextFloat() * 20f) * d
            s.age[i] = 0f
            s.max[i] = 2.2f + Random.nextFloat() * 0.8f
            s.amax[i] = 0.22f
            s.seed[i] = Random.nextFloat() * NSFW_TAU
        }
        for (j in 0 until 9) {
            nsfwSpawnDrop(
                s, p.x, p.y,
                (Random.nextFloat() - 0.5f) * 320f * d,
                -(160f + Random.nextFloat() * 260f) * d,
                (4f + Random.nextFloat() * 3.5f) * d,
                2.2f,
            )
        }
    }

    // --- Goutte qui perle de temps en temps ---
    s.drip += dt
    if (s.drip > 2.8f) {
        s.drip = Random.nextFloat() * 1.2f
        nsfwSpawnDrop(s, Random.nextFloat() * w, -12f * d, 0f, 40f * d, (3.5f + Random.nextFloat() * 2f) * d, 3f)
    }

    // --- Vapeur : monte, grossit, se dissipe ; le doigt la souffle ---
    val fp = touch.pos
    val blowing = fp != null && (touch.down || SystemClock.uptimeMillis() - touch.lastMove < 350L)
    val reach = 210f * d
    val relax = (dt * 0.8f).coerceAtMost(1f)
    for (i in 0 until s.n) {
        s.age[i] += dt
        if (s.age[i] >= s.max[i] || s.y[i] + s.r[i] < -20f * d) {
            nsfwSteamRespawn(s, i, w, h, d, false)
        }
        if (blowing && fp != null) {
            val ddx = s.x[i] - fp.x
            val ddy = s.y[i] - fp.y
            val dist = sqrt(ddx * ddx + ddy * ddy) + 1f
            if (dist < reach) {
                val k = 1f - dist / reach
                val f = k * k * 2200f * d
                s.vx[i] += ddx / dist * f * dt
                s.vy[i] += ddy / dist * f * dt
            }
        }
        val wind = sin(t * 0.2f + s.seed[i]) * 10f * d
        s.vx[i] += (wind - s.vx[i]) * relax
        s.vy[i] += (s.rise[i] - s.vy[i]) * relax
        s.x[i] += s.vx[i] * dt
        s.y[i] += s.vy[i] * dt
        s.r[i] += s.grow[i] * dt

        val m = s.max[i]
        val fin = (s.age[i] / (0.15f * m)).coerceAtMost(1f)
        val fout = ((m - s.age[i]) / (0.45f * m)).coerceIn(0f, 1f)
        val a = s.amax[i] * fin * fout
        val rr = s.r[i]
        // 3 lobes qui tournent lentement : volute « billowy »
        for (k in 0 until 3) {
            val ang = s.seed[i] * 3f + k * 2.1f + t * 0.15f
            nsfwSteamBlob(
                s.x[i] + cos(ang) * rr * 0.38f,
                s.y[i] + sin(ang) * rr * 0.24f,
                rr * (0.62f + 0.12f * k),
                a,
            )
        }
    }

    // --- Gouttes ---
    val g = 1100f * d
    for (i in 0 until s.dn) {
        if (s.dl[i] <= 0f) continue
        s.dl[i] -= dt
        s.dvy[i] += g * dt
        s.dx[i] += s.dvx[i] * dt
        s.dy[i] += s.dvy[i] * dt
        if (s.dy[i] > h + 30f * d) {
            s.dl[i] = 0f
            continue
        }
        val a = (s.dl[i] * 2f).coerceIn(0f, 0.85f)
        val vx = s.dvx[i]
        val vy = s.dvy[i]
        val sp = sqrt(vx * vx + vy * vy)
        val rot = if (sp > 1f) atan2(-vx, vy) * NSFW_DEG else 0f
        val stretch = 1f + (sp / (900f * d)).coerceAtMost(0.6f)
        val ds = s.ds[i]
        withTransform({
            translate(s.dx[i], s.dy[i])
            rotate(rot, Offset.Zero)
            scale(ds, ds * stretch, Offset.Zero)
        }) {
            drawPath(nsfwDrop, NsfwDropBlue, alpha = a)
            drawPath(nsfwDrop, Color.White, alpha = a * 0.5f, style = nsfwUnitStroke)
            drawCircle(Color.White, radius = 0.28f, center = Offset(-0.38f, 0.05f), alpha = a * 0.8f)
        }
    }
}

// =====================================================================
// FEET : empreintes qui suivent le doigt, marche autonome, tampon au tap
// =====================================================================

private class NsfwFeetSim : NsfwSimBase() {
    var ready = false
    val n = 48
    val px = FloatArray(n)
    val py = FloatArray(n)
    val pa = FloatArray(n)
    val pside = FloatArray(n) { 1f }
    val pborn = FloatArray(n)
    val plife = FloatArray(n)
    val pscale = FloatArray(n)
    val palpha = FloatArray(n)
    val pstamp = BooleanArray(n)
    var next = 0

    var fingerOn = false
    var lfx = 0f
    var lfy = 0f
    var side = 1f

    var wx = 0f
    var wy = 0f
    var wh = 0f
    var wTimer = 0f
    var wSide = 1f

    val rn = 4
    val rx = FloatArray(rn)
    val ry = FloatArray(rn)
    val ra = FloatArray(rn) { -1f }
    var rNext = 0

    val gn = 16
    val gx = FloatArray(gn)
    val gy = FloatArray(gn)
    val gph = FloatArray(gn)
    val gsp = FloatArray(gn)
}

private fun nsfwAddPrint(
    s: NsfwFeetSim, x: Float, y: Float, angDeg: Float, side: Float,
    life: Float, scale: Float, alpha: Float, stamp: Boolean,
) {
    val i = s.next
    s.next = (s.next + 1) % s.n
    s.px[i] = x
    s.py[i] = y
    s.pa[i] = angDeg
    s.pside[i] = side
    s.pborn[i] = s.t
    s.plife[i] = life
    s.pscale[i] = scale
    s.palpha[i] = alpha
    s.pstamp[i] = stamp
}

private fun nsfwWalkerRespawn(s: NsfwFeetSim, w: Float, h: Float, d: Float) {
    val jitter = (Random.nextFloat() - 0.5f) * 0.8f
    when (Random.nextInt(4)) {
        0 -> {
            s.wx = -20f * d
            s.wy = h * (0.2f + 0.6f * Random.nextFloat())
            s.wh = jitter
        }
        1 -> {
            s.wx = w + 20f * d
            s.wy = h * (0.2f + 0.6f * Random.nextFloat())
            s.wh = NSFW_PI + jitter
        }
        2 -> {
            s.wx = w * (0.2f + 0.6f * Random.nextFloat())
            s.wy = h + 20f * d
            s.wh = -NSFW_PI / 2f + jitter
        }
        else -> {
            s.wx = w * (0.2f + 0.6f * Random.nextFloat())
            s.wy = -20f * d
            s.wh = NSFW_PI / 2f + jitter
        }
    }
}

@Composable
private fun NsfwFeetDecor() {
    val touch = LocalTouch.current
    val clock = rememberNsfwClock()
    val sim = remember { NsfwFeetSim() }
    Spacer(
        Modifier.fillMaxSize().drawWithCache {
            onDrawBehind { nsfwRenderFeet(sim, clock.longValue, touch) }
        },
    )
}

private fun DrawScope.nsfwRenderFeet(s: NsfwFeetSim, now: Long, touch: TouchState) {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return
    val d = density
    val dt = s.tick(now)
    val t = s.t
    if (!s.ready) {
        s.ready = true
        nsfwWalkerRespawn(s, w, h, d)
        for (i in 0 until s.gn) {
            s.gx[i] = Random.nextFloat()
            s.gy[i] = Random.nextFloat()
            s.gph[i] = Random.nextFloat() * NSFW_TAU
            s.gsp[i] = 0.8f + Random.nextFloat() * 1.6f
        }
    }

    // --- Tap : empreinte « tampon » avec rebond ---
    s.nsfwNewTaps(touch) { p ->
        s.side = -s.side
        nsfwAddPrint(s, p.x, p.y, (Random.nextFloat() - 0.5f) * 40f, s.side, 4.5f, 26f * d, 0.6f, true)
        val r = s.rNext
        s.rNext = (s.rNext + 1) % s.rn
        s.rx[r] = p.x
        s.ry[r] = p.y
        s.ra[r] = 0f
    }

    // --- Les pas suivent le doigt qui glisse ---
    val fp = touch.pos
    val stride = 30f * d
    if (touch.down && fp != null) {
        if (!s.fingerOn) {
            s.fingerOn = true
            s.lfx = fp.x
            s.lfy = fp.y
        } else {
            var guard = 0
            while (guard < 4) {
                val dx = fp.x - s.lfx
                val dy = fp.y - s.lfy
                val dist = sqrt(dx * dx + dy * dy)
                if (dist < stride) break
                val ux = dx / dist
                val uy = dy / dist
                val nx = s.lfx + ux * stride
                val ny = s.lfy + uy * stride
                s.side = -s.side
                // à droite du sens de marche : (-uy, ux)
                nsfwAddPrint(
                    s, nx - uy * 9f * d * s.side, ny + ux * 9f * d * s.side,
                    atan2(ux, -uy) * NSFW_DEG, s.side, 3f, 15f * d, 0.45f, false,
                )
                s.lfx = nx
                s.lfy = ny
                guard++
            }
            if (guard == 4) {
                s.lfx = fp.x
                s.lfy = fp.y
            }
        }
    } else {
        s.fingerOn = false
    }

    // --- Sinon, une marche autonome traverse l'écran ---
    val idle = !touch.down && SystemClock.uptimeMillis() - touch.lastMove > 1200L
    if (idle) {
        s.wTimer += dt
        if (s.wTimer >= 0.45f) {
            s.wTimer = 0f
            s.wh += (Random.nextFloat() - 0.5f) * 0.3f + sin(t * 0.3f) * 0.08f
            val ux = cos(s.wh)
            val uy = sin(s.wh)
            val ws = 34f * d
            s.wx += ux * ws
            s.wy += uy * ws
            s.wSide = -s.wSide
            nsfwAddPrint(
                s, s.wx - uy * 8f * d * s.wSide, s.wy + ux * 8f * d * s.wSide,
                atan2(ux, -uy) * NSFW_DEG, s.wSide, 5f, 14f * d, 0.3f, false,
            )
            if (s.wx < -40f * d || s.wx > w + 40f * d || s.wy < -40f * d || s.wy > h + 40f * d) {
                nsfwWalkerRespawn(s, w, h, d)
            }
        }
    }

    // --- Paillettes rosées (discrètes sur fond clair) ---
    for (i in 0 until s.gn) {
        val tw = sin(t * s.gsp[i] + s.gph[i])
        if (tw < 0.5f) continue
        val a = (tw - 0.5f) / 0.5f
        nsfwSparkle(s.gx[i] * w, s.gy[i] * h, 5f * d * a, NsfwCoral, a * 0.4f)
    }

    // --- Ondes des tampons ---
    for (i in 0 until s.rn) {
        if (s.ra[i] < 0f) continue
        s.ra[i] += dt
        val p = s.ra[i] / 0.5f
        if (p >= 1f) {
            s.ra[i] = -1f
            continue
        }
        drawCircle(
            NsfwRose, radius = (14f + 46f * p) * d, center = Offset(s.rx[i], s.ry[i]),
            alpha = (1f - p) * 0.45f, style = Stroke(width = (2.5f * (1f - p) + 0.5f) * d),
        )
    }

    // --- Empreintes ---
    for (i in 0 until s.n) {
        val life = s.plife[i]
        val age = t - s.pborn[i]
        if (life <= 0f || age < 0f || age >= life) continue
        val fin = (age / 0.12f).coerceAtMost(1f)
        val fout = ((life - age) / (life * 0.5f)).coerceIn(0f, 1f)
        val a = s.palpha[i] * fin * fout
        var sc = s.pscale[i]
        if (s.pstamp[i]) sc *= nsfwBack((age / 0.4f).coerceAtMost(1f)).coerceAtLeast(0f)
        nsfwFootAt(s.px[i], s.py[i], sc, s.pside[i], s.pa[i], NsfwRose, a, s.pstamp[i])
    }
}

// =====================================================================
// Effets de carte
// =====================================================================

private class NsfwCardState : NsfwSimBase() {
    var bounds = Rect.Zero

    // hentai : mini cœurs qui « pop »
    val popX = FloatArray(3)
    val popY = FloatArray(3)
    val popT = LongArray(3)
    var popNext = 0

    // armpit : trace du doigt dans la buée (coordonnées locales)
    val tx = FloatArray(24)
    val ty = FloatArray(24)
    val tt = LongArray(24)
    var tNext = 0
    var lastX = -1e9f
    var lastY = -1e9f
    var activeUntil = 0L

    val seed = Random.nextFloat()
    val dots = FloatArray(20) { Random.nextFloat() }
}

/** Hentai : lueur rose qui bat sur le bord + mini cœur au tap. */
@Composable
private fun nsfwHentaiCard(): Modifier {
    val touch = LocalTouch.current
    val st = remember { NsfwCardState() }
    val tr = rememberInfiniteTransition(label = "nsfwCardBeat")
    val beat = tr.animateFloat(0f, 1f, infiniteRepeatable(tween(1150, easing = LinearEasing)), label = "nsfwCardBeatPh")
    return Modifier
        .onGloballyPositioned { st.bounds = it.boundsInRoot() }
        .drawWithCache {
            val outline = Path().apply {
                addRoundRect(RoundRect(Rect(Offset.Zero, size), CornerRadius(26.dp.toPx())))
            }
            val wide = Stroke(width = 10.dp.toPx())
            val mid = Stroke(width = 5.dp.toPx())
            val thin = Stroke(width = 1.2.dp.toPx())
            val ring = Stroke(width = 2.dp.toPx())
            val popRise = 30.dp.toPx()
            val popSize = 10.dp.toPx()
            onDrawWithContent {
                // Décalage par carte pour que toutes ne battent pas exactement ensemble.
                val b = nsfwBeat((beat.value + st.seed * 0.15f) % 1f)
                drawPath(outline, NsfwPink, alpha = 0.04f + 0.10f * b, style = wide)
                drawPath(outline, NsfwPink, alpha = 0.07f + 0.13f * b, style = mid)
                drawContent()
                drawPath(outline, lerp(NsfwPink, Color.White, 0.25f * b), alpha = 0.22f + 0.45f * b, style = thin)

                st.nsfwNewTaps(touch) { p ->
                    val bd = st.bounds
                    if (bd.contains(p)) {
                        val k = st.popNext
                        st.popNext = (k + 1) % 3
                        st.popX[k] = p.x - bd.left
                        st.popY[k] = p.y - bd.top
                        st.popT[k] = SystemClock.uptimeMillis()
                    }
                }
                val nowMs = SystemClock.uptimeMillis()
                for (k in 0 until 3) {
                    if (st.popT[k] == 0L) continue
                    val age = nowMs - st.popT[k]
                    if (age > 900L) continue
                    val p = age / 900f
                    val a = if (p < 0.6f) 1f else (1f - p) / 0.4f
                    drawCircle(
                        NsfwPink, radius = popSize * (0.6f + 2.6f * p), center = Offset(st.popX[k], st.popY[k]),
                        alpha = (1f - p) * 0.4f, style = ring,
                    )
                    nsfwHeartAt(
                        st.popX[k], st.popY[k] - p * popRise, popSize * nsfwBack((p / 0.3f).coerceAtMost(1f)),
                        sin(p * 10f) * 12f, NsfwPink, a, true,
                    )
                }
            }
        }
}

/** Armpit : buée légère sur la carte, qui s'efface là où passe le doigt (et revient doucement). */
@Composable
private fun nsfwArmpitCard(): Modifier {
    val touch = LocalTouch.current
    val st = remember { NsfwCardState() }
    val tick = remember { mutableLongStateOf(0L) }
    // Redessine à chaque frame seulement tant qu'une trace s'efface.
    LaunchedEffect(st) {
        while (true) withFrameNanos { if (SystemClock.uptimeMillis() < st.activeUntil) tick.longValue = it }
    }
    return Modifier
        .onGloballyPositioned { st.bounds = it.boundsInRoot() }
        .drawWithCache {
            val rad = CornerRadius(26.dp.toPx())
            val fog = Brush.verticalGradient(
                listOf(NsfwCream.copy(alpha = 0.09f), NsfwPeach.copy(alpha = 0.04f), NsfwCream.copy(alpha = 0.07f)),
            )
            val layerPaint = Paint()
            val wipeR = 26.dp.toPx()
            val gap = 5.dp.toPx()
            val dotUnit = 1.dp.toPx()
            onDrawWithContent {
                drawContent()
                // Lecture de l'horloge locale : abonne ce dessin aux frames pendant l'effacement.
                val nowMs = if (tick.longValue >= 0L) SystemClock.uptimeMillis() else 0L
                val p = touch.pos
                val bd = st.bounds
                if (touch.down && p != null && bd.contains(p)) {
                    val lx = p.x - bd.left
                    val ly = p.y - bd.top
                    val ddx = lx - st.lastX
                    val ddy = ly - st.lastY
                    if (ddx * ddx + ddy * ddy > gap * gap) {
                        val k = st.tNext
                        st.tNext = (k + 1) % 24
                        st.tx[k] = lx
                        st.ty[k] = ly
                        st.tt[k] = nowMs
                        st.lastX = lx
                        st.lastY = ly
                        st.activeUntil = nowMs + 3200L
                    }
                }
                val wiping = nowMs < st.activeUntil
                if (wiping) drawIntoCanvas { it.saveLayer(Rect(Offset.Zero, size), layerPaint) }
                drawRoundRect(fog, cornerRadius = rad)
                for (k in 0 until 10) {
                    val cx = (0.06f + 0.88f * st.dots[k * 2]) * size.width
                    val cy = (0.08f + 0.84f * st.dots[k * 2 + 1]) * size.height
                    drawCircle(
                        Color.White, radius = (1.2f + st.dots[(k + 3) % 20] * 1.6f) * dotUnit,
                        center = Offset(cx, cy), alpha = 0.10f,
                    )
                }
                if (wiping) {
                    for (k in 0 until 24) {
                        if (st.tt[k] == 0L) continue
                        val age = nowMs - st.tt[k]
                        if (age >= 3000L) continue
                        val a = 1f - age / 3000f
                        withTransform({
                            translate(st.tx[k], st.ty[k])
                            scale(wipeR, wipeR, Offset.Zero)
                        }) {
                            drawCircle(nsfwWipeBrush, radius = 1f, center = Offset.Zero, alpha = a, blendMode = BlendMode.DstOut)
                        }
                    }
                    drawIntoCanvas { it.restore() }
                }
            }
        }
}

/** Feet : petites empreintes discrètes qui traversent le coin bas-droit de la carte. */
@Composable
private fun nsfwFeetCard(): Modifier {
    val st = remember { NsfwCardState() }
    val tr = rememberInfiniteTransition(label = "nsfwFeetCard")
    val ph = tr.animateFloat(0f, 1f, infiniteRepeatable(tween(8000, easing = LinearEasing)), label = "nsfwFeetCardPh")
    return Modifier.drawWithCache {
        val outline = Path().apply {
            addRoundRect(RoundRect(Rect(Offset.Zero, size), CornerRadius(26.dp.toPx())))
        }
        val unit = 5.dp.toPx()
        val step = 15.dp.toPx()
        val off = 4.dp.toPx()
        val dirx = 0.8f
        val diry = -0.6f
        val sx = size.width - 82.dp.toPx()
        val sy = size.height + 6.dp.toPx()
        val ang = atan2(dirx, -diry) * NSFW_DEG
        onDrawWithContent {
            drawContent()
            val local = (ph.value + st.seed) % 1f
            if (local <= 0.62f) {
                clipPath(outline) {
                    for (i in 0 until 7) {
                        val age = local - i * 0.05f
                        if (age < 0f) continue
                        val a = 0.22f * (1f - age / 0.3f).coerceIn(0f, 1f) * (age / 0.02f).coerceAtMost(1f)
                        if (a <= 0f) continue
                        val side = if (i % 2 == 0) 1f else -1f
                        // à droite du sens de marche : (-diry, dirx)
                        val x = sx + dirx * step * i - diry * off * side
                        val y = sy + diry * step * i + dirx * off * side
                        nsfwFootAt(x, y, unit, side, ang, NsfwRose, a, false)
                    }
                }
            }
        }
    }
}

// =====================================================================
// En-têtes (carte de la moyenne)
// =====================================================================

/** Hentai : grand cœur lumineux qui bat derrière le chiffre, petits cœurs en orbite. */
@Composable
private fun NsfwHentaiHeader(r: Releve, modifier: Modifier) {
    val clock = rememberNsfwClock()
    val st = remember { NsfwSimBase() }
    // Plus la moyenne est haute, plus le cœur bat vite.
    val m = r.moyenne?.numeric
    val period = 1.25f - ((m ?: 10.0).toFloat() / 20f).coerceIn(0f, 1f) * 0.45f
    Spacer(
        modifier.drawWithCache {
            val w = size.width
            val h = size.height
            val cx = min(96.dp.toPx(), w * 0.32f)
            val cy = h * 0.42f
            val rr = min(h * 0.33f, 92.dp.toPx()).coerceAtLeast(1f)
            val glow = Brush.radialGradient(
                listOf(NsfwPink.copy(alpha = 0.30f), NsfwViolet.copy(alpha = 0.10f), Color.Transparent),
                center = Offset(cx, cy), radius = rr * 1.9f,
            )
            val grad = Brush.linearGradient(listOf(NsfwPink, NsfwViolet, NsfwPink), start = Offset(-1f, -1f), end = Offset(1f, 1f))
            val sparkle = FloatArray(30) { Random.nextFloat() }
            val sparkColor = lerp(Color.White, NsfwPink, 0.3f)
            val dp1 = 1.dp.toPx()
            onDrawBehind {
                st.tick(clock.longValue)
                val t = st.t
                val ph = (t % period) / period
                val b = nsfwBeat(ph)
                drawCircle(glow, radius = rr * 1.9f, center = Offset(cx, cy), alpha = 0.55f + 0.45f * b)
                val sc = rr * (1f + 0.07f * b)
                // Écho qui s'éloigne à chaque battement
                val e = sc * (1f + ph * 0.6f)
                withTransform({
                    translate(cx, cy)
                    scale(e, e, Offset.Zero)
                }) {
                    drawPath(nsfwHeart, NsfwPink, alpha = (1f - ph) * 0.22f, style = Stroke(width = 2f * dp1 / e))
                }
                withTransform({
                    translate(cx, cy)
                    scale(sc, sc, Offset.Zero)
                }) {
                    drawPath(nsfwHeart, NsfwPink, alpha = 0.10f + 0.12f * b, style = Stroke(width = 16f * dp1 / sc))
                    drawPath(nsfwHeart, grad, alpha = 0.45f + 0.35f * b, style = Stroke(width = 4f * dp1 / sc))
                    drawPath(nsfwHeart, Color.White, alpha = 0.18f + 0.4f * b, style = Stroke(width = 1.2f * dp1 / sc))
                }
                // Cœurs en orbite (pseudo 3D : plus gros et plus vifs devant)
                for (i in 0 until 7) {
                    val a = t * 0.8f + i * NSFW_TAU / 7f
                    val depth = (sin(a) + 1f) / 2f
                    val ox = cx + cos(a) * rr * 1.6f
                    val oy = cy - 0.1f * rr + sin(a) * rr * 0.45f + cos(a) * rr * 0.22f
                    nsfwHeartAt(
                        ox, oy, (4f + 5f * depth) * dp1, cos(a) * 20f,
                        lerp(NsfwPink, NsfwViolet, i / 6f), 0.3f + 0.5f * depth, true,
                    )
                }
                // Paillettes
                for (i in 0 until 10) {
                    val k = sparkle[i * 3 + 2]
                    val tw = sin(t * (1.5f + k * 2f) + i * 1.7f)
                    if (tw <= 0.4f) continue
                    val a = (tw - 0.4f) / 0.6f
                    nsfwSparkle(sparkle[i * 3] * w, sparkle[i * 3 + 1] * h, (3f + 3f * k) * dp1 * a, sparkColor, a * 0.7f)
                }
            }
        },
    )
}

/** Armpit : vapeur chaude qui monte derrière le chiffre + ondes de chaleur. */
@Composable
private fun NsfwArmpitHeader(modifier: Modifier) {
    val clock = rememberNsfwClock()
    val st = remember { NsfwSimBase() }
    Spacer(
        modifier.drawWithCache {
            val w = size.width
            val h = size.height
            val d = density
            val cx = min(90.dp.toPx(), w * 0.3f)
            val cy = h * 0.42f
            val glowR = 150.dp.toPx()
            val glow = Brush.radialGradient(
                listOf(NsfwWarm.copy(alpha = 0.22f), NsfwPeach.copy(alpha = 0.07f), Color.Transparent),
                center = Offset(cx, cy), radius = glowR,
            )
            val line = Path()
            val stepX = 10.dp.toPx()
            val lineStroke = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round)
            onDrawBehind {
                st.tick(clock.longValue)
                val t = st.t
                drawCircle(glow, radius = glowR, center = Offset(cx, cy))
                // Vapeur
                for (i in 0 until 9) {
                    val u = (t * 0.11f + i / 9f) % 1f
                    val baseX = cx - 50f * d + ((i * 37) % 9) / 9f * 220f * d
                    val x = baseX + sin(t * 0.6f + i * 1.3f) * 14f * d * (0.4f + u)
                    val y = h * (1.02f - u * 1.05f)
                    val rad = (24f + 70f * u) * d
                    val a = sin(u * NSFW_PI) * 0.12f
                    for (k in 0 until 2) {
                        val ang = i * 1.7f + k * 2.6f + t * 0.2f
                        nsfwSteamBlob(x + cos(ang) * rad * 0.35f, y + sin(ang) * rad * 0.25f, rad * (0.7f + 0.15f * k), a)
                    }
                }
                // Ondes de chaleur (lignes sinusoïdales translucides qui ondulent)
                for (k in 0 until 6) {
                    line.reset()
                    val y0 = h * (0.12f + k * 0.15f)
                    var x = 0f
                    var first = true
                    while (x <= w + stepX) {
                        val amp = (2f + 2.5f * (0.5f + 0.5f * sin(t * 0.9f + k * 1.3f + x / w * 4f))) * d
                        val y = y0 + sin(x / d * 0.05f - t * 2.4f + k * 0.9f) * amp
                        if (first) {
                            line.moveTo(x, y)
                            first = false
                        } else {
                            line.lineTo(x, y)
                        }
                        x += stepX
                    }
                    drawPath(line, NsfwPeach, alpha = 0.06f + 0.05f * (0.5f + 0.5f * sin(t * 1.3f + k)), style = lineStroke)
                }
            }
        },
    )
}

/** Feet : chemin d'empreintes en arc qui mène au chiffre. */
@Composable
private fun NsfwFeetHeader(modifier: Modifier) {
    val clock = rememberNsfwClock()
    val st = remember { NsfwSimBase() }
    Spacer(
        modifier.drawWithCache {
            val w = size.width
            val h = size.height
            val d = density
            val cx = min(90.dp.toPx(), w * 0.3f)
            val cy = h * 0.42f
            val glowR = 120.dp.toPx()
            val glow = Brush.radialGradient(
                listOf(NsfwRose.copy(alpha = 0.16f), NsfwCoral.copy(alpha = 0.05f), Color.Transparent),
                center = Offset(cx, cy), radius = glowR,
            )
            // Arc (Bézier quadratique) : du coin bas-droit vers la droite du chiffre.
            val p0x = w - 24f * d
            val p0y = h - 18f * d
            val p1x = w * 0.55f
            val p1y = h * 0.98f
            val p2x = min(w * 0.5f, 180f * d)
            val p2y = h * 0.52f
            val n = 10
            val xs = FloatArray(n)
            val ys = FloatArray(n)
            val angs = FloatArray(n)
            for (i in 0 until n) {
                val u = i / (n - 1f)
                val v = 1f - u
                val bx = v * v * p0x + 2f * v * u * p1x + u * u * p2x
                val by = v * v * p0y + 2f * v * u * p1y + u * u * p2y
                var tx = 2f * v * (p1x - p0x) + 2f * u * (p2x - p1x)
                var ty = 2f * v * (p1y - p0y) + 2f * u * (p2y - p1y)
                val tl = sqrt(tx * tx + ty * ty).coerceAtLeast(0.001f)
                tx /= tl
                ty /= tl
                val side = if (i % 2 == 0) 1f else -1f
                xs[i] = bx - ty * 7f * d * side
                ys[i] = by + tx * 7f * d * side
                angs[i] = atan2(tx, -ty) * NSFW_DEG
            }
            val unit = 11f * d
            onDrawBehind {
                st.tick(clock.longValue)
                val c = st.t % 6f
                drawCircle(glow, radius = glowR, center = Offset(cx, cy))
                val fade = if (c > 4.8f) ((6f - c) / 1.2f).coerceIn(0f, 1f) else 1f
                for (i in 0 until n) {
                    val side = if (i % 2 == 0) 1f else -1f
                    val age = c - (0.3f + i * 0.32f)
                    // trace fantôme permanente + pas qui « s'impriment » un à un
                    nsfwFootAt(xs[i], ys[i], unit, side, angs[i], NsfwRose, 0.07f, false)
                    if (age >= 0f) {
                        val a = 0.42f * (age / 0.15f).coerceAtMost(1f) * fade
                        val sc = unit * nsfwBack((age / 0.3f).coerceAtMost(1f)).coerceAtLeast(0f)
                        nsfwFootAt(xs[i], ys[i], sc, side, angs[i], NsfwRose, a, false)
                    }
                }
                // Petit cœur au bout du chemin
                val endAge = c - (0.3f + n * 0.32f)
                if (endAge >= 0f) {
                    val hs = 8f * d * nsfwBack((endAge / 0.35f).coerceAtMost(1f)).coerceAtLeast(0f)
                    nsfwHeartAt(p2x + 14f * d, p2y - 22f * d - endAge * 6f * d, hs, -12f, NsfwRose, 0.6f * fade, true)
                }
            }
        },
    )
}
