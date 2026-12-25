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

fun departmentsForTarget(t: Target, dept: String, tutors: List<Tutor>, all: List<Department>): List<String> {
    val others = when (t) {
        is Target.Tutor -> tutors.firstOrNull { it.username == t.id }?.departments ?: emptyList()
        is Target.Room -> all.map { it.code }
        is Target.Group, is Target.Module -> emptyList()
    }
    return (listOf(dept) + others).distinct()
}
