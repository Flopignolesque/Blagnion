package fr.scodocprime.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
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

private fun half(v: Float): Double = (v * 2).roundToInt() / 2.0

private fun signed(d: Double): String = (if (d >= 0) "+" else "−") + fmt(abs(d))

@Composable
fun SimulatorScreen(vm: MainViewModel, ueCode: String?) {
    val r = vm.releve
    if (r == null || r.ues.isEmpty()) {
        DetailScaffold(vm, "Simulateur", r?.titreSemestre) { pad ->
            Box(Modifier.padding(pad).padding(16.dp)) {
                when {
                    r != null -> InfoCard("ScoDoc ne donne aucune UE pour ce semestre\u00A0: il n'y a pas de moyenne à simuler.")
                    vm.loading -> LoadingCards(150.dp)
                    else -> InfoCard("Il faut d'abord charger ton relevé. Actualise l'accueil, puis reviens ici.")
                }
            }
        }
        return
    }
    var focus by rememberSaveable { mutableStateOf(ueCode) }
    val f = focus?.takeIf { r.ue(it) != null }
    val notes = vm.sim.notes
    val typed = vm.sim.typed

    val real = remember(r) { Sim.compute(r) }
    val sim = remember(r, notes) { Sim.compute(r, notes) }
    val pending = remember(r) { Sim.pending(r) }
    val weights = remember(r, notes) { Sim.weights(r, notes) }

    fun countingIn(ue: String?) = pending.filter { ue == null || Sim.countsIn(r, it, ue) }
    val shown = countingIn(f)

    var confirmClear by remember { mutableStateOf(false) }
    if (confirmClear) AlertDialog(
        onDismissRequest = { confirmClear = false },
        title = { Text("Effacer tes simulations\u00A0?") },
        text = { Text(if (notes.size == 1) "La note simulée de ce semestre sera effacée." else "Les ${notes.size} notes simulées de ce semestre seront effacées.") },
        confirmButton = { TextButton(onClick = { confirmClear = false; vm.clearSimulation() }) { Text("Effacer") } },
        dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Annuler") } },
    )

    val title = f?.let { "Simulateur · $it" } ?: "Simulateur"
    val live = if (notes.isEmpty()) null else liveAverage(if (f != null) sim.ue(f) else sim.general, if (f != null) real.ue(f) else real.general)
    DetailScaffold(
        vm, title, live ?: r.titreSemestre, strong = live != null,
        actions = { if (notes.isNotEmpty()) TextButton(onClick = { confirmClear = true }) { Text("Effacer") } },
    ) { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "sim_head") { CardSlot(0) { SimHeader(r, real, sim, f) } }

            if (r.ues.size > 1) {
                item(key = "sim_focus") {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item { FilterChip(selected = f == null, onClick = { focus = null }, label = { Text("Tout le semestre") }, colors = chipColors()) }
                        items(r.ues, key = { "f_" + it.code }) { ue ->
                            FilterChip(selected = f == ue.code, onClick = { focus = ue.code }, label = { Text(ue.code) }, colors = chipColors())
                        }
                    }
                }
            }

            if (r.modules.all { it.evaluations.isEmpty() }) {
                item(key = "sim_empty") { InfoCard("ScoDoc n'a encore aucune évaluation pour ce semestre. Le simulateur servira dès qu'un prof en ajoutera une.") }
                return@LazyColumn
            }

            item(key = "sim_obj_t") { SectionTitle("Objectifs") }
            item(key = "sim_obj") { CardSlot(1) { Objectives(vm, r, typed, sim, f) { ue -> countingIn(ue).map { it.eval.key }.filter { it !in typed } } } }

            item(key = "sim_rem_t") {
                SectionTitle(if (shown.isEmpty()) "Évals restantes" else "Évals restantes · par matière")
            }
            if (shown.isEmpty()) {
                item(key = "sim_rem_none") {
                    InfoCard(
                        if (pending.isEmpty()) "Toutes les évaluations présentes sur ScoDoc sont notées. Si un prof en ajoute une, elle apparaîtra ici."
                        else "Aucune éval restante dans cette UE."
                    )
                }
            }
            cardItems(shown, 2, key = { "p_" + it.eval.key }) { p ->
                val w = weights[p.eval.key]
                val weight = if (f != null) w?.ues?.get(f) ?: 0.0 else w?.general ?: 0.0
                EvalSlider(
                    module = p.module, e = p.eval,
                    value = notes[p.eval.key], realValue = null,
                    impact = "1 point ici = ${signed(weight)} sur ${f?.let { "l'$it" } ?: "la générale"}",
                    onChange = { vm.simulate(p.eval.key, it) },
                    onClear = { vm.forgetSimulated(listOf(p.eval.key)) },
                )
            }

            item(key = "sim_graded") { GradedSection(vm, r, notes, f) }

        }
    }
}

