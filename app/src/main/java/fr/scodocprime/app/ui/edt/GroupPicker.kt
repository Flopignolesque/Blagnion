package fr.scodocprime.app.ui.edt

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.scodocprime.app.edt.Department
import fr.scodocprime.app.edt.FlopClient
import fr.scodocprime.app.edt.FlopError
import fr.scodocprime.app.edt.GroupIndex
import fr.scodocprime.app.edt.GroupKey

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GroupPicker(client: FlopClient, initialDept: String?, gone: Boolean = false, onPick: (String, GroupKey) -> Unit, onCancel: (() -> Unit)?) {
    var depts by remember { mutableStateOf<List<Department>?>(null) }
    var dept by rememberSaveable { mutableStateOf(initialDept) }
    var index by remember { mutableStateOf<GroupIndex?>(null) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var promo by rememberSaveable { mutableStateOf<String?>(null) }
    var path by rememberSaveable { mutableStateOf(listOf<GroupKey>()) }
    val muted = edtMuted()

    LaunchedEffect(Unit) { depts = client.departments() }
    LaunchedEffect(dept, attempt) {
        index = null
        failed = false
        val d = dept ?: return@LaunchedEffect
        try { index = client.groupIndex(d) } catch (e: FlopError) { failed = true }
    }

    val back: () -> Unit = {
        when {
            path.isNotEmpty() -> path = path.dropLast(1)
            promo != null -> promo = null
            dept != null -> dept = null
            else -> onCancel?.invoke()
        }
    }

    BackHandler(enabled = dept != null) { back() }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Ton emploi du temps", fontWeight = FontWeight.Bold, fontSize = 22.sp)
        Text(if (gone) "Ton groupe n'existe plus dans l'emploi du temps. Choisis le nouveau." else "Choisis ton groupe une seule fois, l'appli s'en souvient.", color = muted)

        @Composable
        fun level(t: String) = Text(t, color = muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))

        val d = dept
        if (d == null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onCancel != null) IconButton(onClick = onCancel) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour") }
                level("Ton département")
            }
            val list = depts
            if (list == null) Skeletons()
            else for (dep in list) {
                OutlinedButton(onClick = { dept = dep.code; promo = null; path = emptyList() }, modifier = Modifier.fillMaxWidth()) {
                    Text(dep.name, modifier = Modifier.weight(1f))
                    Text(dep.code, color = muted, fontSize = 12.sp)
                }
            }
            return@Column
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour") }
            Text(depts?.firstOrNull { it.code == d }?.name ?: d, fontWeight = FontWeight.Bold)
        }

        if (failed) {
            Text("Impossible de charger les groupes", fontWeight = FontWeight.Bold)
            Button(onClick = { attempt++ }) { Text("Réessayer") }
            return@Column
        }
        val idx = index
        if (idx == null) {
            Skeletons()
            return@Column
        }

        val p = promo
        if (p == null) {
            level("Ton année")
            for (pr in idx.promos) {
                OutlinedButton(onClick = { promo = pr.promo; path = emptyList() }, modifier = Modifier.fillMaxWidth()) { Text(pr.label) }
            }
            return@Column
        }

        val root = idx.promos.firstOrNull { it.promo == p } ?: run { promo = null; return@Column }
        level(root.label)
        var cur = idx.nodes[root.root]
        var depth = 0
        while (cur != null && cur.children.isNotEmpty()) {
            val parent = cur
            val dpt = depth
            level(if (dpt == 0) "Ton groupe" else "Dans ${parent.name}")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (k in parent.children) {
                    val node = idx.nodes.getValue(k)
                    FilterChip(
                        selected = path.getOrNull(dpt) == k,
                        onClick = {
                            if (node.children.isEmpty()) onPick(d, k) else path = path.take(dpt) + k
                        },
                        label = { Text(node.name) },
                    )
                }
            }
            val next = path.getOrNull(depth) ?: break
            cur = idx.nodes[next]
            depth++
        }
        val selected = path.lastOrNull()?.let { idx.nodes[it] }
        if (selected != null) {
            OutlinedButton(onClick = { onPick(d, selected.key) }) { Text("Tout le groupe ${selected.name}") }
        } else {
            OutlinedButton(onClick = { onPick(d, root.root) }) { Text("Toute la promo ${root.label}") }
        }
    }
}
