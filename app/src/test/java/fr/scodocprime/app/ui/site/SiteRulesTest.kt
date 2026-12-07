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
}
