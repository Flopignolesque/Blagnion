package fr.scodocprime.app.ui.site

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import fr.scodocprime.app.data.ClearError
import fr.scodocprime.app.data.netMessage
import fr.scodocprime.app.ui.HAS_PASSWORD_JS
import fr.scodocprime.app.ui.MainViewModel
import fr.scodocprime.app.ui.PAGE_TEXT_JS
import fr.scodocprime.app.work.Notifier
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

const val MAIL_URL = "https://mail.univ-tlse2.fr/mail"
const val IRIS_URL = "https://iris.univ-tlse2.fr/course/index.php?categoryid=560"
private const val IRIS_LOGIN_URL = "https://iris.univ-tlse2.fr/login/index.php"

class SiteState(val startUrl: String) {
    var web: WebView? = null
    var progress by mutableIntStateOf(0)
    var askFill by mutableStateOf<String?>(null)
    var filledOn by mutableStateOf<String?>(null)
    var outside by mutableStateOf<String?>(null)
    var autoSubmitted = false
    val declined = HashSet<String>()
    var lastTick: Int? = null
    var fileCallback: ValueCallback<Array<Uri>>? = null
    var launchChooser: ((Intent) -> Unit)? = null

    var blank by mutableStateOf(false)
    var failed by mutableStateOf<String?>(null)
    var pendingTarget: String? = null
    var loginTried = false
    var doc by mutableStateOf<DocPreview?>(null)
    var generation by mutableIntStateOf(0)

    fun rendererGone(view: WebView) {
        (view.parent as? android.view.ViewGroup)?.removeView(view)
        if (web === view) web = null
        view.destroy()
        autoSubmitted = false
        progress = 0
        generation++
    }

    fun closeDoc() {
        doc?.job?.cancel()
        doc = null
    }
}

class SiteWebViews {
    private val states = HashMap<String, SiteState>()
    fun get(key: String, startUrl: String) = states.getOrPut(key) { SiteState(startUrl) }
    fun destroyAll() {
        states.values.forEach { s -> s.web?.let { (it.parent as? ViewGroup)?.removeView(it); it.destroy() }; s.web = null }
        states.clear()
    }
}

