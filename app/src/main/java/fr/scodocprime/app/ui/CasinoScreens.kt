package fr.scodocprime.app.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.key
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.scodocprime.app.data.RouletteResult
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

// =====================================================================
// Section Casino (dans l'onglet Paris)
// =====================================================================

fun LazyListScope.casinoSection(vm: MainViewModel, ovm: OnlineViewModel) {
    item(key = "c_rl") {
        GameCard("🎡", "Roulette européenne", "Un seul zéro · numéro ×36 · douzaine/colonne ×3 · couleur, pair, manque/passe ×2") {
            vm.open(Route.Roulette)
        }
    }
    item(key = "c_bj") {
        GameCard("🃏", "Blackjack solo", "Toi contre le croupier · il tire jusqu'à 17 · blackjack payé 3 pour 2") {
            vm.open(Route.Blackjack)
        }
    }
    item(key = "c_tables") { SectionTitle("Tables de blackjack du groupe") }
    val g = ovm.group
    if (g == null) {
        item(key = "c_nog") { InfoCard("Rejoins un groupe (onglet Paris) pour jouer à plusieurs.") }
        return
    }
    items(g.tables, key = { "t" + it.id }) { t ->
        AppCard(Modifier.fillMaxWidth().clickable { vm.open(Route.Table(t.id)) }) {
            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Table de ${t.players.firstOrNull() ?: "?"}", fontWeight = FontWeight.Bold)
                    Text(
                        "${t.players.size}/4 joueurs · " + if (t.phase == "playing") "main en cours" else "on peut s'asseoir",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Text("Rejoindre ›", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            }
        }
    }
    item(key = "c_open") {
        OutlinedButton(onClick = { ovm.openTable { id -> vm.open(Route.Table(id)) } }, modifier = Modifier.fillMaxWidth()) {
            Text("Ouvrir une table (le groupe est prévenu)")
        }
    }
}

@Composable
private fun GameCard(emoji: String, title: String, sub: String, onClick: () -> Unit) {
    AppCard(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(emoji, fontSize = 36.sp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CasinoScaffold(vm: MainViewModel, ovm: OnlineViewModel, title: String, content: LazyListScope.() -> Unit) {
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(ovm.toast) { ovm.toast?.let { snackbar.showSnackbar(it); ovm.toast = null } }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = { IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour") } },
                actions = { Text(coins(ovm.balance), fontWeight = FontWeight.Black, modifier = Modifier.padding(end = 16.dp)) },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

// =====================================================================
// Roulette
// =====================================================================

/** Ordre des cases sur une roue européenne. */
private val WHEEL = listOf(0, 32, 15, 19, 4, 21, 2, 25, 17, 34, 6, 27, 13, 36, 11, 30, 8, 23, 10, 5, 24, 16, 33, 1, 20, 14, 31, 9, 22, 18, 29, 7, 28, 12, 35, 3, 26)
private val REDS = setOf(1, 3, 5, 7, 9, 12, 14, 16, 18, 19, 21, 23, 25, 27, 30, 32, 34, 36)
private val RED_C = Color(0xFFC62828)
private val BLACK_C = Color(0xFF1B1B1B)
private val GREEN_C = Color(0xFF1B8A3A)
private fun numColor(n: Int) = if (n == 0) GREEN_C else if (n in REDS) RED_C else BLACK_C

private data class RBet(val type: String, val value: Int?, val amount: Int, val label: String)

@Composable
fun RouletteScreen(vm: MainViewModel, ovm: OnlineViewModel) {
    val bets = remember { mutableStateListOf<RBet>() }
    var chip by remember { mutableIntStateOf(5) }
    var result by remember { mutableStateOf<RouletteResult?>(null) }
    var spinning by remember { mutableStateOf(false) }
    val rotation = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val total = bets.sumOf { it.amount }

    fun add(type: String, value: Int?, label: String) {
        if (total + chip > 150) {
            ovm.toast = "150 🪙 maximum par tour"
            return
        }
        val i = bets.indexOfFirst { it.type == type && it.value == value }
        if (i >= 0) bets[i] = bets[i].copy(amount = bets[i].amount + chip) else bets.add(RBet(type, value, chip, label))
    }

    CasinoScaffold(vm, ovm, "Roulette") {
        item {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                RouletteWheel(rotation.value, Modifier.size(260.dp))
            }
        }
        item {
            val r = result
            if (r != null && !spinning) {
                val win = r.payout - r.stake
                InfoCard(
                    "Le ${r.number} ${when (r.color) { "red" -> "rouge"; "black" -> "noir"; else -> "vert" }} ! " +
                        if (r.payout > 0) "Tu récupères ${coins(r.payout)} (${if (win >= 0) "+" else ""}$win)." else "Perdu (−${r.stake} 🪙).",
                )
            }
        }
        item {
            Column {
                Text("Jeton", fontWeight = FontWeight.Bold)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1, 5, 10, 25, 50).forEach { v -> FilterChip(selected = chip == v, onClick = { chip = v }, label = { Text(coins(v)) }) }
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    BetButton("Rouge", RED_C, Modifier.weight(1f)) { add("red", null, "Rouge") }
                    BetButton("Noir", BLACK_C, Modifier.weight(1f)) { add("black", null, "Noir") }
                    BetButton("Pair", null, Modifier.weight(1f)) { add("even", null, "Pair") }
                    BetButton("Impair", null, Modifier.weight(1f)) { add("odd", null, "Impair") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    BetButton("1–18", null, Modifier.weight(1f)) { add("low", null, "1–18") }
                    BetButton("19–36", null, Modifier.weight(1f)) { add("high", null, "19–36") }
                    (1..3).forEach { d -> BetButton("${d}e douz.", null, Modifier.weight(1f)) { add("dozen", d, "${d}e douzaine") } }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..3).forEach { c -> BetButton("Col. $c", null, Modifier.weight(1f)) { add("column", c, "Colonne $c") } }
                }
            }
        }
        item {
            // Tapis des numéros : 0 puis 12 lignes de 3
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                NumberCell(0, Modifier.fillMaxWidth()) { add("number", 0, "Numéro 0") }
                (0 until 12).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        (1..3).forEach { col ->
                            val n = row * 3 + col
                            NumberCell(n, Modifier.weight(1f)) { add("number", n, "Numéro $n") }
                        }
                    }
                }
            }
        }
        item {
            AppCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Text("Mises : ${coins(total)} / 150", fontWeight = FontWeight.Bold)
                    if (bets.isEmpty()) Text("Touche le tapis pour miser.", style = MaterialTheme.typography.bodySmall)
                    bets.forEach { b -> Text("• ${b.label} : ${coins(b.amount)}", style = MaterialTheme.typography.bodySmall) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                        Button(
                            onClick = {
                                val arr = JSONArray()
                                bets.forEach { b -> arr.put(JSONObject().put("type", b.type).put("amount", b.amount).apply { b.value?.let { put("value", it) } }) }
                                spinning = true
                                ovm.spin(arr, onFail = { spinning = false }) { r ->
                                    result = r
                                    scope.launch {
                                        val seg = 360f / 37
                                        val idx = WHEEL.indexOf(r.number)
                                        val wanted = ((-(idx * seg + seg / 2)) % 360 + 360) % 360
                                        val cur = rotation.value % 360
                                        val delta = ((wanted - cur) % 360 + 360) % 360
                                        rotation.animateTo(rotation.value + 360 * 5 + delta, tween(3500, easing = FastOutSlowInEasing))
                                        spinning = false
                                    }
                                }
                            },
                            enabled = bets.isNotEmpty() && !spinning && !ovm.busy && total <= ovm.balance,
                        ) { Text(if (spinning) "Ça tourne…" else "Lancer") }
                        TextButton(onClick = { bets.clear() }, enabled = !spinning) { Text("Effacer") }
                    }
                }
            }
        }
    }
}

