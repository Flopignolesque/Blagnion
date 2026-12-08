package fr.scodocprime.app.edt

import java.time.LocalDateTime

sealed interface Target {
    data class Group(val key: GroupKey) : Target
    data class Tutor(val id: String) : Target
    data class Room(val id: String) : Target
    data class Module(val id: String) : Target
}

private fun endOf(c: Course): LocalDateTime = c.date.atStartOfDay().plusMinutes(c.end.toLong())

fun upcoming(courses: List<Course>, now: LocalDateTime): List<Course> =
    courses.filter { endOf(it) > now }.sortedWith(courseOrder)

fun departmentsForTarget(t: Target, dept: String, tutors: List<Tutor>): List<String> {
    if (t !is Target.Tutor) return listOf(dept)
    val list = tutors.firstOrNull { it.username == t.id }?.departments ?: emptyList()
    return if (list.isEmpty()) listOf(dept) else listOf(dept) + list.filter { it != dept }
}
