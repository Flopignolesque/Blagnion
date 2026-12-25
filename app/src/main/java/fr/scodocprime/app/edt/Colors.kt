package fr.scodocprime.app.edt

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

data class ModuleColors(val bg: Long, val fg: Long, val accent: Long)

private const val TEXT_LIGHT = 0xFF1C2430L
private const val TEXT_DARK = 0xFFE4E8EEL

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

private fun luminance(argb: Long): Double {
    fun lin(shift: Int): Double {
        val c = ((argb shr shift) and 0xFF) / 255.0
        return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }
    return 0.2126 * lin(16) + 0.7152 * lin(8) + 0.0722 * lin(0)
}

private fun contrast(a: Long, b: Long): Double {
    val x = luminance(a)
    val y = luminance(b)
    return (max(x, y) + 0.05) / (min(x, y) + 0.05)
}

private fun accentOn(bg: Long, h: Long, from: Int, step: Int): Long {
    var l = from
    while (contrast(hslToArgb(h, 45.0, l.toDouble()), bg) < 4.5) l += step
    return hslToArgb(h, 45.0, l.toDouble())
}

internal fun moduleHue(abbrev: String): Long {
    val number = abbrev.filter { it.isDigit() }.take(9).toLongOrNull() ?: 0
    return (fnv1a(abbrev.filterNot { it.isDigit() }) + number * 68) % 360
}

fun moduleColor(abbrev: String, dark: Boolean): ModuleColors {
    val h = moduleHue(abbrev)
    val bg = if (dark) hslToArgb(h, 22.0, 21.0) else hslToArgb(h, 45.0, 93.0)
    return if (dark) ModuleColors(bg, TEXT_DARK, accentOn(bg, h, 65, 3)) else ModuleColors(bg, TEXT_LIGHT, accentOn(bg, h, 45, -3))
}
