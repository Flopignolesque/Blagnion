package fr.scodocprime.app.ui

import fr.scodocprime.app.BuildConfig
import fr.scodocprime.app.data.Prefs
import kotlin.random.Random

/**
 * Tirages de thèmes : chaque appui sur la moyenne générale = un tirage.
 * - probabilités par thème selon sa rareté (boostées dans la version test) ;
 * - pas de doublons : un thème déjà obtenu ne peut plus tomber (ça compte comme un raté) ;
 * - garantie : un Rare ou mieux (pas encore obtenu) au bout de [pityLimit] tirages sans en avoir eu.
 */
object Gacha {
    val pityLimit: Int get() = if (BuildConfig.GACHA_TEST) 40 else 500

    data class Result(
        val theme: ThemeSpec?,
        val fromPity: Boolean = false,
        val rollNumber: Int = 0,
    )

    private fun prob(r: Rarity) = if (BuildConfig.GACHA_TEST) r.testProb else r.prob

    private fun missing(owned: Map<String, Int>) = Themes.gacha.filter { (owned[it.id] ?: 0) == 0 }

    /** Probabilité de gagner un nouveau thème à chaque tirage. */
    fun hitChance(owned: Map<String, Int>): Double = missing(owned).sumOf { prob(it.rarity!!) }

    fun isComplete(owned: Map<String, Int>) = missing(owned).isEmpty()

    fun roll(prefs: Prefs, rnd: Random = Random.Default): Result {
        val n = prefs.totalRolls + 1
        prefs.totalRolls = n
        val owned = prefs.owned()
        val pool = missing(owned)
        if (pool.isEmpty()) return Result(null, rollNumber = n)

        var pick: ThemeSpec? = null
        val x = rnd.nextDouble()
        var acc = 0.0
        for (t in pool) {
            acc += prob(t.rarity!!)
            if (x < acc) { pick = t; break }
        }

        var fromPity = false
        if (pick == null || pick.rarity == Rarity.COMMUN) {
            val p = prefs.pity + 1
            prefs.pity = p
            val rares = pool.filter { it.rarity != Rarity.COMMUN }
            if (p >= pityLimit && rares.isNotEmpty()) {
                // Garantie : tirage pondéré parmi les Rares et mieux pas encore obtenus.
                val total = rares.sumOf { prob(it.rarity!!) }
                var y = rnd.nextDouble() * total
                pick = rares.firstOrNull { y -= prob(it.rarity!!); y < 0 } ?: rares.last()
                fromPity = true
            }
        }
        if (pick == null) return Result(null, rollNumber = n)
        if (pick.rarity != Rarity.COMMUN) prefs.pity = 0

        owned[pick.id] = 1
        prefs.saveOwned(owned)
        return Result(pick, fromPity = fromPity, rollNumber = n)
    }
}
