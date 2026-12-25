package fr.scodocprime.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import fr.scodocprime.app.data.Prefs
import fr.scodocprime.app.edt.Fetcher
import fr.scodocprime.app.edt.FlopClient
import fr.scodocprime.app.edt.FlopError
import fr.scodocprime.app.edt.fixture
import fr.scodocprime.app.ui.edt.EdtViewModel
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h800dp-xhdpi", application = android.app.Application::class)
class EdtScreenTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val dir: File = Files.createTempDirectory("edt").toFile()
    @Volatile private var down = false
    @Volatile private var hold = CountDownLatch(0)
    private val fetcher = Fetcher { url ->
        if (down) throw FlopError(FlopError.Kind.Http, 502)
        when {
            "scheduledcourses" in url -> {
                hold.await(10, TimeUnit.SECONDS)
                when {
                    "dept=INFO" in url -> fixture("sc-INFO-2026-48.json")
                    "dept=GIM" in url -> fixture("sc-GIM-2026-48.json")
                    "dept=RT" in url -> fixture("sc-RT-2026-48.json")
                    else -> "[]"
                }
            }
            "constraints" in url -> fixture("constraints-RT.json")
            "structural/tree" in url -> fixture("tree-RT.json")
            "transversal" in url -> fixture("transversal-RT.json")
            "user/tutor" in url -> fixture("tutors-RT.json")
            "crous" in url -> fixture("crous-blagnac.html")
            else -> throw FlopError(FlopError.Kind.Http, 404)
        }
    }

    private fun useClient(c: FlopClient?) {
        EdtViewModel::class.java.getDeclaredField("shared").apply { isAccessible = true }.set(null, c)
    }

    private fun start(tab: Tab): MainViewModel {
        useClient(FlopClient(fetcher, dir))
        val vm = MainViewModel(rule.activity.application)
        vm.tab = tab
        rule.setContent { AppTheme(2, "auto") { MainScreen(vm) } }
        return vm
    }

    private fun waitFor(text: String) {
        repeat(150) {
            rule.waitForIdle()
            if (rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()) return
            Thread.sleep(100)
        }
        throw AssertionError("« $text » n'apparaît pas")
    }

    private fun waitUntil(done: () -> Boolean) {
        repeat(150) {
            rule.waitForIdle()
            if (done()) return
            Thread.sleep(100)
        }
        throw AssertionError("trop long")
    }

    @Before fun prepare() {
        freshViewModels()
        Prefs(rule.activity).apply {
            notifEnabled = false
            edtDept = "RT"
            edtGroup = "BUT1|1E"
            edtShowMenu = false
        }
    }

    @After fun clean() = useClient(null)

    @Test fun savedTimetableShowsAfterARestartEvenIfFlopIsDown() {
        kotlinx.coroutines.runBlocking {
            val before = FlopClient(fetcher, dir)
            before.groupIndex("RT")
            before.tutors("RT")
            before.courses("RT", fr.scodocprime.app.edt.displayWeekFor(java.time.LocalDate.now()))
        }
        down = true
        start(Tab.Edt)
        waitFor("Non actualisé")
        rule.onNodeWithText("Impossible de charger l'emploi du temps").assertDoesNotExist()
        rule.onNodeWithText("Non actualisé").assertExists()
        down = false
        rule.onRoot().performTouchInput { swipeDown(startY = height * 0.45f, endY = height * 0.85f) }
        rule.waitUntil(15_000) { rule.onAllNodesWithText("Non actualisé", substring = true).fetchSemanticsNodes().isEmpty() }
    }

    @Test fun withoutAnySavedCopyTheErrorIsExplained() {
        down = true
        start(Tab.Edt)
        waitFor("Impossible de charger l'emploi du temps")
    }

    @Test fun courseSheetLeavesTheTimetableVisibleAndOpensTheGroupList() {
        start(Tab.Edt)
        waitFor("Mis à jour")
        rule.onNodeWithText("Mar").performClick()
        waitFor("Marc Exemple-SA")
        rule.onNodeWithText("Marc Exemple-SA").performClick()
        waitFor("Prochains cours")
        val top = rule.onNodeWithText("TP · R101").fetchSemanticsNode().let { it.positionOnScreen.y }
        assertTrue(top > 1600 * 0.55f, "haut de la fiche à $top")
        rule.onNodeWithText("Prochains cours").performClick()
        waitFor("Tous les groupes")
        rule.onNodeWithText("Voir la semaine").assertExists()
    }

    @Test fun examsPageSaysWhenItCouldNotLoad() {
        down = true
        start(Tab.Exams)
        waitFor("Impossible de charger les examens")
        rule.onNodeWithText("Aucun examen annoncé", substring = true).assertDoesNotExist()
        down = false
        rule.onNodeWithText("Réessayer").performClick()
        waitFor("prochaines semaines")
    }

    @Test fun timetableGoesBackToTodayTheNextDay() {
        useClient(FlopClient(fetcher, dir))
        val evm = EdtViewModel(rule.activity.application)
        val monday = java.time.LocalDate.of(2026, 11, 23)
        evm.today = { monday }
        rule.runOnUiThread { evm.bind("RT", fr.scodocprime.app.edt.Target.Group("BUT1|1E"), null) }
        waitUntil { evm.data.status == fr.scodocprime.app.ui.edt.LoadStatus.Ready }
        rule.runOnUiThread { evm.goWeek(fr.scodocprime.app.edt.IsoWeek(2026, 50)) }
        rule.runOnUiThread { evm.refreshOnResume() }
        assertEquals(50, evm.week.week)
        evm.today = { monday.plusDays(9) }
        rule.runOnUiThread { evm.refreshOnResume() }
        waitUntil { evm.data.status == fr.scodocprime.app.ui.edt.LoadStatus.Ready }
        assertEquals(49, evm.week.week)
        assertEquals(fr.scodocprime.app.edt.DayRef.W, evm.day)
    }

    @Test fun reopeningATimetableShowsTheAskedWeekAgain() {
        useClient(FlopClient(fetcher, dir))
        val evm = EdtViewModel(rule.activity.application)
        val prof = fr.scodocprime.app.edt.Target.Tutor("SA")
        val asked = fr.scodocprime.app.edt.IsoWeek(2026, 48)
        rule.runOnUiThread {
            evm.bind("RT", prof, asked, fresh = true)
            evm.goWeek(fr.scodocprime.app.edt.IsoWeek(2026, 51))
            evm.bind("RT", prof, asked, fresh = false)
        }
        assertEquals(51, evm.week.week)
        rule.runOnUiThread { evm.bind("RT", prof, asked, fresh = true) }
        assertEquals(48, evm.week.week)
    }

    @Test fun aRoomShowsTheCoursesOfEveryDepartment() {
        useClient(FlopClient(fetcher, dir))
        val evm = EdtViewModel(rule.activity.application)
        rule.runOnUiThread { evm.bind("RT", fr.scodocprime.app.edt.Target.Room("A011"), fr.scodocprime.app.edt.IsoWeek(2026, 48)) }
        waitUntil { evm.data.status == fr.scodocprime.app.ui.edt.LoadStatus.Ready }
        assertEquals(setOf("RT", "INFO", "GIM"), evm.courses.map { it.dept }.toSet())
        assertEquals(evm.courses.sortedWith(fr.scodocprime.app.edt.courseOrder), evm.courses)
    }

    @Test fun theDayTappedWhileLoadingIsKept() {
        useClient(FlopClient(fetcher, dir))
        val evm = EdtViewModel(rule.activity.application)
        hold = CountDownLatch(1)
        rule.runOnUiThread {
            evm.bind("RT", fr.scodocprime.app.edt.Target.Group("BUT1|1E"), fr.scodocprime.app.edt.IsoWeek(2026, 48))
            assertEquals(fr.scodocprime.app.edt.DayRef.M, evm.day)
            evm.pickDay(fr.scodocprime.app.edt.DayRef.W)
        }
        hold.countDown()
        waitUntil { evm.data.status == fr.scodocprime.app.ui.edt.LoadStatus.Ready }
        assertEquals(fr.scodocprime.app.edt.DayRef.W, evm.day)
    }

    @Test fun aModuleOfAnotherYearIsListedForEveryGroup() {
        val vm = start(Tab.Edt)
        waitFor("Mis à jour")
        rule.runOnUiThread { vm.open(Route.EdtLister("RT", fr.scodocprime.app.edt.Target.Module("R314"))) }
        waitFor("Tous les groupes")
        waitFor("cours sur les 4 prochaines semaines")
        rule.onNodeWithText("Aucun cours prévu").assertDoesNotExist()
        rule.onAllNodesWithText("R314", substring = true).onFirst().assertExists()
    }

    @Test fun examsPageListsTheGroup() {
        start(Tab.Exams)
        waitFor("prochaines semaines")
        waitUntil { listOf("SAE12 · ", "Aucun examen").any { rule.onAllNodesWithText(it, substring = true).fetchSemanticsNodes().isNotEmpty() } }
    }
}
