package fr.scodocprime.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h800dp-xhdpi", application = android.app.Application::class)
class CardColorTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun freshNotesKeepTheOrderOfTheColors() {
        var notes by mutableStateOf(listOf("cache1", "cache2", "cache3"))
        val seen = mutableMapOf<String, Color>()
        rule.mainClock.autoAdvance = false
        rule.setContent {
            AppTheme(2, "arcenciel") {
                LazyColumn {
                    cardItems(notes, 2, key = { it }) { n ->
                        AppCard {
                            seen[n] = LocalCardColor.current
                            Text(n)
                        }
                    }
                }
            }
        }
        rule.mainClock.advanceTimeBy(200)
        rule.runOnUiThread { notes = listOf("neuve", "cache1", "cache2") }
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(500)
        rule.waitForIdle()
        assertEquals(listOf(cardColor(2), cardColor(3), cardColor(4)), notes.map { seen[it] }, "vu : $seen")
    }
}
