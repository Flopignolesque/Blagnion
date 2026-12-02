package fr.scodocprime.app.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

// =====================================================================
// Sons synthétisés (aucun fichier) : uniquement pour les thèmes Légendaires
// de la boutique et les thèmes Secrets. Muets en silencieux / vibreur.
// =====================================================================

object Sounds {
    enum class Ev { Tap, Roll, Win, BigWin, Coin, Enter }

    private const val SR = 22050
    private val exec = Executors.newSingleThreadExecutor()
    private val cache = HashMap<String, ShortArray>()
    private var lastTap = 0L
    private var playing = 0

    /** Joue le son [ev] du thème [themeId] (ne fait rien pour un thème sans sons). */
    fun play(ctx: Context, themeId: String, ev: Ev) {
        if (themeId !in THEMES) return
        if (!fr.scodocprime.app.data.Prefs(ctx).soundsEnabled) return
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (am.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        val now = SystemClock.uptimeMillis()
        if (ev == Ev.Tap || ev == Ev.Roll) {
            if (now - lastTap < 70) return
            lastTap = now
        }
        if (playing > 4) return
        exec.execute {
            try {
                // Petites variations sur les taps pour éviter l'effet « mitraillette ».
                val variant = if (ev == Ev.Tap || ev == Ev.Roll) Random.nextInt(4) else 0
                val key = "$themeId/$ev/$variant"
                val pcm = synchronized(cache) { cache.getOrPut(key) { synth(themeId, ev, variant) } }
                if (pcm.isEmpty()) return@execute
                playPcm(pcm)
            } catch (_: Throwable) {
            }
        }
    }

    val THEMES = setOf("cosmos", "aquarium", "noiror", "hologramme", "hentai", "armpit", "feet", "arcenciel", "neant", "divin")

    private fun playPcm(pcm: ShortArray) {
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
            )
            .setAudioFormat(
                AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SR).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build(),
            )
            .setBufferSizeInBytes(pcm.size * 2)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        track.write(pcm, 0, pcm.size)
        playing++
        track.play()
        val ms = pcm.size * 1000L / SR + 80
        Thread {
            try { Thread.sleep(ms) } catch (_: InterruptedException) {}
            try { track.stop() } catch (_: Throwable) {}
            track.release()
            playing--
        }.start()
    }

    // -----------------------------------------------------------------
    // Synthèse
    // -----------------------------------------------------------------

    private class Buf(seconds: Double) {
        val d = DoubleArray((seconds * SR).toInt())
        fun toPcm(gain: Double): ShortArray {
            var peak = 1e-9
            for (v in d) peak = maxOf(peak, kotlin.math.abs(v))
            val g = gain / maxOf(1.0, peak)
            // fondu de 5 ms aux extrémités pour éviter les clics
            val f = (0.005 * SR).toInt()
            return ShortArray(d.size) { i ->
                val e = minOf(1.0, i / f.toDouble(), (d.size - 1 - i) / f.toDouble())
                (d[i] * g * e * 32000).toInt().coerceIn(-32767, 32767).toShort()
            }
        }
    }

    private fun midi(n: Double) = 440.0 * Math.pow(2.0, (n - 69) / 12.0)

    /**
     * Ajoute une note : fréquence (avec glissando [f1]), enveloppe attaque/décroissance,
     * timbre (harmoniques), vibrato et modulation FM optionnels.
     */
    private fun Buf.note(
        start: Double, dur: Double, f0: Double, f1: Double = f0, amp: Double = 0.5,
        attack: Double = 0.005, decay: Double = 6.0, harm: DoubleArray = doubleArrayOf(1.0),
        vib: Double = 0.0, vibHz: Double = 5.5, fmRatio: Double = 0.0, fmIdx: Double = 0.0, release: Double = 0.03,
    ) {
        val s0 = (start * SR).toInt()
        val n = (dur * SR).toInt()
        var ph = 0.0
        var fmPh = 0.0
        for (i in 0 until n) {
            val idx = s0 + i
            if (idx >= d.size) break
            val t = i / SR.toDouble()
            val k = t / dur
            val f = f0 * Math.pow(f1 / f0, k) * (1 + vib * sin(2 * PI * vibHz * t))
            fmPh += 2 * PI * f * fmRatio / SR
            ph += 2 * PI * f / SR + if (fmIdx > 0) fmIdx * sin(fmPh) * 2 * PI * f / SR else 0.0
            var v = 0.0
            for (h in harm.indices) v += harm[h] * sin(ph * (h + 1))
            val env = minOf(1.0, t / attack) * exp(-decay * t) * minOf(1.0, (dur - t) / release)
            d[idx] += v * env * amp
        }
    }

    /** Bruit filtré (passe-bas simple) : souffle, vapeur, chuchotement. */
    private fun Buf.noise(start: Double, dur: Double, amp: Double, lp: Double, attack: Double = 0.01, decay: Double = 4.0) {
        val s0 = (start * SR).toInt()
        val n = (dur * SR).toInt()
        var y = 0.0
        val a = (2 * PI * lp / SR).coerceIn(0.0, 1.0)
        for (i in 0 until n) {
            val idx = s0 + i
            if (idx >= d.size) break
            val t = i / SR.toDouble()
            y += a * ((Random.nextDouble() * 2 - 1) - y)
            val env = minOf(1.0, t / attack) * exp(-decay * t) * minOf(1.0, (dur - t) / 0.03)
            d[idx] += y * env * amp
        }
    }

    /** Écho simple (salle / espace). */
    private fun Buf.echo(delay: Double, fb: Double, times: Int = 3) {
        val dl = (delay * SR).toInt()
        repeat(times) {
            for (i in d.size - 1 downTo dl) d[i] += d[i - dl] * fb
        }
    }

    private val BELL = doubleArrayOf(1.0, 0.0, 0.45, 0.0, 0.25, 0.0, 0.12)
    private val SOFT = doubleArrayOf(1.0, 0.3, 0.1)
    private val PIANO = doubleArrayOf(1.0, 0.5, 0.25, 0.12, 0.06)
    private val CHOIR = doubleArrayOf(0.6, 0.35, 0.5, 0.65, 0.3, 0.15, 0.08)

    private fun arp(b: Buf, notes: List<Double>, step: Double, dur: Double, harm: DoubleArray, amp: Double = 0.4, decay: Double = 4.0, fm: Double = 0.0) {
        notes.forEachIndexed { i, n -> b.note(i * step, dur, midi(n), amp = amp, harm = harm, decay = decay, fmRatio = fm, fmIdx = if (fm > 0) 0.6 else 0.0) }
    }

    private fun synth(theme: String, ev: Ev, v: Int): ShortArray {
        val b: Buf
        var gain = 0.5
        when (theme) {
            // ---------- Cosmos : bips spatiaux, échos d'espace ----------
            "cosmos" -> when (ev) {
                Ev.Tap -> { b = Buf(0.45); b.note(0.0, 0.18, 1400.0 + v * 120, 320.0, 0.5, decay = 10.0); b.echo(0.11, 0.35); gain = 0.25 }
                Ev.Roll -> { b = Buf(0.3); b.note(0.0, 0.07, midi(84.0 + v * 2), midi(91.0 + v * 2), 0.4, harm = SOFT, decay = 18.0); b.echo(0.08, 0.3); gain = 0.22 }
                Ev.Coin -> { b = Buf(0.8); arp(b, listOf(79.0, 86.0, 91.0), 0.07, 0.4, SOFT, fm = 2.0); b.echo(0.13, 0.35); }
                Ev.Win, Ev.BigWin -> {
                    b = Buf(2.6)
                    val ns = if (ev == Ev.BigWin) listOf(60.0, 67.0, 72.0, 76.0, 79.0, 84.0, 88.0, 91.0) else listOf(64.0, 71.0, 76.0, 83.0)
                    arp(b, ns, 0.1, 1.2, SOFT, 0.35, 2.5, fm = 1.5)
                    b.note(0.0, 2.4, midi(36.0), amp = 0.25, attack = 0.4, decay = 1.0, vib = 0.004)
                    b.echo(0.21, 0.4)
                }
                Ev.Enter -> { b = Buf(2.5); b.note(0.0, 2.4, 90.0, 180.0, 0.4, attack = 0.6, decay = 1.2, harm = SOFT); b.note(0.3, 1.8, 2200.0, 900.0, 0.12, attack = 0.3, decay = 2.0); b.echo(0.3, 0.3) }
            }
            // ---------- Aquarium : bloups, bulles ----------
            "aquarium" -> when (ev) {
                Ev.Tap, Ev.Roll -> { b = Buf(0.18); b.note(0.0, 0.12, 280.0 + v * 60, 900.0 + v * 120, 0.6, decay = 22.0); gain = 0.3 }
                Ev.Coin -> { b = Buf(0.6); for (k in 0 until 4) b.note(k * 0.08, 0.1, 350.0 + k * 150, 1100.0 + k * 200, 0.5, decay = 25.0) }
                Ev.Win, Ev.BigWin -> {
                    val n = if (ev == Ev.BigWin) 16 else 8
                    b = Buf(0.15 + n * 0.09)
                    for (k in 0 until n) b.note(k * 0.08, 0.12, 250.0 + Random.nextDouble(400.0), 900.0 + Random.nextDouble(900.0), 0.45, decay = 22.0)
                    b.note(0.0, n * 0.09, midi(72.0), amp = 0.15, attack = 0.05, decay = 1.5, harm = SOFT, vib = 0.01, vibHz = 3.0)
                }
                Ev.Enter -> { b = Buf(1.6); b.noise(0.0, 1.5, 0.25, 500.0, attack = 0.4, decay = 1.5); for (k in 0 until 5) b.note(0.2 + k * 0.2, 0.12, 300.0, 1000.0, 0.35, decay = 22.0) }
            }
            // ---------- Noir & or : piano de salon, cliquetis de pièces ----------
            "noiror" -> when (ev) {
                Ev.Tap -> { b = Buf(0.5); b.note(0.0, 0.45, midi(listOf(72.0, 76.0, 79.0, 83.0)[v]), amp = 0.4, harm = PIANO, decay = 7.0); gain = 0.22 }
                Ev.Roll -> { b = Buf(0.25); b.note(0.0, 0.2, 2400.0 + v * 90, amp = 0.3, decay = 18.0); b.note(0.01, 0.2, 3650.0 + v * 70, amp = 0.2, decay = 20.0); gain = 0.22 }
                Ev.Coin -> { b = Buf(0.6); for (k in 0 until 3) { b.note(k * 0.06, 0.3, 2400.0 + k * 300, amp = 0.3, decay = 14.0); b.note(k * 0.06 + 0.01, 0.3, 3700.0 + k * 200, amp = 0.2, decay = 16.0) } }
                Ev.Win, Ev.BigWin -> {
                    b = Buf(2.2)
                    // accord jazzy maj7/9 égrené puis plaqué
                    val ch = if (ev == Ev.BigWin) listOf(48.0, 55.0, 64.0, 71.0, 74.0, 79.0, 83.0) else listOf(53.0, 60.0, 64.0, 69.0, 72.0)
                    arp(b, ch, 0.07, 1.6, PIANO, 0.3, 2.2)
                    b.echo(0.18, 0.25)
                }
                Ev.Enter -> { b = Buf(1.6); arp(b, listOf(60.0, 63.0, 67.0, 70.0, 74.0), 0.12, 1.2, PIANO, 0.3, 2.5) }
            }
            // ---------- Hologramme : carillons de verre (FM) ----------
            "hologramme" -> when (ev) {
                Ev.Tap, Ev.Roll -> { b = Buf(0.5); b.note(0.0, 0.45, midi(88.0 + listOf(0.0, 3.0, 7.0, 10.0)[v]), amp = 0.4, decay = 9.0, fmRatio = 3.5, fmIdx = 0.5); gain = 0.2 }
                Ev.Coin -> { b = Buf(0.9); arp(b, listOf(84.0, 88.0, 91.0, 96.0), 0.05, 0.6, SOFT, 0.35, 6.0, fm = 3.5) }
                Ev.Win, Ev.BigWin -> {
                    b = Buf(2.4)
                    val up = if (ev == Ev.BigWin) (0 until 14).map { 72.0 + listOf(0, 2, 4, 7, 9)[it % 5] + 12 * (it / 5) } else listOf(76.0, 79.0, 83.0, 88.0, 91.0)
                    arp(b, up, 0.06, 1.0, SOFT, 0.3, 3.0, fm = 3.5)
                    b.echo(0.15, 0.35)
                }
                Ev.Enter -> { b = Buf(1.5); b.note(0.0, 1.4, 600.0, 2400.0, 0.25, attack = 0.2, decay = 2.5, fmRatio = 1.5, fmIdx = 1.0); b.echo(0.12, 0.3) }
            }
            // ---------- 18+ : sons humoristiques ----------
            "hentai" -> when (ev) {
                Ev.Tap, Ev.Roll -> { b = Buf(0.2); b.note(0.0, 0.15, midi(79.0 + v), midi(91.0 + v), 0.4, harm = SOFT, decay = 10.0, vib = 0.02, vibHz = 12.0); gain = 0.22 }
                Ev.Coin -> { b = Buf(0.6); arp(b, listOf(84.0, 88.0, 91.0), 0.08, 0.35, SOFT, 0.4, 6.0) }
                Ev.Win, Ev.BigWin -> { b = Buf(1.8); arp(b, listOf(72.0, 76.0, 79.0, 84.0, 88.0, 91.0, 96.0), 0.07, 0.8, SOFT, 0.3, 3.5); b.echo(0.14, 0.3) }
                Ev.Enter -> { b = Buf(0.6); b.note(0.0, 0.5, midi(76.0), midi(88.0), 0.4, harm = SOFT, decay = 4.0, vib = 0.03, vibHz = 9.0) }
            }
            "armpit" -> when (ev) {
                Ev.Tap, Ev.Roll -> { b = Buf(0.3); b.noise(0.0, 0.28, 0.6, 1800.0 + v * 400, attack = 0.02, decay = 9.0); gain = 0.25 }
                Ev.Coin -> { b = Buf(0.5); b.noise(0.0, 0.2, 0.5, 2500.0, decay = 10.0); b.note(0.15, 0.3, 900.0, 1800.0, 0.3, decay = 9.0) }
                Ev.Win, Ev.BigWin -> { b = Buf(1.4); for (k in 0 until 4) b.noise(k * 0.25, 0.4, 0.5, 1500.0 + k * 500, attack = 0.03, decay = 6.0); b.note(0.9, 0.5, 400.0, 1200.0, 0.3, decay = 4.0) }
                Ev.Enter -> { b = Buf(1.2); b.noise(0.0, 1.1, 0.4, 900.0, attack = 0.3, decay = 2.0) }
            }
            "feet" -> when (ev) {
                Ev.Tap, Ev.Roll -> { b = Buf(0.12); b.note(0.0, 0.08, 500.0 + v * 70, 1500.0 + v * 100, 0.5, decay = 30.0, harm = SOFT); gain = 0.25 }
                Ev.Coin -> { b = Buf(0.5); for (k in 0 until 4) b.note(k * 0.09, 0.07, 600.0 + k * 100, 1600.0 + k * 100, 0.4, decay = 30.0) }
                Ev.Win, Ev.BigWin -> { b = Buf(1.2); for (k in 0 until 10) b.note(k * 0.1, 0.08, 500.0 + (k % 2) * 200, 1400.0 + (k % 2) * 300, 0.4, decay = 30.0) }
                Ev.Enter -> { b = Buf(0.5); for (k in 0 until 4) b.note(k * 0.11, 0.08, 450.0, 1300.0, 0.4, decay = 30.0) }
            }
            // ---------- Secrets ----------
            "arcenciel" -> when (ev) {
                Ev.Tap, Ev.Roll -> {
                    b = Buf(0.5)
                    val root = 72.0 + listOf(0.0, 2.0, 5.0, 7.0)[v]
                    listOf(0.0, 4.0, 7.0).forEachIndexed { i, x -> b.note(i * 0.012, 0.45, midi(root + x), amp = 0.25, harm = SOFT, decay = 7.0) }
                    gain = 0.2
                }
                Ev.Coin -> { b = Buf(0.9); arp(b, listOf(72.0, 76.0, 79.0, 84.0), 0.05, 0.6, SOFT, 0.35, 5.0) }
                Ev.Win, Ev.BigWin -> {
                    b = Buf(3.0)
                    // glissando sur toute la gamme : une couleur par note
                    val scale = (0 until 22).map { 60.0 + listOf(0, 2, 4, 5, 7, 9, 11)[it % 7] + 12 * (it / 7) }
                    arp(b, scale, 0.055, 1.3, SOFT, 0.25, 2.5)
                    listOf(60.0, 64.0, 67.0, 72.0).forEach { b.note(1.3, 1.6, midi(it), amp = 0.2, attack = 0.05, decay = 1.6, harm = SOFT, vib = 0.004) }
                    b.echo(0.17, 0.3)
                }
                Ev.Enter -> { b = Buf(2.0); arp(b, listOf(60.0, 64.0, 67.0, 71.0, 74.0, 77.0, 81.0), 0.08, 1.2, SOFT, 0.25, 2.5); b.echo(0.15, 0.3) }
            }
            "neant" -> when (ev) {
                // Coups sourds et chuchotements
                Ev.Tap, Ev.Roll -> { b = Buf(0.5); b.note(0.0, 0.45, 70.0 - v * 5, 38.0, 0.8, decay = 7.0); b.noise(0.0, 0.2, 0.08, 3000.0, decay = 12.0); gain = 0.35 }
                Ev.Coin -> { b = Buf(1.0); b.note(0.0, 0.9, 55.0, 40.0, 0.7, decay = 3.0); b.echo(0.25, 0.4) }
                Ev.Win, Ev.BigWin -> {
                    b = Buf(3.5)
                    b.note(0.0, 3.4, 41.2, 36.0, 0.6, attack = 0.8, decay = 0.6, harm = SOFT, vib = 0.01, vibHz = 0.7)
                    b.note(0.0, 3.4, 61.7, 54.0, 0.3, attack = 1.0, decay = 0.6, vib = 0.012, vibHz = 0.5)
                    for (k in 0 until 4) b.noise(0.5 + k * 0.6, 0.5, 0.12, 2500.0 + k * 300, attack = 0.15, decay = 4.0)
                    b.echo(0.37, 0.45)
                }
                Ev.Enter -> {
                    b = Buf(4.0)
                    b.note(0.0, 3.9, 36.7, 36.0, 0.6, attack = 1.5, decay = 0.4, harm = SOFT, vib = 0.01, vibHz = 0.3)
                    for (k in 0 until 3) b.noise(1.0 + k * 0.8, 0.6, 0.1, 2800.0, attack = 0.2, decay = 3.0)
                    b.echo(0.41, 0.4)
                }
            }
            "divin" -> when (ev) {
                // Cloches et chœur céleste « aaah »
                Ev.Tap, Ev.Roll -> { b = Buf(0.9); b.note(0.0, 0.85, midi(84.0 + listOf(0.0, 4.0, 7.0, 12.0)[v]), amp = 0.35, harm = BELL, decay = 4.5); gain = 0.2 }
                Ev.Coin -> { b = Buf(1.2); arp(b, listOf(84.0, 88.0, 91.0), 0.09, 1.0, BELL, 0.3, 3.5) }
                Ev.Win, Ev.BigWin, Ev.Enter -> {
                    b = Buf(3.2)
                    val chord = if (ev == Ev.BigWin) listOf(48.0, 55.0, 60.0, 64.0, 67.0, 72.0, 76.0) else listOf(53.0, 60.0, 65.0, 69.0, 72.0)
                    // chœur : voix légèrement désaccordées, vibrato lent, attaque douce
                    chord.forEach { n ->
                        for (det in listOf(-0.07, 0.0, 0.08)) {
                            b.note(0.0, 3.1, midi(n + det), amp = 0.12, attack = 0.7, decay = 0.35, harm = CHOIR,
                                vib = 0.006, vibHz = 4.8 + det * 10, release = 0.6)
                        }
                    }
                    b.note(0.2, 1.8, midi(96.0), amp = 0.12, harm = BELL, decay = 2.0)
                    b.echo(0.23, 0.3)
                    gain = 0.55
                }
            }
            else -> return ShortArray(0)
        }
        return b.toPcm(gain)
    }
}

