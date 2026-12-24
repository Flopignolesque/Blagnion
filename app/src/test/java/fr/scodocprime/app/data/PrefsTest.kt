package fr.scodocprime.app.data

import fr.scodocprime.app.ui.MODE_NEON
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class PrefsTest {
    private fun prefs() = Prefs(RuntimeEnvironment.getApplication())

    @Test fun everyThemeModeSurvivesARestart() {
        for (mode in listOf(0, 1, 2, MODE_NEON)) {
            prefs().theme = mode
            assertEquals(mode, prefs().theme)
        }
    }
}
