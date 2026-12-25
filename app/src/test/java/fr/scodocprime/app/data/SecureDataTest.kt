package fr.scodocprime.app.data

import android.content.Context
import fr.scodocprime.app.fake.FakeKeyStore
import org.json.JSONObject
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class SecureDataTest {
    private val app = RuntimeEnvironment.getApplication()
    private val prefs = Prefs(app)
    private val raw = app.getSharedPreferences("scodocprime", Context.MODE_PRIVATE)

    @Before fun setUp() = FakeKeyStore.install()
    @After fun tearDown() = FakeKeyStore.remove()

    private fun json(vararg notes: String, name: String = "Alice") = JSONObject(
        """{"etudiant":{"nomprenom":"$name"},"ressources":{"R101":{"id":"1","titre":"Réseaux","evaluations":[${
            notes.mapIndexed { i, n -> """{"id":"$i","description":"DS$i","note":{"value":"$n"}}""" }.joinToString(",")
        }]}}}""",
    )

    private fun store(json: JSONObject, seen: Boolean = false) = Tracker.store(prefs, "900", json, Parser.releve(json), seenByUser = seen)

    @Test fun theFirstReportAnnouncesNothingThenEachChangeOnce() {
        store(json("12", "~"))
        assertEquals(emptyList(), prefs.events())
        store(json("12", "15"))
        store(json("12", "15"))
        assertEquals(listOf("R101|1" to false), prefs.events().map { it.key to it.changed })
        store(json("13", "15"))
        assertEquals(listOf("R101|0" to true, "R101|1" to false), prefs.events().map { it.key to it.changed })
    }

    @Test fun aNoteHiddenThenShownAgainIsNotNew() {
        store(json("12", "15"))
        store(json())
        store(json("12", "15"))
        assertEquals(emptyList(), prefs.events())
        store(json("12", "16"))
        assertEquals(listOf("R101|1" to true), prefs.events().map { it.key to it.changed })
    }

    @Test fun aLockedKeystoreNeverLosesOrInventsNotes() {
        store(json("12", "~"))
        FakeKeyStore.failures = 1000
        store(json("12", "15"))
        FakeKeyStore.failures = 0
        assertEquals(emptyList(), prefs.events())
        store(json("12", "15"))
        assertEquals(listOf("R101|1"), prefs.events().map { it.key })
    }

    @Test fun anotherStudentsNotesAreErased() {
        store(json("12"))
        prefs.examLinks = mapOf("a" to "R101")
        assertTrue(store(json("12")))
        assertFalse(store(json("4", name = "Bob")))
        assertEquals(emptyList(), prefs.events())
        assertEquals(emptyMap(), prefs.examLinks)
        assertEquals(mapOf("R101|0" to "4"), prefs.snapshot("900"))
    }

    @Test fun nothingPersonalIsWrittenAfterSigningOut() {
        prefs.loggedOut = true
        store(json("12"))
        prefs.account = "alice"
        prefs.saveSimulated("900", Simulated(mapOf("R101|0" to 10.0)))
        assertEquals(setOf("loggedOut"), raw.all.keys.filterNot { it.startsWith("seen_") }.toSet())
    }

    @Test fun oldClearTextIsSealedAndAValueCannotBeMoved() {
        raw.edit().putString("cache_rel_900", json("12").toString()).putString("snap_900", """{"R101|0":"12"}""").commit()
        prefs.sealPersonal()
        assertTrue(raw.getString("cache_rel_900", null)!!.startsWith("s1:"))
        assertEquals("Alice", prefs.cachedReleve("900")?.let { Parser.releve(JSONObject(it)).nom })
        raw.edit().putString("cache_rel_950", raw.getString("cache_rel_900", null)).commit()
        assertNull(prefs.cachedReleve("950"))
        assertEquals(mapOf("R101|0" to "12"), prefs.snapshot("900"))
    }

    @Test fun erasingKeepsTheSettings() {
        store(json("12"))
        CredentialStore(prefs).save(Credentials("alice", "secret"))
        prefs.activeTheme = "cosmos"
        prefs.edtGroup = "1A"
        prefs.wipePersonal(keepUser = true)
        assertEquals("alice", CredentialStore(prefs).user())
        assertNull(CredentialStore(prefs).load())
        assertNull(prefs.snapshot("900"))
        assertEquals("cosmos" to "1A", prefs.activeTheme to prefs.edtGroup)
    }
}
