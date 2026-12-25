package fr.scodocprime.app.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import fr.scodocprime.app.data.Releve

data class Tap(val id: Long, val pos: Offset, val time: Long)

class TouchState {
    var pos by mutableStateOf<Offset?>(null)
    var down by mutableStateOf(false)
    var lastMove by mutableLongStateOf(0L)
    val taps = mutableStateListOf<Tap>()
    private var nextId = 1L

    internal fun addTap(p: Offset) {
        taps.add(Tap(nextId++, p, SystemClock.uptimeMillis()))
        while (taps.size > 8) taps.removeAt(0)
    }
}

class TiltState {
    var x by mutableFloatStateOf(0f)
    var y by mutableFloatStateOf(0f)
}

val LocalTouch = staticCompositionLocalOf { TouchState() }
val LocalTilt = staticCompositionLocalOf { TiltState() }

class Motion(private val allowed: () -> Boolean) {
    val on: Boolean get() = allowed()
}

val LocalMotion = staticCompositionLocalOf { Motion { true } }

private fun motionAllowed(ctx: Context): Boolean =
    ctx.getSystemService(PowerManager::class.java)?.isPowerSaveMode != true &&
        Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f

@Composable
fun rememberMotionAllowed(): State<Boolean> {
    val ctx = LocalContext.current
    val allowed = remember { mutableStateOf(motionAllowed(ctx)) }
    LifecycleResumeEffect(ctx) {
        allowed.value = motionAllowed(ctx)
        val changes = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                allowed.value = motionAllowed(ctx)
            }
        }
        ContextCompat.registerReceiver(ctx, changes, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        onPauseOrDispose { ctx.unregisterReceiver(changes) }
    }
    return allowed
}

private const val STILL = 0.35f

@Composable
fun loop(ms: Int, label: String, to: Float = 1f, easing: Easing = LinearEasing, mode: RepeatMode = RepeatMode.Restart): State<Float> {
    if (!LocalMotion.current.on) return remember { mutableFloatStateOf(STILL * to) }
    return rememberInfiniteTransition(label = label).animateFloat(
        initialValue = 0f, targetValue = to,
        animationSpec = infiniteRepeatable(tween(ms, easing = easing), mode),
        label = label,
    )
}

class MovingBrush(private val at: State<Float>, private val make: (Float) -> Shader) : ShaderBrush() {
    override fun createShader(size: Size): Shader = make(at.value)
}

val ThemeSpec.legendary: Boolean get() = id in LEGEND_IDS
private val LEGEND_IDS = setOf("cosmos", "aquarium", "noiror", "arcenciel", "neant", "divin")
val ThemeSpec.tilts: Boolean get() = id in setOf("cosmos", "aquarium", "noiror", "arcenciel")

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

@Composable
fun rememberTilt(enabled: Boolean): TiltState {
    val tilt = remember { TiltState() }
    val ctx = LocalContext.current
    LifecycleResumeEffect(enabled) {
        if (!enabled) return@LifecycleResumeEffect onPauseOrDispose { }
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        var restY = Float.NaN
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val gx = (-e.values[0] / 9.81f).coerceIn(-1f, 1f)
                val gy = (e.values[1] / 9.81f).coerceIn(-1f, 1f)
                if (restY.isNaN()) restY = gy
                restY = restY * 0.995f + gy * 0.005f
                tilt.x = tilt.x * 0.8f + gx * 0.2f
                tilt.y = tilt.y * 0.8f + (gy - restY).coerceIn(-1f, 1f) * 0.2f
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        if (sensor != null) sm.registerListener(l, sensor, SensorManager.SENSOR_DELAY_GAME)
        onPauseOrDispose { sm.unregisterListener(l) }
    }
    return tilt
}

@Composable
fun LegendDecor(id: String, fallback: @Composable () -> Unit) {
    when (id) {
        "cosmos" -> CosmosDecor()
        "aquarium" -> AquariumDecor()
        "noiror" -> NoirOrDecor()
        "arcenciel" -> RainbowDecor()
        "neant" -> VoidDecor()
        "divin" -> DivineDecor()
        else -> fallback()
    }
}

@Composable
fun legendCardModifier(id: String): Modifier = when (id) {
    "cosmos" -> cosmosCardModifier()
    "aquarium" -> aquariumCardModifier()
    "noiror" -> noirOrCardModifier()
    "arcenciel" -> rainbowCardModifier()
    "neant" -> voidCardModifier()
    "divin" -> divineCardModifier()
    else -> Modifier
}

@Composable
fun legendHeaderModifier(id: String): Modifier = when (id) {
    "divin" -> divineHeaderModifier()
    "aquarium" -> Modifier.background(Color(0xFF031220).copy(alpha = 0.5f), RoundedCornerShape(20.dp))
    else -> Modifier
}

@Composable
fun LegendHeaderBackdrop(id: String, r: Releve, modifier: Modifier) {
    when (id) {
        "cosmos" -> CosmosHeaderBackdrop(r, modifier)
        "aquarium" -> AquariumHeaderBackdrop(r, modifier)
        "noiror" -> NoirOrHeaderBackdrop(r, modifier)
        "arcenciel" -> RainbowHeaderBackdrop(r, modifier)
        "neant" -> VoidHeaderBackdrop(r, modifier)
        "divin" -> DivineHeaderBackdrop(r, modifier)
    }
}

@Composable
fun legendMoyenneBrush(id: String): Brush? = when (id) {
    "cosmos" -> cosmosMoyenneBrush()
    "aquarium" -> aquariumMoyenneBrush()
    "noiror" -> noirOrMoyenneBrush()
    "arcenciel" -> rainbowMoyenneBrush()
    "neant" -> voidMoyenneBrush()
    "divin" -> divineMoyenneBrush()
    else -> null
}

@Composable
fun LegendOverlay(id: String) {
    when (id) {
        "arcenciel" -> RainbowOverlay()
        "divin" -> DivineOverlay()
    }
}