@Composable
private fun BetButton(label: String, color: Color?, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(40.dp).clip(RoundedCornerShape(8.dp))
            .background(color ?: Color(0xFF14532D))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp) }
}

@Composable
private fun NumberCell(n: Int, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(34.dp).clip(RoundedCornerShape(4.dp)).background(numColor(n)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text("$n", color = Color.White, fontWeight = FontWeight.Bold) }
}

@Composable
private fun RouletteWheel(rotation: Float, modifier: Modifier) {
    val paint = remember {
        Paint().apply {
            color = android.graphics.Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
            isAntiAlias = true
        }
    }
    Canvas(modifier) {
        val r = size.minDimension / 2
        val c = Offset(size.width / 2, size.height / 2)
        val seg = 360f / 37
        rotate(rotation, c) {
            WHEEL.forEachIndexed { i, n ->
                drawArc(numColor(n), startAngle = -90f + i * seg, sweepAngle = seg, useCenter = true)
            }
            paint.textSize = r * 0.09f
            WHEEL.forEachIndexed { i, n ->
                val a = Math.toRadians((-90f + i * seg + seg / 2).toDouble())
                val tr = r * 0.85f
                drawContext.canvas.nativeCanvas.drawText(
                    "$n", (c.x + tr * cos(a)).toFloat(), (c.y + tr * sin(a)).toFloat() + paint.textSize / 3, paint,
                )
            }
            drawCircle(Color(0xFF6D4C1F), radius = r * 0.62f, center = c)
            drawCircle(Color(0xFFC9A13B), radius = r * 0.62f, center = c, style = androidx.compose.ui.graphics.drawscope.Stroke(4f))
        }
        drawCircle(Color(0xFFC9A13B), radius = r, center = c, style = androidx.compose.ui.graphics.drawscope.Stroke(6f))
        // Flèche fixe en haut
        val p = Path().apply {
            moveTo(c.x - 14f, 0f)
            lineTo(c.x + 14f, 0f)
            lineTo(c.x, 30f)
            close()
        }
        drawPath(p, Color.White)
    }
}

