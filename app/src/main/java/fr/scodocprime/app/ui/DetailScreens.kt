package fr.scodocprime.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.scodocprime.app.data.Evaluation
import fr.scodocprime.app.data.Sim
import fr.scodocprime.app.data.UeModule
import fr.scodocprime.app.data.isPending
import fr.scodocprime.app.data.notesCount
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DetailScaffold(
    vm: MainViewModel, title: String, subtitle: String?, strong: Boolean = false,
    actions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {}, content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    CapFont {
                        Column {
                            Text(title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            subtitle?.let {
                                Text(
                                    it, style = if (strong) MaterialTheme.typography.labelLarge else MaterialTheme.typography.labelSmall,
                                    fontWeight = if (strong) FontWeight.Bold else null,
                                    color = if (strong) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                },
                actions = actions,
            )
        },
        content = content,
    )
}

@Composable
fun ModuleDetailScreen(vm: MainViewModel, route: Route.ModuleDetail) {
    val (code, eval, isNew) = route
    val r = vm.releve
    val m = r?.module(code)
    if (r == null || m == null) {
        if (vm.loading) {
            DetailScaffold(vm, code, "Chargement…") { pad ->
                Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
        } else {
            LaunchedEffect(Unit) { if (vm.stack.lastOrNull() == route) vm.back() }
        }
        return
    }
    val fresh = rememberSaveable(code) { ArrayList(vm.highlights + listOfNotNull(eval.takeIf { isNew })) }
    val hl = vm.highlights + fresh
    val averages = r.moyennesUe(code).map { it.second }.distinct()
    val list = rememberLazyListState()
    val at = m.evaluations.indexOfFirst { it.key == eval }
    var placed by rememberSaveable(code) { mutableStateOf(eval == null) }
    LaunchedEffect(at) {
        if (placed || at < 0) return@LaunchedEffect
        placed = true
        if (at > 0) list.scrollToItem(EVALS_FROM + at - 1)
    }
    LaunchedEffect(code, m) {
        delay(2000)
        vm.markModuleRead(code)
    }
    DetailScaffold(vm, m.code, null) { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize(),
            state = list,
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                AppCard(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer), spectrum = 0) {
                    Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(if (m.sae) "SAÉ" else "Ressource", style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer)
                            Text(m.titre, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer)
                            Text(notesCount(m), style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                        averages.singleOrNull()?.let { avg ->
                            Spacer(Modifier.width(12.dp))
                            Column(horizontalAlignment = Alignment.End) {
                                Text(fmt(avg), fontSize = 34.sp, fontWeight = FontWeight.Black, color = onCard(noteColor(avg), 3f))
                                Text("moyenne", style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer)
                            }
                        }
                    }
                }
            }

            val ues = r.uesOf(code)
            item { SectionTitle("Évaluations") }
            if (m.evaluations.isEmpty()) {
                item { InfoCard("Aucune évaluation pour l'instant.") }
            }
            cardItems(m.evaluations, 1, key = { it.key }) { e ->
                if (e.hasNote) LaunchedEffect(e.id, vm.repartitions[e.id] == null) { vm.loadRepartition(e.id) }
                EvaluationCard(e, e.key in hl, if (e.hasNote) vm.repartitions[e.id] else null)
            }
            val missing = m.evaluations.filter { it.hasNote && vm.repartitions[it.id].let { p -> p == Repart.Error || p == Repart.Session } }
            if (missing.isNotEmpty()) item(key = "repart") {
                val session = missing.any { vm.repartitions[it.id] == Repart.Session }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (session) "Session expirée\u00A0: la répartition de la promo n'a pas pu être chargée." else "La répartition de la promo n'a pas pu être chargée.",
                        Modifier.weight(1f).padding(horizontal = 4.dp), style = MaterialTheme.typography.bodySmall, color = rootInk(MaterialTheme.colorScheme.onSurfaceVariant),
                    )
                    TextButton(onClick = { if (session) vm.reconnect() else missing.forEach { vm.loadRepartition(it.id) } }) {
                        Text(if (session) "Se reconnecter" else "Réessayer", color = rootInk(MaterialTheme.colorScheme.primary))
                    }
                }
            }

            if (ues.isNotEmpty()) {
                item { SectionTitle("Compte dans") }
                cardItems(ues, 1 + m.evaluations.size, key = { "u_" + it.first.code }) { (ue, um) ->
                    val raw = parseColor(ue.color, MaterialTheme.colorScheme.primary)
                    val color = ueInk(raw)
                    AppCard(Modifier.fillMaxWidth(), onClick = { vm.open(Route.UeDetail(ue.code)) }) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (LocalAppTheme.current.id != "arcenciel") {
                                Box(Modifier.width(6.dp).height(36.dp).clip(RoundedCornerShape(3.dp))
                                    .background(if (LocalAppTheme.current.card == CardKind.Glass) color else raw))
                                Spacer(Modifier.width(12.dp))
                            }
                            Column(Modifier.weight(1f)) {
                                Text(ue.code, style = MaterialTheme.typography.labelMedium, color = color, fontWeight = FontWeight.Bold)
                                Text(ue.titre, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(horizontalAlignment = Alignment.End) {
                                Text("coef ${um.coef?.let { fmt(it) } ?: "?"}", style = MaterialTheme.typography.labelMedium)
                                if (averages.size > 1) um.moyenne?.let { Text(fmt(it), fontWeight = FontWeight.Bold, color = onCard(noteColor(it))) }
                            }
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

private const val EVALS_FROM = 2

internal fun evalMeta(e: Evaluation): String = listOfNotNull(
    fmtDate(e.date), e.coef?.takeIf { e.type == Evaluation.NORMALE }?.let { "coef ${fmt(it)}" },
    when {
        e.excused -> "absence excusée, ne compte pas"
        Sim.isAbsent(e) -> "absence, compte comme 0"
        !e.hasNote && !e.note?.value.isPending() -> "pas encore notée"
        else -> null
    },
).joinToString(" · ")

internal fun evalRule(e: Evaluation): String? = when (e.type) {
    Evaluation.RATTRAPAGE -> "Rattrapage\u00A0: remplace la moyenne de la matière si elle est meilleure."
    Evaluation.SESSION2 -> "Session 2\u00A0: remplace la moyenne de la matière."
    Evaluation.BONUS -> "Bonus\u00A0: s'ajoute à la moyenne de la matière."
    else -> null
}

@Composable
private fun EvaluationCard(e: Evaluation, isNew: Boolean, repart: Repart?) {
    AppCard(Modifier.fillMaxWidth(), border = if (isNew) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(e.description, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f, fill = false))
                        if (isNew) {
                            Spacer(Modifier.width(8.dp))
                            NewBadge()
                        }
                    }
                    listOfNotNull(evalMeta(e).ifEmpty { null }, evalRule(e)).forEach {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.width(12.dp))
                NotePill(e.note?.value, e.hasNote, big = true)
            }
            val n = e.note
            if (e.hasNote && n != null && (n.min != null || n.moy != null || n.max != null)) {
                Spacer(Modifier.height(12.dp))
                PromoBar(n)
            }
            when (repart) {
                is Repart.Data -> {
                    Spacer(Modifier.height(14.dp))
                    Histogram(repart.bins, n?.numeric)
                }
                Repart.Loading -> {
                    Spacer(Modifier.height(12.dp))
                    androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                Repart.TooFew -> {
                    Spacer(Modifier.height(8.dp))
                    Text("Pas assez d'étudiants pour afficher la répartition.", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Repart.Error, Repart.Session, null -> e.repartition?.let { bins ->
                    Spacer(Modifier.height(12.dp))
                    Histogram(bins, n?.numeric)
                }
            }
        }
    }
}

@Composable
fun UeDetailScreen(vm: MainViewModel, code: String) {
    val r = vm.releve
    val ue = r?.ue(code)
    if (r == null || ue == null) {
        LaunchedEffect(Unit) { if (vm.stack.lastOrNull() == Route.UeDetail(code)) vm.back() }
        return
    }
    val color = ueInk(parseColor(ue.color, MaterialTheme.colorScheme.primary))
    val mods = ue.modules.filter { (it.coef ?: 0.0) > 0 }
    val totalCoef = mods.sumOf { it.coef ?: 0.0 }

    DetailScaffold(vm, ue.code, null) { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { UeCard(ue) }
            if (mods.isNotEmpty()) item {
                SimulatorButton("Simuler l'${ue.code}", "Ce qu'il te faut sur les évals restantes pour valider") { vm.open(Route.Simulator(ue.code)) }
            }
            val extras = listOfNotNull(
                ue.bonus?.takeIf { (it.replace(',', '.').toDoubleOrNull() ?: 0.0) > 0 }?.let { "Bonus +${fmt(it)}" },
                ue.malus?.takeIf { (it.replace(',', '.').toDoubleOrNull() ?: 0.0) > 0 }?.let { "Malus −${fmt(it)}" },
            )
            if (extras.isNotEmpty()) item { Text(extras.joinToString(" · ").glued(), style = MaterialTheme.typography.bodySmall,
                color = rootInk(MaterialTheme.colorScheme.onSurfaceVariant), modifier = Modifier.padding(horizontal = 4.dp)) }

            if (mods.isNotEmpty()) {
                item { SectionTitle("Ce qui compte dans cette UE") }
                item {
                    AppCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(vertical = 8.dp)) {
                            mods.sortedByDescending { it.coef ?: 0.0 }.forEachIndexed { i, um ->
                                if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                                ContributionRow(vm, um, totalCoef, color)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ContributionRow(vm: MainViewModel, um: UeModule, totalCoef: Double, color: androidx.compose.ui.graphics.Color) {
    val m = vm.releve?.module(um.code)
    val share = if (totalCoef > 0) (um.coef ?: 0.0) / totalCoef else 0.0
    Row(
        Modifier.fillMaxWidth().clickable(enabled = m != null) { vm.open(Route.ModuleDetail(um.code)) }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(um.code, style = MaterialTheme.typography.labelMedium, color = color, fontWeight = FontWeight.Bold)
            Text(m?.titre ?: um.code, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("coef ${um.coef?.let { fmt(it) } ?: "?"} · ${(share * 100).roundToInt()}\u00A0% de l'UE",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Text(um.moyenne?.let { fmt(it) } ?: "—", fontWeight = FontWeight.Bold, fontSize = 18.sp,
            color = um.moyenne?.let { onCard(noteColor(it)) } ?: MaterialTheme.colorScheme.outline)
        if (m != null) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
