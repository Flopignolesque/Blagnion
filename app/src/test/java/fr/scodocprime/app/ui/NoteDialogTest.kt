package fr.scodocprime.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h800dp-xhdpi", application = android.app.Application::class)
class NoteDialogTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val got = ArrayList<Double>()

    private fun open(current: Double?) {
        rule.setContent { AppTheme(2, "auto") { NoteDialog("R1.01 · DS", current, onDismiss = {}) { got += it } } }
        rule.waitForIdle()
    }

    @Test fun typingReplacesTheOldNote() {
        open(16.67)
        rule.onNode(hasSetTextAction()).assertIsFocused().performTextInput("13,75")
        rule.onNodeWithText("13,75").assertExists()
        rule.onNodeWithText("Valider").performClick()
        assertEquals(listOf(13.75), got)
    }

    @Test fun wrongNotesCannotBeValidated() {
        open(null)
        rule.onNodeWithText("Valider").assertIsNotEnabled()
        for (bad in listOf("25", "20,5")) {
            rule.onNode(hasSetTextAction()).performTextReplacement(bad)
            rule.onNodeWithText("Valider").assertIsNotEnabled()
        }
        rule.onNode(hasSetTextAction()).performTextReplacement("20")
        rule.onNodeWithText("Valider").assertIsEnabled().performClick()
        assertEquals(listOf(20.0), got)
    }
}
