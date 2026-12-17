package fr.scodocprime.app.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TypedNoteTest {
    @Test fun readsCommaAndDot() {
        assertEquals(6.91, Sim.parseNote("6,91"))
        assertEquals(6.91, Sim.parseNote("6.91"))
        assertEquals(12.0, Sim.parseNote("12,"))
        assertEquals(0.0, Sim.parseNote("0"))
        assertEquals(20.0, Sim.parseNote("20"))
    }

    @Test fun refusesOutOfRange() {
        for (t in listOf("", "20,01", "25", "-1", "abc", ",5", "1,234")) assertNull(Sim.parseNote(t), t)
    }

    @Test fun onlyNumbersCanBeTyped() {
        for (t in listOf("", "1", "12,", "12.5", "12,55")) assertTrue(Sim.isTyping(t), t)
        for (t in listOf("a", "123", "1,555", "1,,", "-")) assertFalse(Sim.isTyping(t), t)
    }
}
