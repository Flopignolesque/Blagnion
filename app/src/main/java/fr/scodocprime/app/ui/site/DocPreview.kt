package fr.scodocprime.app.ui.site

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.webkit.WebViewAssetLoader
import fr.scodocprime.app.data.ClearError
import fr.scodocprime.app.data.netMessage
import fr.scodocprime.app.work.Notifier
import java.io.ByteArrayInputStream
import java.io.File
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class DocPreview(name: String) {
    var name by mutableStateOf(name)
    var file by mutableStateOf<File?>(null)
    var progress by mutableFloatStateOf(-1f)
    var error by mutableStateOf<String?>(null)
    var pages by mutableIntStateOf(0)
    var job: Job? = null
    val mime = "application/pdf"

    companion object {
        fun cacheFile(ctx: Context, site: String, name: String): File {
            val dir = File(ctx.cacheDir, "docs/$site").apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() }
            return File(dir, name.replace(Regex("[^\\p{L}\\p{N}._ -]"), "_").trimStart('.', ' ').take(100).ifBlank { "document.pdf" })
        }
    }
}

fun isPdf(mime: String?, name: String?): Boolean =
    mime?.lowercase()?.startsWith("application/pdf") == true || name?.endsWith(".pdf", ignoreCase = true) == true

@RequiresApi(Build.VERSION_CODES.Q)
suspend fun saveToDownloads(ctx: Context, fileName: String, type: String, write: suspend (OutputStream) -> Unit): Uri {
    val resolver = ctx.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.Downloads.DISPLAY_NAME, fileName)
        put(MediaStore.Downloads.MIME_TYPE, type)
        put(MediaStore.Downloads.IS_PENDING, 1)
    }
    val dest = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: throw ClearError("stockage inaccessible")
    try {
        resolver.openOutputStream(dest)?.use { write(it) } ?: throw ClearError("stockage inaccessible")
    } catch (e: Exception) {
        resolver.delete(dest, null, null)
        throw e
    }
    resolver.update(dest, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
    return dest
}

@Composable
fun DocPreviewScreen(doc: DocPreview, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 1f)) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.Default.Close, contentDescription = "Fermer") }
                Column(Modifier.weight(1f)) {
                    Text(doc.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                    if (doc.pages > 0) Text(
                        if (doc.pages == 1) "1 page" else "${doc.pages} pages",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val f = doc.file
                if (f != null) {
                    IconButton(onClick = { openWith(ctx, f, doc.mime) }) { Icon(OpenIcon, "Ouvrir avec une autre appli") }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        IconButton(onClick = {
                            scope.launch {
                                val name = doc.name
                                val r = withContext(Dispatchers.IO) {
                                    runCatching { saveToDownloads(ctx, name, doc.mime) { out -> f.inputStream().use { it.copyTo(out) } } }
                                }
                                r.onSuccess { uri ->
                                    Toast.makeText(ctx, "Enregistré dans Téléchargements", Toast.LENGTH_SHORT).show()
                                    Notifier.downloadDone(ctx.applicationContext, (System.currentTimeMillis() and 0x3fffffff).toInt(), name, uri, doc.mime)
                                }.onFailure { e ->
                                    Toast.makeText(ctx, "Enregistrement impossible (${netMessage(e)})", Toast.LENGTH_LONG).show()
                                }
                            }
                        }) { Icon(SaveIcon, "Enregistrer dans Téléchargements") }
                    }
                }
            }
            HorizontalDivider()
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                val f = doc.file
                val err = doc.error
                when {
                    err != null -> Text("Impossible d'ouvrir le fichier ($err).", Modifier.padding(24.dp), textAlign = TextAlign.Center)
                    f == null -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        val p = doc.progress
                        if (p >= 0f) LinearProgressIndicator(progress = { p }, modifier = Modifier.width(200.dp))
                        else LinearProgressIndicator(Modifier.width(200.dp))
                        Text("Ouverture…", style = MaterialTheme.typography.bodyMedium)
                    }
                    else -> PdfPagesView(f) { doc.pages = it }
                }
            }
        }
    }
}

