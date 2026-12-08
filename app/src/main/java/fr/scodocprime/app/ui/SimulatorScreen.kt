package fr.scodocprime.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.scodocprime.app.data.Evaluation
import fr.scodocprime.app.data.Module
import fr.scodocprime.app.data.Releve
import fr.scodocprime.app.data.Sim
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

// =====================================================================
// Simulateur de moyennes (page dédiée)
// =====================================================================

private fun half(v: Float): Double = (v * 2).roundToInt() / 2.0

private fun signed(d: Double): String = (if (d >= 0) "+" else "−") + fmt(abs(d))

@Composable
fun SimulatorScreen(vm: MainViewModel, ueCode: String?) {
    val r = vm.releve
    if (r == null) {
        LaunchedEffect(Unit) { vm.back() }
        return
    }
    var focus by remember { mutableStateOf(ueCode?.takeIf { r.ue(it) != null }) }
    val f = focus
    val notes: Map<String, Double> = vm.simNotes.toMap()

    val real = remember(r) { Sim.compute(r) }
    val sim = remember(r, notes) { Sim.compute(r, notes) }
    val pending = remember(r) { Sim.pending(r) }
    val weights = remember(r, notes) { Sim.weights(r, notes) }

    // Évals restantes de la vue (toutes, ou celles qui comptent dans l'UE choisie), triées par poids.
    val shown = pending
        .filter { p -> f == null || (weights[p.eval.key]?.ues?.get(f) ?: 0.0) > 1e-9 }
        .sortedByDescending { p -> weights[p.eval.key]?.let { w -> if (f != null) w.ues[f] ?: 0.0 else w.general } ?: 0.0 }

    val title = f?.let { "Simulateur · $it" } ?: "Simulateur"
    DetailScaffold(vm, title, r.titreSemestre) { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "sim_head") { SimHeader(r, real, sim, f) }

            if (r.ues.size > 1) {
                item(key = "sim_focus") {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item { FilterChip(selected = focus == null, onClick = { focus = null }, label = { Text("Tout le semestre") }) }
                        items(r.ues, key = { "f_" + it.code }) { ue ->
                            FilterChip(selected = focus == ue.code, onClick = { focus = ue.code }, label = { Text(ue.code) })
                        }
                    }
                }
            }

            if (pending.isNotEmpty()) {
                item(key = "sim_scen_t") { SectionTitle("Remplir ce qui reste") }
                item(key = "sim_scen") { Scenarios(vm, r, pending) }
            }

            item(key = "sim_obj_t") { SectionTitle("Objectifs") }
            item(key = "sim_obj") { Objectives(vm, r, notes, pending, sim, f) }

            item(key = "sim_rem_t") {
                SectionTitle(if (shown.isEmpty()) "Évals restantes" else "Évals restantes · celles qui pèsent le plus d'abord")
            }
            if (shown.isEmpty()) {
                item(key = "sim_rem_none") {
                    InfoCard(
                        if (pending.isEmpty()) "Toutes les évaluations du semestre sont notées : la moyenne ne bougera plus (sauf rattrapage)."
                        else "Aucune éval restante dans cette UE."
                    )
                }
            }
            items(shown, key = { "p_" + it.eval.key }) { p ->
                val w = weights[p.eval.key]
                val weight = if (f != null) w?.ues?.get(f) ?: 0.0 else w?.general ?: 0.0
                EvalSlider(
                    module = p.module, e = p.eval,
                    value = notes[p.eval.key], realValue = null,
                    impact = "1 pt ici = ${signed(weight)} sur ${f ?: "la générale"}",
                    onChange = { vm.simNotes[p.eval.key] = it },
                    onClear = { vm.simNotes.remove(p.eval.key) },
                )
            }

            item(key = "sim_graded") { GradedSection(vm, r, notes, f) }

            item(key = "sim_foot") {
                Text(
                    "Calcul : moyenne de chaque ressource/SAÉ pondérée par les coefs des évals, puis UE pondérées par les coefs " +
                        "de l'UE (+ bonus − malus), puis moyenne générale pondérée par les ECTS. Les ABS/EXC ne comptent pas. " +
                        "Seule la moyenne affichée par ScoDoc fait foi.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                )
            }
        }
    }
}

