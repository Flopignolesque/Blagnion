package fr.scodocprime.app.edt

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class EdtLogicTest {
    private val rtIndex = buildGroupIndex(fixture("tree-RT.json"), null)
    private val w48 = IsoWeek(2026, 48)
    private val rt = normalizeCourses(fixture("sc-RT-2026-48.json"), "RT", w48, parseConstraints(fixture("constraints-RT.json")))

    @Test
    fun savedGroupMissingFromTreeIsDropped() {
        assertNull(savedGroupOrNull(rtIndex, "BUT1|ZZ"))
        assertNull(savedGroupOrNull(rtIndex, null))
        assertEquals("BUT1|1E", savedGroupOrNull(rtIndex, "BUT1|1E"))
    }

    @Test
    fun weekendDaysOnlyWhenBusy() {
        val weekdays = listOf(DayRef.M, DayRef.TU, DayRef.W, DayRef.TH, DayRef.F)
        assertEquals(weekdays, weekDays(emptyList()))
        assertEquals(weekdays, weekDays(rt.filter { it.day != DayRef.SA && it.day != DayRef.SU }))
        assertEquals(weekdays + DayRef.SA, weekDays(listOf(rt[0].copy(day = DayRef.SA))))
        assertEquals(weekdays + DayRef.SU, weekDays(listOf(rt[0].copy(day = DayRef.SU))))
    }

    @Test
    fun defaultDayIsTodayInCurrentWeekElseMonday() {
        val days = weekDays(emptyList())
        assertEquals(DayRef.W, defaultDay(w48, days, LocalDate.of(2026, 11, 25)))
        assertEquals(DayRef.M, defaultDay(w48, days, LocalDate.of(2026, 12, 2)))
        // samedi sans cours : pas dans la liste → premier jour
        assertEquals(DayRef.M, defaultDay(w48, days, LocalDate.of(2026, 11, 28)))
    }

    @Test
    fun gapFormatting() {
        assertEquals("1h30", formatGap(90))
        assertEquals("45 min", formatGap(45))
        assertEquals("2h", formatGap(120))
        assertEquals("1h05", formatGap(65))
    }

    @Test
    fun targetTitleForSubgroup() {
        assertEquals("BUT1 · 1E", targetTitle(Target.Group("BUT1|1E"), rtIndex, emptyMap(), emptyList()))
        assertEquals(rtIndex.nodes.getValue("BUT1|BUT1").promoLabel, targetTitle(Target.Group("BUT1|BUT1"), rtIndex, emptyMap(), emptyList()))
        assertEquals("BUT9 · ZZ", targetTitle(Target.Group("BUT9|ZZ"), null, emptyMap(), emptyList()))
        assertEquals("Salle E104", targetTitle(Target.Room("E104"), rtIndex, emptyMap(), emptyList()))
        assertEquals("Anaïs AUPEIX", targetTitle(Target.Tutor("AAUP"), rtIndex, mapOf("AAUP" to Tutor("AAUP", "Anaïs", "AUPEIX", listOf("RT"))), emptyList()))
        assertEquals("SA", targetTitle(Target.Tutor("SA"), rtIndex, emptyMap(), emptyList()))
        val r101 = rt.first { it.moduleAbbrev == "R101" }
        assertEquals("R101 · ${r101.moduleName}", targetTitle(Target.Module("R101"), rtIndex, emptyMap(), rt))
        assertEquals("ZZZ", targetTitle(Target.Module("ZZZ"), rtIndex, emptyMap(), rt))
    }

    @Test
    fun courseStateNowPastOrNull() {
        val c = rt[0].copy(date = LocalDate.of(2026, 11, 24), start = 480, end = 570)
        assertEquals(CourseState.Past, courseState(c, LocalDateTime.of(2026, 11, 25, 7, 0)))
        assertEquals(CourseState.Now, courseState(c, LocalDateTime.of(2026, 11, 24, 8, 30)))
        assertEquals(CourseState.Past, courseState(c, LocalDateTime.of(2026, 11, 24, 9, 30)))
        assertNull(courseState(c, LocalDateTime.of(2026, 11, 24, 7, 59)))
        assertNull(courseState(c, LocalDateTime.of(2026, 11, 23, 12, 0)))
    }

    @Test
    fun stampFormatting() {
        val ms = LocalDateTime.of(2026, 12, 5, 14, 3).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        assertEquals("05/12 à 14h03", formatStamp(ms))
    }

    @Test
    fun pausesOf30MinOrMore() {
        val a = rt[0].copy(id = 1, start = 480, end = 570)
        val b = rt[0].copy(id = 2, start = 585, end = 675)
        val c = rt[0].copy(id = 3, start = 765, end = 855)
        assertEquals(listOf(0, 0, 90), gapsBefore(listOf(a, b, c)))
    }
}