internal fun openWith(ctx: Context, file: File, mime: String) {
    val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
    val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    runCatching { ctx.startActivity(Intent.createChooser(view, "Ouvrir avec").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        .onFailure { Toast.makeText(ctx, "Aucune appli pour ouvrir ce fichier", Toast.LENGTH_SHORT).show() }
}

private fun pagesHtml(sizes: List<Pair<Int, Int>>): String = buildString {
    append("<!doctype html><html><head><meta name=\"viewport\" content=\"width=device-width, initial-scale=1, minimum-scale=1, maximum-scale=6\">")
    append("<style>html,body{margin:0;background:#525659}img{display:block;width:calc(100% - 12px);height:auto;margin:6px auto;background:#fff}</style>")
    append("</head><body>")
    sizes.forEachIndexed { i, (w, h) -> append("<img loading=\"lazy\" width=\"$w\" height=\"$h\" src=\"p/$i.jpg\" alt=\"Page ${i + 1} sur ${sizes.size}\">") }
    append("</body></html>")
}

private fun icon(name: String, path: String): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).addPath(addPathNodes(path), fill = SolidColor(Color.Black)).build()

private val OpenIcon: ImageVector by lazy {
    icon("Ouvrir", "M19 19H5V5h7V3H5c-1.11 0-2 .9-2 2v14c0 1.1.89 2 2 2h14c1.1 0 2-.9 2-2v-7h-2v7zM14 3v2h3.59l-9.83 9.83 1.41 1.41L19 6.41V10h2V3h-7z")
}

private val SaveIcon: ImageVector by lazy { icon("Enregistrer", "M19 9h-4V3H9v6H5l7 7 7-7zM5 18v2h14v-2H5z") }

@Composable
private fun PdfPagesView(file: File, onOpened: (Int) -> Unit) {
    val ctx = LocalContext.current
    val width = remember { (ctx.resources.displayMetrics.widthPixels * 3 / 2).coerceIn(600, 2000) }
    var opened by remember(file) { mutableStateOf(false) }
    var pages by remember(file) { mutableStateOf<fr.scodocprime.app.pdf.IsolatedPdf?>(null) }
    LaunchedEffect(file) {
        pages = fr.scodocprime.app.pdf.IsolatedPdf.open(ctx, file)
        onOpened(pages?.sizes?.size ?: 0)
        opened = true
    }
    DisposableEffect(pages) {
        val p = pages
        onDispose { p?.close() }
    }
    val doc = pages
    if (doc == null) {
        if (opened) Text("Ce PDF ne peut pas être affiché ici (protégé ou abîmé). Essaie de l'ouvrir avec une autre appli.", Modifier.padding(24.dp), textAlign = TextAlign.Center)
        else LinearProgressIndicator(Modifier.width(200.dp))
        return
    }
    val loader = remember(doc) {
        WebViewAssetLoader.Builder().addPathHandler("/pdf/") { path ->
            when {
                path == "index.html" -> WebResourceResponse("text/html", "utf-8", ByteArrayInputStream(pagesHtml(doc.sizes).toByteArray()))
                path.startsWith("p/") && path.endsWith(".jpg") ->
                    path.removePrefix("p/").removeSuffix(".jpg").toIntOrNull()?.let { doc.jpeg(it, width) }
                        ?.let { WebResourceResponse("image/jpeg", null, ByteArrayInputStream(it)) }
                else -> null
            }
        }.build()
    }
    AndroidView(
        factory = { c ->
            WebView(c).apply {
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                settings.javaScriptEnabled = false
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.useWideViewPort = true
                settings.setSupportZoom(true)
                settings.builtInZoomControls = true
                settings.displayZoomControls = false
                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse =
                        loader.shouldInterceptRequest(request.url)
                            ?: WebResourceResponse("text/plain", "utf-8", 404, "Not Found", emptyMap(), ByteArrayInputStream(ByteArray(0)))

                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = true

                    override fun onRenderProcessGone(view: WebView, detail: android.webkit.RenderProcessGoneDetail): Boolean {
                        (view.parent as? ViewGroup)?.removeView(view)
                        view.destroy()
                        return true
                    }
                }
                loadUrl("https://${WebViewAssetLoader.DEFAULT_DOMAIN}/pdf/index.html")
            }
        },
        onRelease = { it.destroy() },
        modifier = Modifier.fillMaxSize(),
    )
}
