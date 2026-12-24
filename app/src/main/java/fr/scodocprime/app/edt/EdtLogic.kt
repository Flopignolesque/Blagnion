package fr.scodocprime.app.edt

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

const val NO_ROOM = "Salle non précisée"

private val WEEKDAYS = listOf(DayRef.M, DayRef.TU, DayRef.W, DayRef.TH, DayRef.F)

fun weekDays(courses: List<Course>): List<DayRef> =
    WEEKDAYS + listOf(DayRef.SA, DayRef.SU).filter { d -> courses.any { it.day == d } }

fun dayRefOf(d: LocalDate): DayRef = DayRef.entries[d.dayOfWeek.value - 1]

fun defaultDay(week: IsoWeek, days: List<DayRef>, today: LocalDate): DayRef {
    if (isoWeekOf(today) == week) {
        val d = dayRefOf(today)
        if (d in days) return d
    }
    return days.first()
}

fun savedGroupOrNull(index: GroupIndex, saved: GroupKey?): GroupKey? = saved?.takeIf { it in index.nodes }

fun targetTitle(t: Target, index: GroupIndex?, tutors: Map<String, Tutor>, courses: List<Course>): String = when (t) {
    is Target.Group -> {
        val node = index?.nodes?.get(t.key)
        val i = t.key.indexOf('|')
        val promo = if (i >= 0) t.key.substring(0, i) else t.key
        val name = if (i >= 0) t.key.substring(i + 1) else ""
        when {
            node == null -> "$promo · $name"
            node.depth > 0 -> "${node.promoLabel} · ${node.name}"
            else -> node.promoLabel
        }
    }
    is Target.Tutor -> tutorName(tutors[t.id], t.id)
    is Target.Room -> "Salle ${t.id}"
    is Target.Module -> courses.firstOrNull { it.moduleAbbrev == t.id }?.moduleName?.takeIf { it.isNotEmpty() }?.let { "${t.id} · $it" } ?: t.id
}

fun formatGap(min: Int): String {
    val h = min / 60
    val m = min % 60
    return if (h > 0) "${h}h${if (m > 0) m.toString().padStart(2, '0') else ""}" else "$m min"
}

enum class CourseState { Now, Past }

fun courseState(c: Course, now: LocalDateTime): CourseState? {
    val today = now.toLocalDate()
    if (c.date < today) return CourseState.Past
    if (c.date > today) return null
    val m = now.hour * 60 + now.minute
    return when {
        m >= c.end -> CourseState.Past
        m >= c.start -> CourseState.Now
        else -> null
    }
}

fun formatStamp(epochMs: Long): String {
    val d = LocalDateTime.ofInstant(Instant.ofEpochMilli(epochMs), ZoneId.systemDefault())
    fun p(n: Int) = n.toString().padStart(2, '0')
    return "${p(d.dayOfMonth)}/${p(d.monthValue)} à ${d.hour}h${p(d.minute)}"
}

fun sortDay(courses: List<Course>): List<Course> = courses.sortedWith(compareBy<Course> { it.start }.thenBy { it.end })

fun gapsBefore(sorted: List<Course>): List<Int> {
    var lastEnd = -1
    return sorted.map { c ->
        val gap = if (lastEnd >= 0) c.start - lastEnd else 0
        lastEnd = maxOf(lastEnd, c.end)
        if (gap >= 30) gap else 0
    }
}

fun menuFor(menu: List<DayMenu>, date: LocalDate): DayMenu? = menu.firstOrNull { it.date == date }
