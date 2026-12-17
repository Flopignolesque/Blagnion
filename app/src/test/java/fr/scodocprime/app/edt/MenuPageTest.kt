package fr.scodocprime.app.edt

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MenuPageTest {
    private val menu = parseCrousMenu(fixture("crous-blagnac.html"))

    @Test fun threeRowsInOrder() {
        val rows = menuRows(menu[0].meals[0])
        assertEquals(listOf("Entrées", "Plats", "Desserts"), rows.map { it.first.label })
        assertTrue(rows.all { it.second.isNotEmpty() })
        val odd = menuRows(Meal("Dîner", listOf(MenuSection("Pizzas", listOf("Reine"))), false))
        assertEquals(listOf(0, 1, 0), odd.map { it.second.size })
    }

    @Test fun arrowsSkipTheWeekend() {
        val friday = LocalDate.of(2026, 11, 27)
        assertEquals(LocalDate.of(2026, 11, 30), stepMenuDay(menu, friday, 1))
        assertEquals(friday, stepMenuDay(menu, LocalDate.of(2026, 11, 30), -1))
        val saturday = friday.plusDays(1)
        assertEquals(saturday, stepMenuDay(menu + DayMenu(saturday, emptyList()), friday, 1))
        assertEquals(5, menuWeekDays(menu, isoWeekOf(friday)).size)
    }

    @Test fun findsTheNextPublishedMenu() {
        assertEquals(LocalDate.of(2026, 11, 25), nextMenuDay(menu, LocalDate.of(2026, 11, 20)))
        assertNull(nextMenuDay(menu, LocalDate.of(2026, 11, 27)))
    }
}