// ---------------------------------------------------------------------
// En-tête : moyenne simulée, écart, pastilles d'UE, verdict
// ---------------------------------------------------------------------

@Composable
private fun SimHeader(r: Releve, real: Sim.Result, sim: Sim.Result, focus: String?) {
    val main = if (focus != null) sim.ue(focus) else sim.general
    val base = if (focus != null) real.ue(focus) else real.general
    val color by animateColorAsState(noteColor(main), label = "simc")
    AppCard(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if (focus != null) "Moyenne simulée de $focus" else "Moyenne générale simulée",
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    val delta = if (main != null && base != null) main - base else null
                    Text(
                        when {
                            delta == null -> "Pas encore de note"
                            abs(delta) < 0.005 -> "= tes notes actuelles (${fmt(base!!)})"
                            delta > 0 -> "▲ ${signed(delta)} par rapport à maintenant (${fmt(base!!)})"
                            else -> "▼ ${signed(delta)} par rapport à maintenant (${fmt(base!!)})"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = when {
                            delta == null || abs(delta) < 0.005 -> MaterialTheme.colorScheme.onPrimaryContainer
                            delta > 0 -> Color(0xFF2E9E5B)
                            else -> Color(0xFFD64545)
                        },
                    )
                }
                Text(main?.let { fmt(it) } ?: "—", fontSize = 40.sp, fontWeight = FontWeight.Black, color = color)
            }

            if (r.ues.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(r.ues, key = { "c_" + it.code }) { ue ->
                        val v = sim.ue(ue.code)
                        val c = when {
                            v == null -> MaterialTheme.colorScheme.outline
                            v >= 10 -> Color(0xFF2E9E5B)
                            v >= 8 -> Color(0xFFE6891A)
                            else -> Color(0xFFD64545)
                        }
                        Column(
                            Modifier.clip(RoundedCornerShape(12.dp)).background(c.copy(alpha = if (focus == ue.code) 0.32f else 0.16f))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(ue.code, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            Text(v?.let { fmt(it) } ?: "—", fontWeight = FontWeight.Bold, color = c)
                        }
                    }
                }
                val graded = r.ues.mapNotNull { sim.ue(it.code) }
                val failing = graded.count { it < 10 }
                val verdict = when {
                    graded.isEmpty() -> "Pas encore assez de notes pour un verdict."
                    failing == 0 -> "✅ Toutes les UE notées sont au-dessus de 10."
                    failing == 1 -> "⚠️ 1 UE sous 10 dans ce scénario."
                    else -> "⚠️ $failing UE sous 10 dans ce scénario."
                }
                Spacer(Modifier.height(10.dp))
                Text(verdict, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer)
            }

            // Honnêteté : les moyennes partent de celles de ScoDoc ; si le relevé ne suffit pas à les
            // retrouver (notes pas encore publiées…), l'effet des notes simulées est une estimation.
            val official = if (focus != null) r.ue(focus)?.moyenne?.numeric else r.moyenne?.numeric
            val own = remember(r) { Sim.compute(r, calibrate = false) }
            val ownBase = if (focus != null) own.ue(focus) else own.general
            if (official != null && ownBase != null && abs(official - ownBase) > 0.05) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "ℹ️ Une partie des notes n'est pas encore visible dans ton relevé : la simulation part des " +
                        "moyennes de ScoDoc, l'effet des notes simulées reste une estimation.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
    }
}

// ---------------------------------------------------------------------
// Scénarios en 1 tap
// ---------------------------------------------------------------------

