package fr.scodocprime.app.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

fun visibleThemes(kawaiiUnlocked: Boolean): List<ThemeSpec> = Themes.all.filter { it.id != "kawaii" || kawaiiUnlocked }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemesScreen(vm: MainViewModel) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Thèmes", fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, ) },
            )
        },
    ) { pad ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(104.dp),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(pad).fillMaxSize(),
        ) {
            val current = Themes.byId(vm.activeTheme)
            if (current.hasModes) item(key = "mode", span = { GridItemSpan(maxLineSpan) }) {
                ChoiceRow("Mode", current.modes(), current.shownMode(vm.theme), start = 4.dp) { vm.setThemeMode(it) }
            }
            items(visibleThemes(vm.kawaiiUnlocked), key = { it.id }) { t ->
                ThemeCell(t, vm.activeTheme == t.id) { vm.equipTheme(t.id) }
            }
        }
    }
}

@Composable
fun ThemePreview(t: ThemeSpec, modifier: Modifier = Modifier, emojiSize: Int = 34) {
    val colors = themePreview(t)
    Box(
        modifier.background(Brush.linearGradient(colors.takeIf { it.size >= 2 } ?: (colors + colors))),
        contentAlignment = Alignment.Center,
    ) {
        Text(t.emoji, fontSize = emojiSize.sp, color = Color.White, fontWeight = FontWeight.Black)
    }
}

@Composable
private fun ThemeCell(t: ThemeSpec, equipped: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    val borderColor = if (equipped) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    Column(
        Modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(if (equipped) 3.dp else 1.5.dp, borderColor, shape)
            .selectable(selected = equipped, role = Role.RadioButton, onClick = onClick)
            .padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box {
            ThemePreview(t, Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(12.dp)))
            if (equipped) {
                Icon(
                    Icons.Default.Check, null, tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.align(Alignment.TopStart).padding(4.dp).size(20.dp)
                        .clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.primary).padding(2.dp),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            t.name, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold,
            fontFamily = t.titleFont, maxLines = 1, overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        val description = if (t.id == "auto" && Build.VERSION.SDK_INT < 31) "Le thème de base" else t.description
        if (description.isNotEmpty()) {
            Text(
                description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                minLines = 3, maxLines = 3, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            )
        }
    }
}
