package fr.scodocprime.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.foundation.background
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
import kotlin.test.Test
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h800dp-xhdpi", application = android.app.Application::class)
class AuditShotsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val dir: File = Files.createTempDirectory("edt").toFile()
    private val touch = TouchState()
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

    private fun start(tab: Tab, mode: Int): MainViewModel {
        useClient(FlopClient(fetcher, dir))
        val vm = MainViewModel(rule.activity.application)
        vm.tab = tab
        vm.equipTheme("auto")
        rule.mainClock.autoAdvance = false
        rule.setContent { AppTheme(mode, "auto") { androidx.compose.runtime.CompositionLocalProvider(LocalTouch provides touch) { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.background(LocalRootBackground.current)) { androidx.compose.material3.Surface(color = androidx.compose.material3.MaterialTheme.colorScheme.background) { if (vm.screen == Screen.Login) LoginScreen(vm) else MainScreen(vm) } } } } }
        return vm
    }

    private fun waitFor(text: String) {
        repeat(150) {
            rule.mainClock.advanceTimeBy(200)
            if (rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()) return
            Thread.sleep(100)
        }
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

    private fun shot(name: String) {
        rule.waitForIdle()
        rule.runOnUiThread {
            val o = android.graphics.Bitmap.createBitmap(800, 1600, android.graphics.Bitmap.Config.ARGB_8888)
            val c = android.graphics.Canvas(o)
            val g = Class.forName("android.view.WindowManagerGlobal"); val inst = g.getMethod("getInstance").invoke(null)
            val f = g.getDeclaredField("mViews").apply { isAccessible = true }
            for (v in (f.get(inst) as List<android.view.View>).let { l -> l.drop(l.indexOf(rule.activity.window.decorView).coerceAtLeast(0)) }) { val l = IntArray(2); v.getLocationOnScreen(l); c.save(); c.translate(l[0].toFloat(), l[1].toFloat()); v.draw(c); c.restore() }
            val b = java.io.ByteArrayOutputStream()
            android.graphics.Bitmap.createScaledBitmap(o, 400, 800, true).compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, b)
            android.util.Base64.encodeToString(b.toByteArray(), android.util.Base64.NO_WRAP).chunked(3000).forEachIndexed { i, x -> println("@@$name $i $x") }
        }
    }
    private fun seed() = Prefs(rule.activity).apply { cacheSemestres("[{\"formsemestre_id\":1,\"titre\":\"S1\"}]"); cacheReleve("1", RELEVE); lastCheck = System.currentTimeMillis() - 12 * 60_000 }

    private fun unused(t: String) = androidx.compose.ui.test.SemanticsMatcher("label") { it.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.OnClick)?.label == t }

    private fun run(mode: Int, k: String) {
        seed()
        Prefs(rule.activity).saveEvents((1..4).map { fr.scodocprime.app.data.NoteEvent("e$it", "1", "R1.01", "Initiation au développement", "Évaluation $it", "1$it.00", "11.50", System.currentTimeMillis() - it * 3600_000L, it > 2, true) })
        val vm = start(Tab.Home, mode)
        fun ui(f: () -> Unit) { rule.runOnUiThread(f); repeat(6) { rule.mainClock.advanceTimeBy(500); Thread.sleep(120) } }
        fun up() { rule.onRoot().performTouchInput { swipeUp(startY = height * 0.85f, endY = height * 0.2f, durationMillis = 500) }; ui {} }
        fun nav(i: fr.scodocprime.app.data.NavItem) = ui { vm.openNav(i) }
        ui {}
        nav(fr.scodocprime.app.data.NavItem.Notes); shot(k + "a_notes"); up(); shot(k + "b_notes_bas")
        ui { vm.openNav(fr.scodocprime.app.data.NavItem.Notes); vm.open(Route.ModuleDetail("R1.01")) }; shot(k + "c_module")
        ui { vm.goHome() }
        nav(fr.scodocprime.app.data.NavItem.Settings); shot(k + "e_reglages")
        rule.onAllNodes(hasText("connecter", substring = true), useUnmergedTree = true).fetchSemanticsNodes().forEach { println("## noeud " + it.config + " parent=" + it.parent?.config) }
        rule.onNode(hasClickAction() and hasText("Se déconnecter")).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); ui {}; shot(k + "i_deconnexion")
        rule.onAllNodesWithText("Annuler").onFirst().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); ui {}
        up(); up(); up(); up(); shot(k + "h_reglages4")
        nav(fr.scodocprime.app.data.NavItem.Simulator); up(); shot(k + "d_simu")
        ui { vm.goHome(); MainViewModel::class.java.getDeclaredMethod("setSessionProblem", String::class.java).apply { isAccessible = true }.invoke(vm, "Session expirée") }; shot(k + "j_bandeau")
        ui { vm.reconnect() }; repeat(2) { ui {} }
        shot(k + "k_connexion")
        println("## fin $k")
    }

    @Test(timeout = 240000) fun clair() = run(1, "c")
    

    private companion object { val RELEVE = """{
              "etudiant":{"nomprenom":"Prénom NOM"},"semestre": { "numero":1, "absences":{"injustifie":2,"total":5}, "rang":{"value":"21","total":"93"}, "notes": { "value": "10.20" } },
              "ues": {
                "UE1.1": { "titre": "Réaliser", "moyenne": { "value": "12.40" }, "ECTS": { "acquis": 6, "total": 6 },
                           "bonus": "00.00", "malus": "00.00",
                           "ressources": { "R1.01": { "id": 10, "coef": 3, "moyenne": "16.00" } },
                           "saes": { "SAE1.01": { "id": 20, "coef": 2, "moyenne": "07.00" } } },
                "UE1.2": { "titre": "Optimiser", "moyenne": { "value": "08.00" }, "ECTS": { "acquis": 0, "total": 6 },
                           "bonus": "00.00", "malus": "00.00",
                           "ressources": { "R1.01": { "id": 10, "coef": 1, "moyenne": "12.00" } },
                           "saes": { "SAE1.01": { "id": 20, "coef": 4, "moyenne": "07.00" } } }
              },
              "ressources": {
                "R1.01": { "id": 10, "titre": "Initiation au développement", "evaluations": [
                  { "id": 1, "description": "QCM", "coef": "01.00", "evaluation_type": 0,
                    "poids": { "UE1.1": 1.0, "UE1.2": 0.0 }, "note": { "value": "16.00" } },
                  { "id": 2, "description": "Projet", "coef": "02.00", "evaluation_type": 0,
                    "poids": { "UE1.1": 0.0, "UE1.2": 1.0 }, "note": { "value": "08.00" } },
                  { "id": 3, "description": "DS final", "coef": "01.00", "evaluation_type": 0,
                    "poids": { "UE1.1": 1.0, "UE1.2": 1.0 }, "note": { "value": "~" } },
                  { "id": 4, "description": "Rattrapage", "coef": null, "evaluation_type": 1,
                    "poids": { "UE1.1": 1.0, "UE1.2": 1.0 }, "note": { "value": "12.00" } },
                  { "id": 5, "description": "Rattrapage 2", "coef": null, "evaluation_type": 1,
                    "poids": { "UE1.1": 1.0, "UE1.2": 1.0 }, "note": { "value": "~" } },
                  { "id": 6, "description": "Ne compte nulle part", "coef": "01.00", "evaluation_type": 0,
                    "poids": { "UE1.1": 0.0, "UE1.2": 0.0 }, "note": { "value": "~" } }
                ] }
              },
              "saes": {
                "SAE1.01": { "id": 20, "titre": "Implémentation", "evaluations": [
                  { "id": 7, "description": "Rendu", "coef": "01.00", "poids": { "UE1.1": 1.0, "UE1.2": 1.0 },
                    "note": { "value": "14.00" } },
                  { "id": 8, "description": "Soutenance", "coef": "01.00", "poids": { "UE1.1": 1.0, "UE1.2": 1.0 },
                    "note": { "value": "ABS" } }
                ] }
              }
            }""" }
}
