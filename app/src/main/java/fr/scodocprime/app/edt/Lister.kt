package fr.scodocprime.app.edt

import java.time.LocalDateTime

/** Ce que l'on affiche : un groupe, un·e enseignant·e, une salle ou un module. */
sealed interface Target {
    data class Group(val key: GroupKey) : Target
    data class Tutor(val id: String) : Target
    data class Room(val id: String) : Target
    data class Module(val id: String) : Target
}

private fun endOf(c: Course): LocalDateTime = c.date.atStartOfDay().plusMinutes(c.end.toLong())

/** Cours pas encore terminés à `now`, dans l'ordre chronologique. */
fun upcoming(courses: List<Course>, now: LocalDateTime): List<Course> =
    courses.filter { endOf(it) > now }.sortedWith(courseOrder)

/** Un·e enseignant·e peut intervenir dans plusieurs départements ; le reste est listé dans le département courant. */
fun departmentsForTarget(t: Target, dept: String, tutors: List<Tutor>): List<String> {
    if (t !is Target.Tutor) return listOf(dept)
    val list = tutors.firstOrNull { it.username == t.id }?.departments ?: emptyList()
    return if (list.isEmpty()) listOf(dept) else listOf(dept) + list.filter { it != dept }
}
