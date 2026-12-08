package fr.scodocprime.app.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class ThemesTest {
    private val kept = listOf("auto", "kawaii", "casino", "noiror", "aquarium", "cosmos", "arcenciel", "neant", "divin", "bureau98")

    @Test
    fun keptIdsExactly() {
        assertEquals(kept, Themes.all.map { it.id })
    }

    @Test
    fun removedIdsFallBackToNormal() {
        for (id in listOf("terminal", "hentai", "bleu", "hologramme", null)) {
            assertEquals("auto", Themes.byId(id).id)
        }
    }
}
