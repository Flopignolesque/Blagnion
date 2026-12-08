package fr.scodocprime.app.work

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import fr.scodocprime.app.MainActivity
import fr.scodocprime.app.R
import fr.scodocprime.app.data.NoteEvent
import fr.scodocprime.app.data.Prefs
import fr.scodocprime.app.ui.Themes
import fr.scodocprime.app.ui.fmt

object Notifier {
    private const val CHANNEL_NOTES = "notes"
    private const val CHANNEL_INFO = "info"
    private const val ID_AUTH = 1
    private const val ID_SUMMARY = 2
    private const val CHANNEL_MAIL = "mails"
    private const val ID_MAIL_SUMMARY = 3
    private const val CHANNEL_DL = "downloads"
    const val EXTRA_OPEN_NEWS = "open_news"
    const val EXTRA_OPEN_MAIL = "open_mail"

    fun ensureChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_NOTES, "Nouvelles notes", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Prévient dès qu'une note apparaît sur ScoDoc"
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_MAIL, "Nouveaux mails", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Nouveaux mails dans ta boîte Partage"
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_DL, "Téléchargements", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Fichiers téléchargés depuis Iris ou les mails"
            }
        )
        nm.deleteNotificationChannel("paris") // ancien canal du mode en ligne (supprimé)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_INFO, "Connexion", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Session expirée ou identifiants refusés"
            }
        )
    }

    private fun canPost(ctx: Context) = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun openApp(ctx: Context, news: Boolean): PendingIntent = PendingIntent.getActivity(
        ctx, if (news) 1 else 0,
        Intent(ctx, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(EXTRA_OPEN_NEWS, news),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun openMail(ctx: Context): PendingIntent = PendingIntent.getActivity(
        ctx, 2,
        Intent(ctx, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(EXTRA_OPEN_MAIL, true),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Une notif par mail (3 max), sinon un résumé « N nouveaux mails ». */
    @SuppressLint("MissingPermission")
    fun notifyMails(ctx: Context, mails: List<fr.scodocprime.app.mail.Mail>) {
        if (!canPost(ctx) || mails.isEmpty()) return
        ensureChannels(ctx)
        val nm = NotificationManagerCompat.from(ctx)
        if (mails.size <= 3) {
            mails.forEach { m ->
                nm.notify("mail-${m.id}".hashCode(), NotificationCompat.Builder(ctx, CHANNEL_MAIL)
                    .setSmallIcon(R.drawable.ic_stat_note)
                    .setContentTitle("✉️ ${m.from}")
                    .setContentText(m.subject)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(m.subject + if (m.preview.isNotEmpty()) "\n" + m.preview else ""))
                    .setAutoCancel(true)
                    .setContentIntent(openMail(ctx))
                    .build())
            }
        } else {
            nm.notify(ID_MAIL_SUMMARY, NotificationCompat.Builder(ctx, CHANNEL_MAIL)
                .setSmallIcon(R.drawable.ic_stat_note)
                .setContentTitle("✉️ ${mails.size} nouveaux mails")
                .setContentText(mails.take(4).joinToString(", ") { it.from })
                .setAutoCancel(true)
                .setContentIntent(openMail(ctx))
                .build())
        }
    }

    @SuppressLint("MissingPermission")
    fun notifyNotes(ctx: Context, notes: List<NoteEvent>) {
        if (!canPost(ctx) || notes.isEmpty()) return
        ensureChannels(ctx)
        val nm = NotificationManagerCompat.from(ctx)
        val group = "fr.scodocprime.NOTES"
        // Textes de la notif selon le thème équipé (Sport, Mamie, Trader…).
        val vocab = Themes.byId(Prefs(ctx).activeTheme).vocab
        notes.take(6).forEach { n ->
            val v = fmt(n.value)
            val text = buildString {
                append(vocab.notifText(n.description, v))
                n.moy?.let { append("  (moy. promo ").append(fmt(it)).append(")") }
            }
            val notif = NotificationCompat.Builder(ctx, CHANNEL_NOTES)
                .setSmallIcon(R.drawable.ic_stat_note)
                .setContentTitle(vocab.notifTitle(n.moduleCode, v))
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText("${n.moduleTitre}\n$text"))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setGroup(group)
                .setContentIntent(openApp(ctx, true))
                .build()
            nm.notify(n.key.hashCode(), notif)
        }
        if (notes.size > 1) {
            val summary = NotificationCompat.Builder(ctx, CHANNEL_NOTES)
                .setSmallIcon(R.drawable.ic_stat_note)
                .setContentTitle("${notes.size} nouvelles notes")
                .setContentText(notes.joinToString(", ") { it.moduleCode })
                .setGroup(group)
                .setGroupSummary(true)
                .setAutoCancel(true)
                .setContentIntent(openApp(ctx, true))
                .build()
            nm.notify(ID_SUMMARY, summary)
        }
    }

    @SuppressLint("MissingPermission")
    fun notifyAuth(ctx: Context, badCredentials: Boolean) {
        if (!canPost(ctx)) return
        ensureChannels(ctx)
        val notif = NotificationCompat.Builder(ctx, CHANNEL_INFO)
            .setSmallIcon(R.drawable.ic_stat_note)
            .setContentTitle(if (badCredentials) "Identifiants refusés" else "Session ScoDoc expirée")
            .setContentText(
                if (badCredentials) "Mets à jour ton mot de passe dans les paramètres de l'appli."
                else "Ouvre l'appli pour te reconnecter et continuer à recevoir les notes."
            )
            .setAutoCancel(true)
            .setContentIntent(openApp(ctx, false))
            .build()
        NotificationManagerCompat.from(ctx).notify(ID_AUTH, notif)
    }

    // ---------------- Téléchargements (comme un navigateur) ----------------

    /** @return false si les notifs sont refusées (l'appelant affiche alors un toast). */
    @SuppressLint("MissingPermission")
    fun downloadProgress(ctx: Context, id: Int, name: String?, done: Long, total: Long): Boolean {
        if (!canPost(ctx)) return false
        ensureChannels(ctx)
        val pct = if (total > 0) (done * 100 / total).toInt().coerceIn(0, 100) else 0
        NotificationManagerCompat.from(ctx).notify(id, NotificationCompat.Builder(ctx, CHANNEL_DL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(name ?: "Téléchargement")
            .setContentText(if (total > 0) "Téléchargement… $pct %" else "Téléchargement…")
            .setProgress(100, pct, total <= 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build())
        return true
    }

    /** Fichier prêt : appuyer sur la notif l'ouvre avec l'appli adaptée (lecteur PDF…). */
    @SuppressLint("MissingPermission")
    fun downloadDone(ctx: Context, id: Int, name: String, uri: android.net.Uri, mime: String): Boolean {
        if (!canPost(ctx)) return false
        val open = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        val pi = PendingIntent.getActivity(ctx, id, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        NotificationManagerCompat.from(ctx).notify(id, NotificationCompat.Builder(ctx, CHANNEL_DL)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(name)
            .setContentText("Téléchargement terminé · appuie pour ouvrir")
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build())
        return true
    }

    @SuppressLint("MissingPermission")
    fun downloadFailed(ctx: Context, id: Int, name: String?, reason: String?): Boolean {
        if (!canPost(ctx)) return false
        NotificationManagerCompat.from(ctx).notify(id, NotificationCompat.Builder(ctx, CHANNEL_DL)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle(name ?: "Téléchargement")
            .setContentText("Échec du téléchargement" + (reason?.let { " ($it)" } ?: ""))
            .setAutoCancel(true)
            .build())
        return true
    }
}
