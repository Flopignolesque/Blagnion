package fr.scodocprime.app.mail

import fr.scodocprime.app.data.CasLogin
import java.net.URI
import java.net.URLEncoder

object MailSso {
    const val BASE = "https://mail.univ-tlse2.fr"
    const val MAIL_HOST = "mail.univ-tlse2.fr"
    const val LOGIN_HOST = "auth.argus.univ-tlse2.fr"
    private const val PARTAGE_HOST = "sp.partage.renater.fr"
    private const val MAX_STEPS = 6

    class Page(val code: Int, val body: String, val url: String)

    interface Web {
        fun get(url: String): Page
        fun post(url: String, body: String, referer: String): Page
        fun sending() {}
    }

    sealed interface Outcome {
        data object Connected : Outcome
        data object BadPassword : Outcome
        data object LoginAgain : Outcome
        data class Refused(val host: String) : Outcome
        data class Unknown(val host: String, val code: Int, val afterPassword: Boolean = false) : Outcome
    }

    private fun secureHost(url: String): String? {
        val u = runCatching { URI(url) }.getOrNull() ?: return null
        if (u.scheme?.lowercase() != "https" || u.port != -1 || u.userInfo != null) return null
        return u.host?.lowercase()
    }

    private fun hostOf(url: String): String = runCatching { URI(url).host?.lowercase() }.getOrNull() ?: "?"

    fun maySendPassword(pageUrl: String, action: String): Boolean =
        secureHost(pageUrl) == LOGIN_HOST && secureHost(action) == LOGIN_HOST

    fun maySendSaml(pageUrl: String, action: String): Boolean {
        val hosts = setOf(MAIL_HOST, LOGIN_HOST, PARTAGE_HOST)
        return secureHost(pageUrl) in hosts && secureHost(action) in hosts
    }

    fun isInbox(p: Page): Boolean = p.code == 200 && p.body.trimStart().startsWith("{")

    private fun encode(fields: Map<String, String>): String =
        fields.entries.joinToString("&") { URLEncoder.encode(it.key, "UTF-8") + "=" + URLEncoder.encode(it.value, "UTF-8") }

    sealed interface Inbox {
        data class Ok(val json: String) : Inbox
        data class Failed(val outcome: Outcome) : Inbox
    }

    fun readInbox(web: Web, user: String, pass: String, limit: Int): Inbox {
        val url = "$BASE/home/~/inbox?fmt=json&limit=$limit"
        val first = web.get(url)
        if (isInbox(first)) return Inbox.Ok(first.body)
        val outcome = connect(web, user, pass)
        if (outcome != Outcome.Connected) return Inbox.Failed(outcome)
        val again = web.get(url)
        return if (isInbox(again)) Inbox.Ok(again.body) else Inbox.Failed(Outcome.Unknown(hostOf(again.url), again.code))
    }

    fun connect(web: Web, user: String, pass: String): Outcome {
        var page = web.get("$BASE/mail")
        var sent = false
        repeat(MAX_STEPS) {
            val login = CasLogin.findForm(page.body, page.url)
            val saml = CasLogin.findSamlForm(page.body, page.url)
            page = when {
                login != null -> {
                    if (sent) return if (CasLogin.saysWrongPassword(page.body)) Outcome.BadPassword else Outcome.LoginAgain
                    if (!maySendPassword(page.url, login.action)) return Outcome.Refused(hostOf(login.action))
                    sent = true
                    web.sending()
                    web.post(login.action, encode(login.fields + mapOf(login.userField to user, login.passField to pass)), page.url)
                }
                saml != null -> {
                    if (!maySendSaml(page.url, saml.action)) return Outcome.Refused(hostOf(saml.action))
                    web.post(saml.action, encode(saml.fields), page.url)
                }
                secureHost(page.url) == MAIL_HOST && page.code == 200 -> return Outcome.Connected
                else -> return Outcome.Unknown(hostOf(page.url), page.code, sent && page.code < 500 && secureHost(page.url) != MAIL_HOST)
            }
        }
        return Outcome.Unknown(hostOf(page.url), page.code, sent)
    }
}
