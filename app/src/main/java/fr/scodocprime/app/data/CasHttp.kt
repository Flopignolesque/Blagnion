package fr.scodocprime.app.data

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebSettings
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * HTTP avec suivi manuel des redirections et connexion CAS automatique.
 * Cookies partagés avec les WebView (CAS, passerelle ScoDoc, webmail Partage).
 * Utilisé par la passerelle ScoDoc et par la messagerie Partage.
 */
class CasHttp(context: Context, private val creds: Credentials?) {
    private val prefs = Prefs(context)
    private val cookies: CookieManager = CookieManager.getInstance().apply { setAcceptCookie(true) }
    private val userAgent: String = try {
        WebSettings.getDefaultUserAgent(context)
    } catch (e: Exception) {
        "Mozilla/5.0 (Linux; Android) ScodocPrime"
    }

    class Resp(val code: Int, val bytes: ByteArray, val url: String) {
        val body: String by lazy { String(bytes, Charsets.UTF_8) }
    }

    fun get(url: String): Resp = request(url)

    fun isLoginPage(r: Resp): Boolean = CasLogin.findForm(r.body, r.url) != null

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    fun host(u: String): String = try { URL(u).host.lowercase() } catch (e: Exception) { "" }
    private fun https(u: String) = u.startsWith("https://", ignoreCase = true)

    /**
     * Remplit et envoie le formulaire CAS. Le mot de passe n'est envoyé que si :
     * la page et la cible du formulaire sont en HTTPS, sur le même hôte, et cet hôte est
     * le CAS déjà connu (ou la passerelle elle-même). Une page atteinte depuis la passerelle
     * peut être apprise comme CAS uniquement lors d'une connexion tapée par l'utilisateur.
     */
    fun login(page: Resp, base: String, allowLearnCas: Boolean, extraTrusted: Set<String> = emptySet()) {
        val c = creds ?: throw AuthRequiredException()
        // Mot de passe déjà refusé : on ne le renvoie pas (évite de bloquer le compte).
        if (prefs.credsRejected) throw BadCredentialsException()
        val form = CasLogin.findForm(page.body, page.url) ?: throw AuthRequiredException()
        val pageHost = host(page.url)
        val trusted = setOfNotNull(prefs.casHost) + extraTrusted + (if (allowLearnCas) setOf(pageHost) else emptySet())
        if (!https(base) || !CasTrust.canSendPassword(page.url, form.action, base, trusted)) {
            throw AuthRequiredException("Page de connexion non reconnue : mot de passe non envoyé")
        }
        val fields = LinkedHashMap(form.fields)
        fields[form.userField] = c.user
        fields[form.passField] = c.pass
        val post = fields.entries.joinToString("&") { enc(it.key) + "=" + enc(it.value) }
        val res = request(form.action, post, referer = page.url)
        if (CasLogin.findForm(res.body, res.url) != null) {
            prefs.credsRejected = true
            throw BadCredentialsException()
        }
        if (pageHost != host(base) && allowLearnCas) prefs.casHost = pageHost
    }

    /** Requête HTTP avec suivi manuel des redirections (multi-domaines, cookies gérés à chaque saut). */
    fun request(startUrl: String, postBody: String? = null, referer: String? = null): Resp {
        var url = startUrl
        var body = postBody
        repeat(20) {
            val c = URL(url).openConnection() as HttpURLConnection
            try {
                c.instanceFollowRedirects = false
                c.connectTimeout = 15_000
                c.readTimeout = 25_000
                c.setRequestProperty("User-Agent", userAgent)
                c.setRequestProperty("Accept", "application/json, text/html;q=0.9, */*;q=0.8")
                c.setRequestProperty("Accept-Language", "fr-FR,fr;q=0.9")
                cookies.getCookie(url)?.let { c.setRequestProperty("Cookie", it) }
                val b = body
                if (b != null) {
                    c.requestMethod = "POST"
                    c.doOutput = true
                    c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                    if (referer != null) {
                        c.setRequestProperty("Referer", referer)
                        val ru = URL(referer)
                        c.setRequestProperty("Origin", "${ru.protocol}://${ru.authority}")
                    }
                    c.outputStream.use { it.write(b.toByteArray(Charsets.UTF_8)) }
                }
                val code = c.responseCode
                c.headerFields.forEach { (k, v) ->
                    if (k != null && k.equals("Set-Cookie", ignoreCase = true)) v.forEach { cookies.setCookie(url, it) }
                }
                if (code in 300..399) {
                    val loc = c.getHeaderField("Location") ?: return Resp(code, ByteArray(0), url)
                    url = URL(URL(url), loc).toString()
                    if (code != 307 && code != 308) body = null
                    return@repeat
                }
                val stream = if (code >= 400) c.errorStream else c.inputStream
                val bytes = stream?.use { it.readBytes() } ?: ByteArray(0)
                cookies.flush()
                return Resp(code, bytes, url)
            } finally {
                c.disconnect()
            }
        }
        throw IOException("Trop de redirections")
    }
}
