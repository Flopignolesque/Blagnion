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
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h800dp-xhdpi", application = android.app.Application::class)
class EdtShotsTest {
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
            val g = Class.forName("android.view.WindowManagerGlobal")
            val inst = g.getMethod("getInstance").invoke(null)
            val f = g.getDeclaredField("mViews").apply { isAccessible = true }
            for (v in (f.get(inst) as List<android.view.View>).let { l -> l.drop(l.indexOf(rule.activity.window.decorView).coerceAtLeast(0)) }) { val l = IntArray(2); v.getLocationOnScreen(l); c.save(); c.translate(l[0].toFloat(), l[1].toFloat()); v.draw(c); c.restore() }
            val b = java.io.ByteArrayOutputStream()
            android.graphics.Bitmap.createScaledBitmap(o, 400, 800, true).compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, b)
            android.util.Base64.encodeToString(b.toByteArray(), android.util.Base64.NO_WRAP).chunked(3000).forEachIndexed { i, x -> println("@@$name $i $x") }
        }
    }

    private fun day(d: String) { rule.onNodeWithText(d).performClick(); rule.waitForIdle() }

    @Test fun jour() {
        val vm = start(Tab.Edt); waitFor("Mis à jour"); waitFor("Mar"); day("Mar"); shot("jour")
        rule.onAllNodesWithText("R101", substring = true).onFirst().performClick(); rule.waitForIdle(); shot("fiche")
        rule.onNodeWithText("Prochains cours").performClick(); waitFor("Ton groupe"); Thread.sleep(1500); shot("lister")
        rule.runOnUiThread { vm.back() }; rule.waitForIdle()
        down = true
        rule.runOnUiThread { vm.refreshEdt() }; waitFor("Échec du refresh"); shot("echec")
    }

    @Test fun semaine() {
        Prefs(rule.activity.application).edtCompactWeek = true
        println("tour act=${Prefs(rule.activity).edtCompactWeek} app=${Prefs(rule.activity.application).edtCompactWeek}")
        start(Tab.Edt); waitFor("Mis à jour"); Thread.sleep(800); rule.waitForIdle()
        println("tour strip=${rule.onAllNodesWithText("8h").fetchSemanticsNodes().size} views=" + rule.activity.window.decorView.hashCode())
        shot("semaine")
        rule.runOnUiThread {
            val o = android.graphics.Bitmap.createBitmap(800, 1600, android.graphics.Bitmap.Config.ARGB_8888)
            rule.activity.window.decorView.draw(android.graphics.Canvas(o))
            val b = java.io.ByteArrayOutputStream()
            android.graphics.Bitmap.createScaledBitmap(o, 600, 1200, true).compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, b)
            android.util.Base64.encodeToString(b.toByteArray(), android.util.Base64.NO_WRAP).chunked(3000).forEachIndexed { i, x -> println("@@semaine2 $i $x") }
        }
    }

    @Test fun examens() {
        Prefs(rule.activity).apply { edtGroup = GROUPE; cacheSemestres("[{\"formsemestre_id\":1,\"titre\":\"S1\"}]"); cacheReleve("1", RELEVE); selectedSem = "1" }
        start(Tab.Exams); waitFor("prochaines semaines"); Thread.sleep(2500); shot("examens")
    }

    private companion object {
        const val GROUPE = "BUT1|1E"
        val RELEVE = """{"ues":{"UE1.1":{"ressources":{"R1.01":{"coef":12},"R1.02":{"coef":10},"R1.04":{"coef":5},"R1.07":{"coef":4},"R1.13":{"coef":8}},"saes":{"SAE1.02":{"coef":33}}},"UE1.2":{"ressources":{"R1.01":{"coef":4},"R1.04":{"coef":9},"R1.13":{"coef":6},"R1.14":{"coef":7}},"saes":{}}}}"""
    }
}