// =====================================================================
// Cartes
// =====================================================================

private val FELT_LIGHT = Color(0xFF1F8A4C)
private val FELT_DARK = Color(0xFF0A3D22)
private val GOLD = Color(0xFFE2B84B)
private val CARD_W = 60.dp
private val CARD_H = 86.dp

private fun cardParts(label: String): Pair<String, String> {
    val suit = label.takeLast(1)
    return label.dropLast(1) to suit
}

/** Une carte réaliste : coins, gros symbole central, dos à motif, distribution + retournement animés. */
@Composable
fun PlayingCard(label: String, modifier: Modifier = Modifier, dealDelay: Int = 0) {
    val hidden = label == "?"
    // Distribution : la carte glisse depuis le sabot (en haut à droite) en tournant légèrement.
    val deal = remember { Animatable(0f) }
    LaunchedEffect(Unit) { deal.animateTo(1f, tween(380, delayMillis = dealDelay, easing = FastOutSlowInEasing)) }
    // Retournement : quand la carte cachée devient visible, elle pivote.
    val flip = remember { Animatable(if (hidden) 180f else 0f) }
    LaunchedEffect(hidden) { flip.animateTo(if (hidden) 180f else 0f, tween(450, easing = FastOutSlowInEasing)) }
    val d = deal.value
    val showBack = flip.value > 90f
    Box(
        modifier.size(CARD_W, CARD_H)
            .graphicsLayer {
                translationX = (1f - d) * 260f
                translationY = (1f - d) * -320f
                rotationZ = (1f - d) * 25f
                alpha = d.coerceIn(0f, 1f)
                rotationY = flip.value
                cameraDistance = 14f * density
                shadowElevation = 10f
                shape = RoundedCornerShape(8.dp)
                clip = true
            },
    ) {
        if (showBack) CardBack(Modifier.fillMaxSize().graphicsLayer { rotationY = 180f }) else CardFace(label)
    }
}

