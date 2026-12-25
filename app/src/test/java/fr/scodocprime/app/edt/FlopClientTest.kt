package fr.scodocprime.app.edt

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FlopClientTest {
    private val w48 = IsoWeek(2026, 48)

    private class FakeFetcher : Fetcher {
        var calls = 0
        var fail: FlopError? = null
        override fun get(url: String): String {
            calls++
            fail?.let { throw it }
            return when {
                "scheduledcourses" in url -> fixture("sc-RT-2026-48.json")
                "constraints" in url -> fixture("constraints-RT.json")
                "structural/tree" in url -> fixture("tree-RT.json")
                "transversal" in url -> fixture("transversal-RT.json")
                "rooms/all" in url -> fixture("rooms-RT.json")
                "crous" in url -> fixture("crous-blagnac.html")
                "user/tutor" in url -> """[{"username":"AB","first_name":"Ada","last_name":"Bel","email":"ada@exemple.fr","departments":[{"id":1,"abbrev":"RT"}]}]"""
                else -> throw FlopError(FlopError.Kind.Http, 404)
            }
        }
    }

    private var now = 1_764_000_000_000L
    private val dir: File = Files.createTempDirectory("flop").toFile()
    private val fake = FakeFetcher()
    private val client = FlopClient(fake, dir) { now }

    @Test
    fun theirMailsAreNeverKept() = runTest {
        val tutors = client.tutors("RT")
        assertEquals(tutors, client.storedTutors("RT"))
        assertTrue(dir.walk().filter { it.isFile }.none { '@' in it.readText() })
    }

    @Test
    fun secondCallWithinTtlUsesMemory() = runTest {
        client.rooms("RT")
        now += 4 * 60_000
        client.rooms("RT")
        assertEquals(1, fake.calls)
        now += 2 * 60_000
        client.rooms("RT")
        assertEquals(2, fake.calls)
    }

    @Test
    fun networkErrorServesOfflineCopy() = runTest {
        val savedAt = now
        val first = client.courses("RT", w48)
        assertNull(client.offlineSince(client.scheduledCoursesPath("RT", w48)))
        client.clearMemory()
        now += 3_600_000
        fake.fail = FlopError(FlopError.Kind.Network)
        assertEquals(first, client.courses("RT", w48))
        assertEquals(savedAt, client.offlineSince(client.scheduledCoursesPath("RT", w48)))
    }

    @Test
    fun networkErrorWithoutCopyThrows() = runTest {
        fake.fail = FlopError(FlopError.Kind.Network)
        val e = assertFailsWith<FlopError> { client.groupIndex("RT") }
        assertEquals(FlopError.Kind.Network, e.kind)
    }

    @Test
    fun brokenServerServesTheSavedCopy() = runTest {
        val savedAt = now
        val first = client.courses("RT", w48)
        client.clearMemory()
        now += 3_600_000
        fake.fail = FlopError(FlopError.Kind.Http, 500)
        assertEquals(first, client.courses("RT", w48))
        assertEquals(savedAt, client.offlineSince(client.scheduledCoursesPath("RT", w48)))
        val garbage = FlopClient({ "<html>maintenance</html>" }, dir) { now }
        assertEquals(first, garbage.courses("RT", w48))
        assertEquals(savedAt, garbage.offlineSince(garbage.scheduledCoursesPath("RT", w48)))
    }

    @Test
    fun savedCopyIsReadableWithoutNetworkAfterRestart() = runTest {
        val first = client.courses("RT", w48)
        val index = client.groupIndex("RT")
        val restarted = FlopClient({ throw AssertionError("réseau appelé") }, dir) { now }
        assertEquals(Stored(now, first), restarted.storedCourses("RT", w48))
        assertEquals(index.nodes.keys, restarted.storedGroupIndex("RT")!!.nodes.keys)
        assertNull(restarted.storedCourses("RT", IsoWeek(2026, 49)))
        assertEquals(now, restarted.fetchedAt("RT", w48))
    }

    @Test
    fun simultaneousRequestsAreSentOnce() = runTest {
        val calls = java.util.concurrent.atomic.AtomicInteger()
        val slow = FlopClient({ url ->
            if ("scheduledcourses" in url) calls.incrementAndGet()
            Thread.sleep(30)
            if ("constraints" in url) fixture("constraints-RT.json") else fixture("sc-RT-2026-48.json")
        }, dir) { now }
        coroutineScope { repeat(8) { launch(Dispatchers.IO) { slow.courses("RT", w48) } } }
        assertEquals(1, calls.get())
        assertEquals(now, slow.fetchedAt("RT", w48))
    }

    @Test
    fun successAfterAFailureClearsTheOfflineMark() = runTest {
        client.courses("RT", w48)
        client.clearMemory()
        fake.fail = FlopError(FlopError.Kind.Network)
        client.courses("RT", w48)
        fake.fail = null
        now += 60_000
        client.clearMemory()
        client.courses("RT", w48)
        assertNull(client.offlineSince(client.scheduledCoursesPath("RT", w48)))
        assertEquals(now, client.fetchedAt("RT", w48))
    }

    @Test
    fun keepsAtMost60Copies() = runTest {
        var w = IsoWeek(2025, 40)
        repeat(65) {
            now += 1000
            client.courses("RT", w)
            w = addWeeks(w, 1)
        }
        assertEquals(60, dir.listFiles()!!.size)
    }

    @Test
    fun crousFailureIsEmpty() = runTest {
        fake.fail = FlopError(FlopError.Kind.Network)
        assertEquals(emptyList(), client.crousMenu())
    }

    @Test
    fun menuOfTheComingDaysStaysReadableOffline() = runTest {
        now = java.time.LocalDate.of(2026, 11, 25).atTime(12, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        assertEquals(3, client.crousMenu().size)
        client.clearMemory()
        fake.fail = FlopError(FlopError.Kind.Network)
        now += 86_400_000L
        assertEquals(listOf(26, 27), client.crousMenu().map { it.date.dayOfMonth })
        now += 7 * 86_400_000L
        assertEquals(emptyList(), client.crousMenu())
    }

    @Test
    fun constraintsFailureFallsBackToDefaultDuration() = runTest {
        val f = Fetcher { url -> if ("constraints" in url) throw FlopError(FlopError.Kind.Http, 500) else fixture("sc-RT-2026-48.json") }
        val cs = FlopClient(f, dir) { now }.courses("RT", w48)
        assertTrue(cs.all { it.end - it.start == DEFAULT_DURATION })
    }

    @Test
    fun scheduledCoursesPathFormat() {
        assertEquals("/fr/api/fetch/scheduledcourses/?dept=RT&week=48&year=2026&work_copy=0", client.scheduledCoursesPath("RT", w48))
    }
}
