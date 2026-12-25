package fr.scodocprime.app.data

import org.json.JSONArray
import org.json.JSONObject

const val DEFAULT_URL = "https://scodocetudiant.iut-blagnac.fr"

data class Semestre(
    val id: String,
    val titre: String,
    val annee: String?,
    val debut: java.time.LocalDate? = null,
    val fin: java.time.LocalDate? = null,
)

data class NoteVal(val value: String, val min: String?, val max: String?, val moy: String?) {
    val numeric: Double? get() = value.toD()
}

data class Evaluation(
    val key: String,
    val id: String,
    val description: String,
    val date: String?,
    val coef: String?,
    val note: NoteVal?,
    val repartition: List<Int>? = null,
    val poids: Map<String, Double>? = null,
    val type: Int = NORMALE,
) {
    val hasNote: Boolean get() = note?.value?.let { isRealNote(it) } == true
    val excused: Boolean get() = note?.value?.trim().equals("EXC", true)

    fun poidsIn(ue: String): Double = poids?.let { it[ue] ?: 0.0 } ?: 1.0

    companion object {
        const val NORMALE = 0
        const val RATTRAPAGE = 1
        const val SESSION2 = 2
        const val BONUS = 3
    }
}

data class Module(
    val id: String?,
    val code: String,
    val titre: String,
    val evaluations: List<Evaluation>,
    val sae: Boolean,
) {
    val graded: Int get() = evaluations.count { it.hasNote && !it.excused }

    val lastDate: String? get() = evaluations.filter { it.hasNote }.mapNotNull { it.date }.maxOrNull()
}

data class UeModule(val code: String, val coef: Double?, val moyenne: Double?)

data class Ue(
    val code: String,
    val titre: String,
    val color: String?,
    val moyenne: NoteVal?,
    val rang: String?,
    val ects: String?,
    val bonus: String?,
    val malus: String?,
    val modules: List<UeModule>,
)

data class Absence(
    val date: String?,
    val debut: String?,
    val fin: String?,
    val matiere: String?,
    val statut: String?,
    val justifie: Boolean,
    val enseignant: String?,
    val sortKey: String,
) {
    val isRetard: Boolean get() = statut?.contains("retard", true) == true
}

data class Releve(
    val nom: String?,
    val formation: String?,
    val titreSemestre: String?,
    val moyenne: NoteVal?,
    val rang: String?,
    val absInjust: String?,
    val absTotal: String?,
    val absMetrique: String?,
    val situation: String?,
    val ects: String?,
    val ues: List<Ue>,
    val ressources: List<Module>,
    val saes: List<Module>,
    val absences: List<Absence>,
) {
    val modules: List<Module> get() = ressources + saes
    fun module(code: String): Module? = modules.firstOrNull { it.code == code }
    fun ue(code: String): Ue? = ues.firstOrNull { it.code == code }
    fun uesOf(code: String): List<Pair<Ue, UeModule>> =
        ues.mapNotNull { ue -> ue.modules.firstOrNull { it.code == code }?.let { ue to it } }

    fun moyennesUe(code: String): List<Pair<String, Double>> =
        uesOf(code).mapNotNull { (ue, um) -> um.moyenne?.let { ue.code to it } }

    fun moyenneTri(code: String): Double? {
        val l = uesOf(code).mapNotNull { (_, um) -> um.moyenne?.let { it to (um.coef?.takeIf { c -> c > 0 } ?: 1.0) } }
        if (l.isEmpty()) return null
        return l.sumOf { it.first * it.second } / l.sumOf { it.second }
    }
}

fun String?.toD(): Double? = this?.replace(',', '.')?.trim()?.toDoubleOrNull()

fun shortSem(titre: String): String =
    titre.replace(Regex("bachelor universitaire de technologie", RegexOption.IGNORE_CASE), "BUT").replace(Regex("\\s+"), " ").trim()

fun semNames(sems: List<Semestre>): Map<String, String> {
    val short = sems.associate { it.id to shortSem(it.titre) }
    val twice = short.values.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
    return sems.associate { s ->
        val name = short.getValue(s.id)
        val year = s.annee?.trim()?.let { a -> a.toIntOrNull()?.let { "$it-${it + 1}" } ?: a }
        s.id to if (name in twice && year != null) "$name ($year)" else name
    }
}

fun statusLabel(v: String): String = when (v.trim().uppercase()) {
    "ABS" -> "absence"
    "EXC" -> "absence excusée"
    else -> v.trim()
}

fun String?.isPending(): Boolean = this?.trim().equals("ATT", true)

fun isRealNote(v: String): Boolean {
    val t = v.trim()
    return t.isNotEmpty() && t != "~" && t != "-" && !t.equals("NA", true) && !t.equals("ATT", true)
}

