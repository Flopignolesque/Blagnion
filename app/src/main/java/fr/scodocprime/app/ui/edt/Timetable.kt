package fr.scodocprime.app.ui.edt

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.scodocprime.app.edt.Course
import fr.scodocprime.app.edt.CourseState
import fr.scodocprime.app.edt.DayMenu
import fr.scodocprime.app.edt.DayRef
import fr.scodocprime.app.edt.IsoWeek
import fr.scodocprime.app.edt.NO_ROOM
import fr.scodocprime.app.edt.addWeeks
import fr.scodocprime.app.edt.courseState
import fr.scodocprime.app.edt.courseTypeLabel
import fr.scodocprime.app.edt.dateOf
import fr.scodocprime.app.edt.displayWeekFor
import fr.scodocprime.app.edt.formatGap
import fr.scodocprime.app.edt.formatLongDay
import fr.scodocprime.app.edt.formatTime
import fr.scodocprime.app.edt.formatWeekLabel
import fr.scodocprime.app.edt.gapsBefore
import fr.scodocprime.app.edt.isExam
import fr.scodocprime.app.edt.layoutDay
import fr.scodocprime.app.edt.menuFor
import fr.scodocprime.app.edt.sortDay
import fr.scodocprime.app.ui.glued
import fr.scodocprime.app.ui.readable
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlinx.coroutines.delay

private val SHORT = mapOf(DayRef.M to "Lun", DayRef.TU to "Mar", DayRef.W to "Mer", DayRef.TH to "Jeu", DayRef.F to "Ven", DayRef.SA to "Sam", DayRef.SU to "Dim")
private val SHORT_LOWER = mapOf(DayRef.M to "lun.", DayRef.TU to "mar.", DayRef.W to "mer.", DayRef.TH to "jeu.", DayRef.F to "ven.", DayRef.SA to "sam.", DayRef.SU to "dim.")

@Composable
fun rememberNow(): LocalDateTime {
    val now by produceState(LocalDateTime.now()) {
        while (true) {
            delay(30_000)
            value = LocalDateTime.now()
        }
    }
    return now
}

fun Modifier.swipe(onSwipe: (Int) -> Unit): Modifier = pointerInput(onSwipe) {
    val threshold = 60.dp.toPx()
    var total = 0f
    detectHorizontalDragGestures(
        onDragStart = { total = 0f },
        onDragEnd = { if (abs(total) > threshold) onSwipe(if (total < 0) 1 else -1) },
        onHorizontalDrag = { _, dx -> total += dx },
    )
}

