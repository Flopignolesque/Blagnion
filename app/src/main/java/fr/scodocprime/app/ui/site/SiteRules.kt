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
}
