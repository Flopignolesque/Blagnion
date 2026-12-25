package fr.scodocprime.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.net.URL
import java.net.URLEncoder

open class AuthRequiredException(msg: String = "Connexion requise") : Exception(msg)
class BadCredentialsException : AuthRequiredException("Identifiants refusés par l'université")
class LoginRetryException(msg: String) : AuthRequiredException(msg)
class CasStepException : AuthRequiredException("L'université demande une étape de connexion en plus")
class ServerDownException(msg: String) : ClearError(msg)
class NoReportException : ClearError("Ce compte n'a pas de relevé étudiant dans ScoDoc")

object ScodocReply {
    private val authWords = Regex("authentifi|non connect|pas connect|connexion requise|session|identifi|login", RegexOption.IGNORE_CASE)

    fun looksLikeAuth(msg: String): Boolean = authWords.containsMatchIn(msg)

    fun failure(code: Int, body: String, url: String, base: String): Exception = when {
        code == 401 || code == 403 -> AuthRequiredException()
        code >= 500 -> ServerDownException("ScoDoc ne répond pas (erreur $code)")
        host(url) != host(base) -> AuthRequiredException()
        body.trimStart().startsWith("<") -> ServerDownException("ScoDoc renvoie une page d'erreur")
        else -> ClearError("réponse inattendue du serveur, code $code")
    }

    private fun host(u: String) = try { URL(u).host.lowercase() } catch (_: Exception) { "" }
}

class ScodocClient(
    context: Context,
    base: String,
    private val creds: Credentials? = null,
    private val interactive: Boolean = false,
    epoch: Int = Session.epoch,
    jar: CookieJar = WebViewJar(),
) {
    private val base = base.trimEnd('/')
    private val prefs = Prefs(context)
    private val http = CasHttp(context, creds, jar, typed = interactive, epoch = epoch)

    private fun request(url: String) = http.request(url)

    private fun reconnect(seen: Int, page: () -> CasHttp.Resp) {
        val login = {
            val p = page()
            if (http.isLoginPage(p)) http.login(p, base, allowLearnCas = interactive || prefs.casHost == null)
        }
        if (creds == null) login() else gate.pass(seen, always = interactive, login)
    }

    suspend fun ping() = withContext(Dispatchers.IO) {
        val r = request("$base/services/data.php?q=semestresEtudiant")
        if (parseJson(r.body) == null && !http.isLoginPage(r)) throw ClearError("cette adresse n'est pas celle d'un ScoDoc")
    }

    fun forgetSession() {
        http.clearSession("$base/")
        prefs.casHost?.let { http.clearSession("https://$it/cas/login") }
    }

    suspend fun semestres(): Pair<List<Semestre>, String> = withContext(Dispatchers.IO) {
        val raw = getData("semestresEtudiant")
        Parser.semestres(raw) to raw.toString()
    }

    suspend fun releve(semId: String): JSONObject = withContext(Dispatchers.IO) {
        getData("relevéEtudiant", "&semestre=" + enc(semId)) as? JSONObject
            ?: throw ClearError("réponse inattendue du serveur")
    }

    suspend fun listeNotes(evalId: String): List<Double>? = withContext(Dispatchers.IO) {
        val arr = getData("listeNotes", "&eval=" + enc(evalId)) as? JSONArray
            ?: throw ClearError("réponse inattendue du serveur")
        if (arr.length() > 0 && arr.opt(0).toString() == "too low") return@withContext null
        (0 until arr.length()).mapNotNull { arr.opt(it)?.toString()?.replace(',', '.')?.toDoubleOrNull() }
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun parseJson(body: String): Any? {
        val t = body.trim().removePrefix("\uFEFF")
        return try {
            when {
                t.startsWith("{") -> JSONObject(t)
                t.startsWith("[") -> JSONArray(t)
                else -> null
            }
        } catch (e: JSONException) {
            null
        }
    }

    private fun getData(q: String, extra: String = ""): Any {
        val url = "$base/services/data.php?q=${enc(q)}$extra"
        var attempts = 0
        var sessionReset = false
        while (true) {
            val seen = gate.tries
            val r = request(url)
            val parsed = parseJson(r.body)
            if (parsed is JSONObject && parsed.has("redirect")) {
                if (attempts++ >= 2) throw AuthRequiredException()
                reconnect(seen) { request(URL(URL("$base/"), parsed.getString("redirect")).toString()) }
                continue
            }
            if (parsed is JSONObject && (parsed.has("erreur") || parsed.has("error"))) {
                val msg = parsed.optString("erreur", parsed.optString("error", "Erreur"))
                if (msg.contains("Problème de compte", true)) {
                    if (sessionReset) throw NoReportException()
                    sessionReset = true
                    reconnect(seen) {
                        http.clearSession("$base/")
                        request("$base/services/doAuth.php?href=" + enc("$base/"))
                    }
                    continue
                }
                if (ScodocReply.looksLikeAuth(msg) && attempts++ < 2) {
                    reconnect(seen) {
                        request("$base/services/doAuth.php?href=" + enc("$base/")).also { if (!http.isLoginPage(it)) throw ServerDownException("ScoDoc\u00A0: $msg") }
                    }
                    continue
                }
                throw ServerDownException("ScoDoc\u00A0: $msg")
            }
            if (parsed != null) return parsed
            if (http.isLoginPage(r) && attempts++ < 2) {
                reconnect(seen) { r }
                continue
            }
            throw ScodocReply.failure(r.code, r.body, r.url, base)
        }
    }

    private companion object {
        val gate = LoginGate()
    }
}
