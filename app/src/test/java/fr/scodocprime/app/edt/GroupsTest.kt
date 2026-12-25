package fr.scodocprime.app.edt

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class GroupsTest {
    private val rt = buildGroupIndex(fixture("tree-RT.json"), null)
    private val info = buildGroupIndex(fixture("tree-INFO.json"), null)
    private val gim = buildGroupIndex(fixture("tree-GIM.json"), fixture("transversal-GIM.json"))

    @Test
    fun rtPromosAndAncestors() {
        assertEquals(listOf("BUT1", "BUT2", "BUT2A", "BUT3", "BUT3A"), rt.promos.map { it.promo })
        assertEquals(listOf("BUT1|1E", "BUT1|1G3", "BUT1|BUT1"), ancestorsOf(rt, "BUT1|1E"))
        val n = rt.nodes.getValue("BUT1|1E")
        assertEquals("BUT1", n.promo); assertEquals("1E", n.name); assertEquals("BUT1|1G3", n.parent); assertEquals(2, n.depth)
    }

    @Test
    fun infoDeepTreeRootsNamedCeNamesRepeatedAcrossPromos() {
        assertEquals(listOf("BUT1", "BUT2", "BUT3"), info.promos.map { it.label })
        assertEquals(listOf("BUT2|1A", "BUT2|1", "BUT2|12", "BUT2|CE"), ancestorsOf(info, "BUT2|1A"))
        assertNotNull(info.nodes["BUT1|1A"])
        assertEquals("BUT1|1", info.nodes.getValue("BUT1|1A").parent)
        assertEquals("BUT2|1", info.nodes.getValue("BUT2|1A").parent)
    }

    @Test
    fun gimTransversalGroupsAreRelevantToOverlappingStructuralGroups() {
        val keys = relevantGroupKeys(gim, "GIM1|1A")
        assertTrue("GIM1|1STA" in keys)
        assertTrue("GIM1|1TA" in keys)
        assertFalse("GIM1|1EEM" in keys)
        assertTrue("GIM1|1TD1" in keys)
        assertTrue("GIM1|GIM1" in keys)
        assertFalse("GIM1|1B" in keys)
    }

    @Test
    fun choosingATdIncludesTransversalGroupsOfItsSubGroups() {
        assertTrue("GIM1|1EEM" in relevantGroupKeys(gim, "GIM1|1TD2"))
    }

    @Test
    fun aParentGroupShowsTheCoursesOfItsSubGroups() {
        assertEquals(setOf("BUT1|1G3", "BUT1|BUT1", "BUT1|1E", "BUT1|1F"), relevantGroupKeys(rt, "BUT1|1G3"))
        assertTrue(leavesOf(rt, "BUT1").all { it in relevantGroupKeys(rt, "BUT1|BUT1") })
    }

    @Test
    fun leavesOfPromo() {
        assertEquals(listOf("BUT1|1A", "BUT1|1B", "BUT1|1C", "BUT1|1D", "BUT1|1E", "BUT1|1F"), leavesOf(rt, "BUT1"))
    }

    @Test
    fun unknownGroupIsItsOwnRelevantSet() {
        assertEquals(setOf("BUT9|ZZ"), relevantGroupKeys(rt, "BUT9|ZZ"))
    }
}
