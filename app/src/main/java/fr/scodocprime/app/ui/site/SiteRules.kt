package fr.scodocprime.app.ui.site

/** Règles des sites intégrés (Kotlin pur, testées). */
object SiteRules {
    /** Domaines de la fac et de la messagerie Partage (RENATER), sous-domaines compris. */
    private val DOMAINS = listOf("univ-tlse2.fr", "partage.renater.fr")

    /** L'hôte reste dans l'onglet (site lui-même, fac, Partage, CAS de confiance) ; sinon → navigateur. */
    fun isInside(host: String, startHost: String, trusted: Set<String>): Boolean =
        host == startHost || host in trusted || DOMAINS.any { host == it || host.endsWith(".$it") }

    /**
     * Ouvrir dans le navigateur seulement un lien vraiment touché, dans la page principale, vers un autre site.
     * Une redirection (même juste après un toucher) ou une sous-page ne quitte jamais l'onglet,
     * sinon la connexion (CAS → Partage) serait coupée en plein milieu.
     */
    fun openExternally(host: String, startHost: String, trusted: Set<String>, hasGesture: Boolean, isRedirect: Boolean, isMainFrame: Boolean): Boolean =
        hasGesture && !isRedirect && isMainFrame && !isInside(host, startHost, trusted)

    /**
     * Index de l'historique où revenir en sautant les pages du CAS (sinon le CAS renverrait
     * aussitôt sur le site). null = rien avant : on quitte l'onglet.
     */
    fun backTarget(hosts: List<String>, current: Int, trusted: Set<String>): Int? {
        for (i in current - 1 downTo 0) if (hosts[i] !in trusted) return i
        return null
    }

    /**
     * Adresse https équivalente si [url] est en http vers un site de la fac (port par défaut), sinon null.
     * Partage renvoie vers http://mail.univ-tlse2.fr/mail après la connexion ; Android bloque le http.
     */
    fun httpsUpgrade(url: String, startHost: String, trusted: Set<String>): String? {
        val u = runCatching { java.net.URI(url) }.getOrNull() ?: return null
        val h = u.host?.lowercase() ?: return null
        if (u.scheme?.lowercase() != "http" || u.port != -1 || !isInside(h, startHost, trusted)) return null
        return "https" + url.substring(url.indexOf(':'))
    }

    /** Ce que fait l'onglet Iris (Moodle) après un chargement de page. */
    sealed class Moodle {
        data object Stay : Moodle()
        data object Login : Moodle()
        data class GoTo(val url: String) : Moodle()
    }

    /**
     * Page en invité (« connecté anonymement ») : une seule tentative de connexion ;
     * connecté avec une page en attente : on y retourne. Les pages /login/ sont laissées au CAS.
     */
    fun moodleNext(path: String, loggedIn: Boolean, pending: String?, tried: Boolean): Moodle = when {
        path.startsWith("/login/") -> Moodle.Stay
        loggedIn -> if (pending != null) Moodle.GoTo(pending) else Moodle.Stay
        !tried -> Moodle.Login
        else -> Moodle.Stay
    }
}
