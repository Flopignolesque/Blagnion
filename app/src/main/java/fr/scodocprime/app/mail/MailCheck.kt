package fr.scodocprime.app.mail

import android.content.Context
import fr.scodocprime.app.data.CasHttp
import fr.scodocprime.app.data.CookieJar
import fr.scodocprime.app.data.Credentials
import fr.scodocprime.app.data.MemoryJar
import fr.scodocprime.app.data.WebViewJar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object MailCheck {
    private const val INBOX = "${MailSso.BASE}/home/~/inbox?fmt=json&limit=1"

    suspend fun run(ctx: Context, creds: Credentials?): String = withContext(Dispatchers.IO) {
        buildString {
            append("A. Avec la session de l'onglet Mails\n")
            append(part(ctx, WebViewJar(), null))
            append("\n\nB. Connexion complète depuis zéro\n")
            append(if (creds == null) "Non testée : aucun identifiant enregistré." else part(ctx, MemoryJar(), creds))
        }
    }

    private fun part(ctx: Context, jar: CookieJar, creds: Credentials?): String {
        val steps = ArrayList<String>()
        val http = CasHttp(ctx, null, jar, setOf(MailSso.MAIL_HOST)) { host, code -> steps += "$code $host" }
        val result = try {
            val connected = creds?.let { MailSso.connect(web(http), it.user, it.pass) } ?: MailSso.Outcome.Connected
            when (connected) {
                MailSso.Outcome.Connected -> {
                    steps += "lecture de la boîte"
                    val r = http.get(INBOX)
                    if (MailSso.isInbox(MailSso.Page(r.code, r.body, r.url))) "Réussi : boîte lisible" else "Échec : boîte non lisible (${r.code})"
                }
                MailSso.Outcome.BadPassword -> "Échec : identifiants refusés par le portail"
                is MailSso.Outcome.Refused -> "Arrêt : site non prévu (${connected.host}), rien ne lui a été envoyé"
                is MailSso.Outcome.Unknown -> "Arrêt : étape inconnue (${connected.code} ${connected.host})"
            }
        } catch (e: Exception) {
            "Échec : ${e.javaClass.simpleName}"
        }
        return (listOf(result) + steps).joinToString("\n")
    }

    private fun web(http: CasHttp) = object : MailSso.Web {
        override fun get(url: String) = page(http.get(url))
        override fun post(url: String, body: String, referer: String) = page(http.request(url, body, referer))
        private fun page(r: CasHttp.Resp) = MailSso.Page(r.code, r.body, r.url)
    }
}
