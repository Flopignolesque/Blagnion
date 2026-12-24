package fr.scodocprime.app.ui.edt

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.scodocprime.app.edt.Course
import fr.scodocprime.app.edt.Filter
import fr.scodocprime.app.edt.FlopClient
import fr.scodocprime.app.edt.FlopError
import fr.scodocprime.app.edt.GroupIndex
import fr.scodocprime.app.edt.GroupKey
import fr.scodocprime.app.edt.IsoWeek
import fr.scodocprime.app.edt.Target
import fr.scodocprime.app.edt.Tutor
import fr.scodocprime.app.edt.addWeeks
import fr.scodocprime.app.edt.departmentsForTarget
import fr.scodocprime.app.edt.filterCourses
import fr.scodocprime.app.edt.formatLongDay
import fr.scodocprime.app.edt.isoWeekOf
import fr.scodocprime.app.edt.targetTitle
import fr.scodocprime.app.edt.upcoming
import kotlinx.coroutines.launch

const val LISTER_WEEKS = 4

private sealed interface Loaded {
    data class Ok(val courses: List<Course>) : Loaded
    data object Failed : Loaded
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EdtLister(client: FlopClient, dept: String, target: Target, own: GroupKey?, onWeek: () -> Unit, onTimetable: (Target, IsoWeek) -> Unit, onLister: (Target) -> Unit) {
    val now = rememberNow()
    var weeks by rememberSaveable { mutableIntStateOf(LISTER_WEEKS) }
    var attempt by remember { mutableIntStateOf(0) }
    val loaded = remember { mutableStateMapOf<String, Loaded>() }
    var tutors by remember { mutableStateOf<List<Tutor>>(emptyList()) }
    var index by remember { mutableStateOf<GroupIndex?>(null) }
    var noIndex by remember { mutableStateOf(false) }
    var wide by rememberSaveable { mutableStateOf(false) }
    var open by remember { mutableStateOf<Course?>(null) }
    val muted = EdtPalette.muted(LocalEdtDark.current)

    LaunchedEffect(dept) {
        tutors = try { client.tutors(dept) } catch (e: FlopError) { emptyList() }
        if (target is Target.Group || own != null) {
            index = try { client.groupIndex(dept) } catch (e: FlopError) { null }
            noIndex = index == null
        }
    }
    val start = isoWeekOf(now.toLocalDate())
    val depts = departmentsForTarget(target, dept, tutors)
    val jobs = (0 until weeks).flatMap { i -> val w = addWeeks(start, i); depts.map { d -> Triple(d, w, "$d/${w.year}-${w.week}") } }

    LaunchedEffect(jobs.map { it.third }, attempt) {
        for ((d, w, key) in jobs) {
            if (loaded[key] is Loaded.Ok) continue
            launch {
                loaded[key] = try { Loaded.Ok(client.courses(d, w)) } catch (e: FlopError) { Loaded.Failed }
            }
        }
    }

    val results = jobs.map { loaded[it.third] }
    val mine = own != null && !wide && !noIndex
    val pending = results.any { it == null } || (mine && index == null)
    val failed = results.any { it == Loaded.Failed }
    val all = results.filterIsInstance<Loaded.Ok>().flatMap { it.courses }
    val filter: Filter? = when (target) {
        is Target.Group -> index?.let { Filter.Group(target.key, it) }
        is Target.Tutor -> Filter.Tutor(target.id)
        is Target.Room -> Filter.Room(target.id)
        is Target.Module -> Filter.Module(target.id)
    }
    val everyone = if (filter != null) upcoming(filterCourses(all, filter), now) else emptyList()
    val ownIndex = index
    val list = when {
        !mine -> everyone
        ownIndex == null -> emptyList()
        else -> filterCourses(everyone, Filter.Group(own!!, ownIndex))
    }
    val byDay = list.groupBy { formatLongDay(it.date) }
    val title = targetTitle(target, index, tutors.associateBy { it.username }, all)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, fontWeight = FontWeight.Bold, fontSize = 20.sp)
        Text(if (pending) "Chargement…" else "${list.size} cours sur les $weeks prochaines semaines", color = muted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (own != null && !noIndex) {
                FilterChip(selected = !wide, onClick = { wide = false }, label = { Text(targetTitle(Target.Group(own), index, emptyMap(), emptyList())) })
                FilterChip(selected = wide, onClick = { wide = true }, label = { Text("Toute la promo") })
            }
            AssistChip(onClick = onWeek, label = { Text("Voir la semaine") }, leadingIcon = { Icon(Icons.Default.DateRange, null, Modifier.size(18.dp)) })
        }
        if (failed) {
            Text("Certaines semaines n'ont pas pu être chargées", fontWeight = FontWeight.Bold)
            OutlinedButton(onClick = { attempt++ }) { Text("Réessayer") }
        }
        if (pending && list.isEmpty()) Skeletons()
        if (!pending && list.isEmpty() && !failed) {
            Text("Aucun cours prévu", fontWeight = FontWeight.Bold)
            Text("Rien sur les $weeks prochaines semaines.", color = muted)
        }
        for ((label, cs) in byDay) {
            Text(label, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(top = 8.dp))
            for (c in cs) CourseCard(c, showGroups = true, state = null, modifier = Modifier.fillMaxWidth(), showTime = true, tutors = tutors.associateBy { it.username }, onOpen = { open = it })
        }
        OutlinedButton(onClick = { weeks += LISTER_WEEKS }, enabled = !pending) { Text("Charger $LISTER_WEEKS semaines de plus") }
    }

    open?.let { c ->
        CourseSheet(
            course = c, tutors = tutors.associateBy { it.username }, onClose = { open = null },
            onTimetable = { t -> open = null; onTimetable(t, c.week) },
            onLister = { t -> open = null; onLister(t) },
        )
    }
}
