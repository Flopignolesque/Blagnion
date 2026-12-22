package fr.scodocprime.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.ui.graphics.luminance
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
    AppCard(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Warning, null, tint = MaterialTheme.colorScheme.onErrorContainer)
            Spacer(Modifier.width(12.dp))
            Text(msg, color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
fun SessionBanner(problem: String, onReconnect: () -> Unit) {
    AppCard(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
        Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Warning, null, tint = MaterialTheme.colorScheme.onErrorContainer)
            Spacer(Modifier.width(12.dp))
            Text(problem, color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            androidx.compose.material3.TextButton(onClick = onReconnect) { Text("Se reconnecter") }
        }
    }
}

@Composable
fun InfoCard(msg: String) {
    AppCard(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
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
            LocalAppTheme.current.vocab.newBadge, color = MaterialTheme.colorScheme.onPrimary, fontSize = 10.sp,
            fontWeight = FontWeight.Bold, maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}

@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    colors: androidx.compose.material3.CardColors = CardDefaults.cardColors(),
    border: androidx.compose.foundation.BorderStroke? = null,
    spectrum: Int? = null,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    val spec = LocalAppTheme.current
    if (spec.card == CardKind.Glass && MaterialTheme.colorScheme.run { colors.containerColor == surfaceContainerHighest || colors.containerColor == secondaryContainer }) {
        val order = LocalSpectrumOrder.current
        val index = spectrum ?: LocalCardSlot.current ?: androidx.compose.runtime.saveable.rememberSaveable { order.next++ }
        androidx.compose.runtime.CompositionLocalProvider(LocalCardColor provides cardColor(index)) {
            Card(
                modifier = modifier.then(legendCardModifier(spec.id)),
                colors = colors.copy(containerColor = androidx.compose.ui.graphics.Color.Transparent), border = border, content = content,
            )
        }
        return
    }
    val fx = if (spec.legendary && spec.card != CardKind.Glass) legendCardModifier(spec.id) else Modifier
    Card(modifier = modifier.then(fx), colors = colors, border = border ?: themeBorder(), content = content)
}

