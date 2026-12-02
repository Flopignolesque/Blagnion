package fr.scodocprime.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.scodocprime.app.data.Bet
import fr.scodocprime.app.data.Odds
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

// =====================================================================
// Onglet Paris
// =====================================================================

fun coins(n: Int) = "$n 🪙"

fun durationText(ms: Long): String {
    if (ms <= 0) return "maintenant"
    val m = ms / 60000
    return if (m >= 60) "${m / 60} h ${(m % 60).toString().padStart(2, '0')}" else "$m min"
}

@Composable
fun ParisTab(vm: MainViewModel, ovm: OnlineViewModel) {
    if (!ovm.enabled) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            InfoCard("Le mode en ligne (Scoins, paris, casino, boutique) arrive bientôt : le serveur n'est pas encore configuré.")
        }
        return
    }
    if (!ovm.registered) {
        RegisterScreen(ovm)
        return
    }
    LaunchedEffect(Unit) {
        ovm.refreshMe()
        ovm.loadGroup()
    }
    Column(Modifier.fillMaxSize()) {
        WalletCard(ovm, Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp))
        ScrollableTabRow(selectedTabIndex = ovm.subTab, edgePadding = 16.dp, containerColor = androidx.compose.ui.graphics.Color.Transparent) {
            listOf("Paris", "Casino", "Classement", "Échanges").forEachIndexed { i, label ->
                Tab(selected = ovm.subTab == i, onClick = { ovm.subTab = i }, text = { Text(label) })
            }
        }
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            when (ovm.subTab) {
                0 -> betsSection(vm, ovm)
                1 -> casinoSection(vm, ovm)
                2 -> leaderboardSection(ovm)
                else -> tradesSection(vm, ovm)
            }
        }
    }
}

@Composable
private fun RegisterScreen(ovm: OnlineViewModel) {
    var pseudo by remember { mutableStateOf("") }
    var allow by remember { mutableStateOf(true) }
    var recover by remember { mutableStateOf(false) }
    var code by remember { mutableStateOf("") }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            AppCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("🎲 Mode en ligne", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black)
                    Text(
                        "Scoins (+10 🪙 par jour), paris avec ta promo, roulette, blackjack, boutique de thèmes, échanges et classement. " +
                            "Monnaie 100 % virtuelle, sans aucun lien avec de l'argent réel.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (!recover) {
                        OutlinedTextField(
                            value = pseudo, onValueChange = { pseudo = it.take(20) }, singleLine = true,
                            label = { Text("Ton pseudo (3 à 20 caractères)") }, modifier = Modifier.fillMaxWidth(),
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = allow, onCheckedChange = { allow = it })
                            Text(
                                "Autoriser les paris sur mes notes (quand un pari sur toi se règle, ta note est montrée au groupe). Modifiable dans les paramètres.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Button(
                            onClick = { ovm.register(pseudo, allow) }, enabled = pseudo.trim().length >= 3 && !ovm.busy,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Rejoindre") }
                        TextButton(onClick = { recover = true }) { Text("J'ai déjà un compte (code de récupération)") }
                    } else {
                        OutlinedTextField(
                            value = code, onValueChange = { code = it.trim() }, singleLine = true,
                            label = { Text("Code de récupération") }, modifier = Modifier.fillMaxWidth(),
                        )
                        Button(onClick = { ovm.recover(code) }, enabled = code.length == 64 && !ovm.busy, modifier = Modifier.fillMaxWidth()) {
                            Text("Retrouver mon compte")
                        }
                        TextButton(onClick = { recover = false }) { Text("Créer un nouveau compte") }
                    }
                }
            }
        }
    }
}

