package fr.scodocprime.app.ui

import fr.scodocprime.app.BuildConfig
import fr.scodocprime.app.data.Prefs
import kotlin.random.Random

/**
 * Tirages de thèmes : chaque appui sur la moyenne générale = un tirage.
 * - raretés du gacha : Commun, Rare, Épique (+ Secrets) — plus de Légendaire au gacha ;
 * - pas de doublons : un thème déjà obtenu ne peut plus tomber ;
 * - garantie Rare/Épique tous les [pityLimit] tirages (avec une petite chance de secret à la place) ;
 * - mode ON FIRE : appuis d'affilée → probabilités naturelles ×2 à ×5.
 * Simulation (5000 joueurs, sans ON FIRE) : collection complète en ~3000 tirages, 99 % avant ~4400.
 */
object Gacha {
    val pityLimit: Int get() = if (BuildConfig.GACHA_TEST) 60 else 600
    private val secretInPity: Double get() = if (BuildConfig.GACHA_TEST) 0.2 else 0.007

    /** ON FIRE : un palier tous les 1000 appuis d'affilée, ×5 maximum. */
    const val FIRE_STEP = 1000
    const val FIRE_MAX = 5
    const val FIRE_TIMEOUT_MS = 5000L
    fun fireMultiplier(streak: Int): Int = (1 + streak / FIRE_STEP).coerceAtMost(FIRE_MAX)

    data class Result(
        val theme: ThemeSpec?,
        val fromPity: Boolean = false,
        val rollNumber: Int = 0,
    )

    private fun prob(r: Rarity) = if (BuildConfig.GACHA_TEST) r.testProb else r.prob

    private fun missing(owned: Map<String, Int>) = Themes.gacha.filter { (owned[it.id] ?: 0) == 0 }

    /** Probabilité de gagner un nouveau thème à chaque tirage. */
    fun hitChance(owned: Map<String, Int>, mult: Int = 1): Double = missing(owned).sumOf { prob(it.rarity!!) } * mult

    fun isComplete(owned: Map<String, Int>) = missing(owned).isEmpty()

    /** Reste-t-il quelque chose que la garantie peut donner ? Sinon son compteur ne bouge plus. */
    fun rareLeft(owned: Map<String, Int>) = missing(owned).any { it.rarity == Rarity.RARE || it.rarity == Rarity.EPIQUE || it.rarity == Rarity.COMMUN }

    fun roll(prefs: Prefs, mult: Int = 1, rnd: Random = Random.Default): Result {
        val n = prefs.totalRolls + 1
        prefs.totalRolls = n
        val owned = prefs.owned()
        val pool = missing(owned)
        if (pool.isEmpty()) return Result(null, rollNumber = n)

        var pick: ThemeSpec? = null
        val x = rnd.nextDouble()
        var acc = 0.0
        for (t in pool) {
            acc += prob(t.rarity!!) * mult
            if (x < acc) { pick = t; break }
        }

        var pity = prefs.pity + 1
        var fromPity = false
        if ((pick == null || pick.rarity == Rarity.COMMUN) && pity >= pityLimit) {
            val secs = pool.filter { it.rarity == Rarity.SECRET }
            val cands = pool.filter { it.rarity == Rarity.RARE || it.rarity == Rarity.EPIQUE }
                .ifEmpty { pool.filter { it.rarity == Rarity.COMMUN } }
            if (secs.isNotEmpty() && rnd.nextDouble() < secretInPity) {
                pick = secs.random(rnd)
                fromPity = true
            } else if (cands.isNotEmpty()) {
                val total = cands.sumOf { prob(it.rarity!!) }
                var y = rnd.nextDouble() * total
                pick = cands.firstOrNull { y -= prob(it.rarity!!); y < 0 } ?: cands.last()
                fromPity = true
            }
        }
        if (pick != null && (pick.rarity == Rarity.RARE || pick.rarity == Rarity.EPIQUE)) pity = 0
        val after = if (pick != null) owned + (pick.id to 1) else owned
        if (!rareLeft(after)) pity = 0
        prefs.pity = pity
        if (pick == null) return Result(null, rollNumber = n)

        owned[pick.id] = 1
        prefs.saveOwned(owned)
        return Result(pick, fromPity = fromPity, rollNumber = n)
    }
}
