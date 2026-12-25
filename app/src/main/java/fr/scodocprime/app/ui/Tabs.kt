package fr.scodocprime.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.scodocprime.app.data.Absence
import fr.scodocprime.app.data.Module
import fr.scodocprime.app.data.NewNote
import fr.scodocprime.app.data.NoteEvent
import fr.scodocprime.app.data.NoteVal
import fr.scodocprime.app.data.Releve
import fr.scodocprime.app.data.Ue
import fr.scodocprime.app.data.absTotals
import fr.scodocprime.app.data.absUnit
import fr.scodocprime.app.data.absWithoutDetail
import fr.scodocprime.app.data.latestNotes
import fr.scodocprime.app.data.notesCount
import fr.scodocprime.app.data.notesOutsideHistory
import fr.scodocprime.app.data.semNames
import fr.scodocprime.app.data.toD
import fr.scodocprime.app.edt.foldSearch
import fr.scodocprime.app.edt.formatLongDay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

fun LazyListScope.homeTab(vm: MainViewModel, now: Long) {
    val r = vm.releve
    if (r == null) {
        item(key = "empty") { if (vm.loading) LoadingCards(150.dp) else NoReleve(vm) }
        return
    }
    item(key = "header") {
        HeaderCard(r) { vm.openAbsences() }
    }
    val latest = latestNotes(r, vm.events, vm.selected)
    item(key = "recent_title") {
        Row(Modifier.padding(start = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Dernières notes", Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (latest.size > 0) TextButton(onClick = { vm.openNews() }) { Text("Tout voir", color = rootInk(MaterialTheme.colorScheme.primary)) }
        }
    }
    if (latest.size == 0) item(key = "recent_none") { CardSlot(0) { InfoCard("Pas encore de note ce semestre.") } }
    cardItems(latest.events, 0, key = { "recent_" + it.key }) { e ->
        RecentRow(e.moduleCode, e.moduleTitre, e.description, e.value, relTime(e.ts, now), !e.read) { vm.openEvent(e) }
    }
    cardItems(latest.others, latest.events.size, key = { "latest_" + it.eval.key }) { n -> KnownNoteRow(vm, n) }

    if (r.ues.isNotEmpty()) {
        item(key = "ue_title") { SectionTitle("Compétences (UE)") }
        cardItems(r.ues, maxOf(latest.size, 1), key = { "ue_" + it.code }) { ue -> UeCard(ue) { vm.open(Route.UeDetail(ue.code)) } }
    }
}

@Composable
private fun NoReleve(vm: MainViewModel) = InfoCard(
    if (vm.sessionProblem != null || vm.error != null) "Aucun relevé enregistré sur ce téléphone pour l'instant."
    else "Aucun relevé pour l'instant. Tire vers le bas pour actualiser.",
)

@Composable
fun HeaderCard(r: Releve, onAbsences: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val vocab = LocalAppTheme.current.vocab
    val kawaii = LocalKawaii.current
    val swing = if (kawaii && LocalMotion.current.on)
        loop(900, "wobble", to = 2.4f, easing = androidx.compose.animation.core.FastOutSlowInEasing, mode = androidx.compose.animation.core.RepeatMode.Reverse)
    else null
    fun wobble() = swing?.let { it.value - 1.2f } ?: 0f
    var pressed by remember { mutableStateOf(0) }
    val scale by androidx.compose.animation.core.animateFloatAsState(
        if (pressed % 2 == 1) 1.08f else 1f, label = "tap",
        finishedListener = { if (pressed % 2 == 1) pressed++ },
    )
    val spec = LocalAppTheme.current
    val ink = cs.onBackground
    val soft = rootInk(cs.onSurfaceVariant)
    val hasAverage = r.moyenne?.numeric != null
    val big = rootInk(if (hasAverage && spec.light == null && spec.dark == null) noteColor(r.moyenne?.numeric) else cs.primary, 3f)
    val shadow = if (spec.deco != Deco.None)
        androidx.compose.ui.graphics.Shadow(LocalRootBackground.current.takeIf { it.alpha > 0f }?.copy(alpha = 0.9f) ?: cs.surface.copy(alpha = 0.9f), blurRadius = 10f)
    else null
    fun st(base: androidx.compose.ui.text.TextStyle) = if (shadow != null) base.copy(shadow = shadow) else base
    Box(
        Modifier
            .fillMaxWidth()
            .then(if (spec.legendary) legendHeaderModifier(spec.id) else Modifier)
            .graphicsLayer { rotationZ = wobble() },
    ) {
        if (spec.legendary) LegendHeaderBackdrop(spec.id, r, Modifier.matchParentSize())
        if (kawaii) Sparkles(Modifier.matchParentSize())
        val portraitMod = Modifier.align(Alignment.TopEnd).padding(12.dp).width(96.dp).height(128.dp)
            .graphicsLayer { rotationZ = 4f - wobble() * 3 }
        if (kawaii) KawaiiPortrait(portraitMod)
        Column(Modifier.padding(horizontal = if (spec.id == "noiror" || spec.id == "aquarium") 16.dp else 4.dp, vertical = 10.dp)) {
            val endGap = if (kawaii) Modifier.padding(end = 104.dp) else Modifier
            r.nom?.let { Text(it, color = ink, style = st(MaterialTheme.typography.titleMedium), fontWeight = FontWeight.SemiBold, modifier = endGap) }
            val sub = listOfNotNull(r.titreSemestre, r.formation).joinToString(" · ")
            if (sub.isNotEmpty()) Text(sub, color = soft, style = st(MaterialTheme.typography.bodySmall), modifier = endGap)
            Spacer(Modifier.height(16.dp))
            Text(
                vocab.moyenne,
                color = soft, style = st(MaterialTheme.typography.labelLarge),
                modifier = endGap,
            )
            if (!hasAverage) Text("Pas encore de moyenne", color = ink, style = st(MaterialTheme.typography.titleLarge), modifier = endGap.padding(vertical = 6.dp))
            else Row(
                verticalAlignment = Alignment.Bottom,
                modifier = Modifier
                    .graphicsLayer { scaleX = scale; scaleY = scale }
                    .pointerInput(Unit) { detectTapGestures { pressed++ } },
            ) {
                val moyBrush = if (spec.legendary) legendMoyenneBrush(spec.id) else null
                val moyStyle = st(androidx.compose.ui.text.TextStyle(color = big, fontSize = 56.sp, fontWeight = FontWeight.Black, lineHeight = 60.sp,
                    fontFamily = MaterialTheme.typography.displaySmall.fontFamily))
                AnimatedMoyenne(
                    r.moyenne?.value,
                    if (moyBrush != null) moyStyle.copy(brush = moyBrush) else moyStyle,
                )
                Text(" /20", color = soft, fontSize = 20.sp, style = st(MaterialTheme.typography.bodyLarge), modifier = Modifier.padding(bottom = 8.dp))
            }
            vocab.comment?.let { comment ->
                Text(
                    comment(r.moyenne?.numeric),
                    color = ink, fontWeight = FontWeight.Bold, style = st(MaterialTheme.typography.titleSmall),
                    modifier = endGap,
                )
            }
            Spacer(Modifier.height(12.dp))
            val stats = listOfNotNull(
                r.rang?.let { Triple(vocab.rang, it, null) },
                r.ects?.let { Triple("ECTS", it, null) },
                r.absTotal?.let { Triple("Absences", fmt(it) + (r.absTotals().injust?.takeIf { n -> n > 0 }?.let { n -> " (${fmt(n)} inj.)" } ?: ""), onAbsences) },
            )
            EvenRows(stats, 84.dp) { (label, value, onClick) -> Stat(label, value, ::st, Modifier.weight(1f), onClick) }
            promoLine(r.moyenne)?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = soft, style = st(MaterialTheme.typography.bodySmall))
            }
            r.situation?.let {
                Spacer(Modifier.height(8.dp))
                Text(
                    it.replace(Regex("<[^>]*>"), " ").replace(Regex("\\s+"), " ").trim(),
                    color = ink, style = st(MaterialTheme.typography.bodySmall),
                )
            }
        }
    }
}

