package fr.scodocprime.app.edt

import fr.scodocprime.app.data.Parser
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ExamsTest {
    private val w48 = IsoWeek(2026, 48)
    private val index = buildGroupIndex(fixture("tree-RT.json"), fixture("transversal-RT.json"))
    private val courses = normalizeCourses(fixture("sc-RT-2026-48.json"), "RT", w48, parseConstraints(fixture("constraints-RT.json")))
    private val monday = LocalDateTime.of(2026, 11, 23, 7, 0)

    @Test fun keepsOnlyGradedCoursesOfTheGroup() {
        val all = courses.filter { isExam(it) }
        val mine = leavesOf(index, "BUT1").map { upcomingExams(courses, Filter.Group(it, index), monday) }
        assertTrue(mine.any { it.isNotEmpty() })
        for (list in mine) {
            assertTrue(list.size < all.size)
            assertTrue(list.all { e -> isExam(e) && e.groups.any { it.promo == "BUT1" } })
            assertEquals(list.sortedWith(courseOrder), list)
        }
        assertTrue(upcomingExams(courses, Filter.Group(leavesOf(index, "BUT1")[0], index), monday.plusWeeks(1)).isEmpty())
    }

    @Test fun sameExamInTwoRoomsIsShownOnce() {
        val g = leavesOf(index, "BUT1")[0]
        val c = courses.first().copy(graded = true, groups = listOf(CourseGroup(g, "BUT1", "1", true)), room = "E1")
        val r = upcomingExams(listOf(c, c.copy(id = 2, room = "E2")), Filter.Group(g, index), monday)
        assertEquals(listOf("E1+E2"), r.map { it.room })
    }

    @Test fun matchesFlopAndScodocCodes() {
        assertEquals(moduleKey("R1.01"), moduleKey("R101"))
        assertEquals(moduleKey("R1.12"), moduleKey("R112"))
        assertEquals(moduleKey("SAÉ 1.03"), moduleKey("SAE13"))
        assertEquals(moduleKey("R5.01"), moduleKey("R501_P3"))
        assertTrue(moduleKey("R1.01") != moduleKey("R110"))
        for (s in listOf("Archi", "EE1", "SAE5", "SAE3_a", "MATH3_i", "Reseau12", "SAC5", "")) assertNull(moduleKey(s), s)
    }

    @Test fun readsTheCoefOfEachUe() {
        val r = Parser.releve(JSONObject("""{"ues":{
            "UE1.1":{"ressources":{"R1.01":{"coef":12},"R1.02":{"coef":3}},"saes":{"SAE1.03":{"coef":20}}},
            "UE1.2":{"ressources":{"R1.01":{"coef":4.5}},"saes":{}},
            "UE1.3":{"ressources":{"R1.01":{"coef":0}},"saes":{}}}}"""))
        assertEquals(listOf(UeCoef("UE1.1", 12.0), UeCoef("UE1.2", 4.5)), examCoefs("R101", "", listOf(r), null)!!.coefs)
        assertEquals(listOf(UeCoef("UE1.1", 20.0)), examCoefs("SAE13", "", listOf(r), null)!!.coefs)
        assertNull(examCoefs("R301", "", listOf(r), null))
        assertNull(examCoefs("Archi", "", listOf(r), null))
    }

    @Test fun fallsBackOnTheFullNameThenOnTheUsersChoice() {
        val r = Parser.releve(JSONObject("""{"ues":{"UE1.2":{"titre":"Optimiser","ressources":{"R1.03":{"coef":21},"R1.10":{"coef":6}},"saes":{}}},
            "ressources":{"R1.03":{"id":1,"titre":"Introduction à l'architecture des ordinateurs","evaluations":[]},
                          "R1.10":{"id":2,"titre":"Anglais","evaluations":[]}},"saes":{}}"""))
        val archi = examCoefs("Archi", "Introduction à l’Architecture des ordinateurs", listOf(r), null)!!
        assertEquals(CoefMatch("R1.03", listOf(UeCoef("UE1.2", 21.0, "Optimiser")), false), archi)
        assertNull(examCoefs("English1", "Anglais technique", listOf(r), null))
        assertEquals("R1.10" to true, examCoefs("English1", "Anglais technique", listOf(r), "R1.10")!!.let { it.code to it.chosen })
        assertEquals("R1.03", examCoefs("Archi", "Introduction à l'architecture des ordinateurs", listOf(r), "R9.99")!!.code)
        assertEquals(listOf("R1.03", "R1.10"), modulesWithCoef(r).map { it.code })
    }

    @Test fun labels() {
        assertEquals("Examen TP", examLabel("ExamTP240"))
        assertEquals("Examen", examLabel("Exam45"))
        assertEquals("TD noté", examLabel("TD240"))
        assertEquals("DS", examLabel("DS"))
        val d = LocalDate.of(2026, 12, 17)
        assertEquals(listOf("aujourd'hui", "demain", "dans 3 jours"), listOf(0L, 1L, 3L).map { countdown(d.plusDays(it), d) })
    }
}