@Composable
private fun Scenarios(vm: MainViewModel, r: Releve, pending: List<Sim.Pending>) {
    fun fill(values: Map<String, Double>) {
        pending.forEach { vm.simNotes.remove(it.eval.key) }
        vm.simNotes.putAll(values)
    }
    val opts = listOf(
        "💀 Catastrophe (6)" to { fill(Sim.scenario(r, Sim.Scenario.Catastrophe)) },
        "😐 Comme d'hab" to { fill(Sim.scenario(r, Sim.Scenario.Habituel)) },
        "👥 Comme la promo" to { fill(Sim.scenario(r, Sim.Scenario.Promo)) },
        "🔥 Gros carton (16)" to { fill(Sim.scenario(r, Sim.Scenario.Top)) },
        "↺ Tout effacer" to { vm.simNotes.clear() },
    )
    Column {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(opts, key = { it.first }) { (label, action) ->
                AssistChip(onClick = action, label = { Text(label) })
            }
        }
        Text(
            "« Comme d'hab » = ta moyenne actuelle dans chaque matière · « Comme la promo » = la moyenne de la promo aux évals déjà passées.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
        )
    }
}

// ---------------------------------------------------------------------
// Objectifs : note minimum exacte sur tout ce qui reste
// ---------------------------------------------------------------------

@Composable
private fun Objectives(
    vm: MainViewModel, r: Releve, notes: Map<String, Double>, pending: List<Sim.Pending>,
    sim: Sim.Result, focus: String?,
) {
    val realGen = remember(r) { Sim.compute(r).general }
    var target by remember { mutableFloatStateOf(((realGen ?: 10.0).let { ceil(it) }.coerceIn(10.0, 18.0)).toFloat()) }
    val n = pending.size

    fun fillAll(x: Double) {
        val v = ceil(x * 2) / 2.0 // arrondi au demi-point supérieur, pour que l'objectif soit bien atteint
        pending.forEach { vm.simNotes[it.eval.key] = v.coerceIn(0.0, 20.0) }
    }

    AppCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 8.dp)) {
            if (n == 0) {
                Text("Plus aucune éval à venir : rien à viser.", Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
                return@Column
            }
            Text(
                "Note minimum à avoir PARTOUT sur les $n éval${if (n > 1) "s" else ""} restante${if (n > 1) "s" else ""}",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )

            val rows = buildList {
                if (focus == null) {
                    add("Valider toutes les UE (≥ 10)" to Sim.solve(r, notes, Sim.Target.AllUes(10.0)))
                } else {
                    add("$focus ≥ 10" to Sim.solve(r, notes, Sim.Target.OneUe(focus, 10.0)))
                }
                // UE en danger (sous 10 dans la simulation ou sur les vraies notes), hors UE déjà affichée
                r.ues.filter { it.code != focus && (sim.ue(it.code) ?: 99.0) < 10.0 }.forEach { ue ->
                    add("${ue.code} ≥ 10" to Sim.solve(r, notes, Sim.Target.OneUe(ue.code, 10.0)))
                }
            }
            rows.forEachIndexed { i, (label, need) ->
                if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                NeedRow(label, need) { fillAll(it) }
            }

            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
            val t = half(target)
            NeedRow("Moyenne générale ≥ ${fmt(t)}", Sim.solve(r, notes, Sim.Target.General(t))) { fillAll(it) }
            Slider(
                value = target, onValueChange = { target = it }, valueRange = 8f..18f,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
    }
}

@Composable
private fun NeedRow(label: String, need: Sim.Need, onApply: (Double) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(
                when (need) {
                    Sim.Need.Safe -> "✅ Déjà assuré, même avec 0 partout"
                    is Sim.Need.AtLeast -> "Il te faut au moins ${fmt(need.note)} de moyenne sur ce qui reste"
                    is Sim.Need.Impossible -> need.note?.let { "❌ Impossible : il faudrait ${fmt(it)}/20" }
                        ?: "❌ Impossible avec les évals qui restent"
                },
                style = MaterialTheme.typography.bodySmall,
                color = when (need) {
                    Sim.Need.Safe -> Color(0xFF2E9E5B)
                    is Sim.Need.Impossible -> Color(0xFFD64545)
                    is Sim.Need.AtLeast -> MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
        if (need is Sim.Need.AtLeast) {
            Spacer(Modifier.width(8.dp))
            Text(fmt(need.note), fontSize = 22.sp, fontWeight = FontWeight.Black, color = noteColor(need.note))
            TextButton(onClick = { onApply(need.note) }) { Text("Tester") }
        }
    }
}

// ---------------------------------------------------------------------
// Une éval avec son curseur
// ---------------------------------------------------------------------

@Composable
private fun EvalSlider(
    module: Module, e: Evaluation, value: Double?, realValue: Double?, impact: String?,
    onChange: (Double) -> Unit, onClear: () -> Unit,
) {
    val shownValue = value ?: realValue
    val a by animateFloatAsState(if (value != null) 1f else 0.45f, label = "sa")
    AppCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${module.code} · ${e.description}", style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val meta = listOfNotNull(
                        fmtDate(e.date), e.coef?.let { "coef ${fmt(it)}" },
                        realValue?.let { "réel ${fmt(it)}" }, impact,
                    ).joinToString(" · ")
                    Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Text(shownValue?.let { fmt(it) } ?: "—", fontSize = 22.sp, fontWeight = FontWeight.Black,
                    color = if (value != null) noteColor(value) else MaterialTheme.colorScheme.outline,
                    modifier = Modifier.padding(start = 8.dp))
                if (value != null) {
                    IconButton(onClick = onClear) { Icon(Icons.Default.Clear, "Effacer") }
                } else Spacer(Modifier.width(12.dp))
            }
            Slider(
                value = (shownValue ?: 10.0).toFloat(),
                onValueChange = { onChange(half(it)) },
                valueRange = 0f..20f,
                modifier = Modifier.alpha(a),
            )
        }
    }
}

