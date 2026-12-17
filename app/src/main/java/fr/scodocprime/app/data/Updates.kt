package fr.scodocprime.app.data

import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class AppUpdate(val version: String, val apkUrl: String)

object Updates {
    private const val REPO = "Flopignolesque/Blagnion"
    private const val LATEST = "https://api.github.com/repos/$REPO/releases/latest"
    private val versionRe = Regex("""v?(\d{1,6})\.(\d{1,6})\.(\d{1,6})""")

    private fun parts(v: String): List<Int>? = versionRe.matchEntire(v.trim())?.groupValues?.drop(1)?.map { it.toInt() }

    fun isNewer(candidate: String, current: String): Boolean {
        val a = parts(candidate) ?: return false
        val b = parts(current) ?: return false
        for (i in a.indices) if (a[i] != b[i]) return a[i] > b[i]
        return false
    }

    fun parse(json: String, current: String): AppUpdate? {
        val tag = JSONObject(json).getString("tag_name")
        val version = parts(tag)?.joinToString(".") ?: throw IOException("Version illisible")
        if (!isNewer(version, current)) return null
        return AppUpdate(version, "https://github.com/$REPO/releases/download/v$version/Blagnion.apk")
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
