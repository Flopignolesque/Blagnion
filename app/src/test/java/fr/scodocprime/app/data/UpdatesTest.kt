package fr.scodocprime.app.data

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

    @Test fun readsTheLatestRelease() {
        assertEquals(
            AppUpdate("1.0.107", "https://github.com/Flopignolesque/Blagnion/releases/download/v1.0.107/Blagnion.apk"),
            Updates.parse("""{"tag_name":"v1.0.107"}""", "1.0.106"),
        )
        assertNull(Updates.parse("""{"tag_name":"v1.0.106"}""", "1.0.106"))
        assertFails { Updates.parse("""{"tag_name":"../../x"}""", "1.0.106") }
        assertFails { Updates.parse("{}", "1.0.106") }
    }
}
