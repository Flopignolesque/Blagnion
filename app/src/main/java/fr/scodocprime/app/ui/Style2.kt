package fr.scodocprime.app.ui

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.random.Random

// =====================================================================
// Stylisation niveau 2 : transitions, moyenne animée, chargement, écrans
// =====================================================================

enum class Trans { Slide, Vertical, Zoom, Fade, Glitch, Warp, Bubble, Curtain, Prism }
enum class MoyAnim { CountUp, Slot, Type }

val ThemeSpec.transition: Trans
    get() = when (id) {
        "cosmos" -> Trans.Warp
        "aquarium" -> Trans.Bubble
        "noiror" -> Trans.Curtain
        "hologramme" -> Trans.Prism
        "glitch", "terminal", "arcenciel" -> Trans.Glitch
        "casino", "pixel", "bureau98", "sport" -> Trans.Vertical
        "cosmos", "aurore", "vaporwave", "synthwave", "hologramme", "divin", "neant", "aquarium" -> Trans.Zoom
        "copie", "journal", "mamie", "philo", "noir", "noiror" -> Trans.Fade
        else -> Trans.Slide
    }

val ThemeSpec.moyAnim: MoyAnim
    get() = when (id) {
        "casino" -> MoyAnim.Slot
        "terminal", "noir", "glitch", "pixel" -> MoyAnim.Type
        else -> MoyAnim.CountUp
    }

/** Titres de l'écran de connexion et de verrouillage selon le thème. */
data class ScreenTexts(val loginTitle: String, val loginSubtitle: String, val lockTitle: String)

val ThemeSpec.screenTexts: ScreenTexts
    get() = when (id) {
        "terminal" -> ScreenTexts("login: _", "Authentification requise sur scodoc.iut", "> ACCESS DENIED — scan biométrique requis")
        "casino" -> ScreenTexts("CASINO ROYAL", "Présentez votre carte de membre", "🔒 Coffre-fort verrouillé")
        "noir" -> ScreenTexts("Affaire n°20", "Montrez-moi vos papiers.", "Le dossier est sous scellés.")
        "glitch" -> ScreenTexts("ScoD̷oc P̸rime", "C̶o̷n̸n̴e̵x̶i̵o̷n̸…", "ERREUR 403 : accès verrouillé")
        "journal" -> ScreenTexts("Le Petit Scodocien", "Abonnez-vous pour lire la suite", "Article réservé aux abonnés")
        "kawaii" -> ScreenTexts("ScoDoc-chan UwU", "Connecte-toi senpai~ (◕‿◕✿)", "C'est verrouillé… baka !")
        "bureau98" -> ScreenTexts("Bienvenue", "Tapez votre nom d'utilisateur et mot de passe", "Ordinateur verrouillé. Appuyez sur Ctrl+Alt+Suppr.")
        "pixel" -> ScreenTexts("SCODOC QUEST", "PRESS START", "PAUSE")
        "sport" -> ScreenTexts("LIGUE DES NOTES", "Contrôle des billets à l'entrée", "VESTIAIRES FERMÉS")
        "mamie" -> ScreenTexts("Chez Mamie", "Essuie tes pieds avant d'entrer mon chéri", "Mamie fait la sieste")
        "divin" -> ScreenTexts("Les portes du ciel", "Saint Pierre vérifie ton identité", "Le paradis est fermé pour l'instant")
        "neant" -> ScreenTexts("·", "…", "·")
        "cosmos" -> ScreenTexts("Station ScoDoc", "Séquence d'amarrage", "Sas verrouillé")
        else -> ScreenTexts("ScoDoc Prime", "Tes notes de l'IUT de Blagnac", "ScoDoc Prime est verrouillé")
    }

/** Transition entre deux pages selon le thème. */
fun AnimatedContentTransitionScope<*>.themedTransition(t: Trans, forward: Boolean): ContentTransform {
    val dir = if (forward) 1 else -1
    return when (t) {
        Trans.Slide -> (slideInHorizontally(tween(320)) { it * dir / 3 } + fadeIn(tween(320))) togetherWith
            (slideOutHorizontally(tween(260)) { -it * dir / 3 } + fadeOut(tween(200)))
        Trans.Vertical -> (slideInVertically(tween(360, easing = FastOutSlowInEasing)) { it * dir } + fadeIn()) togetherWith
            (slideOutVertically(tween(300)) { -it * dir / 2 } + fadeOut())
        Trans.Zoom -> (scaleIn(tween(380), initialScale = 0.85f) + fadeIn(tween(380))) togetherWith
            (scaleOut(tween(260), targetScale = 1.1f) + fadeOut(tween(260)))
        Trans.Fade -> fadeIn(tween(420)) togetherWith fadeOut(tween(300))
        // Cosmos : saut en hyperespace (la page arrive du fond, l'ancienne file vers nous)
        Trans.Warp -> (scaleIn(tween(480, easing = FastOutSlowInEasing), initialScale = 0.55f) + fadeIn(tween(420))) togetherWith
            (scaleOut(tween(320), targetScale = 1.7f) + fadeOut(tween(260)))
        // Aquarium : la page remonte comme une bulle, avec un petit rebond
        Trans.Bubble -> (slideInVertically(androidx.compose.animation.core.spring(dampingRatio = 0.62f, stiffness = 260f)) { it / 2 } + fadeIn(tween(300))) togetherWith
            (slideOutVertically(tween(260)) { -it / 4 } + fadeOut(tween(220)))
        // Noir & or : fondu lent et feutré, la page se pose
        Trans.Curtain -> (fadeIn(tween(520)) + scaleIn(tween(520, easing = FastOutSlowInEasing), initialScale = 1.05f)) togetherWith
            (fadeOut(tween(320)) + scaleOut(tween(320), targetScale = 0.97f))
        // Hologramme : la carte glisse et se rétracte comme un reflet
        Trans.Prism -> (slideInHorizontally(tween(380, easing = FastOutSlowInEasing)) { it * dir / 2 } + scaleIn(tween(380), initialScale = 0.9f) + fadeIn(tween(300))) togetherWith
            (slideOutHorizontally(tween(300)) { -it * dir / 2 } + scaleOut(tween(300), targetScale = 0.9f) + fadeOut(tween(240)))
        Trans.Glitch -> (fadeIn(tween(60)) + slideInHorizontally(tween(140)) { (it * 0.04f * dir).toInt() }) togetherWith fadeOut(tween(60))
    }
}

