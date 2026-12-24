package fr.scodocprime.app.data

import java.net.URI

object CasTrust {
    private fun host(u: String): String = try { URI(u).host?.lowercase() ?: "" } catch (e: Exception) { "" }
    private fun https(u: String) = u.startsWith("https://", ignoreCase = true)

    fun canSendPassword(pageUrl: String, formAction: String, serviceBase: String, trusted: Set<String>): Boolean {
        val h = host(pageUrl)
        if (h.isEmpty() || !https(pageUrl) || !https(formAction) || host(formAction) != h) return false
        return h in trusted || h == host(serviceBase) && KnownSites.defaultCas(serviceBase) == null
    }
}
