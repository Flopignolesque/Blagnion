package fr.scodocprime.app.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Images importées par l'utilisateur pour les thèmes 18+.
 * Copiées dans le stockage privé de l'appli (absentes de la galerie, jamais envoyées nulle part,
 * jamais dans le dépôt ni l'APK).
 */
object UserImages {
    const val MAX = 20

    private fun dir(ctx: Context, themeId: String) = File(ctx.filesDir, "nsfw/$themeId").apply { mkdirs() }

    fun list(ctx: Context, themeId: String): List<File> =
        dir(ctx, themeId).listFiles()?.filter { it.isFile }?.sortedBy { it.name } ?: emptyList()

    suspend fun import(ctx: Context, themeId: String, uris: List<Uri>): Int = withContext(Dispatchers.IO) {
        val d = dir(ctx, themeId)
        val room = (MAX - list(ctx, themeId).size).coerceAtLeast(0)
        var n = 0
        uris.take(room).forEachIndexed { i, u ->
            runCatching {
                ctx.contentResolver.openInputStream(u)?.use { input ->
                    File(d, "img_${System.currentTimeMillis()}_$i").outputStream().use { input.copyTo(it) }
                }
                n++
            }
        }
        n
    }

    fun clear(ctx: Context, themeId: String) {
        dir(ctx, themeId).deleteRecursively()
    }

    /** Décodage réduit (≤ ~1080 px) pour ne pas saturer la mémoire. */
    fun decode(f: File): ImageBitmap? = runCatching {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        var s = 1
        while (o.outWidth / s > 1080 || o.outHeight / s > 1920) s *= 2
        BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = s })?.asImageBitmap()
    }.getOrNull()
}

@Composable
fun rememberUserImages(themeId: String, version: Int = 0): List<ImageBitmap> {
    val ctx = LocalContext.current
    val imgs by produceState(initialValue = emptyList<ImageBitmap>(), themeId, version) {
        value = withContext(Dispatchers.IO) { UserImages.list(ctx, themeId).mapNotNull { UserImages.decode(it) } }
    }
    return imgs
}

/** Diaporama plein écran des images de l'utilisateur, avec un voile pour garder le texte lisible. */
@Composable
fun UserImagesBackground(themeId: String, modifier: Modifier = Modifier) {
    val imgs = rememberUserImages(themeId)
    if (imgs.isEmpty()) return
    var idx by remember { mutableIntStateOf(0) }
    LaunchedEffect(imgs.size) {
        while (true) {
            delay(12_000)
            idx = (idx + 1) % imgs.size
        }
    }
    val veil = MaterialTheme.colorScheme.surfaceVariant
    Box(modifier) {
        Crossfade(targetState = idx % imgs.size, animationSpec = tween(1500), label = "userbg") { i ->
            Image(imgs[i], null, contentScale = ContentScale.Crop, alignment = Alignment.TopCenter, modifier = Modifier.fillMaxSize())
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(veil.copy(alpha = 0.35f), veil.copy(alpha = 0.6f), veil.copy(alpha = 0.85f)))))
    }
}

/** « Photo de profil » sur la carte de la moyenne. */
@Composable
fun UserPortrait(themeId: String, modifier: Modifier = Modifier) {
    val imgs = rememberUserImages(themeId)
    if (imgs.isEmpty()) return
    var idx by remember { mutableIntStateOf(imgs.size / 2) }
    LaunchedEffect(imgs.size) {
        while (true) {
            delay(5_000)
            idx = (idx + 1) % imgs.size
        }
    }
    Crossfade(targetState = idx % imgs.size, animationSpec = tween(700), label = "userportrait", modifier = modifier) { i ->
        Image(
            imgs[i], null, contentScale = ContentScale.Crop, alignment = Alignment.TopCenter,
            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(20.dp)).border(3.dp, Color.White, RoundedCornerShape(20.dp)),
        )
    }
}
