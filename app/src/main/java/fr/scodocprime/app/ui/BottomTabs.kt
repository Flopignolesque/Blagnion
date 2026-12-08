package fr.scodocprime.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Onglets rangés dans « Plus » : quand l'un d'eux est ouvert, c'est « Plus » qui est allumé. */
private val IN_MORE = setOf(Tab.More, Tab.Absences, Tab.Iris, Tab.News)

/** Barre du bas classique : 5 onglets fixes, le reste dans « Plus ». */
@Composable
fun BottomTabs(vm: MainViewModel) {
    val v = LocalAppTheme.current.vocab
    val items = listOf(
        Triple(Tab.Home, v.tabs[0], Icons.Default.Home),
        Triple(Tab.Notes, v.tabs[1], Icons.AutoMirrored.Filled.List),
        Triple(Tab.Edt, v.edtTab, Icons.Default.DateRange),
        Triple(Tab.Mail, "Mails", Icons.Default.Email),
        Triple(Tab.More, "Plus", Icons.Default.Menu),
    )
    NavigationBar {
        items.forEach { (tab, label, icon) ->
            NavigationBarItem(
                selected = if (tab == Tab.More) vm.tab in IN_MORE else vm.tab == tab,
                onClick = { vm.tab = tab },
                icon = { Icon(icon, null) },
                label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            )
        }
    }
}

/** Page « Plus » : les écrans moins utilisés. */
@Composable
fun MoreTab(vm: MainViewModel) {
    val v = LocalAppTheme.current.vocab
    @Composable
    fun Entry(label: String, icon: ImageVector, badge: Int = 0, onClick: () -> Unit) {
        AppCard(Modifier.fillMaxWidth()) {
            ListItem(
                headlineContent = { Text(label) },
                leadingContent = {
                    BadgedBox(badge = { if (badge > 0) Badge { Text(if (badge > 99) "99+" else "$badge") } }) { Icon(icon, null) }
                },
                trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) },
                modifier = Modifier.clickable(onClick = onClick),
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            )
        }
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { Entry(v.tabs[3], Icons.Default.Warning) { vm.tab = Tab.Absences } }
        item { Entry("Iris", Icons.Default.Create) { vm.tab = Tab.Iris } }
        item { Entry(v.tabs[2], Icons.Default.Notifications, vm.unreadCount) { vm.openNews() } }
        item { Entry("Paramètres", Icons.Default.Settings) { vm.open(Route.Settings) } }
    }
}
