package fr.scodocprime.app.data

import kotlin.math.ceil

/**
 * Moteur de calcul des moyennes à partir du relevé, au niveau des évaluations.
 * Kotlin pur (aucune dépendance Android) : utilisé par le simulateur, et plus tard
 * par les notifications « impact » et la courbe de progression.
 *
 * Règles (BUT, ScoDoc) :
 * - module = Σ note × coef de l'éval / Σ coef, sur les évals ayant une note (réelle ou simulée) ;
 * - UE = Σ moyenne module × coef du module dans l'UE / Σ coef, + bonus − malus, bornée à [0, 20] ;
 * - générale = moyenne des UE pondérée par leurs ECTS (moyenne simple si un ECTS manque).
 */
object Sim {

    data class Result(
        val modules: Map<String, Double?>,
        val ues: Map<String, Double?>,
        val general: Double?,
    ) {
        fun ue(code: String): Double? = ues[code]
    }

    /** Une évaluation pas encore notée, qui compte dans au moins une UE. */
    data class Pending(val module: Module, val eval: Evaluation)

    /** Ce qu'on cherche à atteindre. */
    sealed interface Target {
        data class General(val value: Double) : Target
        data class OneUe(val code: String, val value: Double) : Target
        /** Toutes les UE au-dessus de [value] (10 pour tout valider). */
        data class AllUes(val value: Double = 10.0) : Target
    }

    /** Réponse du solveur : note uniforme à avoir sur toutes les évals restantes. */
    sealed interface Need {
        /** Il faut au moins [note] partout. */
        data class AtLeast(val note: Double) : Need
        /** Atteint même avec 0 partout. */
        data object Safe : Need
        /** Inatteignable même avec 20 partout ([note] = ce qu'il faudrait, si calculable). */
        data class Impossible(val note: Double?) : Need
    }

    /** Note réelle d'une éval, ou null (pas notée, ABS, EXC…). */
    fun realNote(e: Evaluation): Double? = if (e.hasNote) e.note?.numeric else null

    private fun coefOf(e: Evaluation): Double = e.coef.toD() ?: 1.0

    /** Modules qui comptent dans au moins une UE (coef > 0). */
    private fun countingModules(r: Releve): Set<String> =
        r.ues.flatMap { ue -> ue.modules.filter { (it.coef ?: 0.0) > 0 }.map { it.code } }.toSet()

    /** Évals pas encore notées qui comptent dans au moins une UE. */
    fun pending(r: Releve): List<Pending> {
        val counting = countingModules(r)
        return r.modules.filter { it.code in counting }.flatMap { m ->
            m.evaluations.filter { !it.hasNote && coefOf(it) > 0 }.map { Pending(m, it) }
        }
    }

    /**
     * Calcule toutes les moyennes.
     * @param notes notes simulées par clé d'éval (remplacent la vraie note si elle existe).
     * @param until date ISO (yyyy-MM-dd) : seules les évals datées jusqu'à ce jour comptent (courbe).
     */
    fun compute(r: Releve, notes: Map<String, Double> = emptyMap(), until: String? = null): Result {
        val modAvg = HashMap<String, Double?>()
        for (m in r.modules) {
            var sum = 0.0
            var w = 0.0
            for (e in m.evaluations) {
                if (until != null) {
                    val d = e.date?.take(10) ?: continue
                    if (d > until) continue
                }
                val n = notes[e.key] ?: realNote(e) ?: continue
                val c = coefOf(e)
                if (c <= 0) continue
                sum += n.coerceIn(0.0, 20.0) * c
                w += c
            }
            modAvg[m.code] = if (w > 0) sum / w else null
        }
        val ueAvg = LinkedHashMap<String, Double?>()
        for (ue in r.ues) {
            var sum = 0.0
            var w = 0.0
            for (um in ue.modules) {
                val c = um.coef ?: 0.0
                if (c <= 0) continue
                // Module absent du relevé : on garde la moyenne donnée par ScoDoc (sauf pour la courbe).
                val avg = if (r.module(um.code) != null) modAvg[um.code] else if (until == null) um.moyenne else null
                if (avg == null) continue
                sum += avg * c
                w += c
            }
            ueAvg[ue.code] = if (w > 0) {
                val bonus = ue.bonus.toD() ?: 0.0
                val malus = ue.malus.toD() ?: 0.0
                (sum / w + bonus - malus).coerceIn(0.0, 20.0)
            } else null
        }
        return Result(modAvg, ueAvg, general(r, ueAvg))
    }

