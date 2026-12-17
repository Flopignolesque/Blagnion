package fr.scodocprime.app.edt

import fr.scodocprime.app.data.Releve
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

data class UeCoef(val ue: String, val coef: Double)

fun upcomingExams(courses: List<Course>, filter: Filter, now: LocalDateTime): List<Course> =
    upcoming(filterCourses(courses, filter).filter { isExam(it) }, now)
        .groupBy { listOf(it.date, it.start, it.end, it.moduleAbbrev, it.type) }
        .values
        .map { same ->
            same.first().copy(
                tutors = same.flatMap { it.tutors }.distinct(),
                room = same.mapNotNull { it.room }.distinct().sortedWith(naturalOrder).joinToString("+").ifEmpty { null },
                groups = same.flatMap { it.groups }.distinct(),
            )
        }
        .sortedWith(courseOrder)

private val LAB = Regex("TP", RegexOption.IGNORE_CASE)
private val NAMED_EXAM = Regex("^exam", RegexOption.IGNORE_CASE)

fun examLabel(type: String): String = when {
    NAMED_EXAM.containsMatchIn(type) -> if (LAB.containsMatchIn(type)) "Examen TP" else "Examen"
    courseTypeLabel(type) in setOf("CM", "TD", "TP") -> "${courseTypeLabel(type)} noté"
    else -> type
}

fun countdown(date: LocalDate, today: LocalDate): String = when (val d = ChronoUnit.DAYS.between(today, date)) {
    0L -> "aujourd'hui"
    1L -> "demain"
    else -> "dans $d jours"
}

private val KIND = Regex("""^\s*(R|SAÉ|SAE|S)(?![A-ZÉ])""", RegexOption.IGNORE_CASE)
private val DIGITS = Regex("""\d+""")

fun moduleKey(code: String): String? {
    val kind = KIND.find(code)?.groupValues?.get(1)?.uppercase() ?: return null
    val groups = DIGITS.findAll(code).map { it.value }.toList()
    val first = groups.firstOrNull() ?: return null
    val (sem, num) = when {
        first.length >= 2 -> first.take(1) to first.drop(1)
        groups.size >= 2 && '_' !in code.substringBefore(groups[1], "") -> first to groups[1]
        else -> return null
    }
    val n = num.toIntOrNull() ?: return null
    return "${if (kind == "R") "R" else "SAE"}$sem.$n"
}

fun examCoefs(abbrev: String, releves: List<Releve>): List<UeCoef> {
    val key = moduleKey(abbrev) ?: return emptyList()
    for (r in releves) {
        val codes = r.ues.flatMap { it.modules }.map { it.code }.distinct().filter { moduleKey(it) == key }
        val code = codes.singleOrNull() ?: continue
        val found = r.uesOf(code).mapNotNull { (ue, m) -> m.coef?.takeIf { it > 0 }?.let { UeCoef(ue.code, it) } }
        if (found.isNotEmpty()) return found.sortedWith(compareBy(naturalOrder) { it.ue })
    }
    return emptyList()
}
