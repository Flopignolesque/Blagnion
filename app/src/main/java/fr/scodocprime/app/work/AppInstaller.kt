package fr.scodocprime.app.work

import android.app.ActivityManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.core.content.pm.PackageInfoCompat
import fr.scodocprime.app.data.AppUpdate
import fr.scodocprime.app.data.ClearError
import fr.scodocprime.app.data.Updates
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

class InstallCancelled : Exception()

object AppInstaller {
    private const val ACTION = "fr.scodocprime.app.INSTALL_STATUS"

    fun allowed(ctx: Context): Boolean = ctx.packageManager.canRequestPackageInstalls()

    fun permissionIntent(ctx: Context): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))

    suspend fun download(ctx: Context, update: AppUpdate, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val dir = File(ctx.cacheDir, "updates").apply { deleteRecursively(); mkdirs() }
        val file = File(dir, AppUpdate.APK)
        val c = URL(update.apkUrl).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15000
            c.readTimeout = 30000
            c.setRequestProperty("User-Agent", "Blagnion")
            if (c.responseCode != 200) throw ClearError("le serveur des mises à jour ne répond pas (erreur ${c.responseCode})")
            c.inputStream.use { i ->
                file.outputStream().use { o ->
                    Updates.copyVerified(i, o, update) {
                        ensureActive()
                        onProgress(it)
                    }
                }
            }
        } finally {
            c.disconnect()
        }
        val pm = ctx.packageManager
        val info = pm.getPackageArchiveInfo(file.path, 0) ?: throw ClearError("le fichier reçu n'est pas une appli")
        val mine = pm.getPackageInfo(ctx.packageName, 0)
        if (info.packageName != ctx.packageName || PackageInfoCompat.getLongVersionCode(info) <= PackageInfoCompat.getLongVersionCode(mine)) {
            throw ClearError("le fichier reçu n'est pas une mise à jour de Blagnion")
        }
        file
    }

    @Volatile private var waiting: Intent? = null

    private fun inFront(): Boolean {
        val me = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(me)
        return me.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
    }

    fun askNow(ctx: Context) {
        val confirm = waiting ?: return
        waiting = null
        runCatching { ctx.startActivity(confirm) }
    }

    suspend fun install(ctx: Context, file: File) {
        val installer = ctx.packageManager.packageInstaller
        val result = CompletableDeferred<Unit>()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                when (val status = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
                    PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                        val confirm = IntentCompat.getParcelableExtra(i, Intent.EXTRA_INTENT, Intent::class.java)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        try {
                            if (inFront()) ctx.startActivity(confirm!!) else waiting = confirm!!
                        } catch (_: Exception) {
                            result.completeExceptionally(ClearError("Android n'a pas ouvert l'écran d'installation"))
                        }
                    }
                    PackageInstaller.STATUS_SUCCESS -> result.complete(Unit)
                    PackageInstaller.STATUS_FAILURE_ABORTED -> result.completeExceptionally(InstallCancelled())
                    else -> result.completeExceptionally(ClearError(reason(status)))
                }
            }
        }
        ContextCompat.registerReceiver(ctx, receiver, IntentFilter(ACTION), ContextCompat.RECEIVER_NOT_EXPORTED)
        var id = -1
        try {
            withContext(Dispatchers.IO) {
                installer.mySessions.forEach { runCatching { installer.abandonSession(it.sessionId) } }
                val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                    setAppPackageName(ctx.packageName)
                    setSize(file.length())
                    if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                }
                id = installer.createSession(params)
                installer.openSession(id).use { s ->
                    s.openWrite(AppUpdate.APK, 0, file.length()).use { out ->
                        file.inputStream().use { it.copyTo(out) }
                        s.fsync(out)
                    }
                    val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
                    s.commit(PendingIntent.getBroadcast(ctx, id, Intent(ACTION).setPackage(ctx.packageName), flags).intentSender)
                }
            }
            result.await()
        } catch (e: Exception) {
            if (id >= 0) runCatching { installer.abandonSession(id) }
            throw e
        } finally {
            waiting = null
            ctx.unregisterReceiver(receiver)
            file.delete()
        }
    }

    private fun reason(status: Int): String = when (status) {
        PackageInstaller.STATUS_FAILURE_STORAGE -> "il n'y a pas assez de place sur le téléphone"
        PackageInstaller.STATUS_FAILURE_BLOCKED -> "le téléphone a bloqué l'installation"
        PackageInstaller.STATUS_FAILURE_CONFLICT -> "l'appli installée n'a pas la même signature"
        PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> "cette version n'est pas compatible avec le téléphone"
        else -> "Android a refusé l'installation"
    }
}
