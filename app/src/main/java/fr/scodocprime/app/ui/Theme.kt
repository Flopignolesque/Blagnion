package fr.scodocprime.app.ui

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import fr.scodocprime.app.data.isRealNote
import java.util.Locale

val LocalAppTheme = staticCompositionLocalOf { Themes.all.first() }

val LocalKawaii = staticCompositionLocalOf { false }

val LocalRootBackground = staticCompositionLocalOf { Color.Black }

const val MODE_NEON = 3

val THEME_MODES = listOf(0 to "Système", 1 to "Clair", 2 to "Sombre")

fun ThemeSpec.modes(): List<Pair<Int, String>> = if (id == "arcenciel") THEME_MODES + (MODE_NEON to "Néon") else THEME_MODES

fun ThemeSpec.shownMode(mode: Int): Int = if (modes().any { it.first == mode }) mode else 2

val LocalRainbowNeon = staticCompositionLocalOf { false }

val ThemeSpec.hasModes: Boolean get() = force == null

private fun TextStyle.with(family: FontFamily?, scale: Float): TextStyle =
    copy(
        fontFamily = family ?: fontFamily,
        fontSize = fontSize * scale,
        lineHeight = lineHeight * scale,
    )

private fun typography(spec: ThemeSpec): Typography {
    val t = Typography()
    if (spec.bodyFont == null && spec.titleFont == null && spec.fontScale == 1f) return t
    val title = spec.titleFont ?: spec.bodyFont
    val body = spec.bodyFont
    val s = spec.fontScale
    return t.copy(
        displayLarge = t.displayLarge.with(title, s), displayMedium = t.displayMedium.with(title, s),
        displaySmall = t.displaySmall.with(title, s), headlineLarge = t.headlineLarge.with(title, s),
        headlineMedium = t.headlineMedium.with(title, s), headlineSmall = t.headlineSmall.with(title, s),
        titleLarge = t.titleLarge.with(title, s), titleMedium = t.titleMedium.with(body, s),
        titleSmall = t.titleSmall.with(body, s), bodyLarge = t.bodyLarge.with(body, s),
        bodyMedium = t.bodyMedium.with(body, s), bodySmall = t.bodySmall.with(body, s),
        labelLarge = t.labelLarge.with(body, s), labelMedium = t.labelMedium.with(body, s),
        labelSmall = t.labelSmall.with(body, s),
    )
}

fun cardShape(k: CardKind): CornerBasedShape = when (k) {
    CardKind.Rounded -> RoundedCornerShape(12.dp)
    CardKind.Square, CardKind.Term -> RoundedCornerShape(3.dp)
    CardKind.Paper, CardKind.Strong -> RoundedCornerShape(0.dp)
    CardKind.Neon, CardKind.Glass -> RoundedCornerShape(14.dp)
    CardKind.Ticket -> CutCornerShape(10.dp)
    CardKind.Pillow -> RoundedCornerShape(26.dp)
}

@Composable
fun themeBorder(): BorderStroke? {
    val cs = MaterialTheme.colorScheme
    return when (LocalAppTheme.current.card) {
        CardKind.Paper -> BorderStroke(1.dp, cs.outline)
        CardKind.Strong -> BorderStroke(2.dp, cs.onSurface)
        CardKind.Neon -> BorderStroke(1.5.dp, cs.primary)
        CardKind.Ticket -> BorderStroke(1.dp, cs.primary)
        CardKind.Term -> BorderStroke(1.dp, cs.outline)
        else -> null
    }
}

