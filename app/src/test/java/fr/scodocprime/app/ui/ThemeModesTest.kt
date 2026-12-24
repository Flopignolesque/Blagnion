package fr.scodocprime.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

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

    @Test fun cardColorsRepeatInOrder() {
        assertEquals(cardColor(0), cardColor(7))
        assertEquals(7, (0..6).map { cardColor(it) }.toSet().size)
    }

    @Test fun textStaysReadableInEveryTheme() {
        fun check(what: String, ink: Color, on: Color, min: Float) =
            assertTrue(contrast(ink, on) >= min, "$what : ${contrast(ink, on)}")
        for (t in Themes.all) for (cs in listOfNotNull(t.light, t.dark)) {
            val root = (if (cs.background.alpha > 0f) cs.background else cs.surfaceVariant).copy(alpha = 1f)
            val card = cs.surfaceContainerHighest.compositeOver(root)
            check("${t.id} carte", cs.onSurface, card, 4.5f)
            check("${t.id} sélection", cs.onSecondaryContainer, cs.secondaryContainer.compositeOver(root), 4.5f)
            check("${t.id} bouton", cs.onPrimary, cs.primary, 3f)
            for (v in listOf(null, 5.0, 9.0, 12.0, 17.0)) {
                check("${t.id} note $v", readable(noteColor(v), card), card, 4.5f)
                val pill = noteColor(v).copy(alpha = 0.15f).compositeOver(card)
                check("${t.id} pastille $v", readable(noteColor(v), pill, 3.5f), pill, 3.5f)
            }
            for (ue in listOf(0xFFB80004, 0xFFF97B3D, 0xFFFEB40B)) check("${t.id} UE", readable(Color(ue), card), card, 4.5f)
        }
    }

    @Test fun readableColorsAreLeftAlone() {
        assertEquals(Color.Black, readable(Color.Black, Color.White))
        assertEquals(Color(0xFF14935A), readable(Color(0xFF14935A), Color.White, 3f))
    }
}