@Composable
private fun CardFace(label: String) {
    val (rank, suit) = cardParts(label)
    val red = suit == "♥" || suit == "♦"
    val ink = if (red) Color(0xFFD32F2F) else Color(0xFF151515)
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.White, Color(0xFFF4F1EA)))).border(1.dp, Color(0x22000000), RoundedCornerShape(8.dp))) {
        Column(Modifier.align(Alignment.TopStart).padding(start = 4.dp, top = 2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(rank, color = ink, fontWeight = FontWeight.Black, fontSize = 15.sp, lineHeight = 15.sp)
            Text(suit, color = ink, fontSize = 11.sp, lineHeight = 11.sp)
        }
        Column(
            Modifier.align(Alignment.BottomEnd).padding(end = 4.dp, bottom = 2.dp).graphicsLayer { rotationZ = 180f },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(rank, color = ink, fontWeight = FontWeight.Black, fontSize = 15.sp, lineHeight = 15.sp)
            Text(suit, color = ink, fontSize = 11.sp, lineHeight = 11.sp)
        }
        if (rank in setOf("J", "Q", "K", "V", "D", "R")) {
            Box(
                Modifier.align(Alignment.Center).size(30.dp, 44.dp).clip(RoundedCornerShape(4.dp))
                    .background(Brush.verticalGradient(listOf(ink.copy(alpha = 0.12f), GOLD.copy(alpha = 0.35f))))
                    .border(1.dp, ink.copy(alpha = 0.5f), RoundedCornerShape(4.dp)),
                contentAlignment = Alignment.Center,
            ) { Text(rank + "\n" + suit, color = ink, fontWeight = FontWeight.Black, fontSize = 13.sp, lineHeight = 14.sp, textAlign = TextAlign.Center) }
        } else {
            Text(suit, color = ink, fontSize = if (rank == "A") 38.sp else 30.sp, modifier = Modifier.align(Alignment.Center))
        }
    }
}

@Composable
private fun CardBack(modifier: Modifier) {
    Canvas(modifier) {
        drawRect(Brush.linearGradient(listOf(Color(0xFF8E1B2C), Color(0xFF4A0A16))))
        val step = 9.dp.toPx()
        var x = -size.height
        while (x < size.width) {
            drawLine(Color(0x33FFFFFF), Offset(x, 0f), Offset(x + size.height, size.height), 1.5f)
            drawLine(Color(0x33FFFFFF), Offset(x + size.height, 0f), Offset(x, size.height), 1.5f)
            x += step
        }
        val m = 4.dp.toPx()
        drawRoundRect(GOLD, Offset(m, m), androidx.compose.ui.geometry.Size(size.width - 2 * m, size.height - 2 * m),
            androidx.compose.ui.geometry.CornerRadius(5.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(1.5f))
        drawCircle(GOLD.copy(alpha = 0.8f), radius = size.minDimension * 0.18f, center = center, style = androidx.compose.ui.graphics.drawscope.Stroke(2f))
    }
}

/** Main en éventail : les cartes se chevauchent et s'inclinent légèrement. */
@Composable
private fun Hand(title: String, cards: List<String>, value: Int?, active: Boolean = false, small: Boolean = false) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = Color.White.copy(alpha = 0.9f), fontWeight = FontWeight.Bold, fontSize = if (small) 13.sp else 15.sp)
            if (value != null && cards.isNotEmpty()) {
                Spacer(Modifier.width(8.dp))
                val bust = value > 21
                Text(
                    "$value", color = if (bust) Color.White else Color(0xFF1A1A1A), fontWeight = FontWeight.Black, fontSize = 14.sp,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(if (bust) Color(0xFFD32F2F) else if (value == 21) GOLD else Color.White)
                        .padding(horizontal = 10.dp, vertical = 2.dp),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        val n = cards.size
        val step = if (small) 26.dp else 34.dp
        Box(
            Modifier.height(CARD_H + 10.dp).width(CARD_W + step * maxOf(0, n - 1))
                .then(if (active) Modifier.border(2.dp, GOLD.copy(alpha = 0.0f), RoundedCornerShape(10.dp)) else Modifier),
        ) {
            cards.forEachIndexed { i, c ->
                key(i) {
                    val tilt = (i - (n - 1) / 2f) * 4f
                    PlayingCard(
                        c, dealDelay = 0,
                        modifier = Modifier.offset(x = step * i, y = (kotlin.math.abs(i - (n - 1) / 2f) * 2).dp).graphicsLayer { rotationZ = tilt },
                    )
                }
            }
        }
    }
}

