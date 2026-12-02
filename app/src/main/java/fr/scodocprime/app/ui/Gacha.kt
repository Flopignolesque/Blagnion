package fr.scodocprime.app.ui

import fr.scodocprime.app.BuildConfig
import fr.scodocprime.app.data.Prefs
import kotlin.random.Random

/**
 * Tirages de thèmes : chaque appui sur la moyenne générale = un tirage.
 * - probabilités par thème selon sa rareté (boostées dans la version test) ;
 * - doublon = éclats (10 éclats = un thème Rare au choix) ;
 * - garantie : un Rare ou mieux au bout de [pityLimit] tirages sans en avoir eu.
 */
object Gacha {
    const val SHARDS_FOR_RARE = 10
    val pityLimit: Int get() = if (BuildConfig.GACHA_TEST) 40 else 500

    data class Result(
        val theme: ThemeSpec?,
        val isNew: Boolean = false,
        val shardsGained: Int = 0,
        val fromPity: Boolean = false,
        val rollNumber: Int = 0,
    )

    private fun prob(r: Rarity) = if (BuildConfig.GACHA_TEST) r.testProb else r.prob

    /** Probabilité de gagner quelque chose à chaque tirage. */
    val hitChance: Double get() = Themes.gacha.sumOf { prob(it.rarity!!) }

    fun roll(prefs: Prefs, rnd: Random = Random.Default): Result {
        val n = prefs.totalRolls + 1
        prefs.totalRolls = n

        var pick: ThemeSpec? = null
        val x = rnd.nextDouble()
        var acc = 0.0
        for (t in Themes.gacha) {
            acc += prob(t.rarity!!)
            if (x < acc) { pick = t; break }
        }

        var fromPity = false
        if (pick == null || pick.rarity == Rarity.COMMUN) {
            val p = prefs.pity + 1
            prefs.pity = p
            if (p >= pityLimit) {
                // Garantie : tirage pondéré parmi les Rares et mieux.
                val pool = Themes.gacha.filter { it.rarity!! != Rarity.COMMUN }
                val total = pool.sumOf { prob(it.rarity!!) }
                var y = rnd.nextDouble() * total
                pick = pool.firstOrNull { y -= prob(it.rarity!!); y < 0 } ?: pool.last()
                fromPity = true
            }
        }
        if (pick == null) return Result(null, rollNumber = n)
        if (pick.rarity != Rarity.COMMUN) prefs.pity = 0

        val owned = prefs.owned()
        val had = owned[pick.id] ?: 0
        owned[pick.id] = had + 1
        prefs.saveOwned(owned)
        val shards = if (had > 0) pick.rarity!!.shards else 0
        if (shards > 0) prefs.shards = prefs.shards + shards
        return Result(pick, isNew = had == 0, shardsGained = shards, fromPity = fromPity, rollNumber = n)
    }

    /** Échange 10 éclats contre un thème Rare pas encore obtenu. */
    fun exchange(prefs: Prefs, id: String): Boolean {
        val t = Themes.byId(id)
        val owned = prefs.owned()
        if (t.rarity != Rarity.RARE || (owned[id] ?: 0) > 0 || prefs.shards < SHARDS_FOR_RARE) return false
        prefs.shards = prefs.shards - SHARDS_FOR_RARE
        owned[id] = 1
        prefs.saveOwned(owned)
        return true
    }
}
