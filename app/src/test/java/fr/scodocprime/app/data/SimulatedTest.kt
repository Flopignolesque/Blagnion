package fr.scodocprime.app.data

import org.json.JSONObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SimulatedTest {
    private fun releve(second: String) = Parser.releve(
        JSONObject("""{"ressources":{"R101":{"evaluations":[{"id":1,"note":{"value":"8"}},{"id":2,"note":{"value":"$second"}},{"id":3,"note":{"value":"~"}}]}}}"""),
    )

    @Test fun aTriedNoteReplacesOnlyTheOtherTriedNotes() {
        val s = Simulated().put("R101|1", 12.0, real = true).tryOut(listOf("R101|2", "R101|3"), 9.0)
        assertEquals(mapOf("R101|1" to 12.0), s.typed)
        assertEquals(mapOf("R101|1" to 12.0, "R101|3" to 15.0), s.tryOut(listOf("R101|3"), 15.0).notes)
        assertEquals(setOf("R101|3"), s.put("R101|2", 10.0, real = false).tried)
        assertTrue(s.remove(s.notes.keys).isEmpty)
    }

    @Test fun theRealNoteWinsExceptWhenTheStudentReplacedItOnPurpose() {
        val s = Simulated().put("R101|1", 12.0, real = true).put("R101|2", 14.0, real = false).put("R101|3", 10.0, real = false).put("R999|1", 3.0, real = false)
        assertEquals(setOf("R101|1", "R101|2", "R101|3"), s.keptFor(releve("~")).notes.keys)
        assertEquals(setOf("R101|1", "R101|3"), s.keptFor(releve("11")).notes.keys)
    }

    @Test fun savedThenReadBack() {
        val s = Simulated().put("R101|1", 12.5, real = true).tryOut(listOf("R101|2"), 9.0)
        assertEquals(s, Simulated.parse(s.toJson()))
        assertEquals(Simulated(), Simulated.parse(null))
        assertEquals(Simulated(), Simulated.parse("pas du json"))
        assertEquals(setOf("a"), Simulated.parse("""{"a":{"n":10},"b":{"n":25},"c":{"n":"NaN"},"d":3}""").notes.keys)
    }
}
