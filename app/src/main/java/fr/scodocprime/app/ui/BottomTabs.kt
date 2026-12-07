package fr.scodocprime.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private data class TabItem(val tab: Tab, val label: String, val icon: ImageVector)

/**
 * Barre du bas : 6 onglets en 2 rangées de 3. Au repos, seule la rangée de l'onglet actif est visible ;
 * on tire la barre vers le haut (ou on touche la poignée) pour déplier l'autre rangée.
 */
@Composable
fun BottomTabs(vm: MainViewModel) {
    val v = LocalAppTheme.current.vocab
    val row1 = listOf(
        TabItem(Tab.Home, v.tabs[0], Icons.Default.Home),
        TabItem(Tab.Notes, v.tabs[1], Icons.AutoMirrored.Filled.List),
        TabItem(Tab.Absences, v.tabs[3], Icons.Default.Warning),
    )
    val row2 = listOf(
        TabItem(Tab.Edt, v.edtTab, Icons.Default.DateRange),
        TabItem(Tab.Mail, "Mails", Icons.Default.Email),
        TabItem(Tab.Iris, "Iris", Icons.Default.Create),
    )
    val activeRow = if (row2.any { it.tab == vm.tab }) row2 else row1
    val otherRow = if (activeRow === row2) row1 else row2
    var expanded by remember { mutableStateOf(false) }
    var drag by remember { mutableFloatStateOf(0f) }
    val threshold = with(LocalDensity.current) { 24.dp.toPx() }
    BackHandler(enabled = expanded) { expanded = false }

    @Composable
    fun TabRow(items: List<TabItem>) {
        Row(Modifier.fillMaxWidth().height(64.dp)) {
            items.forEach { t ->
                NavigationBarItem(
                    selected = vm.tab == t.tab,
                    onClick = { vm.tab = t.tab; expanded = false },
                    icon = { Icon(t.icon, null) },
                    label = { Text(t.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                )
            }
        }
    }

    Surface(color = NavigationBarDefaults.containerColor, tonalElevation = NavigationBarDefaults.Elevation) {
        Column(
            Modifier.navigationBarsPadding().draggable(
                orientation = Orientation.Vertical,
                state = rememberDraggableState { d -> drag += d },
                onDragStarted = { drag = 0f },
                onDragStopped = {
                    if (drag < -threshold) expanded = true else if (drag > threshold) expanded = false
                    drag = 0f
                },
            ),
        ) {
            Box(
                Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(top = 6.dp, bottom = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(width = 32.dp, height = 4.dp).background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f), RoundedCornerShape(2.dp)))
            }
            AnimatedVisibility(visible = expanded, enter = expandVertically(), exit = shrinkVertically()) {
                TabRow(otherRow)
            }
            TabRow(activeRow)
        }
    }
}
