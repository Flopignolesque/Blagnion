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

fun tutorsToKeep(json: String): String = JSONArray(json).let { all ->
    JSONArray((0 until all.length()).map { JSONObject(all.getJSONObject(it), arrayOf("username", "first_name", "last_name", "departments")) }).toString()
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

data class Rooms(val names: List<String>, val groups: Map<String, List<String>>)

fun parseRooms(json: String): Rooms {
    val root = JSONObject(json)
    fun lists(key: String): Map<String, List<String>> {
        val o = root.optJSONObject(key) ?: return emptyMap()
        return o.keys().asSequence().associateWith { k -> o.optJSONArray(k)?.let { a -> List(a.length()) { a.getString(it) } } ?: emptyList() }
    }
    val coll = Collator.getInstance(Locale.FRENCH)
    return Rooms(lists("roomtypes").values.flatten().distinct().sortedWith { a, b -> coll.compare(a, b) }, lists("roomgroups"))
}

fun roomsSharing(id: String, groups: Map<String, List<String>>): Set<String> {
    val mine = groups[id].orEmpty().toSet() + id
    return mine + groups.filterValues { g -> g.any { it in mine } }.keys
}

data class IcsLinks(val groups: Map<String, String>, val tutors: Map<String, String>, val rooms: Map<String, String>)

private val LINK_RE = Regex("""href="(/[a-z]{2}/ics/[^/"]+/(structural_group|tutor|room)/\d+\.ics)"\s*>\s*Copier ce lien - ([^<]+?)\s*<""")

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

fun foldSearch(s: String): String = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replace(MARKS, "").lowercase().trim()
