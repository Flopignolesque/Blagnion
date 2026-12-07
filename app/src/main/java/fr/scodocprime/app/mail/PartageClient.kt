package fr.scodocprime.app.mail

import android.content.Context
import fr.scodocprime.app.data.AuthRequiredException
import fr.scodocprime.app.data.CasHttp
import fr.scodocprime.app.data.Credentials
import fr.scodocprime.app.data.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * Messagerie Partage (Zimbra) par son API REST, avec la session CAS de l'appli.
 * Si la session webmail a expiré, on rouvre le webmail : le CAS reconnaît son cookie,
 * ou on se reconnecte avec les identifiants enregistrés (jamais vers un nouvel hôte CAS).
 */
class PartageClient(context: Context, base: String, creds: Credentials?) {
    private val appContext = context.applicationContext
    private val base = base.trimEnd('/')
    private val http = CasHttp(context, creds)

    suspend fun inbox(limit: Int = 50): List<Mail> = withContext(Dispatchers.IO) {
        parseInbox(inboxJson(limit))
    }

    /** JSON brut de la boîte (mis en cache par l'appelant). */
    suspend fun inboxJson(limit: Int = 50): String = withContext(Dispatchers.IO) {
        authed("$base/home/~/inbox?fmt=json&limit=$limit") { isJson(it) }.body
    }

    suspend fun message(id: String): MailBody = withContext(Dispatchers.IO) {
        val r = authed("$base/home/~/?id=${java.net.URLEncoder.encode(id, "UTF-8")}") { isRawMail(it) }
        Mime.parse(r.bytes)
    }

    private fun isJson(r: CasHttp.Resp) = r.code == 200 && r.body.trimStart().startsWith("{")
    private fun isRawMail(r: CasHttp.Resp): Boolean {
        if (r.code != 200 || r.bytes.isEmpty()) return false
        val head = String(r.bytes, 0, minOf(r.bytes.size, 200), Charsets.ISO_8859_1).trimStart().lowercase()
        return !head.startsWith("<") && head.contains(':')
    }

    private fun authed(url: String, ok: (CasHttp.Resp) -> Boolean): CasHttp.Resp {
        val r = http.get(url)
        if (ok(r)) return r
        if (r.code == 404) throw IOException("Mail introuvable")
        val page = http.get("$base/")
        if (http.isLoginPage(page)) http.login(page, base, allowLearnCas = false, extraTrusted = Prefs(appContext).extraCasHosts)
        val again = http.get(url)
        if (ok(again)) return again
        throw AuthRequiredException("Session webmail expirée")
    }
}
