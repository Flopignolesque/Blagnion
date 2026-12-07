package fr.scodocprime.app.ui.site

/** Règles des sites intégrés (Kotlin pur, testées). */
object SiteRules {
    private const val UNI = "univ-tlse2.fr"

    /** L'hôte reste dans l'onglet (site lui-même, université, CAS de confiance) ; sinon → navigateur. */
    fun isInside(host: String, startHost: String, trusted: Set<String>): Boolean =
        host == startHost || host == UNI || host.endsWith(".$UNI") || host in trusted

    /**
     * Index de l'historique où revenir en sautant les pages du CAS (sinon le CAS renverrait
     * aussitôt sur le site). null = rien avant : on quitte l'onglet.
     */
    fun backTarget(hosts: List<String>, current: Int, trusted: Set<String>): Int? {
        for (i in current - 1 downTo 0) if (hosts[i] !in trusted) return i
        return null
    }
}
