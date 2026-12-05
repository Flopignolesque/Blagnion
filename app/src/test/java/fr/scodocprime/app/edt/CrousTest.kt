package fr.scodocprime.app.edt

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CrousTest {
    private val menu = parseCrousMenu(fixture("crous-blagnac.html"))

    @Test
    fun parsesThe3DaysOfLunchMenus() {
        assertEquals(listOf(LocalDate.of(2026, 11, 25), LocalDate.of(2026, 11, 26), LocalDate.of(2026, 11, 27)), menu.map { it.date })
        val wed = menu[0]
        assertEquals(1, wed.meals.size)
        assertEquals("Déjeuner", wed.meals[0].title)
        assertEquals(listOf("Entrées", "Menu traditionnel", "Desserts"), wed.meals[0].sections.map { it.title })
    }

    @Test
    fun itemsAreCleanAndTheSousReserveLineBecomesAFlag() {
        val thu = menu[1].meals[0]
        assertEquals(listOf("Cordon bleu à la bolognaise", "Poisson du jour", "Crumble butternut, pomme de terre", "Channa massala riz", "Poêlée rustique"), thu.sections[1].items)
        assertTrue(thu.subjectToChange)
        assertFalse(menu[2].meals[0].subjectToChange)
        assertTrue("Macédoine, œuf" in thu.sections[0].items)
    }

    @Test
    fun noMenuSectionEmptyList() {
        assertEquals(emptyList(), parseCrousMenu("<html><body>Fermé</body></html>"))
    }

    @Test
    fun htmlEntitiesAreDecoded() {
        val html = "<div class=\"menu\"><time datetime=\"2026-12-01\">x</time><div class=\"meal\"><h4 class=\"meal_title\">D&eacute;jeuner</h4>" +
            "<ul class=\"meal_foodies\"><li>PLATS<ul><li>Poulet &amp; frites</li><li>Cr&#232;me br&ucirc;l&eacute;e</li></ul></li></ul></div></div>"
        val day = parseCrousMenu(html).single()
        assertEquals("Déjeuner", day.meals[0].title)
        assertEquals(MenuSection("Plats", listOf("Poulet & frites", "Crème brûlée")), day.meals[0].sections[0])
    }
}