/**
 * Branche les sons sur l'appli : taps à l'écran, entrée dans le thème, thème gagné, Scoins reçus.
 * N'a d'effet que si le thème actif fait partie de [Sounds.THEMES].
 */
@Composable
fun LegendSounds(themeId: String, vm: MainViewModel, ovm: OnlineViewModel?) {
    if (themeId !in Sounds.THEMES) return
    val ctx = LocalContext.current
    val touch = LocalTouch.current
    LaunchedEffect(themeId) {
        Sounds.play(ctx, themeId, Sounds.Ev.Enter)
        var last = touch.taps.lastOrNull()?.id ?: 0L
        snapshotFlow { touch.taps.lastOrNull()?.id ?: 0L }.collect { id ->
            if (id > last) Sounds.play(ctx, themeId, Sounds.Ev.Tap)
            last = id
        }
    }
    LaunchedEffect(themeId) {
        snapshotFlow { vm.reveal }.collect { r ->
            val t = r?.theme ?: return@collect
            Sounds.play(ctx, themeId, if (t.rarity == Rarity.SECRET || t.rarity == Rarity.EPIQUE) Sounds.Ev.BigWin else Sounds.Ev.Win)
        }
    }
    if (ovm != null) LaunchedEffect(themeId) {
        snapshotFlow { ovm.coinPop }.collect { if (it != null) Sounds.play(ctx, themeId, Sounds.Ev.Coin) }
    }
}
