package fr.scodocprime.app.ui.mail

import android.annotation.SuppressLint
import android.content.Intent
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import androidx.lifecycle.viewmodel.compose.viewModel
import fr.scodocprime.app.mail.ENT_URL
import fr.scodocprime.app.mail.Mail
import fr.scodocprime.app.mail.PartageClient
import fr.scodocprime.app.ui.ErrorCard
import fr.scodocprime.app.ui.InfoCard
import fr.scodocprime.app.ui.MainViewModel
import fr.scodocprime.app.ui.Route
import fr.scodocprime.app.ui.edt.EdtScaffold
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Onglet Mails : boîte Partage, ou recherche du webmail au premier passage. */
@Composable
fun MailTab(vm: MainViewModel) {
    val mvm: MailViewModel = viewModel(key = "mail")
    var setup by remember { mutableStateOf(mvm.base == null) }
    LaunchedEffect(mvm.unread) { vm.mailUnread = mvm.unread }
    LaunchedEffect(vm.mailRefreshTick) { if (mvm.base != null) mvm.refresh() }
    BackHandler(enabled = setup && mvm.base != null) { setup = false }
    if (setup) {
        MailSetup(onFound = { mvm.setBase(it); setup = false }, onCancel = if (mvm.base != null) ({ setup = false }) else null)
    } else {
        MailList(mvm, onOpen = { vm.open(Route.MailMessage(it.id)) }, onReconnect = { setup = true })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MailList(mvm: MailViewModel, onOpen: (Mail) -> Unit, onReconnect: () -> Unit) {
    PullToRefreshBox(isRefreshing = mvm.status == MailStatus.Loading, onRefresh = { mvm.refresh() }, modifier = Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            when (mvm.status) {
                MailStatus.Auth -> item {
                    Column(Modifier.padding(16.dp)) {
                        ErrorCard("Session du webmail expirée et reconnexion automatique impossible.")
                        Spacer(Modifier.size(8.dp))
                        Button(onClick = onReconnect) { Text("Se reconnecter au webmail") }
                    }
                }
                MailStatus.Offline -> item {
                    Box(Modifier.padding(16.dp)) { InfoCard("Hors ligne : derniers mails enregistrés.") }
                }
                else -> {}
            }
            if (mvm.mails.isEmpty() && mvm.status == MailStatus.Ready) item {
                Box(Modifier.padding(16.dp)) { InfoCard("Boîte de réception vide.") }
            }
            items(mvm.mails, key = { it.id }) { m ->
                MailRow(m, mvm.isUnread(m)) { onOpen(m) }
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun MailRow(m: Mail, unread: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.padding(top = 7.dp).size(8.dp).background(if (unread) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface, CircleShape))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(m.from, Modifier.weight(1f), fontWeight = if (unread) FontWeight.Bold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(shortDate(m.date), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text((if (m.attachment) "📎 " else "") + m.subject, fontWeight = if (unread) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (m.preview.isNotEmpty()) Text(m.preview, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

private fun shortDate(ms: Long): String {
    if (ms <= 0) return ""
    val now = Calendar.getInstance()
    val c = Calendar.getInstance().apply { timeInMillis = ms }
    val pattern = when {
        now.get(Calendar.YEAR) == c.get(Calendar.YEAR) && now.get(Calendar.DAY_OF_YEAR) == c.get(Calendar.DAY_OF_YEAR) -> "HH:mm"
        now.get(Calendar.YEAR) == c.get(Calendar.YEAR) -> "d MMM"
        else -> "dd/MM/yy"
    }
    return SimpleDateFormat(pattern, Locale.FRANCE).format(Date(ms))
}

/**
 * Premier passage : on ouvre l'ENT dans une WebView (sans pont JavaScript) ;
 * l'utilisateur va sur sa messagerie, l'appli reconnaît le webmail toute seule.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun MailSetup(onFound: (String) -> Unit, onCancel: (() -> Unit)?) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val tried = remember { HashSet<String>() }
    var address by remember { mutableStateOf(ENT_URL) }
    var web by remember { mutableStateOf<WebView?>(null) }
    var checking by remember { mutableStateOf(false) }
    fun check(url: String?) {
        val o = MailViewModel.originOf(url) ?: return
        if (!tried.add(o)) return
        checking = true
        scope.launch {
            if (PartageClient.probe(ctx, o)) onFound(o)
            checking = false
        }
    }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Ouvre ta messagerie Partage depuis l'ENT : l'appli la reconnaît toute seule, une seule fois.", style = MaterialTheme.typography.bodyMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(address, { address = it }, Modifier.weight(1f), singleLine = true, label = { Text("Adresse") })
                TextButton(onClick = {
                    val u = address.trim().let { if (it.startsWith("https://")) it else "https://" + it.removePrefix("http://") }
                    address = u
                    web?.loadUrl(u)
                }) { Text("Ouvrir") }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (checking) { CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp); Spacer(Modifier.width(8.dp)) }
                OutlinedButton(onClick = { tried.remove(MailViewModel.originOf(web?.url)); check(web?.url) }) { Text("C'est ma boîte mail") }
                if (onCancel != null) TextButton(onClick = onCancel) { Text("Annuler") }
            }
        }
        AndroidView(
            factory = { c ->
                WebView(c).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.saveFormData = false
                    val wv = this
                    CookieManager.getInstance().apply { setAcceptCookie(true); setAcceptThirdPartyCookies(wv, true) }
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = false
                        override fun onPageFinished(view: WebView, url: String?) {
                            CookieManager.getInstance().flush()
                            url?.let { address = it }
                            check(url)
                        }
                    }
                    loadUrl(address)
                    web = this
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/** Lecture d'un mail : HTML affiché sans JavaScript ni chargement distant (pas de pixels espions). */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MailMessageScreen(vm: MainViewModel, id: String) {
    val mvm: MailViewModel = viewModel(key = "mail")
    val ctx = LocalContext.current
    LaunchedEffect(id) { mvm.open(id) }
    val mail = mvm.mails.firstOrNull { it.id == id }
    EdtScaffold(vm, mail?.subject ?: "Mail") {
        Column(Modifier.fillMaxSize()) {
            if (mail != null) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(mail.from, fontWeight = FontWeight.Bold)
                    if (mail.fromAddr.isNotEmpty() && mail.fromAddr != mail.from) Text(mail.fromAddr, style = MaterialTheme.typography.bodySmall)
                    Text(SimpleDateFormat("EEEE d MMMM yyyy, HH:mm", Locale.FRANCE).format(Date(mail.date)), style = MaterialTheme.typography.labelSmall)
                }
                HorizontalDivider()
            }
            val b = mvm.body
            when {
                mvm.bodyError != null -> Box(Modifier.padding(16.dp)) { ErrorCard(mvm.bodyError!!) }
                b == null || mvm.openId != id -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                else -> {
                    if (b.attachments.isNotEmpty()) {
                        Text("📎 " + b.attachments.joinToString(", ") + " — à ouvrir dans le webmail", Modifier.padding(horizontal = 16.dp, vertical = 6.dp), style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = {
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, mvm.webmailUrl().toUri()))
                    }, Modifier.padding(horizontal = 8.dp)) { Text("Ouvrir le webmail") }
                    val html = b.html
                    if (html != null) {
                        AndroidView(
                            factory = { c ->
                                WebView(c).apply {
                                    settings.javaScriptEnabled = false
                                    settings.blockNetworkLoads = true
                                    settings.allowFileAccess = false
                                    settings.allowContentAccess = false
                                    webViewClient = object : WebViewClient() {
                                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                            val u = request.url
                                            if (u.scheme == "https" || u.scheme == "http" || u.scheme == "mailto") {
                                                runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, u)) }
                                            }
                                            return true
                                        }
                                    }
                                    loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
                                }
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        SelectionContainer {
                            Text(b.text ?: "(mail vide)", Modifier.verticalScroll(rememberScrollState()).padding(16.dp))
                        }
                    }
                }
            }
        }
    }
}
