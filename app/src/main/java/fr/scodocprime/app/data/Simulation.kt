package fr.scodocprime.app.data

import kotlin.math.ceil

/**
 * Moteur de calcul des moyennes à partir du relevé, au niveau des évaluations.
 * Kotlin pur (aucune dépendance Android) : utilisé par le simulateur, et plus tard
 * par les notifications « impact » et la courbe de progression.
 *
 * Règles (BUT, ScoDoc) :
 * - module dans une UE = Σ note × coef × poids de l'éval dans cette UE / Σ coef × poids,
 *   sur les évals ayant une note (ABS = 0, EXC/ATT ne comptent pas) : un même module a une moyenne par UE ;
 * - rattrapage : remplace la moyenne du module s'il est meilleur ; session 2 : la remplace toujours ;
 *   éval bonus : points ajoutés (selon le poids dans l'UE) ;
 * - UE = Σ moyenne du module dans l'UE × coef du module / Σ coef, + bonus − malus, bornée à [0, 20] ;
 * - générale = moyenne des UE pondérée par leurs ECTS (moyenne simple si un ECTS manque).
 *
 * Le relevé ne montre pas tout (notes pas encore publiées, UE capitalisées…) : sauf pour la courbe,
 * le résultat est calé sur les moyennes affichées par ScoDoc, auxquelles s'ajoute l'effet des notes simulées.
 */
object Sim {

