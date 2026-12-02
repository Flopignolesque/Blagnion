package fr.scodocprime.app.ui

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import java.util.Locale

/** Thème actif (textes, style des pastilles, décor…). */
val LocalAppTheme = staticCompositionLocalOf { Themes.all.first() }

/** true quand le thème kawaii est actif. */
val LocalKawaii = staticCompositionLocalOf { false }

/** Couleur de fond réelle (le fond Material est rendu transparent quand le thème a un décor). */
val LocalRootBackground = staticCompositionLocalOf { Color.Black }

/** Modes : 0 système, 1 clair, 2 sombre, 3 AMOLED (noir pur). */
val THEME_MODES = listOf(0 to "Système", 1 to "Clair", 2 to "Sombre", 3 to "AMOLED")

private fun amoled(s: ColorScheme): ColorScheme = s.copy(
    background = Color.Black, surface = Color.Black,
    surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xFF080808),
    surfaceContainer = Color(0xFF101010), surfaceContainerHigh = Color(0xFF161616),
    surfaceContainerHighest = Color(0xFF1C1C1C),
)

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
    CardKind.Neon -> RoundedCornerShape(14.dp)
    CardKind.Ticket -> CutCornerShape(10.dp)
    CardKind.Pillow -> RoundedCornerShape(26.dp)
}

/** Bordure des cartes selon le thème. */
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
        2, 3 -> true
        else -> sysDark
    }
    val ctx = LocalContext.current
    var scheme = when {
        spec.rarity == null || (spec.light == null && spec.dark == null) -> when {
            spec.seed in 1..5 -> seededScheme(spec.seed, dark)
            Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
            else -> seededScheme(1, dark)
        }
        dark -> spec.dark ?: spec.light!!
        else -> spec.light ?: spec.dark!!
    }
    if (mode == 3 && dark && spec.force == null && spec.deco == Deco.None) scheme = amoled(scheme)
    val rootBg = scheme.background
    if (spec.deco != Deco.None) scheme = scheme.copy(background = Color.Transparent)

    CompositionLocalProvider(
        LocalAppTheme provides spec,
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

fun noteColor(v: Double?): Color = when {
    v == null -> Color(0xFF8A8F98)
    v >= 14 -> Color(0xFF14935A)
    v >= 10 -> Color(0xFF43A047)
    v >= 8 -> Color(0xFFE6891A)
    else -> Color(0xFFD64545)
}

/** "12.50" -> "12,5" ; laisse tel quel ce qui n'est pas un nombre (ABS, EXC…). */
fun fmt(v: String?): String {
    if (v == null) return "–"
    val d = v.replace(',', '.').trim().toDoubleOrNull() ?: return v
    return fmt(d)
}

fun fmt(d: Double): String {
    val s = String.format(Locale.FRANCE, "%.2f", d)
    return s.trimEnd('0').trimEnd(',')
}

/** "2024-10-05..." -> "05/10/2024" */
fun fmtDate(v: String?): String? {
    if (v == null) return null
    val m = Regex("""^(\d{4})-(\d{2})-(\d{2})""").find(v) ?: return v
    val (y, mo, d) = m.destructured
    return "$d/$mo/$y"
}

/** 14 -> "XIV", 12.5 -> "XII,5" (thème Philosophe). */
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