@Composable
fun NotePill(value: String?, real: Boolean, big: Boolean = false, moy: String? = null) {
    val spec = LocalAppTheme.current
    val cs = MaterialTheme.colorScheme
    val v = value.toD()
    val c = if (real) noteColor(v) else cs.outline
    val fs = if (big) 26.sp else 18.sp
    val padH = if (big) 16.dp else 12.dp
    val padV = if (big) 8.dp else 6.dp
    val txt = if (real) fmt(value) else "—"

    @Composable
    fun plain(bg: androidx.compose.ui.graphics.Color, fg: androidx.compose.ui.graphics.Color, label: String,
              shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(12.dp),
              border: androidx.compose.foundation.BorderStroke? = null, mod: Modifier = Modifier) {
        Box(
            mod.clip(shape).background(bg)
                .then(if (border != null) Modifier.border(border, shape) else Modifier)
                .padding(horizontal = padH, vertical = padV),
            contentAlignment = Alignment.Center,
        ) { Text(label, color = fg, fontWeight = FontWeight.Black, fontSize = fs, maxLines = 1) }
    }

    if (!real) {
        plain(c.copy(alpha = 0.15f), c, "—")
        return
    }
    when (spec.pill) {
        Pill.Default -> plain(c.copy(alpha = 0.15f), c, txt)
        Pill.RedCircle -> {
            val red = androidx.compose.ui.graphics.Color(0xFFD32F2F)
            Box(
                Modifier.graphicsLayer { rotationZ = -6f }
                    .border(2.dp, red, androidx.compose.foundation.shape.CircleShape)
                    .padding(horizontal = padH, vertical = padV),
                contentAlignment = Alignment.Center,
            ) { Text("$txt/20", color = red, fontSize = fs, fontWeight = FontWeight.Bold, maxLines = 1) }
        }
        Pill.Terminal -> Text("[ $txt ]", color = c, fontSize = fs, fontWeight = FontWeight.Bold, maxLines = 1)
        Pill.Boxed -> plain(cs.onSurface, cs.surface, txt, RoundedCornerShape(0.dp))
        Pill.Scoreboard -> plain(
            androidx.compose.ui.graphics.Color(0xFF0A0A0A), cs.tertiary, txt, RoundedCornerShape(4.dp),
            androidx.compose.foundation.BorderStroke(2.dp, cs.tertiary),
        )
        Pill.Neon -> plain(c.copy(alpha = 0.12f), c, txt, RoundedCornerShape(50), androidx.compose.foundation.BorderStroke(2.dp, c))
        Pill.Mono -> plain(
            androidx.compose.ui.graphics.Color.Transparent, cs.onSurface, txt, RoundedCornerShape(0.dp),
            androidx.compose.foundation.BorderStroke(1.dp, cs.onSurface),
        )
        Pill.Ticker -> {
            val ref = moy.toD() ?: 10.0
            val up = (v ?: 0.0) >= ref
            val col = if (up) cs.primary else cs.tertiary
            val delta = v?.let { it - ref }
            val d = delta?.let { (if (it >= 0) "+" else "−") + fmt(kotlin.math.abs(it)) } ?: ""
            plain(col.copy(alpha = 0.15f), col, (if (up) "▲ " else "▼ ") + txt + if (big && d.isNotEmpty()) "  $d" else "",
                RoundedCornerShape(4.dp))
        }
        Pill.Weather -> {
            val w = when {
                v == null -> "🌫️"
                v >= 16 -> "☀️"
                v >= 12 -> "🌤️"
                v >= 10 -> "⛅"
                v >= 8 -> "🌧️"
                else -> "⛈️"
            }
            plain(c.copy(alpha = 0.15f), c, "$w $txt", RoundedCornerShape(50))
        }
        Pill.Emoji -> {
            val (hi, mid, lo) = spec.pillEmojis
            val e = when {
                v == null -> "🤔"
                v >= 14 -> hi
                v >= 10 -> mid
                else -> lo
            }
            plain(c.copy(alpha = 0.15f), c, "$txt $e", RoundedCornerShape(50))
        }
        Pill.Roman -> plain(cs.primaryContainer, cs.primary, v?.let { roman(it) } ?: txt, RoundedCornerShape(2.dp))
        Pill.Chip -> {
            val d = if (big) 64.dp else 48.dp
            Box(
                Modifier.size(d).clip(androidx.compose.foundation.shape.CircleShape).background(c)
                    .drawBehind {
                        val r = size.minDimension / 2
                        drawCircle(
                            androidx.compose.ui.graphics.Color.White, radius = r * 0.82f,
                            style = androidx.compose.ui.graphics.drawscope.Stroke(
                                width = r * 0.16f,
                                pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(r * 0.35f, r * 0.25f)),
                            ),
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(txt, color = androidx.compose.ui.graphics.Color.White, fontWeight = FontWeight.Black,
                    fontSize = if (big) 18.sp else 13.sp, maxLines = 1)
            }
        }
        Pill.Flower -> plain(cs.primaryContainer, cs.primary, "🌸 $txt", RoundedCornerShape(50))
        Pill.Bevel -> Box(
            Modifier.background(androidx.compose.ui.graphics.Color(0xFFC0C0C0))
                .drawBehind {
                    val w = 3f
                    drawRect(androidx.compose.ui.graphics.Color.White, size = androidx.compose.ui.geometry.Size(size.width, w))
                    drawRect(androidx.compose.ui.graphics.Color.White, size = androidx.compose.ui.geometry.Size(w, size.height))
                    drawRect(androidx.compose.ui.graphics.Color(0xFF404040), topLeft = Offset(0f, size.height - w), size = androidx.compose.ui.geometry.Size(size.width, w))
                    drawRect(androidx.compose.ui.graphics.Color(0xFF404040), topLeft = Offset(size.width - w, 0f), size = androidx.compose.ui.geometry.Size(w, size.height))
                }
                .padding(horizontal = padH, vertical = padV),
            contentAlignment = Alignment.Center,
        ) { Text(txt, color = if ((v ?: 0.0) < 10) androidx.compose.ui.graphics.Color(0xFF800000) else androidx.compose.ui.graphics.Color.Black, fontWeight = FontWeight.Bold, fontSize = fs) }
        Pill.PixelBox -> plain(cs.onSurface, cs.background.takeIf { it.alpha > 0f } ?: cs.surface, txt, RoundedCornerShape(0.dp),
            androidx.compose.foundation.BorderStroke(2.dp, cs.onSurface))
        Pill.Bubble -> {
            val d = if (big) 62.dp else 46.dp
            Box(
                Modifier.size(d).clip(androidx.compose.foundation.shape.CircleShape)
                    .background(androidx.compose.ui.graphics.Brush.radialGradient(listOf(c.copy(alpha = 0.15f), c.copy(alpha = 0.45f))))
                    .border(1.5.dp, androidx.compose.ui.graphics.Color.White.copy(alpha = 0.6f), androidx.compose.foundation.shape.CircleShape),
                contentAlignment = Alignment.Center,
            ) { Text(txt, color = androidx.compose.ui.graphics.Color.White, fontWeight = FontWeight.Black, fontSize = if (big) 18.sp else 13.sp) }
        }
        Pill.Gold -> plain(androidx.compose.ui.graphics.Color.Black, cs.primary, txt, RoundedCornerShape(2.dp),
            androidx.compose.foundation.BorderStroke(1.5.dp, cs.primary))
        Pill.Holo -> Box(
            Modifier.clip(RoundedCornerShape(50))
                .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(
                    androidx.compose.ui.graphics.Color(0xFFFFC2F0), androidx.compose.ui.graphics.Color(0xFFB2FFF2),
                    androidx.compose.ui.graphics.Color(0xFFE0E0FF), androidx.compose.ui.graphics.Color(0xFFFFF5B2),
                )))
                .padding(horizontal = padH, vertical = padV),
            contentAlignment = Alignment.Center,
        ) { Text(txt, color = androidx.compose.ui.graphics.Color(0xFF1A1A2E), fontWeight = FontWeight.Black, fontSize = fs) }
        Pill.Spectrum -> Box(
            Modifier.clip(RoundedCornerShape(50)).rainbowPill().padding(horizontal = padH, vertical = padV),
            contentAlignment = Alignment.Center,
        ) { Text(txt, color = rainbowPillInk(), fontWeight = FontWeight.Black, fontSize = fs, maxLines = 1) }
        Pill.Glitch -> Box(Modifier.padding(horizontal = 6.dp, vertical = 2.dp), contentAlignment = Alignment.Center) {
            Text(txt, color = androidx.compose.ui.graphics.Color(0xCCFF2BD6), fontSize = fs, fontWeight = FontWeight.Black,
                modifier = Modifier.offset(x = (-2).dp, y = 1.dp))
            Text(txt, color = androidx.compose.ui.graphics.Color(0xCC00F0FF), fontSize = fs, fontWeight = FontWeight.Black,
                modifier = Modifier.offset(x = 2.dp, y = (-1).dp))
            Text(txt, color = c, fontSize = fs, fontWeight = FontWeight.Black)
        }
    }
}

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