/** Le tapis : feutre vert en dégradé, liseré doré, règles écrites et sabot. */
@Composable
private fun Felt(content: @Composable () -> Unit) {
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 120.dp, bottomEnd = 120.dp))
            .background(Brush.radialGradient(listOf(FELT_LIGHT, FELT_DARK), radius = 900f))
            .border(3.dp, Brush.verticalGradient(listOf(GOLD, Color(0xFF8A6A1E))), RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 120.dp, bottomEnd = 120.dp))
            .padding(horizontal = 12.dp, vertical = 16.dp),
    ) {
        // Sabot
        Box(
            Modifier.align(Alignment.TopEnd).size(34.dp, 46.dp).clip(RoundedCornerShape(6.dp))
                .background(Color(0xFF2B1A10)).border(1.dp, GOLD.copy(alpha = 0.6f), RoundedCornerShape(6.dp)),
        ) { CardBack(Modifier.padding(4.dp).fillMaxSize().clip(RoundedCornerShape(3.dp))) }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxWidth()) {
            content()
        }
    }
}

@Composable
private fun TableRules() {
    Text(
        "BLACKJACK PAYÉ 3 POUR 2\nLe croupier tire jusqu'à 16 et s'arrête à 17",
        color = GOLD.copy(alpha = 0.85f), fontSize = 10.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, letterSpacing = 1.sp, lineHeight = 13.sp,
    )
}

private fun outcomeText(outcome: String?, payout: Int?, bet: Int): String = when (outcome) {
    "blackjack" -> "BLACKJACK ! +${(payout ?: 0) - bet} 🪙"
    "win" -> "GAGNÉ ! +${(payout ?: 0) - bet} 🪙"
    "push" -> "ÉGALITÉ · mise rendue"
    "bust" -> "SAUTÉ ! −$bet 🪙"
    "lose" -> "PERDU · −$bet 🪙"
    else -> ""
}

/** Bannière de résultat qui pop. */
@Composable
private fun ResultBanner(outcome: String?, payout: Int?, bet: Int) {
    if (outcome == null) return
    val sc = remember(outcome) { Animatable(0.3f) }
    LaunchedEffect(outcome) { sc.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.45f, stiffness = 300f)) }
    val good = outcome == "win" || outcome == "blackjack"
    val bg = when {
        outcome == "blackjack" -> Brush.horizontalGradient(listOf(GOLD, Color(0xFFFFF1B0), GOLD))
        good -> Brush.horizontalGradient(listOf(Color(0xFF2E7D32), Color(0xFF66BB6A)))
        outcome == "push" -> Brush.horizontalGradient(listOf(Color(0xFF546E7A), Color(0xFF90A4AE)))
        else -> Brush.horizontalGradient(listOf(Color(0xFFB71C1C), Color(0xFFE53935)))
    }
    Text(
        outcomeText(outcome, payout, bet),
        color = if (outcome == "blackjack") Color(0xFF3A2800) else Color.White,
        fontWeight = FontWeight.Black, fontSize = 22.sp, textAlign = TextAlign.Center,
        modifier = Modifier.graphicsLayer { scaleX = sc.value; scaleY = sc.value }
            .clip(RoundedCornerShape(50)).background(bg).border(2.dp, Color.White.copy(alpha = 0.6f), RoundedCornerShape(50))
            .padding(horizontal = 22.dp, vertical = 8.dp),
    )
}

