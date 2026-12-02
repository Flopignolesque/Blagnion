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
            rar == Rarity.SECRET -> say("Un secret… personne ne sait vraiment comment l'obtenir 👀")
            rar != null -> say("Pas encore obtenu · ${rar.pct} par tirage")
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
                ThemeCell(t, true, vm.activeTheme == t.id) { onCell(t) }
            }
            Rarity.entries.forEach { rar ->
                val list = Themes.gacha.filter { it.rarity == rar }
                item(key = "h_$rar", span = { GridItemSpan(maxLineSpan) }) {
                    Row(Modifier.padding(top = 12.dp, start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(rar.label, color = rar.color, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black)
                        Text(
                            if (rar == Rarity.SECRET) "  ·  ???" else "  ·  ${rar.pct} par tirage",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(list, key = { it.id }) { t ->
                    ThemeCell(t, (vm.owned[t.id] ?: 0) > 0, vm.activeTheme == t.id) { onCell(t) }
                }
            }
        }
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
                MiniStat("Rare garanti", if (Gacha.rareLeft(vm.owned)) "dans ${(Gacha.pityLimit - vm.pity).coerceAtLeast(0)}" else "tous ✓", Modifier.weight(1f))
                MiniStat("Légendaire", if (Gacha.legLeft(vm.owned)) "dans ${(Gacha.legLimit - vm.pityLeg).coerceAtLeast(0)}" else "tous ✓", Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))
            val chance = String.format(Locale.FRANCE, "%.2f", Gacha.hitChance(vm.owned) * 100).trimEnd('0').trimEnd(',')
            Text(
                if (Gacha.isComplete(vm.owned)) "Collection complète 🎉 Tu as tous les thèmes."
                else "Chaque appui sur ta moyenne générale (Accueil) = un tirage. $chance % de chances de gagner un nouveau thème à chaque fois " +
                    "(un thème déjà obtenu ne retombe jamais).",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { vm.goHome() }, modifier = Modifier.weight(1f)) { Text("🎰 Aller tirer") }
                androidx.compose.material3.OutlinedButton(onClick = { vm.open(Route.Shop) }, modifier = Modifier.weight(1f)) { Text("🛍️ Boutique") }
            }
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
private fun ThemeCell(t: ThemeSpec, owned: Boolean, equipped: Boolean, onClick: () -> Unit) {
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
            if (t.rarity == Rarity.SECRET && !owned) "Secret" else t.rarity?.label ?: "De base", style = MaterialTheme.typography.labelSmall,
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
    val rar = t.rarity
    val color = rar?.color ?: MaterialTheme.colorScheme.primary
    val legendary = rar == Rarity.LEGENDAIRE
    val secret = rar == Rarity.SECRET
    // Chronologie (ms) : intro, montée de la carte, retournement, titre.
    val dur = when {
        secret -> 4300f
        legendary -> 3400f
        rar == Rarity.EPIQUE -> 1500f
        else -> 1100f
    }
    val flipStart = when {
        secret -> 1500f
        legendary -> 1500f
        else -> 0f
    }
    val flipEnd = flipStart + if (legendary || secret) 900f else 1100f
    val tl = remember(r) { Animatable(0f) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(r) { tl.animateTo(dur, tween(dur.toInt(), easing = LinearEasing)) }
    BackHandler { vm.dismissReveal(false) }
    val now = tl.value
    fun seg(a: Float, b: Float) = ((now - a) / (b - a)).coerceIn(0f, 1f)
    val flip = 180f * (1f - FastOutSlowInEasing.transform(seg(flipStart, flipEnd)))
    val shown = now >= flipEnd
    val rainbow = Color.hsv((now / 6f) % 360f, 0.8f, 1f)
    val accent = if (secret) rainbow else color

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xF2000000))
            .clickable(interactionSource = null, indication = null) {},
        contentAlignment = Alignment.Center,
    ) {
        // Rayons tournants derrière la carte (Légendaire : or, Secret : arc-en-ciel)
        if (legendary || secret) {
            val raysAlpha = seg(if (secret) 1500f else 400f, if (secret) 2000f else 1200f)
            Canvas(Modifier.fillMaxSize()) {
                val c = Offset(size.width / 2, size.height * 0.42f)
                val rr = size.maxDimension
                val n = 16
                for (i in 0 until n) {
                    val a = (i * 2 * Math.PI / n).toFloat() + now / 1400f
                    val path = androidx.compose.ui.graphics.Path().apply {
                        moveTo(c.x, c.y)
                        lineTo(c.x + kotlin.math.cos(a) * rr, c.y + kotlin.math.sin(a) * rr)
                        lineTo(c.x + kotlin.math.cos(a + 0.13f) * rr, c.y + kotlin.math.sin(a + 0.13f) * rr)
                        close()
                    }
                    val rc = if (secret) Color.hsv((i * 22.5f + now / 8f) % 360f, 0.8f, 1f) else color
                    drawPath(path, Brush.radialGradient(listOf(rc.copy(alpha = 0.55f * raysAlpha), Color.Transparent), center = c, radius = rr * 0.6f))
                }
            }
        }
        if (rar == Rarity.EPIQUE || (legendary && shown) || (secret && shown)) Confetti(Modifier.fillMaxSize(), accent)
        // Explosion de pièces (Légendaire)
        if (legendary && now > flipEnd) {
            val k = seg(flipEnd, flipEnd + 900f)
            Canvas(Modifier.fillMaxSize()) {
                val c = Offset(size.width / 2, size.height * 0.42f)
                for (i in 0 until 26) {
                    val a = i * 0.2417f * 2 * Math.PI.toFloat()
                    val d = 80f + k * (260f + (i % 5) * 40f)
                    drawCircle(Color(0xFFFFC94A).copy(alpha = 1f - k), 9f, Offset(c.x + kotlin.math.cos(a) * d, c.y + kotlin.math.sin(a) * d + k * k * 120f))
                }
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
            val intro = when {
                secret && now < 1200f -> "▓▒░ S̷I̸G̵N̶A̷L̸ ̴I̵N̷C̵O̷N̸N̶U̴ ░▒▓"
                legendary && now < flipStart -> "Quelque chose de rare arrive…"
                r.fromPity -> "GARANTIE ATTEINTE !"
                else -> "TIRAGE N°${r.rollNumber}"
            }
            Text(intro, color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(16.dp))
            val shape = RoundedCornerShape(24.dp)
            // Montée de la carte + tremblement pendant l'intro
            val rise = if (legendary || secret) (1f - FastOutSlowInEasing.transform(seg(500f, flipStart))) * 700f else 0f
            val shakeAmp = when {
                legendary -> (1f - seg(0f, flipStart)) * 14f
                secret -> if (now < 1200f) 18f else 0f
                else -> 0f
            }
            val shakeX = kotlin.math.sin(now / 17f) * shakeAmp
            val shakeY = kotlin.math.cos(now / 23f) * shakeAmp * 0.6f
            Box(
                Modifier
                    .size(width = 200.dp, height = 260.dp)
                    .graphicsLayer {
                        rotationY = flip
                        cameraDistance = 14 * density
                        translationY = rise + shakeY
                        translationX = shakeX
                    },
            ) {
                if (flip > 90f) {
                    Box(
                        Modifier.fillMaxSize().graphicsLayer { scaleX = -1f }.clip(shape)
                            .background(Brush.linearGradient(listOf(accent, Color.Black)))
                            .border(3.dp, accent, shape),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (secret && now < 1200f) {
                            // Glitch : copies décalées magenta / cyan
                            Text("???", fontSize = 64.sp, color = Color(0xCCFF2BD6), fontWeight = FontWeight.Black,
                                modifier = Modifier.graphicsLayer { translationX = shakeX * 0.6f })
                            Text("???", fontSize = 64.sp, color = Color(0xCC00F0FF), fontWeight = FontWeight.Black,
                                modifier = Modifier.graphicsLayer { translationX = -shakeX * 0.6f })
                        }
                        Text("?", fontSize = 96.sp, color = Color.White, fontWeight = FontWeight.Black)
                    }
                } else {
                    ThemePreview(t, true, Modifier.fillMaxSize().clip(shape).border(4.dp, accent, shape), emojiSize = 90)
                }
            }
            Spacer(Modifier.height(20.dp))
            if (shown) {
                // Le titre « claque » : grossit puis revient à sa taille
                val slam = 1f + 2f * (1f - FastOutSlowInEasing.transform(seg(flipEnd, flipEnd + 350f)))
                Text(
                    if (secret) "SECRET DÉCOUVERT" else rar?.label?.uppercase() ?: "",
                    color = accent, fontSize = 22.sp, fontWeight = FontWeight.Black,
                    modifier = Modifier.graphicsLayer { scaleX = slam; scaleY = slam },
                )
                val name = if (secret) t.name.take((seg(flipEnd + 200f, flipEnd + 1400f) * t.name.length).toInt().coerceAtLeast(1)) else t.name
                Text(
                    name, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Black,
                    fontFamily = t.titleFont, textAlign = TextAlign.Center,
                )
                if (t.description.isNotEmpty() && now >= dur - 300f) {
                    Text(t.description, color = Color.White.copy(alpha = 0.75f), textAlign = TextAlign.Center)
                }
                Spacer(Modifier.height(12.dp))
                Text("✨ NOUVEAU THÈME ✨", color = accent, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (vm.activeTheme != t.id) {
                        Button(
                            onClick = { vm.dismissReveal(true) },
                            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.Black),
                        ) { Text("Équiper") }
                    }
                    TextButton(onClick = { vm.dismissReveal(false) }) { Text("Continuer", color = Color.White) }
                }
            }
        }
        // Flash blanc (Secret)
        if (secret && now in 1200f..1700f) {
            Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 1f - seg(1200f, 1700f))))
        }
        if (now < dur) {
            TextButton(
                onClick = { scope.launch { tl.snapTo(dur) } },
                modifier = Modifier.align(Alignment.BottomEnd).padding(24.dp),
            ) { Text("Passer ›", color = Color.White.copy(alpha = 0.8f)) }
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
