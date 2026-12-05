package fr.scodocprime.app.ui.edt

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import fr.scodocprime.app.edt.ModuleColors
import fr.scodocprime.app.edt.moduleColor
import fr.scodocprime.app.ui.LocalAppTheme

/** true quand le fond de l'emploi du temps est sombre. */
val LocalEdtDark = staticCompositionLocalOf { false }

/** Couleurs fixes de BetterFlop (styles.css). */
object EdtPalette {
    fun muted(dark: Boolean) = if (dark) Color(0xFF9AA4B1) else Color(0xFF5F6977)
    fun accent(dark: Boolean) = if (dark) Color(0xFF8FB0DC) else Color(0xFF3D5A80)
    fun now(dark: Boolean) = if (dark) Color(0xFFF59E6B) else Color(0xFFC2410C)
    fun exam(dark: Boolean) = if (dark) ModuleColors(0xFF7A1F1A, 0xFFFDE8E6, 0xFFFF8A80) else ModuleColors(0xFFF4C7C3, 0xFF3B0D0A, 0xFFB42318)
}

@Composable
fun edtColors(abbrev: String): ModuleColors = moduleColor(abbrev, LocalEdtDark.current)

/**
 * Fond opaque et typographie par défaut : l'emploi du temps reste lisible quel que soit le thème.
 * Le seul effet de thème est l'effet de toucher ([EdtTouchFx]).
 */
@Composable
fun EdtSurface(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val bg = cs.surfaceContainerLow.copy(alpha = 1f)
    val dark = bg.luminance() < 0.5f
    MaterialTheme(colorScheme = cs.copy(background = bg), typography = Typography(), shapes = MaterialTheme.shapes) {
        CompositionLocalProvider(LocalEdtDark provides dark, LocalContentColor provides cs.onSurface) {
            Box(modifier.fillMaxSize().background(bg)) {
                content()
                EdtTouchFx(LocalAppTheme.current.id, Modifier.matchParentSize())
            }
        }
    }
}
