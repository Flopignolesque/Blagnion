package fr.scodocprime.app.mail

import org.json.JSONObject

/** Un mail de la boîte de réception Partage (Zimbra). */
data class Mail(
    val id: String,
    val subject: String,
    val from: String,
    val fromAddr: String,
    val date: Long,
    val preview: String,
    val unread: Boolean,
    val attachment: Boolean,
)

/**
 * Lit la réponse REST Zimbra `/home/~/inbox?fmt=json` :
 * `{"m":[{"id":"257","f":"ua","d":1765100000000,"su":"Sujet","fr":"Début…","e":[{"t":"f","a":"x@y","p":"Nom"}]}]}`.
 * Drapeaux `f` : u = non lu, a = pièce jointe.
 */
fun parseInbox(json: String): List<Mail> {
    val arr = JSONObject(json).optJSONArray("m") ?: return emptyList()
    return (0 until arr.length()).mapNotNull { i ->
        val m = arr.optJSONObject(i) ?: return@mapNotNull null
        val id = m.optString("id").takeIf { it.isNotEmpty() } ?: return@mapNotNull null
        val flags = m.optString("f", "")
        var addr = ""
        var name = ""
        m.optJSONArray("e")?.let { e ->
            for (j in 0 until e.length()) {
                val p = e.optJSONObject(j) ?: continue
                if (p.optString("t") == "f") {
                    addr = p.optString("a", "")
                    name = p.optString("p", "").ifEmpty { p.optString("d", "") }
                    break
                }
            }
        }
        Mail(
            id = id,
            subject = m.optString("su", "").trim().ifEmpty { "(sans objet)" },
            from = name.ifEmpty { addr }.ifEmpty { "(expéditeur inconnu)" },
            fromAddr = addr,
            date = m.optLong("d", 0L),
            preview = m.optString("fr", "").trim(),
            unread = 'u' in flags,
            attachment = 'a' in flags,
        )
    }.sortedByDescending { it.date }
}

/**
 * Mails à notifier : non lus, arrivés après [lastSeen].
 * Premier passage ([lastSeen] = 0) : rien, pour ne pas notifier toute la boîte d'un coup.
 */
fun newMails(list: List<Mail>, lastSeen: Long): List<Mail> =
    if (lastSeen <= 0L) emptyList() else list.filter { it.unread && it.date > lastSeen }