@Composable
fun AppTheme(mode: Int = 0, themeId: String = "auto", content: @Composable () -> Unit) {
    val spec = Themes.byId(themeId)
    val sysDark = isSystemInDarkTheme()
    val dark = spec.force ?: when (mode) {
        1 -> false
        2, MODE_NEON -> true
        else -> sysDark
    }
    val ctx = LocalContext.current
    val neon = spec.id == "arcenciel" && mode == MODE_NEON
    val scheme0 = when {
        neon -> RAINBOW_NEON
        spec.light == null && spec.dark == null -> when {
            Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
            else -> fallbackScheme(dark)
        }
        dark -> spec.dark ?: spec.light!!
        else -> spec.light ?: spec.dark!!
    }
    val rootBg = scheme0.background.takeIf { it.alpha > 0f } ?: scheme0.surfaceVariant
    val scheme = if (spec.deco != Deco.None) scheme0.copy(background = Color.Transparent) else scheme0

    CompositionLocalProvider(
        LocalAppTheme provides spec,
        LocalRainbowNeon provides neon,
        LocalKawaii provides (spec.id == "kawaii"),
        LocalRootBackground provides rootBg,
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = typography(spec),
            shapes = Shapes(medium = cardShape(spec.card)),
            content = content,
        )
    }
}

fun contrast(a: Color, b: Color): Float {
    val la = a.luminance() + 0.05f
    val lb = b.luminance() + 0.05f
    return maxOf(la, lb) / minOf(la, lb)
}

fun readable(c: Color, on: Color, min: Float = 4.5f): Color {
    if (contrast(c, on) >= min) return c
    val end = if (contrast(Color.Black, on) >= contrast(Color.White, on)) Color.Black else Color.White
    for (i in 1..19) {
        val x = lerp(c, end, i / 20f)
        if (contrast(x, on) >= min) return x
    }
    return end
}

@Composable
fun cardSurface(): Color {
    val root = LocalRootBackground.current.copy(alpha = 1f)
    return MaterialTheme.colorScheme.surfaceContainerHighest.compositeOver(root)
}

@Composable
fun tintInk(c: Color, min: Float = 4.5f): Color = readable(c, c.copy(alpha = 0.15f).compositeOver(cardSurface()), min)

@Composable
fun chipColors() = androidx.compose.material3.FilterChipDefaults.filterChipColors(
    containerColor = if (LocalAppTheme.current.id == "auto") Color.Transparent else MaterialTheme.colorScheme.surface,
)

@Composable
fun fieldColors(): androidx.compose.material3.TextFieldColors {
    val fill = if (LocalAppTheme.current.id == "auto") Color.Transparent else MaterialTheme.colorScheme.surfaceContainerLow
    return androidx.compose.material3.OutlinedTextFieldDefaults.colors(focusedContainerColor = fill, unfocusedContainerColor = fill)
}

fun String.glued(): String = split(" · ").joinToString(" · ") { it.replace(' ', '\u00A0') }

@Composable
fun rootInk(c: Color, min: Float = 4.5f): Color = readable(c, LocalRootBackground.current.copy(alpha = 1f), min)

fun noteColor(v: Double?): Color = when {
    v == null -> Color(0xFF8A8F98)
    v >= 14 -> Color(0xFF14935A)
    v >= 10 -> Color(0xFF43A047)
    v >= 8 -> Color(0xFFE6891A)
    else -> Color(0xFFD64545)
}

fun fmt(v: String?): String {
    if (v == null || !isRealNote(v)) return "—"
    val d = v.replace(',', '.').trim().toDoubleOrNull() ?: return v
    return fmt(d)
}

fun fmt(d: Double): String {
    val s = String.format(Locale.FRANCE, "%.2f", d)
    return s.trimEnd('0').trimEnd(',')
}

fun fmtDate(v: String?): String? {
    if (v == null) return null
    val m = Regex("""^(\d{4})-(\d{2})-(\d{2})""").find(v) ?: return v
    val (y, mo, d) = m.destructured
    return "$d/$mo/$y"
}

fun roman(v: Double): String {
    var n = v.toInt()
    if (n <= 0) return if (v == 0.0) "N" else fmt(v)
    val table = listOf(10 to "X", 9 to "IX", 5 to "V", 4 to "IV", 1 to "I")
    val sb = StringBuilder()
    for ((k, s) in table) while (n >= k) { sb.append(s); n -= k }
    val frac = v - v.toInt()
    if (frac > 0.001) sb.append(",").append(fmt(frac).substringAfter(","))
    return sb.toString()
}