private fun liveAverage(now: Double?, before: Double?): String? {
    if (now == null) return null
    val delta = before?.let { now - it }?.takeIf { abs(it) >= 0.005 }
    return "Moyenne simulée ${fmt(now)}" + (delta?.let { " (${signed(it)})" } ?: "")
}

@Composable
private fun SimHeader(r: Releve, real: Sim.Result, sim: Sim.Result, focus: String?) {
    val main = if (focus != null) sim.ue(focus) else sim.general
    val base = if (focus != null) real.ue(focus) else real.general
    val color by animateColorAsState(onCard(noteColor(main)), label = "simc")
    AppCard(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if (focus != null) "Moyenne simulée · $focus" else "Moyenne générale simulée",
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
                            delta > 0 -> onCard(Color(0xFF2E9E5B))
                            else -> onCard(Color(0xFFD64545))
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
                            Text(v?.let { fmt(it) } ?: "—", fontWeight = FontWeight.Bold, style = androidx.compose.material3.LocalTextStyle.current.merge(ueGradeStyle(v, onCard(c))))
                        }
                    }
                }
                val graded = r.ues.mapNotNull { sim.ue(it.code) }
                val failing = graded.count { Sim.isUnder(it, 10.0) }
                val verdict = when {
                    graded.isEmpty() -> "Pas encore assez de notes pour un verdict."
                    failing == 0 -> "Toutes les UE notées sont au-dessus de 10."
                    failing == 1 -> "1 UE sous 10 dans ce scénario."
                    else -> "$failing UE sous 10 dans ce scénario."
                }
                Spacer(Modifier.height(10.dp))
                Text(verdict, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }
    }
}

private fun effortColor(need: Double) = noteColor(if (need <= 10) 12.0 else if (need <= 14) 9.0 else 5.0)