@Composable
private fun WalletCard(ovm: OnlineViewModel, modifier: Modifier = Modifier) {
    val me = ovm.me ?: return
    val cs = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(listOf(cs.primary, cs.tertiary))).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(me.pseudo, color = cs.onPrimary.copy(alpha = 0.85f), style = MaterialTheme.typography.labelLarge)
            Text(coins(me.balance), color = cs.onPrimary, fontSize = 30.sp, fontWeight = FontWeight.Black)
        }
        if (me.dailyAvailable) {
            Button(onClick = { ovm.claimDaily() }) { Text("+10 🪙") }
        } else {
            Text(
                "Prochain +10 🪙\ndans ${durationText(me.nextDailyAt - System.currentTimeMillis())}",
                color = cs.onPrimary.copy(alpha = 0.85f), style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

// ---------------------------------------------------------------------
// Paris
// ---------------------------------------------------------------------

private fun LazyListScope.betsSection(vm: MainViewModel, ovm: OnlineViewModel) {
    val me = ovm.me ?: return
    item(key = "groups") { GroupBar(ovm) }
    val g = ovm.group
    if (me.groups.isEmpty()) {
        item(key = "nogroup") { InfoCard("Crée un groupe pour ta promo (ou rejoins-en un avec un code) pour parier entre vous.") }
        return
    }
    if (g == null) return
    item(key = "gauge") { CreateGauge(ovm) { vm.open(Route.CreateBet) } }
    val open = g.bets.filter { it.isOpen }
    val closed = g.bets.filter { !it.isOpen }
    item(key = "open_t") { SectionTitle("Paris ouverts (${open.size})") }
    if (open.isEmpty()) item(key = "open_none") { InfoCard("Aucun pari ouvert. Lance le premier !") }
    items(open, key = { "b" + it.id }) { b -> BetRow(b) { ovm.openBet(b.id); vm.open(Route.BetDetail(b.id)) } }
    if (closed.isNotEmpty()) {
        item(key = "closed_t") { SectionTitle("Terminés") }
        items(closed, key = { "c" + it.id }) { b -> BetRow(b) { ovm.openBet(b.id); vm.open(Route.BetDetail(b.id)) } }
    }
}

@Composable
private fun GroupBar(ovm: OnlineViewModel) {
    val me = ovm.me ?: return
    var dialog by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            me.groups.forEach { gr ->
                FilterChip(selected = gr.id == ovm.selectedGroupId, onClick = { ovm.selectGroup(gr.id) }, label = { Text(gr.name) })
            }
            FilterChip(selected = false, onClick = { dialog = true }, label = { Text("+ Groupe") })
        }
        ovm.group?.let { g ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Code : ${g.code} · ${g.members.size} membre(s)", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                TextButton(onClick = { clipboard.setText(AnnotatedString(g.code)); ovm.toast = "Code copié" }) { Text("Copier le code") }
                IconButton(onClick = { ovm.loadGroup() }) { Icon(Icons.Default.Refresh, "Actualiser") }
            }
        }
    }
    if (dialog) GroupDialog(ovm) { dialog = false }
}

@Composable
private fun GroupDialog(ovm: OnlineViewModel, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Groupes") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = code, onValueChange = { code = it.uppercase().take(6) }, singleLine = true,
                    label = { Text("Rejoindre avec un code") })
                TextButton(onClick = { ovm.joinGroup(code); onDismiss() }, enabled = code.length == 6) { Text("Rejoindre") }
                HorizontalDivider()
                OutlinedTextField(value = name, onValueChange = { name = it.take(40) }, singleLine = true,
                    label = { Text("Créer un groupe (ex : BUT Info 2)") })
                TextButton(onClick = { ovm.createGroup(name); onDismiss() }, enabled = name.trim().length >= 2) { Text("Créer") }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fermer") } },
    )
}

/** Jauge des créations : pleine (2), à moitié (1), vide (0), avec le temps avant la recharge. */
@Composable
private fun CreateGauge(ovm: OnlineViewModel, onCreate: () -> Unit) {
    val me = ovm.me ?: return
    val frac by animateFloatAsState(me.createRemaining / 2f, label = "gauge")
    AppCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Créations de paris : ${me.createRemaining} / 2", fontWeight = FontWeight.Bold)
                    val refill = me.createNextRefillAt
                    Text(
                        if (me.createRemaining < 2 && refill != null) "Recharge dans ${durationText(refill - System.currentTimeMillis())}"
                        else "Gratuit · 2 toutes les 12 h",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Button(onClick = onCreate, enabled = me.createRemaining > 0) {
                    Icon(Icons.Default.Add, null)
                    Text(" Créer")
                }
            }
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)))
        }
    }
}

