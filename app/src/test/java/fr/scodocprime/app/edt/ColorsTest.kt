package fr.scodocprime.app.edt

import org.json.JSONArray
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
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
    fun modulesOfASemesterAreEasyToTellApart() {
        val hues = (101..115).map { moduleHue("R$it") }
        for (i in hues.indices) for (j in 0 until i) {
            val gap = abs(hues[i] - hues[j])
            assertTrue(min(gap, 360 - gap) >= 20, "R${101 + j} et R${101 + i}")
        }
    }

    @Test
    fun readableTextOnEveryModuleBackgroundBothModes() {
        val arr = JSONArray(fixture("modules-RT.json"))
        val mods = (0 until minOf(50, arr.length())).map { arr.getJSONObject(it).getString("abbrev") }
        for (dark in listOf(false, true)) for (m in mods) {
            val c = moduleColor(m, dark)
            assertEquals(if (dark) 0xFFE4E8EEL else 0xFF1C2430L, c.fg)
            assertTrue(contrast(c.fg, c.bg) >= 4.5)
            assertTrue(contrast(c.accent, c.bg) >= 4.5, m)
            assertEquals(0xFFL, c.bg ushr 24)
        }
    }

    @Test
    fun sameColorsAsTheWebsite() {
        assertEquals(ModuleColors(0xFFE5F0F5L, 0xFF1C2430L, 0xFF377190L), moduleColor("R101", false))
        assertEquals(ModuleColors(0xFF2A3941L, 0xFFE4E8EEL, 0xFF7EB2CEL), moduleColor("R101", true))
        assertEquals(ModuleColors(0xFFE5F5EAL, 0xFF1C2430L, 0xFF2E7A45L), moduleColor("SAÉ1.02", false))
        assertEquals(ModuleColors(0xFF41412AL, 0xFFE4E8EEL, 0xFFCDCE7EL), moduleColor("", true))
    }
}
