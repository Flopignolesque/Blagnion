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
                                ovm.spin(arr) { r ->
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

@Composable
fun PlayingCard(label: String, modifier: Modifier = Modifier) {
    val hidden = label == "?"
    val red = label.endsWith("♥") || label.endsWith("♦")
    Box(
        modifier.width(46.dp).height(66.dp).clip(RoundedCornerShape(8.dp))
            .background(if (hidden) Brush.linearGradient(listOf(Color(0xFF3355CC), Color(0xFF6B3FA0))) else Brush.linearGradient(listOf(Color.White, Color(0xFFF2F2F2))))
            .border(1.dp, Color(0x33000000), RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (hidden) "?" else label, color = if (hidden) Color.White else if (red) RED_C else Color(0xFF111111),
            fontWeight = FontWeight.Black, fontSize = 17.sp,
        )
    }
}

@Composable
private fun Hand(title: String, cards: List<String>, value: Int?, highlight: Boolean = false) {
    Column {
        Text(title + (value?.let { " · $it" } ?: ""), fontWeight = FontWeight.Bold,
            color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(4.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            cards.forEach { PlayingCard(it) }
        }
    }
}

private fun outcomeText(outcome: String?, payout: Int?, bet: Int): String = when (outcome) {
    "blackjack" -> "BLACKJACK ! +${(payout ?: 0) - bet} 🪙"
    "win" -> "Gagné ! +${(payout ?: 0) - bet} 🪙"
    "push" -> "Égalité, mise rendue"
    "bust" -> "Tu as dépassé 21 (−$bet 🪙)"
    "lose" -> "Perdu (−$bet 🪙)"
    else -> ""
}

// =====================================================================
// Blackjack solo
// =====================================================================

@Composable
fun BlackjackScreen(vm: MainViewModel, ovm: OnlineViewModel) {
    LaunchedEffect(Unit) { ovm.soloLoad() }
    val g = ovm.solo
    var bet by remember { mutableIntStateOf(10) }
    val maxBet = minOf(150, ovm.balance)
    CasinoScaffold(vm, ovm, "Blackjack") {
        item {
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color(0xFF0E5A30)).padding(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    if (g == null) {
                        Text("Mise et distribue pour commencer.", color = Color.White)
                    } else {
                        Hand("Croupier", g.dealer, g.dealerValue)
                        Hand("Toi" + if (g.doubled) " (doublé)" else "", g.player, g.playerValue, highlight = true)
                        if (g.status == "done") {
                            Text(outcomeText(g.outcome, g.payout, g.bet * if (g.doubled) 2 else 1), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }
            }
        }
        item {
            if (g != null && g.status == "playing") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { ovm.soloAction("hit") }, enabled = !ovm.busy, modifier = Modifier.weight(1f)) { Text("Tirer") }
                    Button(onClick = { ovm.soloAction("stand") }, enabled = !ovm.busy, modifier = Modifier.weight(1f)) { Text("Rester") }
                    if (g.canDouble) OutlinedButton(onClick = { ovm.soloAction("double") }, enabled = !ovm.busy && ovm.balance >= g.bet, modifier = Modifier.weight(1f)) { Text("Doubler") }
                }
            } else {
                AppCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        if (maxBet < 1) {
                            Text("Plus assez de Scoins pour jouer.")
                        } else {
                            Text("Mise : ${coins(bet.coerceAtMost(maxBet))}", fontWeight = FontWeight.Bold)
                            Slider(value = bet.coerceAtMost(maxBet).toFloat(), onValueChange = { bet = it.roundToInt() }, valueRange = 1f..maxOf(1, maxBet).toFloat())
                            Button(onClick = { ovm.soloStart(bet.coerceIn(1, maxBet)) }, enabled = !ovm.busy, modifier = Modifier.fillMaxWidth()) {
                                Text(if (g == null) "Distribuer" else "Rejouer")
                            }
                        }
                    }
                }
            }
        }
        item {
            Text(
                "Le croupier tire jusqu'à 16 et s'arrête dès 17. Blackjack payé 3 pour 2, doubler possible sur les 2 premières cartes.",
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
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color(0xFF0E5A30)).padding(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(
                        when (t.phase) {
                            "betting" -> "Faites vos mises"
                            "playing" -> "Main en cours"
                            else -> "Main terminée"
                        } + if (t.status != "open") " · table fermée" else "",
                        color = Color.White, fontWeight = FontWeight.Bold,
                    )
                    if (t.dealer.isNotEmpty()) Hand("Croupier", t.dealer, t.dealerValue)
                    t.seats.forEach { s ->
                        val turn = t.turnUserId == s.userId
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                .background(if (turn) Color(0x33FFFFFF) else Color.Transparent).padding(6.dp),
                        ) {
                            Text(
                                s.pseudo + (if (s.userId == t.hostId) " (hôte)" else "") + " · " +
                                    if (s.bet > 0) coins(s.bet * if (s.doubled) 2 else 1) else "pas de mise",
                                color = Color.White, fontWeight = if (turn) FontWeight.Black else FontWeight.Normal,
                            )
                            if (s.cards.isNotEmpty()) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) { s.cards.forEach { PlayingCard(it) } }
                                Text(
                                    "${s.value ?: ""} " + (s.outcome?.let { outcomeText(it, s.payout, s.bet * if (s.doubled) 2 else 1) } ?: if (turn) "← à toi" else ""),
                                    color = Color.White,
                                )
                            }
                        }
                    }
                    if (t.phase == "playing" && t.turnDeadline != null) {
                        val left = ((t.turnDeadline - t.serverNow) / 1000).coerceAtLeast(0)
                        Text("Temps pour jouer : ${left} s", color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
                    }
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    mySeat == null -> Button(onClick = { ovm.tableAction("join") }, enabled = t.seats.size < 4, modifier = Modifier.fillMaxWidth()) {
                        Text(if (t.seats.size < 4) "S'asseoir" else "Table complète")
                    }
                    t.phase == "betting" && mySeat.bet == 0 && maxBet >= 1 -> {
                        Text("Ta mise : ${coins(bet.coerceAtMost(maxBet))}", fontWeight = FontWeight.Bold)
                        Slider(value = bet.coerceAtMost(maxBet).toFloat(), onValueChange = { bet = it.roundToInt() }, valueRange = 1f..maxOf(1, maxBet).toFloat())
                        Button(onClick = { ovm.tableAction("bet", bet.coerceIn(1, maxBet)) }, modifier = Modifier.fillMaxWidth()) { Text("Miser") }
                    }
                    t.phase == "playing" && t.turnUserId == t.me -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { ovm.tableAction("hit") }, modifier = Modifier.weight(1f)) { Text("Tirer") }
                        Button(onClick = { ovm.tableAction("stand") }, modifier = Modifier.weight(1f)) { Text("Rester") }
                        if (mySeat.cards.size == 2 && !mySeat.doubled) OutlinedButton(onClick = { ovm.tableAction("double") }, modifier = Modifier.weight(1f)) { Text("Doubler") }
                    }
                    t.phase == "done" -> Button(onClick = { ovm.tableAction("next") }, modifier = Modifier.fillMaxWidth()) { Text("Main suivante") }
                }
                if (t.phase == "betting" && t.seats.any { it.bet > 0 }) {
                    val allReady = t.seats.all { it.bet > 0 }
                    if (allReady || t.me == t.hostId) {
                        Button(onClick = { ovm.tableAction("deal") }, modifier = Modifier.fillMaxWidth()) { Text("Distribuer") }
                    } else {
                        Text("En attente des mises (l'hôte peut lancer sans attendre).", style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (mySeat != null) TextButton(onClick = { ovm.tableAction("leave"); vm.back() }) { Text("Quitter la table") }
            }
        }
    }
}