    private fun general(r: Releve, ueAvg: Map<String, Double?>): Double? {
        val present = r.ues.filter { ueAvg[it.code] != null }
        if (present.isEmpty()) return null
        val ects = present.map { it.ects.toD() }
        return if (ects.all { it != null && it > 0 }) {
            present.indices.sumOf { ueAvg[present[it].code]!! * ects[it]!! } / ects.sumOf { it!! }
        } else {
            present.sumOf { ueAvg[it.code]!! } / present.size
        }
    }

    /** Toutes les évals restantes à [x], par-dessus les notes simulées des évals déjà notées. */
    private fun fillPending(r: Releve, notes: Map<String, Double>, x: Double): Map<String, Double> {
        val out = HashMap(notes)
        for (p in pending(r)) out[p.eval.key] = x
        return out
    }

    /**
     * Note uniforme minimale à avoir sur toutes les évals restantes pour atteindre [target].
     * Les notes simulées des évals déjà notées (« et si j'avais eu… ») sont conservées.
     * Exact : à ensemble d'évals fixé, chaque moyenne est affine en cette note.
     */
    fun solve(r: Releve, notes: Map<String, Double>, target: Target): Need {
        val lo = compute(r, fillPending(r, notes, 0.0))
        val hi = compute(r, fillPending(r, notes, 20.0))
        fun one(g0: Double?, g20: Double?, t: Double): Need {
            if (g0 == null || g20 == null) return Need.Impossible(null)
            if (g0 >= t - 1e-9) return Need.Safe
            val slope = g20 - g0
            if (slope <= 1e-12) return Need.Impossible(null)
            val x = (t - g0) / slope * 20.0
            val rounded = ceil(x * 100 - 1e-6) / 100
            return if (x > 20.0 + 1e-9) Need.Impossible(rounded) else Need.AtLeast(rounded.coerceIn(0.0, 20.0))
        }
        return when (target) {
            is Target.General -> one(lo.general, hi.general, target.value)
            is Target.OneUe -> one(lo.ue(target.code), hi.ue(target.code), target.value)
            is Target.AllUes -> {
                val needs = r.ues.filter { lo.ues[it.code] != null || hi.ues[it.code] != null }
                    .map { one(lo.ue(it.code), hi.ue(it.code), target.value) }
                when {
                    needs.isEmpty() -> Need.Impossible(null)
                    needs.any { it is Need.Impossible } ->
                        Need.Impossible(needs.filterIsInstance<Need.Impossible>().mapNotNull { it.note }.maxOrNull())
                    needs.all { it is Need.Safe } -> Need.Safe
                    else -> Need.AtLeast(needs.filterIsInstance<Need.AtLeast>().maxOf { it.note })
                }
            }
        }
    }

    /**
     * Poids de chaque éval restante : de combien bouge la moyenne générale (et chaque UE) pour 1 point
     * sur cette éval, une fois tout le semestre noté. Les autres évals restantes sont posées à 10
     * (ou à leur note simulée) pour que toutes comptent.
     */
    data class Weight(val general: Double, val ues: Map<String, Double>)

    fun weights(r: Releve, notes: Map<String, Double>): Map<String, Weight> {
        val base = HashMap<String, Double>()
        for (p in pending(r)) base[p.eval.key] = notes[p.eval.key] ?: 10.0
        for ((k, v) in notes) base.putIfAbsent(k, v)
        val ref = compute(r, base)
        val out = HashMap<String, Weight>()
        for (p in pending(r)) {
            val k = p.eval.key
            val cur = base[k] ?: 10.0
            val step = if (cur <= 19.0) 1.0 else -1.0
            val moved = compute(r, HashMap(base).apply { put(k, cur + step) })
            val g = if (ref.general != null && moved.general != null) (moved.general - ref.general) / step else 0.0
            val ues = r.ues.associate { ue ->
                val a = ref.ue(ue.code)
                val b = moved.ue(ue.code)
                ue.code to if (a != null && b != null) (b - a) / step else 0.0
            }
            out[k] = Weight(g, ues)
        }
        return out
    }

    /** Scénarios « en 1 tap » pour remplir toutes les évals restantes. */
    enum class Scenario { Catastrophe, Habituel, Promo, Top }

    fun scenario(r: Releve, s: Scenario): Map<String, Double> {
        val real = compute(r)
        val out = HashMap<String, Double>()
        for (p in pending(r)) {
            out[p.eval.key] = when (s) {
                Scenario.Catastrophe -> 6.0
                Scenario.Top -> 16.0
                Scenario.Habituel -> real.modules[p.module.code] ?: real.general ?: 10.0
                Scenario.Promo -> {
                    val promo = p.module.evaluations.filter { it.hasNote }.mapNotNull { it.note?.moy.toD() }
                    if (promo.isNotEmpty()) promo.average() else 10.0
                }
            }.let { Math.round(it * 2) / 2.0 }
        }
        return out
    }
}
