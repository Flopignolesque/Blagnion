package fr.scodocprime.app.ui.site

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.webkit.WebViewAssetLoader
import fr.scodocprime.app.work.Notifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream

/** Un PDF affiché dans l'appli avant d'être enregistré (comme dans un navigateur). */
class DocPreview(name: String) {
    var name by mutableStateOf(name)
    /** Fichier en cache une fois reçu. */
    var file by mutableStateOf<File?>(null)
    /** 0..1, ou −1 si la taille est inconnue. */
    var progress by mutableFloatStateOf(-1f)
    var error by mutableStateOf<String?>(null)
    var job: Job? = null
    val mime = "application/pdf"

    companion object {
        /** Fichier de cache pour [name] ; les aperçus précédents sont effacés. */
        fun cacheFile(ctx: Context, name: String): File {
            val dir = File(ctx.cacheDir, "docs").apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() }
            return File(dir, name.replace(Regex("[^A-Za-z0-9._ -]"), "_").ifBlank { "document.pdf" })
        }
    }
}

fun isPdf(mime: String?, name: String?): Boolean =
    mime?.lowercase()?.startsWith("application/pdf") == true || name?.endsWith(".pdf", ignoreCase = true) == true

/** Enregistre dans Téléchargements ; renvoie l'adresse du fichier. */
@RequiresApi(Build.VERSION_CODES.Q)
suspend fun saveToDownloads(ctx: Context, fileName: String, type: String, write: suspend (OutputStream) -> Unit): Uri {
    val resolver = ctx.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.Downloads.DISPLAY_NAME, fileName)
        put(MediaStore.Downloads.MIME_TYPE, type)
        put(MediaStore.Downloads.IS_PENDING, 1)
    }
    val dest = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: error("stockage")
    try {
        resolver.openOutputStream(dest)?.use { write(it) } ?: error("stockage")
    } catch (e: Exception) {
        resolver.delete(dest, null, null)
        throw e
    }
    resolver.update(dest, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
    return dest
}

/** Aperçu plein écran : chargement, puis les pages, avec « Ouvrir avec » et « Télécharger ». */
@Composable
fun DocPreviewScreen(doc: DocPreview, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.Default.Close, contentDescription = "Fermer") }
                Text(doc.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                val f = doc.file
                if (f != null) {
                    TextButton(onClick = { openWith(ctx, f, doc.mime) }) { Text("Ouvrir avec") }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        TextButton(onClick = {
                            scope.launch {
                                val name = doc.name
                                val r = withContext(Dispatchers.IO) {
                                    runCatching { saveToDownloads(ctx, name, doc.mime) { out -> f.inputStream().use { it.copyTo(out) } } }
                                }
                                r.onSuccess { uri ->
                                    Toast.makeText(ctx, "Enregistré dans Téléchargements", Toast.LENGTH_SHORT).show()
                                    Notifier.downloadDone(ctx.applicationContext, (System.currentTimeMillis() and 0x3fffffff).toInt(), name, uri, doc.mime)
                                }.onFailure { e ->
                                    Toast.makeText(ctx, "Enregistrement impossible (${e.message})", Toast.LENGTH_LONG).show()
                                }
                            }
                        }) { Text("Télécharger") }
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
                    else -> PdfPagesView(f)
                }
            }
        }
    }
}

private fun openWith(ctx: Context, file: File, mime: String) {
    val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
    val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    runCatching { ctx.startActivity(Intent.createChooser(view, "Ouvrir avec").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        .onFailure { Toast.makeText(ctx, "Aucune appli pour ouvrir ce fichier", Toast.LENGTH_SHORT).show() }
}

/**
 * Pages du PDF rendues en images à la demande, servies à une WebView locale (adresse appassets) :
 * on garde ainsi le zoom au doigt et le défilement de la WebView, sans réseau.
 */
private class PdfPages(file: File, private val width: Int) {
    private val fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    private val renderer = try {
        PdfRenderer(fd)
    } catch (e: Exception) {
        fd.close()
        throw e
    }
    private var closed = false
    private val sizes: List<Pair<Int, Int>> = (0 until renderer.pageCount).map { i ->
        val p = renderer.openPage(i)
        try { p.width to p.height } finally { p.close() }
    }

    fun html(): String = buildString {
        append("<!doctype html><html><head><meta name=\"viewport\" content=\"width=device-width, initial-scale=1, minimum-scale=1, maximum-scale=6\">")
        append("<style>html,body{margin:0;background:#525659}img{display:block;width:calc(100% - 12px);height:auto;margin:6px auto;background:#fff}</style>")
        append("</head><body>")
        sizes.forEachIndexed { i, (w, h) -> append("<img loading=\"lazy\" width=\"$w\" height=\"$h\" src=\"p/$i.jpg\" alt=\"\">") }
        append("</body></html>")
    }

    /** Page [i] en JPEG (fond blanc), ou null. Un seul rendu à la fois : PdfRenderer ne gère qu'une page ouverte. */
    @Synchronized
    fun jpeg(i: Int): ByteArray? {
        if (closed || i !in sizes.indices) return null
        val (pw, ph) = sizes[i]
        val w = width
        val h = (w.toLong() * ph / pw.coerceAtLeast(1)).toInt().coerceIn(1, 8000)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        try {
            bmp.eraseColor(android.graphics.Color.WHITE)
            val p = renderer.openPage(i)
            try { p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY) } finally { p.close() }
            return ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
        } finally {
            bmp.recycle()
        }
    }

    @Synchronized
    fun close() {
        if (closed) return
        closed = true
        renderer.close()
        fd.close()
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun PdfPagesView(file: File) {
    val ctx = LocalContext.current
    // 1,5 × la largeur de l'écran : net jusqu'à un zoom moyen, sans images énormes.
    val pages = remember(file) {
        runCatching { PdfPages(file, (ctx.resources.displayMetrics.widthPixels * 3 / 2).coerceIn(600, 2000)) }.getOrNull()
    }
    DisposableEffect(pages) { onDispose { pages?.close() } }
    if (pages == null) {
        Text("Ce PDF ne peut pas être affiché ici (protégé ou abîmé). Essaie « Ouvrir avec ».", Modifier.padding(24.dp), textAlign = TextAlign.Center)
        return
    }
    val loader = remember(pages) {
        WebViewAssetLoader.Builder().addPathHandler("/pdf/") { path ->
            when {
                path == "index.html" -> WebResourceResponse("text/html", "utf-8", ByteArrayInputStream(pages.html().toByteArray()))
                path.startsWith("p/") && path.endsWith(".jpg") ->
                    path.removePrefix("p/").removeSuffix(".jpg").toIntOrNull()?.let(pages::jpeg)
                        ?.let { WebResourceResponse("image/jpeg", null, ByteArrayInputStream(it)) }
                else -> null
            }
        }.build()
    }
    AndroidView(
        factory = { c ->
            WebView(c).apply {
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                // JavaScript : seulement pour le chargement paresseux des images (page locale, sans script).
                settings.javaScriptEnabled = true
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
                }
                loadUrl("https://${WebViewAssetLoader.DEFAULT_DOMAIN}/pdf/index.html")
            }
        },
        onRelease = { it.destroy() },
        modifier = Modifier.fillMaxSize(),
    )
}
