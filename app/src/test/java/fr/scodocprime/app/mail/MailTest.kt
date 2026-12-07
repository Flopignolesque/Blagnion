package fr.scodocprime.app.mail

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MailTest {
    private val inbox = """
        {"m":[
          {"id":"258","f":"","d":1765000000000,"su":"","fr":"","e":[{"t":"t","a":"moi@univ-tlse2.fr"},{"t":"f","a":"scol@univ-tlse2.fr"}]},
          {"id":"257","f":"ua","d":1765100000000,"su":"Rattrapage R1.01","fr":"Bonjour, le rattrapage…","e":[{"t":"f","a":"x@univ-tlse2.fr","p":"Nom Prof"}]}
        ],"more":false}
    """.trimIndent()

    @Test
    fun parsesUnreadFlagSenderAndDate() {
        val l = parseInbox(inbox)
        assertEquals(listOf("257", "258"), l.map { it.id })
        val m = l[0]
        assertTrue(m.unread); assertTrue(m.attachment)
        assertEquals("Nom Prof", m.from); assertEquals("x@univ-tlse2.fr", m.fromAddr)
        assertEquals(1765100000000, m.date); assertEquals("Rattrapage R1.01", m.subject)
    }

    @Test
    fun missingSubjectAndSenderNameFallBack() {
        val m = parseInbox(inbox).single { it.id == "258" }
        assertEquals("(sans objet)", m.subject)
        assertEquals("scol@univ-tlse2.fr", m.from)
        assertFalse(m.unread)
    }

    @Test
    fun emptyMailboxGivesEmptyList() {
        assertEquals(emptyList(), parseInbox("{}"))
    }

    @Test
    fun newMailsOnlyAfterLastSeen() {
        val l = parseInbox(inbox)
        assertEquals(emptyList(), newMails(l, 0L))
        assertEquals(listOf("257"), newMails(l, 1765050000000).map { it.id })
        assertEquals(emptyList(), newMails(l, 1765100000000))
    }

    @Test
    fun mimePrefersHtmlAndDecodesQuotedPrintableAndBase64() {
        val raw = (
            "Subject: x\r\nContent-Type: multipart/mixed; boundary=\"OUT\"\r\n\r\n" +
                "--OUT\r\nContent-Type: multipart/alternative; boundary=IN\r\n\r\n" +
                "--IN\r\nContent-Type: text/plain; charset=utf-8\r\nContent-Transfer-Encoding: quoted-printable\r\n\r\n" +
                "R=C3=A9union demain =\r\n=C3=A0 10h\r\n" +
                "--IN\r\nContent-Type: text/html; charset=\"utf-8\"\r\nContent-Transfer-Encoding: base64\r\n\r\n" +
                java.util.Base64.getMimeEncoder().encodeToString("<p>Réunion</p>".toByteArray()) + "\r\n" +
                "--IN--\r\n" +
                "--OUT\r\nContent-Type: application/pdf; name=\"sujet.pdf\"\r\nContent-Disposition: attachment; filename=\"sujet.pdf\"\r\nContent-Transfer-Encoding: base64\r\n\r\nJVBERi0=\r\n" +
                "--OUT--\r\n"
            ).toByteArray(Charsets.ISO_8859_1)
        val b = Mime.parse(raw)
        assertEquals("<p>Réunion</p>", b.html)
        assertEquals("Réunion demain à 10h", b.text)
        assertEquals(listOf("sujet.pdf"), b.attachments)
    }

    @Test
    fun mimeSinglePartLatin1() {
        val raw = "Content-Type: text/plain; charset=iso-8859-1\n\nCafé".toByteArray(Charsets.ISO_8859_1)
        val b = Mime.parse(raw)
        assertEquals("Café", b.text); assertNull(b.html)
    }
}
