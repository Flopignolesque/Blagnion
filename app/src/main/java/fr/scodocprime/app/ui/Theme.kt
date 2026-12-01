package fr.scodocprime.app.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import java.util.Locale

/** true quand le thème secret kawaii est actif (l'interface devient goofy). */
val LocalKawaii = staticCompositionLocalOf { false }

/** Modes : 0 système, 1 clair, 2 sombre, 3 AMOLED (noir pur). */
val THEME_MODES = listOf(0 to "Système", 1 to "Clair", 2 to "Sombre", 3 to "AMOLED")

/** Palettes proposées (99 = secret, ajouté seulement une fois débloqué). */
val PALETTES = listOf(0 to "Auto", 1 to "Bleu", 2 to "Violet", 3 to "Vert", 4 to "Orange", 5 to "Rose")

private data class Seed(
    val lp: Long, val lpc: Long, val lt: Long,
    val dp: Long, val dpc: Long, val dt: Long,
)

private val SEEDS = mapOf(
    1 to Seed(0xFF3355CC, 0xFFDCE1FF, 0xFF7A5279, 0xFFB4C5FF, 0xFF173EA8, 0xFFDEBCDF),
    2 to Seed(0xFF6B4EBF, 0xFFE9DDFF, 0xFF984061, 0xFFD0BCFF, 0xFF4F378B, 0xFFFFB0C8),
    3 to Seed(0xFF2E7D4F, 0xFFB2F1C4, 0xFF3B6470, 0xFF96D5A9, 0xFF135235, 0xFFA3CDDA),
    4 to Seed(0xFFB3541E, 0xFFFFDBCB, 0xFF6D5E0F, 0xFFFFB691, 0xFF7D2D00, 0xFFDBC66E),
    5 to Seed(0xFFB0306A, 0xFFFFD9E3, 0xFF7C5635, 0xFFFFB0CA, 0xFF8A1A51, 0xFFF0BC95),
)

private fun seeded(s: Seed, dark: Boolean): ColorScheme = if (dark) {
    darkColorScheme(
        primary = Color(s.dp), onPrimary = Color(0xFF1A1A1A), primaryContainer = Color(s.dpc),
        onPrimaryContainer = Color(s.dp), tertiary = Color(s.dt),
    )
} else {
    lightColorScheme(
        primary = Color(s.lp), onPrimary = Color.White, primaryContainer = Color(s.lpc),
        onPrimaryContainer = Color(s.lp).copy(alpha = 0.9f), tertiary = Color(s.lt),
    )
}

private fun kawaiiScheme(dark: Boolean): ColorScheme = if (dark) {
    darkColorScheme(
        primary = Color(0xFFFF8CC6), onPrimary = Color(0xFF3D0024),
        primaryContainer = Color(0xFF6B1E4C), onPrimaryContainer = Color(0xFFFFD6EC),
        secondary = Color(0xFFC9A3FF), tertiary = Color(0xFF7FE7FF),
        background = Color(0xFF2A0A20), onBackground = Color(0xFFFFE3F2),
        surface = Color(0xFF34102A), onSurface = Color(0xFFFFE3F2),
        surfaceVariant = Color(0xFF4A1A3C), onSurfaceVariant = Color(0xFFF5BFDD),
        surfaceContainer = Color(0xFF3C1232), surfaceContainerHigh = Color(0xFF461840),
        surfaceContainerHighest = Color(0xFF52204A), surfaceContainerLow = Color(0xFF34102A),
    )
} else {
    lightColorScheme(
        primary = Color(0xFFFF2E93), onPrimary = Color.White,
        primaryContainer = Color(0xFFFFD6EC), onPrimaryContainer = Color(0xFF6B0039),
        secondary = Color(0xFF9B5DE5), tertiary = Color(0xFF00B7F0),
        background = Color(0xFFFFF0F8), onBackground = Color(0xFF4A1030),
        surface = Color(0xFFFFF5FB), onSurface = Color(0xFF4A1030),
        surfaceVariant = Color(0xFFFFE0F0), onSurfaceVariant = Color(0xFF8A3A66),
        surfaceContainer = Color(0xFFFFE6F3), surfaceContainerHigh = Color(0xFFFFDDEE),
        surfaceContainerHighest = Color(0xFFFFD3E9), surfaceContainerLow = Color(0xFFFFEEF7),
    )
}

private fun amoled(s: ColorScheme): ColorScheme = s.copy(
    background = Color.Black, surface = Color.Black,
    surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xFF080808),
    surfaceContainer = Color(0xFF101010), surfaceContainerHigh = Color(0xFF161616),
    surfaceContainerHighest = Color(0xFF1C1C1C),
)

private fun goofyTypography(): Typography {
    val t = Typography()
    val f = FontFamily.Cursive
    return t.copy(
        displayLarge = t.displayLarge.copy(fontFamily = f), displayMedium = t.displayMedium.copy(fontFamily = f),
        displaySmall = t.displaySmall.copy(fontFamily = f), headlineLarge = t.headlineLarge.copy(fontFamily = f),
        headlineMedium = t.headlineMedium.copy(fontFamily = f), headlineSmall = t.headlineSmall.copy(fontFamily = f),
        titleLarge = t.titleLarge.copy(fontFamily = f), titleMedium = t.titleMedium.copy(fontFamily = f),
        titleSmall = t.titleSmall.copy(fontFamily = f), bodyLarge = t.bodyLarge.copy(fontFamily = f),
        bodyMedium = t.bodyMedium.copy(fontFamily = f), bodySmall = t.bodySmall.copy(fontFamily = f),
        labelLarge = t.labelLarge.copy(fontFamily = f), labelMedium = t.labelMedium.copy(fontFamily = f),
        labelSmall = t.labelSmall.copy(fontFamily = f),
    )
}

@Composable
fun AppTheme(mode: Int = 0, palette: Int = 0, content: @Composable () -> Unit) {
    val dark = when (mode) {
        1 -> false
        2, 3 -> true
        else -> isSystemInDarkTheme()
    }
    val ctx = LocalContext.current
    val kawaii = palette == PALETTE_KAWAII
    var scheme = when {
        kawaii -> kawaiiScheme(dark)
        palette in SEEDS -> seeded(SEEDS.getValue(palette), dark)
        Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        else -> seeded(SEEDS.getValue(1), dark)
    }
    if (mode == 3 && !kawaii) scheme = amoled(scheme)
    CompositionLocalProvider(LocalKawaii provides kawaii) {
        MaterialTheme(
            colorScheme = scheme,
            typography = if (kawaii) goofyTypography() else Typography(),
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
