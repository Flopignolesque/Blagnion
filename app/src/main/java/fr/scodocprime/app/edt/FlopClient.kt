package fr.scodocprime.app.edt

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

class FlopError(val kind: Kind, val status: Int? = null) : Exception("flopEDT ${kind.name.lowercase()} error${status?.let { " ($it)" } ?: ""}") {
    enum class Kind { Network, Http, Parse }
}

/** Lit une URL et renvoie le corps ; lève [FlopError]. */
fun interface Fetcher {
    fun get(url: String): String
}

object HttpFetcher : Fetcher {
    override fun get(url: String): String {
        val conn = try {
            (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 15_000
                setRequestProperty("User-Agent", "Blagnion")
            }
        } catch (e: IOException) {
            throw FlopError(FlopError.Kind.Network)
        }
        try {
            val code = try { conn.responseCode } catch (e: IOException) { throw FlopError(FlopError.Kind.Network) }
            if (code !in 200..299) throw FlopError(FlopError.Kind.Http, code)
            return try { conn.inputStream.bufferedReader().use { it.readText() } } catch (e: IOException) { throw FlopError(FlopError.Kind.Network) }
        } finally {
            conn.disconnect()
        }
    }
}

/**
 * Client flopEDT (portage de betterflop/src/api/client.ts + flop.ts) :
 * cache mémoire de 5 min par URL, et copie hors ligne des données d'emploi du temps
 * servie seulement quand le réseau est injoignable.
 */
class FlopClient(
    private val fetcher: Fetcher,
    private val offlineDir: File,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private class Entry(val at: Long, val value: Any)

    private val memory = ConcurrentHashMap<String, Entry>()
    private val stale = ConcurrentHashMap<String, Long>()

    fun clearMemory() {
        memory.clear()
        stale.clear()
    }

    /** Si les données de `path` viennent de la copie hors ligne : la date où elle a été enregistrée. */
    fun offlineSince(path: String): Long? = stale[path]

    private fun api(path: String, vararg params: Pair<String, Any>): String =
        "/$FLOP_LANG/api/$path?" + params.joinToString("&") { (k, v) -> "$k=${URLEncoder.encode(v.toString(), "UTF-8")}" }

    fun scheduledCoursesPath(dept: String, week: IsoWeek): String =
        api("fetch/scheduledcourses/", "dept" to dept, "week" to week.week, "year" to week.year, "work_copy" to 0)

    // ---------- copie hors ligne ----------

    private fun persisted(path: String) = PERSISTED.any { it in path }

    private fun fileFor(path: String): File {
        val hex = MessageDigest.getInstance("SHA-256").digest(path.toByteArray()).joinToString("") { "%02x".format(it) }
        return File(offlineDir, hex)
    }

    private fun savedAt(f: File): Long = runCatching { f.bufferedReader().use { it.readLine() }.toLong() }.getOrDefault(0L)

    private fun readStored(path: String): Pair<Long, String>? = runCatching {
        val f = fileFor(path)
        if (!f.exists()) return null
        val text = f.readText()
        val nl = text.indexOf('\n')
        text.substring(0, nl).toLong() to text.substring(nl + 1)
    }.getOrNull()

    private fun writeStored(path: String, body: String) {
        runCatching {
            offlineDir.mkdirs()
            val target = fileFor(path)
            val others = offlineDir.listFiles().orEmpty().filter { it.isFile && it != target }.sortedBy { savedAt(it) }
            others.take(maxOf(0, others.size - MAX_STORED + 1)).forEach { it.delete() }
            val tmp = File(offlineDir, target.name + ".tmp")
            tmp.writeText("${clock()}\n$body")
            if (!tmp.renameTo(target)) { target.delete(); tmp.renameTo(target) }
        }
    }

    // ---------- requêtes ----------

    private fun requestWithCopy(url: String, path: String): String = try {
        fetcher.get(url).also { stale.remove(path) }
    } catch (e: FlopError) {
        val copy = if (e.kind == FlopError.Kind.Network && persisted(path)) readStored(path) else null
        if (copy == null) throw e
        stale[path] = copy.first
        copy.second
    }

    @Suppress("UNCHECKED_CAST")
    private suspend fun <T : Any> cached(path: String, url: String = FLOP_BASE + path, parse: (String) -> T): T = withContext(Dispatchers.IO) {
        memory[url]?.let { if (clock() - it.at < CACHE_TTL_MS) return@withContext it.value as T }
        val body = requestWithCopy(url, path)
        val value = try { parse(body) } catch (e: JSONException) { throw FlopError(FlopError.Kind.Parse) } catch (e: RuntimeException) {
            if (e is FlopError) throw e else throw FlopError(FlopError.Kind.Parse)
        }
        if (stale.containsKey(path)) {
            memory.remove(url) // on retentera le réseau la prochaine fois
        } else {
            if (persisted(path)) writeStored(path, body)
            memory[url] = Entry(clock(), value)
        }
        value
    }

    // ---------- données ----------

    suspend fun constraints(dept: String): Map<String, Int> = cached(api("fetch/constraints/", "dept" to dept)) { parseConstraints(it) }

    suspend fun courses(dept: String, week: IsoWeek): List<Course> {
        val durations = try { constraints(dept) } catch (e: FlopError) { emptyMap() }
        return cached(scheduledCoursesPath(dept, week)) { normalizeCourses(it, dept, week, durations) }
    }

    suspend fun groupIndex(dept: String): GroupIndex {
        val tree = cached(api("groups/structural/tree/", "dept" to dept)) { it.also { s -> org.json.JSONArray(s) } }
        val transversal = try { cached(api("groups/transversal/", "dept" to dept)) { it.also { s -> org.json.JSONArray(s) } } } catch (e: FlopError) { null }
        return withContext(Dispatchers.Default) { buildGroupIndex(tree, transversal) }
    }

    suspend fun tutors(dept: String): List<Tutor> = cached(api("user/tutor/", "dept" to dept)) { parseTutors(it) }

    suspend fun modules(dept: String): List<ModuleInfo> =
        cached("/$FLOP_LANG/edt/${URLEncoder.encode(dept, "UTF-8")}/fetch_all_modules_with_desc") { parseModules(it) }

    suspend fun rooms(dept: String): List<String> = cached(api("rooms/all/", "dept" to dept)) { parseRooms(it) }

    suspend fun departments(): List<Department> = try {
        cached("/") { parseDepartments(it) }.ifEmpty { FALLBACK_DEPARTMENTS }
    } catch (e: FlopError) {
        FALLBACK_DEPARTMENTS
    }

    suspend fun icsLinks(dept: String): IcsLinks = cached("/$FLOP_LANG/ics/${URLEncoder.encode(dept, "UTF-8")}/") { parseIcsLinks(it) }

    /** Menu du Resto U' de Blagnac ; vide en cas de souci (la carte est un bonus). */
    suspend fun crousMenu(): List<DayMenu> = try {
        cached("crous:menu", CROUS_URL) { parseCrousMenu(it) }
    } catch (e: FlopError) {
        emptyList()
    }

    companion object {
        const val CACHE_TTL_MS = 5 * 60_000L
        const val MAX_STORED = 40
        private val PERSISTED = listOf(
            "/api/fetch/scheduledcourses/",
            "/api/fetch/constraints/",
            "/api/groups/structural/tree/",
            "/api/groups/transversal/",
            "/api/user/tutor/",
        )
    }
}
