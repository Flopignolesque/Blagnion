package fr.scodocprime.app.ui.edt

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import fr.scodocprime.app.edt.Target
import fr.scodocprime.app.edt.Tutor
import fr.scodocprime.app.edt.addWeeks
import fr.scodocprime.app.edt.filterCourses
import fr.scodocprime.app.edt.formatLongDay
import fr.scodocprime.app.edt.isoWeekOf
import fr.scodocprime.app.edt.targetTitle
import fr.scodocprime.app.edt.upcoming
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

const val LISTER_WEEKS = 4

private sealed interface Loaded {
    data class Ok(val courses: List<Course>) : Loaded
    data object Failed : Loaded
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EdtLister(client: FlopClient, dept: String, target: Target, own: GroupKey?, onWeek: () -> Unit, onTimetable: (String, Target, Course) -> Unit, onLister: (String, Target) -> Unit) {
    val now = rememberNow()
    var weeks by rememberSaveable { mutableIntStateOf(LISTER_WEEKS) }
    var attempt by remember { mutableIntStateOf(0) }
    val loaded = remember { mutableStateMapOf<String, Loaded>() }
    val slots = remember { Semaphore(4) }
    var depts by remember { mutableStateOf<List<String>?>(null) }
    var rooms by remember { mutableStateOf<Set<String>>(emptySet()) }
    var tutors by remember { mutableStateOf<List<Tutor>>(emptyList()) }
    var index by remember { mutableStateOf<GroupIndex?>(null) }
    var noIndex by remember { mutableStateOf(false) }
    var wide by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var open by remember { mutableStateOf<Course?>(null) }
    val muted = edtMuted()

    LaunchedEffect(dept) {
        val all = client.departmentsOf(target, dept)
        if (target is Target.Room) rooms = client.roomsSharing(target.id, all)
        depts = all
        tutors = all.flatMap { try { client.tutors(it) } catch (e: FlopError) { emptyList() } }.distinctBy { it.username }
        if (target is Target.Group || own != null) {
            index = try { client.groupIndex(dept) } catch (e: FlopError) { null }
            noIndex = index == null
        }
    }
    val start = isoWeekOf(now.toLocalDate())
    val jobs = (0 until weeks).flatMap { i -> val w = addWeeks(start, i); depts.orEmpty().map { d -> Triple(d, w, "$d/${w.year}-${w.week}") } }

    LaunchedEffect(jobs.map { it.third }, attempt) {
        for ((d, w, key) in jobs) {
            if (loaded[key] is Loaded.Ok) continue
            launch {
                loaded[key] = slots.withPermit { try { Loaded.Ok(client.courses(d, w)) } catch (e: FlopError) { Loaded.Failed } }
            }
        }
    }

    val results = jobs.map { loaded[it.third] }
    val byGroup = own != null && !noIndex
    val pending = depts == null || results.any { it == null } || (byGroup && index == null)
    val failed = results.any { it == Loaded.Failed }
    val all = results.filterIsInstance<Loaded.Ok>().flatMap { it.courses }.distinctBy { it.id to it.date }
    val filter: Filter? = when (target) {
        is Target.Group -> index?.let { Filter.Group(target.key, it) }
        is Target.Tutor -> Filter.Tutor(target.id)
        is Target.Room -> Filter.Room(rooms + target.id)
        is Target.Module -> Filter.Module(target.id)
    }
    val everyone = if (filter != null) upcoming(filterCourses(all, filter), now) else emptyList()
    val ownIndex = index
    val mine = when {
        !byGroup -> everyone
        ownIndex == null -> emptyList()
        else -> filterCourses(everyone, Filter.Group(own!!, ownIndex))
    }
    val notMine = !pending && mine.isEmpty() && everyone.isNotEmpty()
    LaunchedEffect(notMine) { if (notMine && wide == null) wide = true }
    val showAll = wide ?: notMine
    val list = if (showAll) everyone else mine
    val byDay = list.groupBy { formatLongDay(it.date) }
    val names = remember(tutors) { tutors.associateBy { it.username } }
    val title = targetTitle(target, index, names, all)

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item(key = "titre") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 20.sp, fontFamily = LocalEdtTitle.current)
                Text(if (pending) "Chargement…" else "${list.size} cours sur les $weeks prochaines semaines", color = muted)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (byGroup) {
                        FilterChip(selected = !showAll, onClick = { wide = false }, label = { Text(targetTitle(Target.Group(own!!), index, emptyMap(), emptyList())) })
                        FilterChip(selected = showAll, onClick = { wide = true }, label = { Text("Tous les groupes") })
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
                    Text(if (everyone.isEmpty()) "Rien sur les $weeks prochaines semaines." else "Rien pour ton groupe sur les $weeks prochaines semaines.", color = muted)
                }
            }
        }
        for ((label, cs) in byDay) {
            item(key = label) { Text(label, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(top = 8.dp)) }
            items(cs, key = { "${it.id} ${it.date}" }) { c ->
                CourseCard(c, showGroups = true, state = null, modifier = Modifier.fillMaxWidth(), showTime = true, tutors = names, onOpen = { open = it })
            }
        }
        item(key = "suite") { OutlinedButton(onClick = { weeks += LISTER_WEEKS }, enabled = !pending) { Text("Charger $LISTER_WEEKS semaines de plus") } }
    }

    open?.let { c ->
        CourseSheet(
            course = c, tutors = names, onClose = { open = null },
            onTimetable = { t -> open = null; onTimetable(c.dept, t, c) },
            onLister = { t -> open = null; onLister(c.dept, t) },
        )
    }
}
