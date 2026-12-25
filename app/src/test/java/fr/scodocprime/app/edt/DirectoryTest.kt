package fr.scodocprime.app.edt

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DirectoryTest {
    @Test
    fun parsesThe5DepartmentsFromTheHomePage() {
        val depts = parseDepartments(fixture("home.html"))
        assertEquals(5, depts.size)
        assertTrue(Department("RT", "Réseaux et Télécommunications") in depts)
    }

    @Test
    fun emptyHtmlNoDepartments() {
        assertEquals(emptyList(), parseDepartments(""))
    }

    @Test
    fun fallbackDepartments() {
        assertEquals(listOf("INFO", "CS", "GIM", "RT", "LPMA"), FALLBACK_DEPARTMENTS.map { it.code })
    }

    private val links = parseIcsLinks(fixture("ics-RT.html"))

    @Test
    fun groupTutorAndRoomLinks() {
        assertEquals("https://flopedt.iut-blagnac.fr/fr/ics/RT/structural_group/538.ics", links.groups["1E"])
        assertTrue(Regex("""/fr/ics/RT/tutor/\d+\.ics$""").containsMatchIn(links.tutors.getValue("AAUP")))
        assertTrue(Regex("""/fr/ics/RT/room/\d+\.ics$""").containsMatchIn(links.rooms.getValue("A011")))
    }

    @Test
    fun ambiguousGroupNamesGiveNoLink() {
        val html = "<a href=\"/fr/ics/INFO/structural_group/1.ics\">Copier ce lien - 1A</a>" +
            "<a href=\"/fr/ics/INFO/structural_group/2.ics\">Copier ce lien - 1A</a>"
        assertFalse("1A" in parseIcsLinks(html).groups)
    }

    @Test
    fun tutorsDropEmailAndKeepDepartments() {
        val tutors = parseTutors(fixture("tutors-RT.json"))
        val t = tutors.first { it.username == "AAUP" }
        assertEquals(Tutor("AAUP", "Zoé", "EXEMPLE-AAUP", listOf("RT")), t)
        assertEquals("Zoé EXEMPLE-AAUP", tutorName(t, "AAUP"))
        assertEquals("ZZ", tutorName(null, "ZZ"))
    }

    @Test
    fun modulesAndRooms() {
        val mods = parseModules(fixture("modules-RT.json"))
        assertEquals(ModuleInfo("ACCBUT1", "Accueil BUT1", "BUT1"), mods.first())
        val rooms = parseRooms(fixture("rooms-RT.json")).names
        assertEquals(rooms.distinct(), rooms)
        assertTrue("Amphi1" in rooms && "E104" in rooms)
    }

    @Test
    fun aRoomSharesItsTimetableWithTheRoomsItIsPartOf() {
        val groups = parseRooms(fixture("rooms-RT.json")).groups
        assertEquals(setOf("E104", "E1045"), roomsSharing("E104", groups))
        assertEquals(setOf("E1045", "E104", "E105", "E1056"), roomsSharing("E1045", groups))
        assertEquals(setOf("E211"), roomsSharing("E211", groups))
        assertEquals(setOf("inconnue"), roomsSharing("inconnue", groups))
    }

    @Test
    fun decodesEntities() {
        assertEquals("Génie & \"Maint\" 'x' <y>", decodeEntities("G&#233;nie &amp; &quot;Maint&quot; &#x27;x&apos; &lt;y&gt;"))
    }

    @Test
    fun foldSearchIgnoresAccentsAndCase() {
        assertEquals("eloise", foldSearch(" Éloïse "))
        assertEquals("cafe creme", foldSearch("Café CRÈME"))
    }
}
