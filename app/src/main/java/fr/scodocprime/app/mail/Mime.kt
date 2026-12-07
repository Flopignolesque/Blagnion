package fr.scodocprime.app.mail

import java.nio.charset.Charset
import java.util.Base64

/** Corps d'un mail prêt à afficher : HTML (préféré) ou texte brut. */
data class MailBody(val html: String?, val text: String?, val attachments: List<String>)

/**
 * Décodeur MIME minimal pour afficher un mail brut (RFC 822) :
 * multipart (récursif), base64, quoted-printable, charsets.
 */
object Mime {
    private class Part(val headers: Map<String, String>, val body: ByteArray)

    fun parse(raw: ByteArray): MailBody {
        var html: String? = null
        var text: String? = null
        val atts = ArrayList<String>()
        fun walk(p: Part, depth: Int) {
            if (depth > 10) return
            val ct = p.headers["content-type"] ?: "text/plain"
            val type = ct.substringBefore(';').trim().lowercase()
            val disp = p.headers["content-disposition"]?.lowercase() ?: ""
            if (type.startsWith("multipart/")) {
                val b = param(ct, "boundary") ?: return
                split(p.body, b).forEach { walk(readPart(it), depth + 1) }
                return
            }
            val name = param(disp, "filename") ?: param(ct, "name")
            if (disp.startsWith("attachment") || (name != null && !type.startsWith("text/"))) {
                atts += name ?: type
                return
            }
            val decoded = decode(p.body, p.headers["content-transfer-encoding"])
            val s = String(decoded, charset(param(ct, "charset")))
            when (type) {
                "text/html" -> if (html == null) html = s
                "text/plain" -> if (text == null) text = s
            }
        }
        walk(readPart(raw), 0)
        return MailBody(html, text, atts)
    }

    private fun charset(name: String?): Charset = try {
        if (name == null) Charsets.UTF_8 else Charset.forName(name.trim('"'))
    } catch (e: Exception) {
        Charsets.UTF_8
    }

    /** Valeur d'un paramètre d'en-tête (`boundary="x"`, `charset=utf-8`). */
    fun param(header: String, key: String): String? {
        val re = Regex("""(?i)(?:^|;)\s*$key\s*=\s*("([^"]*)"|[^;\s]+)""")
        val m = re.find(header) ?: return null
        return m.groupValues[2].ifEmpty { m.groupValues[1].trim('"') }
    }

    private fun readPart(bytes: ByteArray): Part {
        val s = String(bytes, Charsets.ISO_8859_1)
        val sep = Regex("\r?\n\r?\n").find(s)
        val head = if (sep == null) s else s.substring(0, sep.range.first)
        val bodyStart = sep?.range?.last?.plus(1) ?: s.length
        val headers = HashMap<String, String>()
        var last: String? = null
        for (line in head.split(Regex("\r?\n"))) {
            if (line.isEmpty()) continue
            if ((line[0] == ' ' || line[0] == '\t') && last != null) {
                headers[last] = headers[last] + " " + line.trim()
                continue
            }
            val k = line.substringBefore(':', "").trim().lowercase()
            if (k.isEmpty()) continue
            headers[k] = line.substringAfter(':').trim()
            last = k
        }
        return Part(headers, s.substring(bodyStart).toByteArray(Charsets.ISO_8859_1))
    }

    private fun split(body: ByteArray, boundary: String): List<ByteArray> {
        val s = String(body, Charsets.ISO_8859_1)
        val delim = "--$boundary"
        val out = ArrayList<ByteArray>()
        var i = s.indexOf(delim)
        while (i >= 0) {
            var start = i + delim.length
            if (s.startsWith("--", start)) break
            start = s.indexOf('\n', start).let { if (it < 0) s.length else it + 1 }
            val next = s.indexOf(delim, start)
            val end = if (next < 0) s.length else next
            out += s.substring(start, end).trimEnd('\r', '\n').toByteArray(Charsets.ISO_8859_1)
            i = next
        }
        return out
    }

    private fun decode(b: ByteArray, enc: String?): ByteArray = when (enc?.trim()?.lowercase()) {
        "base64" -> try {
            Base64.getMimeDecoder().decode(b)
        } catch (e: IllegalArgumentException) {
            b
        }
        "quoted-printable" -> quotedPrintable(b)
        else -> b
    }

    private fun quotedPrintable(b: ByteArray): ByteArray {
        val out = java.io.ByteArrayOutputStream(b.size)
        var i = 0
        while (i < b.size) {
            val c = b[i].toInt().toChar()
            if (c == '=') {
                if (i + 1 < b.size && (b[i + 1] == '\n'.code.toByte())) { i += 2; continue }
                if (i + 2 < b.size && b[i + 1] == '\r'.code.toByte() && b[i + 2] == '\n'.code.toByte()) { i += 3; continue }
                if (i + 2 < b.size) {
                    val h = "${b[i + 1].toInt().toChar()}${b[i + 2].toInt().toChar()}".toIntOrNull(16)
                    if (h != null) { out.write(h); i += 3; continue }
                }
            }
            out.write(b[i].toInt())
            i++
        }
        return out.toByteArray()
    }
}
