package fr.scodocprime.app.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FreshTextTest {
    private val now = 1_800_000_000_000L
    private val min = 60_000L
    private val day = 24 * 60 * min

    @Test fun successIsDated() {
        assertEquals("Mis à jour à l'instant", freshText(now - 5_000, false, now))
        assertEquals("Mis à jour il y a 4 min", freshText(now - 4 * min, false, now))
        assertEquals("Mis à jour il y a 3 h", freshText(now - 180 * min, false, now))
        assertEquals("Mis à jour il y a 2 j", freshText(now - 2 * day, false, now))
    }

    @Test fun failureSaysHowOldTheDataIs() {
        assertEquals("Non actualisé", freshText(null, true, now))
        assertEquals("Non actualisé", freshText(now - 5_000, true, now))
        assertEquals("Non actualisé depuis 4 min", freshText(now - 4 * min, true, now))
        assertNull(freshText(null, false, now))
    }

    @Test fun oldDatesReadWell() {
        val old = now - 20 * day
        val d = java.text.SimpleDateFormat("dd/MM", java.util.Locale.FRANCE).format(java.util.Date(old))
        assertEquals("Mis à jour le $d", freshText(old, false, now))
        assertEquals("Non actualisé depuis le $d", freshText(old, true, now))
    }

    @Test fun missingAverageIsADash() {
        assertEquals("—", fmt("~"))
        assertEquals("—", fmt(null as String?))
        assertEquals("ABS", fmt("ABS"))
        assertEquals("12,5", fmt("12.50"))
    }
}
