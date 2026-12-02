package fr.scodocprime.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.animation.core.animateFloat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.scodocprime.app.data.NoteVal
import fr.scodocprime.app.data.toD

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = modifier.padding(top = 12.dp, start = 4.dp),
    )
}

@Composable
fun ErrorCard(msg: String) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Warning, null, tint = MaterialTheme.colorScheme.onErrorContainer)
            Spacer(Modifier.width(12.dp))
            Text(msg, color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
fun InfoCard(msg: String) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Info, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(12.dp))
            Text(msg, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
fun NewBadge() {
    Surface(color = MaterialTheme.colorScheme.primary, shape = RoundedCornerShape(50)) {
        Text(
            if (LocalKawaii.current) "NYAA NEW ✨" else "NOUVEAU", color = MaterialTheme.colorScheme.onPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}

/** Pastille colorée avec la note. */
@Composable
fun NotePill(value: String?, real: Boolean, big: Boolean = false) {
    val v = value.toD()
    val c = if (real) noteColor(v) else MaterialTheme.colorScheme.outline
    Box(
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(c.copy(alpha = 0.15f))
            .padding(horizontal = if (big) 16.dp else 12.dp, vertical = if (big) 8.dp else 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        val emoji = if (!LocalKawaii.current || !real) "" else when {
            v == null -> " 🤔"
            v >= 14 -> " ✨"
            v >= 10 -> " 💖"
            else -> " 💀"
        }
        Text(if (real) fmt(value) + emoji else "—", color = c, fontWeight = FontWeight.Black, fontSize = if (big) 26.sp else 18.sp)
    }
}

/** Barre 0–20 : plage min–max de la promo, trait = moyenne promo, point = ta note. */
@Composable
fun PromoBar(note: NoteVal, modifier: Modifier = Modifier) {
    val mine = note.numeric ?: return
    val min = note.min.toD()
    val max = note.max.toD()
    val moy = note.moy.toD()
    val track = MaterialTheme.colorScheme.surfaceVariant
    val range = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
    val moyC = MaterialTheme.colorScheme.onSurface
    val dot = noteColor(mine)
    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().height(18.dp)) {
            val y = size.height / 2
            fun x(v: Double) = (v.coerceIn(0.0, 20.0) / 20.0 * size.width).toFloat()
            drawLine(track, Offset(0f, y), Offset(size.width, y), strokeWidth = 8f, cap = StrokeCap.Round)
            if (min != null && max != null) {
                drawLine(range, Offset(x(min), y), Offset(x(max), y), strokeWidth = 8f, cap = StrokeCap.Round)
            }
            if (moy != null) {
                drawLine(moyC, Offset(x(moy), y - 14f), Offset(x(moy), y + 14f), strokeWidth = 4f, cap = StrokeCap.Round)
            }
            drawCircle(Color.White, radius = 13f, center = Offset(x(mine), y))
            drawCircle(dot, radius = 10f, center = Offset(x(mine), y))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("0", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val parts = listOfNotNull(min?.let { "min ${fmt(it)}" }, moy?.let { "moy ${fmt(it)}" }, max?.let { "max ${fmt(it)}" })
            if (parts.isNotEmpty()) {
                Text(parts.joinToString(" · "), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("20", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

fun parseColor(c: String?, fallback: Color): Color = try {
    if (c == null) fallback else Color(android.graphics.Color.parseColor(c.trim()))
} catch (_: Exception) {
    fallback
}

/** Date relative lisible ("à l'instant", "il y a 3 h", "12/11"). */
fun relTime(ts: Long): String {
    val d = System.currentTimeMillis() - ts
    return when {
        d < 60_000 -> "à l'instant"
        d < 3_600_000 -> "il y a ${d / 60_000} min"
        d < 86_400_000 -> "il y a ${d / 3_600_000} h"
        d < 7 * 86_400_000L -> "il y a ${d / 86_400_000} j"
        else -> java.text.SimpleDateFormat("dd/MM", java.util.Locale.FRANCE).format(java.util.Date(ts))
    }
}

/** Histogramme de la répartition des notes (une colonne par point, 0 à 20), ta colonne en couleur. */
@Composable
fun Histogram(bins: List<Int>, mine: Double?, modifier: Modifier = Modifier) {
    val total = bins.sum()
    if (total <= 0) return
    val maxC = (bins.maxOrNull() ?: 1).coerceAtLeast(1)
    val n = bins.size
    val myIdx = mine?.toInt()?.coerceIn(0, n - 1)
    val base = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
    val hi = noteColor(mine)
    val axis = MaterialTheme.colorScheme.outlineVariant
    val kawaii = LocalKawaii.current
    Column(modifier) {
        Text(
            if (kawaii) "Répartition de la promo-chan ($total) (・ω・)" else "Répartition de la promo ($total notes)",
            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        Canvas(Modifier.fillMaxWidth().height(80.dp)) {
            val gap = 3f
            val w = size.width / n
            bins.forEachIndexed { i, c ->
                if (c > 0) {
                    val h = (c.toFloat() / maxC) * (size.height - 4f)
                    drawRoundRect(
                        color = if (i == myIdx) hi else base,
                        topLeft = Offset(i * w + gap / 2, size.height - h),
                        size = androidx.compose.ui.geometry.Size(w - gap, h),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(4f, 4f),
                    )
                }
            }
            drawLine(axis, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 2f)
            // Repère à 10/20
            val x10 = if (n == 21) w * 10 else size.width / 2
            drawLine(axis, Offset(x10, 0f), Offset(x10, size.height), strokeWidth = 2f,
                pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("0", "5", "10", "15", "20").forEach {
                Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (myIdx != null) {
            val below = bins.take(myIdx).sum()
            val pct = (below * 100.0 / total).toInt()
            Text(
                if (kawaii) "T'es devant $pct % de la promo, sugoi~" else "Tu fais mieux qu'au moins $pct % de la promo",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Paillettes / cœurs qui flottent (thème kawaii). */
@Composable
fun Sparkles(modifier: Modifier = Modifier) {
    val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "sparkles")
    val phase by t.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            androidx.compose.animation.core.tween(4000, easing = androidx.compose.animation.core.LinearEasing),
        ),
        label = "phase",
    )
    val seeds = androidx.compose.runtime.remember { List(14) { Triple(Math.random().toFloat(), Math.random().toFloat(), Math.random().toFloat()) } }
    Canvas(modifier) {
        seeds.forEach { (x, y0, s) ->
            val y = ((y0 - phase * (0.5f + s)) % 1f + 1f) % 1f
            val cx = x * size.width
            val cy = y * size.height
            val r = 4f + s * 8f
            val a = (0.35f + 0.5f * kotlin.math.sin((phase + s) * 6.283f).let { kotlin.math.abs(it) })
            if (s > 0.5f) {
                // étoile à 4 branches
                val p = androidx.compose.ui.graphics.Path().apply {
                    moveTo(cx, cy - r * 1.6f); lineTo(cx + r * 0.4f, cy - r * 0.4f); lineTo(cx + r * 1.6f, cy)
                    lineTo(cx + r * 0.4f, cy + r * 0.4f); lineTo(cx, cy + r * 1.6f); lineTo(cx - r * 0.4f, cy + r * 0.4f)
                    lineTo(cx - r * 1.6f, cy); lineTo(cx - r * 0.4f, cy - r * 0.4f); close()
                }
                drawPath(p, Color(0xFFFFF59D).copy(alpha = a))
            } else {
                drawCircle(Color.White.copy(alpha = a), radius = r * 0.6f, center = Offset(cx, cy))
            }
        }
    }
}
