package fr.scodocprime.app.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class KnownSitesTest {
    private val other = "https://scodoc.autre-iut.fr"

    @Test fun theIutCasIsKnownInAdvance() {
        assertEquals("authc.univ-toulouse.fr", KnownSites.defaultCas(DEFAULT_URL))
        assertNull(KnownSites.defaultCas(other))
    }

    @Test fun theIutScodocOnlyTrustsUniversityLoginPages() {
        assertTrue(KnownSites.mayBeCas(DEFAULT_URL, "cas.univ-tlse2.fr"))
        assertFalse(KnownSites.mayBeCas(DEFAULT_URL, "pages-perso.univ-tlse2.fr"))
        assertFalse(KnownSites.mayBeCas(DEFAULT_URL, "iris.univ-tlse2.fr"))
        assertFalse(KnownSites.mayBeCas(DEFAULT_URL, "univ-toulouse.fr.evil.com"))
        assertFalse(KnownSites.mayBeCas(DEFAULT_URL, "login.example.com"))
        assertFalse(KnownSites.mayBeCas(DEFAULT_URL, "scodocetudiant.iut-blagnac.fr"))
    }

    @Test fun anotherScodocLearnsItsOwnCas() {
        assertTrue(KnownSites.mayBeCas(other, "cas.autre-univ.fr"))
        assertFalse(KnownSites.mayBeCas(other, "scodoc.autre-iut.fr"))
    }
}
