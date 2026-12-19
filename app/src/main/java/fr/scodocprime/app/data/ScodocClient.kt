package fr.scodocprime.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.URL
import java.net.URLEncoder

open class AuthRequiredException(msg: String = "Connexion requise") : Exception(msg)
class BadCredentialsException : AuthRequiredException("Identifiants refusés par le CAS")
class LoginRetryException(msg: String) : AuthRequiredException(msg)
class ServerDownException(msg: String) : IOException(msg)

object ScodocReply {
    private val authWords = Regex("authentifi|non connect|pas connect|connexion requise|session|identifi|login", RegexOption.IGNORE_CASE)

    fun looksLikeAuth(msg: String): Boolean = authWords.containsMatchIn(msg)

    fun failure(code: Int, body: String, url: String, base: String): Exception = when {
        code == 401 || code == 403 -> AuthRequiredException()
        code >= 500 -> ServerDownException("ScoDoc ne répond pas (erreur $code)")
        host(url) != host(base) -> AuthRequiredException()
        body.trimStart().startsWith("<") -> ServerDownException("ScoDoc renvoie une page d'erreur")
        else -> IOException("Réponse inattendue du serveur ($code)")
    }

    private fun host(u: String) = try { URL(u).host.lowercase() } catch (_: Exception) { "" }
}

class ScodocClient(
    context: Context,
    base: String,
    private val creds: Credentials? = null,
    private val interactive: Boolean = false,
) {
    private val base = base.trimEnd('/')
    private val prefs = Prefs(context)
    private val http = CasHttp(context, creds)

    private fun request(url: String) = http.request(url)
    private fun login(page: CasHttp.Resp) = http.login(page, base, allowLearnCas = interactive || prefs.casHost == null)

    suspend fun semestres(): Pair<List<Semestre>, String> = withContext(Dispatchers.IO) {
        val raw = getData("semestresEtudiant")
        Parser.semestres(raw) to raw.toString()
    }

    suspend fun releve(semId: String): JSONObject = withContext(Dispatchers.IO) {
        getData("relevéEtudiant", "&semestre=" + enc(semId)) as? JSONObject
            ?: throw IOException("Réponse inattendue du serveur")
    }

    suspend fun listeNotes(evalId: String): List<Double>? = withContext(Dispatchers.IO) {
        val arr = getData("listeNotes", "&eval=" + enc(evalId)) as? JSONArray
            ?: throw IOException("Réponse inattendue du serveur")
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
            val r = request(url)
            val parsed = parseJson(r.body)
            if (parsed is JSONObject && parsed.has("redirect")) {
                if (attempts++ >= 2) throw AuthRequiredException()
                val page = request(URL(URL("$base/"), parsed.getString("redirect")).toString())
                if (CasLogin.findForm(page.body, page.url) != null) login(page)
                continue
            }
            if (parsed is JSONObject && (parsed.has("erreur") || parsed.has("error"))) {
                val msg = parsed.optString("erreur", parsed.optString("error", "Erreur"))
                if (msg.contains("Problème de compte", true) && !sessionReset) {
                    sessionReset = true
                    http.clearSession("$base/")
                    val page = request("$base/services/doAuth.php?href=" + enc("$base/"))
                    if (CasLogin.findForm(page.body, page.url) != null) login(page)
                    continue
                }
                if (ScodocReply.looksLikeAuth(msg) && attempts++ < 2) {
                    val page = request("$base/services/doAuth.php?href=" + enc("$base/"))
                    if (CasLogin.findForm(page.body, page.url) == null) throw ServerDownException("ScoDoc : $msg")
                    login(page)
                    continue
                }
                throw ServerDownException("ScoDoc : $msg")
            }
            if (parsed != null) return parsed
            if (CasLogin.findForm(r.body, r.url) != null && attempts++ < 2) {
                login(r)
                continue
            }
            throw ScodocReply.failure(r.code, r.body, r.url, base)
        }
    }
}
