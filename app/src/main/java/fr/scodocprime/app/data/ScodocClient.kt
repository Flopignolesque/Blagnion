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

/**
 * Client de la passerelle "ScoDoc étudiant" (services/data.php).
 * Les cookies sont partagés avec la WebView de connexion (CAS). Si des identifiants sont fournis,
 * le client se reconnecte tout seul au CAS quand la session expire.
 */
class ScodocClient(
    context: Context,
    base: String,
    private val creds: Credentials? = null,
    /** true = connexion tapée par l'utilisateur : autorise à (ré)apprendre l'hôte du CAS. */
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

    /**
     * Notes de toute la promo pour une évaluation (même requête que le bouton histogramme du site).
     * @return la liste des notes, ou null s'il y a trop peu d'étudiants ("too low").
     */
    suspend fun listeNotes(evalId: String): List<Double>? = withContext(Dispatchers.IO) {
        val arr = getData("listeNotes", "&eval=" + enc(evalId)) as? JSONArray
            ?: throw IOException("Réponse inattendue du serveur")
        if (arr.length() > 0 && arr.opt(0).toString() == "too low") return@withContext null
        (0 until arr.length()).mapNotNull { arr.opt(it)?.toString()?.replace(',', '.')?.toDoubleOrNull() }
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun parseJson(body: String): Any? {
        val t = body.trim().removePrefix("﻿")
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
        while (true) {
            val r = request(url)
            val parsed = parseJson(r.body)
            if (parsed is JSONObject && parsed.has("redirect")) {
                // Session passerelle expirée : on passe par le CAS (cookie TGC encore valide, ou reconnexion).
                if (attempts++ >= 2) throw AuthRequiredException()
                val page = request(URL(URL("$base/"), parsed.getString("redirect")).toString())
                if (CasLogin.findForm(page.body, page.url) != null) login(page)
                continue
            }
            if (parsed is JSONObject && (parsed.has("erreur") || parsed.has("error"))) {
                val msg = parsed.optString("erreur", parsed.optString("error", "Erreur"))
                if (msg.contains("auth", true) || msg.contains("connect", true)) {
                    if (attempts++ >= 2) throw AuthRequiredException()
                    val page = request("$base/services/doAuth.php?href=" + enc("$base/"))
                    if (CasLogin.findForm(page.body, page.url) != null) login(page)
                    continue
                }
                throw IOException(msg)
            }
            if (parsed != null) return parsed
            if (CasLogin.findForm(r.body, r.url) != null && attempts++ < 2) {
                login(r)
                continue
            }
            if (r.code == 401 || r.code == 403 || r.body.trimStart().startsWith("<")) throw AuthRequiredException()
            throw IOException("Réponse inattendue du serveur (${r.code})")
        }
    }
}
