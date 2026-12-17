package fr.scodocprime.app.ui

import kotlin.test.Test
import kotlin.test.assertEquals

class ThemeModesTest {
    @Test fun modeChoiceOnlyWhenBothExist() {
        for (t in Themes.all) assertEquals((t.light == null) == (t.dark == null), t.hasModes, t.id)
    }

    @Test fun neonOnlyForRainbow() {
        for (t in Themes.all) {
            assertEquals(t.id == "arcenciel", t.modes().any { it.first == MODE_NEON }, t.id)
            assertEquals(if (t.id == "arcenciel") MODE_NEON else 2, t.shownMode(MODE_NEON), t.id)
        }
    }

    @Test fun spectrumGoesFromRedToViolet() {
        assertEquals(spectrumAt(0f), spectrumAt(-3f))
        assertEquals(spectrumAt(1f), spectrumAt(9f))
        assertEquals(7, (0..6).map { spectrumAt(it / 6f) }.toSet().size)
    }

    @Test fun cardColorsRepeatInOrder() {
        assertEquals(cardColor(0), cardColor(7))
        assertEquals(7, (0..6).map { cardColor(it) }.toSet().size)
    }
}
