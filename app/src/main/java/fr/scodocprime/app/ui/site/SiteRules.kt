package fr.scodocprime.app.ui.site

object SiteRules {
    fun isUniversity(host: String): Boolean = fr.scodocprime.app.data.KnownSites.isUniversity(host)

    fun isInside(host: String, startHost: String, trusted: Set<String>): Boolean =
        host == startHost || host in trusted || isUniversity(host)

    fun isUsual(host: String, startHost: String, trusted: Set<String>): Boolean =
        host == startHost || host in trusted || host in fr.scodocprime.app.data.KnownSites.LOGIN_PAGES || host.endsWith(".renater.fr")

    fun openExternally(host: String, startHost: String, trusted: Set<String>, isMainFrame: Boolean): Boolean =
        isMainFrame && !isInside(host, startHost, trusted)

    private const val MAIL_LOGIN = "auth.argus.univ-tlse2.fr"

    fun autoSubmits(host: String, casHost: String?): Boolean = host == casHost || host == MAIL_LOGIN

    fun arrived(host: String, startHost: String): Boolean = host == startHost

    fun mayOfferFill(host: String, declined: Set<String>): Boolean = host !in declined && host in fr.scodocprime.app.data.KnownSites.LOGIN_PAGES

    fun backTarget(hosts: List<String>, current: Int, trusted: Set<String>): Int? {
        for (i in current - 1 downTo 0) if (hosts[i] !in trusted) return i
        return null
    }

    fun httpsUpgrade(url: String, startHost: String, trusted: Set<String>): String? {
        val u = runCatching { java.net.URI(url) }.getOrNull() ?: return null
        val h = u.host?.lowercase() ?: return null
        if (u.scheme?.lowercase() != "http" || u.port != -1 || !isInside(h, startHost, trusted)) return null
        return "https" + url.substring(url.indexOf(':'))
    }

    sealed class Moodle {
        data object Stay : Moodle()
        data object Login : Moodle()
        data class GoTo(val url: String) : Moodle()
    }

    fun moodleNext(path: String, loggedIn: Boolean, pending: String?, tried: Boolean): Moodle = when {
        path.startsWith("/login/") -> Moodle.Stay
        loggedIn -> if (pending != null) Moodle.GoTo(pending) else Moodle.Stay
        !tried -> Moodle.Login
        else -> Moodle.Stay
    }

    const val IRIS_CSS =
        ".drawer.drawer-left:not(.show),.drawer.drawer-right:not(.show){display:none!important}" +
            "h1,h2,h3,h4,h5,h6,.sectionname,.activityname,.instancename,.breadcrumb-item{overflow-wrap:anywhere}" +
            ".course-section-header{flex-wrap:wrap}"

    fun styleJs(id: String, css: String): String {
        fun q(s: String) = "'" + s.replace("\\", "\\\\").replace("'", "\\'").replace("\n", "\\n").replace("<", "\\x3c") + "'"
        return "(function(){if(document.getElementById(${q(id)}))return;var s=document.createElement('style');" +
            "s.id=${q(id)};s.textContent=${q(css)};(document.head||document.documentElement).appendChild(s)})()"
    }
}
