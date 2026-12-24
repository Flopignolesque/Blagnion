package fr.scodocprime.app.data

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CasTrustTest {
    private val cas = "https://cas.univ-tlse2.fr/cas/login?service=x"
    private val base = "https://mail.univ-tlse2.fr"
    private val trusted = setOf("cas.univ-tlse2.fr")

    @Test
    fun sendsToKnownCasOverHttps() {
        assertTrue(CasTrust.canSendPassword(cas, "https://cas.univ-tlse2.fr/cas/login", base, trusted))
    }

    @Test
    fun refusesHttpForm() {
        assertFalse(CasTrust.canSendPassword(cas, "http://cas.univ-tlse2.fr/cas/login", base, trusted))
        assertFalse(CasTrust.canSendPassword("http://cas.univ-tlse2.fr/cas/login", "https://cas.univ-tlse2.fr/cas/login", base, trusted))
    }

    @Test
    fun refusesFormOnOtherHost() {
        assertFalse(CasTrust.canSendPassword(cas, "https://evil.fr/steal", base, trusted))
    }

    @Test
    fun refusesUnknownHost() {
        assertFalse(CasTrust.canSendPassword("https://phish.fr/login", "https://phish.fr/login", base, trusted))
    }

    @Test
    fun serviceHostItselfIsTrusted() {
        assertTrue(CasTrust.canSendPassword("https://mail.univ-tlse2.fr/login", "https://mail.univ-tlse2.fr/login", base, emptySet()))
    }

    @Test
    fun theIutScodocNeverReceivesThePassword() {
        val login = "https://scodocetudiant.iut-blagnac.fr/login"
        assertFalse(CasTrust.canSendPassword(login, login, DEFAULT_URL, setOf("authc.univ-toulouse.fr")))
        val cas = "https://authc.univ-toulouse.fr/cas/login"
        assertTrue(CasTrust.canSendPassword(cas, cas, DEFAULT_URL, setOf("authc.univ-toulouse.fr")))
    }
}
