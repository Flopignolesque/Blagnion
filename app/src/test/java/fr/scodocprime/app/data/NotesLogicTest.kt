package fr.scodocprime.app.data

import org.json.JSONObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NotesLogicTest {
    private val releve = Parser.releve(
        JSONObject(
            """
            {
              "ressources": {
                "R1.01": { "id": 10, "titre": "Initiation au développement", "evaluations": [
                  { "id": 1, "description": "QCM", "date": "2026-10-02", "note": { "value": "16.00" } },
                  { "id": 2, "description": "Projet", "date": "2026-12-01", "note": { "value": "08.00" } },
                  { "id": 3, "description": "DS final", "date": "2027-01-10", "note": { "value": "~" } }
                ] },
                "R1.02": { "id": 11, "titre": "Réseaux", "evaluations": [
                  { "id": 4, "description": "TP", "date": "2026-11-15", "note": { "value": "12.50" } }
                ] }
              },
              "saes": {
                "SAE1.01": { "id": 20, "titre": "Implémentation", "evaluations": [
                  { "id": 5, "description": "Rendu", "note": { "value": "14.00" } }
                ] }
              }
            }
            """.trimIndent(),
        ),
    )

    private fun event(code: String, id: Int, value: String, sem: String = "900", read: Boolean = false, ts: Long = 0L) =
        NoteEvent("$code|$id", sem, code, code, "Éval $id", value, null, ts, read, notified = true)

    private val min = 60_000L

    @Test fun refreshesOnlyWhenTheLastCheckIsOld() {
        val now = 100 * min
        assertFalse(shouldRefresh(now, lastCheck = now - 2 * min, lastAttempt = 0L, blocked = false))
        assertTrue(shouldRefresh(now, lastCheck = now - 6 * min, lastAttempt = now - 6 * min, blocked = false))
        assertTrue(shouldRefresh(now, lastCheck = 0L, lastAttempt = 0L, blocked = false))
        assertTrue(shouldRefresh(now, lastCheck = now + 60 * min, lastAttempt = 0L, blocked = false))
    }

    @Test fun waitsAfterAFailureAndStopsWhenTheSessionIsOver() {
        val now = 100 * min
        assertFalse(shouldRefresh(now, lastCheck = 0L, lastAttempt = now - min / 2, blocked = false))
        assertTrue(shouldRefresh(now, lastCheck = 0L, lastAttempt = now - 2 * min, blocked = false))
        assertFalse(shouldRefresh(now, lastCheck = 0L, lastAttempt = 0L, blocked = true))
    }

    @Test fun onlyNotesReallyOnThePageAreSeen() {
        val m = releve.module("R1.01")!!
        val shown = event("R1.01", 1, "16.00")
        val events = listOf(
            shown,
            event("R1.01", 2, "11.00"),
            event("R1.01", 3, "10.00"),
            event("R1.01", 9, "15.00"),
            event("R1.02", 4, "12.50"),
            event("R1.01", 1, "16.00", sem = "850"),
            event("R1.01", 2, "08.00", read = true),
        )
        assertEquals(listOf(shown), seenOnPage(events, "900", m))
        assertEquals(emptyList(), seenOnPage(events, null, m))
    }

    @Test fun homeAlwaysShowsThreeNotes() {
        val none = latestNotes(releve, emptyList(), "900")
        assertEquals(listOf("R1.01|2", "R1.02|4", "R1.01|1"), none.others.map { it.eval.key })
        val one = latestNotes(releve, listOf(event("R1.02", 4, "12.50")), "900")
        assertEquals(listOf("R1.02|4"), one.events.map { it.key })
        assertEquals(listOf("R1.01|2", "R1.01|1"), one.others.map { it.eval.key })
        assertEquals(3, one.size)
    }

    @Test fun recentEventsFillTheHomeFirst() {
        val events = listOf(event("R1.01", 1, "16.00"), event("R9.99", 7, "10.00", sem = "850"), event("R1.02", 4, "12.50"), event("SAE1.01", 5, "14.00"), event("R1.01", 2, "08.00"))
        val l = latestNotes(releve, events, "900")
        assertEquals(listOf("R1.01|1", "R1.02|4", "SAE1.01|5"), l.events.map { it.key })
        assertEquals(emptyList(), l.others)
    }

    @Test fun notesOutsideHistoryAreSortedAndNeverRepeated() {
        assertEquals(listOf("R1.01|2", "R1.02|4", "R1.01|1", "SAE1.01|5"), notesOutsideHistory(releve, emptyList(), "900").map { it.eval.key })
        val events = listOf(event("R1.01", 2, "08.00", read = true), event("R1.02", 4, "12.50", sem = "850"))
        assertEquals(listOf("R1.02|4", "R1.01|1", "SAE1.01|5"), notesOutsideHistory(releve, events, "900").map { it.eval.key })
    }

    private fun abs(json: String) = Parser.releve(JSONObject(json))

    @Test fun absenceTotalsAcceptDecimals() {
        val half = abs("""{ "semestre": { "absences": { "injustifie": "1.0", "total": "2,5" } } }""").absTotals()
        assertEquals(AbsTotals(2.5, 1.0), half)
        assertEquals(1.5, half.just)
        assertEquals(AbsTotals(3.0, 0.0), abs("""{ "semestre": { "absences": { "injustifie": 0, "total": 3 } } }""").absTotals())
        val zero = abs("""{ "semestre": { "absences": { "total": "0.0" } } }""").absTotals()
        assertEquals(AbsTotals(0.0, 0.0), zero)
    }

    @Test fun absencesAreCountedOnlyWhenScodocGivesNoTotal() {
        val list = """"absences": [
            { "date": "2026-10-01", "statut": "absent", "justifie": true },
            { "date": "2026-10-02", "statut": "absent", "justifie": false },
            { "date": "2026-10-03", "statut": "retard", "justifie": false } ]"""
        assertEquals(AbsTotals(2.0, 1.0), abs("{ $list }").absTotals())
        assertEquals(AbsTotals(4.0, 1.0), abs("""{ "semestre": { "absences": { "total": "4", "injustifie": "1" } }, $list }""").absTotals())
        assertEquals(AbsTotals(null, null), abs("{}").absTotals())
        assertEquals(null, abs("{}").absTotals().just)
    }

    @Test fun emptyAbsenceListTellsTheTruth() {
        assertEquals("Aucune absence ce semestre.", absWithoutDetail(0.0))
        assertEquals("ScoDoc ne donne que les totaux, sans le détail.", absWithoutDetail(2.5))
        assertFalse("Aucune absence" in absWithoutDetail(null))
    }

    @Test fun absenceUnitIsWrittenOut() {
        assertEquals("Absences comptées en demi-journées", absUnit("1/2 J."))
        assertEquals("Absences comptées en jours", absUnit("J."))
        assertEquals("Absences comptées en heures", absUnit("H."))
        assertEquals("Unité des absences\u00A0: créneaux", absUnit("créneaux"))
    }

    @Test fun longSemesterNamesAreShortened() {
        assertEquals("BUT MMI semestre 2", shortSem("Bachelor Universitaire de Technologie  MMI semestre 2"))
        assertEquals("BUT R&T semestre 1 FI", shortSem("BUT R&T semestre 1 FI"))
    }

    @Test fun namesakeSemestersGetTheirYear() {
        val names = semNames(listOf(Semestre("1", "BUT MMI semestre 1", "2024"), Semestre("2", "BUT R&T semestre 1", "2025"), Semestre("3", "BUT R&T semestre 1", "2026")))
        assertEquals(mapOf("1" to "BUT MMI semestre 1", "2" to "BUT R&T semestre 1 (2025-2026)", "3" to "BUT R&T semestre 1 (2026-2027)"), names)
    }

    @Test fun anExcusedAbsenceIsNotAMissingNote() {
        fun count(vararg v: String?) = notesCount(Module(null, "R1", "R1", v.mapIndexed { i, x -> Evaluation("R1|$i", "$i", "DS", null, null, x?.let { NoteVal(it, null, null, null) }) }, false))
        assertEquals("Aucune évaluation", count())
        assertEquals("Absence excusée", count("EXC"))
        assertEquals("Pas encore de note", count("~", null))
        assertEquals("1 note", count("12"))
        assertEquals("2 notes", count("12", "ABS", "EXC"))
        assertEquals("1 note sur 3", count("12", "~", "ATT"))
    }

    @Test fun absencesAreSortedByDayThenHour() {
        val r = abs("""{ "absences": [
            { "date": "2026-11-02", "debut": 8, "statut": "absent" },
            { "date": "2026-11-02", "debut": "13.5", "statut": "retard" },
            { "date": "2026-11-03", "debut": "9:30", "statut": "absent" },
            { "date": "2026-11-02", "debut": "10h", "statut": "present" } ] }""")
        assertEquals(listOf("9h30", "13h30", "8h"), r.absences.map { it.debut })
    }

    @Test fun theSportBonusAndEmptyUnitsAreNotSkills() {
        val r = abs("""{ "semestre": { "ECTS": { "acquis": 12.0, "total": "30.0" } }, "ues": {
            "UE1": { "titre": "Administrer", "moyenne": { "value": "12" } },
            "UE2": { "titre": "Connecter", "ressources": { "R101": { "coef": 2 } } },
            "UE3": { "titre": "Vide" },
            "Sport": { "type": 1, "titre": "Bonus sport", "moyenne": { "value": "0.2" } } } }""")
        assertEquals(listOf("UE1", "UE2"), r.ues.map { it.code })
        assertEquals("12 / 30", r.ects)
    }

    @Test fun absencesAreNotShownAsGrades() {
        assertEquals("absence", statusLabel("ABS"))
        assertEquals("absence excusée", statusLabel(" exc "))
        assertTrue("ATT".isPending())
        assertFalse("12.00".isPending())
        assertFalse(null.isPending())
    }
}
