package fr.scodocprime.app.data

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebSettings
import java.net.CookiePolicy
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder

interface CookieJar {
    fun header(url: String): String?
    fun store(url: String, setCookie: List<String>)
    fun flush() {}
    fun forget(url: String)
}

class WebViewJar : CookieJar {
    private val cookies: CookieManager = CookieManager.getInstance().apply { setAcceptCookie(true) }
    override fun header(url: String): String? = cookies.getCookie(url)
    override fun store(url: String, setCookie: List<String>) = setCookie.forEach { cookies.setCookie(url, it) }
    override fun flush() = cookies.flush()
    override fun forget(url: String) {
        val all = cookies.getCookie(url) ?: return
        val folder = URL(url).path.substringBeforeLast('/')
        val paths = setOf("/", folder.ifEmpty { "/" }, "$folder/")
        val domains = listOf("") + generateSequence(URL(url).host) { it.substringAfter('.') }.takeWhile { '.' in it }.map { "; Domain=$it" }
        for (part in all.split(';')) {
            val name = part.substringBefore('=').trim()
            if (name.isNotEmpty()) for (path in paths) for (domain in domains) cookies.setCookie(url, "$name=; Max-Age=0; Path=$path$domain")
        }
        cookies.flush()
    }
}

class MemoryJar : CookieJar {
    private val cookies = java.net.CookieManager(null, CookiePolicy.ACCEPT_ORIGINAL_SERVER)
    override fun header(url: String): String? =
        cookies.get(URI(url), emptyMap())["Cookie"]?.joinToString("; ")?.ifEmpty { null }
    override fun store(url: String, setCookie: List<String>) = cookies.put(URI(url), mapOf("Set-Cookie" to setCookie))
    override fun forget(url: String) {
        cookies.cookieStore.removeAll()
    }
}

private const val MAX_BODY = 20 * 1024 * 1024

class CasHttp(
    context: Context,
    private val creds: Credentials?,
    private val jar: CookieJar = WebViewJar(),
    private val upgradeHosts: Set<String> = emptySet(),
    private val typed: Boolean = false,
    private val epoch: Int = Session.epoch,
    private val trace: (String, Int) -> Unit = { _, _ -> },
) {
    private val prefs = Prefs(context)
    private val userAgent: String = try {
        WebSettings.getDefaultUserAgent(context)
    } catch (e: Exception) {
        "Mozilla/5.0 (Linux; Android) ScodocPrime"
    }

    class Resp(val code: Int, val bytes: ByteArray, val url: String) {
        val body: String by lazy { String(bytes, Charsets.UTF_8) }
    }

    fun get(url: String): Resp = request(url)

    fun clearSession(base: String) = jar.forget(base)

    fun isLoginPage(r: Resp): Boolean = CasLogin.findForm(r.body, r.url) != null

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    fun host(u: String): String = try { URL(u).host.lowercase() } catch (e: Exception) { "" }
    private fun https(u: String) = u.startsWith("https://", ignoreCase = true)

    fun login(page: Resp, base: String, allowLearnCas: Boolean) {
        val c = creds ?: throw AuthRequiredException()
        if (!typed && prefs.credsRejected) throw BadCredentialsException()
        if (!typed && prefs.casFails >= 2) throw CasStepException()
        val form = CasLogin.findForm(page.body, page.url) ?: throw AuthRequiredException()
        val pageHost = host(page.url)
        val learn = allowLearnCas && KnownSites.mayBeCas(base, pageHost)
        val trusted = setOfNotNull(prefs.casHost) + (if (learn) setOf(pageHost) else emptySet())
        if (!https(base) || !CasTrust.canSendPassword(page.url, form.action, base, trusted)) {
            throw AuthRequiredException("Page de connexion non reconnue : mot de passe non envoyé")
        }
        val fields = LinkedHashMap(form.fields)
        fields[form.userField] = c.user
        fields[form.passField] = c.pass
        val post = fields.entries.joinToString("&") { enc(it.key) + "=" + enc(it.value) }
        val res = request(form.action, post, referer = page.url)
        if (CasLogin.findForm(res.body, res.url) != null) {
            val wrong = CasLogin.saysWrongPassword(res.body)
            if (!typed) {
                prefs.casFails += 1
                if (wrong || prefs.casFails >= 2) prefs.credsRejected = true
            }
            if (wrong || !typed && prefs.credsRejected) throw BadCredentialsException()
            throw LoginRetryException("La connexion à l'université n'a pas abouti, nouvel essai à la prochaine mise à jour")
        }
        if (host(res.url) != host(base)) {
            if (res.code >= 500) throw ServerDownException("Le site de connexion de l'université ne répond pas (erreur ${res.code})")
            if (!typed) prefs.casFails += 1
            throw CasStepException()
        }
        if (!typed) prefs.casFails = 0
        if (learn) prefs.casHost = pageHost
    }

    private fun readLimited(input: java.io.InputStream): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        while (true) {
            val n = input.read(buf)
            if (n < 0) return out.toByteArray()
            if (out.size() + n > MAX_BODY) throw ClearError("réponse trop volumineuse")
            out.write(buf, 0, n)
        }
    }

    private fun stillSignedIn() {
        if (epoch != Session.epoch) throw ClearError("tu t'es déconnecté entre-temps")
    }

    fun request(startUrl: String, postBody: String? = null, referer: String? = null): Resp {
        var url = startUrl
        var body = postBody
        repeat(20) {
            stillSignedIn()
            if (url.startsWith("http://", ignoreCase = true) && host(url) in upgradeHosts && URL(url).port == -1) url = "https" + url.substring(4)
            if (!https(url)) throw ClearError("connexion non sécurisée refusée")
            val c = URL(url).openConnection() as HttpURLConnection
            try {
                c.instanceFollowRedirects = false
                c.connectTimeout = 15_000
                c.readTimeout = 25_000
                c.setRequestProperty("User-Agent", userAgent)
                c.setRequestProperty("Accept", "application/json, text/html;q=0.9, */*;q=0.8")
                c.setRequestProperty("Accept-Language", "fr-FR,fr;q=0.9")
                jar.header(url)?.let { c.setRequestProperty("Cookie", it) }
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
                stillSignedIn()
                trace(host(url), code)
                c.headerFields.forEach { (k, v) ->
                    if (k != null && k.equals("Set-Cookie", ignoreCase = true)) jar.store(url, v)
                }
                if (code in 300..399) {
                    val loc = c.getHeaderField("Location") ?: return Resp(code, ByteArray(0), url)
                    val next = URL(URL(url), loc).toString()
                    if (code != 307 && code != 308) body = null
                    else if (body != null && host(next) != host(url)) throw ClearError("redirection refusée, formulaire renvoyé vers un autre site")
                    url = next
                    return@repeat
                }
                val stream = if (code >= 400) c.errorStream else c.inputStream
                val bytes = stream?.use { readLimited(it) } ?: ByteArray(0)
                jar.flush()
                return Resp(code, bytes, url)
            } finally {
                c.disconnect()
            }
        }
        throw ClearError("trop de redirections")
    }
}
