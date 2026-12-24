package fr.scodocprime.app.mail

import fr.scodocprime.app.mail.MailSso.Outcome
import fr.scodocprime.app.mail.MailSso.Page
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MailSsoTest {
    private val login = "https://auth.argus.univ-tlse2.fr/saml/singleSignOn"
    private val consumer = "https://mail.univ-tlse2.fr/saml/acs"

    private fun loginPage(url: String = login, action: String = "/saml/singleSignOn") = Page(
        200,
        """<form action="$action" method="post"><input type="hidden" name="token" value="t&amp;1"/>
           <input type="text" name="user"/><input type="password" name="password"/></form>""",
        url,
    )

    private fun samlPage(action: String) = Page(
        200,
        """<body onload="document.forms[0].submit()"><form action="$action" method="post">
           <input type="hidden" name="SAMLResponse" value="PHg+Cg=="/><input type="hidden" name="RelayState" value="r"/></form>""",
        login,
    )

    private class Fake(val first: Page, vararg next: Page) : MailSso.Web {
        val queue = ArrayDeque(next.toList())
        val posts = ArrayList<Pair<String, String>>()
        override fun get(url: String) = first
        override fun post(url: String, body: String, referer: String): Page {
            posts += url to body
            return queue.removeFirst()
        }
    }

    private val mailbox = Page(200, "<html>Zimbra</html>", "https://mail.univ-tlse2.fr/mail")

    @Test fun logsInThenForwardsTheSamlAnswer() {
        val web = Fake(loginPage(), samlPage(consumer), mailbox)
        assertEquals(Outcome.Connected, MailSso.connect(web, "prenom.nom", "p&ss"))
        assertEquals(listOf(login, consumer), web.posts.map { it.first })
        assertEquals("token=t%261&user=prenom.nom&password=p%26ss", web.posts[0].second)
        assertEquals("SAMLResponse=PHg%2BCg%3D%3D&RelayState=r", web.posts[1].second)
    }

    @Test fun alreadyConnectedSendsNothing() {
        val web = Fake(mailbox)
        assertEquals(Outcome.Connected, MailSso.connect(web, "u", "p"))
        assertTrue(web.posts.isEmpty())
    }

    @Test fun wrongPasswordIsTriedOnlyOnce() {
        val refused = Page(200, loginPage().body.replace("<form", "<div class=\"errors\">Mauvais identifiant ou mot de passe.</div><form"), login)
        val web = Fake(loginPage(), refused)
        assertEquals(Outcome.BadPassword, MailSso.connect(web, "u", "p"))
        assertEquals(1, web.posts.size)
    }

    @Test fun loginPageComingBackWithoutErrorIsNotARefusal() {
        val web = Fake(loginPage(), loginPage())
        assertEquals(Outcome.LoginAgain, MailSso.connect(web, "u", "p"))
        assertEquals(1, web.posts.size)
    }

    @Test fun passwordNeverLeavesTheLoginPortal() {
        val pages = listOf(
            loginPage(action = "https://evil.example/x"),
            loginPage(action = "http://auth.argus.univ-tlse2.fr/x"),
            loginPage(action = "https://auth.argus.univ-tlse2.fr.evil.com/x"),
            loginPage(action = "https://auth.argus.univ-tlse2.fr:8443/x"),
            loginPage(url = "https://autre.univ-tlse2.fr/login"),
        )
        for (p in pages) {
            val web = Fake(p)
            assertTrue(MailSso.connect(web, "u", "p") is Outcome.Refused)
            assertTrue(web.posts.isEmpty())
        }
    }

    @Test fun samlAnswerGoesOnlyToKnownHosts() {
        val web = Fake(loginPage(), samlPage("https://evil.example/acs"))
        assertEquals(Outcome.Refused("evil.example"), MailSso.connect(web, "u", "p"))
        assertEquals(1, web.posts.size)
        assertFalse(MailSso.maySendSaml(login, "http://mail.univ-tlse2.fr/acs"))
    }

    @Test fun inboxIsReadDirectlyWhenTheSessionIsAlive() {
        val web = Fake(Page(200, " {\"m\":[]}", "https://mail.univ-tlse2.fr/home/~/inbox"))
        assertEquals(MailSso.Inbox.Ok(" {\"m\":[]}"), MailSso.readInbox(web, "u", "p", 5))
        assertTrue(web.posts.isEmpty())
    }

    @Test fun expiredSessionReconnectsThenReads() {
        var connected = false
        val web = object : MailSso.Web {
            override fun get(url: String) = when {
                "inbox" !in url -> loginPage()
                connected -> Page(200, "{}", url)
                else -> Page(401, "", url)
            }
            override fun post(url: String, body: String, referer: String): Page {
                if ("password" in body) return samlPage(consumer)
                connected = true
                return mailbox
            }
        }
        assertEquals(MailSso.Inbox.Ok("{}"), MailSso.readInbox(web, "u", "p", 5))
    }

    @Test fun extraStepIsReportedNotGuessed() {
        val web = Fake(loginPage(), Page(200, "<p>Code à usage unique</p>", login))
        assertEquals(Outcome.Unknown("auth.argus.univ-tlse2.fr", 200, afterPassword = true), MailSso.connect(web, "u", "p"))
    }
}
