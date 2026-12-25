package fr.scodocprime.app.data

import org.json.JSONObject

data class Simulated(val notes: Map<String, Double> = emptyMap(), val tried: Set<String> = emptySet(), val overReal: Set<String> = emptySet()) {
    val isEmpty: Boolean get() = notes.isEmpty()
    val typed: Map<String, Double> get() = notes - tried

    fun put(key: String, note: Double, real: Boolean) =
        Simulated(notes + (key to note), tried - key, if (real) overReal + key else overReal)

    fun remove(keys: Collection<String>) = Simulated(notes - keys.toSet(), tried - keys.toSet(), overReal - keys.toSet())

    fun tryOut(keys: Collection<String>, note: Double) = Simulated(typed + keys.associateWith { note }, keys.toSet(), overReal)

    fun keptFor(r: Releve): Simulated {
        val evals = r.modules.flatMap { it.evaluations }.associateBy { it.key }
        val gone = notes.keys.filter { k -> evals[k].let { it == null || it.hasNote && k !in overReal } }
        return if (gone.isEmpty()) this else remove(gone)
    }

    fun toJson(): String = JSONObject().apply {
        notes.forEach { (k, v) -> put(k, JSONObject().put("n", v).put("t", k in tried).put("r", k in overReal)) }
    }.toString()

    companion object {
        fun parse(s: String?): Simulated {
            val o = runCatching { JSONObject(s ?: return Simulated()) }.getOrNull() ?: return Simulated()
            val all = o.keys().asSequence().mapNotNull { k -> o.optJSONObject(k)?.let { k to it } }
                .mapNotNull { (k, e) -> e.s("n").toD()?.takeIf { it in 0.0..20.0 }?.let { Triple(k, it, e) } }.toList()
            return Simulated(
                all.associate { it.first to it.second },
                all.filter { it.third.optBoolean("t") }.map { it.first }.toSet(),
                all.filter { it.third.optBoolean("r") }.map { it.first }.toSet(),
            )
        }
    }
}
