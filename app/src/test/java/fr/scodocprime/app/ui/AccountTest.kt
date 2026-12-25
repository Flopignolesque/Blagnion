package fr.scodocprime.app.ui

import android.os.Looper
import android.webkit.CookieManager
import androidx.lifecycle.viewModelScope
import fr.scodocprime.app.data.CredentialStore
import fr.scodocprime.app.data.Credentials
import fr.scodocprime.app.data.Prefs
import fr.scodocprime.app.fake.FakeKeyStore
import fr.scodocprime.app.fake.FakeUniversity
import fr.scodocprime.app.fake.FakeWeb
import java.time.Duration
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class AccountTest {
    private val app = RuntimeEnvironment.getApplication()
    private val prefs get() = Prefs(app)
    private val university = FakeUniversity()
    private lateinit var vm: MainViewModel

    @Before fun setUp() {
        FakeKeyStore.install()
        FakeWeb.install(university::answer)
        CookieManager.getInstance().removeAllCookies(null)
        university.passwords["alice"] = "secretA"
        university.passwords["bob"] = "secretB"
        university.grade("alice", "R101", 1, "12")
        university.grade("alice", "R102", 2, "~")
        university.grade("bob", "R101", 1, "5")
        prefs.notifEnabled = false
        vm = MainViewModel(app)
    }

    @After fun tearDown() {
        vm.viewModelScope.cancel()
        FakeWeb.remove()
        FakeKeyStore.remove()
    }

    private fun settle(done: () -> Boolean = { true }) {
        val end = System.currentTimeMillis() + 15_000
        val jobs = vm.viewModelScope.coroutineContext[Job]!!
        while (System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
            if (jobs.children.none() && done()) return
            Thread.sleep(5)
        }
    }

    private fun restart() {
        vm.viewModelScope.cancel()
        vm = MainViewModel(app)
        settle()
    }

    private fun signIn(user: String, password: String, save: Boolean = true) {
        vm.loginWithCredentials(user, password)
        settle()
        if (vm.askSaveCreds != null) vm.dismissSaveCreds(save)
        settle()
    }

    private fun refresh() {
        vm.refresh()
        settle()
    }

    @Test fun aWrongPasswordIsRefusedAndForgotten() {
        assertEquals(Screen.Login, vm.screen)
        signIn("alice", "faux")
        assertEquals("Identifiant ou mot de passe incorrect.", vm.loginError)
        assertEquals(Screen.Login, vm.screen)
        assertFalse(prefs.credsRejected)
        assertFalse(vm.hasCreds)
        assertEquals(1, university.sentPasswords.get())
    }

    @Test fun aStaffAccountIsToldWhy() {
        university.passwords["prof"] = "secretP"
        university.staff += "prof"
        signIn("prof", "secretP")
        assertEquals(Screen.Login, vm.screen)
        assertTrue("n'a pas de relevé étudiant" in vm.loginError.orEmpty(), vm.loginError)
    }

    @Test fun notesAndPasswordSurviveARestartAndStayEncrypted() {
        signIn("alice", "secretA")
        assertEquals("Étudiant alice", vm.releve?.nom)
        university.offline = true
        restart()
        assertEquals(Screen.Main, vm.screen)
        assertEquals("Étudiant alice", vm.releve?.nom)
        assertEquals("secretA", vm.revealPassword())
        val stored = app.getSharedPreferences("scodocprime", 0).all.values.joinToString()
        listOf("secretA", "alice", "Matière").forEach { assertFalse(it in stored, "$it en clair") }
    }

    @Test fun aNewNoteIsFoundEvenIfTheSessionHasExpired() {
        signIn("alice", "secretA")
        assertEquals(0, vm.unreadCount)
        university.endSessions()
        university.grade("alice", "R102", 2, "15")
        refresh()
        assertNull(vm.sessionProblem)
        assertEquals(listOf("R102|2"), vm.events.map { it.key })
        assertEquals(1, vm.unreadCount)
    }

    @Test fun aChangedPasswordIsSentOnlyOnce() {
        signIn("alice", "secretA")
        university.endSessions()
        CookieManager.getInstance().removeAllCookies(null)
        university.passwords["alice"] = "nouveau"
        val before = university.sentPasswords.get()
        repeat(3) { refresh() }
        assertEquals("Mot de passe enregistré refusé", vm.sessionProblem)
        assertEquals(1, university.sentPasswords.get() - before)
        signIn("alice", "nouveau")
        assertNull(vm.sessionProblem)
        assertEquals("nouveau", vm.revealPassword())
    }

    @Test fun aSiteUnderMaintenanceDoesNotBlameThePassword() {
        university.loginDown = true
        signIn("alice", "secretA")
        assertTrue("n'est pas en cause" in vm.loginError.orEmpty(), vm.loginError)
        assertFalse(prefs.credsRejected)
    }

    @Test fun anotherAccountNeverSeesThePreviousNotes() {
        signIn("alice", "secretA")
        university.grade("alice", "R102", 2, "15")
        refresh()
        assertEquals(1, vm.events.size)
        signIn("bob", "secretB")
        assertEquals("Étudiant bob", vm.releve?.nom)
        assertTrue(vm.events.isEmpty())
        assertTrue(prefs.events().isEmpty())
        assertEquals("secretB", vm.revealPassword())
        university.offline = true
        restart()
        assertEquals("Étudiant bob", vm.releve?.nom)
    }

    @Test fun thePreviousNotesAreHiddenEvenIfTheNewOnesDoNotCome() {
        signIn("alice", "secretA")
        vm.checkAndSave("bob", "secretB") { university.reportsDown = true }
        settle()
        assertNull(vm.releve)
        assertEquals("bob", prefs.account)
        restart()
        assertNull(vm.releve)
        university.reportsDown = false
        refresh()
        assertEquals("Étudiant bob", vm.releve?.nom)
    }

    @Test fun anAccountWithoutNotesDoesNotReplaceTheGoodOne() {
        university.passwords["prof"] = "secretP"
        university.staff += "prof"
        signIn("alice", "secretA")
        vm.checkAndSave("prof", "secretP") {}
        settle()
        assertTrue("n'a pas de relevé étudiant" in vm.credsError.orEmpty(), vm.credsError)
        assertEquals("secretA", vm.revealPassword())
        assertEquals("Étudiant alice", vm.releve?.nom)
    }

    @Test fun signingOutErasesEverything() {
        signIn("alice", "secretA")
        vm.simulate("R102|2", 14.0)
        settle()
        vm.logout()
        settle()
        assertEquals(Screen.Login, vm.screen)
        assertNull(vm.releve)
        val left = app.getSharedPreferences("scodocprime", 0).all.keys.filter { k -> listOf("cache_", "snap_", "seen_", "sim_", "events", "cred").any { k.startsWith(it) } }
        assertEquals(emptyList(), left)
        assertTrue(FakeKeyStore.keys.isEmpty())
        restart()
        assertEquals(Screen.Login, vm.screen)
    }

    @Test fun simulatedNotesAreKeptUntilTheRealOneArrives() {
        signIn("alice", "secretA")
        vm.simulate("R102|2", 14.0)
        settle { prefs.simulated("900").notes.isNotEmpty() }
        restart()
        assertEquals(mapOf("R102|2" to 14.0), vm.sim.notes)
        university.grade("alice", "R102", 2, "11")
        refresh()
        assertTrue(vm.sim.isEmpty)
    }

    @Test fun aLateNoteOfThePreviousSemesterIsAnnounced() {
        signIn("bob", "secretB")
        university.semesters = listOf(university.semester("900", 1, start = -160, end = -10), university.semester("950", 2, start = -9, end = 150))
        university.grade("bob", "R201", 20, "~", semester = "950")
        refresh()
        assertEquals("950", vm.selected)
        assertTrue("semestre 2" in vm.message.orEmpty(), vm.message)
        university.grade("bob", "R102", 2, "17")
        refresh()
        val late = assertNotNull(vm.events.singleOrNull())
        assertEquals("900", late.semId)
        vm.openEvent(late)
        settle()
        assertEquals("900", vm.selected)
        assertEquals(0, vm.unreadCount)
        assertEquals(listOf<Route>(Route.ModuleDetail("R102", "R102|2", isNew = true)), vm.stack)
    }

    @Test fun theNewSemesterIsAnnouncedOnceEvenIfItWasAlreadyListed() {
        val first = university.semester("900", 1, start = -120, end = 20)
        university.semesters = listOf(first, university.semester("950", 2, start = 21, end = 200))
        signIn("bob", "secretB")
        assertEquals("900", vm.selected)
        assertFalse("est ouvert" in vm.message.orEmpty(), vm.message)
        university.semesters = listOf(university.semester("900", 1, start = -160, end = -10), university.semester("950", 2, start = -9, end = 150))
        refresh()
        assertEquals("950", vm.selected)
        assertTrue("semestre 2" in vm.message.orEmpty(), vm.message)
        vm.message = null
        restart()
        assertNull(vm.message)
    }

    @Test fun theRefusedPasswordWarningGoesAwayOnceCorrected() {
        signIn("alice", "secretA")
        university.endSessions()
        CookieManager.getInstance().removeAllCookies(null)
        university.passwords["alice"] = "nouveau"
        refresh()
        assertTrue(vm.savedRefused)
        vm.checkAndSave("alice", "nouveau") {}
        settle()
        assertFalse(vm.savedRefused)
        assertNull(vm.sessionProblem)
        assertEquals("nouveau", vm.revealPassword())
    }

    @Test fun cancellingTheCheckSavesNothing() {
        signIn("alice", "secretA")
        university.passwords["alice"] = "nouveau"
        university.slow = 300
        vm.checkAndSave("alice", "nouveau") {}
        vm.cancelCredsCheck()
        settle()
        assertFalse(vm.credsChecking)
        assertEquals("secretA", vm.revealPassword())
    }

    @Test fun anErasedHistoryDoesNotComeBack() {
        signIn("alice", "secretA")
        university.grade("alice", "R102", 2, "15")
        refresh()
        vm.clearHistory()
        vm.openNews()
        assertTrue(vm.events.isEmpty())
        vm.markAllRead()
        assertTrue(vm.events.isEmpty())
        vm.undoClearHistory()
        assertEquals(1, vm.events.size)
    }

    @Test fun aBusyKeystoreLosesNothing() {
        signIn("alice", "secretA")
        university.grade("alice", "R102", 2, "15")
        FakeKeyStore.failures = 2
        refresh()
        assertEquals(listOf("R102|2"), vm.events.map { it.key })
        assertEquals(Credentials("alice", "secretA"), CredentialStore(prefs).load())
    }
}
