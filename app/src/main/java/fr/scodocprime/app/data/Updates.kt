package fr.scodocprime.app.data

import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class AppUpdate(val version: String, val size: Long, val sha256: String) {
    val apkUrl: String get() = "https://github.com/Flopignolesque/Blagnion/releases/download/v$version/$APK"

    fun toJson(): String = JSONObject().put("version", version).put("size", size).put("sha256", sha256).toString()

    companion object {
        const val APK = "Blagnion.apk"

        fun fromJson(json: String): AppUpdate? = try {
            JSONObject(json).let { AppUpdate(it.getString("version"), it.getLong("size"), it.getString("sha256")) }
        } catch (_: JSONException) {
            null
        }
    }
}

object Updates {
    private const val REPO = "Flopignolesque/Blagnion"
    private const val LATEST = "https://api.github.com/repos/$REPO/releases/latest"
    private const val MAX_SIZE = 200_000_000L
    private val shaRe = Regex("[0-9a-f]{64}")
    private val versionRe = Regex("""v?(\d{1,6})\.(\d{1,6})\.(\d{1,6})""")

    private fun parts(v: String): List<Int>? = versionRe.matchEntire(v.trim())?.groupValues?.drop(1)?.map { it.toInt() }

    fun isNewer(candidate: String, current: String): Boolean {
        val a = parts(candidate) ?: return false
        val b = parts(current) ?: return false
        for (i in a.indices) if (a[i] != b[i]) return a[i] > b[i]
        return false
    }

    fun parse(json: String, current: String): AppUpdate? {
        val release = JSONObject(json)
        val tag = release.getString("tag_name")
        val version = parts(tag)?.joinToString(".") ?: throw IOException("Version illisible")
        if (!isNewer(version, current)) return null
        val assets = release.optJSONArray("assets") ?: return null
        val apk = (0 until assets.length()).map { assets.getJSONObject(it) }.firstOrNull { it.optString("name") == AppUpdate.APK } ?: return null
        val size = apk.optLong("size")
        val sha = apk.optString("digest").removePrefix("sha256:")
        if (size !in 1..MAX_SIZE || !shaRe.matches(sha)) throw IOException("Fichier de mise à jour illisible")
        return AppUpdate(version, size, sha)
    }

    fun copyVerified(input: InputStream, output: OutputStream, update: AppUpdate, onProgress: (Float) -> Unit) {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        var total = 0L
        var percent = -1
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            total += n
            if (total > update.size) throw IOException("Le fichier reçu n'est pas le bon")
            digest.update(buffer, 0, n)
            output.write(buffer, 0, n)
            val p = (total * 100 / update.size).toInt()
            if (p != percent) {
                percent = p
                onProgress(p / 100f)
            }
        }
        if (total < update.size) throw IOException("Téléchargement interrompu")
        if (digest.digest().joinToString("") { "%02x".format(it) } != update.sha256) throw IOException("Le fichier reçu n'est pas le bon")
    }

    fun check(current: String): AppUpdate? {
        val c = URL(LATEST).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15000
            c.readTimeout = 15000
            c.setRequestProperty("Accept", "application/vnd.github+json")
            c.setRequestProperty("User-Agent", "Blagnion")
            val code = c.responseCode
            if (code == 403 || code == 429) throw IOException("Trop de recherches depuis ce réseau, réessaie plus tard")
            if (code != 200) throw IOException("GitHub ne répond pas correctement ($code)")
            return parse(c.inputStream.bufferedReader().use { it.readText() }, current)
        } finally {
            c.disconnect()
        }
    }
}
