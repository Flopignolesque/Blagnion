package fr.scodocprime.app.ui

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import fr.scodocprime.app.data.Releve

// =====================================================================
// Thèmes Légendaires de la boutique : base commune
// (doigt, inclinaison, accroches pour le fond, les cartes et l'en-tête)
// =====================================================================

/** Un appui bref (tap) à l'écran, en coordonnées de la fenêtre. */
data class Tap(val id: Long, val pos: Offset, val time: Long)

/**
 * Où est le doigt, en coordonnées de la racine de l'appli (= coordonnées du décor plein écran,
 * et de `positionInRoot()` / `boundsInRoot()` pour les cartes). Lu sans jamais consommer les gestes.
 */
class TouchState {
    /** Position actuelle du doigt (ou dernière position connue après relâchement). */
    var pos by mutableStateOf<Offset?>(null)
    /** Le doigt est posé. */
    var down by mutableStateOf(false)
    /** Moment (uptimeMillis) du dernier mouvement ou appui. */
    var lastMove by mutableLongStateOf(0L)
    /** Derniers taps (8 max), le plus récent à la fin. */
    val taps = mutableStateListOf<Tap>()
    private var nextId = 1L

    internal fun addTap(p: Offset) {
        taps.add(Tap(nextId++, p, SystemClock.uptimeMillis()))
        while (taps.size > 8) taps.removeAt(0)
    }
}

/** Inclinaison du téléphone (accéléromètre lissé) : x et y entre -1 et 1 environ (0 = posé à plat / tenu droit). */
class TiltState {
    var x by mutableFloatStateOf(0f)
    var y by mutableFloatStateOf(0f)
}

val LocalTouch = staticCompositionLocalOf { TouchState() }
val LocalTilt = staticCompositionLocalOf { TiltState() }

/** Thèmes qui ont droit au traitement « de fou » (Légendaires de la boutique). */
val ThemeSpec.legendary: Boolean get() = id in LEGEND_IDS
private val LEGEND_IDS = setOf("cosmos", "aquarium", "noiror", "hologramme", "hentai", "armpit", "feet", "arcenciel", "neant", "divin")

/** Suit le doigt sur toute l'appli, sans gêner les clics ni le défilement. */
fun Modifier.trackTouches(state: TouchState): Modifier = pointerInput(state) {
    awaitPointerEventScope {
        var downAt = 0L
        var downPos = Offset.Zero
        var moved = false
        while (true) {
            val e = awaitPointerEvent(PointerEventPass.Initial)
            val c = e.changes.firstOrNull() ?: continue
            val now = SystemClock.uptimeMillis()
            state.pos = c.position
            state.lastMove = now
            if (c.pressed && !c.previousPressed) {
                state.down = true
                downAt = now
                downPos = c.position
                moved = false
            } else if (c.pressed) {
                if ((c.position - downPos).getDistance() > 24f) moved = true
            } else if (!c.pressed && c.previousPressed) {
                state.down = false
                if (!moved && now - downAt < 300) state.addTap(c.position)
            }
        }
    }
}

/** Accéléromètre actif seulement pour les thèmes qui en ont besoin (économie de batterie). */
@Composable
fun rememberTilt(enabled: Boolean): TiltState {
    val tilt = remember { TiltState() }
    val ctx = LocalContext.current
    DisposableEffect(enabled) {
        if (!enabled) return@DisposableEffect onDispose { }
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        // Position de repos = téléphone tenu en main (~ 35° vers soi) : on la mesure au premier relevé.
        var restY = Float.NaN
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val gx = (-e.values[0] / 9.81f).coerceIn(-1f, 1f)
                val gy = (e.values[1] / 9.81f).coerceIn(-1f, 1f)
                if (restY.isNaN()) restY = gy
                restY = restY * 0.995f + gy * 0.005f // la position de repos suit lentement la façon de tenir le téléphone
                tilt.x = tilt.x * 0.8f + gx * 0.2f
                tilt.y = tilt.y * 0.8f + (gy - restY).coerceIn(-1f, 1f) * 0.2f
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        if (sensor != null) sm.registerListener(l, sensor, SensorManager.SENSOR_DELAY_GAME)
        onDispose { sm.unregisterListener(l) }
    }
    return tilt
}

