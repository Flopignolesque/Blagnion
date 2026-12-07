package fr.scodocprime.app.mail

import android.content.Context
import fr.scodocprime.app.data.AuthRequiredException
import fr.scodocprime.app.data.CasHttp
import fr.scodocprime.app.data.Credentials
import fr.scodocprime.app.data.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/** Page d'accueil de l'ENT, point de départ pour trouver le webmail au premier passage. */
const val ENT_URL = "https://ent.univ-tlse2.fr"

/**
 * Messagerie Partage (Zimbra) par son API REST, avec la session CAS de l'appli.
 * Si la session webmail a expiré, on rouvre le webmail : le CAS reconnaît son cookie,
 * ou on se reconnecte avec les identifiants enregistrés (jamais vers un nouvel hôte CAS).
 */
class PartageClient(context: Context, base: String, creds: Credentials?) {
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
        if (http.isLoginPage(page)) http.login(page, base, allowLearnCas = false)
        val again = http.get(url)
        if (ok(again)) return again
        throw AuthRequiredException("Session webmail expirée")
    }

    companion object {
        /**
         * Le site [origin] (https://hôte) est-il un webmail Zimbra où l'on est connecté ?
         * Sert à reconnaître la boîte mail pendant que l'utilisateur navigue dans l'ENT.
         * Aucune connexion n'est tentée ici.
         */
        suspend fun probe(context: Context, origin: String): Boolean = withContext(Dispatchers.IO) {
            if (!origin.startsWith("https://")) return@withContext false
            try {
                val r = CasHttp(context, null).get("${origin.trimEnd('/')}/home/~/inbox?fmt=json&limit=1")
                r.code == 200 && r.body.trimStart().startsWith("{")
            } catch (e: Exception) {
                false
            }
        }

        /** Non-lus de la boîte en cache (badge de l'onglet). */
        fun cachedUnread(prefs: Prefs): Int {
            val json = prefs.mailCache ?: return 0
            val read = prefs.mailRead
            return try { parseInbox(json).count { it.unread && it.id !in read } } catch (e: Exception) { 0 }
        }
    }
}
