package fr.scodocprime.app.edt

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WeekTest {
    private fun d(y: Int, m: Int, day: Int) = LocalDate.of(y, m, day)

    @Test
    fun isoWeekOfCases() {
        assertEquals(IsoWeek(2026, 48), isoWeekOf(d(2026, 11, 25)))
        assertEquals(IsoWeek(2026, 53), isoWeekOf(d(2026, 12, 31)))
        assertEquals(IsoWeek(2027, 1), isoWeekOf(d(2027, 1, 4)))
        assertEquals(IsoWeek(2020, 53), isoWeekOf(d(2021, 1, 1)))
    }

    @Test
    fun addWeeksCrossesYears() {
        assertEquals(IsoWeek(2027, 1), addWeeks(IsoWeek(2026, 53), 1))
        assertEquals(IsoWeek(2026, 53), addWeeks(IsoWeek(2027, 1), -1))
        assertEquals(IsoWeek(2025, 52), addWeeks(IsoWeek(2026, 48), -48))
    }

    @Test
    fun dateOfCases() {
        assertEquals(d(2026, 11, 25), dateOf(IsoWeek(2026, 48), DayRef.W))
        assertEquals(d(2027, 1, 4), dateOf(IsoWeek(2027, 1), DayRef.M))
    }

    @Test
    fun displayWeekForJumpsToNextWeekOnWeekends() {
        assertEquals(IsoWeek(2026, 49), displayWeekFor(d(2026, 11, 28)))
        assertEquals(IsoWeek(2026, 49), displayWeekFor(d(2026, 11, 29)))
        assertEquals(IsoWeek(2026, 48), displayWeekFor(d(2026, 11, 27)))
    }

    @Test
    fun weekKeyRoundTripAndValidation() {
        assertEquals("2026-W08", weekKey(IsoWeek(2026, 8)))
        assertEquals(IsoWeek(2026, 48), parseWeekKey("2026-W48"))
        assertEquals(IsoWeek(2026, 53), parseWeekKey("2026-W53"))
        assertNull(parseWeekKey("2027-W53"))
        assertNull(parseWeekKey("2026-W54"))
        assertNull(parseWeekKey("abc"))
    }

    @Test
    fun formatTimeAndFormatDayLabel() {
        assertEquals("8h00", formatTime(480))
        assertEquals("18h45", formatTime(1125))
        assertEquals("mer. 25/11", formatDayLabel(d(2026, 11, 25)))
    }

    @Test
    fun longLabels() {
        assertEquals("Mercredi 25 novembre", formatLongDay(d(2026, 11, 25)))
        assertEquals("Semaine 48 · 23–27 nov.", formatWeekLabel(IsoWeek(2026, 48)))
        assertEquals("Semaine 49 · 30 nov. – 4 déc.", formatWeekLabel(IsoWeek(2026, 49)))
    }

    @Test
    fun dayRefCodes() {
        assertEquals(DayRef.TH, dayRefOf("th"))
        assertNull(dayRefOf("x"))
    }
}