@Composable
private fun Stat(
    label: String,
    value: String,
    st: (androidx.compose.ui.text.TextStyle) -> androidx.compose.ui.text.TextStyle,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier
            .then(if (onClick != null) Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClickLabel = "Voir le détail", onClick = onClick) else Modifier)
            .then(
                if (LocalAppTheme.current.card == CardKind.Glass) legendCardModifier(LocalAppTheme.current.id)
                else Modifier.border(1.dp, cs.outline.copy(alpha = 0.55f), RoundedCornerShape(14.dp)),
            )
            .padding(horizontal = 10.dp, vertical = 7.dp),
    ) {
        Text(label, color = rootInk(cs.onSurfaceVariant), style = st(MaterialTheme.typography.labelSmall), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            value, color = cs.onBackground, style = st(MaterialTheme.typography.titleSmall),
            fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun RecentRow(code: String, titre: String, desc: String, value: String?, meta: String?, isNew: Boolean, onClick: () -> Unit) {
    AppCard(Modifier.fillMaxWidth(), onClick = onClick) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        moduleLabel(code, titre), Modifier.weight(1f, fill = false), style = MaterialTheme.typography.labelMedium,
                        color = onCard(MaterialTheme.colorScheme.primary), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    if (isNew) {
                        Spacer(Modifier.width(8.dp))
                        NewBadge()
                    }
                }
                Text(desc, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                meta?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            Spacer(Modifier.width(12.dp))
            NotePill(value, value?.let { fr.scodocprime.app.data.Tracker.isReal(it) } == true)
        }
    }
}

