package fr.scodocprime.app.fake

import fr.scodocprime.app.data.DEFAULT_URL
import fr.scodocprime.app.data.KnownSites
import fr.scodocprime.app.fake.FakeWeb.Answer
import fr.scodocprime.app.fake.FakeWeb.Request
import java.net.URLDecoder
import java.net.UnknownHostException
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

class FakeUniversity {
    val passwords = ConcurrentHashMap<String, String>()
    val notes = ConcurrentHashMap<String, String>()
    val staff = ConcurrentHashMap.newKeySet<String>()
    val sentPasswords = AtomicInteger()
    private val sessions = ConcurrentHashMap<String, String>()
    private val number = AtomicInteger()

    @Volatile var offline = false
    @Volatile var loginDown = false
    @Volatile var reportsDown = false
    @Volatile var slow = 0L
    @Volatile var semesters = listOf(semester("900", 1, start = -60, end = 60))

    fun semester(id: String, number: Int, start: Long, end: Long): String {
        val today = LocalDate.now()
        return """{"formsemestre_id":"$id","titre_num":"BUT R&T semestre $number","date_debut_iso":"${today.plusDays(start)}","date_fin_iso":"${today.plusDays(end)}"}"""
    }

    fun grade(user: String, module: String, eval: Int, value: String, semester: String = "900") {
        notes["$user/$semester/$module/$eval"] = value
    }

    fun endSessions() = sessions.clear()

    private fun report(user: String, semester: String): String {
        val modules = notes.entries.map { it.key.split('/') + it.value }.filter { it[0] == user && it[1] == semester }.groupBy { it[2] }.toSortedMap()
        val list = modules.entries.joinToString(",") { (code, evals) ->
            val e = evals.sortedBy { it[3] }.joinToString(",") { """{"id":"${it[3]}","description":"DS${it[3]}","coef":"1","note":{"value":"${it[4]}"}}""" }
            """"$code":{"id":"$code","titre":"Matière $code","evaluations":[$e]}"""
        }
        return """{"relevé":{"etudiant":{"nomprenom":"Étudiant $user"},"semestre":{"notes":{"value":"12.00"}},"ressources":{$list}}}"""
    }

    private fun page(message: String = "") =
        """<html>$message<form method="post" action="/cas/login?service=x"><input type="text" name="username"><input type="password" name="password"><input type="hidden" name="execution" value="e1"></form></html>"""

    fun answer(r: Request): Answer {
        if (offline) throw UnknownHostException("hors ligne")
        if (slow > 0) Thread.sleep(slow)
        return when (r.url.host) {
            "scodocetudiant.iut-blagnac.fr" -> scodoc(r)
            KnownSites.IUT_CAS -> cas(r)
            else -> Answer(200, "<html>un autre site</html>")
        }
    }

    private fun scodoc(r: Request): Answer {
        val user = r.cookies["SESS"]?.let { sessions[it] }
        val ticket = r.query("ticket")
        return when {
            "data.php" in r.url.path && user == null -> Answer(200, """{"redirect":"services/doAuth.php?href=x"}""")
            "data.php" in r.url.path && reportsDown -> Answer(503, "maintenance")
            "data.php" in r.url.path && user in staff -> Answer(200, """{"erreur":"Problème de compte"}""")
            "data.php" in r.url.path && r.query("q") == "semestresEtudiant" -> Answer(200, semesters.joinToString(",", "[", "]"))
            "data.php" in r.url.path -> Answer(200, report(user!!, r.query("semestre")!!))
            ticket != null -> {
                val id = "s${number.incrementAndGet()}"
                sessions[id] = ticket
                Answer(302, "", "Set-Cookie" to "SESS=$id; Path=/", "Location" to "$DEFAULT_URL/")
            }
            "doAuth.php" in r.url.path -> Answer(302, "", "Location" to "https://${KnownSites.IUT_CAS}/cas/login?service=x")
            else -> Answer(200, "<html>accueil</html>")
        }
    }

    private fun cas(r: Request): Answer {
        fun back(user: String) = "Location" to "$DEFAULT_URL/services/doAuth.php?ticket=$user"
        if (r.method != "POST") return r.cookies["TGC"]?.takeIf { it.isNotEmpty() }?.let { Answer(302, "", back(it)) } ?: Answer(200, page())
        sentPasswords.incrementAndGet()
        if (loginDown) return Answer(503, "maintenance")
        val form = r.body.split('&').associate { it.substringBefore('=') to URLDecoder.decode(it.substringAfter('='), "UTF-8") }
        val user = form["username"].orEmpty()
        return if (passwords[user] != null && passwords[user] == form["password"]) Answer(302, "", "Set-Cookie" to "TGC=$user; Path=/cas/", back(user))
        else Answer(401, page("<p>Identifiant ou mot de passe incorrect.</p>"))
    }
}
