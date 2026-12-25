package fr.scodocprime.app.ui.edt

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.scodocprime.app.edt.Department
import fr.scodocprime.app.edt.FlopClient
import fr.scodocprime.app.edt.FlopError
import fr.scodocprime.app.edt.Target
import fr.scodocprime.app.edt.foldSearch
import fr.scodocprime.app.edt.naturalOrder
import java.text.Collator
import java.util.Locale

private enum class Kind(val label: String, val placeholder: String) {
    Tutor("Profs", "Nom ou initiales du prof"),
    Module("Matières", "Code ou nom de la matière"),
    Room("Salles", "Nom de la salle"),
}

private data class Item(val target: Target, val title: String, val sub: String, val haystack: String)

private suspend fun loadItems(client: FlopClient, dept: String, kind: Kind): List<Item> {
    val fr = Collator.getInstance(Locale.FRENCH)
    return when (kind) {
        Kind.Tutor -> client.tutors(dept).map { t ->
            val name = "${t.lastName} ${t.firstName}".trim()
            Item(Target.Tutor(t.username), name.ifEmpty { t.username }, t.username, foldSearch("$name ${t.username}"))
        }.sortedWith { a, b -> fr.compare(a.title, b.title) }
        Kind.Room -> client.rooms(dept).names.map { Item(Target.Room(it), it, "", foldSearch(it)) }
        Kind.Module -> client.modules(dept).distinctBy { it.abbrev }.map { m ->
            Item(Target.Module(m.abbrev), "${m.abbrev} · ${m.name}", m.promo, foldSearch("${m.abbrev} ${m.name}"))
        }.sortedWith { a, b -> naturalOrder.compare(a.title, b.title) }
    }
}

@OptIn(ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun EdtSearch(client: FlopClient, initialDept: String?, onPick: (String, Target) -> Unit) {
    var depts by remember { mutableStateOf<List<Department>>(emptyList()) }
    var dept by rememberSaveable { mutableStateOf(initialDept ?: "RT") }
    var kind by rememberSaveable { mutableStateOf(Kind.Tutor) }
    var q by rememberSaveable { mutableStateOf("") }
    var attempt by remember { mutableIntStateOf(0) }
    var items by remember { mutableStateOf<List<Item>?>(null) }
    var failed by remember { mutableStateOf(false) }
    val muted = edtMuted()

    LaunchedEffect(Unit) { depts = client.departments() }
    LaunchedEffect(dept, kind, attempt) {
        items = null
        failed = false
        try { items = loadItems(client, dept, kind) } catch (e: FlopError) { failed = true }
    }
    val results = remember(items, q) {
        val words = foldSearch(q).split(Regex("\\s+")).filter { it.isNotEmpty() }
        items?.filter { i -> words.all { it in i.haystack } } ?: emptyList()
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 32.dp)) {
        item {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Un prof, une matière ou une salle\u00A0: vois sa semaine ou ses prochains cours.", color = muted)
                if (depts.size > 1) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (d in depts) FilterChip(selected = d.code == dept, onClick = { dept = d.code }, label = { Text(d.code) })
                    }
                }
                SecondaryTabRow(selectedTabIndex = kind.ordinal, containerColor = Color.Transparent) {
                    for (k in Kind.entries) Tab(selected = k == kind, onClick = { kind = k }, text = { Text(k.label) })
                }
                OutlinedTextField(
                    value = q, onValueChange = { q = it }, singleLine = true,
                    placeholder = { Text(kind.placeholder, maxLines = 1, overflow = TextOverflow.Ellipsis) }, modifier = Modifier.fillMaxWidth(),
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    trailingIcon = { if (q.isNotEmpty()) IconButton(onClick = { q = "" }) { Icon(Icons.Default.Clear, "Effacer") } },
                )
                if (failed) {
                    Text("Impossible de charger la liste. Vérifie ta connexion, puis réessaie.")
                    Button(onClick = { attempt++ }) { Text("Réessayer") }
                }
                if (items == null && !failed) Skeletons()
                if (items != null && results.isEmpty()) Text(if (q.isBlank()) "Rien à afficher pour ce département." else "Aucun résultat pour «\u00A0$q\u00A0».")
            }
        }
        items(results, key = { it.target.toString() }) { r ->
            Row(
                Modifier.fillMaxWidth().clickable { onPick(dept, r.target) }.padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(r.title, modifier = Modifier.weight(1f))
                if (r.sub.isNotEmpty()) Text(r.sub, color = muted, fontSize = 13.sp)
            }
            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
        }
    }
}