private fun host(u: String?): String = runCatching { Uri.parse(u).host?.lowercase() }.getOrNull() ?: ""

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SiteTab(state: SiteState, vm: MainViewModel, refreshTick: Int) {
    val chooser = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        state.fileCallback?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(res.resultCode, res.data))
        state.fileCallback = null
    }
    LaunchedEffect(refreshTick) {
        val last = state.lastTick
        state.lastTick = refreshTick
        if (last != null && last != refreshTick) {
            state.autoSubmitted = false
            state.web?.reload()
        }
    }
    SideEffect { state.launchChooser = { chooser.launch(it) } }

    fun trusted(): Set<String> = setOfNotNull(vm.prefs.casHost) + vm.prefs.extraCasHosts

    BackHandler {
        val w = state.web
        val list = w?.copyBackForwardList()
        val target = if (list == null) null else SiteRules.backTarget(
            (0 until list.size).map { host(list.getItemAtIndex(it).url) }, list.currentIndex, trusted(),
        )
        if (w != null && list != null && target != null) w.goBackOrForward(target - list.currentIndex) else vm.back()
    }
    BackHandler(enabled = state.doc != null) { state.closeDoc() }

    fun fill(view: WebView) {
        val h = host(view.url)
        if (h.isEmpty()) return
        val auto = SiteRules.autoSubmits(h, vm.prefs.casHost)
        val submit = auto && vm.autoLogin && !state.autoSubmitted && !vm.prefs.credsRejected
        vm.fillScript(submit, h)?.let {
            if (submit) state.autoSubmitted = true
            state.filledOn = if (auto) null else h
            view.evaluateJavascript(it, null)
        }
    }

    Column(Modifier.fillMaxSize()) {
        state.askFill?.let { h ->
            Surface(color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Remplir avec tes identifiants Blagnion sur $h ?", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = { state.declined += h; state.askFill = null }) { Text("Non") }
                    TextButton(onClick = {
                        vm.prefs.extraCasHosts = vm.prefs.extraCasHosts + h
                        state.askFill = null
                        state.web?.takeIf { host(it.url) == h }?.let { fill(it) }
                    }) { Text("Remplir") }
                }
            }
        }
        state.filledOn?.let { h ->
            Surface(color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Identifiants remplis sur $h. Vérifie l'adresse, puis appuie toi-même sur Connexion.", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = { state.filledOn = null }) { Text("OK") }
                }
            }
        }
        state.outside?.let { h ->
            Surface(color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Tu es sur $h, un site extérieur à l'université.", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = { state.web?.let { if (it.canGoBack()) it.goBack() else it.loadUrl(state.startUrl) } }) { Text("Revenir") }
                }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            androidx.compose.runtime.key(state.generation) {
            AndroidView(
                factory = { c ->
                    val wv = state.web ?: WebView(c).apply {
                        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.saveFormData = false
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        if (state.startUrl == MAIL_URL) {
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                            settings.setSupportZoom(true)
                            settings.builtInZoomControls = true
                            settings.displayZoomControls = false
                        }
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                val u = request.url
                                val scheme = u.scheme?.lowercase()
                                if (scheme == "mailto" || scheme == "tel") {
                                    if (request.hasGesture()) runCatching { view.context.startActivity(Intent(Intent.ACTION_VIEW, u)) }
                                    return true
                                }
                                if (scheme in setOf("about", "blob", "data", "javascript")) return false
                                if (scheme != "https" && scheme != "http") return true
                                val h = u.host?.lowercase() ?: return true
                                if (request.isForMainFrame) SiteRules.httpsUpgrade(u.toString(), host(state.startUrl), trusted())?.let {
                                    view.loadUrl(it)
                                    return true
                                }
                                if (SiteRules.openExternally(h, host(state.startUrl), trusted(), request.isForMainFrame)) {
                                    runCatching { view.context.startActivity(Intent(Intent.ACTION_VIEW, u)) }
                                    return true
                                }
                                return false
                            }

                            override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                                state.askFill = null
                                state.filledOn = null
                                state.blank = false
                                state.failed = null
                                state.outside = host(url).takeIf { it.isNotEmpty() && !SiteRules.isInside(it, host(state.startUrl), trusted()) }
                            }

                            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: android.webkit.WebResourceError) {
                                if (request.isForMainFrame) state.failed = pageError(error.errorCode)
                            }

                            override fun onReceivedSslError(view: WebView, handler: android.webkit.SslErrorHandler, error: android.net.http.SslError) {
                                handler.cancel()
                                if (view.url == null || view.url == error.url) state.failed = pageError(ERROR_FAILED_SSL_HANDSHAKE)
                            }

                            override fun onPageCommitVisible(view: WebView, url: String?) {
                                irisFix(view, url)
                            }

                            override fun onRenderProcessGone(view: WebView, detail: android.webkit.RenderProcessGoneDetail): Boolean {
                                state.rendererGone(view)
                                return true
                            }

                            override fun onPageFinished(view: WebView, url: String?) {
                                irisFix(view, url)
                                CookieManager.getInstance().flush()
                                if (url != null && state.startUrl == MAIL_URL && host(url) == host(MAIL_URL)) view.postDelayed({
                                    if (host(view.url) == host(MAIL_URL)) view.evaluateJavascript(BLANK_JS) { if (it == "\"blank\"") state.blank = true }
                                }, 8000)
                                if (url != null && state.startUrl == IRIS_URL && host(url) == host(IRIS_URL)) moodleAutoLogin(view, state)
                                if (url == null || !url.startsWith("https://")) return
                                val h = host(url)
                                view.evaluateJavascript(HAS_PASSWORD_JS) { has ->
                                    if (host(view.url) != h) return@evaluateJavascript
                                    if (has != "true") {
                                        if (state.autoSubmitted && SiteRules.arrived(h, host(state.startUrl))) {
                                            vm.prefs.credsRejected = false
                                            vm.prefs.casFails = 0
                                            state.autoSubmitted = false
                                        }
                                        return@evaluateJavascript
                                    }
                                    if (!vm.hasCreds) return@evaluateJavascript
                                    if (state.autoSubmitted && SiteRules.autoSubmits(h, vm.prefs.casHost)) view.evaluateJavascript(PAGE_TEXT_JS) { t ->
                                        val text = runCatching { org.json.JSONArray("[$t]").optString(0) }.getOrNull().orEmpty()
                                        if (fr.scodocprime.app.data.CasLogin.saysWrongPasswordText(text)) {
                                            vm.prefs.credsRejected = true
                                            state.autoSubmitted = false
                                        }
                                    }
                                    when {
                                        h in trusted() -> fill(view)
                                        SiteRules.mayOfferFill(h, state.declined) -> state.askFill = h
                                    }
                                }
                            }
                        }
                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView, newProgress: Int) {
                                state.progress = newProgress
                            }

                            override fun onShowFileChooser(view: WebView, cb: ValueCallback<Array<Uri>>, params: FileChooserParams): Boolean {
                                state.fileCallback?.onReceiveValue(null)
                                state.fileCallback = cb
                                val launch = state.launchChooser
                                return try {
                                    if (launch == null) throw IllegalStateException()
                                    launch(params.createIntent())
                                    true
                                } catch (e: Exception) {
                                    state.fileCallback = null
                                    false
                                }
                            }
                        }
                        setDownloadListener { url, ua, disposition, mime, _ -> download(this, state, url, ua, disposition, mime, host(state.startUrl), trusted()) }
                        loadUrl(state.startUrl)
                    }.also { state.web = it }
                    (wv.parent as? ViewGroup)?.removeView(wv)
                    wv
                },
                modifier = Modifier.fillMaxSize(),
            )
            }
            if (state.blank) BlankFallback(state)
            state.failed?.let { PageFailed(state, it) }
            if (state.progress in 1..99) {
                LinearProgressIndicator(progress = { state.progress / 100f }, modifier = Modifier.fillMaxWidth())
            }
            state.doc?.let { DocPreviewScreen(it) { state.closeDoc() } }
        }
    }
}