internal fun Any?.str(): String? = when (this) {
    null, JSONObject.NULL -> null
    is JSONObject -> opt("value").str()
    is JSONArray -> null
    else -> toString().trim().takeIf { it.isNotEmpty() && it != "null" }
}

internal fun JSONObject.s(key: String): String? = opt(key).str()

object Parser {

    fun semestres(json: Any): List<Semestre> {
        val arr = when (json) {
            is JSONArray -> json
            is JSONObject -> json.optJSONArray("semestres") ?: json.optJSONArray("data") ?: JSONArray()
            else -> JSONArray()
        }
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i)
            if (o == null) {
                arr.opt(i).str()?.let { Semestre(it, "Semestre $it", null) }
            } else {
                val id = o.s("formsemestre_id") ?: o.s("id")
                if (id == null) null else Semestre(
                    id = id,
                    titre = o.s("titre_num") ?: o.s("titre") ?: o.s("titre_formation")
                        ?: ("Semestre " + (o.s("semestre_id") ?: id)),
                    annee = o.s("annee_scolaire") ?: o.s("anneescolaire") ?: o.s("annee_universitaire"),
                    debut = date(o.s("date_debut_iso") ?: o.s("date_debut")),
                    fin = date(o.s("date_fin_iso") ?: o.s("date_fin")),
                )
            }
        }
    }

    fun current(sems: List<Semestre>, today: java.time.LocalDate = java.time.LocalDate.now()): Semestre? {
        val byId = compareBy<Semestre> { it.id.toLongOrNull() ?: Long.MIN_VALUE }
        val running = sems.filter { s -> s.debut != null && s.fin != null && !today.isBefore(s.debut) && !today.isAfter(s.fin) }
        running.maxWithOrNull(compareBy<Semestre> { it.debut }.then(byId))?.let { return it }
        val started = sems.filter { s -> s.debut != null && !today.isBefore(s.debut) }
        if (started.isNotEmpty() && sems.all { it.debut != null }) return started.maxWithOrNull(compareBy<Semestre> { it.debut }.then(byId))
        return sems.maxWithOrNull(byId) ?: sems.firstOrNull()
    }

    fun watched(sems: List<Semestre>, today: java.time.LocalDate = java.time.LocalDate.now()): List<Semestre> {
        val now = current(sems, today) ?: return emptyList()
        val before = sems.filter { s -> s.id != now.id && s.fin != null && !today.isBefore(s.debut ?: s.fin) && !today.isAfter(s.fin.plusMonths(LATE_NOTES_MONTHS)) }
            .maxByOrNull { it.fin!! }
        return listOfNotNull(now, before)
    }

    private const val LATE_NOTES_MONTHS = 2L

    private fun date(s: String?): java.time.LocalDate? {
        val t = s?.trim()?.take(10) ?: return null
        return runCatching { java.time.LocalDate.parse(t) }.getOrNull()
            ?: runCatching { java.time.LocalDate.parse(t, java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")) }.getOrNull()
    }

    private fun fraction(o: JSONObject?, a: String, b: String): String? {
        val v = whole(o?.s(a))?.takeIf { isRealNote(it) } ?: return null
        val t = whole(o?.s(b))
        return if (t != null) "$v / $t" else v
    }

    private fun whole(s: String?): String? = s.toD()?.takeIf { it % 1.0 == 0.0 }?.toLong()?.toString() ?: s

    private fun noteVal(any: Any?): NoteVal? = when (any) {
        is JSONObject -> any.s("value")?.let { NoteVal(it, any.s("min"), any.s("max"), any.s("moy")) }
        else -> any.str()?.let { NoteVal(it, null, null, null) }
    }

    fun releve(root: JSONObject): Releve {
        val r = root.optJSONObject("relevé") ?: root.optJSONObject("releve") ?: root
        val etu = r.optJSONObject("etudiant")
        val nom = etu?.let {
            it.s("nomprenom") ?: listOfNotNull(it.s("prenom"), it.s("nom")).joinToString(" ").ifBlank { null }
        }
        val formation = r.optJSONObject("formation")?.let { it.s("titre_officiel") ?: it.s("titre") }
        val sem = r.optJSONObject("semestre")
        val rangAny = sem?.opt("rang")
        val rang = if (rangAny is JSONObject) fraction(rangAny, "value", "total") else rangAny.str()
        val abs = sem?.optJSONObject("absences")
        val titreSem = sem?.s("numero")?.let { n ->
            val annee = sem.s("annee_universitaire")
            if (annee != null) "Semestre $n · $annee" else "Semestre $n"
        }
        val ues = r.optJSONObject("ues")?.let { obj ->
            obj.keys().asSequence().mapNotNull { k -> obj.optJSONObject(k)?.takeUnless { it.s("type") == SPORT_UE }?.let { ue(k, it) } }
                .filter { it.moyenne != null || it.modules.any { m -> (m.coef ?: 0.0) > 0 } }.toList()
        } ?: emptyList()

        val ressources = modules(r.optJSONObject("ressources"), false)
        val saes = modules(r.optJSONObject("saes"), true)
        val byId = (ressources + saes).filter { it.id != null }.associateBy { it.id!! }
        val absRaw = sequenceOf(
            root.opt("absences"), r.opt("absences"), root.opt("assiduites"), r.opt("assiduites"),
            root.opt("absencesDetail"),
        ).map { parseAbs(it) }.firstOrNull { it.isNotEmpty() } ?: emptyList()
        val absList = absRaw.map { a ->
            val m = a.matiere?.let { byId[it] }
            when {
                m != null -> a.copy(matiere = "${m.code} · ${m.titre}")
                a.matiere.equals("Non défini", true) -> a.copy(matiere = null)
                else -> a
            }
        }

        return Releve(
            nom = nom,
            formation = formation,
            titreSemestre = titreSem,
            moyenne = noteVal(sem?.opt("notes")),
            rang = rang,
            absInjust = abs?.s("injustifie"),
            absTotal = abs?.s("total"),
            absMetrique = abs?.s("metrique"),
            situation = sem?.s("situation"),
            ects = fraction(sem?.optJSONObject("ECTS"), "acquis", "total"),
            ues = ues,
            ressources = ressources,
            saes = saes,
            absences = absList.sortedByDescending { it.sortKey },
        )
    }

    private fun ue(code: String, o: JSONObject): Ue {
        val m = o.opt("moyenne")
        val mods = mutableListOf<UeModule>()
        for (key in listOf("ressources", "saes")) {
            val mo = o.optJSONObject(key) ?: continue
            for (c in mo.keys()) {
                val x = mo.optJSONObject(c)
                mods += UeModule(c, x?.s("coef").toD(), x?.opt("moyenne").str().toD())
            }
        }
        return Ue(
            code = code,
            titre = o.s("titre") ?: code,
            color = o.s("color"),
            moyenne = noteVal(m),
            rang = if (m is JSONObject) fraction(m, "rang", "total") else null,
            ects = fraction(o.optJSONObject("ECTS"), "acquis", "total"),
            bonus = o.s("bonus"),
            malus = o.s("malus"),
            modules = mods,
        )
    }

    private fun modules(o: JSONObject?, sae: Boolean): List<Module> {
        if (o == null) return emptyList()
        return o.keys().asSequence().mapNotNull { code ->
            val m = o.optJSONObject(code) ?: return@mapNotNull null
            val evs = m.optJSONArray("evaluations") ?: JSONArray()
            val list = (0 until evs.length()).mapNotNull { i ->
                val e = evs.optJSONObject(i) ?: return@mapNotNull null
                val id = e.s("id") ?: "$i"
                Evaluation(
                    key = "$code|$id",
                    id = id,
                    description = e.s("description") ?: "Évaluation ${i + 1}",
                    date = e.s("date") ?: e.s("date_debut"),
                    coef = e.s("coef"),
                    note = noteVal(e.opt("note")),
                    repartition = repartition(e),
                    poids = e.optJSONObject("poids")?.let { p ->
                        p.keys().asSequence().mapNotNull { k -> p.s(k).toD()?.let { k to it } }.toMap()
                    },
                    type = e.s("evaluation_type")?.toIntOrNull() ?: Evaluation.NORMALE,
                )
            }
            Module(m.s("id") ?: m.s("moduleimpl_id"), code, m.s("titre") ?: code, list, sae)
        }.toList()
    }

    private val REPART_KEYS = listOf(
        "repartition", "répartition", "repartition_notes", "histogramme", "histogram", "histo",
        "distribution", "notes_promo", "notes_groupe", "notes",
    )

    private fun repartition(e: JSONObject): List<Int>? {
        val noteObj = e.optJSONObject("note")
        for (k in REPART_KEYS) {
            val src = e.opt(k).takeIf { it != null && it != JSONObject.NULL } ?: noteObj?.opt(k)
            val bins = src?.let { toBins(it) }
            if (bins != null && bins.sum() > 0) return bins
        }
        return null
    }

    private fun idx(v: Double) = v.toInt().coerceIn(0, 19)

    private fun toBins(src: Any): List<Int>? {
        val bins = IntArray(20)
        when (src) {
            is JSONArray -> {
                if (src.length() == 0) return null
                val first = src.opt(0)
                if (first is JSONObject) {
                    for (i in 0 until src.length()) {
                        val o = src.optJSONObject(i) ?: continue
                        val start = (o.s("min") ?: o.s("borne_inf") ?: o.s("debut") ?: o.s("note") ?: o.s("valeur")
                            ?: o.s("label")?.let { Regex("""-?\d+([.,]\d+)?""").find(it)?.value }).toD() ?: continue
                        val n = (o.s("nb") ?: o.s("count") ?: o.s("effectif") ?: o.s("n") ?: o.s("nombre")).toD() ?: 1.0
                        bins[idx(start)] += n.toInt()
                    }
                } else {
                    val values = (0 until src.length()).mapNotNull { src.opt(it).str().toD() }
                    if (values.isEmpty()) return null
                    val allInts = values.all { it == Math.floor(it) && it >= 0 }
                    if (allInts && (values.size == 20 || values.size == 21)) {
                        values.forEachIndexed { i, c -> bins[i.coerceAtMost(19)] += c.toInt() }
                    } else {
                        values.forEach { bins[idx(it)]++ }
                    }
                }
            }
            is JSONObject -> {
                for (k in src.keys()) {
                    val start = Regex("""-?\d+([.,]\d+)?""").find(k)?.value.toD() ?: continue
                    val n = src.opt(k).str().toD() ?: continue
                    bins[idx(start)] += n.toInt()
                }
            }
            else -> return null
        }
        return bins.toList()
    }

    private fun parseAbs(src: Any?): List<Absence> = when (src) {
        is JSONArray -> (0 until src.length()).mapNotNull { i -> src.optJSONObject(i)?.let { absence(it, null) } }
        is JSONObject -> src.keys().asSequence().flatMap { k ->
            when (val v = src.opt(k)) {
                is JSONArray -> (0 until v.length()).mapNotNull { i -> v.optJSONObject(i)?.let { absence(it, k) } }.asSequence()
                is JSONObject -> listOfNotNull(absence(v, k)).asSequence()
                else -> emptySequence()
            }
        }.toList()
        else -> emptyList()
    }.filterNot { it.statut?.contains("present", true) == true || it.statut?.contains("présent", true) == true }

    private fun absence(o: JSONObject, keyDate: String?): Absence? {
        val dateRaw = o.s("date") ?: o.s("date_debut") ?: o.s("dateDebut") ?: o.s("jour")
            ?: keyDate?.takeIf { Regex("""^\d{4}-\d{2}-\d{2}""").containsMatchIn(it) }
        val statut = o.s("statut") ?: o.s("etat") ?: o.s("type")
        if (dateRaw == null && statut == null) return null
        val debut = o.s("debut") ?: o.s("heure_debut") ?: isoTime(o.s("date_debut"))
        val fin = o.s("fin") ?: o.s("heure_fin") ?: isoTime(o.s("date_fin"))
        val justif = when (val j = o.opt("justifie") ?: o.opt("est_just") ?: o.opt("justifiee") ?: o.opt("justif")) {
            is Boolean -> j
            is Number -> j.toInt() != 0
            is String -> j.equals("true", true) || j == "1" || j.equals("oui", true)
            else -> false
        }
        val matiere = o.s("matiereComplet") ?: o.s("matiere") ?: o.s("module") ?: o.s("titre_module")
            ?: o.s("ressource") ?: o.s("desc") ?: o.s("description")
        return Absence(
            date = dateRaw?.take(10),
            debut = fmtHour(debut),
            fin = fmtHour(fin),
            matiere = matiere,
            statut = statut,
            justifie = justif,
            enseignant = o.s("enseignant")?.takeUnless { it.equals("Non défini", true) },
            sortKey = (dateRaw?.take(10) ?: "") + " " + minutes(debut).toString().padStart(4, '0'),
        )
    }

    private const val SPORT_UE = "1"

    private fun minutes(v: String?): Int {
        v.toD()?.let { return (it * 60).toInt() }
        val m = Regex("""(\d{1,2})\s*[:hH]\s*(\d{2})?""").find(v ?: "") ?: return 0
        return m.groupValues[1].toInt() * 60 + (m.groupValues[2].toIntOrNull() ?: 0)
    }

    private fun isoTime(v: String?): String? =
        v?.let { Regex("""T(\d{2}):(\d{2})""").find(it) }?.let { "${it.groupValues[1]}:${it.groupValues[2]}" }

    fun fmtHour(v: String?): String? {
        if (v == null) return null
        v.toD()?.let { d ->
            val h = d.toInt()
            val m = Math.round((d - h) * 60).toInt()
            return if (m == 0) "${h}h" else "${h}h" + m.toString().padStart(2, '0')
        }
        Regex("""^(\d{1,2}):(\d{2})""").find(v)?.let {
            val h = it.groupValues[1].toInt()
            val m = it.groupValues[2]
            return if (m == "00") "${h}h" else "${h}h$m"
        }
        return v
    }
}