private val CHIPS = listOf(1 to Color(0xFFECEFF1), 5 to Color(0xFFD32F2F), 10 to Color(0xFF1565C0), 25 to Color(0xFF2E7D32), 50 to Color(0xFFEF6C00), 100 to Color(0xFF212121))

@Composable
private fun Chip(value: Int, color: Color, size: androidx.compose.ui.unit.Dp = 46.dp, onClick: (() -> Unit)? = null, enabled: Boolean = true) {
    Box(
        Modifier.size(size).graphicsLayer { alpha = if (enabled) 1f else 0.35f }.clip(CircleShape)
            .then(if (onClick != null && enabled) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(color)
            val r = size.toPx() / 2
            for (k in 0 until 8) {
                val a = Math.toRadians(k * 45.0 + 10)
                drawLine(Color.White.copy(alpha = 0.85f), Offset(center.x + (r * 0.72f * cos(a)).toFloat(), center.y + (r * 0.72f * sin(a)).toFloat()),
                    Offset(center.x + (r * 0.98f * cos(a)).toFloat(), center.y + (r * 0.98f * sin(a)).toFloat()), r * 0.16f)
            }
            drawCircle(Color.White.copy(alpha = 0.9f), radius = r * 0.62f, style = androidx.compose.ui.graphics.drawscope.Stroke(r * 0.06f))
        }
        Text("$value", color = if (color == CHIPS[0].second) Color(0xFF222222) else Color.White, fontWeight = FontWeight.Black, fontSize = (size.value * 0.3f).sp)
    }
}

/** Choix de la mise en jetons : chaque jeton s'ajoute à la pile. */
@Composable
private fun ChipBetSelector(bet: Int, maxBet: Int, onChange: (Int) -> Unit, onConfirm: () -> Unit, confirmLabel: String, busy: Boolean) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Brush.verticalGradient(listOf(Color(0xFF2B1A10), Color(0xFF1A0F09))))
            .border(1.dp, GOLD.copy(alpha = 0.5f), RoundedCornerShape(22.dp)).padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (maxBet < 1) {
            Text("Plus assez de Scoins pour jouer. Reviens demain pour tes +10 🪙.", color = Color.White)
            return@Column
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("MISE", color = GOLD, fontWeight = FontWeight.Bold, letterSpacing = 2.sp, fontSize = 12.sp)
            Spacer(Modifier.width(10.dp))
            Text(coins(bet), color = Color.White, fontWeight = FontWeight.Black, fontSize = 26.sp)
            Spacer(Modifier.width(10.dp))
            Text("max ${coins(maxBet)}", color = Color.White.copy(alpha = 0.5f), fontSize = 11.sp)
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CHIPS.forEach { (v, c) -> Chip(v, c, onClick = { onChange((bet + v).coerceAtMost(maxBet)) }, enabled = bet + v <= maxBet || bet < maxBet) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = { onChange(0) }, modifier = Modifier.weight(1f).height(52.dp), shape = RoundedCornerShape(50)) {
                Text("Effacer", color = Color.White)
            }
            OutlinedButton(onClick = { onChange(maxBet) }, modifier = Modifier.weight(1f).height(52.dp), shape = RoundedCornerShape(50)) {
                Text("Tapis", color = Color.White)
            }
            Button(
                onClick = onConfirm, enabled = bet >= 1 && !busy, modifier = Modifier.weight(1.4f).height(52.dp), shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = GOLD, contentColor = Color(0xFF2B1A10)),
            ) { Text(confirmLabel, fontWeight = FontWeight.Black) }
        }
    }
}

@Composable
private fun Pill(label: String, sub: String, color: Color, enabled: Boolean, onClick: () -> Unit, mod: Modifier) {
    Button(
        onClick = onClick, enabled = enabled, modifier = mod.height(64.dp), shape = RoundedCornerShape(50),
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Color.White),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, fontWeight = FontWeight.Black, fontSize = 16.sp)
            Text(sub, fontSize = 10.sp, color = Color.White.copy(alpha = 0.8f))
        }
    }
}

