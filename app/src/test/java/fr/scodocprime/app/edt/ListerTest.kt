package fr.scodocprime.app.edt

import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals

class ListerTest {
    private fun mk(id: Long, day: Int, start: Int, end: Int) = Course(
        id = id, dept = "RT", week = IsoWeek(2026, 48), day = DayRef.TU, date = LocalDate.of(2026, 11, day),
        start = start, end = end, moduleAbbrev = "R101", moduleName = "", type = "TD", tutors = emptyList(), room = null,
        groups = emptyList(), graded = false,
    )

    @Test
    fun upcomingKeepsCoursesThatAreNotFinishedYetSorted() {
        val now = LocalDateTime.of(2026, 11, 24, 10, 0)
        val list = upcoming(listOf(mk(3, 25, 480, 570), mk(1, 24, 480, 570), mk(2, 24, 480, 720), mk(4, 23, 900, 1000)), now)
        assertEquals(listOf(2L, 3L), list.map { it.id })
    }

    @Test
    fun aTutorIsListedAcrossAllTheirDepartments() {
        val tutors = listOf(Tutor("X", "", "", listOf("RT", "GIM")))
        assertEquals(listOf("RT", "GIM"), departmentsForTarget(Target.Tutor("X"), "RT", tutors, emptyList()))
        assertEquals(listOf("RT"), departmentsForTarget(Target.Tutor("Y"), "RT", tutors, emptyList()))
        assertEquals(listOf("RT"), departmentsForTarget(Target.Module("R101"), "RT", tutors, FALLBACK_DEPARTMENTS))
    }

    @Test
    fun aRoomIsSharedByEveryDepartment() {
        assertEquals(listOf("RT", "INFO", "CS", "GIM", "LPMA"), departmentsForTarget(Target.Room("A011"), "RT", emptyList(), FALLBACK_DEPARTMENTS))
    }
}
