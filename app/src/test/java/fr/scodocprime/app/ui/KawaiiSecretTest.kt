package fr.scodocprime.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import fr.scodocprime.app.data.Prefs
import org.junit.Before
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h800dp-xhdpi", application = android.app.Application::class)
class KawaiiSecretTest {
    @get:Rule val rule = createComposeRule()

    private var taps = 0
    private var holds = 0

    @Before fun show() {
        rule.setContent {
            MaterialTheme {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    Spacer(Modifier.height(300.dp))
                    VersionRow(onTap = { taps++ }, onHold = { holds++ })
                    Spacer(Modifier.height(1500.dp))
                }
            }
        }
    }

    private fun row() = rule.onNodeWithText("Blagnion, ton compagnon d'IUT")

    private fun press(ms: Long) {
        row().performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(ms)
    }

    private fun release() {
        row().performTouchInput { up() }
        rule.waitForIdle()
    }

    @Test fun tenSecondsUnlocksWithoutCountingAsTap() {
        press(10_500)
        assertEquals(1, holds)
        release()
        assertEquals(1, holds)
        assertEquals(0, taps)
    }

    @Test fun aFewSecondsIsNotEnough() {
        press(4_000)
        release()
        rule.mainClock.advanceTimeBy(10_000)
        assertEquals(0, holds)
        assertEquals(1, taps)
    }

    @Test fun sevenTapsNeverCountAsHold() {
        repeat(7) {
            row().performClick()
            rule.mainClock.advanceTimeBy(1_500)
        }
        rule.mainClock.advanceTimeBy(10_000)
        assertEquals(7, taps)
        assertEquals(0, holds)
    }

    @Test fun releasingStartsTheCountAgain() {
        press(6_000)
        release()
        press(6_000)
        release()
        assertEquals(0, holds)
    }

    @Test fun scrollingCancels() {
        press(2_000)
        row().performTouchInput { moveTo(center + Offset(0f, -400f)) }
        rule.mainClock.advanceTimeBy(10_000)
        release()
        assertEquals(0, holds)
        assertEquals(0, taps)
    }

    @Test fun kawaiiIsHiddenUntilUnlocked() {
        assertFalse(visibleThemes(false).any { it.id == "kawaii" })
        assertEquals(Themes.all.size - 1, visibleThemes(false).size)
        assertEquals(Themes.all, visibleThemes(true))
    }

    @Test fun equippedKawaiiStaysUnlocked() {
        val prefs = Prefs(RuntimeEnvironment.getApplication())
        assertFalse(prefs.kawaiiUnlocked)
        prefs.activeTheme = "kawaii"
        assertTrue(prefs.kawaiiUnlocked)
        prefs.activeTheme = "auto"
        prefs.wipePersonal(keepUser = false)
        assertTrue(prefs.kawaiiUnlocked)
    }

    @Test fun oldPaletteKeepsKawaii() {
        val prefs = Prefs(RuntimeEnvironment.getApplication())
        prefs.palette = 99
        assertTrue(prefs.kawaiiUnlocked)
    }
}