    data class Result(
        /** Moyenne simple de chaque module (toutes UE confondues), pour l'affichage. */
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

    /** Note qui entre dans les moyennes : simulée, sinon réelle ; ABS compte 0 (règle ScoDoc). */
    private fun noteOf(e: Evaluation, notes: Map<String, Double>): Double? {
        notes[e.key]?.let { return it }
        if (!e.hasNote) return null
        e.note?.numeric?.let { return it }
        return if (e.note?.value?.trim().equals("ABS", true)) 0.0 else null
    }

    private fun coefOf(e: Evaluation): Double = e.coef.toD() ?: 1.0

    private fun inTime(e: Evaluation, until: String?): Boolean =
        until == null || e.date?.take(10)?.let { it <= until } == true

    /** UE où le module compte (coef > 0). */
    private fun countingUes(r: Releve, code: String): List<String> =
        r.uesOf(code).filter { (it.second.coef ?: 0.0) > 0 }.map { it.first.code }

    /** Ordre des matières : ressources (R1.01, R1.02… R1.10) puis SAÉ, codes comparés nombre par nombre. */
    val moduleOrder: Comparator<Module> = compareBy<Module> { it.sae }.thenComparator { a, b -> naturalCompare(a.code, b.code) }

    /** « R1.2 » < « R1.10 » : les nombres sont comparés comme des nombres, le reste sans casse. */
    fun naturalCompare(a: String, b: String): Int {
        val ta = Regex("\\d+|\\D+").findAll(a).map { it.value }.toList()
        val tb = Regex("\\d+|\\D+").findAll(b).map { it.value }.toList()
        for (i in 0 until minOf(ta.size, tb.size)) {
            val x = ta[i]
            val y = tb[i]
            val c = if (x[0].isDigit() && y[0].isDigit()) {
                compareValuesBy(x, y, { it.trimStart('0').length }, { it.trimStart('0') })
            } else {
                x.compareTo(y, ignoreCase = true)
            }
            if (c != 0) return c
        }
        return ta.size - tb.size
    }

    /**
     * Évals normales pas encore notées qui comptent dans au moins une UE (pas les rattrapages),
     * rangées par matière ([moduleOrder]), dans l'ordre du relevé pour une même matière.
     */
    fun pending(r: Releve): List<Pending> = r.modules.sortedWith(moduleOrder).flatMap { m ->
        val ues = countingUes(r, m.code)
        m.evaluations.filter { e ->
            e.type == Evaluation.NORMALE && !e.hasNote && coefOf(e) > 0 && ues.any { e.poidsIn(it) > 0 }
        }.map { Pending(m, it) }
    }

    /** Moyenne du module [m] dans l'UE [ue]. */
    private fun moduleInUe(m: Module, ue: String, notes: Map<String, Double>, until: String?): Double? {
        var sum = 0.0
        var w = 0.0
        for (e in m.evaluations) {
            if (e.type != Evaluation.NORMALE || !inTime(e, until)) continue
            val c = coefOf(e) * e.poidsIn(ue)
            if (c <= 0) continue
            val n = noteOf(e, notes) ?: continue
            sum += n.coerceIn(0.0, 20.0) * c
            w += c
        }
        var avg = if (w > 0) sum / w else null
        val special = m.evaluations.filter { it.type != Evaluation.NORMALE && inTime(it, until) }
        special.filter { it.type == Evaluation.RATTRAPAGE }.mapNotNull { noteOf(it, notes) }.maxOrNull()?.let { rat ->
            if (avg == null || rat > avg!!) avg = rat.coerceIn(0.0, 20.0)
        }
        special.filter { it.type == Evaluation.SESSION2 }.mapNotNull { noteOf(it, notes) }.lastOrNull()?.let {
            avg = it.coerceIn(0.0, 20.0)
        }
        val bonus = special.filter { it.type == Evaluation.BONUS }.sumOf { (noteOf(it, notes) ?: 0.0) * it.poidsIn(ue) }
        return avg?.let { (it + bonus).coerceIn(0.0, 20.0) }
    }

    /** Moyenne simple du module, toutes UE confondues (affichage, scénario « comme d'hab »). */
    private fun plainModule(m: Module, notes: Map<String, Double>, until: String?): Double? {
        var sum = 0.0
        var w = 0.0
        for (e in m.evaluations) {
            if (e.type != Evaluation.NORMALE || !inTime(e, until)) continue
            val n = noteOf(e, notes) ?: continue
            val c = coefOf(e)
            if (c <= 0) continue
            sum += n.coerceIn(0.0, 20.0) * c
            w += c
        }
        return if (w > 0) sum / w else null
    }

    /**
     * Calcule toutes les moyennes.
     * @param notes notes simulées par clé d'éval (remplacent la vraie note si elle existe).
     * @param until date ISO (yyyy-MM-dd) : seules les évals datées jusqu'à ce jour comptent (courbe, sans calage).
     * @param calibrate caler sur les moyennes de ScoDoc (false = calcul de l'appli seul).
     */
    fun compute(r: Releve, notes: Map<String, Double> = emptyMap(), until: String? = null, calibrate: Boolean = true): Result {
        val own = own(r, notes, until)
        if (until != null || !calibrate) return own
        return anchor(r, own, if (notes.isEmpty()) own else own(r, emptyMap(), null))
    }

    /** Calcul de l'appli à partir des évaluations du relevé. */
    private fun own(r: Releve, notes: Map<String, Double>, until: String?): Result {
        val modules = r.modules.associate { it.code to plainModule(it, notes, until) }
        val ueAvg = LinkedHashMap<String, Double?>()
        for (ue in r.ues) {
            var sum = 0.0
            var w = 0.0
            for (um in ue.modules) {
                val c = um.coef ?: 0.0
                if (c <= 0) continue
                // Module absent du relevé : on garde la moyenne donnée par ScoDoc (sauf pour la courbe).
                val m = r.module(um.code)
                val avg = if (m != null) moduleInUe(m, ue.code, notes, until) else if (until == null) um.moyenne else null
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
        return Result(modules, ueAvg, general(r, ueAvg))
    }

    /** Moyennes de ScoDoc + effet des notes simulées ([sim] − [real], tous deux calculés par l'appli). */
    private fun anchor(r: Releve, sim: Result, real: Result): Result {
        val ues = LinkedHashMap<String, Double?>()
        val realUes = LinkedHashMap<String, Double?>()
        for (ue in r.ues) {
            val official = ue.moyenne?.numeric
            val s = sim.ue(ue.code)
            val b = real.ue(ue.code)
            realUes[ue.code] = official ?: b
            ues[ue.code] = when {
                official == null -> s
                s != null && b != null -> (official + s - b).coerceIn(0.0, 20.0)
                else -> s ?: official
            }
        }
        val official = r.moyenne?.numeric
        val g = general(r, ues)
        val g0 = general(r, realUes)
        val gen = if (official != null && g != null && g0 != null) (official + g - g0).coerceIn(0.0, 20.0) else g ?: official
        return Result(sim.modules, ues, gen)
    }

    /** ECTS de l'UE (le total, pas ceux déjà acquis). */
    private fun ects(ue: Ue): Double? = ue.ects?.let { (if ('/' in it) it.substringAfter('/') else it).toD() }

    private fun general(r: Releve, ueAvg: Map<String, Double?>): Double? {
        val present = r.ues.filter { ueAvg[it.code] != null }
        if (present.isEmpty()) return null
        val ects = present.map { ects(it) }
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
