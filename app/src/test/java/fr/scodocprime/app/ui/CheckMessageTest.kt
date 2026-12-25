package fr.scodocprime.app.ui

import fr.scodocprime.app.work.NotesWorker.Check
import fr.scodocprime.app.work.NotesWorker.Why
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CheckMessageTest {
    @Test fun aSuccessfulCheckSaysWhatWasFound() {
        assertEquals("Vérification faite, rien de nouveau", checkMessage(Check(Why.Ok), 0))
        assertEquals("Vérification faite, 1 nouvelle note", checkMessage(Check(Why.Ok), 1))
        assertEquals("Vérification faite, 3 nouvelles notes et 1 nouveau mail", checkMessage(Check(Why.Ok, mails = 1), 3))
        assertEquals("Vérification faite, 2 nouveaux mails", checkMessage(Check(Why.Ok, mails = 2), 0))
        assertEquals("Notes vérifiées, 1 nouvelle note. La messagerie n'a pas répondu.", checkMessage(Check(Why.Ok, mails = null), 1))
    }

    @Test fun aFailedCheckNeverPretendsItWorked() {
        for (why in Why.entries - Why.Ok) assertTrue(checkMessage(Check(why), 0).startsWith("Vérification impossible\u00A0: "), "$why")
    }
}
