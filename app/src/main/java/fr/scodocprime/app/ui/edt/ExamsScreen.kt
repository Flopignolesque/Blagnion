package fr.scodocprime.app.ui.edt

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.scodocprime.app.data.Module
import fr.scodocprime.app.data.Releve
import fr.scodocprime.app.edt.CoefMatch
import fr.scodocprime.app.edt.Course
import fr.scodocprime.app.edt.Filter
import fr.scodocprime.app.edt.FlopError
import fr.scodocprime.app.edt.GroupIndex
import fr.scodocprime.app.edt.Target
import fr.scodocprime.app.edt.Tutor
import fr.scodocprime.app.edt.addWeeks
import fr.scodocprime.app.edt.countdown
import fr.scodocprime.app.edt.examCoefs
import fr.scodocprime.app.edt.examLabel
import fr.scodocprime.app.edt.formatGap
import fr.scodocprime.app.edt.formatLongDay
import fr.scodocprime.app.edt.formatTime
import fr.scodocprime.app.edt.isoWeekOf
import fr.scodocprime.app.edt.modulesWithCoef
import fr.scodocprime.app.edt.targetTitle
import fr.scodocprime.app.edt.tutorName
import fr.scodocprime.app.edt.upcomingExams
import fr.scodocprime.app.ui.Fresh
import fr.scodocprime.app.ui.MainViewModel
import fr.scodocprime.app.ui.Route
import fr.scodocprime.app.ui.Tab
import fr.scodocprime.app.ui.fmt
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

const val EXAM_WEEKS = 6

@Composable
fun ExamsTab(vm: MainViewModel) {
    val ctx = LocalContext.current
    val client = remember { EdtViewModel.sharedClient(ctx) }
    val dept = vm.prefs.edtDept
    val key = vm.prefs.edtGroup
    val now = rememberNow()
    var weeks by rememberSaveable { mutableIntStateOf(EXAM_WEEKS) }
    var index by remember { mutableStateOf<GroupIndex?>(null) }
    var tutors by remember { mutableStateOf<Map<String, Tutor>>(emptyMap()) }
    var busy by remember { mutableStateOf(true) }
    var pulled by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf<Course?>(null) }
    var picking by remember { mutableStateOf<Course?>(null) }
    val releves by produceState(emptyList<Releve>(), vm.releve) { value = vm.allReleves() }
    val start = isoWeekOf(now.toLocalDate())
    val loaded = remember(start) { mutableStateMapOf<Int, List<Course>>() }

    LaunchedEffect(weeks, vm.edtRefreshTick, start) {
        if (dept == null || key == null) return@LaunchedEffect
        busy = true
        vm.edtFresh[Tab.Exams] = (vm.edtFresh[Tab.Exams] ?: Fresh()).copy(busy = true)
        if (index == null) index = client.storedGroupIndex(dept)
        for (i in 0 until weeks) if (i !in loaded) client.storedCourses(dept, addWeeks(start, i))?.let { loaded[i] = it.value }
        var failed = false
        try { index = client.groupIndex(dept) } catch (e: FlopError) { failed = true }
        tutors = try { client.tutors(dept).associateBy { it.username } } catch (e: FlopError) { tutors }
        coroutineScope {
            (0 until weeks).map { i ->
                async {
                    val w = addWeeks(start, i)
                    try {
                        loaded[i] = client.courses(dept, w)
                        client.offlineSince(client.scheduledCoursesPath(dept, w)) != null
                    } catch (e: FlopError) { true }
                }
            }.forEach { if (it.await()) failed = true }
        }
        vm.edtFresh[Tab.Exams] = Fresh(withContext(Dispatchers.IO) { client.fetchedAt(dept, start) }, failed)
        busy = false
        pulled = false
    }

    EdtSurface {
        if (dept == null || key == null) {
            StateBox {
                Text("Choisis d'abord ton groupe", fontWeight = FontWeight.Bold)
                Text("Les examens affichés sont ceux du groupe réglé dans l'emploi du temps.", textAlign = TextAlign.Center, color = edtMuted())
                Button(onClick = { vm.tab = Tab.Edt }) { Text("Ouvrir l'emploi du temps") }
            }
            return@EdtSurface
        }
        val idx = index
        val exams = if (idx == null) emptyList() else upcomingExams(loaded.toSortedMap().values.flatten(), Filter.Group(key, idx), now)
        PullBox(pulled, onRefresh = { pulled = true; vm.refreshEdt() }) {
            ExamList(
                exams, targetTitle(Target.Group(key), idx, tutors, emptyList()), weeks, busy, now.toLocalDate(), tutors,
                missing = idx == null || (0 until weeks).any { it !in loaded },
                hasReleve = releves.isNotEmpty(),
                showGroups = idx?.nodes?.get(key)?.children?.isNotEmpty() == true,
                onRetry = { vm.refreshEdt() },
                coefs = { examCoefs(it.moduleAbbrev, it.moduleName, releves, vm.examLinks["$dept|${it.moduleAbbrev}"]) },
                onPick = { picking = it },
                onOpen = { open = it }, onMore = { weeks += EXAM_WEEKS },
            )
        }
        picking?.let { c ->
            ModulePicker(
                c.moduleName.ifEmpty { c.moduleAbbrev }, releves.flatMap { modulesWithCoef(it) }.distinctBy { it.code },
                current = vm.examLinks["$dept|${c.moduleAbbrev}"],
                onPick = { vm.linkExam("$dept|${c.moduleAbbrev}", it); picking = null }, onClose = { picking = null },
            )
        }
        open?.let { c ->
            CourseSheet(
                course = c, tutors = tutors, onClose = { open = null },
                onTimetable = { t -> open = null; vm.open(Route.EdtTimetable(dept, t, c.week, c.day)) },
                onLister = { t -> open = null; vm.open(Route.EdtLister(dept, t)) },
            )
        }
    }
}

