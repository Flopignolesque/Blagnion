package fr.scodocprime.app.data

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CasLoginTest {
    private fun page(extra: String) = """
        <html><head><script>var t = "Identifiant ou mot de passe incorrect";</script></head><body>
        $extra
        <form method="post" action="/cas/login"><input type="text" name="username"/>
        <input type="password" name="password"/><a href="/reset">Mot de passe oublié ?</a></form></body></html>
    """.trimIndent()

    @Test fun aRealErrorMessageMeansRefused() {
        assertTrue(CasLogin.saysWrongPassword(page("""<div id="msg" class="errors">Mauvais identifiant / mot de passe.</div>""")))
        assertTrue(CasLogin.saysWrongPassword(page("""<div class="alert alert-danger">Invalid credentials.</div>""")))
        assertTrue(CasLogin.saysWrongPassword(page("""<p>L'identifiant ou le mot de passe est incorrect.</p>""")))
        assertTrue(CasLogin.saysWrongPasswordText("Nom d'utilisateur ou mot de passe invalide"))
    }

    @Test fun aLoginPageAloneIsNotARefusal() {
        assertFalse(CasLogin.saysWrongPassword(page("<h1>Connexion</h1><p>Saisissez votre identifiant et votre mot de passe.</p>")))
        assertFalse(CasLogin.saysWrongPasswordText("Votre session a expiré. Identifiant Mot de passe Mot de passe oublié ?"))
    }
}
