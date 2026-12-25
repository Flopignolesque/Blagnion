package fr.scodocprime.app.fake

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLConnection
import java.net.URLStreamHandler
import java.net.URLStreamHandlerFactory
import java.util.function.Function

object FakeWeb {
    class Request(val method: String, val url: URL, val headers: Map<String, String>, val body: String) {
        fun query(name: String): String? = url.query?.split('&')?.firstOrNull { it.startsWith("$name=") }?.substringAfter('=')
        val cookies: Map<String, String> get() = headers["Cookie"].orEmpty().split("; ").associate { it.substringBefore('=') to it.substringAfter('=', "") }
    }

    class Answer(val code: Int, val body: String = "", vararg val headers: Pair<String, String>)

    private const val SHARED = "blagnion.fakeweb"

    fun install(server: (Request) -> Answer) {
        System.getProperties()[SHARED] = Function<URL, URLConnection> { Connection(it, server) }
        runCatching { URL.setURLStreamHandlerFactory(Handlers) }
    }

    fun remove() {
        System.getProperties().remove(SHARED)
    }

    private object Handlers : URLStreamHandlerFactory {
        override fun createURLStreamHandler(protocol: String): URLStreamHandler? = if (protocol != "https") null else object : URLStreamHandler() {
            override fun getDefaultPort(): Int = 443

            override fun openConnection(url: URL): URLConnection {
                @Suppress("UNCHECKED_CAST")
                val open = System.getProperties()[SHARED] as? Function<URL, URLConnection> ?: throw IOException("pas de réseau dans les tests")
                return open.apply(url)
            }
        }
    }

    private class Connection(url: URL, private val server: (Request) -> Answer) : HttpURLConnection(url) {
        private val sent = ByteArrayOutputStream()
        private val asked = LinkedHashMap<String, String>()
        private val answer by lazy { server(Request(requestMethod, url, asked, sent.toString("UTF-8"))) }

        override fun connect() = Unit
        override fun disconnect() = Unit
        override fun usingProxy(): Boolean = false
        override fun setRequestProperty(key: String, value: String) {
            asked[key] = value
        }

        override fun getOutputStream(): OutputStream = sent
        override fun getResponseCode(): Int = answer.code
        override fun getHeaderField(name: String): String? = answer.headers.lastOrNull { it.first.equals(name, ignoreCase = true) }?.second
        override fun getHeaderFields(): Map<String, List<String>> = answer.headers.groupBy({ it.first }, { it.second })
        override fun getInputStream(): InputStream = answer.body.byteInputStream()
        override fun getErrorStream(): InputStream = answer.body.byteInputStream()
    }
}
