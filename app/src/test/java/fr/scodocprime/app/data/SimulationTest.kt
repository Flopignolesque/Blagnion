package fr.scodocprime.app.data

import org.json.JSONObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/**
 * Relevé BUT au format ScoDoc : chaque évaluation a un poids par UE, il y a un rattrapage et une absence.
 *
 * Calcul ScoDoc attendu :
 * - R1.01 dans UE1.1 : seule e1 compte (16) ; le rattrapage (12) est moins bon → 16.
 * - R1.01 dans UE1.2 : seule e2 compte (8) ; le rattrapage (12) est meilleur → 12.
 * - SAE1.01 : 14 et ABS (= 0) → 7 dans les deux UE.
 * - UE1.1 = (3 × 16 + 2 × 7) / 5 = 12,4 ; UE1.2 = (1 × 12 + 4 × 7) / 5 = 8 ; générale = 10,2.
 */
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
        // ScoDoc voit des notes absentes du relevé : ses moyennes priment.
        val res = Sim.compute(releve(ue1 = "13.00", ue2 = "09.10", gen = "11.05"))
        near(13.0, res.ue("UE1.1"))
        near(9.1, res.ue("UE1.2"))
        near(11.05, res.general)
    }

    @Test fun simulatedNoteAddsItsEffectOnTopOfScodoc() {
        val r = releve(ue1 = "13.00", ue2 = "09.10", gen = "11.05")
        val res = Sim.compute(r, mapOf("R1.01|3" to 20.0))
        // UE1.1 : R1.01 passe de 16 à 18 → +3 × 2 / 5 = +1,2.
        near(14.2, res.ue("UE1.1"))
        // UE1.2 : R1.01 = (8 × 2 + 20) / 3 = 12, pas mieux que le rattrapage (12) → inchangée.
        near(9.1, res.ue("UE1.2"))
        near(11.65, res.general)
    }

    @Test fun pendingSkipsResitsAndEvalsWithoutWeight() {
        assertEquals(listOf("R1.01|3"), Sim.pending(releve()).map { it.eval.key })
    }

    @Test fun subjectsAreSortedResourcesThenSaes() {
        fun m(code: String, sae: Boolean) = Module(null, code, code, emptyList(), sae)
        val mods = listOf(m("SAÉ1.02", true), m("R1.10", false), m("R1.02", false), m("SAÉ1.01", true), m("R1.01", false), m("R1.2", false))
        assertEquals(
            listOf("R1.01", "R1.02", "R1.2", "R1.10", "SAÉ1.01", "SAÉ1.02"),
            mods.sortedWith(Sim.moduleOrder).map { it.code },
        )
    }
}
