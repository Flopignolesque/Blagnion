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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import fr.scodocprime.app.edt.ModuleColors
import fr.scodocprime.app.edt.moduleColor
import fr.scodocprime.app.ui.LocalAppTheme
import fr.scodocprime.app.ui.readable

val LocalEdtDark = staticCompositionLocalOf { false }
val LocalEdtTitle = staticCompositionLocalOf<FontFamily?> { null }

object EdtPalette {
    fun now(dark: Boolean) = if (dark) Color(0xFFF59E6B) else Color(0xFFC2410C)
    fun exam(dark: Boolean) = if (dark) ModuleColors(0xFF7A1F1A, 0xFFFDE8E6, 0xFFFF8A80) else ModuleColors(0xFFF4C7C3, 0xFF3B0D0A, 0xFFB42318)
}

@Composable
fun edtMuted(on: Color = MaterialTheme.colorScheme.background): Color = readable(if (LocalEdtDark.current) Color(0xFF9AA4B1) else Color(0xFF5F6977), on)

@Composable
fun edtAccent(): Color = readable(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.background)

fun ModuleColors.ink(): Color = readable(Color(accent), Color(bg))

@Composable
fun edtColors(abbrev: String): ModuleColors = moduleColor(abbrev, LocalEdtDark.current)

internal val WeekIcon: ImageVector by lazy {
    icon("Semaine", "M6 5H3c-.55 0-1 .45-1 1v12c0 .55.45 1 1 1h3c.55 0 1-.45 1-1V6c0-.55-.45-1-1-1zm14 0h-3c-.55 0-1 .45-1 1v12c0 .55.45 1 1 1h3c.55 0 1-.45 1-1V6c0-.55-.45-1-1-1zm-7 0h-3c-.55 0-1 .45-1 1v12c0 .55.45 1 1 1h3c.55 0 1-.45 1-1V6c0-.55-.45-1-1-1z")
}

internal val DayIcon: ImageVector by lazy {
    icon("Jour", "M2 21h19v-3H2v3zM20 8H3c-.55 0-1 .45-1 1v6c0 .55.45 1 1 1h17c.55 0 1-.45 1-1V9c0-.55-.45-1-1-1zM2 3v3h19V3H2z")
}

private fun icon(name: String, path: String): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).addPath(addPathNodes(path), fill = SolidColor(Color.Black)).build()

@Composable
fun edtBackground(): Color {
    val cs = MaterialTheme.colorScheme
    return (if (LocalAppTheme.current.id == "auto") cs.surface else cs.surfaceContainerLow).copy(alpha = 1f)
}

@Composable
fun EdtSurface(modifier: Modifier = Modifier, fill: Boolean = true, content: @Composable () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val bg = edtBackground()
    val dark = bg.luminance() < 0.5f
    val title = LocalEdtTitle.current ?: MaterialTheme.typography.titleMedium.fontFamily
    MaterialTheme(colorScheme = cs.copy(background = bg), typography = Typography(), shapes = MaterialTheme.shapes) {
        CompositionLocalProvider(LocalEdtDark provides dark, LocalEdtTitle provides title, LocalContentColor provides cs.onSurface) {
            Box((if (fill) modifier.fillMaxSize() else modifier).background(bg)) {
                content()
                EdtTouchFx(LocalAppTheme.current.id, Modifier.matchParentSize())
            }
        }
    }
}
