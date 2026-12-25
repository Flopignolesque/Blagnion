package fr.scodocprime.app.edt

import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONException

class FlopError(val kind: Kind, val status: Int? = null) : Exception("flopEDT ${kind.name.lowercase()} error${status?.let { " ($it)" } ?: ""}") {
    enum class Kind { Network, Http, Parse }
}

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

data class Stored<T>(val at: Long, val value: T)

class FlopClient(
    private val fetcher: Fetcher,
    private val offlineDir: File,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private class Entry(val at: Long, val value: Any)

    private val memory = ConcurrentHashMap<String, Entry>()
    private val stale = ConcurrentHashMap<String, Long>()
    private val fetched = ConcurrentHashMap<String, Long>()
    private val locks = ConcurrentHashMap<String, Mutex>()

    fun clearMemory() {
        memory.clear()
        stale.clear()
    }

    fun offlineSince(path: String): Long? = stale[path]

    fun fetchedAt(dept: String, week: IsoWeek): Long? = scheduledCoursesPath(dept, week).let { fetched[it] ?: readStored(it)?.first }

    private fun api(path: String, vararg params: Pair<String, Any>): String =
        "/$FLOP_LANG/api/$path?" + params.joinToString("&") { (k, v) -> "$k=${URLEncoder.encode(v.toString(), "UTF-8")}" }

    fun scheduledCoursesPath(dept: String, week: IsoWeek): String =
        api("fetch/scheduledcourses/", "dept" to dept, "week" to week.week, "year" to week.year, "work_copy" to 0)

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

    @Synchronized
    private fun writeStored(path: String, body: String) {
        runCatching {
            offlineDir.mkdirs()
            val target = fileFor(path)
            val others = offlineDir.listFiles().orEmpty().filter { it.isFile && it != target }.sortedBy { savedAt(it) }
            others.take(maxOf(0, others.size - MAX_STORED + 1)).forEach { it.delete() }
            val tmp = File(offlineDir, target.name + ".tmp")
            tmp.writeText("${clock()}\n${if (TUTORS in path) tutorsToKeep(body) else body}")
            if (!tmp.renameTo(target)) { target.delete(); tmp.renameTo(target) }
        }
    }

    private fun requestWithCopy(url: String, path: String): String = try {
        fetcher.get(url).also { stale.remove(path) }
    } catch (e: FlopError) {
        val copy = if (persisted(path)) readStored(path) else null
        if (copy == null) throw e
        stale[path] = copy.first
        copy.second
    }

    private fun <T> parseOrFail(body: String, parse: (String) -> T): T = try { parse(body) } catch (e: JSONException) {
        throw FlopError(FlopError.Kind.Parse)
    } catch (e: RuntimeException) {
        throw FlopError(FlopError.Kind.Parse)
    }

    private suspend fun <T : Any> stored(path: String, parse: (String) -> T): Stored<T>? = withContext(Dispatchers.IO) {
        val (at, body) = readStored(path) ?: return@withContext null
        try { Stored(at, parseOrFail(body, parse)) } catch (e: FlopError) { null }
    }

    suspend fun storedCourses(dept: String, week: IsoWeek): Stored<List<Course>>? {
        val durations = stored(constraintsPath(dept)) { parseConstraints(it) }?.value ?: emptyMap()
        return stored(scheduledCoursesPath(dept, week)) { normalizeCourses(it, dept, week, durations) }
    }

    suspend fun storedGroupIndex(dept: String): GroupIndex? {
        val transversal = stored(transversalPath(dept)) { it }?.value
        return stored(treePath(dept)) { buildGroupIndex(it, transversal) }?.value
    }

    suspend fun storedTutors(dept: String): List<Tutor> = stored(tutorsPath(dept)) { parseTutors(it) }?.value ?: emptyList()

    private fun constraintsPath(dept: String) = api("fetch/constraints/", "dept" to dept)
    private fun treePath(dept: String) = api("groups/structural/tree/", "dept" to dept)
    private fun transversalPath(dept: String) = api("groups/transversal/", "dept" to dept)
    private fun tutorsPath(dept: String) = api("user/tutor/", "dept" to dept)

    @Suppress("UNCHECKED_CAST")
    private suspend fun <T : Any> cached(path: String, url: String = FLOP_BASE + path, parse: (String) -> T): T = withContext(Dispatchers.IO) {
        locks.getOrPut(url) { Mutex() }.withLock {
            memory[url]?.let { if (clock() - it.at < CACHE_TTL_MS) return@withContext it.value as T }
            val body = requestWithCopy(url, path)
            val value = try { parseOrFail(body, parse) } catch (e: FlopError) {
                val copy = (if (persisted(path) && !stale.containsKey(path)) readStored(path) else null) ?: throw e
                stale[path] = copy.first
                parseOrFail(copy.second, parse)
            }
            if (stale.containsKey(path)) {
                memory.remove(url)
            } else {
                if (persisted(path)) writeStored(path, body)
                memory[url] = Entry(clock(), value)
                fetched[path] = clock()
            }
            value
        }
    }

    suspend fun constraints(dept: String): Map<String, Int> = cached(constraintsPath(dept)) { parseConstraints(it) }

    suspend fun courses(dept: String, week: IsoWeek): List<Course> {
        val durations = try { constraints(dept) } catch (e: FlopError) { emptyMap() }
        return cached(scheduledCoursesPath(dept, week)) { normalizeCourses(it, dept, week, durations) }
    }

    suspend fun groupIndex(dept: String): GroupIndex {
        val tree = cached(treePath(dept)) { it.also { s -> org.json.JSONArray(s) } }
        val transversal = try { cached(transversalPath(dept)) { it.also { s -> org.json.JSONArray(s) } } } catch (e: FlopError) { null }
        return withContext(Dispatchers.Default) { buildGroupIndex(tree, transversal) }
    }

    suspend fun tutors(dept: String): List<Tutor> = cached(tutorsPath(dept)) { parseTutors(it) }

    suspend fun modules(dept: String): List<ModuleInfo> =
        cached("/$FLOP_LANG/edt/${URLEncoder.encode(dept, "UTF-8")}/fetch_all_modules_with_desc") { parseModules(it) }

    suspend fun rooms(dept: String): Rooms = cached(api("rooms/all/", "dept" to dept)) { parseRooms(it) }

    suspend fun roomsSharing(id: String, depts: List<String>): Set<String> = coroutineScope {
        depts.map { d -> async { try { roomsSharing(id, rooms(d).groups) } catch (e: FlopError) { setOf(id) } } }.awaitAll().flatten().toSet()
    }

    suspend fun departments(): List<Department> = try {
        cached("/") { parseDepartments(it) }.ifEmpty { FALLBACK_DEPARTMENTS }
    } catch (e: FlopError) {
        FALLBACK_DEPARTMENTS
    }

    suspend fun departmentsOf(t: Target, dept: String): List<String> = departmentsForTarget(
        t, dept,
        tutors = if (t is Target.Tutor) try { tutors(dept) } catch (e: FlopError) { emptyList() } else emptyList(),
        all = if (t is Target.Room) departments() else emptyList(),
    )

    suspend fun icsLinks(dept: String): IcsLinks = cached("/$FLOP_LANG/ics/${URLEncoder.encode(dept, "UTF-8")}/") { parseIcsLinks(it) }

    suspend fun crousMenu(): List<DayMenu> = try {
        val all = cached(MENU_PATH, CROUS_URL) { parseCrousMenu(it) }
        if (offlineSince(MENU_PATH) == null) all else all.filter { it.date >= Instant.ofEpochMilli(clock()).atZone(ZoneId.systemDefault()).toLocalDate() }
    } catch (e: FlopError) {
        emptyList()
    }

    companion object {
        const val CACHE_TTL_MS = 5 * 60_000L
        const val MAX_STORED = 60
        private const val MENU_PATH = "crous:menu"
        private const val TUTORS = "/api/user/tutor/"
        private val PERSISTED = listOf(
            "/api/fetch/scheduledcourses/",
            "/api/fetch/constraints/",
            "/api/groups/structural/tree/",
            "/api/groups/transversal/",
            TUTORS,
            "/api/rooms/all/",
            MENU_PATH,
        )
    }
}
