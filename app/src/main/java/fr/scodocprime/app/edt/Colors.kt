package fr.scodocprime.app.edt

import kotlin.math.max
import kotlin.math.min

/** Couleurs d'un module, en ARGB (0xAARRGGBB). Mêmes valeurs que betterflop/src/domain/colors.ts. */
data class ModuleColors(val bg: Long, val fg: Long, val accent: Long)

private const val TEXT_LIGHT = 0xFF1C2430L
private const val TEXT_DARK = 0xFFE4E8EEL

/** FNV-1a 32 bits sur les unités UTF-16, comme le JS. */
internal fun fnv1a(s: String): Long {
    var h = 2166136261L.toInt()
    for (ch in s) {
        h = h xor ch.code
        h *= 16777619
    }
    return h.toLong() and 0xFFFFFFFFL
}

internal fun hslToArgb(h: Long, s0: Double, l0: Double): Long {
    val s = s0 / 100.0
    val l = l0 / 100.0
    fun k(n: Int) = (n + h / 30.0) % 12
    val a = s * min(l, 1 - l)
    fun f(n: Int) = l - a * max(-1.0, min(k(n) - 3, min(9 - k(n), 1.0)))
    fun ch(x: Double) = Math.round(x * 255).coerceIn(0, 255)
    return (0xFFL shl 24) or (ch(f(0)) shl 16) or (ch(f(8)) shl 8) or ch(f(4))
}

/** Couleur douce et stable par module : pastel en clair, sourde en sombre. */
fun moduleColor(abbrev: String, dark: Boolean): ModuleColors {
    val h = fnv1a(abbrev.ifEmpty { "?" }) % 360
    return if (!dark) ModuleColors(hslToArgb(h, 45.0, 93.0), TEXT_LIGHT, hslToArgb(h, 45.0, 45.0))
    else ModuleColors(hslToArgb(h, 22.0, 21.0), TEXT_DARK, hslToArgb(h, 45.0, 65.0))
}