// ---------------------------------------------------------------------
// Accroches : chaque thème fournit son décor, son effet de carte, son en-tête
// ---------------------------------------------------------------------

/** Décor plein écran (derrière l'appli), interactif au doigt. */
@Composable
fun LegendDecor(id: String, fallback: @Composable () -> Unit) {
    when (id) {
        "cosmos" -> CosmosDecor()
        "aquarium" -> AquariumDecor()
        "noiror" -> NoirOrDecor()
        "hologramme" -> HoloDecor()
        "hentai", "armpit", "feet" -> NsfwDecor(id)
        "arcenciel" -> RainbowDecor()
        "neant" -> VoidDecor()
        "divin" -> DivineDecor()
        else -> fallback()
    }
}

/** Effet appliqué à chaque carte (AppCard) du thème : à placer sur le Modifier de la carte. */
@Composable
fun legendCardModifier(id: String): Modifier = when (id) {
    "cosmos" -> cosmosCardModifier()
    "aquarium" -> aquariumCardModifier()
    "noiror" -> noirOrCardModifier()
    "hologramme" -> holoCardModifier()
    "hentai", "armpit", "feet" -> nsfwCardModifier(id)
    "arcenciel" -> rainbowCardModifier()
    "neant" -> voidCardModifier()
    "divin" -> divineCardModifier()
    else -> Modifier
}

/** Transformation de tout l'en-tête de l'accueil (ex. pivot 3D de l'Hologramme). */
@Composable
fun legendHeaderModifier(id: String): Modifier = when (id) {
    "hologramme" -> holoHeaderModifier()
    "divin" -> divineHeaderModifier()
    else -> Modifier
}

/** Décor dessiné derrière le contenu de l'en-tête de l'accueil (carte de la moyenne). */
@Composable
fun LegendHeaderBackdrop(id: String, r: Releve, modifier: Modifier) {
    when (id) {
        "cosmos" -> CosmosHeaderBackdrop(r, modifier)
        "aquarium" -> AquariumHeaderBackdrop(r, modifier)
        "noiror" -> NoirOrHeaderBackdrop(r, modifier)
        "hologramme" -> HoloHeaderBackdrop(r, modifier)
        "hentai", "armpit", "feet" -> NsfwHeaderBackdrop(id, r, modifier)
        "arcenciel" -> RainbowHeaderBackdrop(r, modifier)
        "neant" -> VoidHeaderBackdrop(r, modifier)
        "divin" -> DivineHeaderBackdrop(r, modifier)
    }
}

/** Remplissage du gros chiffre de la moyenne (dégradé animé), ou null pour la couleur normale. */
@Composable
fun legendMoyenneBrush(id: String): Brush? = when (id) {
    "cosmos" -> cosmosMoyenneBrush()
    "aquarium" -> aquariumMoyenneBrush()
    "noiror" -> noirOrMoyenneBrush()
    "hologramme" -> holoMoyenneBrush()
    "hentai", "armpit", "feet" -> nsfwMoyenneBrush(id)
    "arcenciel" -> rainbowMoyenneBrush()
    "neant" -> voidMoyenneBrush()
    "divin" -> divineMoyenneBrush()
    else -> null
}

/** Calque dessiné PAR-DESSUS toute l'appli (ne capte aucun geste) : traînée, lampe torche, plumes… */
@Composable
fun LegendOverlay(id: String) {
    when (id) {
        "arcenciel" -> RainbowOverlay()
        "neant" -> VoidOverlay()
        "divin" -> DivineOverlay()
    }
}
