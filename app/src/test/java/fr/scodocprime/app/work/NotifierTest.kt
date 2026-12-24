package fr.scodocprime.app.work

import android.Manifest
import android.app.NotificationManager
import fr.scodocprime.app.data.NoteEvent
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class NotifierTest {
    private val app = RuntimeEnvironment.getApplication()
    private val shade get() = shadowOf(app.getSystemService(NotificationManager::class.java))

    private fun note(code: String, value: String) = NoteEvent("$code|1", "900", code, "Matière $code", "DS1", value, null, 0L, read = false, notified = false)

    @Before fun allow() = shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

    @Test fun anAbsenceIsNotWrittenAsAGrade() {
        Notifier.notifyNotes(app, listOf(note("R101", "ABS"), note("R102", "12.50")))
        val texts = shade.allNotifications.map { shadowOf(it).contentText?.toString() }
        assertTrue("DS1 : absence" in texts, "$texts")
        assertTrue("DS1 : 12,5/20" in texts, "$texts")
    }

    @Test fun readNotesLeaveTheShade() {
        val a = note("R101", "12.00")
        val b = note("R102", "08.00")
        Notifier.notifyNotes(app, listOf(a, b))
        assertEquals(3, shade.size())
        Notifier.clearRead(app, listOf(a.copy(read = true), b))
        assertEquals(2, shade.size())
        Notifier.clearRead(app, listOf(a.copy(read = true), b.copy(read = true)))
        assertEquals(0, shade.size())
    }

    @Test fun reconnectingRemovesTheWarning() {
        Notifier.notifyAuth(app, badCredentials = false)
        assertEquals(1, shade.size())
        Notifier.clearAuth(app)
        assertEquals(0, shade.size())
    }
}
