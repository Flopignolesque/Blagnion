package fr.scodocprime.app.edt

import fr.scodocprime.app.data.Module
import fr.scodocprime.app.data.Releve
import java.text.Normalizer
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

data class UeCoef(val ue: String, val coef: Double, val title: String = "")

data class CoefMatch(val code: String, val coefs: List<UeCoef>, val chosen: Boolean)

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
    else -> courseTypeLabel(type).ifEmpty { "Noté" }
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

private val MARKS = Regex("""\p{M}+""")
private val NOT_WORD = Regex("""[^a-z0-9]+""")

fun plainName(name: String): String =
    Normalizer.normalize(name.lowercase().replace("œ", "oe"), Normalizer.Form.NFD).replace(MARKS, "").replace(NOT_WORD, " ").trim()

fun coefsOf(code: String, r: Releve): List<UeCoef> = r.uesOf(code)
    .mapNotNull { (ue, m) -> m.coef?.takeIf { it > 0 }?.let { UeCoef(ue.code, it, ue.titre.takeIf { t -> t != ue.code } ?: "") } }
    .sortedWith(compareBy(naturalOrder) { it.ue })

fun modulesWithCoef(r: Releve): List<Module> = r.modules.filter { coefsOf(it.code, r).isNotEmpty() }.sortedWith(compareBy(naturalOrder) { it.code })

fun examCoefs(abbrev: String, name: String, releves: List<Releve>, chosen: String?): CoefMatch? {
    fun first(isChosen: Boolean, pick: (Releve) -> String?): CoefMatch? {
        for (r in releves) {
            val code = pick(r) ?: continue
            val coefs = coefsOf(code, r)
            if (coefs.isNotEmpty()) return CoefMatch(code, coefs, isChosen)
        }
        return null
    }
    if (chosen != null) first(true) { chosen }?.let { return it }
    val key = moduleKey(abbrev)
    if (key != null) first(false) { r ->
        r.ues.flatMap { it.modules }.map { it.code }.distinct().singleOrNull { moduleKey(it) == key }
    }?.let { return it }
    val plain = plainName(name).takeIf { it.length >= 4 } ?: return null
    return first(false) { r -> r.modules.filter { plainName(it.titre) == plain }.map { it.code }.distinct().singleOrNull() }
}
