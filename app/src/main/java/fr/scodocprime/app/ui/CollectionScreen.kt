package fr.scodocprime.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.scodocprime.app.BuildConfig
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.random.Random

// =====================================================================
// Collection (Paramètres > Apparence > Collection de thèmes)
// =====================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollectionScreen(vm: MainViewModel) {
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var exchangeFor by remember { mutableStateOf<ThemeSpec?>(null) }

    fun say(msg: String) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(msg)
        }
    }

    fun onCell(t: ThemeSpec) {
        val rar = t.rarity
        when {
            vm.isOwned(t.id) -> {
                vm.equipTheme(t.id)
                say("${t.emoji} ${t.name} équipé")
            }
            rar == Rarity.RARE && vm.shards >= Gacha.SHARDS_FOR_RARE -> exchangeFor = t
            rar != null -> say(
                "Pas encore obtenu · ${rar.pct} par tirage" +
                    if (rar == Rarity.RARE) " (ou ${Gacha.SHARDS_FOR_RARE} éclats)" else "",
            )
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Collection de thèmes") },
                navigationIcon = { IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour") } },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "stats", span = { GridItemSpan(maxLineSpan) }) { StatsCard(vm) }

            item(key = "h_base", span = { GridItemSpan(maxLineSpan) }) { SectionTitle("De base") }
            items(Themes.baseThemes, key = { it.id }) { t ->
                ThemeCell(t, 1, vm.activeTheme == t.id) { onCell(t) }
            }
            Rarity.entries.forEach { rar ->
                val list = Themes.gacha.filter { it.rarity == rar }
                item(key = "h_$rar", span = { GridItemSpan(maxLineSpan) }) {
                    Row(Modifier.padding(top = 12.dp, start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(rar.label, color = rar.color, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black)
                        Text(
                            "  ·  ${rar.pct} par tirage" + if (rar == Rarity.RARE) "  ·  ou ${Gacha.SHARDS_FOR_RARE} éclats" else "",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(list, key = { it.id }) { t ->
                    ThemeCell(t, vm.owned[t.id] ?: 0, vm.activeTheme == t.id) { onCell(t) }
                }
            }
            item(key = "footer", span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    "Un thème en double donne des éclats (Commun +1, Rare +3, Épique +5, Légendaire +10). " +
                        "${Gacha.SHARDS_FOR_RARE} éclats = un thème Rare au choix : touche-le dans la grille.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }

    exchangeFor?.let { t ->
        AlertDialog(
            onDismissRequest = { exchangeFor = null },
            title = { Text("Échanger ${Gacha.SHARDS_FOR_RARE} éclats ?") },
            text = { Text("Tu obtiens « ${t.name} » ${t.emoji} tout de suite.") },
            confirmButton = {
                TextButton(onClick = { exchangeFor = null; vm.exchangeShards(t.id) }) { Text("Échanger") }
            },
            dismissButton = { TextButton(onClick = { exchangeFor = null }) { Text("Annuler") } },
        )
    }
}

@Composable
private fun StatsCard(vm: MainViewModel) {
    val total = Themes.gacha.size
    val got = Themes.gacha.count { (vm.owned[it.id] ?: 0) > 0 }
    AppCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp)) {
            if (BuildConfig.GACHA_TEST) {
                Text("VERSION TEST · chances boostées", color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
            }
            Row(verticalAlignment = Alignment.Bottom) {
                Text("$got", fontSize = 40.sp, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary)
                Text(" / $total thèmes", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 6.dp))
            }
            LinearProgressIndicator(
                progress = { got.toFloat() / total },
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
            )
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                MiniStat("Tirages", "${vm.totalRolls}", Modifier.weight(1f))
                MiniStat("Éclats", "${vm.shards} / ${Gacha.SHARDS_FOR_RARE}", Modifier.weight(1f))
                MiniStat("Rare garanti", "dans ${(Gacha.pityLimit - vm.pity).coerceAtLeast(0)}", Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))
            val chance = String.format(Locale.FRANCE, "%.2f", Gacha.hitChance * 100).trimEnd('0').trimEnd(',')
            Text(
                "Chaque appui sur ta moyenne générale (Accueil) = un tirage. $chance % de chances de gagner un thème à chaque fois.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Button(onClick = { vm.goHome() }, modifier = Modifier.fillMaxWidth()) { Text("🎰 Aller tirer") }
        }
    }
}

@Composable
private fun MiniStat(label: String, value: String, modifier: Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1,
            overflow = TextOverflow.Ellipsis)
    }
}

/** Aperçu d'un thème : dégradé de ses couleurs + son emoji. */
@Composable
fun ThemePreview(t: ThemeSpec, owned: Boolean, modifier: Modifier = Modifier, emojiSize: Int = 34) {
    Box(
        modifier.background(
            if (owned) Brush.linearGradient(t.preview.takeIf { it.size >= 2 } ?: (t.preview + t.preview))
            else Brush.linearGradient(listOf(Color(0xFF3A3A3A), Color(0xFF1E1E1E))),
        ),
        contentAlignment = Alignment.Center,
    ) {
        Text(if (owned) t.emoji else "?", fontSize = emojiSize.sp, color = Color.White, fontWeight = FontWeight.Black)
    }
}

@Composable
private fun ThemeCell(t: ThemeSpec, count: Int, equipped: Boolean, onClick: () -> Unit) {
    val owned = t.rarity == null || count > 0
    val shape = RoundedCornerShape(16.dp)
    val borderColor = when {
        equipped -> MaterialTheme.colorScheme.primary
        t.rarity != null -> t.rarity.color.copy(alpha = if (owned) 1f else 0.45f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    Column(
        Modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(if (equipped) 3.dp else 1.5.dp, borderColor, shape)
            .clickable(onClick = onClick)
            .padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box {
            ThemePreview(t, owned, Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(12.dp)))
            if (count > 1) {
                Text(
                    "×$count", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.TopEnd).padding(4.dp)
                        .clip(RoundedCornerShape(50)).background(Color(0x99000000)).padding(horizontal = 6.dp, vertical = 1.dp),
                )
            }
            if (equipped) {
                Icon(
                    Icons.Default.Check, "Équipé", tint = Color.White,
                    modifier = Modifier.align(Alignment.TopStart).padding(4.dp).size(20.dp)
                        .clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.primary).padding(2.dp),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            if (owned) t.name else "???", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold,
            fontFamily = if (owned) t.titleFont else null, maxLines = 2, overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center, minLines = 2,
        )
        Text(
            t.rarity?.label ?: "De base", style = MaterialTheme.typography.labelSmall,
            color = t.rarity?.color ?: MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
        )
    }
}

// =====================================================================
// Révélation d'un tirage gagnant
// =====================================================================

@Composable
fun RevealOverlay(r: Gacha.Result, vm: MainViewModel) {
    val t = r.theme ?: return
    val color = t.rarity?.color ?: MaterialTheme.colorScheme.primary
    val flip = remember(r) { Animatable(180f) }
    LaunchedEffect(r) { flip.animateTo(0f, tween(1100, easing = FastOutSlowInEasing)) }
    BackHandler { vm.dismissReveal(false) }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xEB000000))
            .clickable(interactionSource = null, indication = null) {},
        contentAlignment = Alignment.Center,
    ) {
        if (t.rarity == Rarity.EPIQUE || t.rarity == Rarity.LEGENDAIRE) Confetti(Modifier.fillMaxSize(), color)
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
            Text(
                if (r.fromPity) "GARANTIE ATTEINTE !" else if (r.rollNumber > 0) "TIRAGE N°${r.rollNumber}" else "ÉCHANGE",
                color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelLarge,
            )
            Spacer(Modifier.height(16.dp))
            val shape = RoundedCornerShape(24.dp)
            Box(
                Modifier
                    .size(width = 200.dp, height = 260.dp)
                    .graphicsLayer {
                        rotationY = flip.value
                        cameraDistance = 14 * density
                    },
            ) {
                if (flip.value > 90f) {
                    // Dos de la carte
                    Box(
                        Modifier.fillMaxSize().graphicsLayer { scaleX = -1f }.clip(shape)
                            .background(Brush.linearGradient(listOf(color, Color.Black)))
                            .border(3.dp, color, shape),
                        contentAlignment = Alignment.Center,
                    ) { Text("?", fontSize = 96.sp, color = Color.White, fontWeight = FontWeight.Black) }
                } else {
                    ThemePreview(t, true, Modifier.fillMaxSize().clip(shape).border(4.dp, color, shape), emojiSize = 90)
                }
            }
            Spacer(Modifier.height(20.dp))
            if (flip.value < 20f) {
                Text(t.rarity?.label?.uppercase() ?: "", color = color, fontSize = 22.sp, fontWeight = FontWeight.Black)
                Text(
                    t.name, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Black,
                    fontFamily = t.titleFont, textAlign = TextAlign.Center,
                )
                if (t.description.isNotEmpty()) {
                    Text(t.description, color = Color.White.copy(alpha = 0.75f), textAlign = TextAlign.Center)
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    if (r.isNew) "✨ NOUVEAU THÈME ✨" else "Doublon · +${r.shardsGained} éclats",
                    color = if (r.isNew) color else Color.White, fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (vm.activeTheme != t.id) {
                        Button(
                            onClick = { vm.dismissReveal(true) },
                            colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Color.Black),
                        ) { Text("Équiper") }
                    }
                    TextButton(onClick = { vm.dismissReveal(false) }) { Text("Continuer", color = Color.White) }
                }
            }
        }
    }
}

/** Pluie de confettis (Épique / Légendaire). */
@Composable
private fun Confetti(modifier: Modifier, main: Color) {
    val t = rememberInfiniteTransition(label = "confetti")
    val p by t.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(3500, easing = LinearEasing)), label = "p",
    )
    val palette = listOf(main, Color(0xFFFFFFFF), Color(0xFFFF4FA3), Color(0xFF00E5FF), Color(0xFFFFE14D))
    val pieces = remember { List(70) { listOf(Random.nextFloat(), Random.nextFloat(), 0.5f + Random.nextFloat(), Random.nextFloat()) } }
    Canvas(modifier) {
        pieces.forEachIndexed { i, (x0, y0, speed, rot) ->
            val y = ((y0 + p * speed) % 1f) * (size.height + 40f) - 20f
            val x = x0 * size.width + kotlin.math.sin((p * 6 + rot * 10) * 3.14f) * 20f
            val w = 10f + rot * 8f
            drawRect(palette[i % palette.size], Offset(x, y), Size(w, w * 0.45f + 4f))
        }
    }
}
