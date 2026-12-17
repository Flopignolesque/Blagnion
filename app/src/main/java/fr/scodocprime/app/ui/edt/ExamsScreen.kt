package fr.scodocprime.app.ui.edt

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.scodocprime.app.data.Releve
import fr.scodocprime.app.edt.Course
import fr.scodocprime.app.edt.Filter
import fr.scodocprime.app.edt.FlopError
import fr.scodocprime.app.edt.GroupIndex
import fr.scodocprime.app.edt.Target
import fr.scodocprime.app.edt.Tutor
import fr.scodocprime.app.edt.UeCoef
import fr.scodocprime.app.edt.addWeeks
import fr.scodocprime.app.edt.countdown
import fr.scodocprime.app.edt.examCoefs
import fr.scodocprime.app.edt.examLabel
import fr.scodocprime.app.edt.formatGap
import fr.scodocprime.app.edt.formatLongDay
import fr.scodocprime.app.edt.formatTime
import fr.scodocprime.app.edt.isoWeekOf
import fr.scodocprime.app.edt.targetTitle
import fr.scodocprime.app.edt.tutorName
import fr.scodocprime.app.edt.upcomingExams
import fr.scodocprime.app.ui.MainViewModel
import fr.scodocprime.app.ui.Route
import fr.scodocprime.app.ui.Tab
import fr.scodocprime.app.ui.fmt
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.time.LocalDate

const val EXAM_WEEKS = 6

@Composable
fun ExamsTab(vm: MainViewModel) {
    val ctx = LocalContext.current
    val client = remember { EdtViewModel.sharedClient(ctx) }
    val dept = vm.prefs.edtDept
    val key = vm.prefs.edtGroup
    val now = rememberNow()
    var weeks by remember { mutableIntStateOf(EXAM_WEEKS) }
    val loaded = remember { mutableStateMapOf<Int, List<Course>>() }
    var index by remember { mutableStateOf<GroupIndex?>(null) }
    var tutors by remember { mutableStateOf<Map<String, Tutor>>(emptyMap()) }
    var busy by remember { mutableStateOf(true) }
    var pulled by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf<Course?>(null) }
    val releves by produceState(emptyList<Releve>(), vm.releve) { value = vm.allReleves() }
    val start = isoWeekOf(now.toLocalDate())

    DisposableEffect(Unit) { onDispose { vm.edtRefreshFailed = false } }
    LaunchedEffect(weeks, vm.edtRefreshTick, start) {
        if (dept == null || key == null) return@LaunchedEffect
        busy = true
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
        vm.edtRefreshFailed = failed
        busy = false
        pulled = false
    }

    EdtSurface {
        if (dept == null || key == null) {
            StateBox {
                Text("Choisis d'abord ton groupe", fontWeight = FontWeight.Bold)
                Text("Les examens affichés sont ceux du groupe réglé dans l'emploi du temps.", textAlign = TextAlign.Center, color = EdtPalette.muted(LocalEdtDark.current))
                Button(onClick = { vm.tab = Tab.Edt }) { Text("Ouvrir l'emploi du temps") }
            }
            return@EdtSurface
        }
        val idx = index
        val exams = if (idx == null) emptyList() else upcomingExams(loaded.toSortedMap().values.flatten(), Filter.Group(key, idx), now)
        PullBox(pulled, onRefresh = { pulled = true; vm.refreshEdt() }) {
            ExamList(
                exams, targetTitle(Target.Group(key), idx, tutors, emptyList()), weeks, busy, now.toLocalDate(), tutors,
                coefs = { examCoefs(it, releves) },
                onOpen = { open = it }, onMore = { weeks += EXAM_WEEKS },
            )
        }
        open?.let { c ->
            CourseSheet(
                course = c, tutors = tutors, onClose = { open = null },
                onTimetable = { t -> open = null; vm.open(Route.EdtTimetable(dept, t, c.week)) },
                onLister = { t -> open = null; vm.open(Route.EdtLister(dept, t)) },
            )
        }
    }
}

@Composable
fun ExamList(
    exams: List<Course>, group: String, weeks: Int, busy: Boolean, today: LocalDate, tutors: Map<String, Tutor>,
    coefs: (String) -> List<UeCoef>, onOpen: (Course) -> Unit, onMore: () -> Unit,
) {
    val muted = EdtPalette.muted(LocalEdtDark.current)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(group, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Text(
            when {
                busy && exams.isEmpty() -> "Chargement…"
                exams.size == 1 -> "1 examen sur les $weeks prochaines semaines"
                else -> "${exams.size} examens sur les $weeks prochaines semaines"
            },
            color = muted,
        )
        if (exams.isEmpty() && busy) Skeletons()
        if (exams.isEmpty() && !busy) Text("Aucun examen annoncé dans l'emploi du temps pour l'instant.", fontWeight = FontWeight.Bold)
        for (c in exams) ExamCard(c, today, tutors, coefs(c.moduleAbbrev)) { onOpen(c) }
        if (exams.isNotEmpty()) {
            Text("Le coef est celui de la ressource entière : l'examen n'en est souvent qu'une partie.", color = muted, fontSize = 13.sp)
        }
        OutlinedButton(onClick = onMore, enabled = !busy) { Text("Chercher $EXAM_WEEKS semaines de plus") }
    }
}

@Composable
private fun ExamCard(c: Course, today: LocalDate, tutors: Map<String, Tutor>, coefs: List<UeCoef>, onOpen: () -> Unit) {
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
            if (c.tutors.isNotEmpty()) Text(c.tutors.joinToString(", ") { tutorName(tutors[it], it) }, color = soft, fontSize = 14.sp)
            Text(
                if (coefs.isEmpty()) "Coef de la ressource introuvable"
                else "Coef ressource : " + coefs.joinToString(" · ") { "${it.ue} ×${fmt(it.coef)}" },
                color = if (coefs.isEmpty()) soft else accent, fontWeight = if (coefs.isEmpty()) FontWeight.Normal else FontWeight.SemiBold, fontSize = 14.sp,
            )
        }
    }
}
