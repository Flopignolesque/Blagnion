package fr.scodocprime.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** Thèmes exclusifs à la boutique (jamais dans le gacha). */
object Shop {
    /** Mis à jour par MainViewModel selon l'option cachée 18+. */
    var showNsfw = false

    fun visible(): List<ThemeSpec> = Themes.shop.filter { !it.nsfw || showNsfw }
    fun visibleIds(): List<String> = visible().map { it.id }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShopScreen(vm: MainViewModel, ovm: OnlineViewModel) {
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(ovm.toast) { ovm.toast?.let { snackbar.showSnackbar(it); ovm.toast = null } }
    LaunchedEffect(Unit) { if (ovm.registered) ovm.refreshMe() }
    var confirm by remember { mutableStateOf<ThemeSpec?>(null) }
    val owned = ovm.me?.shop ?: vm.shopOwned

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Boutique") },
                navigationIcon = { IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour") } },
                actions = { if (ovm.registered) Text(coins(ovm.balance), fontWeight = FontWeight.Black, modifier = Modifier.padding(end = 16.dp)) },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                InfoCard(
                    if (!ovm.enabled) "La boutique ouvrira quand le serveur sera configuré."
                    else if (!ovm.registered) "Inscris-toi dans l'onglet Paris 🎲 pour gagner des Scoins (+10 🪙 par jour) et acheter ces thèmes."
                    else "Thèmes exclusifs, introuvables au gacha. Épique 150 🪙 · Légendaire 400 🪙.",
                )
            }
            val list = Shop.visible()
            val normal = list.filter { !it.nsfw }
            val adult = list.filter { it.nsfw }
            items(normal, key = { it.id }) { t -> ShopCell(t, t.id in owned, vm, ovm) { confirm = t } }
            if (adult.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) { SectionTitle("18+") }
                items(adult, key = { it.id }) { t -> ShopCell(t, t.id in owned, vm, ovm) { confirm = t } }
            }
        }
    }

    confirm?.let { t ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("Acheter « ${t.name} » ?") },
            text = { Text("${t.description}\n\nPrix : ${coins(t.shopPrice ?: 0)} · ton solde : ${coins(ovm.balance)}") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirm = null
                        ovm.buy(t.id, t.name) { vm.refreshShopOwned() }
                    },
                    enabled = ovm.balance >= (t.shopPrice ?: 0),
                ) { Text("Acheter") }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Annuler") } },
        )
    }
}

@Composable
private fun ShopCell(t: ThemeSpec, owned: Boolean, vm: MainViewModel, ovm: OnlineViewModel, onBuy: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var imgCount by remember(t.id) { mutableIntStateOf(UserImages.list(ctx, t.id).size) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(UserImages.MAX)) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            val n = UserImages.import(ctx, t.id, uris)
            imgCount = UserImages.list(ctx, t.id).size
            ovm.toast = "$n image(s) ajoutée(s) (stockées uniquement sur ton téléphone)"
        }
    }
    val equipped = vm.activeTheme == t.id
    val color = t.rarity?.color ?: MaterialTheme.colorScheme.primary
    AppCard(Modifier.fillMaxWidth(), border = BorderStroke(if (equipped) 3.dp else 1.5.dp, if (equipped) MaterialTheme.colorScheme.primary else color)) {
        Column(Modifier.padding(10.dp)) {
            ThemePreview(t, true, Modifier.fillMaxWidth().aspectRatio(1.4f).clip(RoundedCornerShape(12.dp)), emojiSize = 40)
            Spacer(Modifier.height(8.dp))
            Text(t.name, fontWeight = FontWeight.Black, fontFamily = t.titleFont, maxLines = 1)
            Text(t.rarity?.label ?: "", color = color, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            Text(t.description, style = MaterialTheme.typography.bodySmall, maxLines = 3, minLines = 3,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            when {
                !owned -> Button(onClick = onBuy, enabled = ovm.registered && ovm.balance >= (t.shopPrice ?: 0), modifier = Modifier.fillMaxWidth()) {
                    Text(coins(t.shopPrice ?: 0))
                }
                equipped -> OutlinedButton(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth()) { Text("Équipé") }
                else -> Button(onClick = { vm.equipTheme(t.id) }, modifier = Modifier.fillMaxWidth()) { Text("Équiper") }
            }
            if (owned && t.userImages) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                        Text("Images ($imgCount/${UserImages.MAX})", textAlign = TextAlign.Center)
                    }
                    if (imgCount > 0) TextButton(onClick = { UserImages.clear(ctx, t.id); imgCount = 0 }) { Text("Vider") }
                }
            }
        }
    }
}
