package fr.scodocprime.app.ui

import fr.scodocprime.app.BuildConfig
import fr.scodocprime.app.data.Prefs
import kotlin.random.Random

/**
 * Tirages de thèmes : chaque appui sur la moyenne générale = un tirage.
 * - probabilités par thème selon sa rareté (boostées dans la version test) ;
 * - pas de doublons : un thème déjà obtenu ne peut plus tomber ;
 * - garantie Rare/Épique tous les [rareLimit] tirages sans en avoir eu ;
 * - garantie Légendaire séparée tous les [legLimit] tirages, avec [secretInPity] de chance
 *   que ce soit un secret à la place (sans consommer la garantie Légendaire).
 * Simulation (10 000 joueurs) : collection complète en ~3600 tirages, jamais plus de ~3600.
 */
object Gacha {
    val pityLimit: Int get() = if (BuildConfig.GACHA_TEST) 40 else 400
    val legLimit: Int get() = if (BuildConfig.GACHA_TEST) 120 else 1800
    private val secretInPity: Double get() = if (BuildConfig.GACHA_TEST) 0.3 else 0.03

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

    /** Reste-t-il un Rare/Épique (ou un Légendaire) à obtenir ? Sinon la garantie n'a plus d'objet. */
    fun rareLeft(owned: Map<String, Int>) = missing(owned).any { it.rarity == Rarity.RARE || it.rarity == Rarity.EPIQUE || it.rarity == Rarity.COMMUN }
    fun legLeft(owned: Map<String, Int>) = missing(owned).any { it.rarity == Rarity.LEGENDAIRE }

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

        var pityR = prefs.pity + 1
        var pityL = prefs.pityLeg + 1
        var fromPity = false
        if (pick == null || pick.rarity == Rarity.COMMUN) {
            // Garantie Légendaire (ou, rarement, un secret à la place)
            if (pityL >= legLimit) {
                val legs = pool.filter { it.rarity == Rarity.LEGENDAIRE }
                val secs = pool.filter { it.rarity == Rarity.SECRET }
                val p = when {
                    secs.isNotEmpty() && rnd.nextDouble() < secretInPity -> secs.random(rnd)
                    legs.isNotEmpty() -> legs.random(rnd)
                    else -> null
                }
                if (p != null) { pick = p; fromPity = true }
            }
            // Garantie Rare/Épique (sinon un Commun manquant)
            if ((pick == null || pick.rarity == Rarity.COMMUN) && pityR >= pityLimit) {
                val cands = pool.filter { it.rarity == Rarity.RARE || it.rarity == Rarity.EPIQUE }
                    .ifEmpty { pool.filter { it.rarity == Rarity.COMMUN } }
                if (cands.isNotEmpty()) {
                    val total = cands.sumOf { prob(it.rarity!!) }
                    var y = rnd.nextDouble() * total
                    pick = cands.firstOrNull { y -= prob(it.rarity!!); y < 0 } ?: cands.last()
                    fromPity = true
                }
            }
        }
        if (pick != null) {
            if (pick.rarity == Rarity.RARE || pick.rarity == Rarity.EPIQUE) pityR = 0
            if (pick.rarity == Rarity.LEGENDAIRE) pityL = 0
        }
        // Plus rien à garantir dans une catégorie : son compteur ne doit pas continuer à monter.
        val after = if (pick != null) owned + (pick.id to 1) else owned
        if (!rareLeft(after)) pityR = 0
        if (!legLeft(after)) pityL = 0
        prefs.pity = pityR
        prefs.pityLeg = pityL
        if (pick == null) return Result(null, rollNumber = n)

        owned[pick.id] = 1
        prefs.saveOwned(owned)
        return Result(pick, fromPity = fromPity, rollNumber = n)
    }
}