private val downloads = CoroutineScope(SupervisorJob() + Dispatchers.IO)

private fun download(view: WebView, state: SiteState, url: String, ua: String?, disposition: String?, mime: String?, startHost: String, trusted: Set<String>) {
    val ctx: Context = view.context.applicationContext
    if (!url.startsWith("https://")) {
        Toast.makeText(ctx, "Ce fichier ne peut pas être téléchargé ici : ouvre la page dans ton navigateur.", Toast.LENGTH_LONG).show()
        return
    }
    val guess = URLUtil.guessFileName(url, disposition, mime)
    if (isApp(mime, guess)) {
        Toast.makeText(ctx, "Blagnion ne télécharge pas d'applis : ce fichier est bloqué.", Toast.LENGTH_LONG).show()
        return
    }
    state.closeDoc()
    var doc: DocPreview? = if (isPdf(mime, guess)) DocPreview(guess).also { state.doc = it } else null
    val id = (System.currentTimeMillis() and 0x3fffffff).toInt()
    var notified = false
    val job = downloads.launch {
        var name: String? = null
        val result = runCatching {
            val (c, finalUrl) = openFinal(url, ua, startHost, trusted)
            try {
                val type = c.contentType?.substringBefore(';')?.trim()?.ifEmpty { null } ?: mime ?: "application/octet-stream"
                val fileName = URLUtil.guessFileName(finalUrl, c.getHeaderField("Content-Disposition") ?: disposition, type)
                if (isApp(type, fileName)) throw ClearError("les applis sont bloquées")
                name = fileName
                val total = c.contentLengthLong
                if (isPdf(type, fileName)) {
                    val d = doc ?: DocPreview(fileName).also {
                        it.job = currentCoroutineContext()[Job]
                        withContext(Dispatchers.Main) { state.closeDoc(); state.doc = it }
                    }
                    doc = d
                    val f = DocPreview.cacheFile(ctx, fileName)
                    try {
                        f.outputStream().use { out -> copy(c, out, total) { done -> d.progress = if (total > 0) done.toFloat() / total else -1f } }
                    } catch (e: Throwable) {
                        f.delete()
                        throw e
                    }
                    withContext(Dispatchers.Main) {
                        d.name = fileName
                        d.file = f
                    }
                    null
                } else if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                    withContext(Dispatchers.Main) {
                        doc?.let { d -> if (state.doc === d) state.doc = null }
                        Toast.makeText(ctx, "Téléchargement…", Toast.LENGTH_SHORT).show()
                    }
                    doc = null
                    val f = DocPreview.cacheFile(ctx, fileName)
                    f.outputStream().use { out -> copy(c, out, total) {} }
                    withContext(Dispatchers.Main) { openWith(ctx, f, type) }
                    null
                } else {
                    doc?.let { d -> withContext(Dispatchers.Main) { if (state.doc === d) state.doc = null } }
                    doc = null
                    notified = Notifier.downloadProgress(ctx, id, fileName, 0, total)
                    if (!notified) withContext(Dispatchers.Main) { Toast.makeText(ctx, "Téléchargement…", Toast.LENGTH_SHORT).show() }
                    val dest = saveToDownloads(ctx, fileName, type) { out ->
                        copy(c, out, total) { done -> if (notified) Notifier.downloadProgress(ctx, id, fileName, done, total) }
                    }
                    Triple(fileName, dest, type)
                }
            } finally {
                c.disconnect()
            }
        }
        if (!isActive) return@launch
        withContext(Dispatchers.Main) {
            result.onSuccess { t ->
                if (t != null && !Notifier.downloadDone(ctx, id, t.first, t.second, t.third)) {
                    Toast.makeText(ctx, "Téléchargé dans Téléchargements : ${t.first}", Toast.LENGTH_LONG).show()
                }
            }.onFailure { e ->
                val d = doc
                val why = netMessage(e)
                if (d != null) {
                    d.error = why
                } else if (!(notified && Notifier.downloadFailed(ctx, id, name, why))) {
                    Toast.makeText(ctx, "Téléchargement impossible ($why)", Toast.LENGTH_LONG).show()
                }
            }
        }
    }
    doc?.job = job
}

