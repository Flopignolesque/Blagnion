package fr.scodocprime.app.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class ThemesTest {
    private val kept = listOf("auto", "kawaii", "casino", "noiror", "aquarium", "cosmos", "arcenciel", "neant", "divin", "bureau98")

    @Test
    fun keptIdsExactly() {
        assertEquals(kept, Themes.all.map { it.id })
        assertEquals(kept, IconAliases.ids)
    }

    @Test
    fun removedIdsFallBackToNormal() {
        for (id in listOf("terminal", "hentai", "bleu", "hologramme", null)) {
            assertEquals("auto", Themes.byId(id).id)
        }
    }

    @Test
    fun iconAliasForRemovedTheme() {
        assertEquals("auto", IconAliases.aliasFor("feet"))
        assertEquals("cosmos", IconAliases.aliasFor("cosmos"))
    }
}