/** Gros boutons casino : Tirer / Rester / Doubler. */
@Composable
private fun ActionButtons(canDouble: Boolean, enabled: Boolean, onHit: () -> Unit, onStand: () -> Unit, onDouble: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Pill("TIRER", "une carte", Color(0xFF2E7D32), enabled, onHit, Modifier.weight(1f))
        Pill("RESTER", "je m'arrête", Color(0xFFC62828), enabled, onStand, Modifier.weight(1f))
        if (canDouble) Pill("DOUBLER", "×2, 1 carte", Color(0xFFB8860B), enabled, onDouble, Modifier.weight(1f))
    }
}

// =====================================================================
// Blackjack solo
// =====================================================================

@Composable
fun BlackjackScreen(vm: MainViewModel, ovm: OnlineViewModel) {
    LaunchedEffect(Unit) { ovm.soloLoad() }
    val g = ovm.solo
    val maxBet = minOf(150, ovm.balance)
    var bet by remember { mutableIntStateOf(10) }
    val shownBet = bet.coerceAtMost(maxBet).coerceAtLeast(0)
    CasinoScaffold(vm, ovm, "Blackjack") {
        item {
            Felt {
                TableRules()
                if (g == null) {
                    Spacer(Modifier.height(30.dp))
                    Text("Place tes jetons\npuis distribue", color = Color.White.copy(alpha = 0.8f), fontSize = 18.sp, textAlign = TextAlign.Center, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(30.dp))
                } else {
                    // `key` sur le nombre de parties : chaque nouvelle main rejoue l'animation de distribution.
                    key(g.player.firstOrNull(), g.bet) {
                        Hand("Croupier", g.dealer, g.dealerValue)
                    }
                    val staked = g.bet * if (g.doubled) 2 else 1
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Chip(staked, CHIPS.lastOrNull { it.first <= staked }?.second ?: CHIPS[0].second, size = 40.dp)
                        if (g.doubled) {
                            Spacer(Modifier.width(4.dp))
                            Text("×2", color = GOLD, fontWeight = FontWeight.Black)
                        }
                    }
                    if (g.status == "done") ResultBanner(g.outcome, g.payout, staked)
                    key(g.player.firstOrNull(), g.bet) {
                        Hand("Toi", g.player, g.playerValue, active = g.status == "playing")
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
        item {
            if (g != null && g.status == "playing") {
                ActionButtons(
                    canDouble = g.canDouble && ovm.balance >= g.bet, enabled = !ovm.busy,
                    onHit = { ovm.soloAction("hit") }, onStand = { ovm.soloAction("stand") }, onDouble = { ovm.soloAction("double") },
                )
            } else {
                ChipBetSelector(shownBet, maxBet, { bet = it }, { ovm.soloStart(shownBet) }, if (g == null) "DISTRIBUER" else "REJOUER", ovm.busy)
            }
        }
        item {
            Text(
                "Doubler : tu doubles ta mise et reçois une seule carte, possible sur les 2 premières cartes. Mise max 150 🪙.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// =====================================================================
// Table de blackjack à plusieurs
// =====================================================================

@Composable
fun TableScreen(vm: MainViewModel, ovm: OnlineViewModel, id: Long) {
    DisposableEffect(id) {
        ovm.watchTable(id)
        onDispose { ovm.stopWatchingTable() }
    }
    val t = ovm.table?.takeIf { it.id == id }
    var bet by remember { mutableIntStateOf(10) }
    val maxBet = minOf(150, ovm.balance)
    CasinoScaffold(vm, ovm, "Table de blackjack") {
        if (t == null) {
            item { InfoCard("Chargement de la table…") }
            return@CasinoScaffold
        }
        val mySeat = t.seats.firstOrNull { it.userId == t.me }
        item {
            Felt {
                TableRules()
                Text(
                    when (t.phase) {
                        "betting" -> "Faites vos jeux"
                        "playing" -> "Rien ne va plus"
                        else -> "Main terminée"
                    } + if (t.status != "open") " · table fermée" else "",
                    color = Color.White, fontWeight = FontWeight.Black, fontSize = 16.sp,
                )
                if (t.dealer.isNotEmpty()) Hand("Croupier", t.dealer, t.dealerValue)
                if (t.phase == "playing" && t.turnDeadline != null) {
                    val total = 20f
                    val left = ((t.turnDeadline - t.serverNow) / 1000f).coerceAtLeast(0f)
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(44.dp)) {
                        Canvas(Modifier.fillMaxSize()) {
                            drawCircle(Color.White.copy(alpha = 0.15f), style = androidx.compose.ui.graphics.drawscope.Stroke(5f))
                            drawArc(GOLD, -90f, 360f * (left / total).coerceIn(0f, 1f), false, style = androidx.compose.ui.graphics.drawscope.Stroke(5f))
                        }
                        Text("${left.toInt()}", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
                t.seats.forEach { s ->
                    val turn = t.turnUserId == s.userId
                    val staked = s.bet * if (s.doubled) 2 else 1
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                            .background(if (turn) GOLD.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.15f))
                            .border(if (turn) 2.dp else 0.dp, if (turn) GOLD else Color.Transparent, RoundedCornerShape(16.dp))
                            .padding(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                (if (s.userId == t.me) "Toi" else s.pseudo) + (if (s.userId == t.hostId) " 👑" else "") + if (turn) "  ← à jouer" else "",
                                color = Color.White, fontWeight = if (turn) FontWeight.Black else FontWeight.SemiBold, modifier = Modifier.weight(1f),
                            )
                            if (s.bet > 0) Chip(staked, CHIPS.lastOrNull { it.first <= staked }?.second ?: CHIPS[0].second, size = 32.dp)
                            else Text("pas de mise", color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
                        }
                        if (s.cards.isNotEmpty()) Hand("", s.cards, s.value, active = turn, small = true)
                        s.outcome?.let { ResultBanner(it, s.payout, staked) }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    mySeat == null -> Button(
                        onClick = { ovm.tableAction("join") }, enabled = t.seats.size < 4, modifier = Modifier.fillMaxWidth().height(56.dp),
                        shape = RoundedCornerShape(50),
                    ) { Text(if (t.seats.size < 4) "S'asseoir à la table" else "Table complète", fontWeight = FontWeight.Bold) }
                    t.phase == "betting" && mySeat.bet == 0 -> {
                        val shown = bet.coerceAtMost(maxBet).coerceAtLeast(0)
                        ChipBetSelector(shown, maxBet, { bet = it }, { ovm.tableAction("bet", shown) }, "MISER", ovm.busy)
                    }
                    t.phase == "playing" && t.turnUserId == t.me -> ActionButtons(
                        canDouble = mySeat.cards.size == 2 && !mySeat.doubled && ovm.balance >= mySeat.bet, enabled = !ovm.busy,
                        onHit = { ovm.tableAction("hit") }, onStand = { ovm.tableAction("stand") }, onDouble = { ovm.tableAction("double") },
                    )
                    t.phase == "done" -> Button(onClick = { ovm.tableAction("next") }, modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(50)) {
                        Text("Main suivante", fontWeight = FontWeight.Bold)
                    }
                }
                if (t.phase == "betting" && t.seats.any { it.bet > 0 }) {
                    val allReady = t.seats.all { it.bet > 0 }
                    if (allReady || t.me == t.hostId) {
                        Button(
                            onClick = { ovm.tableAction("deal") }, modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(containerColor = GOLD, contentColor = Color(0xFF2B1A10)),
                        ) { Text("DISTRIBUER", fontWeight = FontWeight.Black) }
                    } else {
                        Text("En attente des mises (l'hôte peut lancer sans attendre).", style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (mySeat != null) TextButton(onClick = { ovm.tableAction("leave"); vm.back() }) { Text("Quitter la table") }
            }
        }
    }
}
