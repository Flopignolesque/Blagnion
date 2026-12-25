package fr.scodocprime.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.MutableState
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import fr.scodocprime.app.data.NavItem
import fr.scodocprime.app.data.Parser
import fr.scodocprime.app.data.Prefs
import fr.scodocprime.app.data.Semestre
import org.json.JSONObject
import org.junit.Before
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.Test

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h800dp-xhdpi", application = android.app.Application::class)
class NotesPageTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private lateinit var vm: MainViewModel

    private fun <T> put(name: String, value: T) {
        val f = MainViewModel::class.java.getDeclaredField("$name\$delegate").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        (f.get(vm) as MutableState<T>).value = value
    }

    private fun ui(change: () -> Unit) {
        rule.runOnUiThread(change)
        rule.waitForIdle()
    }

    private fun releve() = Parser.releve(
        JSONObject().put("semestre", JSONObject().put("notes", JSONObject().put("value", "12.00"))).put(
            "ressources",
            JSONObject().apply {
                for (i in 10..39) put(
                    "R1$i",
                    JSONObject().put("id", i).put("titre", "Réseau numéro $i").put(
                        "evaluations",
                        org.json.JSONArray().put(JSONObject().put("id", 100 + i).put("description", "DS").put("note", JSONObject().put("value", "12.00"))),
                    ),
                )
            },
        ),
    )

    @Before fun start() {
        freshViewModels()
        Prefs(rule.activity).notifEnabled = false
        vm = MainViewModel(rule.activity.application)
        MainViewModel::class.java.getDeclaredField("lastAttempt").apply { isAccessible = true }.setLong(vm, System.currentTimeMillis())
        put("semestres", listOf(Semestre("900", "BUT 1", "2026")))
        put("selected", "900")
        put("releve", releve())
        rule.setContent { AppTheme(1, "auto") { MainScreen(vm) } }
    }

    @Test fun thePlaceInTheListIsKept() {
        ui { vm.tab = Tab.Notes }
        rule.onNode(hasScrollToIndexAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
            .performScrollToNode(hasText("Réseau numéro 30"))
        rule.onNodeWithText("Réseau numéro 30").assertIsDisplayed()
        ui { vm.open(Route.ModuleDetail("R130")) }
        ui { vm.back() }
        rule.onNodeWithText("Réseau numéro 30").assertIsDisplayed()
        ui { vm.tab = Tab.Home }
        ui { vm.tab = Tab.Notes }
        rule.onNodeWithText("Réseau numéro 30").assertIsDisplayed()
        ui { vm.openNav(NavItem.Notes) }
        rule.onNodeWithText("Simulateur").assertIsDisplayed()
    }

    @Test fun aProblemShowsUpWithoutScrolling() {
        rule.onNodeWithText("Se reconnecter").assertDoesNotExist()
        ui { put("sessionProblem", "Session expirée") }
        rule.onNodeWithText("Se reconnecter").assertIsDisplayed()
        rule.onNodeWithText("Non actualisé").assertIsDisplayed()
    }

    @Test fun theSemestersShowUpWithoutScrolling() {
        ui { put("semestres", listOf(Semestre("900", "BUT 1 semestre 1", "2026"), Semestre("901", "BUT 1 semestre 2", "2026"))) }
        rule.onNodeWithText("BUT 1 semestre 2").assertIsDisplayed()
    }

    @Test fun searchIgnoresAccents() {
        ui { vm.tab = Tab.Notes; vm.query = "reseau numero 12" }
        rule.onNodeWithText("Réseau numéro 12").assertIsDisplayed()
        rule.onNodeWithText("Réseau numéro 13").assertDoesNotExist()
    }
}