@Composable
fun TimetableView(
    evm: EdtViewModel,
    onChangeTarget: (() -> Unit)?,
    onOpenTimetable: (String, fr.scodocprime.app.edt.Target, Course) -> Unit,
    onOpenLister: (String, fr.scodocprime.app.edt.Target) -> Unit,
    onSearch: () -> Unit,
    onMenu: (LocalDate) -> Unit,
) {
    val target = evm.target ?: return
    val dept = evm.dept ?: return
    val now = rememberNow()
    val today = now.toLocalDate()
    var compact by remember { mutableStateOf(evm.prefs.edtCompactWeek) }
    val showMenu = remember { evm.prefs.edtShowMenu }
    var open by remember { mutableStateOf<Course?>(null) }

    val isGroup = target is fr.scodocprime.app.edt.Target.Group
    val node = (target as? fr.scodocprime.app.edt.Target.Group)?.let { evm.meta.index?.nodes?.get(it.key) }
    val wholePromo = node?.depth == 0
    val several = node?.children?.isNotEmpty() == true
    val weekMode = compact && !wholePromo
    val menu = if (showMenu && isGroup) evm.menu else emptyList()
    val loading = evm.data.status == LoadStatus.Loading || (isGroup && evm.meta.status == LoadStatus.Loading)
    val error = evm.data.status == LoadStatus.Error || (isGroup && evm.meta.status == LoadStatus.Error)
    val courses = evm.courses
    val current = displayWeekFor(today)
    val short = LocalConfiguration.current.screenHeightDp < SHORT_SCREEN_DP

    Column(Modifier.fillMaxSize()) {
        TopBar(
            title = fr.scodocprime.app.edt.targetTitle(target, evm.meta.index, evm.tutors, evm.data.courses),
            onTitle = onChangeTarget,
            weekLabel = formatWeekLabel(evm.week, evm.days.last()).glued(),
            today = if (today.dayOfWeek.value > 5) "Lundi" else "Aujourd'hui",
            isCurrentWeek = evm.week == current,
            weekMode = weekMode,
            onWeek = { evm.goWeek(addWeeks(evm.week, it)) },
            onToday = { evm.goWeek(current) },
            onSearch = onSearch,
            onWeekMode = if (wholePromo) null else ({ compact = it; evm.prefs.edtCompactWeek = it }),
            onList = if (isGroup) null else ({ onOpenLister(dept, target) }),
            short = short,
        )
        if (!weekMode && !error) {
            DayStrip(evm.week, evm.days, evm.day, if (loading) null else courses.map { it.day }.toSet(), today, short,
                onSelect = evm::pickDay,
                onSwipeWeek = { evm.goWeek(addWeeks(evm.week, it)) },
            )
        }
        PullBox(evm.pulling, onRefresh = { evm.pull() }) {
        Box(
            Modifier.fillMaxSize().swipe { d ->
                if (weekMode || courses.isEmpty()) evm.goWeek(addWeeks(evm.week, d)) else evm.swipeDay(d)
            },
        ) {
            AnimatedContent(
                targetState = Page(evm.week, evm.day.takeIf { !weekMode }, loading, error, evm.days, courses),
                contentKey = { it.key },
                transitionSpec = {
                    val d = evm.dir
                    if (d == 0) fadeIn() togetherWith fadeOut()
                    else (slideInHorizontally { it * d / 4 } + fadeIn()) togetherWith (slideOutHorizontally { -it * d / 4 } + fadeOut())
                },
                label = "edt",
            ) { p ->
                when {
                    p.error -> Pullable { ErrorState { evm.retry() } }
                    p.loading -> Skeletons()
                    p.courses.isEmpty() -> Pullable { EmptyWeek { evm.goWeek(addWeeks(p.week, 1)) } }
                    p.day == null -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                        WeekGrid(p.week, p.days, p.courses, target, several, evm.tutors, now) { open = it }
                        val m = menuFor(menu, today)
                        if (m != null && fr.scodocprime.app.edt.isoWeekOf(today) == p.week) {
                            Box(Modifier.padding(16.dp)) { MenuCard(m) { onMenu(m.date) } }
                        }
                    }
                    else -> DayView(
                        date = dateOf(p.week, p.day),
                        showDate = !short,
                        courses = p.courses.filter { it.day == p.day },
                        showGroups = !isGroup || several,
                        now = now,
                        onOpen = { open = it },
                        menu = menuFor(menu, dateOf(p.week, p.day)),
                        onMenu = onMenu,
                        tutors = evm.tutors,
                        alone = (target as? fr.scodocprime.app.edt.Target.Tutor)?.id,
                    )
                }
            }
        }
        }
    }

    open?.let { c ->
        CourseSheet(
            course = c,
            tutors = evm.tutors,
            onClose = { open = null },
            onTimetable = { t -> open = null; onOpenTimetable(c.dept, t, c) },
            onLister = { t -> open = null; onOpenLister(c.dept, t) },
        )
    }
}

internal const val SHORT_SCREEN_DP = 480

private data class Page(val week: IsoWeek, val day: DayRef?, val loading: Boolean, val error: Boolean, val days: List<DayRef>, val courses: List<Course>) {
    val key: String get() = "${week.year}-${week.week}-${day?.code}-$loading-$error"
}