@Composable
private fun Objectives(vm: MainViewModel, r: Releve, fixed: Map<String, Double>, sim: Sim.Result, focus: String?, free: (String?) -> List<String>) {
    val realGen = remember(r) { Sim.compute(r).general }
    var target by rememberSaveable { mutableFloatStateOf(((realGen ?: 10.0).let { ceil(it) }.coerceIn(10.0, 18.0)).toFloat()) }
    val n = free(focus).size
    val none = free(null).isEmpty()

    AppCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 8.dp)) {
            if (none && fixed.isEmpty()) {
                Text("Aucune évaluation à venir pour l'instant.", Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
                return@Column
            }
            if (n > 0 || focus == null || sim.ue(focus) != null) Text(
                when (n) {
                    0 -> if (fixed.isEmpty()) "Plus d'évaluation à venir dans cette UE" else "Avec les notes que tu as mises"
                    1 -> "Note minimale à la dernière évaluation"
                    else -> "Note minimale à chaque évaluation restante ($n)"
                },
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )

            val all = remember(r, fixed) { Sim.solve(r, fixed, Sim.Target.AllUes(10.0)) }
            val byUe = remember(r, fixed) { r.ues.associate { it.code to Sim.solve(r, fixed, Sim.Target.OneUe(it.code, 10.0)) } }
            val hardestUe = remember(byUe) { Sim.hardestUe(byUe) }
            val rows = buildList {
                if (focus == null) add(Triple("Valider toutes les UE (≥ 10)", null, all)) else add(Triple("$focus ≥ 10", focus, byUe.getValue(focus)))
                r.ues.filter { it.code != focus && Sim.isUnder(sim.ue(it.code), 10.0) }.forEach { ue ->
                    add(Triple("${ue.code} ≥ 10", ue.code, byUe.getValue(ue.code)))
                }
            }
            rows.forEachIndexed { i, (label, ue, need) ->
                if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                val hardest = if (focus == null && i == 0) hardestUe else null
                val why = hardest?.let { if (need is Sim.Need.Impossible) "L'UE qui bloque\u00A0: $it" else "L'UE qui demande le plus\u00A0: $it" }
                NeedRow(androidx.compose.ui.text.AnnotatedString(label), need, why, done = free(ue).isEmpty(), inUe = ue != null) { vm.tryNote(free(ue), it) }
            }

            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
            val t = half(target)
            val goal = androidx.compose.ui.text.buildAnnotatedString {
                append("Moyenne générale ≥ ")
                pushStyle(androidx.compose.ui.text.SpanStyle(color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Black, fontSize = 18.sp))
                append(fmt(t))
                pop()
            }
            NeedRow(
                goal, remember(r, fixed, t) { Sim.solve(r, fixed, Sim.Target.General(t)) },
                "Une UE faible peut être compensée par les autres", done = none, inUe = false,
            ) { vm.tryNote(free(null), it) }
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("8", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Slider(
                    value = target, onValueChange = { target = it }, valueRange = 8f..18f, colors = sliderColors(),
                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp).spokenAs("Moyenne générale visée", "${fmt(t)} sur 20"),
                )
                Text("18", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun sliderColors() = SliderDefaults.colors(inactiveTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f))

@Composable
private fun NeedRow(
    label: androidx.compose.ui.text.AnnotatedString, need: Sim.Need, note: String?, done: Boolean, inUe: Boolean, onApply: (Double) -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            val line = when (need) {
                Sim.Need.Safe -> if (done) "C'est bon avec ces notes" else "Déjà assuré, même avec 0 partout"
                Sim.Need.Nothing -> if (inUe) "Pas encore d'évaluation dans cette UE" else "Pas encore d'évaluation ce semestre"
                is Sim.Need.AtLeast -> "À avoir en moyenne sur ce qui reste".takeIf { note == null }
                is Sim.Need.Impossible -> need.note?.let { "Impossible\u00A0: il faudrait ${fmt(it)}/20" }
                    ?: if (done) "Pas atteint avec ces notes" else "Impossible avec les évals qui restent"
            }
            if (line != null) Text(
                line, style = MaterialTheme.typography.bodySmall,
                color = when (need) {
                    Sim.Need.Safe -> onCard(Color(0xFF2E9E5B))
                    is Sim.Need.Impossible -> onCard(Color(0xFFD64545))
                    is Sim.Need.AtLeast, Sim.Need.Nothing -> MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (need is Sim.Need.AtLeast) {
            Spacer(Modifier.width(8.dp))
            Text(fmt(need.note), fontSize = 22.sp, fontWeight = FontWeight.Black, color = onCard(effortColor(need.note)))
            TextButton(onClick = { onApply(need.note) }) { Text("Tester") }
        }
    }
}

private fun Modifier.spokenAs(name: String, value: String) = semantics { contentDescription = name; stateDescription = value }

@Composable
private fun EvalSlider(
    module: Module, e: Evaluation, value: Double?, realValue: Double?, impact: String?,
    onChange: (Double) -> Unit, onClear: () -> Unit,
) {
    val shownValue = value ?: realValue
    val a by animateFloatAsState(if (value != null) 1f else 0.45f, label = "sa")
    var typing by remember { mutableStateOf(false) }
    if (typing) NoteDialog("${module.code} · ${e.description}", shownValue, onDismiss = { typing = false }) {
        typing = false
        onChange(it)
    }
    AppCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${module.code} · ${e.description}", style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val meta = listOfNotNull(
                        fmtDate(e.date), e.coef?.let { "coef ${fmt(it)}" },
                        realValue?.let { if (Sim.isAbsent(e)) "réel ABS (compte comme 0)" else "réel ${fmt(it)}" },
                    ).joinToString(" · ")
                    listOfNotNull(meta.ifEmpty { null }, impact).forEach {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Text(shownValue?.let { fmt(it) } ?: "—", fontSize = 22.sp, fontWeight = FontWeight.Black,
                    color = if (value != null) onCard(noteColor(value)) else MaterialTheme.colorScheme.outline,
                    modifier = Modifier.padding(start = 8.dp).clip(RoundedCornerShape(10.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        .clickable(onClickLabel = "Écrire la note") { typing = true }
                        .padding(horizontal = 12.dp, vertical = 8.dp))
                if (value != null) {
                    IconButton(onClick = onClear) { Icon(Icons.Default.Clear, "Effacer") }
                } else Spacer(Modifier.width(12.dp))
            }
            Slider(
                value = (shownValue ?: 10.0).toFloat(),
                onValueChange = { onChange(half(it)) },
                valueRange = 0f..20f, colors = sliderColors(),
                modifier = Modifier.alpha(a).spokenAs("Note simulée, ${e.description}, ${module.code}", shownValue?.let { "${fmt(it)} sur 20" } ?: "Pas de note"),
            )
        }
    }
}

@Composable
internal fun NoteDialog(title: String, current: Double?, onDismiss: () -> Unit, onNote: (Double) -> Unit) {
    val start = current?.let { fmt(it) }.orEmpty()
    var text by remember { mutableStateOf(TextFieldValue(start, TextRange(0, start.length))) }
    val note = Sim.parseNote(text.text)
    val focus = remember { FocusRequester() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            LaunchedEffect(Unit) { focus.requestFocus() }
            OutlinedTextField(
                value = text, onValueChange = { if (Sim.isTyping(it.text)) text = it },
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                singleLine = true, suffix = { Text("/20") },
                isError = text.text.isNotEmpty() && note == null,
                supportingText = { Text("Entre 0 et 20") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { note?.let(onNote) }),
            )
        },
        confirmButton = { TextButton(onClick = { note?.let(onNote) }, enabled = note != null) { Text("Valider") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}

@Composable
private fun GradedSection(vm: MainViewModel, r: Releve, notes: Map<String, Double>, focus: String?) {
    var open by rememberSaveable { mutableStateOf(false) }
    val graded = r.modules
        .filter { m -> focus == null || r.ue(focus)?.modules?.any { it.code == m.code && (it.coef ?: 0.0) > 0 } == true }
        .flatMap { m -> m.evaluations.mapNotNull { e -> Sim.realNote(e)?.let { Triple(m, e, it) } } }
    if (graded.isEmpty()) return
    val changed = graded.count { notes.containsKey(it.second.key) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = if (open) "Replier" else "Déplier") { open = !open }
                .semantics { stateDescription = if (open) "Déplié" else "Replié" }.padding(top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                SectionTitle("Et si j'avais eu… (${graded.size} ${if (graded.size > 1) "notes reçues" else "note reçue"})")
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
                TextButton(onClick = { vm.forgetSimulated(graded.map { it.second.key }) }) { Text("Remettre les vraies notes") }
            }
            graded.sortedByDescending { it.second.date ?: "" }.forEach { (m, e, realV) ->
                Box { EvalSlider(m, e, notes[e.key], realV, null, onChange = { vm.simulate(e.key, it) }, onClear = { vm.forgetSimulated(listOf(e.key)) }) }
            }
        }
    }
}

@Composable
fun SimulatorButton(title: String = "Simulateur", subtitle: String = "Joue avec tes notes pour simuler ta moyenne", onClick: () -> Unit) {
    AppCard(
        Modifier.fillMaxWidth(), onClick = onClick,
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