@Composable
private fun BetRow(b: Bet, onClick: () -> Unit) {
    AppCard(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column(Modifier.padding(14.dp)) {
            Text(b.question, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val meta = buildList {
                add("par ${b.creatorPseudo}")
                b.tolerance?.let { add("±${fmt(it)} pt") }
                add("${b.wagerCount} mise(s), ${coins(b.totalStake)}")
                if (b.isOpen) add("ferme dans ${durationText(b.closesAt - System.currentTimeMillis())}")
                else if (b.status == "resolved") add("résultat : ${resultLabel(b)}")
                else add("annulé")
            }
            Text(meta.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            b.mine?.let { m ->
                val txt = when {
                    m.payout == null -> "Ta mise : ${coins(m.stake)} sur ${predLabel(b, m.prediction)} (×${fmt(m.odds)})"
                    m.payout > 0 -> "Gagné : +${coins(m.payout)}"
                    else -> "Perdu : −${coins(m.stake)}"
                }
                Text(txt, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            }
        }
    }
}

fun predLabel(b: Bet, p: String): String =
    if (b.kind == "libre") b.choices?.getOrNull(p.toIntOrNull() ?: -1) ?: p else fmt(p)

fun resultLabel(b: Bet): String = b.result?.let { predLabel(b, it) } ?: "?"

// ---------------------------------------------------------------------
// Classement et échanges
// ---------------------------------------------------------------------

private fun LazyListScope.leaderboardSection(ovm: OnlineViewModel) {
    item(key = "lb_load") { LaunchedEffect(Unit) { ovm.loadLeaderboard() } }
    val lb = ovm.leaderboard
    item(key = "lb_head") {
        Text(
            if (lb?.day != null) "Classement du ${fmtDate(lb.day)} · mis à jour chaque jour à minuit" else "Le premier classement sera publié à minuit.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (lb == null) return
    lb.myRank?.let { r -> item(key = "lb_me") { InfoCard("Ta place : n°$r avec ${coins(lb.myBalance ?: 0)}") } }
    items(lb.rows, key = { "lb" + it.rank + it.pseudo }) { r ->
        val medal = when (r.rank) { 1 -> "🥇"; 2 -> "🥈"; 3 -> "🥉"; else -> "${r.rank}." }
        AppCard(Modifier.fillMaxWidth()) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(medal, modifier = Modifier.width(44.dp), fontWeight = FontWeight.Bold)
                Text(r.pseudo, modifier = Modifier.weight(1f), fontWeight = if (r.pseudo == ovm.me?.pseudo) FontWeight.Black else FontWeight.Normal)
                Text(coins(r.balance), fontWeight = FontWeight.Bold)
            }
        }
    }
}

private fun LazyListScope.tradesSection(vm: MainViewModel, ovm: OnlineViewModel) {
    item(key = "tr_load") { LaunchedEffect(Unit) { ovm.loadTrades() } }
    item(key = "tr_new") {
        var dialog by remember { mutableStateOf(false) }
        Button(onClick = { dialog = true }, modifier = Modifier.fillMaxWidth()) { Text("Proposer un échange") }
        if (dialog) TradeDialog(ovm) { dialog = false }
    }
    if (ovm.trades.isEmpty()) {
        item(key = "tr_none") { InfoCard("Échange des Scoins et des thèmes de la boutique avec les autres joueurs (avec leur pseudo).") }
    }
    items(ovm.trades, key = { "tr" + it.id }) { t ->
        AppCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp)) {
                Text(if (t.incoming) "De ${t.from}" else "À ${t.to}", fontWeight = FontWeight.Bold)
                fun side(c: Int, th: List<String>) = (listOfNotNull(c.takeIf { it > 0 }?.let { coins(it) }) + th.map { shopName(it) }).joinToString(", ").ifEmpty { "rien" }
                val giver = if (t.incoming) t.from else "Toi"
                val taker = if (t.incoming) "toi" else t.to
                Text("$giver donne : ${side(t.giveCoins, t.giveThemes)}", style = MaterialTheme.typography.bodyMedium)
                Text("contre (de $taker) : ${side(t.wantCoins, t.wantThemes)}", style = MaterialTheme.typography.bodyMedium)
                if (t.status == "pending") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                        if (t.incoming) {
                            Button(onClick = { ovm.tradeAction(t, "accept") }) { Text("Accepter") }
                            OutlinedButton(onClick = { ovm.tradeAction(t, "decline") }) { Text("Refuser") }
                        } else {
                            OutlinedButton(onClick = { ovm.tradeAction(t, "cancel") }) { Text("Annuler") }
                        }
                    }
                } else {
                    Text(
                        when (t.status) { "accepted" -> "✅ Accepté"; "declined" -> "❌ Refusé"; else -> "Annulé" },
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun TradeDialog(ovm: OnlineViewModel, onDismiss: () -> Unit) {
    val mine = ovm.me?.shop.orEmpty().toList()
    var to by remember { mutableStateOf("") }
    var give by remember { mutableStateOf("") }
    var want by remember { mutableStateOf("") }
    var giveThemes by remember { mutableStateOf(setOf<String>()) }
    var wantThemes by remember { mutableStateOf(setOf<String>()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Proposer un échange") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = to, onValueChange = { to = it.take(20) }, singleLine = true, label = { Text("Pseudo du joueur") })
                Text("Tu donnes", fontWeight = FontWeight.Bold)
                OutlinedTextField(value = give, onValueChange = { give = it.filter(Char::isDigit).take(7) }, singleLine = true,
                    label = { Text("Scoins") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                if (mine.isNotEmpty()) ThemePickRow(mine, giveThemes) { giveThemes = it }
                Text("Tu demandes", fontWeight = FontWeight.Bold)
                OutlinedTextField(value = want, onValueChange = { want = it.filter(Char::isDigit).take(7) }, singleLine = true,
                    label = { Text("Scoins") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                ThemePickRow(Shop.visibleIds(), wantThemes) { wantThemes = it }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    ovm.proposeTrade(to.trim(), give.toIntOrNull() ?: 0, giveThemes.toList(), want.toIntOrNull() ?: 0, wantThemes.toList(), onDismiss)
                },
                enabled = to.trim().length >= 3,
            ) { Text("Envoyer") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}

@Composable
private fun ThemePickRow(ids: List<String>, selected: Set<String>, onChange: (Set<String>) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        ids.forEach { id ->
            FilterChip(
                selected = id in selected,
                onClick = { onChange(if (id in selected) selected - id else selected + id) },
                label = { Text(shopName(id)) },
            )
        }
    }
}

fun shopName(id: String): String = Themes.byIdOrNull(id)?.let { "${it.emoji} ${it.name}" } ?: id

// =====================================================================
// Détail d'un pari
// =====================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BetDetailScreen(vm: MainViewModel, ovm: OnlineViewModel) {
    val b = ovm.currentBet
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(ovm.toast) { ovm.toast?.let { snackbar.showSnackbar(it); ovm.toast = null } }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Pari") },
                navigationIcon = { IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour") } },
                actions = { b?.let { IconButton(onClick = { ovm.openBet(it.id) }) { Icon(Icons.Default.Refresh, "Actualiser") } } },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        if (b == null) return@Scaffold
        val me = ovm.me
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                AppCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp)) {
                        Text(b.question, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black)
                        Spacer(Modifier.height(6.dp))
                        val meta = buildList {
                            add("Créé par ${b.creatorPseudo}")
                            b.tolerance?.let { add("à ±${fmt(it)} point près") }
                            add("${b.wagerCount} mise(s) · ${coins(b.totalStake)} en jeu")
                        }
                        Text(meta.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            when (b.status) {
                                "open" -> if (b.closesAt > System.currentTimeMillis()) "Mises ouvertes encore ${durationText(b.closesAt - System.currentTimeMillis())}" else "Mises fermées, en attente du résultat"
                                "resolved" -> "Résultat : ${resultLabel(b)}"
                                else -> "Pari annulé"
                            },
                            fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary,
                        )
                        if (b.kind == "note" && b.isOpen) {
                            Text("Réglé automatiquement dès que ${b.targetPseudo} reçoit sa note.", style = MaterialTheme.typography.bodySmall)
                        } else if (b.kind == "promo" && b.isOpen) {
                            Text("Réglé automatiquement dès que la note est publiée.", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            b.mine?.let { m ->
                item {
                    InfoCard(
                        when {
                            m.payout == null -> "Ta mise : ${coins(m.stake)} sur ${predLabel(b, m.prediction)} à ×${fmt(m.odds)} → gain possible ${coins(Odds.payout(m.stake, m.odds))}"
                            m.payout > 0 -> "Bravo ! Tu as gagné ${coins(m.payout)}"
                            else -> "Perdu : ${coins(m.stake)}"
                        },
                    )
                }
            }
            val canBet = b.isOpen && b.closesAt > System.currentTimeMillis() && b.mine == null && me != null &&
                !(b.kind == "note" && b.targetId == me.id) && !(b.kind == "libre" && b.creatorId == me.id)
            if (canBet) item { WagerCard(b, ovm) }
            if (b.kind == "libre" && b.isOpen && me != null && b.creatorId == me.id) {
                item {
                    AppCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Donner la bonne réponse", fontWeight = FontWeight.Bold)
                            b.choices.orEmpty().forEachIndexed { i, c ->
                                OutlinedButton(onClick = { ovm.resolveLibre(b, i) }, modifier = Modifier.fillMaxWidth()) { Text(c) }
                            }
                        }
                    }
                }
            }
            if (b.isOpen && me != null && b.creatorId == me.id && b.wagerCount == 0) {
                item { TextButton(onClick = { ovm.cancelBet(b) { vm.back() } }) { Text("Annuler ce pari") } }
            }
            b.wagers?.let { ws ->
                item { SectionTitle("Toutes les mises") }
                items(ws, key = { "w" + it.pseudo }) { w ->
                    AppCard(Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(w.pseudo, fontWeight = FontWeight.Bold)
                                Text("${predLabel(b, w.prediction)} · ${coins(w.stake)} à ×${fmt(w.odds)}", style = MaterialTheme.typography.bodySmall)
                            }
                            Text(
                                if ((w.payout ?: 0) > 0) "+${coins(w.payout!!)}" else "−${coins(w.stake)}",
                                fontWeight = FontWeight.Bold,
                                color = if ((w.payout ?: 0) > 0) noteColor(15.0) else noteColor(5.0),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WagerCard(b: Bet, ovm: OnlineViewModel) {
    val balance = ovm.balance
    val maxStake = minOf(150, balance).coerceAtLeast(0)
    var pred by remember { mutableFloatStateOf(12f) }
    var choice by remember { mutableIntStateOf(0) }
    var stake by remember { mutableIntStateOf(minOf(10, maxStake).coerceAtLeast(1)) }
    val odds = if (b.kind == "libre") Odds.forChoices(b.choices.orEmpty().size)
    else Odds.forPrediction(b.kind, b.stat, pred.toDouble(), b.tolerance ?: 1.0)
    AppCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Parier", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (b.kind == "libre") {
                b.choices.orEmpty().forEachIndexed { i, c ->
                    Row(Modifier.fillMaxWidth().clickable { choice = i }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = choice == i, onClick = { choice = i })
                        Text(c)
                    }
                }
            } else {
                Text("Ta prédiction : ${fmt(pred.toDouble())} /20 (±${fmt(b.tolerance ?: 1.0)})", fontWeight = FontWeight.SemiBold)
                Slider(value = pred, onValueChange = { pred = (it * 4).roundToInt() / 4f }, valueRange = 0f..20f)
            }
            if (maxStake < 1) {
                Text("Plus assez de Scoins. Reviens demain pour tes +10 🪙, ou tente le casino.", style = MaterialTheme.typography.bodySmall)
                return@Column
            }
            Text("Mise : ${coins(stake)} (max ${coins(maxStake)})", fontWeight = FontWeight.SemiBold)
            Slider(
                value = stake.toFloat(), onValueChange = { stake = it.roundToInt().coerceIn(1, maxStake) },
                valueRange = 1f..maxOf(1, maxStake).toFloat(),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Cote ×${fmt(odds)}", fontSize = 22.sp, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary)
                    Text("Gain si tu as raison : ${coins(Odds.payout(stake, odds))}", style = MaterialTheme.typography.bodySmall)
                }
                Button(
                    onClick = {
                        val p = if (b.kind == "libre") choice.toString() else pred.toString()
                        ovm.wager(b, p, stake)
                    },
                    enabled = !ovm.busy,
                ) { Text("Miser") }
            }
            Text(
                "Plus ta prédiction est précise ou risquée, plus la cote monte. Les mises perdues sont détruites, le créateur ne gagne rien dessus.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// =====================================================================
// Création d'un pari
// =====================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateBetScreen(vm: MainViewModel, ovm: OnlineViewModel) {
    val g = ovm.group
    val me = ovm.me
    var kind by remember { mutableStateOf("note") }
    var targetId by remember { mutableStateOf<Long?>(null) }
    var evalKey by remember { mutableStateOf<String?>(null) }
    var stat by remember { mutableStateOf("moy") }
    var tol by remember { mutableStateOf(1.0) }
    var days by remember { mutableIntStateOf(3) }
    var question by remember { mutableStateOf("") }
    var choices by remember { mutableStateOf(listOf("", "")) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(ovm.toast) { ovm.toast?.let { snackbar.showSnackbar(it); ovm.toast = null } }

    // Évaluations du relevé : celles sans note d'abord (les prochaines à tomber).
    val evals = vm.releve?.modules.orEmpty().flatMap { m -> m.evaluations.map { m to it } }
        .sortedBy { it.second.hasNote }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Nouveau pari") },
                navigationIcon = { IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour") } },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        if (g == null || me == null) return@Scaffold
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("note" to "Note d'un membre", "promo" to "Stat de la promo", "libre" to "Question libre").forEach { (k, l) ->
                        FilterChip(selected = kind == k, onClick = { kind = k }, label = { Text(l) })
                    }
                }
            }
            if (kind == "note") {
                val candidates = g.members.filter { it.allowBets && it.id != me.id }
                item { SectionTitle("Sur qui ?") }
                if (candidates.isEmpty()) item { InfoCard("Personne d'autre dans le groupe n'autorise les paris sur ses notes.") }
                item {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        candidates.forEach { m -> FilterChip(selected = targetId == m.id, onClick = { targetId = m.id }, label = { Text(m.pseudo) }) }
                    }
                }
            }
            if (kind == "promo") {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("moy" to "Moyenne", "min" to "Plus basse", "max" to "Meilleure").forEach { (k, l) ->
                            FilterChip(selected = stat == k, onClick = { stat = k }, label = { Text(l) })
                        }
                    }
                }
            }
            if (kind != "libre") {
                item { SectionTitle("Quelle évaluation ?") }
                if (evals.isEmpty()) item { InfoCard("Ouvre d'abord l'onglet Notes pour charger ton relevé.") }
                items(evals.take(40), key = { "e" + it.second.key }) { (m, e) ->
                    val sel = evalKey == e.key
                    AppCard(
                        Modifier.fillMaxWidth().clickable { evalKey = e.key },
                        border = if (sel) androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                    ) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = sel, onClick = { evalKey = e.key })
                            Column(Modifier.weight(1f)) {
                                Text("${m.code} · ${e.description}", fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    if (e.hasNote) "déjà notée" else "pas encore notée" + (fmtDate(e.date)?.let { " · $it" } ?: ""),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                item { SectionTitle("Précision demandée") }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0.5, 1.0, 2.0).forEach { t -> FilterChip(selected = tol == t, onClick = { tol = t }, label = { Text("±${fmt(t)}") }) }
                    }
                }
            } else {
                item {
                    OutlinedTextField(value = question, onValueChange = { question = it.take(140) }, label = { Text("Question (ex : Le prof sera en retard ?)") },
                        modifier = Modifier.fillMaxWidth())
                }
                choices.forEachIndexed { i, c ->
                    item(key = "ch$i") {
                        OutlinedTextField(value = c, onValueChange = { v -> choices = choices.toMutableList().also { it[i] = v.take(40) } },
                            singleLine = true, label = { Text("Choix ${i + 1}") }, modifier = Modifier.fillMaxWidth())
                    }
                }
                item {
                    Row {
                        if (choices.size < 6) TextButton(onClick = { choices = choices + "" }) { Text("+ Choix") }
                        if (choices.size > 2) TextButton(onClick = { choices = choices.dropLast(1) }) { Text("− Choix") }
                    }
                }
            }
            item { SectionTitle("Mises ouvertes pendant") }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1 to "1 jour", 3 to "3 jours", 7 to "1 semaine", 14 to "2 semaines").forEach { (d, l) ->
                        FilterChip(selected = days == d, onClick = { days = d }, label = { Text(l) })
                    }
                }
            }
            item {
                val sel = evals.firstOrNull { it.second.key == evalKey }
                val ready = when (kind) {
                    "note" -> targetId != null && sel != null
                    "promo" -> sel != null
                    else -> question.trim().length >= 5 && choices.count { it.isNotBlank() } >= 2
                }
                Button(
                    onClick = {
                        val o = JSONObject().put("groupId", g.id).put("kind", kind)
                            .put("closesAt", System.currentTimeMillis() + days * 86400000L)
                        if (kind == "libre") {
                            o.put("question", question.trim()).put("choices", JSONArray(choices.filter { it.isNotBlank() }.map { it.trim() }))
                        } else if (sel != null) {
                            o.put("evalId", sel.second.id).put("moduleCode", sel.first.code).put("evalLabel", sel.second.description).put("tolerance", tol)
                            if (kind == "note") o.put("targetId", targetId) else o.put("stat", stat)
                        }
                        ovm.createBet(o) { vm.back() }
                    },
                    enabled = ready && !ovm.busy && me.createRemaining > 0,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                ) { Text("Créer le pari (gratuit · ${me.createRemaining} restant)") }
            }
        }
    }
}