@Composable
private fun TopBar(
    title: String, onTitle: (() -> Unit)?, weekLabel: String, today: String, isCurrentWeek: Boolean, weekMode: Boolean, onWeek: (Int) -> Unit, onToday: () -> Unit,
    onSearch: () -> Unit, onWeekMode: ((Boolean) -> Unit)?, onList: (() -> Unit)?, short: Boolean,
) {
    @Composable
    fun Title(modifier: Modifier) = Row(
        modifier.clip(RoundedCornerShape(12.dp))
            .then(if (onTitle != null) Modifier.clickable(onClickLabel = "Changer de groupe", onClick = onTitle) else Modifier)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, fontWeight = FontWeight.Bold, fontSize = 18.sp, fontFamily = LocalEdtTitle.current, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        if (onTitle != null) Icon(Icons.Default.KeyboardArrowDown, null)
    }

    @Composable
    fun Actions() {
        if (!isCurrentWeek) TextButton(onClick = onToday) { Text(today) }
        if (short && onList != null) IconButton(onClick = onList) { Icon(Icons.AutoMirrored.Filled.List, "Lister les prochains cours") }
        if (onWeekMode != null) IconButton(onClick = { onWeekMode(!weekMode) }) {
            Icon(if (weekMode) DayIcon else WeekIcon, if (weekMode) "Voir un jour à la fois" else "Voir la semaine entière")
        }
        IconButton(onClick = onSearch) { Icon(Icons.Default.Search, "Chercher un prof, une matière ou une salle") }
    }

    @Composable
    fun Before() = IconButton(onClick = { onWeek(-1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Semaine précédente") }

    @Composable
    fun After() = IconButton(onClick = { onWeek(1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Semaine suivante") }

    if (short) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Title(Modifier.weight(1f))
            Before()
            Text(weekLabel, fontWeight = FontWeight.Medium, maxLines = 1)
            After()
            Actions()
        }
        return
    }
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Title(Modifier.weight(1f))
            Actions()
        }
        if (onList != null) OutlinedButton(onClick = onList) { Text("Lister les prochains cours") }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Before()
            Text(weekLabel, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center, fontWeight = FontWeight.Medium)
            After()
        }
    }
}

@Composable
internal fun DayStrip(week: IsoWeek, days: List<DayRef>, selected: DayRef, busy: Set<DayRef>?, today: LocalDate, short: Boolean = false, onSelect: (DayRef) -> Unit, onSwipeWeek: (Int) -> Unit) {
    val fill = MaterialTheme.colorScheme.primary
    val onAccent = MaterialTheme.colorScheme.onPrimary
    val accent = edtAccent()
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).swipe(onSwipeWeek),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for (d in days) {
            val date = dateOf(week, d)
            val sel = d == selected
            val marked = busy != null && d in busy
            val tab = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (sel) fill else Color.Transparent)
                .selectable(selected = sel, role = Role.Tab) { onSelect(d) }
                .semantics { contentDescription = formatLongDay(date) + if (busy == null || marked) "" else ", rien de prévu" }
                .padding(vertical = 6.dp)
            if (short) {
                Box(
                    tab,
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "${SHORT.getValue(d)} ${date.dayOfMonth}" + if (marked) " •" else "", fontSize = 15.sp, fontWeight = FontWeight.Bold,
                        color = when { sel -> onAccent; date == today -> accent; else -> MaterialTheme.colorScheme.onSurface },
                    )
                }
                continue
            }
            Column(tab, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(SHORT.getValue(d), fontSize = 12.sp, color = if (sel) onAccent else edtMuted())
                Text(
                    "${date.dayOfMonth}", fontSize = 17.sp, fontWeight = FontWeight.Bold,
                    color = when { sel -> onAccent; date == today -> accent; else -> MaterialTheme.colorScheme.onSurface },
                )
                Box(Modifier.size(5.dp).clip(CircleShape).background(if (marked) (if (sel) onAccent else MaterialTheme.colorScheme.onSurface) else Color.Transparent))
            }
        }
    }
}

@Composable
private fun Pullable(content: @Composable () -> Unit) = Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) { content() }

@Composable
internal fun StateBox(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) { content() }
}

@Composable
fun ErrorState(onRetry: () -> Unit) = StateBox {
    Text("Impossible de charger l'emploi du temps", fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    Text("Vérifie ta connexion, puis réessaie.", color = edtMuted())
    Button(onClick = onRetry) { Text("Réessayer") }
}

@Composable
private fun EmptyWeek(onNext: () -> Unit) = StateBox {
    Text("Pas de cours cette semaine", fontWeight = FontWeight.Bold)
    OutlinedButton(onClick = onNext) { Text("Voir la semaine suivante") }
}

@Composable
fun Skeletons() {
    Column(Modifier.fillMaxWidth().padding(16.dp).semantics { contentDescription = "Chargement" }, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        repeat(3) {
            Box(Modifier.fillMaxWidth().height(72.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)))
        }
    }
}

