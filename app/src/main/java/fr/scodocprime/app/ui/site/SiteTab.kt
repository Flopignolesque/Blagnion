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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import fr.scodocprime.app.ui.HAS_PASSWORD_JS
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import fr.scodocprime.app.ui.MainViewModel
import fr.scodocprime.app.work.Notifier

const val MAIL_URL = "https://mail.univ-tlse2.fr/mail"
const val IRIS_URL = "https://iris.univ-tlse2.fr/course/index.php?categoryid=560"
/** Connexion Iris : passe par le CAS de l'ENT (sans formulaire si la session ENT est ouverte). */
private const val IRIS_LOGIN_URL = "https://iris.univ-tlse2.fr/login/index.php"

/** État d'un site intégré, gardé en vie quand on change d'onglet. */
class SiteState(val startUrl: String) {
    var web: WebView? = null
    var progress by mutableIntStateOf(0)
    /** Hôte d'une page de connexion inconnue : on demande avant de remplir. */
    var askFill by mutableStateOf<String?>(null)
    var autoSubmitted = false
    val declined = HashSet<String>()
    var lastTick: Int? = null
    var fileCallback: ValueCallback<Array<Uri>>? = null
    /** Sélecteur de fichiers de la composition en cours (le WebChromeClient survit aux compositions). */
    var launchChooser: ((Intent) -> Unit)? = null

    /** Page chargée mais rien d'affiché : on propose l'onglet Chrome. */
    var blank by mutableStateOf(false)
    /** Iris : page à rouvrir une fois connecté, et connexion automatique déjà tentée. */
    var pendingTarget: String? = null
    var loginTried = false
    /** PDF ouvert par-dessus la page (avant de l'enregistrer). */
    var doc by mutableStateOf<DocPreview?>(null)

    fun closeDoc() {
        doc?.job?.cancel()
        doc = null
    }
}

/** Les sites intégrés (Mails, Iris), un état chacun. À garder avec `remember` au-dessus des onglets. */
class SiteWebViews {
    private val states = HashMap<String, SiteState>()
    fun get(key: String, startUrl: String) = states.getOrPut(key) { SiteState(startUrl) }
    fun destroyAll() {
        states.values.forEach { s -> s.web?.let { (it.parent as? ViewGroup)?.removeView(it); it.destroy() }; s.web = null }
        states.clear()
    }
}

private fun host(u: String?): String = runCatching { Uri.parse(u).host?.lowercase() }.getOrNull() ?: ""

/**
 * Un site (webmail Partage, Iris) tel quel, avec connexion automatique :
 * les identifiants enregistrés sont remplis sur le CAS de confiance (ou sur un CAS que tu as accepté).
 * Pas de pont JavaScript ; liens touchés vers d'autres sites → navigateur.
 */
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

    // Retour : page précédente du site en sautant le CAS (qui renverrait aussitôt ici), sinon Accueil.
    BackHandler {
        val w = state.web
        val list = w?.copyBackForwardList()
        val target = if (list == null) null else SiteRules.backTarget(
            (0 until list.size).map { host(list.getItemAtIndex(it).url) }, list.currentIndex, trusted(),
        )
        if (w != null && list != null && target != null) w.goBackOrForward(target - list.currentIndex) else vm.back()
    }
    // Un PDF ouvert se referme d'abord.
    BackHandler(enabled = state.doc != null) { state.closeDoc() }

    fun fill(view: WebView) {
        val h = host(view.url)
        if (h.isEmpty()) return
        val submit = vm.autoLogin && !state.autoSubmitted && !vm.prefs.credsRejected
        vm.fillScript(submit, h)?.let {
            if (submit) state.autoSubmitted = true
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
        Box(Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
                factory = { c ->
                    val wv = state.web ?: WebView(c).apply {
                        // Sans taille explicite, Compose donne WRAP_CONTENT et la WebView impose alors une hauteur
                        // de page nulle : les sites en « height: 100% » (la messagerie Partage) restent blancs.
                        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.saveFormData = false
                        // Réglages par défaut pour la mise en page : avec le mode « vue d'ensemble » et le zoom,
                        // les tiroirs cachés de Moodle élargissaient la page (défilement de côté dans Iris).
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        if (state.startUrl == MAIL_URL) {
                            // La messagerie Partage est faite pour ordinateur : à 400 px elle est illisible.
                            // Comme Chrome mobile : page de 980 px réduite à l'écran, zoom au doigt.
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
                                if (u.scheme == "mailto" || u.scheme == "tel") {
                                    runCatching { view.context.startActivity(Intent(Intent.ACTION_VIEW, u)) }
                                    return true
                                }
                                val h = u.host?.lowercase() ?: return false
                                if (request.isForMainFrame) SiteRules.httpsUpgrade(u.toString(), host(state.startUrl), trusted())?.let {
                                    view.loadUrl(it)
                                    return true
                                }
                                if (SiteRules.openExternally(h, host(state.startUrl), trusted(), request.hasGesture(), request.isRedirect, request.isForMainFrame)) {
                                    runCatching { view.context.startActivity(Intent(Intent.ACTION_VIEW, u)) }
                                    return true
                                }
                                return false
                            }

                            override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                                state.askFill = null
                                state.blank = false
                            }

                            override fun onPageCommitVisible(view: WebView, url: String?) {
                                irisFix(view, url)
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
                                    // Connecté (pas de formulaire) : on réautorise un envoi auto pour la prochaine expiration.
                                    if (has != "true") { state.autoSubmitted = false; return@evaluateJavascript }
                                    if (!vm.hasCreds) return@evaluateJavascript
                                    // Formulaire encore là juste après notre envoi automatique : mot de passe refusé.
                                    if (state.autoSubmitted && h in trusted()) vm.prefs.credsRejected = true
                                    when {
                                        h in trusted() -> fill(view)
                                        h !in state.declined -> state.askFill = h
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
            if (state.blank) BlankFallback(state)
            if (state.progress in 1..99) {
                LinearProgressIndicator(progress = { state.progress / 100f }, modifier = Modifier.fillMaxWidth())
            }
            state.doc?.let { DocPreviewScreen(it) { state.closeDoc() } }
        }
    }
}

private val downloads = CoroutineScope(SupervisorJob() + Dispatchers.IO)

/**
 * Fichier reçu d'un site (pièce jointe, document Moodle).
 * Un PDF s'affiche d'abord dans l'appli, comme dans un navigateur : on l'enregistre ensuite si on veut.
 * Les autres fichiers vont dans Téléchargements, avec une notification qui les ouvre.
 * Fait par l'appli : à chaque redirection, seuls les cookies du site visité sont envoyés
 * (jamais ceux de la fac vers un autre site), et uniquement en HTTPS.
 */
private fun download(view: WebView, state: SiteState, url: String, ua: String?, disposition: String?, mime: String?, startHost: String, trusted: Set<String>) {
    val ctx: Context = view.context.applicationContext
    if (!url.startsWith("https://")) {
        Toast.makeText(ctx, "Ce fichier ne peut pas être téléchargé ici : ouvre la page dans ton navigateur.", Toast.LENGTH_LONG).show()
        return
    }
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        return
    }
    val guess = URLUtil.guessFileName(url, disposition, mime)
    state.closeDoc()
    // Écran de chargement tout de suite si ça ressemble à un PDF (confirmé ou annulé à la réponse).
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
                if (d != null) {
                    d.error = e.message ?: "erreur"
                } else if (!(notified && Notifier.downloadFailed(ctx, id, name, e.message))) {
                    Toast.makeText(ctx, "Téléchargement impossible (${e.message})", Toast.LENGTH_LONG).show()
                }
            }
        }
    }
    doc?.job = job
}

