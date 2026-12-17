package fr.scodocprime.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.semantics.getOrNull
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
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h800dp-xhdpi", application = android.app.Application::class)
class EdtScreenTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val dir: File = Files.createTempDirectory("edt").toFile()
    @Volatile private var down = false
    private val fetcher = Fetcher { url ->
        if (down) throw FlopError(FlopError.Kind.Http, 502)
        when {
            "scheduledcourses" in url -> fixture("sc-RT-2026-48.json")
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
        fun dump(n: androidx.compose.ui.semantics.SemanticsNode) { n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)?.let { println("TXT $it") }; n.children.forEach { dump(it) } }
        rule.onAllNodes(androidx.compose.ui.test.isRoot()).fetchSemanticsNodes().forEach { dump(it) }
        throw AssertionError("« $text » n'apparaît pas")
    }

    @Before fun prepare() {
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
        waitFor("Échec du refresh")
        rule.onNodeWithText("Impossible de joindre flopEDT").assertDoesNotExist()
        rule.onNodeWithText("Mis à jour", substring = true).assertExists()
        down = false
        rule.onRoot().performTouchInput { swipeDown(startY = height * 0.45f, endY = height * 0.85f) }
        rule.waitUntil(15_000) { rule.onAllNodesWithText("Échec du refresh").fetchSemanticsNodes().isEmpty() }
    }

    @Test fun withoutAnySavedCopyTheErrorIsExplained() {
        down = true
        start(Tab.Edt)
        waitFor("Impossible de joindre flopEDT")
    }

    @Test fun courseSheetLeavesTheTimetableVisibleAndOpensTheGroupList() {
        start(Tab.Edt)
        waitFor("Mis à jour")
        rule.onNodeWithText("Mar").performClick()
        waitFor("Saadia Albane")
        rule.onNodeWithText("Saadia Albane").performClick()
        waitFor("Prochains cours")
        val top = rule.onNodeWithText("TP · R101").fetchSemanticsNode().let { it.positionOnScreen.y }
        assertTrue(top > 1600 * 0.55f, "haut de la fiche à $top")
        rule.onNodeWithText("Prochains cours").performClick()
        waitFor("Ton groupe")
        rule.onNodeWithText("Voir").assertExists()
    }

    @Test fun examsPageListsTheGroup() {
        start(Tab.Exams)
        waitFor("prochaines semaines")
        rule.waitUntil(15_000) { rule.onAllNodesWithText("Coef", substring = true).fetchSemanticsNodes().isNotEmpty() || rule.onAllNodesWithText("Aucun examen", substring = true).fetchSemanticsNodes().isNotEmpty() }
    }
}