@Composable
private fun DayView(date: LocalDate, showDate: Boolean, courses: List<Course>, showGroups: Boolean, now: LocalDateTime, onOpen: (Course) -> Unit, menu: DayMenu?, onMenu: (LocalDate) -> Unit, tutors: Map<String, fr.scodocprime.app.edt.Tutor>, alone: String?) {
    val sorted = sortDay(courses)
    val gaps = gapsBefore(sorted)
    val hours = 50.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.8f)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (showDate) Text(formatLongDay(date), fontWeight = FontWeight.Bold, fontSize = 17.sp, fontFamily = LocalEdtTitle.current)
        if (sorted.isEmpty()) {
            StateBox {
                Text("Pas de cours ce jour", fontWeight = FontWeight.Bold)
                Text("Glisse ou touche un autre jour.", color = edtMuted())
            }
        }
        sorted.forEachIndexed { i, c ->
            if (gaps[i] > 0) Text("Pause ${formatGap(gaps[i])}", fontSize = 13.sp, color = edtMuted(), modifier = Modifier.padding(start = hours + 8.dp))
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.width(hours).padding(top = 10.dp)) {
                    Text(formatTime(c.start), fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1)
                    Text(formatTime(c.end), fontSize = 13.sp, color = edtMuted(), maxLines = 1)
                }
                CourseCard(c, showGroups, courseState(c, now), Modifier.weight(1f), tutors = tutors, showTutors = c.tutors != listOf(alone), onOpen = onOpen)
            }
        }
        menu?.let { m -> MenuCard(m) { onMenu(m.date) } }
    }
}