@Composable
fun ExamList(
    exams: List<Course>, group: String, weeks: Int, busy: Boolean, today: LocalDate, tutors: Map<String, Tutor>,
    missing: Boolean, hasReleve: Boolean, onRetry: () -> Unit,
    coefs: (Course) -> CoefMatch?, onPick: (Course) -> Unit, onOpen: (Course) -> Unit, onMore: () -> Unit, showGroups: Boolean = false,
) {
    val muted = edtMuted()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(group, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        when {
            exams.isNotEmpty() -> Text("${exams.size} examen${if (exams.size > 1) "s" else ""} sur les $weeks prochaines semaines", color = muted)
            busy -> Skeletons()
            missing -> {
                Text("Impossible de charger les examens", fontWeight = FontWeight.Bold)
                Text("Vérifie ta connexion, puis réessaie. Il y en a peut-être de prévus.", color = muted)
                Button(onClick = onRetry) { Text("Réessayer") }
            }
            else -> {
                Text("Aucun examen annoncé", fontWeight = FontWeight.Bold)
                Text("Rien dans l'emploi du temps sur les $weeks prochaines semaines.", color = muted)
            }
        }
        if (exams.isNotEmpty() && missing && !busy) Text("Liste peut-être incomplète\u00A0: certaines semaines n'ont pas pu être chargées.", color = muted, fontSize = 13.sp)
        for (c in exams) ExamCard(c, today, tutors, showGroups, hasReleve, coefs(c), onPick = { onPick(c) }) { onOpen(c) }
        if (exams.isNotEmpty() && hasReleve) {
            Text("Le coef est celui de la matière entière\u00A0: l'examen n'en est souvent qu'une partie.", color = muted, fontSize = 13.sp)
        }
        if (exams.isNotEmpty() || !missing) OutlinedButton(onClick = onMore, enabled = !busy) { Text("Chercher $EXAM_WEEKS semaines de plus") }
    }
}

@Composable
private fun PickLink(text: String, color: Color, onClick: () -> Unit) {
    Text(
        text, color = color, fontWeight = FontWeight.Bold, fontSize = 14.sp, textDecoration = TextDecoration.Underline,
        modifier = Modifier.clickable(onClick = onClick).padding(vertical = 14.dp),
    )
}

@Composable
private fun ModulePicker(name: String, modules: List<Module>, current: String?, onPick: (String?) -> Unit, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(name) },
        text = {
            if (modules.isEmpty()) Text("Aucune matière avec des coefs dans ton relevé ScoDoc pour l'instant.")
            else Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("À quelle matière de ton relevé correspond cet examen\u00A0? Ton choix est retenu.", fontSize = 14.sp)
                for (m in modules) {
                    Text(
                        "${m.code}  ${m.titre}", fontSize = 15.sp, fontWeight = if (m.code == current) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier.fillMaxWidth().clickable { onPick(m.code) }.padding(vertical = 11.dp),
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Annuler") } },
        dismissButton = { if (current != null) TextButton(onClick = { onPick(null) }) { Text("Oublier ce choix") } },
    )
}

@Composable
private fun ExamCard(c: Course, today: LocalDate, tutors: Map<String, Tutor>, showGroups: Boolean, hasReleve: Boolean, match: CoefMatch?, onPick: () -> Unit, onOpen: () -> Unit) {
    val col = EdtPalette.exam(LocalEdtDark.current)
    val fg = Color(col.fg)
    val accent = Color(col.accent)
    val soft = fg.copy(alpha = 0.85f)
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(RoundedCornerShape(12.dp)).background(Color(col.bg)).clickable(onClick = onOpen)) {
        Box(Modifier.width(5.dp).fillMaxHeight().background(accent))
        Column(Modifier.padding(start = 14.dp, end = 12.dp, top = 12.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(formatLongDay(c.date).replaceFirstChar { it.uppercase() }, color = fg, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.weight(1f))
                Text(countdown(c.date, today), color = accent, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
            Text("${c.moduleAbbrev} · ${c.moduleName.ifEmpty { c.moduleAbbrev }}", color = fg, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text("${formatTime(c.start)}–${formatTime(c.end)} (${formatGap(c.end - c.start)}) · ${examLabel(c.type)} · ${c.room ?: "salle non précisée"}", color = soft, fontSize = 14.sp)
            if (showGroups) Text(c.groups.joinToString(", ") { it.name }, color = soft, fontSize = 14.sp)
            if (c.tutors.isNotEmpty()) Text(c.tutors.joinToString(", ") { tutorName(tutors[it], it) }, color = soft, fontSize = 14.sp)
            if (!hasReleve) return@Column
            Spacer(Modifier.height(6.dp))
            if (match != null) {
                Text(if (match.chosen) "Coefs de ${match.code}" else "Coefs de la matière", color = soft, fontSize = 13.sp)
                for (u in match.coefs) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(u.ue, color = fg, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.width(58.dp))
                        Text(fmt(u.coef), color = accent, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                }
                if (match.chosen) PickLink("Changer de matière", accent, onPick)
            } else {
                Text("Coefs introuvables\u00A0: cette matière n'a pas le même nom dans l'emploi du temps et sur ScoDoc.", color = soft, fontSize = 13.sp)
                PickLink("Choisir la matière", accent, onPick)
            }
        }
    }
}
