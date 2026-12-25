package fr.scodocprime.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import fr.scodocprime.app.data.NavItem
import fr.scodocprime.app.data.NavLayout
import org.junit.Before
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h800dp-xhdpi", application = android.app.Application::class)
class NavCustomizerTest {
    @get:Rule val rule = createComposeRule()

    private var layout by mutableStateOf(NavLayout.DEFAULT)
    private var editing by mutableStateOf(false)
    private var tab by mutableStateOf(Tab.Home)
    private val opened = ArrayList<NavItem>()
    private var homeMessages = 0

    @Before fun show() {
        rule.setContent {
            MaterialTheme {
                val drag = remember { NavDragState() }
                NavCustomizer(drag, layout, editing, { tab = Tab.More; editing = true }, { layout = it }, { homeMessages++ }) {
                    Column {
                        if (editing) androidx.compose.foundation.layout.Row { NavEditActions({ layout = NavLayout.DEFAULT }, { editing = false }) }
                        Box(Modifier.weight(1f).fillMaxWidth()) {
                            if (tab == Tab.More) MoreGrid(drag, layout, editing, 3, { opened += it }, { layout = it })
                        }
                        BottomTabs(drag, layout, tab, null, editing, 3, { opened += it; it.tab?.let { t -> tab = t } }, { tab = Tab.More }, { layout = it })
                    }
                }
            }
        }
    }

    private fun center(tag: String): Offset = rule.onNodeWithTag(tag).fetchSemanticsNode().let { n: SemanticsNode -> n.boundsInRoot.center }

    private fun hold(from: Offset, ms: Long) {
        rule.onRoot().performTouchInput { down(from) }
        rule.mainClock.advanceTimeBy(ms)
    }

    private fun slide(from: Offset, to: Offset) {
        rule.onRoot().performTouchInput {
            for (i in 1..10) moveTo(from + (to - from) * (i / 10f), delayMillis = 16)
            up()
        }
        rule.waitForIdle()
    }

    private fun drag(from: Offset, to: Offset) {
        rule.onRoot().performTouchInput { down(from) }
        slide(from, to)
    }

    private fun edit() {
        tab = Tab.More
        editing = true
        rule.waitForIdle()
    }

    @Test fun shortTapStillOpensTheTab() {
        rule.onNodeWithTag("bar-notes").performClick()
        rule.waitForIdle()
        assertEquals(listOf(NavItem.Notes), opened)
        assertFalse(editing)
    }

    @Test fun oneSecondIsNotEnough() {
        val p = center("bar-notes")
        hold(p, 1000)
        rule.onRoot().performTouchInput { up() }
        rule.waitForIdle()
        assertFalse(editing)
    }

    @Test fun holdingOpensTheEditorWithoutOpeningTheTab() {
        hold(center("bar-notes"), 1300)
        rule.onRoot().performTouchInput { up() }
        rule.waitForIdle()
        assertTrue(editing)
        assertEquals(Tab.More, tab)
        assertTrue(opened.isEmpty())
        assertEquals(NavLayout.DEFAULT, layout)
        rule.onNodeWithText("Terminé").assertExists()
    }

    @Test fun sameTouchCanHoldThenThrowOutOfTheBar() {
        val p = center("bar-mail")
        hold(p, 1700)
        rule.waitForIdle()
        slide(p, center("grid-iris"))
        assertEquals(listOf(NavItem.Home, NavItem.Notes, NavItem.Edt), layout.bar)
        assertEquals(NavItem.Mail, layout.grid[1])
    }

    @Test fun gridIconReplacesTheCoveredOne() {
        edit()
        drag(center("grid-iris"), center("bar-notes"))
        assertEquals(listOf(NavItem.Home, NavItem.Iris, NavItem.Edt, NavItem.Mail), layout.bar)
        assertEquals(NavItem.Notes, layout.grid[1])
    }

    @Test fun reordersTheGridAndTheBar() {
        edit()
        drag(center("grid-absences"), center("grid-news"))
        assertEquals(listOf(NavItem.News, NavItem.Iris, NavItem.Absences, NavItem.Settings, NavItem.Exams, NavItem.Simulator, NavItem.Menu), layout.grid)
        drag(center("bar-home"), center("bar-edt"))
        assertEquals(listOf(NavItem.Notes, NavItem.Edt, NavItem.Home, NavItem.Mail), layout.bar)
    }

    @Test fun iconCanBeDroppedFarFromTheOthers() {
        edit()
        val start = center("grid-iris")
        drag(start, Offset(740f, center("bar-home").y - 330f))
        val at = layout.cells.indexOf(NavItem.Iris)
        assertEquals(3, at % 4)
        assertTrue(at >= 16, "case $at")
        assertEquals(null, layout.cells[1])
        assertTrue(center("grid-iris").y > start.y + 600f)
    }

    @Test fun homeCannotLeave() {
        edit()
        drag(center("bar-home"), center("grid-iris"))
        assertEquals(NavLayout.DEFAULT, layout)
        assertEquals(1, homeMessages)
    }

    @Test fun doneAndResetButtonsWork() {
        edit()
        drag(center("bar-mail"), center("grid-iris"))
        rule.onNodeWithText("Réinitialiser").performClick()
        rule.onNodeWithText("Remettre").performClick()
        rule.onNodeWithText("Terminé").performClick()
        rule.waitForIdle()
        assertEquals(NavLayout.DEFAULT, layout)
        assertFalse(editing)
        rule.onNodeWithTag("grid-absences").performClick()
        rule.waitForIdle()
        assertEquals(listOf(NavItem.Absences), opened)
    }
}
