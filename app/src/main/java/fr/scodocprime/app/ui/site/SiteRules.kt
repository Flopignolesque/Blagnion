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

    /**
     * Correctif d'Iris sur téléphone (bug du site, aussi dans Chrome) : en défilant, la page remonte en haut, sans fin.
     * 1. Un nom de section sans espace (« TD_DecouverteArchitectureReseau… ») ou un badge élargit la page :
     *    Chrome agrandit alors la zone de mise en page (807 px pour 412 à l'écran) et l'écran n'en montre qu'un morceau.
     * 2. En défilant, Moodle surligne la section en cours dans l'index du cours (tiroir fermé, en position fixe)
     *    avec scrollIntoView : Chrome ramène alors le morceau visible jusqu'à cet élément, en haut de la zone.
     * Dézoomer au maximum cachait le bug (le morceau visible devient la zone entière).
     * Ici : tiroirs fermés retirés de la page (scrollIntoView n'y fait plus rien) et titres coupables d'aller à la ligne.
     * Le tiroir des messages (sans classe drawer-left/right) n'est pas touché.
     */
    const val IRIS_CSS =
        ".drawer.drawer-left:not(.show),.drawer.drawer-right:not(.show){display:none!important}" +
            "h1,h2,h3,h4,h5,h6,.sectionname,.activityname,.instancename,.breadcrumb-item{overflow-wrap:anywhere}" +
            ".course-section-header{flex-wrap:wrap}"

    /** Script qui ajoute la feuille [css] (identifiant [id]) une seule fois à la page. */
    fun styleJs(id: String, css: String): String {
        fun q(s: String) = "'" + s.replace("\\", "\\\\").replace("'", "\\'").replace("\n", "\\n").replace("<", "\\x3c") + "'"
        return "(function(){if(document.getElementById(${q(id)}))return;var s=document.createElement('style');" +
            "s.id=${q(id)};s.textContent=${q(css)};(document.head||document.documentElement).appendChild(s)})()"
    }
}
