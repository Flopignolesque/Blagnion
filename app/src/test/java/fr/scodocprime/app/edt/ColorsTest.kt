package fr.scodocprime.app.edt

import org.json.JSONArray
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class ColorsTest {
    private fun luminance(argb: Long): Double {
        val ch = listOf(16, 8, 0).map { ((argb shr it) and 0xFF) / 255.0 }
            .map { c -> if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4) }
        return 0.2126 * ch[0] + 0.7152 * ch[1] + 0.0722 * ch[2]
    }

    private fun contrast(a: Long, b: Long): Double {
        val (x, y) = listOf(luminance(a), luminance(b)).sortedDescending()
        return (x + 0.05) / (y + 0.05)
    }

    @Test
    fun stableForTheSameModule() {
        assertEquals(moduleColor("R101", false), moduleColor("R101", false))
    }

    @Test
    fun differentModulesGetDifferentHues() {
        assertNotEquals(moduleColor("R101", false).bg, moduleColor("R102", false).bg)
    }

    @Test
    fun readableTextOnEveryModuleBackgroundBothModes() {
        val arr = JSONArray(fixture("modules-RT.json"))
        val mods = (0 until minOf(50, arr.length())).map { arr.getJSONObject(it).getString("abbrev") }
        for (dark in listOf(false, true)) for (m in mods) {
            val c = moduleColor(m, dark)
            assertEquals(if (dark) 0xFFE4E8EEL else 0xFF1C2430L, c.fg)
            assertTrue(contrast(c.fg, c.bg) >= 4.5)
            assertEquals(0xFFL, c.bg ushr 24)
        }
    }

    @Test
    fun matchesBetterFlopHex() {
        // Valeurs sorties par colors.ts (node)
        assertEquals(ModuleColors(0xFFE5ECF5L, 0xFF1C2430L, 0xFF3F6AA6L), moduleColor("R101", false))
        assertEquals(ModuleColors(0xFF2A3441L, 0xFFE4E8EEL, 0xFF7E9FCEL), moduleColor("R101", true))
        assertEquals(ModuleColors(0xFFF5EFE5L, 0xFF1C2430L, 0xFFA67F3FL), moduleColor("SAÉ1.02", false))
        assertEquals(ModuleColors(0xFF412A2BL, 0xFFE4E8EEL, 0xFFCE7E80L), moduleColor("", true))
    }
}