@Composable
private fun KnownNoteRow(vm: MainViewModel, n: NewNote) {
    RecentRow(n.module.code, n.module.titre, n.eval.description, n.eval.note?.value, fmtDate(n.eval.date), false) {
        vm.open(Route.ModuleDetail(n.module.code, n.eval.key))
    }
}

private fun moduleLabel(code: String, titre: String) = androidx.compose.ui.text.buildAnnotatedString {
    pushStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.Bold))
    append(code)
    pop()
    if (titre.isNotBlank() && titre != code) append(" · $titre")
}

private fun promoLine(n: NoteVal?, average: String = "moyenne"): String? = listOfNotNull(
    n?.moy.toD()?.let { "$average ${fmt(it)}" }, n?.min.toD()?.let { "min ${fmt(it)}" }, n?.max.toD()?.let { "max ${fmt(it)}" },
).ifEmpty { null }?.let { "Promo\u00A0: " + it.joinToString(" · ").glued() }

@Composable
fun UeCard(ue: Ue, onClick: (() -> Unit)? = null) {
    val color = parseColor(ue.color, MaterialTheme.colorScheme.primary)
    val v = ue.moyenne?.numeric
    AppCard(Modifier.fillMaxWidth(), onClick = onClick) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            if (LocalAppTheme.current.card != CardKind.Glass) Box(Modifier.width(8.dp).fillMaxHeight().background(color))
            Column(Modifier.weight(1f).padding(16.dp)) {
                if (onClick != null) Text(ue.code, style = MaterialTheme.typography.labelMedium, color = ueInk(color), fontWeight = FontWeight.Bold)
                Text(ue.titre, style = MaterialTheme.typography.bodyLarge, maxLines = if (onClick != null) 3 else 5, overflow = TextOverflow.Ellipsis)
                val details = listOfNotNull(
                    ue.rang?.let { "Rang ${it.replace(" / ", "/")}" },
                    ue.ects?.let { "ECTS ${it.replace(" / ", "/")}" },
                )
                if (details.isNotEmpty()) {
                    Text(details.joinToString(" · ").glued(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                (if (onClick == null) promoLine(ue.moyenne, "moy.") else ue.moyenne?.moy.toD()?.let { "Moyenne de la promo\u00A0: ${fmt(it)}" })?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row(Modifier.padding(end = if (onClick != null) 8.dp else 16.dp).align(Alignment.CenterVertically), verticalAlignment = Alignment.CenterVertically) {
                Text(fmt(ue.moyenne?.value), fontSize = 26.sp, fontWeight = FontWeight.Black, style = androidx.compose.material3.LocalTextStyle.current.merge(ueGradeStyle(v, onCard(noteColor(v), 3f))))
                if (onClick != null) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

fun LazyListScope.notesTab(vm: MainViewModel) {
    val r = vm.releve
    if (r != null) item(key = "sim_btn") {
        CardSlot(NO_COLOR) { SimulatorButton { vm.open(Route.Simulator(vm.filter.takeIf { f -> r.ue(f) != null })) } }
    }
    item(key = "search") {
        OutlinedTextField(
            value = vm.query,
            onValueChange = { vm.query = it },
            placeholder = { Text("Rechercher une matière, un DS…", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            trailingIcon = {
                if (vm.query.isNotEmpty()) IconButton(onClick = { vm.query = "" }) { Icon(Icons.Default.Clear, "Effacer") }
            },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            colors = fieldColors(),
            modifier = Modifier.fillMaxWidth(),
        )
    }
    if (r == null) {
        item(key = "notes_empty") { if (vm.loading) LoadingCards() else NoReleve(vm) }
        return
    }
    item(key = "filters") {
        val opts = listOf("all" to "Tout") + r.ues.map { it.code to it.code } + listOf("res" to "Ressources", "sae" to "SAÉ")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item(key = "sort") { SortSelector(vm) }
            items(opts, key = { "f_" + it.first }) { (k, label) ->
                FilterChip(selected = vm.filter == k, onClick = { vm.filter = k }, label = { Text(label) }, colors = chipColors())
            }
        }
    }

    val q = foldSearch(vm.query)
    fun hit(s: String) = q in foldSearch(s)
    val ueCodes = r.ue(vm.filter)?.modules?.map { it.code }?.toSet()
    val list = r.modules
        .filter {
            when (vm.filter) {
                "all" -> true
                "res" -> !it.sae
                "sae" -> it.sae
                else -> ueCodes?.contains(it.code) ?: true
            }
        }
        .filter { m ->
            q.isEmpty() || hit(m.code) || hit(m.titre) || m.evaluations.any { hit(it.description) }
        }
        .let { l ->
            when (vm.sort) {
                SortMode.Code -> l.sortedBy { it.code }
                SortMode.Moyenne -> l.sortedByDescending { r.moyenneTri(it.code) ?: -1.0 }
                SortMode.Recent -> l.sortedByDescending { it.lastDate ?: "" }
            }
        }
    if (list.isEmpty()) {
        item(key = "none") { CardSlot(0) { InfoCard(if (r.modules.isEmpty()) "Aucune matière pour l'instant dans ce semestre." else "Aucune matière ne correspond.") } }
    } else {
        val hl = vm.highlights
        cardItems(list, 0, key = { "m_" + it.code }) { m -> ModuleRow(m, r.moyennesUe(m.code), r.uesOf(m.code).isNotEmpty(), m.evaluations.any { it.key in hl }) { vm.open(Route.ModuleDetail(m.code)) } }
    }
}

@Composable
private fun SortSelector(vm: MainViewModel) {
    var open by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = vm.sort != SortMode.Code, onClick = { open = true },
            label = { Text("Tri\u00A0: ${vm.sort.label}") },
            trailingIcon = { Icon(Icons.Default.ArrowDropDown, null, Modifier.size(18.dp)) },
            colors = chipColors(),
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            SortMode.entries.forEach { s ->
                DropdownMenuItem(text = { Text(s.label) }, onClick = { vm.sort = s; open = false })
            }
        }
    }
}

@Composable
private fun ModuleRow(m: Module, avgs: List<Pair<String, Double>>, inUe: Boolean, hasNew: Boolean, onClick: () -> Unit) {
    AppCard(
        Modifier.fillMaxWidth(), onClick = onClick,
        border = if (hasNew) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(m.code, style = MaterialTheme.typography.labelMedium, color = onCard(MaterialTheme.colorScheme.primary), fontWeight = FontWeight.Bold)
                    if (m.sae && !foldSearch(m.code).startsWith("sae")) {
                        Spacer(Modifier.width(6.dp))
                        Text("SAÉ", style = MaterialTheme.typography.labelSmall, color = onCard(MaterialTheme.colorScheme.tertiary))
                    }
                    if (hasNew) {
                        Spacer(Modifier.width(8.dp))
                        NewBadge()
                    }
                }
                Text(m.titre, style = MaterialTheme.typography.bodyLarge, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Text(
                    notesCount(m),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(8.dp))
            when {
                avgs.distinctBy { it.second }.size == 1 -> Text(fmt(avgs[0].second), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = onCard(noteColor(avgs[0].second)))
                avgs.size > 1 -> Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    avgs.forEach { (ue, v) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(ue, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.width(6.dp))
                            Text(fmt(v), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = onCard(noteColor(v)))
                        }
                    }
                }
                inUe -> Text("—", fontSize = 20.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun dayOf(ts: Long) = Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault())

internal fun dayLabel(ts: Long, now: Long): String {
    val day = dayOf(ts).toLocalDate()
    val today = dayOf(now).toLocalDate()
    return when (day) {
        today -> "Aujourd'hui"
        today.minusDays(1) -> "Hier"
        else -> formatLongDay(day)
    }
}

internal fun timeUnder(ts: Long, now: Long): String =
    if (dayOf(ts).toLocalDate() == dayOf(now).toLocalDate()) relTime(ts, now) else dayOf(ts).let { "à ${it.hour}h${"%02d".format(it.minute)}" }

fun LazyListScope.newsTab(vm: MainViewModel, now: Long) {
    val events = vm.events
    val others = vm.releve?.let { notesOutsideHistory(it, events, vm.selected) }.orEmpty()
    if (events.isEmpty() && others.isEmpty()) {
        item(key = "news_empty") {
            InfoCard(LocalAppTheme.current.vocab.emptyNews)
        }
        return
    }
    val sems = semNames(vm.semestres)
    var slot = 0
    events.groupBy { dayLabel(it.ts, now) }.forEach { (day, list) ->
        item(key = "day_$day") { SectionTitle(day) }
        cardItems(list, slot, key = { "ev_" + it.semId + it.key + it.ts }) { e ->
            NewsRow(e, timeUnder(e.ts, now), if (e.semId != vm.selected) sems[e.semId] else null) { vm.openEvent(e) }
        }
        slot += list.size
    }
    if (events.isNotEmpty()) item(key = "news_clear") {
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { vm.clearHistory() }) { Text("Effacer l'historique", color = rootInk(MaterialTheme.colorScheme.primary)) }
            Text(
                "Tes notes restent dans ton relevé.", Modifier.padding(start = 8.dp),
                style = MaterialTheme.typography.bodySmall, color = rootInk(MaterialTheme.colorScheme.onSurfaceVariant),
            )
        }
    }
    if (others.isNotEmpty()) {
        item(key = "news_known") { SectionTitle("Déjà dans ton relevé") }
        cardItems(others, slot, key = { "known_" + it.eval.key }) { n -> KnownNoteRow(vm, n) }
    }
}

@Composable
private fun NewsRow(e: NoteEvent, time: String, semLabel: String?, onClick: () -> Unit) {
    AppCard(Modifier.fillMaxWidth(), onClick = onClick) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(10.dp).clip(CircleShape)
                    .background(if (e.read) Color.Transparent else MaterialTheme.colorScheme.primary)
                    .semantics { if (!e.read) contentDescription = "Pas encore lue" },
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    moduleLabel(e.moduleCode, e.moduleTitre), style = MaterialTheme.typography.labelMedium,
                    color = onCard(MaterialTheme.colorScheme.primary), maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    e.description, style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (e.read) FontWeight.Normal else FontWeight.SemiBold,
                )
                val meta = listOfNotNull(if (e.changed) "note modifiée $time" else time, e.moy.toD()?.let { "moy. promo ${fmt(it)}" }, semLabel).joinToString(" · ")
                Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(12.dp))
            NotePill(e.value, fr.scodocprime.app.data.Tracker.isReal(e.value))
        }
    }
}

