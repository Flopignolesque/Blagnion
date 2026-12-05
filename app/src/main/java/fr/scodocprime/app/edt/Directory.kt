package fr.scodocprime.app.edt

import org.json.JSONArray
import org.json.JSONObject
import java.text.Collator
import java.util.Locale

const val FLOP_BASE = "https://flopedt.iut-blagnac.fr"
const val FLOP_LANG = "fr"

data class Department(val code: String, val name: String)

val FALLBACK_DEPARTMENTS = listOf(
    Department("INFO", "Informatique"),
    Department("CS", "Carrières Sociales"),
    Department("GIM", "Génie Industriel et Maintenance"),
    Department("RT", "Réseaux et Télécommunications"),
    Department("LPMA", "LP Maintenance Aéronautique"),
)

private val DEPT_RE = Regex("""goTo\('/[a-z]{2}/edt/([^/']+)/'\);?"\s*>\s*([^<]+?)\s*<""")

fun parseDepartments(homeHtml: String): List<Department> {
    val out = mutableListOf<Department>()
    for (m in DEPT_RE.findAll(homeHtml)) {
        val code = m.groupValues[1]
        if (out.none { it.code == code }) out += Department(code, decodeEntities(m.groupValues[2]))
    }
    return out
}

fun decodeEntities(s: String): String = s
    .replace(Regex("&#(\\d+);")) { it.groupValues[1].toInt().toChar().toString() }
    .replace("&quot;", "\"")
    .replace(Regex("&#x27;|&apos;"), "'")
    .replace("&lt;", "<")
    .replace("&gt;", ">")
    .replace("&amp;", "&")

/** Enseignant (l'adresse mail renvoyée par flopEDT n'est jamais gardée). */
data class Tutor(val username: String, val firstName: String, val lastName: String, val departments: List<String>)

fun parseTutors(json: String): List<Tutor> {
    val arr = JSONArray(json)
    return (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        val deps = o.optJSONArray("departments") ?: JSONArray()
        Tutor(
            o.getString("username"), o.optString("first_name", ""), o.optString("last_name", ""),
            (0 until deps.length()).mapNotNull { deps.optJSONObject(it)?.optString("abbrev")?.takeIf { a -> a.isNotEmpty() } },
        )
    }
}

fun tutorName(t: Tutor?, fallback: String): String =
    t?.let { "${it.firstName} ${it.lastName}".trim() }?.takeIf { it.isNotEmpty() } ?: fallback

data class ModuleInfo(val abbrev: String, val name: String, val promo: String)

fun parseModules(json: String): List<ModuleInfo> {
    val arr = JSONArray(json)
    return (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        ModuleInfo(o.getString("abbrev"), o.optString("name", ""), o.optString("promo", ""))
    }
}

fun parseRooms(json: String): List<String> {
    val types = JSONObject(json).optJSONObject("roomtypes") ?: return emptyList()
    val all = LinkedHashSet<String>()
    for (k in types.keys()) types.optJSONArray(k)?.let { a -> for (i in 0 until a.length()) all += a.getString(i) }
    val coll = Collator.getInstance(Locale.FRENCH)
    return all.sortedWith { a, b -> coll.compare(a, b) }
}

data class IcsLinks(val groups: Map<String, String>, val tutors: Map<String, String>, val rooms: Map<String, String>)

private val LINK_RE = Regex("""href="(/[a-z]{2}/ics/[^/"]+/(structural_group|tutor|room)/\d+\.ics)"\s*>\s*Copier ce lien - ([^<]+?)\s*<""")

/** Liens iCal de la page « ics » d'un département ; un nom ambigu (présent deux fois) n'a pas de lien. */
fun parseIcsLinks(html: String): IcsLinks {
    val maps = mapOf("structural_group" to LinkedHashMap<String, String>(), "tutor" to LinkedHashMap(), "room" to LinkedHashMap())
    val ambiguous = HashSet<String>()
    for (m in LINK_RE.findAll(html)) {
        val (href, kind, rawName) = m.destructured
        val name = decodeEntities(rawName)
        val map = maps.getValue(kind)
        val tag = "$kind|$name"
        if (name in map || tag in ambiguous) {
            map.remove(name); ambiguous += tag
            continue
        }
        map[name] = FLOP_BASE + href
    }
    return IcsLinks(maps.getValue("structural_group"), maps.getValue("tutor"), maps.getValue("room"))
}

private val MARKS = Regex("\\p{M}+")

/** Pour la recherche : sans accents, en minuscules, sans espaces autour. */
fun foldSearch(s: String): String = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replace(MARKS, "").lowercase().trim()
