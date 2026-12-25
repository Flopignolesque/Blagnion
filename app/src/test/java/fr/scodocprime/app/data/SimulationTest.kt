package fr.scodocprime.app.data

import org.json.JSONObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SimulationTest {
    private fun releve(ue1: String = "12.40", ue2: String = "08.00", gen: String = "10.20") = Parser.releve(
        JSONObject(
            """
            {
              "semestre": { "notes": { "value": "$gen" } },
              "ues": {
                "UE1.1": { "titre": "Réaliser", "moyenne": { "value": "$ue1" }, "ECTS": { "acquis": 6, "total": 6 },
                           "bonus": "00.00", "malus": "00.00",
                           "ressources": { "R1.01": { "id": 10, "coef": 3, "moyenne": "16.00" } },
                           "saes": { "SAE1.01": { "id": 20, "coef": 2, "moyenne": "07.00" } } },
                "UE1.2": { "titre": "Optimiser", "moyenne": { "value": "$ue2" }, "ECTS": { "acquis": 0, "total": 6 },
                           "bonus": "00.00", "malus": "00.00",
                           "ressources": { "R1.01": { "id": 10, "coef": 1, "moyenne": "12.00" } },
                           "saes": { "SAE1.01": { "id": 20, "coef": 4, "moyenne": "07.00" } } }
              },
              "ressources": {
                "R1.01": { "id": 10, "titre": "Initiation au développement", "evaluations": [
                  { "id": 1, "description": "QCM", "coef": "01.00", "evaluation_type": 0,
                    "poids": { "UE1.1": 1.0, "UE1.2": 0.0 }, "note": { "value": "16.00" } },
                  { "id": 2, "description": "Projet", "coef": "02.00", "evaluation_type": 0,
                    "poids": { "UE1.1": 0.0, "UE1.2": 1.0 }, "note": { "value": "08.00" } },
                  { "id": 3, "description": "DS final", "coef": "01.00", "evaluation_type": 0,
                    "poids": { "UE1.1": 1.0, "UE1.2": 1.0 }, "note": { "value": "~" } },
                  { "id": 4, "description": "Rattrapage", "coef": null, "evaluation_type": 1,
                    "poids": { "UE1.1": 1.0, "UE1.2": 1.0 }, "note": { "value": "12.00" } },
                  { "id": 5, "description": "Rattrapage 2", "coef": null, "evaluation_type": 1,
                    "poids": { "UE1.1": 1.0, "UE1.2": 1.0 }, "note": { "value": "~" } },
                  { "id": 6, "description": "Ne compte nulle part", "coef": "01.00", "evaluation_type": 0,
                    "poids": { "UE1.1": 0.0, "UE1.2": 0.0 }, "note": { "value": "~" } }
                ] }
              },
              "saes": {
                "SAE1.01": { "id": 20, "titre": "Implémentation", "evaluations": [
                  { "id": 7, "description": "Rendu", "coef": "01.00", "poids": { "UE1.1": 1.0, "UE1.2": 1.0 },
                    "note": { "value": "14.00" } },
                  { "id": 8, "description": "Soutenance", "coef": "01.00", "poids": { "UE1.1": 1.0, "UE1.2": 1.0 },
                    "note": { "value": "ABS" } }
                ] }
              }
            }
            """.trimIndent(),
        ),
    )

    private fun near(expected: Double, actual: Double?) {
        assertNotNull(actual)
        assertEquals(expected, actual, 1e-9)
    }

    @Test fun moduleAveragesComeFromScodocPerUe() {
        val r = releve()
        assertEquals(mapOf("UE1.1" to 16.0, "UE1.2" to 12.0), r.moyennesUe("R1.01").toMap())
        assertEquals(15.0, r.moyenneTri("R1.01")!!, 1e-9)
        assertEquals(mapOf("UE1.1" to 7.0, "UE1.2" to 7.0), r.moyennesUe("SAE1.01").toMap())
        assertNull(r.moyenneTri("R9.99"))
    }

    @Test fun parsesWeightsAndType() {
        val e = releve().module("R1.01")!!.evaluations
        assertEquals(mapOf("UE1.1" to 1.0, "UE1.2" to 0.0), e[0].poids)
        assertEquals(Evaluation.RATTRAPAGE, e[3].type)
        assertEquals(1.0, releve().module("SAE1.01")!!.evaluations[0].poidsIn("UE1.2"))
    }

    @Test fun ownCalculationFollowsScodocRules() {
        val res = Sim.compute(releve(), calibrate = false)
        near(12.4, res.ue("UE1.1"))
        near(8.0, res.ue("UE1.2"))
        near(10.2, res.general)
    }

    @Test fun realNotesGiveExactlyWhatScodocShows() {
        val res = Sim.compute(releve(ue1 = "13.00", ue2 = "09.10", gen = "11.05"))
        near(13.0, res.ue("UE1.1"))
        near(9.1, res.ue("UE1.2"))
        near(11.05, res.general)
    }

    @Test fun simulatedNoteAddsItsEffectOnTopOfScodoc() {
        val r = releve(ue1 = "13.00", ue2 = "09.10", gen = "11.05")
        val res = Sim.compute(r, mapOf("R1.01|3" to 20.0))
        near(14.2, res.ue("UE1.1"))
        near(9.1, res.ue("UE1.2"))
        near(11.65, res.general)
    }

    @Test fun pendingSkipsResitsAndEvalsWithoutWeight() {
        assertEquals(listOf("R1.01|3"), Sim.pending(releve()).map { it.eval.key })
    }

    @Test fun absenceCountsAsZeroAndCanBeSimulated() {
        val r = releve()
        val abs = r.module("SAE1.01")!!.evaluations[1]
        assertEquals(0.0, Sim.realNote(abs))
        assertEquals(14.0, Sim.realNote(r.module("SAE1.01")!!.evaluations[0]))
        assertNull(Sim.realNote(r.module("R1.01")!!.evaluations[2]))
        assertNull(Sim.realNote(abs.copy(note = NoteVal("EXC", null, null, null))))
        val same = Sim.compute(r, mapOf(abs.key to 0.0))
        near(12.4, same.ue("UE1.1"))
        val better = Sim.compute(r, mapOf(abs.key to 10.0))
        near(14.4, better.ue("UE1.1"))
        near(12.0, better.ue("UE1.2"))
    }

    @Test fun validatingEveryUeAsksAtLeastAsMuchAsTheGeneralAverage() {
        fun note(n: Sim.Need) = when (n) {
            Sim.Need.Safe, Sim.Need.Nothing -> 0.0
            is Sim.Need.AtLeast -> n.note
            is Sim.Need.Impossible -> n.note ?: 99.0
        }
        val r = releve()
        val all = note(Sim.solve(r, emptyMap(), Sim.Target.AllUes(10.0)))
        assertEquals(all, r.ues.maxOf { note(Sim.solve(r, emptyMap(), Sim.Target.OneUe(it.code, 10.0))) })
        assertEquals(true, note(Sim.solve(r, emptyMap(), Sim.Target.General(10.0))) <= all)
        assertEquals("UE1.2", hardestUe(r, 10.0))
    }

    private fun stuck() = Parser.releve(
        JSONObject(
            """
            {
              "semestre": { "notes": { "value": "9.00" } },
              "ues": {
                "UE1.1": { "titre": "Finie", "moyenne": { "value": "08.00" }, "ECTS": { "acquis": 0, "total": 6 },
                           "ressources": { "R1.01": { "id": 10, "coef": 1, "moyenne": "08.00" } }, "saes": {} },
                "UE1.2": { "titre": "En cours", "moyenne": { "value": "10.00" }, "ECTS": { "acquis": 6, "total": 6 },
                           "ressources": { "R1.02": { "id": 11, "coef": 1, "moyenne": "10.00" } }, "saes": {} }
              },
              "ressources": {
                "R1.01": { "id": 10, "titre": "Tout noté", "evaluations": [
                  { "id": 1, "description": "DS", "coef": "01.00", "poids": { "UE1.1": 1.0 }, "note": { "value": "08.00" } } ] },
                "R1.02": { "id": 11, "titre": "Reste un DS", "evaluations": [
                  { "id": 2, "description": "DS1", "coef": "01.00", "poids": { "UE1.2": 1.0 }, "note": { "value": "10.00" } },
                  { "id": 3, "description": "DS2", "coef": "01.00", "poids": { "UE1.2": 1.0 }, "note": { "value": "~" } } ] }
              },
              "saes": {}
            }
            """.trimIndent(),
        ),
    )

    @Test fun aUeThatCanNoLongerMoveIsTheOneThatBlocks() {
        val r = stuck()
        assertEquals(Sim.Need.Impossible(null), Sim.solve(r, emptyMap(), Sim.Target.OneUe("UE1.1", 10.0)))
        assertEquals(Sim.Need.Impossible(null), Sim.solve(r, emptyMap(), Sim.Target.AllUes(10.0)))
        assertEquals("UE1.1", hardestUe(r, 10.0))
    }

    @Test fun theAnnouncedNoteIsExactlyTheOneNeeded() {
        var checked = 0
        for (r in listOf(releve(), releve(ue1 = "09.60", ue2 = "09.80", gen = "09.70"))) {
            fun general(x: Double) = Sim.compute(r, Sim.pending(r).associate { it.eval.key to x }).general!!
            for (t in 80..180) {
                val need = Sim.solve(r, emptyMap(), Sim.Target.General(t / 10.0))
                if (need is Sim.Need.AtLeast) {
                    checked++
                    assertEquals(true, general(need.note) >= t / 10.0 - 1e-9, "$t : ${need.note}")
                    assertEquals(true, general(need.note - 0.01) < t / 10.0, "$t : ${need.note}")
                }
                if (need is Sim.Need.Impossible) assertEquals(true, general(20.0) < t / 10.0)
            }
        }
        assertEquals(true, checked >= 5, "$checked")
    }

    @Test fun typedNotesStayAndOnlyTheOthersMove() {
        val r = releve()
        assertEquals(emptyList(), Sim.open(r, mapOf("R1.01|3" to 4.0)))
        assertEquals(Sim.Need.Impossible(null), Sim.solve(r, mapOf("R1.01|3" to 0.0), Sim.Target.General(10.5)))
        assertEquals(Sim.Need.Safe, Sim.solve(r, mapOf("R1.01|3" to 20.0), Sim.Target.General(10.5)))
        assertEquals(Sim.Need.AtLeast(18.0), Sim.solve(r, emptyMap(), Sim.Target.General(10.5)))
    }

    @Test fun aUeWithoutAnyExamIsNeitherWonNorLost() {
        val base = stuck()
        val empty = Ue("UE1.3", "Vide", null, null, null, null, null, null, listOf(UeModule("R1.09", 2.0, null)))
        val r = base.copy(ues = base.ues.filter { it.code == "UE1.2" } + empty)
        assertEquals(Sim.Need.Nothing, Sim.solve(r, emptyMap(), Sim.Target.OneUe("UE1.3", 10.0)))
        assertEquals(Sim.Need.Safe, Sim.solve(r, emptyMap(), Sim.Target.OneUe("UE1.2", 5.0)))
        assertEquals(Sim.solve(r, emptyMap(), Sim.Target.OneUe("UE1.2", 12.0)), Sim.solve(r, emptyMap(), Sim.Target.AllUes(12.0)))
        assertEquals("UE1.2", hardestUe(r, 12.0))
        assertEquals(Sim.Need.Nothing, Sim.solve(base.copy(ues = listOf(empty)), emptyMap(), Sim.Target.AllUes(10.0)))
    }

    @Test fun tenIsTenDespiteRounding() {
        assertFalse(Sim.isUnder(9.999999999999998, 10.0))
        assertFalse(Sim.isUnder(null, 10.0))
        assertTrue(Sim.isUnder(9.99, 10.0))
    }

    @Test fun subjectsAreSortedResourcesThenSaes() {
        fun m(code: String, sae: Boolean) = Module(null, code, code, emptyList(), sae)
        val mods = listOf(m("SAÉ1.02", true), m("R1.10", false), m("R1.02", false), m("SAÉ1.01", true), m("R1.01", false), m("R1.2", false))
        assertEquals(
            listOf("R1.01", "R1.02", "R1.2", "R1.10", "SAÉ1.01", "SAÉ1.02"),
            mods.sortedWith(Sim.moduleOrder).map { it.code },
        )
    }

    private fun hardestUe(r: Releve, goal: Double) =
        Sim.hardestUe(r.ues.associate { it.code to Sim.solve(r, emptyMap(), Sim.Target.OneUe(it.code, goal)) })
}
