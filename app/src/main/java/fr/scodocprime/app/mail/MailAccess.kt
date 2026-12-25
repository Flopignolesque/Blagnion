package fr.scodocprime.app.mail

import android.content.Context
import fr.scodocprime.app.data.CasHttp
import fr.scodocprime.app.data.CookieJar
import fr.scodocprime.app.data.CredentialStore
import fr.scodocprime.app.data.Credentials
import fr.scodocprime.app.data.MemoryJar
import fr.scodocprime.app.data.Prefs
import fr.scodocprime.app.data.Session
import fr.scodocprime.app.data.WebViewJar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

sealed interface MailResult {
    data class Ok(val mails: List<Mail>) : MailResult
    data object NoCredentials : MailResult
    data object BadPassword : MailResult
    data object Offline : MailResult
    data class Blocked(val detail: String, val afterPassword: Boolean = false, val sent: Boolean = false) : MailResult
}

object MailAccess {
    suspend fun read(ctx: Context, prefs: Prefs, limit: Int, epoch: Int = Session.epoch): MailResult = withContext(Dispatchers.IO) {
        val creds = CredentialStore(prefs).forAutoLogin() ?: return@withContext MailResult.NoCredentials
        if (prefs.mailCredsRejected) return@withContext MailResult.BadPassword
        val first = attempt(ctx, WebViewJar(), creds, limit, epoch)
        val result = if (first is MailResult.Blocked && !first.sent) attempt(ctx, MemoryJar(), creds, limit, epoch) else first
        when (result) {
            MailResult.BadPassword -> prefs.mailCredsRejected = true
            is LoginAgain -> {
                val fails = prefs.mailFails + 1
                prefs.mailFails = fails
                if (fails >= 2) {
                    prefs.mailCredsRejected = true
                    return@withContext MailResult.BadPassword
                }
                return@withContext MailResult.Blocked("Connexion à la messagerie non aboutie, nouvel essai plus tard")
            }
            is MailResult.Blocked -> if (result.afterPassword) {
                prefs.mailFails += 1
                if (prefs.mailFails >= 2) prefs.mailCredsRejected = true
            }
            is MailResult.Ok -> prefs.mailFails = 0
            else -> {}
        }
        result
    }

    private object LoginAgain : MailResult

    private fun attempt(ctx: Context, jar: CookieJar, creds: Credentials, limit: Int, epoch: Int): MailResult {
        var sent = false
        val steps = ArrayList<String>()
        val http = CasHttp(ctx, null, jar, setOf(MailSso.MAIL_HOST), epoch = epoch) { host, code -> steps += "$code $host" }
        val web = object : MailSso.Web {
            override fun get(url: String) = page(http.get(url))
            override fun post(url: String, body: String, referer: String) = page(http.request(url, body, referer))
            override fun sending() { sent = true }
            private fun page(r: CasHttp.Resp) = MailSso.Page(r.code, r.body, r.url)
        }
        fun blocked(why: String, afterPassword: Boolean = false) = MailResult.Blocked((listOf(why) + steps).joinToString("\n"), afterPassword, sent)
        return try {
            when (val r = MailSso.readInbox(web, creds.user, creds.pass, limit)) {
                is MailSso.Inbox.Ok -> MailResult.Ok(parseInbox(r.json))
                is MailSso.Inbox.Failed -> when (val o = r.outcome) {
                    MailSso.Outcome.BadPassword -> MailResult.BadPassword
                    MailSso.Outcome.LoginAgain -> LoginAgain
                    is MailSso.Outcome.Refused -> blocked("Site non prévu : ${o.host}")
                    is MailSso.Outcome.Unknown -> blocked("Étape inconnue : ${o.code} ${o.host}", o.afterPassword)
                    MailSso.Outcome.Connected -> blocked("Boîte illisible")
                }
            }
        } catch (e: IOException) {
            if (steps.isEmpty()) MailResult.Offline else blocked("Connexion coupée")
        } catch (e: Exception) {
            blocked("Réponse illisible")
        }
    }
}
