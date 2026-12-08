package fr.scodocprime.app.ui.site

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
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
import androidx.compose.foundation.verticalScroll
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import fr.scodocprime.app.ui.MainViewModel

const val MAIL_URL = "https://mail.univ-tlse2.fr/mail"
const val IRIS_URL = "https://iris.univ-tlse2.fr/course/index.php?categoryid=560"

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

    /** Journal de diagnostic (adresses sans paramètres : jamais de jeton ni d'identifiant). */
    val log = mutableListOf<String>()
    var showLog by mutableStateOf(false)
    var desktop = false
    /** Page chargée mais rien d'affiché (constaté sur certains téléphones avec la messagerie). */
    var blank by mutableStateOf(false)
    fun note(msg: String) {
        val t = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.FRANCE).format(java.util.Date())
        synchronized(log) { log += "$t $msg"; if (log.size > 60) log.removeAt(0) }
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

/** host + chemin, sans requête ni ancre (les jetons SAML/CAS y passent). */
internal fun short(u: String?): String = runCatching {
    val x = Uri.parse(u); "${x.scheme}://${x.host}${x.path ?: ""}".take(120)
}.getOrNull() ?: "?"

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
                                    state.note("http → https ${short(it)}")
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
                                state.note("→ ${short(url)}")
                            }

                            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: android.webkit.WebResourceError) {
                                if (request.isForMainFrame) state.note("ERREUR ${error.errorCode} ${error.description} ${short(request.url.toString())}")
                            }

                            override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, r: android.webkit.WebResourceResponse) {
                                if (request.isForMainFrame || r.statusCode >= 500) state.note("HTTP ${r.statusCode} ${short(request.url.toString())}")
                            }

                            override fun onRenderProcessGone(view: WebView, detail: android.webkit.RenderProcessGoneDetail): Boolean {
                                state.note("MOTEUR WEB PLANTÉ (crash=${detail.didCrash()})")
                                return false
                            }

                            override fun onPageFinished(view: WebView, url: String?) {
                                CookieManager.getInstance().flush()
                                if (url != null) view.evaluateJavascript(PAGE_INFO_JS) { state.note("✓ ${short(url)} $it vue=${view.width}x${view.height}") }
                                // La messagerie finit de se dessiner après « chargé » : second relevé 5 s plus tard.
                                if (url != null) view.postDelayed({ view.evaluateJavascript(PAGE_INFO_JS) { state.note("+5s $it vue=${view.width}x${view.height}") } }, 5000)
                                if (state.startUrl == MAIL_URL && url != null && host(url) == host(MAIL_URL)) view.postDelayed({
                                    if (host(view.url) != host(MAIL_URL)) return@postDelayed
                                    view.evaluateJavascript(BLANK_JS) { r ->
                                        when (r) {
                                            "\"ok\"" -> if (state.desktop && !vm.prefs.mailDesktopUa) {
                                                vm.prefs.mailDesktopUa = true
                                                state.note("le mode ordinateur affiche la messagerie : gardé")
                                            }
                                            "\"blank\"" -> {
                                                state.note("ÉCRAN BLANC détecté")
                                                view.evaluateJavascript(LAYOUT_DUMP_JS) { d -> state.note("structure $d") }
                                                if (!state.desktop) {
                                                    // Essai automatique : le serveur envoie une autre version de la page à un ordinateur.
                                                    state.note("essai automatique en mode ordinateur")
                                                    setDesktop(state, view, true)
                                                    view.loadUrl(state.startUrl)
                                                } else {
                                                    if (vm.prefs.mailDesktopUa) vm.prefs.mailDesktopUa = false
                                                    state.blank = true
                                                }
                                            }
                                        }
                                    }
                                }, 8000)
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

                            override fun onConsoleMessage(m: android.webkit.ConsoleMessage): Boolean {
                                if (m.messageLevel() == android.webkit.ConsoleMessage.MessageLevel.ERROR) {
                                    state.note("JS ${m.message().take(160)} (${short(m.sourceId())}:${m.lineNumber()})")
                                }
                                return false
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
                        if (state.startUrl == MAIL_URL && vm.prefs.mailDesktopUa) setDesktop(state, this, true)
                        state.note("moteur web " + (androidx.webkit.WebViewCompat.getCurrentWebViewPackage(c)?.let { "${it.packageName} ${it.versionName}" } ?: "?") +
                            " · Android ${Build.VERSION.RELEASE} · ${settings.userAgentString}")
                        setDownloadListener { url, ua, disposition, mime, _ -> download(this, url, ua, disposition, mime, host(state.startUrl), trusted()) }
                        loadUrl(state.startUrl)
                    }.also { state.web = it }
                    (wv.parent as? ViewGroup)?.removeView(wv)
                    wv
                },
                modifier = Modifier.fillMaxSize(),
            )
            if (state.blank && !state.showLog) BlankFallback(state)
            if (state.showLog) DiagnosticPanel(state)
            if (state.progress in 1..99) {
                LinearProgressIndicator(progress = { state.progress / 100f }, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

private val downloads = CoroutineScope(SupervisorJob() + Dispatchers.IO)

/**
 * Téléchargement (pièce jointe, PDF Moodle) dans Téléchargements.
 * Fait par l'appli : à chaque redirection, seuls les cookies du site visité sont envoyés
 * (jamais ceux de la fac vers un autre site), et uniquement en HTTPS.
 */
private fun download(view: WebView, url: String, ua: String?, disposition: String?, mime: String?, startHost: String, trusted: Set<String>) {
    val ctx: Context = view.context.applicationContext
    if (!url.startsWith("https://")) {
        Toast.makeText(ctx, "Ce fichier ne peut pas être téléchargé ici : ouvre la page dans ton navigateur.", Toast.LENGTH_LONG).show()
        return
    }
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        return
    }
    Toast.makeText(ctx, "Téléchargement…", Toast.LENGTH_SHORT).show()
    downloads.launch {
        val result = runCatching {
            var u = url
            repeat(6) {
                if (!u.startsWith("https://")) error("non sécurisé")
                val c = URL(u).openConnection() as HttpURLConnection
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
                    val type = c.contentType?.substringBefore(';') ?: mime ?: "application/octet-stream"
                    val name = URLUtil.guessFileName(u, c.getHeaderField("Content-Disposition") ?: disposition, type)
                    val resolver = ctx.contentResolver
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, name)
                        put(MediaStore.Downloads.MIME_TYPE, type)
                        put(MediaStore.Downloads.IS_PENDING, 1)
                    }
                    val dest = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: error("stockage")
                    try {
                        resolver.openOutputStream(dest)?.use { out -> c.inputStream.use { it.copyTo(out) } } ?: error("stockage")
                    } catch (e: Exception) {
                        resolver.delete(dest, null, null)
                        throw e
                    }
                    resolver.update(dest, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
                    return@runCatching name
                } finally {
                    c.disconnect()
                }
            }
            error("trop de redirections")
        }
        withContext(Dispatchers.Main) {
            val msg = result.fold({ "Téléchargé dans Téléchargements : $it" }, { "Téléchargement impossible (${it.message})" })
            Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
        }
    }
}