/** Moyenne générale animée à l'affichage : défilement, rouleaux (Casino) ou tapée (Terminal, Noir…). */
@Composable
fun AnimatedMoyenne(value: String?, style: TextStyle, modifier: Modifier = Modifier) {
    val spec = LocalAppTheme.current
    val target = value?.replace(',', '.')?.toDoubleOrNull()
    var shown by remember(value, spec.id) { mutableStateOf(if (target == null) fmt(value) else "") }
    LaunchedEffect(value, spec.id) {
        if (target == null) return@LaunchedEffect
        val final = fmt(target)
        when (spec.moyAnim) {
            MoyAnim.CountUp -> {
                val a = Animatable(0f)
                a.animateTo(target.toFloat(), tween(900, easing = FastOutSlowInEasing)) { shown = fmt(this.value.toDouble()) }
                shown = final
            }
            MoyAnim.Slot -> {
                // Rouleaux : les chiffres défilent puis se calent un par un
                val steps = 14
                for (i in 0 until steps) {
                    val locked = (final.length * i / steps)
                    shown = final.take(locked) + final.drop(locked).map { c -> if (c.isDigit()) ('0' + Random.nextInt(10)) else c }.joinToString("")
                    delay(70)
                }
                shown = final
            }
            MoyAnim.Type -> {
                for (i in 1..final.length) {
                    shown = final.take(i) + "_"
                    delay(110)
                }
                shown = final
            }
        }
    }
    Text(shown.ifEmpty { " " }, style = style, modifier = modifier)
}

/** Indicateur « tirer pour actualiser » : l'emoji du thème qui tourne (barre de progression pour Terminal). */
@Composable
fun ThemedRefreshIndicator(refreshing: Boolean, fraction: Float, modifier: Modifier = Modifier) {
    val spec = LocalAppTheme.current
    if (!refreshing && fraction <= 0f) return
    val inf = rememberInfiniteTransition(label = "refresh")
    val spin by inf.animateFloat(0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "spin")
    val visible = if (refreshing) 1f else fraction.coerceIn(0f, 1f)
    Box(
        modifier.padding(top = 12.dp).graphicsLayer { alpha = visible; translationY = (visible - 1f) * 60f }
            .size(if (spec.id == "terminal") 120.dp else 48.dp, 48.dp).clip(if (spec.id == "terminal") MaterialTheme.shapes.small else CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center,
    ) {
        if (spec.id == "terminal") {
            val n = if (refreshing) ((spin / 45f).toInt() % 9) else (fraction * 8).toInt().coerceIn(0, 8)
            Text("[" + "#".repeat(n) + "-".repeat(8 - n) + "]", color = MaterialTheme.colorScheme.primary, fontSize = 14.sp)
        } else {
            Text(
                spec.emoji, fontSize = 24.sp,
                modifier = Modifier.graphicsLayer { rotationZ = if (refreshing) spin else fraction * 270f },
            )
        }
    }
}

/** Courte intro au démarrage, aux couleurs et à l'emoji du thème. */
@Composable
fun IntroSplash(onDone: () -> Unit) {
    val spec = LocalAppTheme.current
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        a.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
        onDone()
    }
    val v = a.value
    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = if (v < 0.75f) 1f else (1f - (v - 0.75f) / 0.25f) }
            .background(LocalRootBackground.current.takeIf { it.alpha > 0f } ?: MaterialTheme.colorScheme.surface),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(spec.emoji, fontSize = 72.sp, modifier = Modifier.graphicsLayer { scaleX = 0.5f + v; scaleY = 0.5f + v; rotationZ = (1f - v) * -30f })
            Spacer(Modifier.height(12.dp))
            Text(
                spec.vocab.appTitle, color = MaterialTheme.colorScheme.onSurface, fontSize = 24.sp, fontWeight = FontWeight.Black,
                style = MaterialTheme.typography.headlineSmall, modifier = Modifier.graphicsLayer { alpha = (v * 2f).coerceAtMost(1f) },
            )
        }
    }
}
