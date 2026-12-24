package fr.scodocprime.app.ui.edt

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import fr.scodocprime.app.data.Prefs
import fr.scodocprime.app.edt.FLOP_BASE
import fr.scodocprime.app.edt.FLOP_LANG
import fr.scodocprime.app.edt.FlopError
import fr.scodocprime.app.edt.Target
import fr.scodocprime.app.edt.targetTitle
import fr.scodocprime.app.ui.CutleryIcon
import kotlinx.coroutines.delay

@Composable
private fun clear() = ListItemDefaults.colors(containerColor = Color.Transparent)

@Composable
fun EdtSettingsCard(onPickGroup: () -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { Prefs(ctx) }
    val client = remember { EdtViewModel.sharedClient(ctx) }
    var compact by remember { mutableStateOf(prefs.edtCompactWeek) }
    var showMenu by remember { mutableStateOf(prefs.edtShowMenu) }
    val dept = remember { prefs.edtDept }
    val group = remember { prefs.edtGroup }
    var groupLabel by remember { mutableStateOf<String?>(null) }
    var ics by remember { mutableStateOf<String?>(null) }
    var icsLoaded by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val uri = LocalUriHandler.current

    LaunchedEffect(dept, group) {
        val d = dept ?: return@LaunchedEffect
        val g = group ?: return@LaunchedEffect
        groupLabel = targetTitle(Target.Group(g), try { client.groupIndex(d) } catch (e: FlopError) { null }, emptyMap(), emptyList())
        ics = try { client.icsLinks(d).groups[g.substringAfter('|')] } catch (e: FlopError) { null }
        icsLoaded = true
    }
    LaunchedEffect(copied) {
        if (copied) {
            delay(2000)
            copied = false
        }
    }

    Column(Modifier.padding(vertical = 8.dp)) {
        ListItem(
            headlineContent = { Text("Semaine entière") },
            supportingContent = { Text("Les 5 jours côte à côte au lieu d'un jour à la fois") },
            leadingContent = { Icon(Icons.Default.DateRange, null) },
            trailingContent = { Switch(checked = compact, onCheckedChange = { compact = it; prefs.edtCompactWeek = it }) },
            modifier = Modifier.clickable { compact = !compact; prefs.edtCompactWeek = compact },
            colors = clear(),
        )
        ListItem(
            headlineContent = { Text("Menu du Resto U'") },
            supportingContent = { Text("Celui de Blagnac, sous les cours du jour") },
            leadingContent = { Icon(CutleryIcon, null) },
            trailingContent = { Switch(checked = showMenu, onCheckedChange = { showMenu = it; prefs.edtShowMenu = it }) },
            modifier = Modifier.clickable { showMenu = !showMenu; prefs.edtShowMenu = showMenu },
            colors = clear(),
        )
        val d = dept
        val g = group
        if (d != null && g != null) {
            ListItem(
                headlineContent = { Text("Mon groupe") },
                supportingContent = { Text("$d · ${groupLabel ?: g.replace("|", " · ")}") },
                leadingContent = { Icon(Icons.Default.Person, null) },
                trailingContent = { TextButton(onClick = onPickGroup) { Text("Changer") } },
                modifier = Modifier.clickable(onClick = onPickGroup),
                colors = clear(),
            )
            ListItem(
                headlineContent = { Text(if (copied) "Lien copié" else "Tes cours dans ton agenda") },
                supportingContent = {
                    Text(
                        when {
                            ics != null -> "Appuie pour copier le lien, à coller dans Google Agenda sur ordinateur (Autres agendas, puis À partir de l'URL)"
                            icsLoaded -> "Lien indisponible pour ce groupe"
                            else -> "Chargement…"
                        },
                    )
                },
                leadingContent = { Icon(Icons.Default.Share, null) },
                modifier = Modifier.clickable(enabled = ics != null) { ics?.let { clipboard.setText(AnnotatedString(it)); copied = true } },
                colors = clear(),
            )
        } else {
            ListItem(
                headlineContent = { Text("Mon groupe") },
                supportingContent = { Text("Pas encore choisi") },
                leadingContent = { Icon(Icons.Default.Person, null) },
                trailingContent = { TextButton(onClick = onPickGroup) { Text("Choisir") } },
                modifier = Modifier.clickable(onClick = onPickGroup),
                colors = clear(),
            )
        }
        ListItem(
            headlineContent = { Text("Source des horaires") },
            supportingContent = { Text("flopEDT, flopedt.iut-blagnac.fr") },
            leadingContent = { Icon(Icons.Default.Info, null) },
            modifier = Modifier.clickable { uri.openUri(if (d != null) "$FLOP_BASE/$FLOP_LANG/edt/$d/" else FLOP_BASE) },
            colors = clear(),
        )
    }
}