internal fun isApp(mime: String?, name: String?): Boolean {
    val m = mime?.lowercase()?.substringBefore(';')?.trim()
    val n = name?.lowercase()?.trim().orEmpty()
    return m == "application/vnd.android.package-archive" || listOf(".apk", ".apks", ".xapk", ".apkm", ".aab").any { n.endsWith(it) }
}

private fun openFinal(url: String, ua: String?, startHost: String, trusted: Set<String>): Pair<HttpURLConnection, String> {
    var u = url
    repeat(6) {
        if (!u.startsWith("https://")) throw ClearError("connexion non sécurisée refusée")
        val c = URL(u).openConnection() as HttpURLConnection
        var keep = false
        try {
            c.instanceFollowRedirects = false
            c.connectTimeout = 15_000
            c.readTimeout = 60_000
            ua?.let { c.setRequestProperty("User-Agent", it) }
            if (SiteRules.isInside(host(u), startHost, trusted)) {
                CookieManager.getInstance().getCookie(u)?.let { c.setRequestProperty("Cookie", it) }
            }
            val code = c.responseCode
            if (code in 300..399) {
                u = URL(URL(u), c.getHeaderField("Location") ?: throw ClearError("redirection vide")).toString()
                return@repeat
            }
            if (code != 200) throw ClearError("le site répond une erreur $code")
            keep = true
            return c to u
        } finally {
            if (!keep) c.disconnect()
        }
    }
    throw ClearError("trop de redirections")
}