@Composable
fun Freshness(at: Long?, failed: Boolean, busy: Boolean = false) {
    if (busy) {
        val inf = androidx.compose.animation.core.rememberInfiniteTransition(label = "maj")
        val spin by inf.animateFloat(
            0f, 360f,
            androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(900, easing = androidx.compose.animation.core.LinearEasing)),
            label = "spin",
        )
        Row(Modifier.padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(LocalAppTheme.current.emoji, fontSize = 12.sp, modifier = Modifier.graphicsLayer { rotationZ = spin })
            Spacer(Modifier.width(4.dp))
            Text("Mise à jour…", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, maxLines = 1, softWrap = false)
        }
        return
    }
    if (at == null && !failed) return
    val now = fr.scodocprime.app.ui.edt.rememberNow()
    val red = if (androidx.compose.material3.LocalContentColor.current.luminance() > 0.5f) androidx.compose.ui.graphics.Color(0xFFFF4D45) else androidx.compose.ui.graphics.Color(0xFFC62020)
    val age = androidx.compose.runtime.remember(at, now) { at?.let { relTime(it) } }
    Text(
        listOfNotNull(if (failed) "Échec de la mise à jour" else "Mis à jour", age).joinToString("\n"),
        color = if (failed) red else MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = if (failed) FontWeight.Bold else FontWeight.Normal,
        fontSize = 11.sp, lineHeight = 13.sp, maxLines = 2, softWrap = false,
        modifier = Modifier.padding(start = 10.dp),
    )
}