/** Titre, taille du texte visible et éléments de la page : distingue « vraiment vide » de « pas encore dessiné ». */
private const val PAGE_INFO_JS =
    "(function(){var b=document.body;return '« '+document.title.slice(0,40)+' » texte='+(b?b.innerText.length:-1)" +
        "+' éléments='+document.getElementsByTagName('*').length+' taille='+innerWidth+'x'+innerHeight" +
        "+' centre='+(function(e){return e?(e.tagName+'#'+e.id+'.'+String(e.className).slice(0,30)):'rien'})(document.elementFromPoint(innerWidth/2,innerHeight/2))" +
        "+['z_shell','skin_outer','z_splash','z_curtain'].map(function(i){var e=document.getElementById(i);if(!e)return '';var r=e.getBoundingClientRect(),s=getComputedStyle(e);" +
        "return ' '+i+'='+Math.round(r.x)+','+Math.round(r.y)+' '+Math.round(r.width)+'x'+Math.round(r.height)+' '+s.display+'/'+s.visibility+'/z'+s.zIndex+'/o'+s.opacity}).join('')" +
        "+' body='+(document.body?Math.round(document.body.getBoundingClientRect().width)+'x'+Math.round(document.body.getBoundingClientRect().height):'-')})()"

@Composable
private fun DiagnosticPanel(state: SiteState) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val text = synchronized(state.log) { state.log.joinToString("\n") }.ifEmpty { "(rien encore)" }
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        tonalElevation = 6.dp,
        modifier = Modifier.fillMaxSize(),
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Diagnostic", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                TextButton(onClick = { state.showLog = false }) { Text("Fermer") }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = {
                    openInCustomTab(ctx, state.startUrl)
                }) { Text("Chrome") }
                TextButton(onClick = {
                    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("Diagnostic Blagnion", text))
                    Toast.makeText(ctx, "Copié", Toast.LENGTH_SHORT).show()
                }) { Text("Copier") }
                TextButton(onClick = {
                    state.web?.let { w ->
                        setDesktop(state, w, !state.desktop)
                        w.loadUrl(state.startUrl)
                    }
                    state.showLog = false
                }) { Text(if (state.desktop) "Mode mobile" else "Mode ordi") }
            }
            Text(
                text,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                modifier = Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()),
            )
        }
    }
}

/** « blank » : messagerie chargée (beaucoup d'éléments) mais rien au centre de l'écran ; « ok » : affichée ; sinon « loading ». */
private const val BLANK_JS =
    "(function(){if(document.getElementsByTagName('*').length<=500)return 'loading';" +
        "var e=document.elementFromPoint(innerWidth/2,innerHeight/2);" +
        "return (!e||e===document.documentElement||e===document.body)?'blank':'ok'})()"

/** Enfants directs de <body> avec position, taille et visibilité : dit où est passée la messagerie. */
private const val LAYOUT_DUMP_JS =
    "(function(){var v=window.visualViewport;var o='scroll='+scrollX+','+scrollY+(v?' vv='+Math.round(v.width)+'x'+Math.round(v.height)+'@'+v.scale.toFixed(2)+' off='+Math.round(v.offsetLeft)+','+Math.round(v.offsetTop):'')" +
        "+' screen='+screen.width+'x'+screen.height+' dpr='+devicePixelRatio;" +
        "var c=document.body?document.body.children:[];for(var i=0;i<c.length&&i<12;i++){var e=c[i],r=e.getBoundingClientRect(),s=getComputedStyle(e);" +
        "o+=' | '+e.tagName+'#'+e.id+' '+Math.round(r.x)+','+Math.round(r.y)+' '+Math.round(r.width)+'x'+Math.round(r.height)+' '+s.display+'/'+s.visibility+'/'+s.position}" +
        "return o})()"

private const val DESKTOP_UA =
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

/** Se présenter comme un ordinateur (le serveur adapte la page à l'appareil annoncé). */
private fun setDesktop(state: SiteState, w: WebView, on: Boolean) {
    state.desktop = on
    w.settings.userAgentString = if (on) DESKTOP_UA else null
    state.note(if (on) "MODE ORDINATEUR activé" else "mode mobile")
}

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
            Row {
                TextButton(onClick = { state.blank = false; state.web?.reload() }) { Text("Réessayer") }
                TextButton(onClick = { state.showLog = true }) { Text("Diagnostic") }
            }
        }
    }
}