private fun courseSpoken(c: Course, state: CourseState?, tutors: Map<String, fr.scodocprime.app.edt.Tutor>): String = listOf(
    when (state) { CourseState.Now -> "En cours"; CourseState.Past -> "Terminé"; else -> "" },
    formatLongDay(c.date), "de ${formatTime(c.start)} à ${formatTime(c.end)}", "${c.moduleAbbrev} ${c.moduleName}".trim(), courseTypeLabel(c.type),
    c.room?.let { "salle $it" } ?: NO_ROOM, c.tutors.joinToString(" et ") { fr.scodocprime.app.edt.tutorName(tutors[it], it) },
    c.groups.joinToString(", ") { "groupe ${it.name}" },
).filter { it.isNotEmpty() }.joinToString(", ")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CourseCard(c: Course, showGroups: Boolean, state: CourseState?, modifier: Modifier = Modifier, small: List<String>? = null, showTime: Boolean = false, tutors: Map<String, fr.scodocprime.app.edt.Tutor> = emptyMap(), showTutors: Boolean = true, onOpen: (Course) -> Unit) {
    val dark = LocalEdtDark.current
    val col = if (isExam(c)) EdtPalette.exam(dark) else edtColors(c.moduleAbbrev)
    val past = state == CourseState.Past
    val bg = Color(col.bg).let { if (past) lerp(it, MaterialTheme.colorScheme.background, 0.45f) else it }
    fun fade(x: Color) = if (past) readable(lerp(x, bg, 0.3f), bg) else x
    val fg = fade(Color(col.fg))
    val accent = Color(col.accent).let { if (past) lerp(it, bg, 0.4f) else it }
    val ink = fade(readable(Color(col.accent), bg))
    val shape = RoundedCornerShape(if (small != null) 8.dp else 12.dp)
    val soft = readable(lerp(fg, bg, 0.15f), bg)
    val spoken = courseSpoken(c, state, tutors)
    Row(
        modifier
            .then(if (state == CourseState.Now) Modifier.border(2.dp, EdtPalette.now(dark), shape) else Modifier)
            .then(if (small == null) Modifier.height(IntrinsicSize.Min) else Modifier)
            .clip(shape)
            .background(bg)
            .clickable(role = Role.Button) { onOpen(c) }
            .semantics { contentDescription = spoken },
    ) {
        Box(Modifier.width(if (small != null) 3.dp else 5.dp).fillMaxHeight().background(accent))
        Column(Modifier.padding(if (small != null) 4.dp else 10.dp).padding(start = if (small != null) 2.dp else 6.dp)) {
            if (small != null) {
                Text(c.moduleAbbrev, color = ink, fontWeight = FontWeight.Bold, fontSize = 12.sp, lineHeight = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                for (line in if (c.end - c.start >= 75) small else listOf(small.joinToString(" · "))) {
                    Text(line, color = fg, fontSize = 11.sp, lineHeight = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                return@Column
            }
            Row {
                Text(c.moduleAbbrev, color = ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Spacer(Modifier.width(6.dp))
                Text(c.moduleName, color = fg, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val meta = buildList {
                    if (showTime) add("${formatTime(c.start)}–${formatTime(c.end)}")
                    add(courseTypeLabel(c.type))
                    add(c.room ?: NO_ROOM)
                    if (showGroups) add(c.groups.joinToString(", ") { it.name })
                }.filter { it.isNotEmpty() }
                if (state == CourseState.Now) Text("En cours", color = readable(EdtPalette.now(dark), bg), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                for (m in meta) Text(m, color = soft, fontSize = 14.sp)
            }
            if (showTutors && c.tutors.isNotEmpty()) {
                Text(c.tutors.joinToString(", ") { fr.scodocprime.app.edt.tutorName(tutors[it], it) }, color = soft, fontSize = 14.sp)
            }
        }
    }
}

@Composable
private fun WeekGrid(week: IsoWeek, days: List<DayRef>, courses: List<Course>, target: fr.scodocprime.app.edt.Target, several: Boolean, tutors: Map<String, fr.scodocprime.app.edt.Tutor>, now: LocalDateTime, onOpen: (Course) -> Unit) {
    val real = LocalDensity.current
    val scale = real.fontScale.coerceIn(1f, 1.4f)
    CompositionLocalProvider(LocalDensity provides Density(real.density, real.fontScale.coerceAtMost(1.4f))) {
        ScaledWeekGrid(week, days, courses, target, several, tutors, now, scale, onOpen)
    }
}

private fun gridLines(c: Course, target: fr.scodocprime.app.edt.Target, several: Boolean): List<String> {
    val room = c.room ?: "Salle\u00A0?"
    val groups = c.groups.joinToString(", ") { it.name }
    val who = c.tutors.joinToString(", ")
    return when (target) {
        is fr.scodocprime.app.edt.Target.Group -> listOf(room, if (several) groups else who)
        is fr.scodocprime.app.edt.Target.Room -> listOf(groups, who)
        is fr.scodocprime.app.edt.Target.Tutor, is fr.scodocprime.app.edt.Target.Module -> listOf(room, groups)
    }.filter { it.isNotEmpty() }
}

@Composable
private fun ScaledWeekGrid(
    week: IsoWeek, days: List<DayRef>, courses: List<Course>, target: fr.scodocprime.app.edt.Target, several: Boolean, tutors: Map<String, fr.scodocprime.app.edt.Tutor>,
    now: LocalDateTime, scale: Float, onOpen: (Course) -> Unit,
) {
    val first = minOf(480, courses.minOfOrNull { it.start } ?: 480)
    val last = maxOf(1080, courses.maxOfOrNull { it.end } ?: 1080)
    val from = floor(first / 60.0).toInt() * 60
    val to = ceil(last / 60.0).toInt() * 60
    val ppm = 0.75f * scale
    val gutter = 30.dp * scale
    val height = ((to - from) * ppm).dp
    fun top(m: Int) = ((m - from) * ppm).dp
    val dark = LocalEdtDark.current
    val today = now.toLocalDate()
    val nowMin = now.hour * 60 + now.minute
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
        Row {
            Spacer(Modifier.width(gutter))
            for (d in days) {
                val date = dateOf(week, d)
                Text(
                    "${SHORT_LOWER.getValue(d)} ${date.dayOfMonth}", modifier = Modifier.weight(1f), fontSize = 12.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    fontWeight = if (date == today) FontWeight.Bold else FontWeight.Normal,
                    color = if (date == today) edtAccent() else edtMuted(),
                )
            }
        }
        val line = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        Row(
            Modifier.height(height).drawBehind {
                val start = gutter.toPx()
                for (m in from..to step 60) top(m).toPx().let { y -> drawLine(line, Offset(start, y), Offset(size.width, y), 1.dp.toPx()) }
            },
        ) {
            Box(Modifier.width(gutter).fillMaxHeight()) {
                var m = from
                while (m <= to) {
                    Text("${m / 60}h", fontSize = 11.sp, lineHeight = 12.sp, color = edtMuted(), modifier = Modifier.offset(y = top(m) - 6.dp * scale))
                    m += 60
                }
            }
            for (d in days) {
                val date = dateOf(week, d)
                val placed = layoutDay(courses.filter { it.day == d })
                BoxWithConstraints(
                    Modifier.weight(1f).fillMaxHeight()
                        .background(if (date == today) edtAccent().copy(alpha = 0.08f) else Color.Transparent),
                ) {
                    val w = maxWidth
                    for (p in placed) {
                        val c = p.course
                        CourseCard(
                            c, showGroups = false, courseState(c, now),
                            Modifier.offset(x = w * p.col / p.cols, y = top(c.start)).width(w / p.cols).height(((c.end - c.start) * ppm).dp).padding(1.dp),
                            small = gridLines(c, target, several), tutors = tutors, onOpen = onOpen,
                        )
                    }
                    if (date == today && nowMin in from..to) {
                        Box(Modifier.offset(y = top(nowMin)).fillMaxWidth().height(2.dp).background(EdtPalette.now(dark)))
                    }
                }
            }
        }
    }
}