private suspend fun copy(c: HttpURLConnection, out: java.io.OutputStream, total: Long, onProgress: (Long) -> Unit) {
    val ctx = currentCoroutineContext()
    c.inputStream.use { input ->
        val buf = ByteArray(64 * 1024)
        var done = 0L
        var shown = 0L
        while (true) {
            ctx.ensureActive()
            val n = input.read(buf)
            if (n < 0) break
            out.write(buf, 0, n)
            done += n
            val now = System.currentTimeMillis()
            if (now - shown > 500) {
                shown = now
                onProgress(done)
            }
        }
        onProgress(done)
    }
}

private const val BLANK_JS =
    "(function(){if(document.getElementsByTagName('*').length<=500)return 'loading';" +
        "var e=document.elementFromPoint(innerWidth/2,innerHeight/2);" +
        "return (!e||e===document.documentElement||e===document.body)?'blank':'ok'})()"

internal fun openInCustomTab(ctx: Context, url: String) {
    val uri = Uri.parse(url)
    runCatching { androidx.browser.customtabs.CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(ctx, uri) }
        .onFailure { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, uri)) } }
}

private fun pageError(code: Int): String = when (code) {
    WebViewClient.ERROR_HOST_LOOKUP, WebViewClient.ERROR_CONNECT, WebViewClient.ERROR_IO -> "Vérifie ta connexion internet, puis réessaie."
    WebViewClient.ERROR_TIMEOUT -> "Le site met trop de temps à répondre."
    WebViewClient.ERROR_FAILED_SSL_HANDSHAKE -> "La connexion sécurisée au site a échoué."
    else -> "Le site ne répond pas pour l'instant."
}

@Composable
private fun PageFailed(state: SiteState, reason: String) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 1f), modifier = Modifier.fillMaxSize()) {
        Column(
            Modifier.padding(24.dp),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("La page ne s'ouvre pas", style = MaterialTheme.typography.titleMedium)
            Text(reason, style = MaterialTheme.typography.bodyMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            androidx.compose.material3.Button(onClick = { state.failed = null; state.web?.reload() }) { Text("Réessayer") }
        }
    }
}

@Composable
private fun BlankFallback(state: SiteState) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 1f), modifier = Modifier.fillMaxSize()) {
        Column(
            Modifier.padding(24.dp),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("La messagerie ne s'affiche pas dans l'appli", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Text(
                "Ta boîte est bien chargée, mais le moteur web de ce téléphone ne la dessine pas. Ouvre-la dans un onglet Chrome : tu restes dans Blagnion.",
                style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
            )
            androidx.compose.material3.Button(onClick = { openInCustomTab(ctx, state.startUrl) }) { Text("Ouvrir dans Chrome") }
            TextButton(onClick = { state.blank = false; state.web?.reload() }) { Text("Réessayer") }
        }
    }
}

private val IRIS_FIX_JS = SiteRules.styleJs("scodoc-iris-fix", SiteRules.IRIS_CSS)

private fun irisFix(view: WebView, url: String?) {
    if (url != null && host(url) == host(IRIS_URL)) view.evaluateJavascript(IRIS_FIX_JS, null)
}

private const val MOODLE_GUEST_JS =
    "(function(){return document.body?document.body.classList.contains('notloggedin'):null})()"

private fun moodleAutoLogin(view: WebView, state: SiteState) {
    view.evaluateJavascript(MOODLE_GUEST_JS) { r ->
        val url = view.url ?: return@evaluateJavascript
        if (host(url) != host(IRIS_URL) || (r != "true" && r != "false")) return@evaluateJavascript
        val loggedIn = r == "false"
        when (val next = SiteRules.moodleNext(Uri.parse(url).path ?: "", loggedIn, state.pendingTarget, state.loginTried)) {
            SiteRules.Moodle.Login -> {
                state.loginTried = true
                state.pendingTarget = url
                view.loadUrl(IRIS_LOGIN_URL)
            }
            is SiteRules.Moodle.GoTo -> {
                state.pendingTarget = null
                if (url != next.url) view.loadUrl(next.url)
            }
            SiteRules.Moodle.Stay -> {}
        }
        if (loggedIn) state.loginTried = false
    }
}
