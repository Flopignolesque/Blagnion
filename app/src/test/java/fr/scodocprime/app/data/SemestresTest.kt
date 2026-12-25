package fr.scodocprime.app.data

import org.json.JSONArray
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class SemestresTest {
    private val sems = Parser.semestres(
        JSONArray(
            """
            [
              { "formsemestre_id": 900, "titre_num": "S1", "date_debut_iso": "2026-09-01", "date_fin_iso": "2027-01-24" },
              { "formsemestre_id": 850, "titre_num": "S2", "date_debut": "25/01/2027", "date_fin": "30/06/2027" }
            ]
            """.trimIndent(),
        ),
    )

    @Test fun readsBothDateFormats() {
        assertEquals(LocalDate.of(2026, 9, 1), sems[0].debut)
        assertEquals(LocalDate.of(2027, 1, 25), sems[1].debut)
    }

    @Test fun currentFollowsTheDatesNotTheNumber() {
        assertEquals("900", Parser.current(sems, LocalDate.of(2026, 12, 18))?.id)
        assertEquals("850", Parser.current(sems, LocalDate.of(2027, 2, 3))?.id)
        assertEquals("850", Parser.current(sems, LocalDate.of(2027, 8, 1))?.id)
    }

    @Test fun theFinishedSemesterIsStillWatchedForTwoMonths() {
        fun watched(y: Int, m: Int, d: Int) = Parser.watched(sems, LocalDate.of(y, m, d)).map { it.id }
        assertEquals(listOf("900"), watched(2026, 12, 18))
        assertEquals(listOf("850", "900"), watched(2027, 2, 3))
        assertEquals(listOf("850", "900"), watched(2027, 3, 24))
        assertEquals(listOf("850"), watched(2027, 3, 25))
        assertEquals(emptyList(), Parser.watched(emptyList()))
    }

    @Test fun betweenTwoSemestersTheFinishedOneStays() {
        val gap = listOf(sems[0], sems[1].copy(debut = LocalDate.of(2027, 2, 1)))
        assertEquals("900", Parser.current(gap, LocalDate.of(2027, 1, 28))?.id)
    }

    @Test fun withoutDatesTheHighestNumberWins() {
        val plain = listOf(Semestre("12", "S1", null), Semestre("40", "S2", null))
        assertEquals("40", Parser.current(plain)?.id)
    }
}