// ---------------------------------------------------------------------
// « Et si j'avais eu… » : notes déjà reçues, modifiables
// ---------------------------------------------------------------------

@Composable
private fun GradedSection(vm: MainViewModel, r: Releve, notes: Map<String, Double>, focus: String?) {
    var open by remember { mutableStateOf(false) }
    val graded = r.modules
        .filter { m -> focus == null || r.ue(focus)?.modules?.any { it.code == m.code && (it.coef ?: 0.0) > 0 } == true }
        .flatMap { m -> m.evaluations.mapNotNull { e -> Sim.realNote(e)?.let { Triple(m, e, it) } } }
    if (graded.isEmpty()) return
    val changed = graded.count { notes.containsKey(it.second.key) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { open = !open }.padding(top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                SectionTitle("Et si j'avais eu… (${graded.size} notes reçues)")
                Text(
                    if (changed > 0) "$changed note${if (changed > 1) "s" else ""} modifiée${if (changed > 1) "s" else ""}"
                    else "Change une note déjà reçue pour voir ce que ça aurait donné",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
            Icon(if (open) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, null)
        }
        if (open) {
            if (changed > 0) {
                TextButton(onClick = { graded.forEach { vm.simNotes.remove(it.second.key) } }) { Text("Remettre les vraies notes") }
            }
            graded.sortedByDescending { it.second.date ?: "" }.forEach { (m, e, realV) ->
                Box { EvalSlider(m, e, notes[e.key], realV, null, onChange = { vm.simNotes[e.key] = it }, onClear = { vm.simNotes.remove(e.key) }) }
            }
        }
    }
}

/** Bouton d'accès au simulateur (accueil, onglet Notes, détail d'une UE). */
@Composable
fun SimulatorButton(title: String = "🧮 Simulateur", subtitle: String = "Ce qu'il te faut pour valider, et l'effet de chaque éval", onClick: () -> Unit) {
    AppCard(
        Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
        }
    }
}
