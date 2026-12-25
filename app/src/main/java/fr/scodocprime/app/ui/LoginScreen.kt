package fr.scodocprime.app.ui

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.net.Uri
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView


private const val HOOK_JS = """
(function(){
  if(window.__spHook) return; window.__spHook=1;
  function grab(f){ try{ var pw=f.querySelector('input[type=password]'); if(!pw) return;
    var us=f.querySelector('input[name=username],input#username,input[type=email],input[name=user],input[name=login],input[type=text]');
    ScodocPrime.postMessage(JSON.stringify({u:us?us.value:'',p:pw.value}));}catch(x){} }
  document.addEventListener('submit', function(e){ grab(e.target); }, true);
  document.addEventListener('click', function(e){ var t=e.target; if(t && t.closest){ var b=t.closest('[type=submit],button'); if(b && b.form) grab(b.form);} }, true);
})();
"""

internal const val PAGE_TEXT_JS = "(function(){return ((document.body&&document.body.innerText)||'').slice(0,6000);})();"
internal const val HAS_PASSWORD_JS = "(function(){return !!document.querySelector('input[type=password]');})();"

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WebLoginScreen(vm: MainViewModel) {
    var progress by remember { mutableIntStateOf(0) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    var autoSubmitted by remember { mutableStateOf(false) }
    var navigatedAway by remember { mutableStateOf(false) }
    var here by remember { mutableStateOf(vm.baseUrl.removePrefix("https://")) }
    var failed by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    val activity = ctx.findActivity()

    BackHandler {
        val w = webView
        if (w != null && navigatedAway && w.canGoBack()) w.goBack() else vm.closeWebLogin()
    }

    fun fill(submit: Boolean) {
        val w = webView ?: return
        if (!vm.isTrustedLoginPage(w.url, navigatedAway)) {
            vm.showLoginMessage("Remplissage bloqué\u00A0: ce n'est pas la page de connexion de l'université.")
            return
        }
        val js = vm.fillScript(submit, Uri.parse(w.url ?: return).host ?: return) ?: return
        w.evaluateJavascript(js, null)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { vm.closeWebLogin() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour")
                    }
                },
                title = {
                    Column {
                        Text("Connexion", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            here, style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { webView?.loadUrl(vm.baseUrl) }) { Icon(Icons.Default.Refresh, "Recharger") }
                    if (vm.hasCreds) {
                        TextButton(onClick = { fill(false) }) {
                            Icon(Icons.Default.Lock, null)
                            Text(" Remplir")
                        }
                    }
                    TextButton(onClick = { vm.checkLogin(true) }) { Text("J'ai fini") }
                },
            )
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            AndroidView(
                factory = { c ->
                    WebView(c).apply {
                        layoutParams = android.view.ViewGroup.LayoutParams(
                            android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.saveFormData = false
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        val cm = CookieManager.getInstance()
                        cm.setAcceptCookie(true)
                        cm.setAcceptThirdPartyCookies(this, true)
                        if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
                            WebViewCompat.addWebMessageListener(this, "ScodocPrime", vm.captureOrigins()) { _, message, origin, isMainFrame, _ ->
                                if (!isMainFrame || !vm.isCaptureOrigin(origin.toString())) return@addWebMessageListener
                                val o = runCatching { org.json.JSONObject(message.data ?: "") }.getOrNull() ?: return@addWebMessageListener
                                vm.onCredentialsTyped(o.optString("u"), o.optString("p"))
                            }
                        }
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                val h = request.url.host?.lowercase()
                                val baseHost = Uri.parse(vm.baseUrl).host?.lowercase()
                                if (h == baseHost) navigatedAway = false
                                else if (request.hasGesture() && h != vm.prefs.casHost) navigatedAway = true
                                return false
                            }

                            override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                                failed = false
                                Uri.parse(url ?: "").host?.let { here = it }
                            }

                            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: android.webkit.WebResourceError) {
                                if (request.isForMainFrame) failed = true
                            }

                            override fun onRenderProcessGone(view: WebView, detail: android.webkit.RenderProcessGoneDetail): Boolean {
                                (view.parent as? android.view.ViewGroup)?.removeView(view)
                                view.destroy()
                                webView = null
                                vm.closeWebLogin("La page de connexion s'est fermée. Réessaie.")
                                return true
                            }

                            override fun onPageFinished(view: WebView, url: String?) {
                                CookieManager.getInstance().flush()
                                val trusted = vm.isTrustedLoginPage(url, navigatedAway)
                                vm.webPageTrusted = trusted
                                if (trusted) view.evaluateJavascript(HOOK_JS, null)
                                if (trusted) view.evaluateJavascript(HAS_PASSWORD_JS) { has ->
                                    if (has == "true" && vm.hasCreds) {
                                        val submit = vm.autoLogin && !autoSubmitted && !vm.prefs.credsRejected
                                        if (submit) autoSubmitted = true
                                        Uri.parse(url ?: "").host?.let { h -> vm.fillScript(submit, h) }?.let { view.evaluateJavascript(it, null) }
                                    }
                                }
                                if (url != null) vm.onPageLoaded(url)
                            }
                        }
                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView, newProgress: Int) {
                                progress = newProgress
                            }
                        }
                        loadUrl(vm.baseUrl)
                        webView = this
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
            if (progress in 1..99) {
                LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
            }
            val note = if (failed) "La page ne s'ouvre pas. Vérifie ta connexion internet, puis recharge." else vm.loginMessage
            note?.let { msg ->
                AppCard(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.inverseSurface),
                    modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp).fillMaxWidth(),
                ) {
                    Row(Modifier.padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(msg, color = MaterialTheme.colorScheme.inverseOnSurface, modifier = Modifier.weight(1f).padding(vertical = 16.dp))
                        IconButton(onClick = { failed = false; vm.dismissLoginMessage() }) {
                            Icon(Icons.Default.Close, "Fermer", tint = MaterialTheme.colorScheme.inverseOnSurface)
                        }
                    }
                }
            }
        }
    }
}
