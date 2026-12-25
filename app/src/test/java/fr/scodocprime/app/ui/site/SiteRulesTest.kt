package fr.scodocprime.app.ui.site

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SiteRulesTest {
    private val cas = setOf("cas.univ-tlse2.fr")

    @Test
    fun universitySubdomainsStayInside() {
        assertTrue(SiteRules.isInside("mail.univ-tlse2.fr", "mail.univ-tlse2.fr", cas))
        assertTrue(SiteRules.isInside("ent.univ-tlse2.fr", "mail.univ-tlse2.fr", cas))
        assertTrue(SiteRules.isInside("univ-tlse2.fr", "mail.univ-tlse2.fr", cas))
        assertTrue(SiteRules.isInside("cas.univ-tlse2.fr", "iris.univ-tlse2.fr", cas))
    }

    @Test
    fun theAddressIsShownAwayFromTheUsualSites() {
        for (h in listOf("mail.univ-tlse2.fr", "auth.argus.univ-tlse2.fr", "authc.univ-toulouse.fr", "partage.renater.fr", "sp.partage.renater.fr"))
            assertTrue(SiteRules.isUsual(h, "mail.univ-tlse2.fr", cas), h)
        for (h in listOf("pages-perso.univ-tlse2.fr", "authc.univ-toulouse.fr.exemple.com", "google.com"))
            assertFalse(SiteRules.isUsual(h, "mail.univ-tlse2.fr", cas), h)
    }

    @Test
    fun lookalikeDomainGoesOutside() {
        assertFalse(SiteRules.isInside("eviluniv-tlse2.fr", "mail.univ-tlse2.fr", cas))
        assertFalse(SiteRules.isInside("google.com", "mail.univ-tlse2.fr", cas))
    }

    @Test
    fun backSkipsCasPages() {
        val h = listOf("ent.univ-tlse2.fr", "cas.univ-tlse2.fr", "mail.univ-tlse2.fr")
        assertEquals(0, SiteRules.backTarget(h, current = 2, trusted = cas))
    }

    @Test
    fun backLeavesTabWhenOnlyCasBehind() {
        val h = listOf("cas.univ-tlse2.fr", "mail.univ-tlse2.fr")
        assertNull(SiteRules.backTarget(h, current = 1, trusted = cas))
        assertNull(SiteRules.backTarget(listOf("mail.univ-tlse2.fr"), current = 0, trusted = cas))
    }

    @Test
    fun partagePlatformStaysInside() {
        assertTrue(SiteRules.isInside("sp.partage.renater.fr", "mail.univ-tlse2.fr", cas))
        assertTrue(SiteRules.isInside("partage.renater.fr", "mail.univ-tlse2.fr", cas))
        assertFalse(SiteRules.isInside("renater.fr.evil.com", "mail.univ-tlse2.fr", cas))
    }

    @Test
    fun outsidePagesLeaveTheTabEvenAfterARedirect() {
        assertTrue(SiteRules.openExternally("sp.evil.fr", "mail.univ-tlse2.fr", cas, isMainFrame = true))
        assertTrue(SiteRules.openExternally("x.fr", "mail.univ-tlse2.fr", cas, isMainFrame = true))
        assertFalse(SiteRules.openExternally("ads.evil.fr", "mail.univ-tlse2.fr", cas, isMainFrame = false))
        assertFalse(SiteRules.openExternally("cas.univ-tlse2.fr", "mail.univ-tlse2.fr", cas, isMainFrame = true))
        assertFalse(SiteRules.openExternally("authc.univ-toulouse.fr", "iris.univ-tlse2.fr", emptySet(), isMainFrame = true))
    }

    @Test
    fun fillIsOnlyOfferedOnUniversitySites() {
        assertTrue(SiteRules.mayOfferFill("cas.univ-tlse2.fr", emptySet()))
        assertFalse(SiteRules.mayOfferFill("cas.univ-tlse2.fr", setOf("cas.univ-tlse2.fr")))
        assertFalse(SiteRules.mayOfferFill("blog.univ-tlse2.fr", emptySet()))
        assertFalse(SiteRules.mayOfferFill("univ-tlse2.fr.evil.com", emptySet()))
        assertFalse(SiteRules.mayOfferFill("login-ent.com", emptySet()))
    }

    @Test
    fun irisAndTheMailboxNeverGetThePassword() {
        for (h in listOf("iris.univ-tlse2.fr", "mail.univ-tlse2.fr")) {
            assertFalse(SiteRules.mayOfferFill(h, emptySet()), h)
            assertFalse(SiteRules.autoSubmits(h, "authc.univ-toulouse.fr"), h)
        }
        assertTrue(SiteRules.autoSubmits("authc.univ-toulouse.fr", "authc.univ-toulouse.fr"))
        assertTrue(SiteRules.autoSubmits("auth.argus.univ-tlse2.fr", "authc.univ-toulouse.fr"))
        assertFalse(SiteRules.autoSubmits("cas.univ-tlse2.fr", "authc.univ-toulouse.fr"))
    }

    @Test
    fun aLoginOnlyCountsOnceBackOnTheRequestedSite() {
        assertTrue(SiteRules.arrived("mail.univ-tlse2.fr", "mail.univ-tlse2.fr"))
        assertFalse(SiteRules.arrived("auth.argus.univ-tlse2.fr", "mail.univ-tlse2.fr"))
    }

    @Test fun insecureRedirectToUniversityIsUpgradedToHttps() {
        assertEquals("https://mail.univ-tlse2.fr/mail", SiteRules.httpsUpgrade("http://mail.univ-tlse2.fr/mail", "mail.univ-tlse2.fr", emptySet()))
        assertEquals("https://mail.univ-tlse2.fr/mail?a=1#x", SiteRules.httpsUpgrade("http://mail.univ-tlse2.fr/mail?a=1#x", "mail.univ-tlse2.fr", emptySet()))
    }

    @Test fun insecureOutsideOrAlreadySecureIsNotTouched() {
        assertEquals(null, SiteRules.httpsUpgrade("http://evil.example/mail", "mail.univ-tlse2.fr", emptySet()))
        assertEquals(null, SiteRules.httpsUpgrade("https://mail.univ-tlse2.fr/mail", "mail.univ-tlse2.fr", emptySet()))
        assertEquals(null, SiteRules.httpsUpgrade("http://mail.univ-tlse2.fr:8080/mail", "mail.univ-tlse2.fr", emptySet()))
    }

    @Test fun moodleGuestPageTriggersOneLogin() {
        assertEquals(SiteRules.Moodle.Login, SiteRules.moodleNext("/course/index.php", loggedIn = false, pending = null, tried = false))
        assertEquals(SiteRules.Moodle.Stay, SiteRules.moodleNext("/course/index.php", loggedIn = false, pending = null, tried = true))
    }

    @Test fun moodleLoginPagesAreLeftAlone() {
        assertEquals(SiteRules.Moodle.Stay, SiteRules.moodleNext("/login/index.php", loggedIn = false, pending = "x", tried = false))
    }

    @Test fun moodleReturnsToTargetOnceLoggedIn() {
        val t = "https://iris.univ-tlse2.fr/course/index.php?categoryid=560"
        assertEquals(SiteRules.Moodle.GoTo(t), SiteRules.moodleNext("/my/", loggedIn = true, pending = t, tried = true))
        assertEquals(SiteRules.Moodle.Stay, SiteRules.moodleNext("/my/", loggedIn = true, pending = null, tried = true))
    }

    private fun literalAfter(js: String, prefix: String): String {
        var i = js.indexOf(prefix) + prefix.length
        check(js[i] == '\'')
        val out = StringBuilder()
        while (js[++i] != '\'') {
            if (js[i] != '\\') { out.append(js[i]); continue }
            when (val c = js[++i]) {
                'n' -> out.append('\n')
                'x' -> { out.append(js.substring(i + 1, i + 3).toInt(16).toChar()); i += 2 }
                else -> out.append(c)
            }
        }
        return out.toString()
    }

    @Test fun styleScriptCarriesTheCssIntact() {
        val css = "a::after{content:'x\\y'}\n</style><script>"
        val js = SiteRules.styleJs("fix", css)
        assertEquals(css, literalAfter(js, "s.textContent="))
        assertEquals("fix", literalAfter(js, "s.id="))
        assertFalse("</" in js)
    }

    @Test fun irisCssHidesOnlyClosedSideDrawers() {
        val rules = SiteRules.IRIS_CSS.split('}').filter { it.isNotBlank() }
        val hide = rules.single { "display:none" in it }
        assertTrue(hide.substringBefore('{').split(',').all { it.startsWith(".drawer.drawer-") && it.endsWith(":not(.show)") })
    }
}
