package fr.scodocprime.app.data

import java.net.URI

/** Règles d'envoi du mot de passe à un formulaire de connexion (CAS ou service). */
object CasTrust {
    private fun host(u: String): String = try { URI(u).host?.lowercase() ?: "" } catch (e: Exception) { "" }
    private fun https(u: String) = u.startsWith("https://", ignoreCase = true)

    /**
     * Vrai si la page et la cible du formulaire sont en HTTPS, sur le même hôte,
     * et que cet hôte est un CAS de confiance ou le service lui-même.
     */
    fun canSendPassword(pageUrl: String, formAction: String, serviceBase: String, trusted: Set<String>): Boolean {
        val h = host(pageUrl)
        if (h.isEmpty() || !https(pageUrl) || !https(formAction) || host(formAction) != h) return false
        return h in trusted || h == host(serviceBase)
    }
}
