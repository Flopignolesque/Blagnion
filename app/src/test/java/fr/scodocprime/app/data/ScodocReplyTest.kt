package fr.scodocprime.app.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ScodocReplyTest {
    private val base = "https://scodocetudiant.iut-blagnac.fr"
    private val page = "$base/services/data.php?q=semestresEtudiant"

    @Test fun aDownServerIsNotAnExpiredSession() {
        for (code in listOf(500, 502, 503, 504)) assertIs<ServerDownException>(ScodocReply.failure(code, "<html>Bad Gateway</html>", page, base))
        assertIs<ServerDownException>(ScodocReply.failure(200, "<html><h1>Maintenance</h1></html>", page, base))
        assertEquals("ScoDoc ne répond pas (erreur 502)", ScodocReply.failure(502, "", page, base).message)
    }

    @Test fun realAuthProblemsStayAuthProblems() {
        assertIs<AuthRequiredException>(ScodocReply.failure(401, "", page, base))
        assertIs<AuthRequiredException>(ScodocReply.failure(403, "<html></html>", page, base))
        assertIs<AuthRequiredException>(ScodocReply.failure(200, "<html>CAS</html>", "https://auth.argus.univ-tlse2.fr/login", base))
    }

    @Test fun scodocErrorsAreReadCarefully() {
        assertTrue(ScodocReply.looksLikeAuth("Vous n'êtes pas connecté"))
        assertTrue(ScodocReply.looksLikeAuth("Authentification requise"))
        assertFalse(ScodocReply.looksLikeAuth("Impossible de se connecter à la base de données"))
        assertFalse(ScodocReply.looksLikeAuth("Erreur de connexion à ScoDoc"))
    }
}
