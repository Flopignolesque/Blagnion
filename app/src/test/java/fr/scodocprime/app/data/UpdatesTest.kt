package fr.scodocprime.app.data

import java.io.ByteArrayOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UpdatesTest {
    @Test fun comparesNumbersNotText() {
        assertTrue(Updates.isNewer("v1.0.106", "1.0.99"))
        assertTrue(Updates.isNewer("1.1.0", "1.0.200"))
        assertFalse(Updates.isNewer("v1.0.106", "1.0.106"))
        assertFalse(Updates.isNewer("v1.0.99", "1.0.106"))
        assertFalse(Updates.isNewer("autre", "1.0.106"))
    }

    private val sha = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
    private fun release(tag: String, digest: String = "sha256:$sha", size: Long = 3) =
        """{"tag_name":"$tag","assets":[{"name":"ScoDocPrime.js","size":1,"digest":"x"},{"name":"Blagnion.apk","size":$size,"digest":"$digest"}]}"""

    @Test fun readsTheLatestRelease() {
        val u = Updates.parse(release("v1.0.107"), "1.0.106")!!
        assertEquals(AppUpdate("1.0.107", 3, sha), u)
        assertEquals("https://github.com/Flopignolesque/Blagnion/releases/download/v1.0.107/Blagnion.apk", u.apkUrl)
        assertEquals(u, AppUpdate.fromJson(u.toJson()))
        assertNull(AppUpdate.fromJson("{}"))
        assertNull(Updates.parse(release("v1.0.106"), "1.0.106"))
        assertNull(Updates.parse("""{"tag_name":"v1.0.107","assets":[]}""", "1.0.106"))
        assertFails { Updates.parse(release("v1.0.107", digest = ""), "1.0.106") }
        assertFails { Updates.parse(release("v1.0.107", size = 0), "1.0.106") }
        assertFails { Updates.parse(release("../../x"), "1.0.106") }
        assertFails { Updates.parse("{}", "1.0.106") }
    }

    private fun copy(bytes: String): String {
        val out = ByteArrayOutputStream()
        Updates.copyVerified(bytes.byteInputStream(), out, AppUpdate("1.0.107", 3, sha)) {}
        return out.toString()
    }

    @Test fun refusesAnAlteredFile() {
        assertEquals("abc", copy("abc"))
        assertFails { copy("abd") }
        assertFails { copy("ab") }
        assertFails { copy("abcd") }
    }
}