fun LazyListScope.absencesTab(vm: MainViewModel) {
    val r = vm.releve
    if (r == null) {
        item(key = "abs_empty") { if (vm.loading) LoadingCards(110.dp) else NoReleve(vm) }
        return
    }
    val list = r.absences
    item(key = "abs_summary") { CardSlot(0) { AbsSummary(r) } }

    if (list.isEmpty()) {
        item(key = "abs_nodetail") {
            InfoCard(absWithoutDetail(r.absTotals().total))
        }
        return
    }

    item(key = "abs_filters") {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(ABS_FILTERS) { i, l ->
                FilterChip(selected = vm.absFilter == i, onClick = { vm.absFilter = i }, label = { Text(l) }, colors = chipColors())
            }
        }
    }

    val byMatiere = list.filter { !it.isRetard }.groupBy { it.matiere ?: "Sans matière" }
        .mapValues { it.value.size }.entries.sortedByDescending { it.value }
    if (byMatiere.size > 1 && vm.absFilter == 0) {
        item(key = "abs_by_mat") {
            AppCard(Modifier.fillMaxWidth(), spectrum = 1) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Séances manquées par matière", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    val maxN = byMatiere.first().value.toFloat()
                    byMatiere.take(ABS_BARS).forEach { (mat, n) ->
                        Column {
                            Row {
                                Text(mat, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f).padding(end = 8.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("$n", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                            }
                            LinearProgressIndicator(
                                progress = { n / maxN },
                                modifier = Modifier.padding(top = 3.dp).fillMaxWidth().height(6.dp),
                                trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f),
                                gapSize = 0.dp, drawStopIndicator = {},
                            )
                        }
                    }
                    if (byMatiere.size > ABS_BARS) Text(
                        (byMatiere.size - ABS_BARS).let { if (it == 1) "et 1 autre matière" else "et $it autres matières" },
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    val filtered = when (vm.absFilter) {
        1 -> list.filter { !it.justifie && !it.isRetard }
        2 -> list.filter { it.justifie && !it.isRetard }
        3 -> list.filter { it.isRetard }
        else -> list
    }
    if (filtered.isEmpty()) {
        item(key = "abs_none") { InfoCard(if (vm.absFilter == 2) "Aucune absence justifiée." else "Rien ici, bien joué.") }
    } else {
        item(key = "abs_list_title") { SectionTitle("Détail") }
        cardItems(filtered.withIndex().toList(), 2, key = { "abs_" + it.index }) { (_, a) -> AbsenceRow(a) }
    }
}

private val ABS_FILTERS = listOf("Toutes", "Injustifiées", "Justifiées", "Retards")
private const val ABS_BARS = 8

@Composable
private fun AbsSummary(r: Releve) {
    val retards = r.absences.count { it.isRetard }
    val t = r.absTotals()
    val injColor = when {
        t.injust == null -> MaterialTheme.colorScheme.onSurfaceVariant
        t.injust > 0 -> Color(0xFFD64545)
        else -> Color(0xFF43A047)
    }
    val stats = listOfNotNull(
        Triple("Total", t.total?.let { fmt(it) } ?: "—", MaterialTheme.colorScheme.primary),
        Triple("Injustifiées", t.injust?.let { fmt(it) } ?: "—", injColor),
        Triple("Justifiées", t.just?.let { fmt(it) } ?: "—", Color(0xFF43A047)),
        if (retards > 0) Triple("Retards", "$retards", Color(0xFFE6891A)) else null,
    )
    AppCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 20.dp)) {
            EvenRows(stats, 66.dp) { (label, value, color) -> BigStat(label, value, onCard(color, 3f), Modifier.weight(1f)) }
            r.absMetrique?.let {
                Spacer(Modifier.height(10.dp))
                Text(absUnit(it), Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun BigStat(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 30.sp, fontWeight = FontWeight.Black, color = color)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

private fun absDay(date: String?): String? = date?.let { d -> runCatching { formatLongDay(LocalDate.parse(d)) }.getOrNull() ?: fmtDate(d) }

@Composable
private fun AbsenceRow(a: Absence) {
    val (label, base) = when {
        a.isRetard -> "Retard" to Color(0xFFE6891A)
        a.justifie -> "Justifiée" to Color(0xFF43A047)
        else -> "Injustifiée" to Color(0xFFD64545)
    }
    val color = tintInk(base)
    AppCard(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                val hours = listOfNotNull(a.debut, a.fin).joinToString(" – ")
                Text(
                    listOfNotNull(absDay(a.date), hours.ifEmpty { null }).joinToString(" · "),
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(a.matiere ?: "Matière non précisée", style = MaterialTheme.typography.bodyLarge, maxLines = 3, overflow = TextOverflow.Ellipsis)
                a.enseignant?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            Spacer(Modifier.width(8.dp))
            Surface(color = base.copy(alpha = 0.15f), shape = RoundedCornerShape(50)) {
                Text(label, color = color, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
            }
        }
    }
}