/** Suit les redirections (HTTPS seulement, cookies de la fac seulement chez elle) jusqu'à la réponse 200. */
private fun openFinal(url: String, ua: String?, startHost: String, trusted: Set<String>): Pair<HttpURLConnection, String> {
    var u = url
    repeat(6) {
        if (!u.startsWith("https://")) error("non sécurisé")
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
                u = URL(URL(u), c.getHeaderField("Location") ?: error("redirection vide")).toString()
                return@repeat
            }
            if (code != 200) error("erreur $code")
            keep = true
            return c to u
        } finally {
            if (!keep) c.disconnect()
        }
    }
    error("trop de redirections")
}

/** Copie le corps de la réponse ; [onProgress] au plus toutes les 500 ms. S'arrête si l'aperçu est fermé. */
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

/** « blank » : messagerie chargée (beaucoup d'éléments) mais rien au centre de l'écran ; « ok » : affichée ; sinon « loading ». */
private const val BLANK_JS =
    "(function(){if(document.getElementsByTagName('*').length<=500)return 'loading';" +
        "var e=document.elementFromPoint(innerWidth/2,innerHeight/2);" +
        "return (!e||e===document.documentElement||e===document.body)?'blank':'ok'})()"

/** Ouvre le site dans un onglet Chrome intégré à l'appli (Custom Tab), à défaut dans le navigateur. */
internal fun openInCustomTab(ctx: Context, url: String) {
    val uri = Uri.parse(url)
    runCatching { androidx.browser.customtabs.CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(ctx, uri) }
        .onFailure { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, uri)) } }
}

@Composable
private fun BlankFallback(state: SiteState) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
        Column(
            Modifier.padding(24.dp),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("La messagerie ne s'affiche pas dans l'appli", style = MaterialTheme.typography.titleMedium)
            Text(
                "Ta boîte est bien chargée, mais le moteur web de ce téléphone ne la dessine pas. Ouvre-la dans un onglet Chrome : tu restes dans Blagnion.",
                style = MaterialTheme.typography.bodyMedium,
            )
            androidx.compose.material3.Button(onClick = { openInCustomTab(ctx, state.startUrl) }) { Text("Ouvrir dans Chrome") }
            TextButton(onClick = { state.blank = false; state.web?.reload() }) { Text("Réessayer") }
        }
    }
}

/** Iris : page qui remonte en haut en défilant (voir [SiteRules.IRIS_CSS]). Sans effet ailleurs. */
private val IRIS_FIX_JS = SiteRules.styleJs("scodoc-iris-fix", SiteRules.IRIS_CSS)

private fun irisFix(view: WebView, url: String?) {
    if (url != null && host(url) == host(IRIS_URL)) view.evaluateJavascript(IRIS_FIX_JS, null)
}

/** Iris montre la catégorie « connecté anonymement » : la page d'accueil Moodle porte alors la classe notloggedin. */
private const val MOODLE_GUEST_JS =
    "(function(){return document.body?document.body.classList.contains('notloggedin'):null})()"

/** Iris : en invité, une connexion (CAS de l'ENT, rempli automatiquement) puis retour à la page demandée. */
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
        // Connecté : nouvelle tentative autorisée à la prochaine expiration de session.
        if (loggedIn) state.loginTried = false
    }
}
