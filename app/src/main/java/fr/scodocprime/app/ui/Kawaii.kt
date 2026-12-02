package fr.scodocprime.app.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import fr.scodocprime.app.R
import kotlinx.coroutines.delay

/** Images du thème secret (fournies par l'utilisateur). */
val KAWAII_GIRLS = listOf(
    R.drawable.kawaii_girl_1, R.drawable.kawaii_girl_2, R.drawable.kawaii_girl_3, R.drawable.kawaii_girl_4,
    R.drawable.kawaii_girl_5, R.drawable.kawaii_girl_6, R.drawable.kawaii_girl_7,
)

/** Index qui avance tout seul toutes les [periodMs] ms (diaporama). */
@Composable
fun rememberRotatingIndex(periodMs: Long, offset: Int = 0): Int {
    var i by remember { mutableIntStateOf(offset) }
    LaunchedEffect(periodMs) {
        while (true) {
            delay(periodMs)
            i = (i + 1) % KAWAII_GIRLS.size
        }
    }
    return i % KAWAII_GIRLS.size
}

/** Fond plein écran : diaporama des images avec un voile rose pour garder le texte lisible. */
@Composable
fun KawaiiBackground(modifier: Modifier = Modifier) {
    val idx = rememberRotatingIndex(12_000)
    val veil = MaterialTheme.colorScheme.surfaceVariant
    Box(modifier.background(veil)) {
        Crossfade(targetState = idx, animationSpec = tween(1500), label = "bg") { i ->
            Image(
                painterResource(KAWAII_GIRLS[i]), null,
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    listOf(veil.copy(alpha = 0.35f), veil.copy(alpha = 0.55f), veil.copy(alpha = 0.8f)),
                ),
            ),
        )
    }
}

/** "Photo de profil" qui change toute seule, cadre blanc arrondi. */
@Composable
fun KawaiiPortrait(modifier: Modifier = Modifier, offset: Int = 3) {
    val idx = rememberRotatingIndex(5_000, offset)
    Crossfade(targetState = idx, animationSpec = tween(700), label = "portrait", modifier = modifier) { i ->
        Image(
            painterResource(KAWAII_GIRLS[i]), null,
            contentScale = ContentScale.Crop,
            alignment = Alignment.TopCenter,
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(20.dp))
                .border(3.dp, Color.White, RoundedCornerShape(20.dp)),
        )
    }
}
