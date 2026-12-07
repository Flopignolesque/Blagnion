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
    BackHandler(enabled = !vm.barExpanded) {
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
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.saveFormData = false
                        // Réglages par défaut pour la mise en page : avec le mode « vue d'ensemble » et le zoom,
                        // les tiroirs cachés de Moodle élargissaient la page (défilement de côté dans Iris).
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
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
                                if (SiteRules.openExternally(h, host(state.startUrl), trusted(), request.hasGesture(), request.isRedirect, request.isForMainFrame)) {
                                    runCatching { view.context.startActivity(Intent(Intent.ACTION_VIEW, u)) }
                                    return true
                                }
                                return false
                            }

                            override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                                state.askFill = null
                            }

                            override fun onPageFinished(view: WebView, url: String?) {
                                CookieManager.getInstance().flush()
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
                        setDownloadListener { url, ua, disposition, mime, _ -> download(this, url, ua, disposition, mime, host(state.startUrl), trusted()) }
                        loadUrl(state.startUrl)
                    }.also { state.web = it }
                    (wv.parent as? ViewGroup)?.removeView(wv)
                    wv
                },
                modifier = Modifier.fillMaxSize(),
            )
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
